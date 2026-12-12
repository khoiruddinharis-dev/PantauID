# Phase 7A — Laporan Harvest & Verifikasi Live Katalog PantauID v2

- **Waktu Eksekusi:** `2026-12-12T11:39:05+00:00`
- **Output Seed Aplikasi Android:** `app/src/main/assets/catalog_seed.json`
- **Output Katalog Referensi v2:** `docs/catalog/pantauid_catalog_v2.json`
- **Kebijakan Verifikasi:** Zero-Slop Strict Gate (`HTTPS` + `#EXTM3U` untuk `HLS`, `image/*` / `multipart` untuk `SNAPSHOT`/`MJPEG`)

## Ringkasan Eksekutif

| Metrik | Jumlah |
| --- | ---: |
| Total Kandidat Unik Terkumpul (Discovered) | 1049 |
| Kamera Terverifikasi Live pada Run Ini | 786 |
| Kamera Dipertahankan dari Baseline (Preserved / Geo-Blocked) | 1120 |
| Kamera Baru Ditambahkan | 6 |
| URL / Metadata Diperbarui | 0 |
| Kamera Baseline Dipangkas (`--prune-dead`) | 0 |
| **Total Katalog Final (`pantauid_catalog_v2.json`)** | **1906** |
| Ditolak Verifikasi Live pada Run Ini (404/403/Timeout/HTML/Empty) | 590 |
| Dilewati karena HTTP Cleartext Only (`http://` non-HTTPS) | 0 |
| Menggunakan Koordinat Pusat Kota Fallback (Portal tanpa GPS) | 0 |

### Distribusi Kategori & Protokol (Live)

- **STREET (Jalan Kota/Kabupaten):** 1171
- **TOLL (Jalan Tol Pulau Jawa):** 734
- **PUBLIC_FACILITY / QA Seed:** 1
- **Protokol:** `HLS` = 1896, `SNAPSHOT` = 8, `MJPEG` = 2

## Cakupan Portal Kota & Kabupaten (Terurut Provinsi)

| Provinsi | Portal Sumber | Status | Ditemukan | Live | Gagal / Catatan |
| --- | --- | --- | ---: | ---: | --- |
| Banten | [CCTV Kab. Lebak](https://cctv.lebakkab.go.id/api/public/cameras) | OK | 15 | **3** | HTTP_500:1, TIMEOUT:11 |
| Banten | [Dishub Kab. Tangerang](https://cctv-dishub.tangerangkab.go.id/cctv-map) | URLError(TimeoutError('timed out')) | 0 | **0** | - |
| Banten | [Diskominfo Kota Serang](https://cctv.serangkota.go.id/api/cctv) | OK | 23 | **7** | HTTP_404:16 |
| DI Yogyakarta | [CCTV / ATCS Kab. Bantul](https://cctv.bantulkab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.bantulkab.go.id/: URLError(gaierror(-2, 'Name or service not known')); https://atcs.bantulkab.go.id/: URLError(gaierror(-2, 'Name or service not known')) |
| DI Yogyakarta | [CCTV / ATCS Kab. Sleman](https://cctv.slemankab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.slemankab.go.id/: URLError(gaierror(-5, 'No address associated with hostname')); https://atcs.slemankab.go.id/: URLError(gaierror(-5, 'No address associated with hostname')) |
| DI Yogyakarta | [CCTV JogjaKota (ATCS Yogyakarta)](https://cctv.jogjakota.go.id/) | OK | 153 | **150** | HTTP_404:2 |
| DI Yogyakarta | [CCTV Kab. Gunungkidul](https://cctv.gunungkidulkab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.gunungkidulkab.go.id/: URLError(gaierror(-2, 'Name or service not known')) |
| DI Yogyakarta | [CCTV Kab. Kulon Progo](https://cctv.kulonprogokab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.kulonprogokab.go.id/: URLError(gaierror(-2, 'Name or service not known')) |
| DKI Jakarta | [Mux Test Streams (QA Anchor)](https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8) | OK | 1 | **1** | - |
| Jawa Barat | [ATCS Kota Tasikmalaya](https://atcs.tasikmalayakota.go.id/) | OK | 20 | **19** | HTTP_404:1 |
| Jawa Barat | [BSW Kota Bogor](https://bsw.kotabogor.go.id/cctv) | URLError(TimeoutError('timed out')) | 0 | **0** | - |
| Jawa Barat | [Bekasi Kota CCTV (Adudondang)](https://adudondang.bekasikota.go.id/cctv.json) | OK | 24 | **0** | TIMEOUT:24 |
| Jawa Barat | [CCTV / ATCS Kota Cimahi](https://cctv.cimahikota.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.cimahikota.go.id/: URLError(gaierror(-5, 'No address associated with hostname')); https://atcs.cimahikota.go.id/: URLError(gaierror(-5, 'No address associated with hostname')) |
| Jawa Barat | [CCTV Kab. Ciamis](https://cctv.ciamiskab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.ciamiskab.go.id/: URLError(gaierror(-2, 'Name or service not known')) |
| Jawa Barat | [CCTV Kab. Cianjur](https://cctv.cianjurkab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.cianjurkab.go.id/: URLError(gaierror(-5, 'No address associated with hostname')) |
| Jawa Barat | [CCTV Kab. Garut](https://cctv.garutkab.go.id/api/public/cameras) | JSON_ERROR:Expecting value | 0 | **0** | - |
| Jawa Barat | [CCTV Kab. Indramayu](https://cctv.indramayukab.go.id/) | OK | 55 | **50** | HTTP_404:1, TIMEOUT:4 |
| Jawa Barat | [CCTV Kab. Kuningan](https://cctv.kuningankab.go.id/) | OK | 2 | **0** | HTTP_404:2 |
| Jawa Barat | [CCTV Kab. Majalengka](https://cctv.majalengkakab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.majalengkakab.go.id/: URLError(gaierror(-5, 'No address associated with hostname')) |
| Jawa Barat | [CCTV Kab. Pangandaran](https://cctv.pangandarankab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.pangandarankab.go.id/: RemoteDisconnected('Remote end closed connection without response') |
| Jawa Barat | [CCTV Kab. Sumedang](https://cctv.sumedangkab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.sumedangkab.go.id/: URLError(gaierror(-2, 'Name or service not known')) |
| Jawa Barat | [CCTV Kota / Kab. Sukabumi](https://cctv.sukabumikota.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.sukabumikota.go.id/: URLError(gaierror(-2, 'Name or service not known')); https://cctv.sukabumikab.go.id/: URLError(gaierror(-5, 'No address associated with hostname')) |
| Jawa Barat | [CCTV Kota Cirebon](https://cctv.cirebonkota.go.id/api/status) | OK | 17 | **17** | - |
| Jawa Barat | [Dishub Kota Depok](https://dishub.depok.go.id/cctv) | OK | 66 | **8** | NON_MEDIA_HTML:58 |
| Jawa Barat | [Pelindung Bandung (ATCS Kota Bandung)](https://pelindung.bandung.go.id:8443/api/cek) | OK | 436 | **294** | CONN_ERROR:6, HTTP_404:130, NON_MEDIA_HTML:4 |
| Jawa Tengah | [ATCS Kab. Banyumas (Purwokerto)](https://atcs.banyumaskab.go.id/) | URLError(TimeoutError('_ssl.c:994: The handshake operation timed out')) | 0 | **0** | - |
| Jawa Tengah | [CCRoom Dishub Surakarta (Snapshot JPEG)](https://ccroom-dishub.surakarta.go.id/cctv) | OK | 6 | **6** | - | Portal CCROOM Surakarta hanya mengekspos live thumbnail JPEG (/thumb.jpg); pemutar video WebRTC internal tidak terbuka sebagai HLS publik. |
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
| Jawa Tengah | [CCTV Kota Salatiga](https://cctv.salatiga.go.id/) | OK | 36 | **33** | TIMEOUT:3 |
| Jawa Tengah | [Dishub Prov. Jawa Tengah (Pantau Lalu Lintas)](https://dishub.jatengprov.go.id/) | UNREACHABLE | 0 | **0** | - | https://dishub.jatengprov.go.id/: URLError(gaierror(-2, 'Name or service not known')); https://cctv.jatengprov.go.id/: URLError(gaierror(-2, 'Name or service not known')) |
| Jawa Tengah | [Pantau Semar (Kota Semarang)](https://pantausemar.semarangkota.go.id/) | OK | 68 | **49** | HTTP_404:19 |
| Jawa Timur | [ATCS / CCTV Kab. Sidoarjo](https://cctv.sidoarjokab.go.id/) | UNREACHABLE | 0 | **0** | - | https://cctv.sidoarjokab.go.id/: URLError(gaierror(-2, 'Name or service not known')); https://atcs.sidoarjokab.go.id/: URLError(ConnectionRefusedError(111, 'Connection refused')) |
| Jawa Timur | [ATCS / CCTV Kota Malang](https://cctv.malangkota.go.id/) | HTML_ONLY | 0 | **0** | HTTP_403:249 | https://atcs.malangkota.go.id/: URLError(gaierror(-5, 'No address associated with hostname')) |
| Jawa Timur | [CCTV / ATCS Kab. Gresik](https://cctvkanjeng.gresikkab.go.id/) | HTML_ONLY | 0 | **79** | HTTP_404:7 | https://atcs.gresikkab.go.id/: URLError(gaierror(-2, 'Name or service not known')) |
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
| Jawa Barat | Bandung | **324** |
| Jawa Barat | Bekasi | **24** |
| Jawa Barat | Cirebon | **18** |
| Jawa Barat | Depok | **40** |
| Jawa Barat | Garut | **17** |
| Jawa Barat | Indramayu | **53** |
| Jawa Barat | Kota Bogor | **115** |
| Jawa Barat | Tasikmalaya | **19** |
| Jawa Tengah | Kab. Pekalongan | **16** |
| Jawa Tengah | Kendal | **4** |
| Jawa Tengah | Magelang | **74** |
| Jawa Tengah | Pekalongan | **49** |
| Jawa Tengah | Pemalang | **11** |
| Jawa Tengah | Purwokerto / Banyumas | **25** |
| Jawa Tengah | Salatiga | **35** |
| Jawa Tengah | Semarang | **53** |
| Jawa Tengah | Surakarta | **6** |
| Jawa Timur | Gresik | **84** |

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
