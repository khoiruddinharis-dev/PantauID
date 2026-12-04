# Phase 7A — Laporan Harvest & Verifikasi Live Katalog PantauID v2

- **Waktu Eksekusi:** `2026-12-04T16:59:22+07:00`
- **Output Seed Aplikasi Android:** `app\src\main\assets\catalog_seed.json`
- **Output Katalog Referensi v2:** `docs\catalog\pantauid_catalog_v2.json`
- **Kebijakan Verifikasi:** Zero-Slop Strict Gate (`HTTPS` + `#EXTM3U` untuk `HLS`, `image/*` / `multipart` untuk `SNAPSHOT`/`MJPEG`)

## Ringkasan Eksekutif

| Metrik | Jumlah |
| --- | ---: |
| Total Kandidat Unik Terkumpul (Discovered) | 2400 |
| Kamera Terverifikasi Live pada Run Ini | 1651 |
| Kamera Dipertahankan dari Baseline (Preserved / Geo-Blocked) | 238 |
| Kamera Baru Ditambahkan | 9 |
| URL / Metadata Diperbarui | 2 |
| Kamera Baseline Dipangkas (`--prune-dead`) | 0 |
| **Total Katalog Final (`pantauid_catalog_v2.json`)** | **1889** |
| Ditolak Verifikasi Live pada Run Ini (404/403/Timeout/HTML/Empty) | 1210 |
| Dilewati karena HTTP Cleartext Only (`http://` non-HTTPS) | 47 |
| Menggunakan Koordinat Pusat Kota Fallback (Portal tanpa GPS) | 0 |

### Distribusi Kategori & Protokol (Live)

- **STREET (Jalan Kota/Kabupaten):** 1154
- **TOLL (Jalan Tol Pulau Jawa):** 734
- **PUBLIC_FACILITY / QA Seed:** 1
- **Protokol:** `HLS` = 1880, `SNAPSHOT` = 8, `MJPEG` = 1

## Cakupan Portal Kota & Kabupaten (Terurut Provinsi)

| Provinsi | Portal Sumber | Status | Ditemukan | Live | Gagal / Catatan |
| --- | --- | --- | ---: | ---: | --- |
| Banten | [CCTV Kab. Lebak](https://cctv.lebakkab.go.id/api/public/cameras) | OK | 15 | **7** | TIMEOUT:8 |
| Banten | [Dishub Kab. Tangerang](https://cctv-dishub.tangerangkab.go.id/cctv-map) | OK | 30 | **30** | - |
| Banten | [Diskominfo Kota Serang](https://cctv.serangkota.go.id/api/cctv) | OK | 23 | **7** | HTTP_404:16 |
| DI Yogyakarta | [CCTV / ATCS Kab. Bantul](https://cctv.bantulkab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.bantulkab.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')); https://atcs.bantulkab.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')) |
| DI Yogyakarta | [CCTV / ATCS Kab. Sleman](https://cctv.slemankab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.slemankab.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')); https://atcs.slemankab.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')) |
| DI Yogyakarta | [CCTV JogjaKota (ATCS Yogyakarta)](https://cctv.jogjakota.go.id/) | OK | 152 | **151** | - |
| DI Yogyakarta | [CCTV Kab. Gunungkidul](https://cctv.gunungkidulkab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.gunungkidulkab.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')) |
| DI Yogyakarta | [CCTV Kab. Kulon Progo](https://cctv.kulonprogokab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.kulonprogokab.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')) |
| DKI Jakarta | [Mux Test Streams (QA Anchor)](https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8) | OK | 1 | **1** | - |
| Jawa Barat | [ATCS Kota Tasikmalaya](https://atcs.tasikmalayakota.go.id/) | OK | 20 | **19** | HTTP_404:1 |
| Jawa Barat | [BSW Kota Bogor](https://bsw.kotabogor.go.id/cctv) | URLError(TimeoutError('_ssl.c:1129: The handshake operation timed out')) | 0 | **0** | - |
| Jawa Barat | [Bekasi Kota CCTV (Adudondang)](https://adudondang.bekasikota.go.id/cctv.json) | OK | 24 | **24** | - |
| Jawa Barat | [CCTV / ATCS Kota Cimahi](https://cctv.cimahikota.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.cimahikota.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')); https://atcs.cimahikota.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')) |
| Jawa Barat | [CCTV Kab. Ciamis](https://cctv.ciamiskab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.ciamiskab.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')) |
| Jawa Barat | [CCTV Kab. Cianjur](https://cctv.cianjurkab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.cianjurkab.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')) |
| Jawa Barat | [CCTV Kab. Garut](https://cctv.garutkab.go.id/api/public/cameras) | JSON_ERROR:Expecting value | 0 | **0** | - |
| Jawa Barat | [CCTV Kab. Indramayu](https://cctv.indramayukab.go.id/) | OK | 55 | **48** | TIMEOUT:7 |
| Jawa Barat | [CCTV Kab. Kuningan](https://cctv.kuningankab.go.id/) | OK | 2 | **0** | HTTP_404:2 |
| Jawa Barat | [CCTV Kab. Majalengka](https://cctv.majalengkakab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.majalengkakab.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')) |
| Jawa Barat | [CCTV Kab. Pangandaran](https://cctv.pangandarankab.go.id/) | BLOCKED | 0 | **0** | - | https://cctv.pangandarankab.go.id/: HTTP_403 |
| Jawa Barat | [CCTV Kab. Sumedang](https://cctv.sumedangkab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.sumedangkab.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')) |
| Jawa Barat | [CCTV Kota / Kab. Sukabumi](https://cctv.sukabumikota.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.sukabumikota.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')); https://cctv.sukabumikab.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')) |
| Jawa Barat | [CCTV Kota Cirebon](https://cctv.cirebonkota.go.id/api/status) | OK | 18 | **18** | - |
| Jawa Barat | [Dishub Kota Depok](https://dishub.depok.go.id/cctv) | OK | 66 | **39** | EMPTY_BODY:2, NON_MEDIA_HTML:25 |
| Jawa Barat | [Pelindung Bandung (ATCS Kota Bandung)](https://pelindung.bandung.go.id:8443/api/cek) | OK | 436 | **304** | CONN_ERROR:6, HTTP_404:120, NON_MEDIA_HTML:4 |
| Jawa Tengah | [ATCS Kab. Banyumas (Purwokerto)](https://atcs.banyumaskab.go.id/) | OK | 32 | **19** | HTTP_404:6, TIMEOUT:7 |
| Jawa Tengah | [CCRoom Dishub Surakarta (Snapshot JPEG)](https://ccroom-dishub.surakarta.go.id/cctv) | OK | 6 | **6** | - | Portal CCROOM Surakarta hanya mengekspos live thumbnail JPEG (/thumb.jpg); pemutar video WebRTC internal tidak terbuka sebagai HLS publik. |
| Jawa Tengah | [CCTV Kab. Boyolali](https://cctv.boyolali.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.boyolali.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')) |
| Jawa Tengah | [CCTV Kab. Cilacap](https://cctv.cilacapkab.go.id/) | BLOCKED | 0 | **0** | - | https://cctv.cilacapkab.go.id/: HTTP_403 |
| Jawa Tengah | [CCTV Kab. Kebumen](https://cctv.kebumenkab.go.id/) | OK | 24 | **0** | EMPTY_BODY:24 |
| Jawa Tengah | [CCTV Kab. Kendal (MJPEG/Snapshot)](https://cctv.kendalkab.go.id/api/health) | OK | 6 | **3** | HTTP_502:3 |
| Jawa Tengah | [CCTV Kab. Klaten](https://cctv.klatenkab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.klatenkab.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')) |
| Jawa Tengah | [CCTV Kab. Kudus](https://cctv.kuduskab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.kuduskab.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')) |
| Jawa Tengah | [CCTV Kab. Pekalongan](https://cctv.pekalongankab.go.id/cctv-json) | OK | 16 | **16** | - |
| Jawa Tengah | [CCTV Kab. Pemalang](https://cctv.pemalangkab.go.id/) | OK | 15 | **11** | HTTP_404:4 |
| Jawa Tengah | [CCTV Kab. Sragen](https://cctv.sragenkab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.sragenkab.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')) |
| Jawa Tengah | [CCTV Kab. Sukoharjo](https://cctv.sukoharjokab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.sukoharjokab.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')) |
| Jawa Tengah | [CCTV Kota / Kab. Tegal](https://cctv.tegalkota.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.tegalkota.go.id/: URLError(TimeoutError('timed out')); https://cctv.tegalkab.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')) |
| Jawa Tengah | [CCTV Kota Magelang](https://cctv.magelangkota.go.id/map) | OK | 96 | **74** | HTTP_404:14, TIMEOUT:3 |
| Jawa Tengah | [CCTV Kota Pekalongan](https://cctv.pekalongankota.go.id/) | OK | 57 | **44** | HTTP_503:13 |
| Jawa Tengah | [CCTV Kota Salatiga](https://cctv.salatiga.go.id/) | OK | 36 | **22** | TIMEOUT:14 |
| Jawa Tengah | [Dishub Prov. Jawa Tengah (Pantau Lalu Lintas)](https://dishub.jatengprov.go.id/) | UNREACHABLE | 0 | **0** | - | https://dishub.jatengprov.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')); https://cctv.jatengprov.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')) |
| Jawa Tengah | [Pantau Semar (Kota Semarang)](https://pantausemar.semarangkota.go.id/) | OK | 68 | **52** | HTTP_404:16 |
| Jawa Timur | [ATCS / CCTV Kab. Sidoarjo](https://cctv.sidoarjokab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.sidoarjokab.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')); https://atcs.sidoarjokab.go.id/: URLError(ConnectionRefusedError(10061, 'No connection could be made because the target machine actively refused it', None, 10061, None)) |
| Jawa Timur | [ATCS / CCTV Kota Malang](https://cctv.malangkota.go.id/) | HTML_ONLY | 0 | **0** | HTTP_403:250 | https://atcs.malangkota.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')) |
| Jawa Timur | [CCTV / ATCS Kab. Gresik](https://cctvkanjeng.gresikkab.go.id/) | HTML_ONLY | 0 | **81** | HTTP_404:5 | https://atcs.gresikkab.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')) |
| Jawa Timur | [CCTV / ATCS Kota Batu](https://cctv.batukota.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.batukota.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')); https://atcs.batukota.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')) |
| Jawa Timur | [CCTV Kab. Banyuwangi](https://cctv.banyuwangikab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.banyuwangikab.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')); https://atcs.banyuwangikab.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')) |
| Jawa Timur | [CCTV Kab. Bojonegoro](https://cctv.bojonegorokab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.bojonegorokab.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')) |
| Jawa Timur | [CCTV Kab. Jember](https://cctv.jemberkab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.jemberkab.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')); https://atcs.jemberkab.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')) |
| Jawa Timur | [CCTV Kab. Lamongan](https://cctv.lamongankab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.lamongankab.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')) |
| Jawa Timur | [CCTV Kab. Tuban](https://cctv.tubankab.go.id/) | HTML_ONLY | 0 | **0** | - |
| Jawa Timur | [CCTV Kota / Kab. Blitar](https://cctv.blitarkota.go.id/) | OK | 1 | **0** | HTTP_404:1 | https://cctv.blitarkab.go.id/: URLError(SSLError(1, '[SSL: TLSV1_UNRECOGNIZED_NAME] tlsv1 unrecognized name (_ssl.c:1147)')) |
| Jawa Timur | [CCTV Kota / Kab. Kediri](https://cctv.kedirikota.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.kedirikota.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')); https://atcs.kedirikab.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')) |
| Jawa Timur | [CCTV Kota / Kab. Mojokerto](https://cctv.mojokertokota.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.mojokertokota.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')); https://cctv.mojokertokab.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')) |
| Jawa Timur | [CCTV Kota / Kab. Pasuruan](https://cctv.pasuruankota.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.pasuruankota.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')); https://cctv.pasuruankab.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')) |
| Jawa Timur | [SITS Dishub Kota Surabaya](https://sits.surabaya.go.id/) | UNREACHABLE | 0 | **0** | - | https://sits.surabaya.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')); https://cctv.surabaya.go.id/: URLError(gaierror(11001, 'getaddrinfo failed')) |

### Jumlah Kamera Live per Kota/Kabupaten (Non-Tol)

| Provinsi | Kota / Kabupaten | Jumlah Live |
| --- | --- | ---: |
| Banten | Kab. Tangerang | **30** |
| Banten | Lebak | **10** |
| Banten | Serang | **7** |
| DI Yogyakarta | Yogyakarta | **152** |
| DKI Jakarta | Jakarta | **1** |
| Jawa Barat | Bandung | **316** |
| Jawa Barat | Bekasi | **24** |
| Jawa Barat | Cirebon | **18** |
| Jawa Barat | Depok | **40** |
| Jawa Barat | Garut | **17** |
| Jawa Barat | Indramayu | **53** |
| Jawa Barat | Kota Bogor | **115** |
| Jawa Barat | Tasikmalaya | **19** |
| Jawa Tengah | Kab. Pekalongan | **16** |
| Jawa Tengah | Kendal | **3** |
| Jawa Tengah | Magelang | **74** |
| Jawa Tengah | Pekalongan | **49** |
| Jawa Tengah | Pemalang | **11** |
| Jawa Tengah | Purwokerto / Banyumas | **25** |
| Jawa Tengah | Salatiga | **34** |
| Jawa Tengah | Semarang | **52** |
| Jawa Tengah | Surakarta | **6** |
| Jawa Timur | Gresik | **83** |

## Cakupan Ruas Jalan Tol Pulau Jawa (BPJT + Bina Marga)

| Wilayah | Ruas Jalan Tol / Sumber | Status | Ditemukan | Live | Gagal / Diagnosis |
| --- | --- | --- | ---: | ---: | --- |
| Banten | BPJT / Bina Marga — Tol Jakarta–Tangerang | OK | 22 | **10** | EMPTY_BODY:6, HTTP_502:6 |
| Banten | BPJT / Bina Marga — Tol Kunciran–Cengkareng (JORR 2) | OK | 8 | **4** | EMPTY_BODY:1, HTTP_502:3 |
| Banten | BPJT / Bina Marga — Tol Kunciran–Serpong (JORR 2) | OK | 16 | **7** | EMPTY_BODY:2, HTTP_502:7 |
| Banten | BPJT / Bina Marga — Tol Serang–Panimbang | OK | 13 | **13** | - |
| Banten | BPJT / Bina Marga — Tol Serpong–Balaraja | OK | 56 | **55** | TIMEOUT:1 |
| Banten | BPJT / Bina Marga — Tol Serpong–Cinere (JORR 2) | OK | 6 | **3** | EMPTY_BODY:1, HTTP_502:2 |
| Banten | BPJT / Bina Marga — Tol Tangerang–Merak | OK | 16 | **13** | HTTP_500:2, TIMEOUT:1 |
| DKI Jakarta | BPJT / Bina Marga — Tol Akses Tanjung Priok | OK | 31 | **31** | - |
| DKI Jakarta | BPJT / Bina Marga — Tol Dalam Kota Jakarta | OK | 42 | **20** | EMPTY_BODY:21, HTTP_502:1 |
| DKI Jakarta | BPJT / Bina Marga — Tol Ir. Wiyoto Wiyono (CMNP) | OK | 3 | **3** | - |
| DKI Jakarta | BPJT / Bina Marga — Tol JORR E (Bambu Apus–Rorotan) | OK | 46 | **23** | EMPTY_BODY:13, HTTP_502:10 |
| DKI Jakarta | BPJT / Bina Marga — Tol JORR S (Pondok Pinang–TMII) | OK | 46 | **46** | - |
| DKI Jakarta | BPJT / Bina Marga — Tol JORR W1 (Kebon Jeruk–Penjaringan) | OK | 7 | **6** | HTTP_404:1 |
| DKI Jakarta | BPJT / Bina Marga — Tol JORR W2S | OK | 14 | **7** | EMPTY_BODY:3, HTTP_502:4 |
| DKI Jakarta | BPJT / Bina Marga — Tol JORR W2U | OK | 22 | **11** | EMPTY_BODY:7, HTTP_502:4 |
| DKI Jakarta | BPJT / Bina Marga — Tol Kelapa Gading–Pulo Gebang | OK | 8 | **8** | - |
| DKI Jakarta | BPJT / Bina Marga — Tol Prof. Dr. Sedyatmo (Bandara Soekarno-Hatta) | OK | 30 | **12** | EMPTY_BODY:13, HTTP_502:5 |
| Jawa Barat | BPJT / Bina Marga — Tol Becakayu | OK | 10 | **8** | HTTP_404:2 |
| Jawa Barat | BPJT / Bina Marga — Tol Bocimi (Ciawi–Sukabumi) | OK | 12 | **12** | - |
| Jawa Barat | BPJT / Bina Marga — Tol Bogor Outer Ring Road (BORR) | OK | 12 | **6** | EMPTY_BODY:5, HTTP_502:1 |
| Jawa Barat | BPJT / Bina Marga — Tol Cibitung–Cilincing | OK | 23 | **22** | HTTP_404:1 |
| Jawa Barat | BPJT / Bina Marga — Tol Cikopo–Palimanan (Cipali) | OK | 20 | **14** | HTTP_404:6 |
| Jawa Barat | BPJT / Bina Marga — Tol Cimanggis–Cibitung | OK | 21 | **21** | - |
| Jawa Barat | BPJT / Bina Marga — Tol Cinere–Jagorawi (Cijago) | OK | 4 | **4** | - |
| Jawa Barat | BPJT / Bina Marga — Tol Cipularang | OK | 42 | **19** | EMPTY_BODY:15, HTTP_502:8 |
| Jawa Barat | BPJT / Bina Marga — Tol Jagorawi | OK | 48 | **24** | EMPTY_BODY:24 |
| Jawa Barat | BPJT / Bina Marga — Tol Jakarta–Cikampek | OK | 132 | **33** | EMPTY_BODY:49, HTTP_502:49, TIMEOUT:1 |
| Jawa Barat | BPJT / Bina Marga — Tol Layang MBZ (Jakarta–Cikampek II) | OK | 106 | **53** | EMPTY_BODY:44, HTTP_502:9 |
| Jawa Barat | BPJT / Bina Marga — Tol Padaleunyi | OK | 20 | **10** | EMPTY_BODY:7, HTTP_502:3 |
| Jawa Barat | BPJT / Bina Marga — Tol Palimanan–Kanci (Palikanci) | OK | 18 | **9** | EMPTY_BODY:6, HTTP_502:3 |
| Jawa Tengah | BPJT / Bina Marga — Tol Batang–Semarang | OK | 34 | **16** | EMPTY_BODY:14, HTTP_502:3, TIMEOUT:1 |
| Jawa Tengah | BPJT / Bina Marga — Tol Jogja–Solo | OK | 16 | **8** | EMPTY_BODY:4, HTTP_502:4 |
| Jawa Tengah | BPJT / Bina Marga — Tol Pejagan–Pemalang | OK | 40 | **37** | HTTP_404:3 |
| Jawa Tengah | BPJT / Bina Marga — Tol Pemalang–Batang | OK | 6 | **4** | HTTP_404:2 |
| Jawa Tengah | BPJT / Bina Marga — Tol Semarang ABC | OK | 26 | **26** | - |
| Jawa Tengah | BPJT / Bina Marga — Tol Semarang–Solo | OK | 6 | **3** | EMPTY_BODY:2, HTTP_502:1 |
| Jawa Tengah | BPJT / Bina Marga — Tol Solo–Ngawi | OK | 34 | **17** | EMPTY_BODY:8, HTTP_502:9 |
| Jawa Timur | BPJT / Bina Marga — Tol Gempol–Pandaan | OK | 8 | **4** | EMPTY_BODY:1, HTTP_502:3 |
| Jawa Timur | BPJT / Bina Marga — Tol Gempol–Pasuruan | OK | 16 | **1** | EMPTY_BODY:11, HTTP_502:4 |
| Jawa Timur | BPJT / Bina Marga — Tol Kertosono–Mojokerto | OK | 6 | **6** | - |
| Jawa Timur | BPJT / Bina Marga — Tol Krian–Legundi–Bunder–Manyar | OK | 1 | **1** | HTML_PLAYER_PAGE:54 |
| Jawa Timur | BPJT / Bina Marga — Tol Ngawi–Kertosono–Kediri | OK | 16 | **8** | EMPTY_BODY:4, HTTP_502:4 |
| Jawa Timur | BPJT / Bina Marga — Tol Pandaan–Malang | OK | 8 | **4** | EMPTY_BODY:1, HTTP_502:3 |
| Jawa Timur | BPJT / Bina Marga — Tol Pasuruan–Probolinggo (Paspro) | OK | 25 | **22** | HTTP_404:3, UNSUPPORTED_URL:47 |
| Jawa Timur | BPJT / Bina Marga — Tol Probolinggo–Banyuwangi | OK | 7 | **1** | EMPTY_BODY:2, HTTP_502:2, TIMEOUT:2 |
| Jawa Timur | BPJT / Bina Marga — Tol Surabaya–Gempol | OK | 10 | **5** | HTTP_404:2, HTTP_502:3 |
| Jawa Timur | BPJT / Bina Marga — Tol Surabaya–Mojokerto | OK | 6 | **3** | EMPTY_BODY:1, HTTP_502:2 |
| Jawa Timur | BPJT / Bina Marga — Tol Waru–Juanda | OK | 2 | **2** | - |
| Banten | BPJT / Bina Marga — Tol Kunciran–Serpong | OK | 0 | **0** | HTML_WRAPPER_OR_AUTH:2 |
| Banten | BPJT / Bina Marga — Tol Pondok Aren–Serpong | OK | 23 | **0** | HTTP_404:23 |
| Banten | BPJT / Bina Marga — Tol Serpong–Cinere | OK | 17 | **0** | HTML_WRAPPER_OR_AUTH:1, HTTP_502:2 (HTTP-only skipped: 15) |
| DKI Jakarta | BPJT / Bina Marga — Tol JORR W2 Utara | OK | 0 | **0** | HTML_WRAPPER_OR_AUTH:5 |
| Jawa Barat | BPJT / Bina Marga — Tol Cisumdawu | OK | 0 | **0** | UNSUPPORTED_URL:5 |
| Jawa Barat | BPJT / Bina Marga — Tol Depok–Antasari (Desari) | OK | 3 | **0** | DNS_ERROR:3 |
| Jawa Barat | BPJT / Bina Marga — Tol Jakarta–Cikampek II Selatan | OK | 4 | **0** | EMPTY_BODY:2, TIMEOUT:2 |
| Jawa Barat | BPJT / Bina Marga — Tol Soroja | OK | 0 | **0** | UNSUPPORTED_URL:4 |
| Jawa Barat | BPJT / Bina Marga — Tol Soroja (Soreang–Pasirkoja) | OK | 1 | **0** | HTTP_404:1, UNSUPPORTED_URL:4 |
| Jawa Tengah | BPJT / Bina Marga — Tol Kanci–Pejagan | OK | 0 | **0** | HTML_WRAPPER_OR_AUTH:28 |
| Jawa Tengah | BPJT / Bina Marga — Tol Semarang–Demak | OK | 32 | **0** | HTML_WRAPPER_OR_AUTH:3 (HTTP-only skipped: 32) |
| Jawa Timur | BPJT / Bina Marga — Tol Surabaya–Gresik | OK | 0 | **0** | HTML_WRAPPER_OR_AUTH:27 |

### Rekap Kamera Live per Nama Ruas Tol (`tollRoadName`)

| Nama Ruas Tol | Kamera Live |
| --- | ---: |
| Tol Jakarta–Cikampek | **64** |
| Tol Serpong–Balaraja | **55** |
| Tol Layang MBZ (Jakarta–Cikampek II) | **53** |
| Tol JORR S (Pondok Pinang–TMII) | **46** |
| Tol Pejagan–Pemalang | **39** |
| Tol Akses Tanjung Priok | **31** |
| Tol Semarang ABC | **26** |
| Tol Jagorawi | **24** |
| Tol Pasuruan–Probolinggo (Paspro) | **24** |
| Tol JORR E (Bambu Apus–Rorotan) | **23** |
| Tol Cibitung–Cilincing | **22** |
| Tol Cimanggis–Cibitung | **21** |
| Tol Dalam Kota Jakarta | **21** |
| Tol Cipularang | **19** |
| Tol Batang–Semarang | **17** |
| Tol Solo–Ngawi | **17** |
| Tol Gempol–Pasuruan | **16** |
| Tol Cikopo–Palimanan (Cipali) | **14** |
| Tol Prof. Dr. Sedyatmo (Bandara Soekarno-Hatta) | **14** |
| Tol Tangerang–Merak | **14** |
| Tol Serang–Panimbang | **13** |
| Tol Bocimi (Ciawi–Sukabumi) | **12** |
| Tol JORR W2U | **11** |
| Tol Jakarta–Tangerang | **11** |
| Tol Padaleunyi | **10** |
| Tol Palimanan–Kanci (Palikanci) | **9** |
| Tol Becakayu | **8** |
| Tol Jogja–Solo | **8** |
| Tol Kelapa Gading–Pulo Gebang | **8** |
| Tol Kunciran–Serpong (JORR 2) | **8** |
| Tol Ngawi–Kertosono–Kediri | **8** |
| Tol JORR W2S | **7** |
| Tol Bogor Outer Ring Road (BORR) | **6** |
| Tol JORR W1 (Kebon Jeruk–Penjaringan) | **6** |
| Tol Kertosono–Mojokerto | **6** |
| Tol Pemalang–Batang | **6** |
| Tol Surabaya–Gempol | **5** |
| Tol Cinere–Jagorawi (Cijago) | **4** |
| Tol Gempol–Pandaan | **4** |
| Tol Kunciran–Cengkareng (JORR 2) | **4** |
| Tol Pandaan–Malang | **4** |
| Tol Ir. Wiyoto Wiyono (CMNP) | **3** |
| Tol Semarang–Solo | **3** |
| Tol Serpong–Cinere (JORR 2) | **3** |
| Tol Surabaya–Mojokerto | **3** |
| Tol Waru–Juanda | **2** |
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
- Bina Marga cards discovered across 61 Java slugs: 954
- Seluruh seed ID pengujian Phase 1-6 (qa-mux-bbb & jogja-*) terjaga lengkap.
