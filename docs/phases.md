# Rencana & Spesifikasi Fase PantauID (`com.pantau.cctv`)

Setiap fase wajib lulus seluruh gerbang pada `AGENTS.md` dan `./scripts/verify_phase.ps1 -PhaseName <phase>` sebelum lanjut ke fase berikutnya.

---

## Phase 0 — Foundation, Docs, Theme, Adaptive Shell & Verification Harness
- **Tujuan**: Menyiapkan struktur proyek Android modern, kontrak engineering, desain arsitektur, tema dasar Light/Dark, kerangka navigasi adaptif (Floating Bottom Bar Portrait vs Navigation Rail Landscape), `DispatcherProvider`, kalkulator kolom grid responsif, serta skrip verifikasi otomatis `verify_phase.ps1`.
- **Deliverables**:
  - Proyek Gradle di `D:\android\PantauID` (`com.pantau.cctv`, `minSdk = 26`, `targetSdk = 35`, `compileSdk = 36`), versi terkunci di `gradle/libs.versions.toml`.
  - `AGENTS.md`, `docs/architecture.md`, `docs/phases.md`.
  - `core/DispatcherProvider.kt`, `core/AppLogger.kt`, `domain/grid/AdaptiveGridColumnCalculator.kt`.
  - `ui/theme/` (Light & Dark Material 3), `ui/navigation/PantauNavTab.kt`, `ui/navigation/AdaptiveScaffold.kt`, `ui/shell/AdaptiveShellViewModel.kt`, `MainActivity.kt`, `PantauApplication.kt`.
  - `scripts/verify_phase.ps1`.
- **Acceptance Criteria**:
  - `assembleDebug` & `lintDebug` lulus dengan 0 error.
  - Aplikasi meluncur tanpa crash/ANR di Xiaomi Redmi Pad 2, menampilkan Top Bar kapsul pintasan, Header Pantau + jam real-time, kontrol kepadatan grid (`Auto / Nyaman / Padat`), Floating Bottom Bar di Portrait, dan Navigation Rail di Landscape.
- **Required Tests**:
  - JVM Unit Test: `DispatcherProviderTest`, `AdaptiveGridColumnCalculatorTest`, `AdaptiveShellViewModelTest`.
  - Instrumented UI Test (`Redmi Pad 2`): `AdaptiveShellLaunchTest`, `AdaptiveBreakpointLayoutTest`.

---

## Phase 1 — Room DB (`lastWatchedAt`), Katalog JSON Publik & Smart Health Check
- **Tujuan**: Membangun penyimpanan katalog kamera lokal (Room DB termasuk `lastWatchedAt` untuk Riwayat Tontonan), seed katalog CCTV publik Indonesia dengan verifikasi HTTP URL aktif (*Anti-Dead-URL Check*), sinkronisasi berkas JSON eksternal via OkHttp + Kotlinx Serialization, input kamera manual, serta `CameraHealthChecker`.
- **Deliverables**:
  - Room `PantauDatabase`, `CameraEntity` (termasuk `lastWatchedAt: Long?`, `refererHeader`, `userAgentHeader`, `nativeResolution`, `isCustom`), `RegionEntity` / query agregasi wilayah, `SavedRouteEntity`, `SnapshotRecordEntity`, DAO, `CatalogSyncRepository`.
  - `CameraCatalogParser` + `assets/catalog_seed.json` (lolos verifikasi HTTP aktif `200 OK` sebelum dikunci) + tambah kamera manual.
  - `CameraHealthChecker` berbasis OkHttp `HEAD`/`GET` ringan di `Dispatchers.IO` dengan timeout ketat & header custom.
- **Acceptance Criteria**:
  - Data tersimpan persisten di Room; query riwayat `lastWatchedAt` terurut terbaru; filter wilayah & opsi "sembunyikan offline" berjalan akurat; kegagalan jaringan/parser dipetakan ke error state terstruktur.
- **Required Tests**:
  - JVM Unit Test: `CameraCatalogParser` (valid/parsial/korup), `CameraHealthChecker` (`MockWebServer`: 200, 403 Referer, 404, timeout), filter wilayah & sembunyikan offline di repository.
  - Instrumented Test (`Redmi Pad 2`): Room DAO CRUD, seeding katalog awal, dan query filter kota & riwayat di perangkat fisik.

---

## Phase 2 — Staggered Sequential Thumbnail Harvester (`Concurrency = 1`) & Device Power Guard
- **Tujuan**: Mengisi *thumbnail* statis WebP terkompresi (`maks lebar 480px`) untuk kartu grid secara hemat daya ekstrem (`Concurrency = 1`, *cooldown* `1000 ms`, *Instant Yield*, *DevicePowerGuard*).
- **Deliverables**:
  - `ThumbnailDiskCache` (WebP terkompresi, TTL default `4 menit` / rentang `3–5 menit`, pembersihan LRU otomatis).
  - `SingleFrameExtractor` jalur Snapshot URL (`inSampleSize`) & jalur HLS `.m3u8` (pilih *variant* bandwidth terendah -> unduh 1 segmen -> ekstrak 1 keyframe -> hapus temp & `release()` di `finally`).
  - `StaggeredSequentialHarvester` (`Mutex` / `Channel` tunggal, prioritas *viewport*, cooldown `1000 ms`, `suspendForPlayer()` / `resumeAfterPlayer()`).
  - `DevicePowerGuard` (`ProcessLifecycleOwner`, layar mati, baterai `< 20%`, `isActiveNetworkMetered`).
- **Acceptance Criteria**:
  - `activeExtractionCount` tidak pernah melebihi `1`; `suspendForPlayer()` menghentikan ekstraksi aktif seketika; kegagalan 1 kamera tidak menghentikan antrean berikutnya; harvester berhenti saat baterai `< 20%` atau background.
- **Required Tests**:
  - JVM Unit Test: Counter atomik concurrency `<= 1` untuk 20 item paralel, TTL cache, `suspendForPlayer()`, toleransi error item, kondisi `DevicePowerGuard`.
  - Instrumented Test (`Redmi Pad 2`): Stress test antrean 15+ item ke cache WebP lokal + verifikasi `dumpsys meminfo` stabil tanpa lonjakan memori.

---

## Phase 3 — Adaptive Tablet Dashboard UI (Beranda, Pantau, Daftar + Sheet Riwayat & Kesehatan)
- **Tujuan**: Membangun antarmuka dashboard tablet adaptif lengkap untuk tab **Beranda**, **Pantau**, dan **Daftar**, menampilkan thumbnail WebP ter-cache lewat Coil, menghubungkan `LazyGridState` ke harvester, serta memfungsikan tombol pintasan **Riwayat** dan **Status Kesehatan Kamera**.
- **Deliverables**:
  - `DashboardViewModel` (UDF `StateFlow`) menghubungkan `CameraRepository`, `StaggeredSequentialHarvester`, filter wilayah/kota, pencarian teks, toggle *"Sembunyikan Offline"*, dan kepadatan grid (`Auto`, `Nyaman`, `Padat`).
  - Layar **Beranda** & **Pantau** (Top bar + kapsul aktif, Header sapaan + jam live `HH:mm:ss`, chip wilayah + placeholder chip `"📍 Sekitar Saya"`, `LazyVerticalGrid` adaptif 2 / 3 / 4–5 kolom, kartu 16:9 Coil `AsyncImage` + shimmer/placeholder + waktu update + status dot + badge protokol).
  - Tab **Daftar** (list ringkas per kota dengan pencarian & favorit).
  - Sheet **Riwayat** (`lastWatchedAt != null` + hapus riwayat) dan Sheet **Status Kesehatan Kamera** (ringkasan Online/Offline per wilayah + tombol *"Cek Ulang Semua Server"*).
- **Acceptance Criteria**:
  - Zero concurrent video player di grid; zero dead buttons pada Top Bar & navigasi; rotasi Portrait ↔ Landscape Redmi Pad 2 memperbarui kolom grid dan navigasi tanpa crash.
- **Required Tests**:
  - JVM Unit Test: `AdaptiveGridColumnCalculator` & `DashboardViewModel` (filter kota, pencarian, hide offline, kepadatan).
  - Instrumented Compose UI Test (`Redmi Pad 2`): Verifikasi rotasi Portrait/Landscape, filter wilayah, pencarian, scroll mulus (`dumpsys gfxinfo`), screenshot `screen_portrait.png` & `screen_landscape.png`.

---

## Phase 4 — YouTube-Style Video Player, HD+ Quality Selector, Jepretan (`PixelCopy`) & PiP
- **Tujuan**: Menghadirkan layar pemutar video *single ExoPlayer* (`SingleActivePlayerController` Media3) bergaya YouTube (Two-Pane Landscape & Stacked Portrait), pemilih kualitas HD+ nyata dari `Tracks.Group`, injeksi header HTTP per sumber, tangkapan **Jepretan** ber-watermark via `PixelCopy` ke `MediaStore`, galeri tab **Jepretan**, dan **Picture-in-Picture (PiP)**.
- **Deliverables**:
  - `SingleActivePlayerController` (singleton lifecycle-aware Media3 `ExoPlayer`) dengan `OkHttpDataSource.Factory` berheader per kamera (`Referer`, `Origin`, `User-Agent`), otomatis memicu `harvester.suspendForPlayer()` saat aktif dan `resumeAfterPlayer()` saat ditutup.
  - `HlsTrackQualityInspector` (`Auto`, `HD 720p`, `Full HD 1080p+`, `Max`, serta label jujur `<res>p · Tunggal` untuk *single-bitrate*).
  - Layar `PlayerScreen` Two-Pane (~68% kiri / ~32% kanan di Landscape) & Stacked (di Portrait) dengan perpindahan stream mulus pada instance `ExoPlayer` yang sama, pencatatan `lastWatchedAt`, dan tombol *fullscreen* / PiP (`supportsPictureInPicture="true"`).
  - `WindowSnapshotCapturer` (`PixelCopy` + watermark nama titik & timestamp -> simpan ke `MediaStore` `Pictures/PantauID` + Room `SnapshotRecordEntity`) + tab **Jepretan** (galeri lokal + preview + hapus).
- **Acceptance Criteria**:
  - Hanya 1 instance `ExoPlayer` aktif di seluruh aplikasi; pemutar memblokir harvester (*Instant Yield*); pemilih kualitas membaca `Tracks.Group` secara nyata; hasil Jepretan tersimpan di `Pictures/PantauID` dan muncul di tab **Jepretan**; PiP menjaga pemutaran tetap hidup saat keluar sementara.
- **Required Tests**:
  - JVM Unit Test: Mapping `Tracks.Group` (multi-bitrate vs single-bitrate), injeksi header `OkHttp`, formatter watermark & metadata snapshot.
  - Instrumented Test (`Redmi Pad 2`): Layout Two-Pane Landscape vs Stacked Portrait, pergantian stream tanpa leak, pipeline penyimpanan & tampilan tab **Jepretan**.

---

## Phase 5 — Deteksi Lokasi Hemat Daya ("Sekitar Saya") & Peta Open-Source + Koridor Rute 200m
- **Tujuan**: Mengaktifkan deteksi lokasi hemat daya untuk filter **"📍 Sekitar Saya"** berbasis Haversine, serta integrasi peta *open-source* (MapLibre / OSMDroid) dengan geocoding tujuan (Nominatim/Photon), routing OSRM (`RoutingRepository`), dan pencarian **CCTV Sepanjang Rute** dalam koridor `200 meter` terurut kronologis dari `Origin` → `Destination`.
- **Deliverables**:
  - `BalancedLocationProvider` (`FusedLocationProviderClient` dengan `PRIORITY_BALANCED_POWER_ACCURACY`, pelepasan `LocationCallback` deterministik) + fallback kota manual di `DataStore` + `GeoMath.haversineMeters(...)`.
  - Chip aktif **"📍 Sekitar Saya (Nama Kota)"** & pengurutan jarak terdekat (`km`) di Dashboard/Daftar.
  - `RoutingRepository` membungkus `NominatimGeocoderClient` + `OsrmRoutingClient` + `RouteCorridorMatcher` (Bounding-box pre-filter -> jarak tegak lurus *point-to-segment* `≤ 200 m` -> pengurutan kronologis sepanjang polyline dari `Origin` → `Destination`).
  - `RouteMapScreen` menampilkan garis rute (*polyline*), marker CCTV koridor, serta panel daftar kronologis **"CCTV Sepanjang Rute"** yang langsung membuka `PlayerScreen` saat diketuk.
- **Acceptance Criteria**:
  - Izin lokasi ditolak tetap berjalan normal dengan fallback kota manual; `LocationCallback` selalu dilepas saat tidak aktif; rute tergambar di peta dan CCTV koridor terurut kronologis `Origin` → `Destination`.
- **Required Tests**:
  - JVM Unit Test: Rumus Haversine, `RouteCorridorMatcher` (bounding-box, proyeksi segmen `≤ 200m`, urutan kronologis, koridor kosong), parser Nominatim & OSRM (`MockWebServer`).
  - Instrumented Test (`Redmi Pad 2`): Filter "Sekitar Saya" & tampilan jarak `km`, navigasi `RouteMapScreen` dan interaksi daftar CCTV sepanjang rute.

---

## Phase 6 — Saved Commutes, Pengaturan Lengkap, Hardening HyperOS/R8 & Final Sign-Off
- **Tujuan**: Menyempurnakan fitur **Saved Commutes** (rute harian tersimpan 1 ketukan), layar pengaturan lengkap tab **Lainnya**, hardening rilis HyperOS/R8 (`minifyEnabled` + ProGuard rules untuk Media3/Room/MapLibre/Serialization), serta audit end-to-end stabilitas, memori, dan baterai di Xiaomi Redmi Pad 2.
- **Deliverables**:
  - Integrasi penuh `SavedRouteEntity` / `SavedRouteDao` (simpan rute dari `RouteMapScreen`, daftar & luncurkan 1 ketukan dari pintasan *Peta Rute* / *Riwayat* / Beranda).
  - Tab **Lainnya** lengkap (tema Light/Dark/System, interval harvester `3–5 menit`, toggle *Auto-Hide Offline*, sinkronisasi & ubah URL katalog JSON eksternal, form tambah/kelola kamera manual, diagnostik status cache & kesehatan).
  - Audit ProGuard/R8 (`assembleRelease` / `minifyEnabled`) dan hardening lifecycle HyperOS (Doze/background/orientation/PiP).
- **Acceptance Criteria**:
  - Seluruh alur utama (*Beranda → Pantau → Player → Kualitas HD+ → Jepretan → PiP → Sekitar Saya → Peta Rute → Saved Commutes → Pengaturan*) berjalan mulus tanpa crash, ANR, atau kebocoran memori.
  - Release build dengan R8 terkompilasi bersih tanpa missing class.
- **Required Tests**:
  - JVM Unit Test: CRUD & domain logic `SavedCommutes`, validasi preferensi DataStore.
  - Instrumented Test (`Redmi Pad 2`): Alur end-to-end Saved Commutes, perubahan pengaturan di tab **Lainnya**, audit navigasi 5 tab penuh & verifikasi final `verify_phase.ps1 -PhaseName phase-6`.
