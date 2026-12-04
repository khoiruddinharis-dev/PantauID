"""Municipal CCTV adapter dispatch and bounded unavailable-portal telemetry."""

from __future__ import annotations

from concurrent.futures import ThreadPoolExecutor, as_completed

from auto_discovery import discover_java_public_cctv
from http_utils import fetch_text
from models import CatalogEntry, PortalStats
from sources_java_adapters import collect_dedicated_java_adapters
from sources_municipal_west import harvest_yogyakarta, harvest_bandung, harvest_magelang, harvest_tasikmalaya
from sources_municipal_southwest import harvest_depok, harvest_bekasi, harvest_kab_tangerang, harvest_kota_serang
from sources_municipal_central import harvest_kota_bogor, harvest_garut, harvest_indramayu, harvest_banyumas, harvest_salatiga
from sources_municipal_central_extra import harvest_pekalongan_kab, harvest_pemalang, harvest_solo, harvest_kendal
from sources_municipal_lebak import harvest_lebak
from lebak_streams import is_lebak_camera_entry, prefer_one_lebak_stream_per_camera

UNAVAILABLE_PORTAL_PROBES: tuple[tuple[str, str, str, str, str], ...] = (
    ("DKI Jakarta SmartCity", "https://smartcity.jakarta.go.id/cctv", "DKI Jakarta", "BLOCKED", "Mengembalikan halaman 'Akses Dibatasi' tanpa feed publik"),
    ("Jakarta Balitower CCTV", "https://cctv.balitower.co.id/", "DKI Jakarta", "UNREACHABLE", "Koneksi timeout saat diakses dari luar jaringan internal"),
    ("Kota Surabaya (SITS Dishub)", "https://sits.surabaya.go.id/", "Jawa Timur", "UNREACHABLE", "DNS NXDOMAIN; dishub.surabaya.go.id hanya menautkan aplikasi Android SITS"),
    ("Kota Tangerang", "https://live.tangerangkota.go.id/", "Banten", "UNREACHABLE", "DNS NXDOMAIN pada subdomain live/cctv/atcs.tangerangkota.go.id"),
    ("Kota Tangerang Selatan", "https://cctv.tangerangselatankota.go.id/", "Banten", "UNREACHABLE", "DNS NXDOMAIN pada portal Tangsel"),
    ("Kab. Bogor ITS CCTV", "https://itscctv-dishub.bogorkab.go.id/api/v3/pv/ldevice", "Jawa Barat", "UNREACHABLE", "API daftar lokasi aktif namun proxy stream HLS timeout / HTML"),
    ("Kota Malang", "https://cctv.malangkota.go.id/", "Jawa Timur", "TOKEN_GATED", "Daftar kamera tersedia di API v2 namun endpoint HLS mengembalikan 403/404"),
    ("Kab. Brebes", "https://cctv.brebeskab.go.id/api/gis/cameras", "Jawa Tengah", "BLOCKED", "Endpoint GIS kamera mengembalikan HTTP 401 Unauthorized"),
    ("Kab. Jombang", "https://cctv.jombangkab.go.id/", "Jawa Timur", "TOKEN_GATED", "Menggunakan ZoneMinder nph-zms dengan JWT token singkat (kedaluwarsa)"),
    ("Kab. Tuban", "https://cctv.tubankab.go.id/api/geometries", "Jawa Timur", "UNREACHABLE", "Stream port :8888 HTTP timeout & ditolak kebijakan cleartext Android"),
    ("Kab. Sidoarjo", "https://atcs.sidoarjokab.go.id/", "Jawa Timur", "UNREACHABLE", "Connection refused / timeout"),
    ("Kab. Sleman & Kab. Bantul", "https://cctv.slemankab.go.id/", "DI Yogyakarta", "UNREACHABLE", "DNS NXDOMAIN pada subdomain cctv.slemankab / cctv.bantulkab"),
    ("Kab. Karawang & Kota Sukabumi", "https://cctv.karawangkab.go.id/", "Jawa Barat", "UNREACHABLE", "DNS NXDOMAIN pada subdomain cctv/atcs publik"),
    ("RTTMC Kemenhub (Nasional)", "https://rttmc.dephub.go.id/", "Nasional", "UNREACHABLE", "DNS NXDOMAIN pada portal publik RTTMC/Hubdat"),
)

def collect_unavailable_portal_logs() -> list[PortalStats]:
    """Probes major unavailable/gated portals live to verify current status honestly."""
    def check_one(item: tuple[str, str, str, str, str]) -> PortalStats:
        name, url, region, default_status, note = item
        st, text, err = fetch_text(url, timeout=6.0, max_bytes=32768)
        observed = note
        if st is None:
            status_code = "UNREACHABLE"
            if "getaddrinfo" in (err or ""):
                observed = f"{note} (terkonfirmasi: DNS_ERROR)"
            else:
                observed = f"{note} ({err or 'timeout'})"
        elif st in (401, 403):
            status_code = "BLOCKED"
            observed = f"{note} (terkonfirmasi HTTP {st})"
        elif "akses dibatasi" in text.lower():
            status_code = "BLOCKED"
            observed = f"{note} (terkonfirmasi HTTP {st}: Akses Dibatasi)"
        else:
            status_code = default_status
            observed = f"{note} (status portal HTTP {st})"
        return PortalStats(
            portal_name=name,
            portal_url=url,
            region=region,
            category="STREET",
            fetch_status=status_code,
            notes=observed,
        )

    with ThreadPoolExecutor(max_workers=8) as pool:
        return list(pool.map(check_one, UNAVAILABLE_PORTAL_PROBES))

def collect_all_municipal_candidates() -> tuple[list[CatalogEntry], dict[str, PortalStats], list[PortalStats]]:
    """Runs all municipal portal adapters concurrently and returns candidates + audit telemetry."""
    harvesters = [
        harvest_yogyakarta,
        harvest_bandung,
        harvest_magelang,
        harvest_tasikmalaya,
        harvest_depok,
        harvest_bekasi,
        harvest_kab_tangerang,
        harvest_kota_serang,
        harvest_kota_bogor,
        harvest_garut,
        harvest_indramayu,
        harvest_banyumas,
        harvest_salatiga,
        harvest_pekalongan_kab,
        harvest_pemalang,
        harvest_solo,
        harvest_kendal,
    ]
    all_entries: list[CatalogEntry] = []
    stats_map: dict[str, PortalStats] = {}
    with ThreadPoolExecutor(max_workers=8) as pool:
        futures = [pool.submit(fn) for fn in harvesters]
        for fut in as_completed(futures):
            entries, stats = fut.result()
            all_entries.extend(entries)
            stats_map[stats.portal_name] = stats

    adapter_entries, adapter_stats = collect_dedicated_java_adapters()
    all_entries.extend(adapter_entries)
    stats_map.update(adapter_stats)

    discovered_entries, discovered_stats = discover_java_public_cctv()
    lebak_entries, lebak_stats = harvest_lebak()
    if lebak_entries:
        discovered_entries = [entry for entry in discovered_entries if not is_lebak_camera_entry(entry)]
        discovered_entries.extend(lebak_entries)
        discovered_stats = [stat for stat in discovered_stats if stat.portal_name != lebak_stats.portal_name]
        discovered_stats.append(lebak_stats)
    else:
        discovered_entries = prefer_one_lebak_stream_per_camera(discovered_entries)
    all_entries.extend(discovered_entries)
    for d_stat in discovered_stats:
        stats_map[d_stat.portal_name] = d_stat

    unavailable = collect_unavailable_portal_logs()
    return all_entries, stats_map, unavailable
