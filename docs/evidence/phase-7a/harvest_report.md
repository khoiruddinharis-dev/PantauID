# Phase 7A — Laporan Harvest & Verifikasi Live Katalog PantauID v2

- **Waktu Eksekusi:** `2026-12-29T04:09:32+00:00`
- **Output Seed Aplikasi Android:** `app/src/main/assets/catalog_seed.json`
- **Output Katalog Referensi v2:** `docs/catalog/pantauid_catalog_v2.json`
- **Kebijakan Verifikasi:** Zero-Slop Strict Gate (`HTTPS` + `#EXTM3U` untuk `HLS`, `image/*` / `multipart` untuk `SNAPSHOT`/`MJPEG`)

## Ringkasan Eksekutif

| Metrik | Jumlah |
| --- | ---: |
| Total Kandidat Unik Terkumpul (Discovered) | 2525 |
| Kamera Terverifikasi Live pada Run Ini | 1643 |
| Kamera Dipertahankan dari Baseline (Preserved / Geo-Blocked) | 785 |
| Kamera Baru Ditambahkan | 0 |
| URL / Metadata Diperbarui | 428 |
| Kamera Baseline Dipangkas (`--prune-dead`) | 0 |
| **Total Katalog Final (`pantauid_catalog_v2.json`)** | **2428** |
| Ditolak Verifikasi Live pada Run Ini (404/403/Timeout/HTML/Empty) | 1007 |
| Dilewati karena HTTP Cleartext Only (`http://` non-HTTPS) | 47 |
| Menggunakan Koordinat Pusat Kota Fallback (Portal tanpa GPS) | 0 |

### Distribusi Kategori & Protokol (Live)

- **STREET (Jalan Kota/Kabupaten):** 1199
- **TOLL (Jalan Tol Pulau Jawa):** 1228
- **PUBLIC_FACILITY / QA Seed:** 1
- **Protokol:** `HLS` = 2417, `SNAPSHOT` = 9, `MJPEG` = 2

## Cakupan Portal Kota & Kabupaten (Terurut Provinsi)

| Provinsi | Portal Sumber | Status | Ditemukan | Live | Gagal / Catatan |
| --- | --- | --- | ---: | ---: | --- |
| Banten | [CCTV Kab. Lebak](https://cctv.lebakkab.go.id/api/public/cameras) | OK | 15 | **10** | TIMEOUT:5 |
| Banten | [Dishub Kab. Tangerang](https://cctv-dishub.tangerangkab.go.id/cctv-map) | PARSE_ERROR | 0 | **0** | - |
| Banten | [Diskominfo Kota Serang](https://cctv.serangkota.go.id/api/cctv) | OK | 23 | **7** | HTTP_404:16 |
| DI Yogyakarta | [CCTV / ATCS Kab. Bantul](https://cctv.bantulkab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.bantulkab.go.id/: URLError(gaierror(-2, 'Name or service not known')); https://atcs.bantulkab.go.id/: URLError(gaierror(-2, 'Name or service not known')) |
| DI Yogyakarta | [CCTV / ATCS Kab. Sleman](https://cctv.slemankab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.slemankab.go.id/: URLError(gaierror(-5, 'No address associated with hostname')); https://atcs.slemankab.go.id/: URLError(gaierror(-5, 'No address associated with hostname')) |
| DI Yogyakarta | [CCTV JogjaKota (ATCS Yogyakarta)](https://cctv.jogjakota.go.id/) | OK | 152 | **151** | - |
| DI Yogyakarta | [CCTV Kab. Gunungkidul](https://cctv.gunungkidulkab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.gunungkidulkab.go.id/: URLError(gaierror(-2, 'Name or service not known')) |
| DI Yogyakarta | [CCTV Kab. Kulon Progo](https://cctv.kulonprogokab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.kulonprogokab.go.id/: URLError(gaierror(-2, 'Name or service not known')) |
| DKI Jakarta | [Mux Test Streams (QA Anchor)](https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8) | OK | 1 | **1** | - |
| Jawa Barat | [ATCS Kota Tasikmalaya](https://atcs.tasikmalayakota.go.id/) | OK | 20 | **19** | HTTP_404:1 |
| Jawa Barat | [BSW Kota Bogor](https://bsw.kotabogor.go.id/cctv) | TimeoutError('The read operation timed out') | 0 | **0** | - |
| Jawa Barat | [Bekasi Kota CCTV (Adudondang)](https://adudondang.bekasikota.go.id/cctv.json) | OK | 24 | **0** | TIMEOUT:24 |
| Jawa Barat | [CCTV / ATCS Kota Cimahi](https://cctv.cimahikota.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.cimahikota.go.id/: URLError(gaierror(-5, 'No address associated with hostname')); https://atcs.cimahikota.go.id/: URLError(gaierror(-5, 'No address associated with hostname')) |
| Jawa Barat | [CCTV Kab. Ciamis](https://cctv.ciamiskab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.ciamiskab.go.id/: URLError(gaierror(-2, 'Name or service not known')) |
| Jawa Barat | [CCTV Kab. Cianjur](https://cctv.cianjurkab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.cianjurkab.go.id/: URLError(gaierror(-5, 'No address associated with hostname')) |
| Jawa Barat | [CCTV Kab. Garut](https://cctv.garutkab.go.id/api/public/cameras) | JSON_ERROR:Expecting value | 0 | **0** | - |
| Jawa Barat | [CCTV Kab. Indramayu](https://cctv.indramayukab.go.id/) | OK | 55 | **48** | HTTP_404:2, HTTP_500:1, TIMEOUT:4 |
| Jawa Barat | [CCTV Kab. Kuningan](https://cctv.kuningankab.go.id/) | OK | 2 | **0** | HTTP_404:2 |
| Jawa Barat | [CCTV Kab. Majalengka](https://cctv.majalengkakab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.majalengkakab.go.id/: URLError(gaierror(-5, 'No address associated with hostname')) |
| Jawa Barat | [CCTV Kab. Pangandaran](https://cctv.pangandarankab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.pangandarankab.go.id/: RemoteDisconnected('Remote end closed connection without response') |
| Jawa Barat | [CCTV Kab. Sumedang](https://cctv.sumedangkab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.sumedangkab.go.id/: URLError(gaierror(-2, 'Name or service not known')) |
| Jawa Barat | [CCTV Kota / Kab. Sukabumi](https://cctv.sukabumikota.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.sukabumikota.go.id/: URLError(gaierror(-2, 'Name or service not known')); https://cctv.sukabumikab.go.id/: URLError(gaierror(-5, 'No address associated with hostname')) |
| Jawa Barat | [CCTV Kota Cirebon](https://cctv.cirebonkota.go.id/api/status) | OK | 15 | **15** | - |
| Jawa Barat | [Dishub Kota Depok](https://dishub.depok.go.id/cctv) | OK | 66 | **12** | NON_MEDIA_HTML:54 |
| Jawa Barat | [Pelindung Bandung (ATCS Kota Bandung)](https://pelindung.bandung.go.id:8443/api/cek) | OK | 436 | **296** | CONN_ERROR:6, HTTP_404:127, NON_MEDIA_HTML:4, TIMEOUT:1 |
| Jawa Tengah | [ATCS Kab. Banyumas (Purwokerto)](https://atcs.banyumaskab.go.id/) | OK | 32 | **17** | HTTP_404:7, TIMEOUT:8 |
| Jawa Tengah | [CCRoom Dishub Surakarta (Snapshot JPEG)](https://ccroom-dishub.surakarta.go.id/cctv) | OK | 7 | **7** | - | Portal CCROOM Surakarta hanya mengekspos live thumbnail JPEG (/thumb.jpg); pemutar video WebRTC internal tidak terbuka sebagai HLS publik. |
| Jawa Tengah | [CCTV Kab. Boyolali](https://cctv.boyolali.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.boyolali.go.id/: URLError(gaierror(-2, 'Name or service not known')) |
| Jawa Tengah | [CCTV Kab. Cilacap](https://cctv.cilacapkab.go.id/) | BLOCKED | 0 | **0** | - | https://cctv.cilacapkab.go.id/: HTTP_403 |
| Jawa Tengah | [CCTV Kab. Kebumen](https://cctv.kebumenkab.go.id/) | OK | 24 | **0** | EMPTY_BODY:24 |
| Jawa Tengah | [CCTV Kab. Kendal (MJPEG/Snapshot)](https://cctv.kendalkab.go.id/api/health) | OK | 6 | **3** | HTTP_404:1, HTTP_502:2 |
| Jawa Tengah | [CCTV Kab. Klaten](https://cctv.klatenkab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.klatenkab.go.id/: URLError(gaierror(-2, 'Name or service not known')) |
| Jawa Tengah | [CCTV Kab. Kudus](https://cctv.kuduskab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.kuduskab.go.id/: URLError(gaierror(-2, 'Name or service not known')) |
| Jawa Tengah | [CCTV Kab. Pekalongan](https://cctv.pekalongankab.go.id/cctv-json) | JSON_ERROR:Expecting value | 0 | **0** | - |
| Jawa Tengah | [CCTV Kab. Pemalang](https://cctv.pemalangkab.go.id/) | HTTP_403 | 0 | **0** | - |
| Jawa Tengah | [CCTV Kab. Sragen](https://cctv.sragenkab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.sragenkab.go.id/: URLError(gaierror(-2, 'Name or service not known')) |
| Jawa Tengah | [CCTV Kab. Sukoharjo](https://cctv.sukoharjokab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.sukoharjokab.go.id/: URLError(gaierror(-2, 'Name or service not known')) |
| Jawa Tengah | [CCTV Kota / Kab. Tegal](https://cctv.tegalkota.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.tegalkota.go.id/: URLError(TimeoutError('timed out')); https://cctv.tegalkab.go.id/: URLError(gaierror(-2, 'Name or service not known')) |
| Jawa Tengah | [CCTV Kota Magelang](https://cctv.magelangkota.go.id/map) | OK | 96 | **67** | HTTP_404:21, TIMEOUT:3 |
| Jawa Tengah | [CCTV Kota Pekalongan](https://cctv.pekalongankota.go.id/) | HTTP_ERROR | 0 | **0** | - | HTTP_444 |
| Jawa Tengah | [CCTV Kota Salatiga](https://cctv.salatiga.go.id/) | OK | 35 | **31** | TIMEOUT:4 |
| Jawa Tengah | [Dishub Prov. Jawa Tengah (Pantau Lalu Lintas)](https://dishub.jatengprov.go.id/) | UNREACHABLE | 0 | **0** | - | https://dishub.jatengprov.go.id/: URLError(gaierror(-2, 'Name or service not known')); https://cctv.jatengprov.go.id/: URLError(gaierror(-2, 'Name or service not known')) |
| Jawa Tengah | [Pantau Semar (Kota Semarang)](https://pantausemar.semarangkota.go.id/) | OK | 68 | **51** | HTTP_404:13, HTTP_500:2, TIMEOUT:2 |
| Jawa Timur | [ATCS / CCTV Kab. Sidoarjo](https://cctv.sidoarjokab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.sidoarjokab.go.id/: URLError(gaierror(-2, 'Name or service not known')); https://atcs.sidoarjokab.go.id/: URLError(ConnectionRefusedError(111, 'Connection refused')) |
| Jawa Timur | [ATCS / CCTV Kota Malang](https://cctv.malangkota.go.id/) | HTML_ONLY | 0 | **0** | - | https://atcs.malangkota.go.id/: URLError(gaierror(-5, 'No address associated with hostname')) |
| Jawa Timur | [CCTV / ATCS Kab. Gresik](https://cctvkanjeng.gresikkab.go.id/) | BLOCKED | 0 | **0** | - | https://cctvkanjeng.gresikkab.go.id/: HTTP_403; https://atcs.gresikkab.go.id/: URLError(gaierror(-2, 'Name or service not known')) |
| Jawa Timur | [CCTV / ATCS Kota Batu](https://cctv.batukota.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.batukota.go.id/: URLError(gaierror(-5, 'No address associated with hostname')); https://atcs.batukota.go.id/: URLError(gaierror(-5, 'No address associated with hostname')) |
| Jawa Timur | [CCTV Kab. Banyuwangi](https://cctv.banyuwangikab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.banyuwangikab.go.id/: URLError(gaierror(-2, 'Name or service not known')); https://atcs.banyuwangikab.go.id/: URLError(gaierror(-2, 'Name or service not known')) |
| Jawa Timur | [CCTV Kab. Bojonegoro](https://cctv.bojonegorokab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.bojonegorokab.go.id/: URLError(gaierror(-2, 'Name or service not known')) |
| Jawa Timur | [CCTV Kab. Jember](https://cctv.jemberkab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.jemberkab.go.id/: URLError(gaierror(-2, 'Name or service not known')); https://atcs.jemberkab.go.id/: URLError(gaierror(-2, 'Name or service not known')) |
| Jawa Timur | [CCTV Kab. Lamongan](https://cctv.lamongankab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.lamongankab.go.id/: URLError(gaierror(-2, 'Name or service not known')) |
| Jawa Timur | [CCTV Kab. Tuban](https://cctv.tubankab.go.id/) | HTML_ONLY | 0 | **0** | - |
| Jawa Timur | [CCTV Kota / Kab. Blitar](https://cctv.blitarkota.go.id/) | OK | 1 | **0** | HTTP_404:1 | https://cctv.blitarkab.go.id/: URLError(SSLError(1, '[SSL: TLSV1_UNRECOGNIZED_NAME] tlsv1 unrecognized name (_ssl.c:1011)')) |
| Jawa Timur | [CCTV Kota / Kab. Kediri](https://cctv.kedirikota.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.kedirikota.go.id/: URLError(gaierror(-2, 'Name or service not known')); https://atcs.kedirikab.go.id/: URLError(gaierror(-2, 'Name or service not known')) |
| Jawa Timur | [CCTV Kota / Kab. Mojokerto](https://cctv.mojokertokota.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.mojokertokota.go.id/: URLError(gaierror(-2, 'Name or service not known')); https://cctv.mojokertokab.go.id/: URLError(gaierror(-2, 'Name or service not known')) |
| Jawa Timur | [CCTV Kota / Kab. Pasuruan](https://cctv.pasuruankota.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.pasuruankota.go.id/: URLError(gaierror(-2, 'Name or service not known')); https://cctv.pasuruankab.go.id/: URLError(gaierror(-2, 'Name or service not known')) |
| Jawa Timur | [SITS Dishub Kota Surabaya](https://sits.surabaya.go.id/) | UNREACHABLE | 0 | **0** | - | https://sits.surabaya.go.id/: URLError(gaierror(-2, 'Name or service not known')); https://cctv.surabaya.go.id/: URLError(gaierror(-2, 'Name or service not known')) |

### Jumlah Kamera Live per Kota/Kabupaten (Non-Tol)

| Provinsi | Kota / Kabupaten | Jumlah Live |
| --- | --- | ---: |
| Banten | Kab. Tangerang | **30** |
| Banten | Lebak | **10** |
| Banten | Serang | **8** |
| DI Yogyakarta | Yogyakarta | **156** |
| DKI Jakarta | Jakarta | **1** |
| Jawa Barat | Bandung | **327** |
| Jawa Barat | Bekasi | **24** |
| Jawa Barat | Cirebon | **19** |
| Jawa Barat | Depok | **43** |
| Jawa Barat | Garut | **17** |
| Jawa Barat | Indramayu | **54** |
| Jawa Barat | Kota Bogor | **115** |
| Jawa Barat | Tasikmalaya | **19** |
| Jawa Tengah | Kab. Pekalongan | **16** |
| Jawa Tengah | Kendal | **4** |
| Jawa Tengah | Magelang | **74** |
| Jawa Tengah | Pekalongan | **49** |
| Jawa Tengah | Pemalang | **11** |
| Jawa Tengah | Purwokerto / Banyumas | **27** |
| Jawa Tengah | Salatiga | **36** |
| Jawa Tengah | Semarang | **61** |
| Jawa Tengah | Surakarta | **7** |
| Jawa Timur | Gresik | **92** |

## Cakupan Ruas Jalan Tol Pulau Jawa (BPJT + Bina Marga)

| Wilayah | Ruas Jalan Tol / Sumber | Status | Ditemukan | Live | Gagal / Diagnosis |
| --- | --- | --- | ---: | ---: | --- |
| Banten | BPJT / Bina Marga — Tol Jakarta–Tangerang | OK | 22 | **11** | HTTP_404:11 |
| Banten | BPJT / Bina Marga — Tol Kunciran–Cengkareng (JORR 2) | OK | 8 | **4** | HTTP_404:4 |
| Banten | BPJT / Bina Marga — Tol Kunciran–Serpong (JORR 2) | OK | 16 | **8** | HTTP_404:8 |
| Banten | BPJT / Bina Marga — Tol Serang–Panimbang | OK | 13 | **12** | MISSING_EXTM3U:1 |
| Banten | BPJT / Bina Marga — Tol Serpong–Balaraja | OK | 56 | **48** | TIMEOUT:8 |
| Banten | BPJT / Bina Marga — Tol Serpong–Cinere (JORR 2) | OK | 6 | **3** | HTTP_404:3 |
| Banten | BPJT / Bina Marga — Tol Tangerang–Merak | OK | 16 | **16** | - |
| DKI Jakarta | BPJT / Bina Marga — Tol Akses Tanjung Priok | OK | 62 | **62** | - |
| DKI Jakarta | BPJT / Bina Marga — Tol Dalam Kota Jakarta | OK | 42 | **21** | HTTP_404:21 |
| DKI Jakarta | BPJT / Bina Marga — Tol Ir. Wiyoto Wiyono (CMNP) | OK | 3 | **3** | - |
| DKI Jakarta | BPJT / Bina Marga — Tol JORR E (Bambu Apus–Rorotan) | OK | 46 | **23** | HTTP_404:23 |
| DKI Jakarta | BPJT / Bina Marga — Tol JORR S (Pondok Pinang–TMII) | OK | 92 | **90** | HTTP_404:2 |
| DKI Jakarta | BPJT / Bina Marga — Tol JORR W1 (Kebon Jeruk–Penjaringan) | OK | 7 | **6** | HTTP_404:1 |
| DKI Jakarta | BPJT / Bina Marga — Tol JORR W2S | OK | 14 | **7** | HTTP_404:7 |
| DKI Jakarta | BPJT / Bina Marga — Tol JORR W2U | OK | 22 | **11** | HTTP_404:11 |
| DKI Jakarta | BPJT / Bina Marga — Tol Kelapa Gading–Pulo Gebang | OK | 8 | **8** | - |
| DKI Jakarta | BPJT / Bina Marga — Tol Prof. Dr. Sedyatmo (Bandara Soekarno-Hatta) | OK | 30 | **12** | HTTP_404:16, HTTP_502:2 |
| Jawa Barat | BPJT / Bina Marga — Tol Becakayu | OK | 10 | **8** | HTTP_404:2 |
| Jawa Barat | BPJT / Bina Marga — Tol Bogor Outer Ring Road (BORR) | OK | 12 | **6** | HTTP_404:6 |
| Jawa Barat | BPJT / Bina Marga — Tol Cibitung–Cilincing | OK | 24 | **23** | HTTP_404:1 |
| Jawa Barat | BPJT / Bina Marga — Tol Cikopo–Palimanan (Cipali) | OK | 39 | **17** | HTTP_404:20, TIMEOUT:2 |
| Jawa Barat | BPJT / Bina Marga — Tol Cimanggis–Cibitung | OK | 21 | **21** | - |
| Jawa Barat | BPJT / Bina Marga — Tol Cinere–Jagorawi (Cijago) | OK | 4 | **4** | - |
| Jawa Barat | BPJT / Bina Marga — Tol Cipularang | OK | 41 | **20** | HTTP_404:21 |
| Jawa Barat | BPJT / Bina Marga — Tol Jagorawi | OK | 48 | **24** | HTTP_404:24 |
| Jawa Barat | BPJT / Bina Marga — Tol Jakarta–Cikampek | OK | 130 | **63** | HTTP_404:66, HTTP_502:1 |
| Jawa Barat | BPJT / Bina Marga — Tol Jakarta–Cikampek II Selatan | OK | 4 | **2** | HTTP_404:2 |
| Jawa Barat | BPJT / Bina Marga — Tol Layang MBZ (Jakarta–Cikampek II) | OK | 106 | **53** | HTTP_404:53 |
| Jawa Barat | BPJT / Bina Marga — Tol Padaleunyi | OK | 20 | **10** | HTTP_404:10 |
| Jawa Barat | BPJT / Bina Marga — Tol Palimanan–Kanci (Palikanci) | OK | 20 | **10** | HTTP_404:9, HTTP_502:1 |
| Jawa Tengah | BPJT / Bina Marga — Tol Batang–Semarang | OK | 34 | **17** | HTTP_404:17 |
| Jawa Tengah | BPJT / Bina Marga — Tol Jogja–Solo | OK | 16 | **8** | HTTP_404:8 |
| Jawa Tengah | BPJT / Bina Marga — Tol Pejagan–Pemalang | OK | 40 | **40** | - |
| Jawa Tengah | BPJT / Bina Marga — Tol Pemalang–Batang | OK | 6 | **1** | HTTP_404:5 |
| Jawa Tengah | BPJT / Bina Marga — Tol Semarang ABC | OK | 26 | **25** | HTTP_502:1 |
| Jawa Tengah | BPJT / Bina Marga — Tol Semarang–Demak | OK | 64 | **31** | HTML_WRAPPER_OR_AUTH:3, TIMEOUT:1 (HTTP-only skipped: 32) |
| Jawa Tengah | BPJT / Bina Marga — Tol Semarang–Solo | OK | 9 | **3** | HTTP_404:6 |
| Jawa Tengah | BPJT / Bina Marga — Tol Solo–Ngawi | OK | 34 | **17** | HTTP_404:17 |
| Jawa Timur | BPJT / Bina Marga — Tol Gempol–Pandaan | OK | 8 | **4** | HTTP_404:4 |
| Jawa Timur | BPJT / Bina Marga — Tol Gempol–Pasuruan | OK | 31 | **16** | HTTP_404:15 |
| Jawa Timur | BPJT / Bina Marga — Tol Krian–Legundi–Bunder–Manyar | OK | 55 | **54** | HTML_PLAYER_PAGE:54, HTTP_404:1 |
| Jawa Timur | BPJT / Bina Marga — Tol Ngawi–Kertosono–Kediri | OK | 16 | **5** | HTTP_404:8, HTTP_502:2, TIMEOUT:1 |
| Jawa Timur | BPJT / Bina Marga — Tol Pandaan–Malang | OK | 8 | **4** | HTTP_404:4 |
| Jawa Timur | BPJT / Bina Marga — Tol Pasuruan–Probolinggo (Paspro) | OK | 25 | **23** | HTTP_404:2, UNSUPPORTED_URL:47 |
| Jawa Timur | BPJT / Bina Marga — Tol Probolinggo–Banyuwangi | OK | 24 | **20** | HTTP_404:4 |
| Jawa Timur | BPJT / Bina Marga — Tol Surabaya–Gempol | OK | 10 | **4** | HTTP_404:6 |
| Jawa Timur | BPJT / Bina Marga — Tol Surabaya–Gresik | OK | 26 | **25** | HTML_WRAPPER_OR_AUTH:27, HTTP_404:1 |
| Jawa Timur | BPJT / Bina Marga — Tol Surabaya–Mojokerto | OK | 6 | **3** | HTTP_404:3 |
| Jawa Timur | BPJT / Bina Marga — Tol Waru–Juanda | OK | 2 | **2** | - |
| Banten | BPJT / Bina Marga — Tol Kunciran–Serpong | OK | 0 | **0** | HTML_WRAPPER_OR_AUTH:2 |
| Banten | BPJT / Bina Marga — Tol Pondok Aren–Serpong | OK | 23 | **0** | HTTP_404:23 |
| Banten | BPJT / Bina Marga — Tol Serpong–Cinere | OK | 17 | **0** | HTML_WRAPPER_OR_AUTH:1, HTTP_404:2 (HTTP-only skipped: 15) |
| DKI Jakarta | BPJT / Bina Marga — Tol JORR W2 Utara | OK | 0 | **0** | HTML_WRAPPER_OR_AUTH:5 |
| Jawa Barat | BPJT / Bina Marga — Tol Bocimi (Ciawi–Sukabumi) | OK | 12 | **0** | TIMEOUT:12 |
| Jawa Barat | BPJT / Bina Marga — Tol Cisumdawu | OK | 0 | **0** | UNSUPPORTED_URL:5 |
| Jawa Barat | BPJT / Bina Marga — Tol Depok–Antasari (Desari) | OK | 6 | **0** | DNS_ERROR:3, TIMEOUT:3 |
| Jawa Barat | BPJT / Bina Marga — Tol Soroja | OK | 0 | **0** | UNSUPPORTED_URL:4 |
| Jawa Barat | BPJT / Bina Marga — Tol Soroja (Soreang–Pasirkoja) | OK | 1 | **0** | HTTP_404:1, UNSUPPORTED_URL:4 |
| Jawa Tengah | BPJT / Bina Marga — Tol Kanci–Pejagan | OK | 0 | **0** | HTML_WRAPPER_OR_AUTH:28 |
| Jawa Timur | BPJT / Bina Marga — Tol Kertosono–Mojokerto | OK | 6 | **0** | HTTP_403:6 |

### Rekap Kamera Live per Nama Ruas Tol (`tollRoadName`)

| Nama Ruas Tol | Kamera Live |
| --- | ---: |
| Tol Jakarta–Cikampek | **107** |
| Tol Layang MBZ (Jakarta–Cikampek II) | **101** |
| Tol JORR S (Pondok Pinang–TMII) | **92** |
| Tol Akses Tanjung Priok | **62** |
| Tol Serpong–Balaraja | **56** |
| Tol Krian–Legundi–Bunder–Manyar | **55** |
| Tol JORR E (Bambu Apus–Rorotan) | **46** |
| Tol Jagorawi | **45** |
| Tol Dalam Kota Jakarta | **41** |
| Tol Pejagan–Pemalang | **40** |
| Tol Solo–Ngawi | **34** |
| Tol Batang–Semarang | **32** |
| Tol Semarang–Demak | **32** |
| Tol Cikopo–Palimanan (Cipali) | **30** |
| Tol Semarang ABC | **27** |
| Tol Prof. Dr. Sedyatmo (Bandara Soekarno-Hatta) | **26** |
| Tol Surabaya–Gresik | **26** |
| Tol Pasuruan–Probolinggo (Paspro) | **24** |
| Tol Cibitung–Cilincing | **23** |
| Tol Jakarta–Tangerang | **22** |
| Tol Cimanggis–Cibitung | **21** |
| Tol Probolinggo–Banyuwangi | **21** |
| Tol Cipularang | **20** |
| Tol JORR W2U | **19** |
| Tol Gempol–Pasuruan | **16** |
| Tol Kunciran–Serpong (JORR 2) | **16** |
| Tol Tangerang–Merak | **16** |
| Tol Ngawi–Kertosono–Kediri | **14** |
| Tol Jogja–Solo | **13** |
| Tol Serang–Panimbang | **13** |
| Tol Bocimi (Ciawi–Sukabumi) | **12** |
| Tol Bogor Outer Ring Road (BORR) | **12** |
| Tol JORR W2S | **11** |
| Tol Palimanan–Kanci (Palikanci) | **11** |
| Tol Padaleunyi | **10** |
| Tol Becakayu | **8** |
| Tol Kelapa Gading–Pulo Gebang | **8** |
| Tol JORR W1 (Kebon Jeruk–Penjaringan) | **6** |
| Tol Kertosono–Mojokerto | **6** |
| Tol Kunciran–Cengkareng (JORR 2) | **6** |
| Tol Pemalang–Batang | **6** |
| Tol Semarang–Solo | **6** |
| Tol Serpong–Cinere (JORR 2) | **6** |
| Tol Surabaya–Gempol | **5** |
| Tol Cinere–Jagorawi (Cijago) | **4** |
| Tol Gempol–Pandaan | **4** |
| Tol Pandaan–Malang | **4** |
| Tol Depok–Antasari (Desari) | **3** |
| Tol Ir. Wiyoto Wiyono (CMNP) | **3** |
| Tol Surabaya–Mojokerto | **3** |
| Tol Jakarta–Cikampek II Selatan | **2** |
| Tol Waru–Juanda | **2** |

## Portal / Ruas Tidak Tersedia, Terblokir, atau Token-Gated (Dilaporkan Apa Adanya)

| Daerah / Portal | URL Diuji | Status | Diagnosis Nyata |
| --- | --- | --- | --- |
| DKI Jakarta SmartCity | `https://smartcity.jakarta.go.id/cctv` | `UNREACHABLE` | Mengembalikan halaman 'Akses Dibatasi' tanpa feed publik (URLError(TimeoutError('timed out'))) |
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

- BPJT portal fetch: OK (1530 raw records)
- BPJT non-Java corridors ignored per Java scope: 437
- Bina Marga cards discovered across 61 Java slugs: 1011
- Seluruh seed ID pengujian Phase 1-6 (qa-mux-bbb & jogja-*) terjaga lengkap.
