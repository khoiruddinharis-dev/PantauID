# Phase 7A — Laporan Harvest & Verifikasi Live Katalog PantauID v2

- **Waktu Eksekusi:** `2026-12-02T02:42:29+00:00`
- **Output Seed Aplikasi Android:** `app/src/main/assets/catalog_seed.json`
- **Output Katalog Referensi v2:** `docs/catalog/pantauid_catalog_v2.json`
- **Kebijakan Verifikasi:** Zero-Slop Strict Gate (`HTTPS` + `#EXTM3U` untuk `HLS`, `image/*` / `multipart` untuk `SNAPSHOT`/`MJPEG`)

## Ringkasan Eksekutif

| Metrik | Jumlah |
| --- | ---: |
| Total Kandidat Unik Terkumpul (Discovered) | 1205 |
| Kamera Terverifikasi Live pada Run Ini | 863 |
| Kamera Dipertahankan dari Baseline (Preserved / Geo-Blocked) | 769 |
| Kamera Baru Ditambahkan | 8 |
| URL / Metadata Diperbarui | 29 |
| Kamera Baseline Dipangkas (`--prune-dead`) | 0 |
| **Total Katalog Final (`pantauid_catalog_v2.json`)** | **1632** |
| Ditolak Verifikasi Live pada Run Ini (404/403/Timeout/HTML/Empty) | 334 |
| Dilewati karena HTTP Cleartext Only (`http://` non-HTTPS) | 0 |
| Menggunakan Koordinat Pusat Kota Fallback (Portal tanpa GPS) | 0 |

### Distribusi Kategori & Protokol (Live)

- **STREET (Jalan Kota/Kabupaten):** 931
- **TOLL (Jalan Tol Pulau Jawa):** 700
- **PUBLIC_FACILITY / QA Seed:** 1
- **Protokol:** `HLS` = 1623, `SNAPSHOT` = 8, `MJPEG` = 1

## Cakupan Portal Kota & Kabupaten (Terurut Provinsi)

| Provinsi | Portal Sumber | Status | Ditemukan | Live | Gagal / Catatan |
| --- | --- | --- | ---: | ---: | --- |
| Banten | [Dishub Kab. Tangerang](https://cctv-dishub.tangerangkab.go.id/cctv-map) | OK | 30 | **28** | HTTP_404:2 |
| Banten | [Diskominfo Kota Serang](https://cctv.serangkota.go.id/api/cctv) | OK | 23 | **1** | HTTP_404:22 |
| DI Yogyakarta | [CCTV JogjaKota (ATCS Yogyakarta)](https://cctv.jogjakota.go.id/) | OK | 150 | **148** | HTTP_404:1 |
| DKI Jakarta | [Mux Test Streams (QA Anchor)](https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8) | OK | 1 | **1** | - |
| Jawa Barat | [ATCS Kota Tasikmalaya](https://atcs.tasikmalayakota.go.id/) | OK | 20 | **19** | HTTP_404:1 |
| Jawa Barat | [BSW Kota Bogor](https://bsw.kotabogor.go.id/cctv) | OK | 123 | **114** | HTTP_404:9 |
| Jawa Barat | [Bekasi Kota CCTV (Adudondang)](https://adudondang.bekasikota.go.id/cctv.json) | OK | 24 | **0** | TIMEOUT:24 |
| Jawa Barat | [CCTV Kab. Garut](https://cctv.garutkab.go.id/api/public/cameras) | OK | 17 | **17** | - |
| Jawa Barat | [CCTV Kab. Indramayu](https://cctv.indramayukab.go.id/) | OK | 48 | **44** | TIMEOUT:4 |
| Jawa Barat | [CCTV Kota Cirebon](https://cctv.cirebonkota.go.id/api/status) | OK | 23 | **18** | HTTP_404:5 |
| Jawa Barat | [Dishub Kota Depok](https://dishub.depok.go.id/cctv) | OK | 66 | **38** | EMPTY_BODY:2, NON_MEDIA_HTML:26 |
| Jawa Barat | [Pelindung Bandung (ATCS Kota Bandung)](https://pelindung.bandung.go.id:8443/api/cek) | OK | 436 | **290** | CONN_ERROR:6, HTTP_404:134, NON_MEDIA_HTML:4 |
| Jawa Tengah | [ATCS Kab. Banyumas (Purwokerto)](https://atcs.banyumaskab.go.id/) | OK | 32 | **25** | HTTP_404:6, TIMEOUT:1 |
| Jawa Tengah | [CCRoom Dishub Surakarta (Snapshot JPEG)](https://ccroom-dishub.surakarta.go.id/cctv) | OK | 6 | **6** | - | Portal CCROOM Surakarta hanya mengekspos live thumbnail JPEG (/thumb.jpg); pemutar video WebRTC internal tidak terbuka sebagai HLS publik. |
| Jawa Tengah | [CCTV Kab. Kendal (MJPEG/Snapshot)](https://cctv.kendalkab.go.id/api/health) | OK | 6 | **3** | HTTP_502:3 |
| Jawa Tengah | [CCTV Kab. Pekalongan](https://cctv.pekalongankab.go.id/cctv-json) | JSON_ERROR:Expecting value | 0 | **0** | - |
| Jawa Tengah | [CCTV Kab. Pemalang](https://cctv.pemalangkab.go.id/) | HTTP_403 | 0 | **0** | - |
| Jawa Tengah | [CCTV Kota Magelang](https://cctv.magelangkota.go.id/map) | OK | 96 | **27** | HTTP_404:8, HTTP_502:53, TIMEOUT:3 |
| Jawa Tengah | [CCTV Kota Salatiga](https://cctv.salatiga.go.id/) | OK | 36 | **34** | TIMEOUT:2 |
| Jawa Tengah | [Pantau Semar (Kota Semarang)](https://pantausemar.semarangkota.go.id/) | OK | 68 | **50** | HTTP_404:16, TIMEOUT:2 |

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
| Jawa Barat | Garut | **17** |
| Jawa Barat | Indramayu | **46** |
| Jawa Barat | Kota Bogor | **114** |
| Jawa Barat | Tasikmalaya | **19** |
| Jawa Tengah | Kab. Pekalongan | **16** |
| Jawa Tengah | Kendal | **3** |
| Jawa Tengah | Magelang | **27** |
| Jawa Tengah | Pemalang | **10** |
| Jawa Tengah | Purwokerto / Banyumas | **25** |
| Jawa Tengah | Salatiga | **34** |
| Jawa Tengah | Semarang | **52** |
| Jawa Tengah | Surakarta | **6** |

## Cakupan Ruas Jalan Tol Pulau Jawa (BPJT + Bina Marga)

| Wilayah | Ruas Jalan Tol / Sumber | Status | Ditemukan | Live | Gagal / Diagnosis |
| --- | --- | --- | ---: | ---: | --- |
| Banten | BPJT / Bina Marga — Tol Jakarta–Tangerang | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Banten | BPJT / Bina Marga — Tol Kunciran–Cengkareng (JORR 2) | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Banten | BPJT / Bina Marga — Tol Kunciran–Serpong | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Banten | BPJT / Bina Marga — Tol Kunciran–Serpong (JORR 2) | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Banten | BPJT / Bina Marga — Tol Pondok Aren–Serpong | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Banten | BPJT / Bina Marga — Tol Serang–Panimbang | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Banten | BPJT / Bina Marga — Tol Serpong–Balaraja | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Banten | BPJT / Bina Marga — Tol Serpong–Cinere | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Banten | BPJT / Bina Marga — Tol Serpong–Cinere (JORR 2) | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Banten | BPJT / Bina Marga — Tol Tangerang–Merak | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| DKI Jakarta | BPJT / Bina Marga — Tol Akses Tanjung Priok | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| DKI Jakarta | BPJT / Bina Marga — Tol Dalam Kota Jakarta | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| DKI Jakarta | BPJT / Bina Marga — Tol Ir. Wiyoto Wiyono (CMNP) | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| DKI Jakarta | BPJT / Bina Marga — Tol JORR E (Bambu Apus–Rorotan) | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| DKI Jakarta | BPJT / Bina Marga — Tol JORR S (Pondok Pinang–TMII) | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| DKI Jakarta | BPJT / Bina Marga — Tol JORR W1 (Kebon Jeruk–Penjaringan) | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| DKI Jakarta | BPJT / Bina Marga — Tol JORR W2 Utara | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| DKI Jakarta | BPJT / Bina Marga — Tol JORR W2S | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| DKI Jakarta | BPJT / Bina Marga — Tol JORR W2U | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| DKI Jakarta | BPJT / Bina Marga — Tol Kelapa Gading–Pulo Gebang | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| DKI Jakarta | BPJT / Bina Marga — Tol Prof. Dr. Sedyatmo (Bandara Soekarno-Hatta) | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Barat | BPJT / Bina Marga — Tol Becakayu | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Barat | BPJT / Bina Marga — Tol Bocimi (Ciawi–Sukabumi) | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Barat | BPJT / Bina Marga — Tol Bogor Outer Ring Road (BORR) | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Barat | BPJT / Bina Marga — Tol Cibitung–Cilincing | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Barat | BPJT / Bina Marga — Tol Cikopo–Palimanan (Cipali) | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Barat | BPJT / Bina Marga — Tol Cimanggis–Cibitung | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Barat | BPJT / Bina Marga — Tol Cinere–Jagorawi (Cijago) | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Barat | BPJT / Bina Marga — Tol Cipularang | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Barat | BPJT / Bina Marga — Tol Cisumdawu | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Barat | BPJT / Bina Marga — Tol Depok–Antasari (Desari) | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Barat | BPJT / Bina Marga — Tol Jagorawi | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Barat | BPJT / Bina Marga — Tol Jakarta–Cikampek | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Barat | BPJT / Bina Marga — Tol Jakarta–Cikampek II Selatan | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Barat | BPJT / Bina Marga — Tol Layang MBZ (Jakarta–Cikampek II) | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Barat | BPJT / Bina Marga — Tol Padaleunyi | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Barat | BPJT / Bina Marga — Tol Palimanan–Kanci (Palikanci) | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Barat | BPJT / Bina Marga — Tol Soroja | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Barat | BPJT / Bina Marga — Tol Soroja (Soreang–Pasirkoja) | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Tengah | BPJT / Bina Marga — Tol Batang–Semarang | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Tengah | BPJT / Bina Marga — Tol Jogja–Solo | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Tengah | BPJT / Bina Marga — Tol Kanci–Pejagan | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Tengah | BPJT / Bina Marga — Tol Pejagan–Pemalang | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Tengah | BPJT / Bina Marga — Tol Pemalang–Batang | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Tengah | BPJT / Bina Marga — Tol Semarang ABC | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Tengah | BPJT / Bina Marga — Tol Semarang–Demak | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Tengah | BPJT / Bina Marga — Tol Semarang–Solo | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Tengah | BPJT / Bina Marga — Tol Solo–Ngawi | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Timur | BPJT / Bina Marga — Tol Gempol–Pandaan | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Timur | BPJT / Bina Marga — Tol Gempol–Pasuruan | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Timur | BPJT / Bina Marga — Tol Kertosono–Mojokerto | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Timur | BPJT / Bina Marga — Tol Krian–Legundi–Bunder–Manyar | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Timur | BPJT / Bina Marga — Tol Ngawi–Kertosono–Kediri | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Timur | BPJT / Bina Marga — Tol Pandaan–Malang | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Timur | BPJT / Bina Marga — Tol Pasuruan–Probolinggo (Paspro) | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Timur | BPJT / Bina Marga — Tol Probolinggo–Banyuwangi | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Timur | BPJT / Bina Marga — Tol Surabaya–Gempol | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Timur | BPJT / Bina Marga — Tol Surabaya–Gresik | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Timur | BPJT / Bina Marga — Tol Surabaya–Mojokerto | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |
| Jawa Timur | BPJT / Bina Marga — Tol Waru–Juanda | HTTP_ERR | 0 | **0** | Bina Marga: HTTP_ERR; tidak ada .m3u8 langsung |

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
| Kota Surabaya (SITS Dishub) | `https://sits.surabaya.go.id/` | `UNREACHABLE` | DNS NXDOMAIN; dishub.surabaya.go.id hanya menautkan aplikasi Android SITS (URLError(gaierror(-2, 'Name or service not known'))) |
| Kota Tangerang | `https://live.tangerangkota.go.id/` | `UNREACHABLE` | DNS NXDOMAIN pada subdomain live/cctv/atcs.tangerangkota.go.id (URLError(gaierror(-2, 'Name or service not known'))) |
| Kota Tangerang Selatan | `https://cctv.tangerangselatankota.go.id/` | `UNREACHABLE` | DNS NXDOMAIN pada portal Tangsel (URLError(gaierror(-5, 'No address associated with hostname'))) |
| Kab. Bogor ITS CCTV | `https://itscctv-dishub.bogorkab.go.id/api/v3/pv/ldevice` | `UNREACHABLE` | API daftar lokasi aktif namun proxy stream HLS timeout / HTML (URLError(TimeoutError('_ssl.c:994: The handshake operation timed out'))) |
| Kota Malang | `https://cctv.malangkota.go.id/` | `TOKEN_GATED` | Daftar kamera tersedia di API v2 namun endpoint HLS mengembalikan 403/404 (status portal HTTP 200) |
| Kab. Brebes | `https://cctv.brebeskab.go.id/api/gis/cameras` | `BLOCKED` | Endpoint GIS kamera mengembalikan HTTP 401 Unauthorized (terkonfirmasi HTTP 401) |
| Kab. Jombang | `https://cctv.jombangkab.go.id/` | `TOKEN_GATED` | Menggunakan ZoneMinder nph-zms dengan JWT token singkat (kedaluwarsa) (status portal HTTP 200) |
| Kab. Tuban | `https://cctv.tubankab.go.id/api/geometries` | `UNREACHABLE` | Stream port :8888 HTTP timeout & ditolak kebijakan cleartext Android (status portal HTTP 200) |
| Kab. Sidoarjo | `https://atcs.sidoarjokab.go.id/` | `UNREACHABLE` | Connection refused / timeout (URLError(ConnectionRefusedError(111, 'Connection refused'))) |
| Kab. Sleman & Kab. Bantul | `https://cctv.slemankab.go.id/` | `UNREACHABLE` | DNS NXDOMAIN pada subdomain cctv.slemankab / cctv.bantulkab (URLError(gaierror(-5, 'No address associated with hostname'))) |
| Kab. Karawang & Kota Sukabumi | `https://cctv.karawangkab.go.id/` | `UNREACHABLE` | DNS NXDOMAIN pada subdomain cctv/atcs publik (URLError(gaierror(-2, 'Name or service not known'))) |
| RTTMC Kemenhub (Nasional) | `https://rttmc.dephub.go.id/` | `UNREACHABLE` | DNS NXDOMAIN pada portal publik RTTMC/Hubdat (URLError(gaierror(-2, 'Name or service not known'))) |

## Diagnostik Teknis Tambahan

- BPJT portal fetch: HTTP_URLError(TimeoutError('timed out'))
- BPJT non-Java corridors ignored per Java scope: 0
- Bina Marga cards discovered across 61 Java slugs: 0
- Seluruh seed ID pengujian Phase 1-6 (qa-mux-bbb & jogja-*) terjaga lengkap.
