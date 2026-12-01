# Arsitektur Teknis PantauID (`com.pantau.cctv`)

## 1. Ikhtisar Sistem & Target Perangkat
**PantauID** adalah aplikasi pemantauan CCTV publik terbuka (ATCS jalanan, lalu lintas, fasilitas umum berbasis HLS `.m3u8`, MJPEG, dan snapshot URL) yang dirancang khusus untuk:
- **Xiaomi Redmi Pad 2** (layar ~11 inci, Portrait Medium `600–839 dp`, Landscape Expanded `≥ 840 dp`, HyperOS/Android).
- **Efisiensi Daya & Memori Ekstrem**: Nol pemutaran video serentak di grid, *single ExoPlayer* terpusat, dan *Staggered Sequential Thumbnail Harvester* dengan *Power Guard* serta *Instant Yield*.

---

## 2. Struktur Paket & Batas Layer (Clean Architecture + UDF)

```mermaid
flowchart TD
    UI["ui/ (Compose Screens, Components, Theme)"] -->|StateFlow & Event| VM["ui/*/ViewModel"]
    VM --> UC["domain/usecase & domain/model"]
    UC --> REPO["domain/repository (Interfaces)"]
    REPO <--|Implements| DATA["data/repository, local (Room/DataStore), remote (OkHttp)"]
    UC --> MEDIA["media/ (SinglePlayerManager, SequentialThumbnailHarvester)"]
    UC --> LOC["location/ (BalancedLocationProvider, RoutingRepository)"]
    DI["di/AppContainer"] -.->|Wires Dependencies| VM
    CORE["core/ (DispatcherProvider, AppResult, AppLogger)"] -.-> UI
    CORE -.-> VM
    CORE -.-> DATA
    CORE -.-> MEDIA
```

### Aturan Ketergantungan
- `ui/` hanya bergantung pada `ui/*/ViewModel`, `domain/model`, dan `core/`. Tidak boleh mengakses `Room`, `OkHttp`, `ExoPlayer`, `MediaMetadataRetriever`, atau `java.io.File` secara langsung.
- `domain/` murni Kotlin (zero Android framework dependency bila memungkinkan) agar seluruh aturan bisnis dapat diuji 100% di JVM Unit Test.
- `di/AppContainer` menyediakan manual structured DI berbasis `PantauApplication` dan `ViewModelProvider.Factory` tanpa ketergantungan refleksi berat, sehingga mudah diganti dengan fake/stub di unit test maupun instrumented test.

### Tata Letak Direktori Kode
- `com.pantau.cctv.core` — `DispatcherProvider`, `DefaultDispatcherProvider`, `AppResult`, `AppError`, `StructuredLogger`.
- `com.pantau.cctv.di` — `AppContainer`, `DefaultAppContainer`, `PantauViewModelFactory`.
- `com.pantau.cctv.domain.grid` — `GridDensityMode`, `AdaptiveGridColumnCalculator`, `ScreenWidthTier`.
- `com.pantau.cctv.domain.model` — `Camera`, `City`, `StreamProtocol`, `StreamHeaderConfig`, `RouteMatchResult`, `SnapshotItem`, `SavedCommute`.
- `com.pantau.cctv.domain.repository` — Antarmuka `CameraRepository`, `SettingsRepository`, `LocationRepository`, `RoutingRepository`, `SnapshotRepository`.
- `com.pantau.cctv.data.local` — `PantauDatabase` (Room), DAO, Entity, `SettingsDataStore`.
- `com.pantau.cctv.data.remote` — `CatalogSyncClient`, `StreamHealthChecker`, `NominatimGeocoderClient`, `OsrmRoutingClient`.
- `com.pantau.cctv.media` — `SequentialThumbnailHarvester`, `SinglePlayerManager`, `HlsTrackQualityInspector`, `WindowSnapshotCapturer`.
- `com.pantau.cctv.location` — `BalancedLocationProvider`, `GeoMath` (Haversine & Point-to-Segment).
- `com.pantau.cctv.ui.theme` — Palet warna Light/Dark modern, Tipografi, Bentuk (`16.dp` card corner).
- `com.pantau.cctv.ui.navigation` — `PantauNavTab` (5 tab: `Beranda`, `Pantau`, `Daftar`, `Jepretan`, `Lainnya`), `AdaptiveScaffold`.
- `com.pantau.cctv.ui.shell` — `AdaptiveShellViewModel`, `AdaptiveShellState`, komponen Top Bar & Header Pantau.

---

## 3. Tata Letak Adaptif & Grid Responsif

| Lebar Layar (`dp`) | Kategori `WindowWidthSizeClass` | Konteks Perangkat | Navigasi Utama | Kolom Grid (`Auto`) | Kolom (`Nyaman`) | Kolom (`Padat`) |
|---|---|---|---|---|---|---|
| `< 600 dp` | `Compact` | Ponsel Portrait | Floating Bottom Bar | 2 | 1 | 3 |
| `600 – 839 dp` | `Medium` | Redmi Pad 2 Portrait | Floating Bottom Bar | 3 | 2 | 4 |
| `840 – 1199 dp` | `Expanded` | Redmi Pad 2 Landscape | Navigation Rail | 4 | 3 | 5 |
| `≥ 1200 dp` | `Expanded` (Wide) | Tablet Lebar / Desktop | Navigation Rail | 5 | 4 | 6 |

---

## 4. Skema Basis Data Room & DataStore

### Tabel Room (`PantauDatabase`, v1)
1. **`cameras`**:
   - `id: String` (PK), `name: String`, `cityId: String` (FK/Index), `cityName: String`, `latitude: Double`, `longitude: Double`, `streamUrl: String`, `protocol: String` (`HLS`, `MJPEG`, `SNAPSHOT`), `knownResolution: String?`, `refererHeader: String?`, `originHeader: String?`, `userAgentHeader: String?`, `isOnline: Boolean`, `lastCheckedEpochMs: Long`, `lastThumbnailPath: String?`, `lastThumbnailEpochMs: Long`, `isCustom: Boolean`, `isFavorite: Boolean`.
2. **`cities`**:
   - `id: String` (PK), `name: String`, `province: String`, `centerLat: Double`, `centerLon: Double`, `cameraCount: Int`.
3. **`saved_commutes`**:
   - `id: String` (PK), `title: String`, `originName: String`, `originLat: Double`, `originLon: Double`, `destName: String`, `destLat: Double`, `destLon: Double`, `corridorRadiusMeters: Int`, `createdAtEpochMs: Long`.
4. **`snapshots`**:
   - `id: String` (PK), `cameraId: String`, `cameraName: String`, `cityName: String`, `mediaStoreUri: String`, `capturedAtEpochMs: Long`.
5. **`sync_metadata`**:
   - `sourceKey: String` (PK), `sourceUrl: String`, `lastSyncEpochMs: Long`, `etag: String?`.

### DataStore (`pantau_settings.preferences_pb`)
- `selected_city_id: String?`
- `manual_city_override: Boolean`
- `grid_density_mode: String` (`AUTO`, `COMFORTABLE`, `COMPACT`)
- `harvester_interval_minutes: Int` (default `4`, rentang `3..5`)
- `auto_hide_offline: Boolean`
- `theme_mode: String` (`SYSTEM`, `LIGHT`, `DARK`)
- `remote_catalog_url: String`

---

## 5. Mesin Staggered Sequential Thumbnail Harvester
- **Concurrency = 1**: Memakai `CoroutineScope(SupervisorJob() + dispatcherProvider.io)` dengan antrean berprioritas tunggal (`Mutex` + `Channel` / `PriorityQueue` berbasis jarak indeks dari `firstVisibleItemIndex`).
- **Cooldown & Release Deterministik**:
  - Setiap kamera yang diproses menggunakan `try { ... } finally { retriever.release() }`.
  - JPEG/WebP hasil keyframe dikompresi (`Bitmap.CompressFormat.WEBP_LOSSY` / `WEBP` kompatibel API 26+) dan disimpan di `cacheDir/thumbnails/<cameraId>.webp`.
  - Jeda wajib `delay(800L)` (minimum `800 ms`) setelah setiap kamera selesai sebelum memproses kamera berikutnya.
- **Instant Yield**:
  - Saat `SinglePlayerManager` berpindah ke status aktif (`isPlayingRequested == true`), harvester langsung di-*suspend* pada gerbang `awaitYieldCleared()` dan `Job` pemrosesan aktif di-`cancelAndJoin()` sebelum player menyiapkan media, sehingga 100% hardware decoder & bandwidth bebas untuk pemutar aktif.
- **Power Guard**:
  - Berhenti otomatis saat: (a) aplikasi di *background* (`ProcessLifecycleOwner` `ON_STOP`), (b) layar mati (`ACTION_SCREEN_OFF`), (c) level baterai `< 20%` (`BatteryManager.BATTERY_PROPERTY_CAPACITY`), dan menggandakan interval (`2x`) saat jaringan bersifat *metered* (`ConnectivityManager.isActiveNetworkMetered`).

---

## 6. Strategi Single ExoPlayer & Pemutar YouTube-Style
- **Single ExoPlayer Instance**: Hanya ada 1 instance `ExoPlayer` yang dikelola `SinglePlayerManager` untuk seluruh aplikasi. Pergantian CCTV cukup memanggil `setMediaItem()` + `prepare()` pada instance yang sama.
- **Header HTTP Kustom per Kamera**: `OkHttpDataSource.Factory` disuntik interceptor/header dinamis (`Referer`, `Origin`, `User-Agent`) sesuai metadata kamera agar portal ATCS publik tidak menolak (`403 Forbidden`).
- **Kualitas Video Nyata**: Membaca `Player.Listener.onTracksChanged(tracks)` dan memeriksa `Tracks.Group` untuk daftar tinggi resolusi aktual (`720p`, `1080p+`, `Max`). Jika `tracks` hanya memiliki 1 format video, UI menampilkan label jujur (`<height>p · Tunggal`).
- **Tata Letak YouTube-Style**:
  - Expanded / Redmi Pad 2 Landscape (`≥ 840 dp`): Two-Pane (Video + kontrol + info kamera ~68% lebar kiri, daftar kamera dapat digulir ~32% lebar kanan).
  - Compact/Medium / Portrait (`< 840 dp`): Stacked (Video 16:9 di atas, info + kontrol + daftar kamera di bawah).
- **PiP & Lifecycle**: Fase 4 mengaktifkan `android:supportsPictureInPicture="true"` dan konfigurasi lifecycle agar pemutaran tetap terjaga saat masuk PiP dan rilis saat Activity/App benar-benar ditutup di luar PiP.

---

## 7. Algoritma Route Corridor Matching & Peta Open-Source
1. **Geocoding & Routing**: `RoutingRepository` mengabstraksi geocoding (`Nominatim` / `Photon`) dan rute jalan (`OSRM` `/route/v1/driving/...?geometries=geojson&overview=full`).
2. **Bounding-Box Pre-Filter**: Hitung min/max `lat` & `lon` polyline rute ditambah margin derajat untuk koridor (`radiusMeters`, default `200 m`), lalu saring cepat kamera di luar bounding-box.
3. **Point-to-Segment Perpendicular Distance**:
   - Proyeksikan koordinat kamera `(lat, lon)` ke setiap segmen garis `(A -> B)` pada bidang lokal ekuirektangular (`cos(meanLat)`).
   - Hitung parameter proyeksi `t = clamp(dot(AP, AB) / |AB|^2, 0.0, 1.0)` dan jarak Haversine dari kamera ke titik terdekat `C = A + t * AB`.
   - Kamera lolos bila jarak minimum `d_min <= corridorRadiusMeters` (default `200 m`).
4. **Pengurutan Kronologis**: Setiap kamera yang lolos dicatat posisi kumulatifnya sepanjang polyline (`distanceFromOriginMeters = cumulativeSegDist[i] + t * segLen[i]`), lalu diurutkan menaik dari titik berangkat menuju tujuan.
