# Phase 7A — Laporan Harvest & Verifikasi Live Katalog PantauID v2

- **Waktu Eksekusi:** `2026-12-02T09:34:58+07:00`
- **Output Seed Aplikasi Android:** `app\src\main\assets\catalog_seed.json`
- **Output Katalog Referensi v2:** `docs\catalog\pantauid_catalog_v2.json`
- **Kebijakan Verifikasi:** Zero-Slop Strict Gate (`HTTPS` + `#EXTM3U` untuk `HLS`, `image/*` / `multipart` untuk `SNAPSHOT`/`MJPEG`)

## Ringkasan Eksekutif

| Metrik | Jumlah |
| --- | ---: |
| Total Kandidat Unik Terkumpul (Discovered) | 2425 |
| Kamera Terverifikasi Live pada Run Ini | 1585 |
| Kamera Dipertahankan dari Baseline (Preserved / Geo-Blocked) | 40 |
| Kamera Baru Ditambahkan | 118 |
| URL / Metadata Diperbarui | 361 |
| Kamera Baseline Dipangkas (`--prune-dead`) | 0 |
| **Total Katalog Final (`pantauid_catalog_v2.json`)** | **1625** |
| Ditolak Verifikasi Live pada Run Ini (404/403/Timeout/HTML/Empty) | 965 |
| Dilewati karena HTTP Cleartext Only (`http://` non-HTTPS) | 47 |
| Menggunakan Koordinat Pusat Kota Fallback (Portal tanpa GPS) | 23 |

### Distribusi Kategori & Protokol (Live)

- **STREET (Jalan Kota/Kabupaten):** 924
- **TOLL (Jalan Tol Pulau Jawa):** 700
- **PUBLIC_FACILITY / QA Seed:** 1
- **Protokol:** `HLS` = 1616, `SNAPSHOT` = 8, `MJPEG` = 1

## Cakupan Portal Kota & Kabupaten (Terurut Provinsi)

| Provinsi | Portal Sumber | Status | Ditemukan | Live | Gagal / Catatan |
| --- | --- | --- | ---: | ---: | --- |
| Banten | [Dishub Kab. Tangerang](https://cctv-dishub.tangerangkab.go.id/cctv-map) | OK | 30 | **27** | HTTP_404:3 |
| Banten | [Diskominfo Kota Serang](https://cctv.serangkota.go.id/api/cctv) | OK | 23 | **7** | HTTP_404:16 |
| DI Yogyakarta | [CCTV JogjaKota (ATCS Yogyakarta)](https://cctv.jogjakota.go.id/) | OK | 150 | **148** | HTTP_404:1 |
| DKI Jakarta | [Mux Test Streams (QA Anchor)](https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8) | OK | 1 | **1** | - |
| Jawa Barat | [ATCS Kota Tasikmalaya](https://atcs.tasikmalayakota.go.id/) | OK | 20 | **19** | HTTP_404:1 |
| Jawa Barat | [BSW Kota Bogor](https://bsw.kotabogor.go.id/cctv) | OK | 123 | **114** | HTTP_404:9 |
| Jawa Barat | [Bekasi Kota CCTV (Adudondang)](https://adudondang.bekasikota.go.id/cctv.json) | OK | 24 | **24** | - |
| Jawa Barat | [CCTV Kab. Garut](https://cctv.garutkab.go.id/api/public/cameras) | OK | 16 | **16** | - |
| Jawa Barat | [CCTV Kab. Indramayu](https://cctv.indramayukab.go.id/) | OK | 48 | **43** | HTTP_500:1, TIMEOUT:4 |
| Jawa Barat | [CCTV Kota Cirebon](https://cctv.cirebonkota.go.id/api/status) | OK | 23 | **18** | HTTP_404:5 |
| Jawa Barat | [Dishub Kota Depok](https://dishub.depok.go.id/cctv) | OK | 66 | **38** | EMPTY_BODY:2, NON_MEDIA_HTML:26 |
| Jawa Barat | [Pelindung Bandung (ATCS Kota Bandung)](https://pelindung.bandung.go.id:8443/api/cek) | OK | 436 | **290** | CONN_ERROR:6, HTTP_404:134, NON_MEDIA_HTML:4 |
| Jawa Tengah | [ATCS Kab. Banyumas (Purwokerto)](https://atcs.banyumaskab.go.id/) | OK | 32 | **17** | HTTP_404:6, TIMEOUT:9 |
| Jawa Tengah | [CCRoom Dishub Surakarta (Snapshot JPEG)](https://ccroom-dishub.surakarta.go.id/cctv) | OK | 6 | **6** | - | Portal CCROOM Surakarta hanya mengekspos live thumbnail JPEG (/thumb.jpg); pemutar video WebRTC internal tidak terbuka sebagai HLS publik. |
| Jawa Tengah | [CCTV Kab. Kendal (MJPEG/Snapshot)](https://cctv.kendalkab.go.id/api/health) | OK | 6 | **3** | HTTP_502:3 |
| Jawa Tengah | [CCTV Kab. Pekalongan](https://cctv.pekalongankab.go.id/cctv-json) | OK | 16 | **16** | - |
| Jawa Tengah | [CCTV Kab. Pemalang](https://cctv.pemalangkab.go.id/) | OK | 15 | **10** | HTTP_404:5 |
| Jawa Tengah | [CCTV Kota Magelang](https://cctv.magelangkota.go.id/map) | OK | 96 | **27** | HTTP_404:8, HTTP_502:53, TIMEOUT:3 |
| Jawa Tengah | [CCTV Kota Salatiga](https://cctv.salatiga.go.id/) | OK | 36 | **34** | TIMEOUT:2 |
| Jawa Tengah | [Pantau Semar (Kota Semarang)](https://pantausemar.semarangkota.go.id/) | OK | 68 | **52** | HTTP_404:16 |

### Jumlah Kamera Live per Kota/Kabupaten (Non-Tol)

| Provinsi | Kota / Kabupaten | Jumlah Live |
| --- | --- | ---: |
| Banten | Kab. Tangerang | **30** |
| Banten | Serang | **7** |
| DI Yogyakarta | Yogyakarta | **148** |
| DKI Jakarta | Jakarta | **1** |
| Jawa Barat | Bandung | **297** |
| Jawa Barat | Bekasi | **24** |
| Jawa Barat | Cirebon | **18** |
| Jawa Barat | Depok | **38** |
| Jawa Barat | Garut | **16** |
| Jawa Barat | Indramayu | **44** |
| Jawa Barat | Kota Bogor | **114** |
| Jawa Barat | Tasikmalaya | **19** |
| Jawa Tengah | Kab. Pekalongan | **16** |
| Jawa Tengah | Kendal | **3** |
| Jawa Tengah | Magelang | **27** |
| Jawa Tengah | Pemalang | **10** |
| Jawa Tengah | Purwokerto / Banyumas | **20** |
| Jawa Tengah | Salatiga | **34** |
| Jawa Tengah | Semarang | **53** |
| Jawa Tengah | Surakarta | **6** |

## Cakupan Ruas Jalan Tol Pulau Jawa (BPJT + Bina Marga)

| Wilayah | Ruas Jalan Tol / Sumber | Status | Ditemukan | Live | Gagal / Diagnosis |
| --- | --- | --- | ---: | ---: | --- |
| Banten | BPJT / Bina Marga — Tol Jakarta–Tangerang | OK | 22 | **11** | EMPTY_BODY:6, HTTP_502:5 |
| Banten | BPJT / Bina Marga — Tol Kunciran–Cengkareng (JORR 2) | OK | 8 | **3** | EMPTY_BODY:3, HTTP_502:2 |
| Banten | BPJT / Bina Marga — Tol Kunciran–Serpong (JORR 2) | OK | 16 | **8** | EMPTY_BODY:7, HTTP_502:1 |
| Banten | BPJT / Bina Marga — Tol Serang–Panimbang | OK | 13 | **13** | - |
| Banten | BPJT / Bina Marga — Tol Serpong–Balaraja | OK | 56 | **55** | TIMEOUT:1 |
| Banten | BPJT / Bina Marga — Tol Serpong–Cinere (JORR 2) | OK | 6 | **2** | EMPTY_BODY:2, HTTP_502:1, TIMEOUT:1 |
| DKI Jakarta | BPJT / Bina Marga — Tol Akses Tanjung Priok | OK | 31 | **31** | - |
| DKI Jakarta | BPJT / Bina Marga — Tol Dalam Kota Jakarta | OK | 42 | **21** | EMPTY_BODY:13, HTTP_502:8 |
| DKI Jakarta | BPJT / Bina Marga — Tol Ir. Wiyoto Wiyono (CMNP) | OK | 3 | **3** | - |
| DKI Jakarta | BPJT / Bina Marga — Tol JORR E (Bambu Apus–Rorotan) | OK | 46 | **22** | EMPTY_BODY:22, HTTP_502:1, TIMEOUT:1 |
| DKI Jakarta | BPJT / Bina Marga — Tol JORR S (Pondok Pinang–TMII) | OK | 46 | **45** | HTTP_404:1 |
| DKI Jakarta | BPJT / Bina Marga — Tol JORR W1 (Kebon Jeruk–Penjaringan) | OK | 7 | **6** | HTTP_404:1 |
| DKI Jakarta | BPJT / Bina Marga — Tol JORR W2S | OK | 14 | **7** | EMPTY_BODY:5, HTTP_502:2 |
| DKI Jakarta | BPJT / Bina Marga — Tol JORR W2U | OK | 22 | **11** | EMPTY_BODY:10, HTTP_502:1 |
| DKI Jakarta | BPJT / Bina Marga — Tol Kelapa Gading–Pulo Gebang | OK | 8 | **8** | - |
| DKI Jakarta | BPJT / Bina Marga — Tol Prof. Dr. Sedyatmo (Bandara Soekarno-Hatta) | OK | 30 | **14** | EMPTY_BODY:14, HTTP_502:2 |
| Jawa Barat | BPJT / Bina Marga — Tol Becakayu | OK | 10 | **7** | HTTP_404:3 |
| Jawa Barat | BPJT / Bina Marga — Tol Bocimi (Ciawi–Sukabumi) | OK | 12 | **12** | - |
| Jawa Barat | BPJT / Bina Marga — Tol Bogor Outer Ring Road (BORR) | OK | 12 | **6** | EMPTY_BODY:5, HTTP_502:1 |
| Jawa Barat | BPJT / Bina Marga — Tol Cibitung–Cilincing | OK | 23 | **22** | HTTP_404:1 |
| Jawa Barat | BPJT / Bina Marga — Tol Cikopo–Palimanan (Cipali) | OK | 20 | **14** | HTTP_404:6 |
| Jawa Barat | BPJT / Bina Marga — Tol Cimanggis–Cibitung | OK | 21 | **21** | - |
| Jawa Barat | BPJT / Bina Marga — Tol Cinere–Jagorawi (Cijago) | OK | 4 | **4** | - |
| Jawa Barat | BPJT / Bina Marga — Tol Cipularang | OK | 42 | **16** | EMPTY_BODY:22, HTTP_502:3, TIMEOUT:1 |
| Jawa Barat | BPJT / Bina Marga — Tol Jagorawi | OK | 48 | **24** | EMPTY_BODY:8, HTTP_502:16 |
| Jawa Barat | BPJT / Bina Marga — Tol Jakarta–Cikampek | OK | 132 | **63** | EMPTY_BODY:50, HTTP_502:18, TIMEOUT:1 |
| Jawa Barat | BPJT / Bina Marga — Tol Layang MBZ (Jakarta–Cikampek II) | OK | 106 | **52** | EMPTY_BODY:44, HTTP_502:10 |
| Jawa Barat | BPJT / Bina Marga — Tol Padaleunyi | OK | 20 | **8** | EMPTY_BODY:6, HTTP_502:6 |
| Jawa Barat | BPJT / Bina Marga — Tol Palimanan–Kanci (Palikanci) | OK | 18 | **8** | EMPTY_BODY:7, HTTP_502:2, TIMEOUT:1 |
| Jawa Tengah | BPJT / Bina Marga — Tol Batang–Semarang | OK | 34 | **17** | EMPTY_BODY:16, HTTP_502:1 |
| Jawa Tengah | BPJT / Bina Marga — Tol Jogja–Solo | OK | 16 | **8** | EMPTY_BODY:7, HTTP_502:1 |
| Jawa Tengah | BPJT / Bina Marga — Tol Pejagan–Pemalang | OK | 40 | **35** | HTTP_404:5 |
| Jawa Tengah | BPJT / Bina Marga — Tol Pemalang–Batang | OK | 6 | **6** | - |
| Jawa Tengah | BPJT / Bina Marga — Tol Semarang ABC | OK | 26 | **26** | - |
| Jawa Tengah | BPJT / Bina Marga — Tol Semarang–Solo | OK | 6 | **3** | EMPTY_BODY:3 |
| Jawa Tengah | BPJT / Bina Marga — Tol Solo–Ngawi | OK | 34 | **16** | EMPTY_BODY:17, TIMEOUT:1 |
| Jawa Timur | BPJT / Bina Marga — Tol Kertosono–Mojokerto | OK | 6 | **6** | - |
| Jawa Timur | BPJT / Bina Marga — Tol Krian–Legundi–Bunder–Manyar | OK | 1 | **1** | HTML_PLAYER_PAGE:54 |
| Jawa Timur | BPJT / Bina Marga — Tol Ngawi–Kertosono–Kediri | OK | 16 | **8** | EMPTY_BODY:8 |
| Jawa Timur | BPJT / Bina Marga — Tol Pasuruan–Probolinggo (Paspro) | OK | 25 | **24** | HTTP_404:1, UNSUPPORTED_URL:47 |
| Jawa Timur | BPJT / Bina Marga — Tol Probolinggo–Banyuwangi | OK | 7 | **1** | EMPTY_BODY:4, HTTP_502:1, TIMEOUT:1 |
| Jawa Timur | BPJT / Bina Marga — Tol Surabaya–Gempol | OK | 10 | **5** | HTTP_404:5 |
| Jawa Timur | BPJT / Bina Marga — Tol Waru–Juanda | OK | 2 | **2** | - |
| Banten | BPJT / Bina Marga — Tol Kunciran–Serpong | OK | 0 | **0** | HTML_WRAPPER_OR_AUTH:2 |
| Banten | BPJT / Bina Marga — Tol Pondok Aren–Serpong | OK | 23 | **0** | HTTP_404:23 |
| Banten | BPJT / Bina Marga — Tol Serpong–Cinere | OK | 17 | **0** | EMPTY_BODY:2, HTML_WRAPPER_OR_AUTH:1 (HTTP-only skipped: 15) |
| Banten | BPJT / Bina Marga — Tol Tangerang–Merak | OK | 16 | **0** | TIMEOUT:16 |
| DKI Jakarta | BPJT / Bina Marga — Tol JORR W2 Utara | OK | 0 | **0** | HTML_WRAPPER_OR_AUTH:5 |
| Jawa Barat | BPJT / Bina Marga — Tol Cisumdawu | OK | 0 | **0** | UNSUPPORTED_URL:5 |
| Jawa Barat | BPJT / Bina Marga — Tol Depok–Antasari (Desari) | OK | 3 | **0** | DNS_ERROR:3 |
| Jawa Barat | BPJT / Bina Marga — Tol Jakarta–Cikampek II Selatan | OK | 4 | **0** | EMPTY_BODY:2, TIMEOUT:2 |
| Jawa Barat | BPJT / Bina Marga — Tol Soroja | OK | 0 | **0** | UNSUPPORTED_URL:4 |
| Jawa Barat | BPJT / Bina Marga — Tol Soroja (Soreang–Pasirkoja) | OK | 1 | **0** | TIMEOUT:1, UNSUPPORTED_URL:4 |
| Jawa Tengah | BPJT / Bina Marga — Tol Kanci–Pejagan | OK | 0 | **0** | HTML_WRAPPER_OR_AUTH:28 |
| Jawa Tengah | BPJT / Bina Marga — Tol Semarang–Demak | OK | 32 | **0** | HTML_WRAPPER_OR_AUTH:3 (HTTP-only skipped: 32) |
| Jawa Timur | BPJT / Bina Marga — Tol Gempol–Pandaan | OK | 4 | **0** | EMPTY_BODY:3, HTTP_502:1 |
| Jawa Timur | BPJT / Bina Marga — Tol Gempol–Pasuruan | OK | 16 | **0** | EMPTY_BODY:14, HTTP_502:2 |
| Jawa Timur | BPJT / Bina Marga — Tol Pandaan–Malang | OK | 4 | **0** | EMPTY_BODY:3, HTTP_502:1 |
| Jawa Timur | BPJT / Bina Marga — Tol Surabaya–Gresik | OK | 0 | **0** | HTML_WRAPPER_OR_AUTH:27 |
| Jawa Timur | BPJT / Bina Marga — Tol Surabaya–Mojokerto | OK | 3 | **0** | EMPTY_BODY:3 |

### Rekap Kamera Live per Nama Ruas Tol (`tollRoadName`)

| Nama Ruas Tol | Kamera Live |
| --- | ---: |
| Tol Jakarta–Cikampek | **65** |
| Tol Serpong–Balaraja | **56** |
| Tol Layang MBZ (Jakarta–Cikampek II) | **53** |
| Tol JORR S (Pondok Pinang–TMII) | **45** |
| Tol Pejagan–Pemalang | **35** |
| Tol Akses Tanjung Priok | **31** |
| Tol Semarang ABC | **26** |
| Tol Jagorawi | **24** |
| Tol Pasuruan–Probolinggo (Paspro) | **24** |
| Tol JORR E (Bambu Apus–Rorotan) | **23** |
| Tol Cibitung–Cilincing | **22** |
| Tol Cimanggis–Cibitung | **21** |
| Tol Dalam Kota Jakarta | **21** |
| Tol Cipularang | **18** |
| Tol Batang–Semarang | **17** |
| Tol Solo–Ngawi | **16** |
| Tol Cikopo–Palimanan (Cipali) | **14** |
| Tol Prof. Dr. Sedyatmo (Bandara Soekarno-Hatta) | **14** |
| Tol Tangerang–Merak | **14** |
| Tol Serang–Panimbang | **13** |
| Tol Bocimi (Ciawi–Sukabumi) | **12** |
| Tol JORR W2U | **11** |
| Tol Jakarta–Tangerang | **11** |
| Tol Padaleunyi | **10** |
| Tol Jogja–Solo | **8** |
| Tol Kelapa Gading–Pulo Gebang | **8** |
| Tol Kunciran–Serpong (JORR 2) | **8** |
| Tol Ngawi–Kertosono–Kediri | **8** |
| Tol Palimanan–Kanci (Palikanci) | **8** |
| Tol Becakayu | **7** |
| Tol JORR W2S | **7** |
| Tol Bogor Outer Ring Road (BORR) | **6** |
| Tol JORR W1 (Kebon Jeruk–Penjaringan) | **6** |
| Tol Kertosono–Mojokerto | **6** |
| Tol Pemalang–Batang | **6** |
| Tol Surabaya–Gempol | **5** |
| Tol Cinere–Jagorawi (Cijago) | **4** |
| Tol Kunciran–Cengkareng (JORR 2) | **4** |
| Tol Ir. Wiyoto Wiyono (CMNP) | **3** |
| Tol Semarang–Solo | **3** |
| Tol Serpong–Cinere (JORR 2) | **2** |
| Tol Waru–Juanda | **2** |
| Tol Gempol–Pasuruan | **1** |
| Tol Krian–Legundi–Bunder–Manyar | **1** |
| Tol Probolinggo–Banyuwangi | **1** |

## Portal / Ruas Tidak Tersedia, Terblokir, atau Token-Gated (Dilaporkan Apa Adanya)

| Daerah / Portal | URL Diuji | Status | Diagnosis Nyata |
| --- | --- | --- | --- |
| DKI Jakarta SmartCity | `https://smartcity.jakarta.go.id/cctv` | `BLOCKED` | Mengembalikan halaman 'Akses Dibatasi' tanpa feed publik (terkonfirmasi HTTP 200: Akses Dibatasi) |
| Jakarta Balitower CCTV | `https://cctv.balitower.co.id/` | `UNREACHABLE` | Koneksi timeout saat diakses dari luar jaringan internal (URLError(TimeoutError('timed out'))) |
| Kota Surabaya (SITS Dishub) | `https://sits.surabaya.go.id/` | `UNREACHABLE` | DNS NXDOMAIN; dishub.surabaya.go.id hanya menautkan aplikasi Android SITS (terkonfirmasi: DNS_ERROR) |
| Kota Tangerang | `https://live.tangerangkota.go.id/` | `UNREACHABLE` | DNS NXDOMAIN pada subdomain live/cctv/atcs.tangerangkota.go.id (terkonfirmasi: DNS_ERROR) |
| Kota Tangerang Selatan | `https://cctv.tangerangselatankota.go.id/` | `UNREACHABLE` | DNS NXDOMAIN pada portal Tangsel (terkonfirmasi: DNS_ERROR) |
| Kab. Bogor ITS CCTV | `https://itscctv-dishub.bogorkab.go.id/api/v3/pv/ldevice` | `BLOCKED` | API daftar lokasi aktif namun proxy stream HLS timeout / HTML (terkonfirmasi HTTP 401) |
| Kota Malang | `https://cctv.malangkota.go.id/` | `TOKEN_GATED` | Daftar kamera tersedia di API v2 namun endpoint HLS mengembalikan 403/404 (status portal HTTP 200) |
| Kab. Brebes | `https://cctv.brebeskab.go.id/api/gis/cameras` | `BLOCKED` | Endpoint GIS kamera mengembalikan HTTP 401 Unauthorized (terkonfirmasi HTTP 401) |
| Kab. Jombang | `https://cctv.jombangkab.go.id/` | `TOKEN_GATED` | Menggunakan ZoneMinder nph-zms dengan JWT token singkat (kedaluwarsa) (status portal HTTP 200) |
| Kab. Tuban | `https://cctv.tubankab.go.id/api/geometries` | `UNREACHABLE` | Stream port :8888 HTTP timeout & ditolak kebijakan cleartext Android (status portal HTTP 200) |
| Kab. Sidoarjo | `https://atcs.sidoarjokab.go.id/` | `UNREACHABLE` | Connection refused / timeout (URLError(ConnectionRefusedError(10061, 'No connection could be made because the target machine actively refused it', None, 10061, None))) |
| Kab. Sleman & Kab. Bantul | `https://cctv.slemankab.go.id/` | `UNREACHABLE` | DNS NXDOMAIN pada subdomain cctv.slemankab / cctv.bantulkab (terkonfirmasi: DNS_ERROR) |
| Kab. Karawang & Kota Sukabumi | `https://cctv.karawangkab.go.id/` | `UNREACHABLE` | DNS NXDOMAIN pada subdomain cctv/atcs publik (terkonfirmasi: DNS_ERROR) |
| RTTMC Kemenhub (Nasional) | `https://rttmc.dephub.go.id/` | `UNREACHABLE` | DNS NXDOMAIN pada portal publik RTTMC/Hubdat (terkonfirmasi: DNS_ERROR) |

## Diagnostik Teknis Tambahan

- BPJT portal fetch: OK (1530 raw records)
- BPJT non-Java corridors ignored per Java scope: 437
- Bina Marga cards discovered across 61 Java slugs: 907
- Seluruh seed ID pengujian Phase 1-6 (qa-mux-bbb & jogja-*) terjaga lengkap.
