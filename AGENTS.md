# AGENTS.md — Master Engineering v1 & Anti-Slop AI Contract

Proyek: **PantauID** (`com.pantau.cctv`)
Target Utama: Android 8.0+ (`minSdk = 26`, `targetSdk = 35`) dioptimalkan untuk **Xiaomi Redmi Pad 2** (Android / HyperOS).

---

## 1. Master Engineering v1 Principles
- **Spec-Driven Execution**: Baca `docs/architecture.md` dan `docs/phases.md` sebelum menulis satu baris kode pun. Dilarang mengubah arsitektur atau menambah library di luar `gradle/libs.versions.toml` tanpa persetujuan eksplisit.
- **Strict Layer Isolation (Clean Architecture + UDF)**:
  - `ui` (Compose) HANYA berinteraksi dengan `ViewModel` melalui `StateFlow` dan sealed `Event`.
  - `ViewModel` HANYA berbicara ke `UseCase` / `Repository`.
  - DILARANG keras menaruh kode HTTP (`OkHttp`), SQL (`Room`), `ExoPlayer`, `MediaMetadataRetriever`, `LocationCallback`, atau File I/O langsung di dalam `@Composable`.
- **Single Responsibility & Size Cap**: Maksimal ~250–300 baris per file Kotlin. Pecah menjadi file/komponen kecil berfokus tunggal bila melampaui batas.
- **Resource & Lifecycle Determinism**:
  - Setiap `ExoPlayer`, `MediaMetadataRetriever`, `LocationCallback`, `BroadcastReceiver`, dan `CoroutineScope` wajib memiliki jalur pembersihan deterministik (`release()` / `cancel()` / `unregister`) yang terikat Lifecycle.
  - DILARANG menjalankan lebih dari 1 `ExoPlayer` atau memutar video serentak di tampilan grid/daftar.
- **Testability via Abstraction**: Seluruh concurrency coroutine wajib menginjeksikan `DispatcherProvider` agar JVM unit test berjalan deterministik.

---

## 2. Anti-Slop AI Guardrails (ZERO TOLERANCE)
- **No Stub / No Fake Logic**: DILARANG menulis `// TODO: implement later`, `TODO("...")`, `NotImplementedError()`, fungsi kosong (`onClick = {}`), atau data dummy palsu yang disamarkan sebagai fitur selesai.
- **No Silent Error Swallowing**: DILARANG menulis `catch (e: Exception) {}` kosong. Setiap kegagalan jaringan, dekoder, lokasi, atau penyimpanan wajib dicatat secara terstruktur dan dipetakan ke *domain error state*.
- **No Hallucinated APIs**: Verifikasi versi dan artefak di `gradle/libs.versions.toml` sebelum menggunakan API Compose, Material 3 Adaptive, Room, Media3, Coil, MapLibre, atau Play Services Location.
- **No Rigged Tests**: DILARANG membuat tes palsu (`assertTrue(true)`), melemahkan assertion agar tes lulus, atau menonaktifkan tes dengan `@Ignore` untuk menutupi bug.
- **Scoped Diff Discipline & Scoped Git Commits**: Hanya ubah berkas yang relevan dengan Fase aktif. Dilarang memformat ulang atau memodifikasi berkas fase sebelumnya tanpa alasan regresi yang tercatat. Commit hanya file milik fase aktif setelah seluruh Phase Gate lulus.

---

## 3. Mandatory Automated Phase Gate (Before Marking Any Task Done)
Agen WAJIB menjalankan dan melampirkan bukti output nyata dari seluruh gerbang berikut sebelum menyatakan fase selesai:
1. **Build & Static Check**: `./gradlew assembleDebug lintDebug` -> 0 error.
2. **JVM Unit Tests**: `./gradlew testDebugUnitTest` -> 100% PASS.
3. **Redmi Pad 2 On-Device Instrumented Tests**: Jalankan uji instrumented pada perangkat fisik Redmi Pad 2 yang terdeteksi via `adb devices` — baik melalui `./gradlew connectedDebugAndroidTest` maupun alur resmi `verify_phase.ps1` (`assembleDebug assembleDebugAndroidTest` + instalasi berbasis SHA-256 + `adb shell am instrument -w com.pantau.cctv.test/androidx.test.runner.AndroidJUnitRunner` dengan validasi ketat `OK (N tests)`, `N > 0`, 0 failure) dan simpan output ke `docs/evidence/phase-X/instrumented_test.txt`.
4. **Runtime Health & UI Verification Script**: Jalankan `./scripts/verify_phase.ps1 -PhaseName phase-X` (verifikasi `adb devices` & `ro.product.model`, cek logcat crash/ANR, rekam memori via `dumpsys meminfo` & `dumpsys gfxinfo`, ambil screenshot Portrait & Landscape via `adb exec-out screencap` ke folder `docs/evidence/phase-X/`).
5. **Requirement Traceability Check**: Buat tabel pemetaan antara setiap poin prompt fase vs file implementasi vs nama fungsi tes yang memvalidasinya.

Dilarang keras melompat ke fase berikutnya sebelum fase aktif lulus 100% gerbang di atas dan mendapat persetujuan pengguna.
