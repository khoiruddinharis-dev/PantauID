"""Dedicated verified public HLS adapters for Java municipal portals (Kebumen & Kota Pekalongan)."""

from __future__ import annotations

from collections.abc import Callable
from concurrent.futures import ThreadPoolExecutor, as_completed
from typing import Any
from urllib.parse import urljoin

from http_utils import fetch_json
from sources_east_java_adapters import collect_east_java_adapters
from sources_west_central_java_adapters import collect_west_central_java_adapters
from models import (
    CatalogEntry,
    PortalStats,
    build_search_aliases,
    is_valid_indonesia_coord,
    normalize_url,
    offset_fallback_coord,
    parse_float,
    slugify,
)

FetchJsonFn = Callable[[str, str], tuple[int | None, Any, str | None]]

_KEBUMEN_BASE = "https://cctv.kebumenkab.go.id/"
_KEBUMEN_API = "https://cctv.kebumenkab.go.id/index.php/web/get_cctv"
_KEBUMEN_CENTER = (-7.6787, 109.6544)

_PEKALONGAN_BASE = "https://cctv.pekalongankota.go.id/"
_PEKALONGAN_API = "https://cctv.pekalongankota.go.id/api/config"
_PEKALONGAN_CENTER = (-6.8898, 109.6746)


def _default_fetch_json(url: str, referer: str) -> tuple[int | None, Any, str | None]:
    return fetch_json(url, headers={"Referer": referer}, timeout=12.0)


def harvest_kebumen(
    fetch_json_fn: FetchJsonFn | None = None,
) -> tuple[list[CatalogEntry], PortalStats]:
    """Harvests public HLS cameras from Kab. Kebumen (/index.php/web/get_cctv)."""
    portal_name = "CCTV Kab. Kebumen"
    stats = PortalStats(
        portal_name=portal_name,
        portal_url=_KEBUMEN_BASE,
        region="Jawa Tengah",
        category="STREET",
        fetch_status="UNREACHABLE",
    )
    fetcher = fetch_json_fn or _default_fetch_json
    try:
        status, data, err = fetcher(_KEBUMEN_API, _KEBUMEN_BASE)
    except Exception as exc:
        stats.notes = f"{type(exc).__name__}: {exc}"
        return [], stats

    if status in (401, 403):
        stats.fetch_status = "BLOCKED"
        stats.notes = err or f"HTTP_{status}"
        return [], stats
    if err and data is None:
        stats.fetch_status = "HTTP_ERROR" if status and status >= 400 else "UNREACHABLE"
        stats.notes = err
        return [], stats
    if not isinstance(data, list):
        stats.fetch_status = "HTML_ONLY"
        stats.notes = "Unexpected JSON root type (expected list)"
        return [], stats

    entries: list[CatalogEntry] = []
    seen_urls: set[str] = set()
    for idx, item in enumerate(data):
        if not isinstance(item, dict):
            continue
        active_val = item.get("active")
        if active_val is False or str(active_val).strip() == "0":
            continue
        raw_link = str(item.get("cctv_links") or "").strip()
        if not raw_link:
            continue
        stream_url = normalize_url(urljoin(_KEBUMEN_BASE, raw_link))
        if not stream_url.lower().startswith("https://") or stream_url.lower() in seen_urls:
            continue
        seen_urls.add(stream_url.lower())

        name = str(item.get("nama") or item.get("name") or f"CCTV Kebumen #{idx + 1}").strip()
        raw_id = str(item.get("id") or "").strip()
        cam_id = f"kebumen-{slugify(raw_id or name, 40)}"

        p_lat = parse_float(item.get("lat") or item.get("latitude"))
        p_lon = parse_float(item.get("long") or item.get("lon") or item.get("longitude"))
        estimated = not is_valid_indonesia_coord(p_lat, p_lon)
        if estimated:
            use_lat, use_lon = offset_fallback_coord(_KEBUMEN_CENTER[0], _KEBUMEN_CENTER[1], idx)
        else:
            assert p_lat is not None and p_lon is not None
            use_lat, use_lon = p_lat, p_lon

        entries.append(
            CatalogEntry(
                id=cam_id,
                name=name,
                city="Kebumen",
                province="Jawa Tengah",
                category="STREET",
                toll_road_name=None,
                km_marker=None,
                search_aliases=build_search_aliases("kebumen", "jawa tengah", name, "atcs"),
                source_portal=portal_name,
                protocol="HLS",
                stream_url=stream_url,
                snapshot_url=None,
                latitude=use_lat,
                longitude=use_lon,
                referer_header=_KEBUMEN_BASE,
                coords_estimated=estimated,
            )
        )

    stats.fetch_status = "OK"
    stats.discovered_count = len(entries)
    return entries, stats


def harvest_pekalongan_kota(
    fetch_json_fn: FetchJsonFn | None = None,
) -> tuple[list[CatalogEntry], PortalStats]:
    """
    Harvests public HLS cameras from Kota Pekalongan (/api/config).
    Explicitly ignores internal RTSP URLs/credentials and constructs public HLS paths only.
    """
    portal_name = "CCTV Kota Pekalongan"
    stats = PortalStats(
        portal_name=portal_name,
        portal_url=_PEKALONGAN_BASE,
        region="Jawa Tengah",
        category="STREET",
        fetch_status="UNREACHABLE",
    )
    fetcher = fetch_json_fn or _default_fetch_json
    try:
        status, data, err = fetcher(_PEKALONGAN_API, _PEKALONGAN_BASE)
    except Exception as exc:
        stats.notes = f"{type(exc).__name__}: {exc}"
        return [], stats

    if status in (401, 403):
        stats.fetch_status = "BLOCKED"
        stats.notes = err or f"HTTP_{status}"
        return [], stats
    if err and data is None:
        stats.fetch_status = "HTTP_ERROR" if status and status >= 400 else "UNREACHABLE"
        stats.notes = err
        return [], stats
    if not isinstance(data, dict) or not isinstance(data.get("streams"), dict):
        stats.fetch_status = "HTML_ONLY"
        stats.notes = "Missing streams dictionary in /api/config"
        return [], stats

    entries: list[CatalogEntry] = []
    seen_urls: set[str] = set()
    fallback_idx = 0

    for stream_uuid, stream_obj in data["streams"].items():
        if not isinstance(stream_obj, dict):
            continue
        channels = stream_obj.get("channels")
        if not isinstance(channels, dict):
            continue
        stream_cat = str(stream_obj.get("category") or "atcs").strip()
        for ch_id, ch_obj in channels.items():
            if not isinstance(ch_obj, dict):
                continue
            raw_public = ch_obj.get("public", 1)
            try:
                is_public = int(raw_public) == 1 if not isinstance(raw_public, bool) else raw_public
            except (ValueError, TypeError):
                is_public = bool(raw_public)
            if not is_public:
                continue

            # Never read ch_obj["url"] (contains internal RTSP credentials); construct public HLS only.
            public_hls = normalize_url(
                f"{_PEKALONGAN_BASE}stream/{stream_uuid}/channel/{ch_id}/hls/live/index.m3u8"
            )
            if not public_hls.lower().startswith("https://") or public_hls.lower() in seen_urls:
                continue
            seen_urls.add(public_hls.lower())

            name = str(ch_obj.get("name") or f"CCTV Pekalongan {stream_uuid[:8]}").strip()
            cam_id = f"pekalongan-kota-{slugify(f'{stream_uuid}-{ch_id}', 40)}"
            p_lat = parse_float(ch_obj.get("latitude") or ch_obj.get("lat"))
            p_lon = parse_float(ch_obj.get("longitude") or ch_obj.get("lon") or ch_obj.get("lng"))
            estimated = not is_valid_indonesia_coord(p_lat, p_lon)
            if estimated:
                use_lat, use_lon = offset_fallback_coord(_PEKALONGAN_CENTER[0], _PEKALONGAN_CENTER[1], fallback_idx)
            else:
                assert p_lat is not None and p_lon is not None
                use_lat, use_lon = p_lat, p_lon
            fallback_idx += 1

            entries.append(
                CatalogEntry(
                    id=cam_id,
                    name=name,
                    city="Pekalongan",
                    province="Jawa Tengah",
                    category="STREET",
                    toll_road_name=None,
                    km_marker=None,
                    search_aliases=build_search_aliases("pekalongan", "kota pekalongan", "jawa tengah", name, stream_cat),
                    source_portal=portal_name,
                    protocol="HLS",
                    stream_url=public_hls,
                    snapshot_url=None,
                    latitude=use_lat,
                    longitude=use_lon,
                    referer_header=_PEKALONGAN_BASE,
                    coords_estimated=estimated,
                )
            )

    stats.fetch_status = "OK"
    stats.discovered_count = len(entries)
    return entries, stats


def collect_dedicated_java_adapters() -> tuple[list[CatalogEntry], dict[str, PortalStats]]:
    """Runs dedicated verified Java municipal adapters concurrently."""
    adapters = [harvest_kebumen, harvest_pekalongan_kota]
    all_entries: list[CatalogEntry] = []
    stats_map: dict[str, PortalStats] = {}
    with ThreadPoolExecutor(max_workers=4) as pool:
        futures = [pool.submit(fn) for fn in adapters]
        for fut in as_completed(futures):
            entries, stats = fut.result()
            all_entries.extend(entries)
            stats_map[stats.portal_name] = stats

    ej_entries, ej_stats = collect_east_java_adapters()
    all_entries.extend(ej_entries)
    stats_map.update(ej_stats)

    wc_entries, wc_stats = collect_west_central_java_adapters()
    all_entries.extend(wc_entries)
    stats_map.update(wc_stats)
    return all_entries, stats_map
