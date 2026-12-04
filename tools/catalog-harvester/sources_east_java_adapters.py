"""Dedicated verified public HTTPS HLS adapters for East Java (Kota Malang & Kab. Gresik)."""

from __future__ import annotations

import json
import math
from collections.abc import Callable
from concurrent.futures import ThreadPoolExecutor, as_completed
from typing import Any
from urllib.parse import urljoin

from http_utils import fetch_json, fetch_text, new_cookie_opener
from models import (
    CatalogEntry,
    PortalStats,
    build_search_aliases,
    normalize_url,
    offset_fallback_coord,
    parse_float,
    slugify,
)

MalangFetchFn = Callable[[], tuple[int | None, Any, str | None]]
GresikFetchFn = Callable[[str, str], tuple[int | None, Any, str | None]]

_MALANG_BASE = "https://cctv.malangkota.go.id/"
_MALANG_PAGE = "https://cctv.malangkota.go.id/sebaran-cctv"
_MALANG_API = "https://cctv.malangkota.go.id/api/v2/get-cameras"
_MALANG_STREAM_PREFIX = "https://cctv.malangkota.go.id/cctv-stream/streams/"
_MALANG_CENTER = (-7.966620, 112.632632)

_GRESIK_BASE = "https://cctvkanjeng.gresikkab.go.id/"
_GRESIK_API_TMPL = "https://cctvkanjeng.gresikkab.go.id/api/v1/public/cctv?page={page}&page_size={page_size}"
_GRESIK_CENTER = (-7.156600, 112.655500)


def is_east_java_coord(lat: float | None, lon: float | None) -> bool:
    """Validates East Java coordinates including Bawean Island (north up to -5.5)."""
    if lat is None or lon is None:
        return False
    if math.isnan(lat) or math.isnan(lon) or math.isinf(lat) or math.isinf(lon):
        return False
    return -9.0 <= lat <= -5.5 and 110.5 <= lon <= 115.0


def _default_malang_fetch() -> tuple[int | None, Any, str | None]:
    opener = new_cookie_opener()
    st_page, _, err_page = fetch_text(_MALANG_PAGE, timeout=10.0, opener=opener)
    if st_page is None or st_page >= 400:
        return st_page, None, err_page or f"PAGE_HTTP_{st_page}"
    return fetch_json(
        _MALANG_API,
        data=b"m_kecamatan_id=99",
        headers={
            "Referer": _MALANG_PAGE,
            "Origin": "https://cctv.malangkota.go.id",
            "X-Requested-With": "XMLHttpRequest",
            "Content-Type": "application/x-www-form-urlencoded",
        },
        timeout=12.0,
        opener=opener,
    )


def _default_gresik_fetch(url: str, referer: str) -> tuple[int | None, Any, str | None]:
    return fetch_json(url, headers={"Referer": referer}, timeout=12.0)


def harvest_malang_kota(
    fetch_fn: MalangFetchFn | None = None,
) -> tuple[list[CatalogEntry], PortalStats]:
    """Harvests public HLS cameras from Kota Malang (/sebaran-cctv -> POST /api/v2/get-cameras)."""
    portal_name = "ATCS / CCTV Kota Malang"
    stats = PortalStats(
        portal_name=portal_name,
        portal_url=_MALANG_PAGE,
        region="Jawa Timur",
        category="STREET",
        fetch_status="UNREACHABLE",
    )
    fetcher = fetch_fn or _default_malang_fetch
    try:
        status, data, err = fetcher()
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
    if not isinstance(data, dict) or not isinstance(data.get("msg_detail"), dict):
        stats.fetch_status = "HTML_ONLY"
        stats.notes = "Unexpected Malang API payload"
        return [], stats

    msg_main = data.get("msg_main")
    if isinstance(msg_main, dict) and msg_main.get("status") is False:
        stats.fetch_status = "HTTP_ERROR"
        stats.notes = str(msg_main.get("msg") or "Malang API status=false")
        return [], stats

    raw_list = data["msg_detail"].get("list_data")
    if not isinstance(raw_list, list):
        stats.fetch_status = "HTML_ONLY"
        stats.notes = "Missing msg_detail.list_data"
        return [], stats

    entries: list[CatalogEntry] = []
    seen_urls: set[str] = set()
    for idx, item in enumerate(raw_list):
        if not isinstance(item, dict):
            continue
        if str(item.get("status", "1")).strip() == "0":
            continue
        stream_id = str(item.get("stream_id") or "").strip()
        if not stream_id:
            continue
        stream_url = normalize_url(f"{_MALANG_STREAM_PREFIX}{stream_id}.m3u8")
        if not stream_url.lower().startswith("https://") or stream_url.lower() in seen_urls:
            continue
        seen_urls.add(stream_url.lower())

        name = str(item.get("name") or f"CCTV Malang #{idx + 1}").strip()
        kecamatan = str(item.get("nama_kecamatan") or "").strip()
        raw_id = str(item.get("id") or stream_id).strip()
        cam_id = f"malang-{slugify(raw_id, 40)}"

        p_lat = parse_float(item.get("latitude") or item.get("lat"))
        p_lon = parse_float(item.get("longitude") or item.get("lon") or item.get("lng"))
        estimated = not is_east_java_coord(p_lat, p_lon)
        if estimated:
            use_lat, use_lon = offset_fallback_coord(_MALANG_CENTER[0], _MALANG_CENTER[1], idx)
        else:
            assert p_lat is not None and p_lon is not None
            use_lat, use_lon = p_lat, p_lon

        entries.append(
            CatalogEntry(
                id=cam_id,
                name=name,
                city="Malang",
                province="Jawa Timur",
                category="STREET",
                toll_road_name=None,
                km_marker=None,
                search_aliases=build_search_aliases("malang", "kota malang", "jawa timur", "jatim", name, kecamatan, "atcs"),
                source_portal=portal_name,
                protocol="HLS",
                stream_url=stream_url,
                snapshot_url=None,
                latitude=use_lat,
                longitude=use_lon,
                referer_header=_MALANG_PAGE,
                coords_estimated=estimated,
            )
        )

    stats.fetch_status = "OK"
    stats.discovered_count = len(entries)
    return entries, stats


def harvest_gresik(
    fetch_json_fn: GresikFetchFn | None = None,
) -> tuple[list[CatalogEntry], PortalStats]:
    """Harvests public HLS cameras from Kab. Gresik (paginated /api/v1/public/cctv)."""
    portal_name = "CCTV / ATCS Kab. Gresik"
    stats = PortalStats(
        portal_name=portal_name,
        portal_url=_GRESIK_BASE,
        region="Jawa Timur",
        category="STREET",
        fetch_status="UNREACHABLE",
    )
    fetcher = fetch_json_fn or _default_gresik_fetch
    page_size = 100
    all_items: list[dict[str, Any]] = []

    for page in range(1, 21):
        url = _GRESIK_API_TMPL.format(page=page, page_size=page_size)
        try:
            status, data, err = fetcher(url, _GRESIK_BASE)
        except Exception as exc:
            stats.notes = f"{type(exc).__name__}: {exc}"
            return [], stats

        if status in (401, 403):
            stats.fetch_status = "BLOCKED"
            stats.notes = err or f"HTTP_{status}"
            return [], stats
        if err and data is None:
            if page == 1:
                stats.fetch_status = "HTTP_ERROR" if status and status >= 400 else "UNREACHABLE"
                stats.notes = err
                return [], stats
            break
        if not isinstance(data, dict) or not isinstance(data.get("items"), list):
            if page == 1:
                stats.fetch_status = "HTML_ONLY"
                stats.notes = "Missing items list in Gresik API"
                return [], stats
            break

        batch = [x for x in data["items"] if isinstance(x, dict)]
        all_items.extend(batch)
        total = int(data.get("total") or len(all_items))
        if not batch or len(all_items) >= total:
            break

    entries: list[CatalogEntry] = []
    seen_urls: set[str] = set()
    for idx, item in enumerate(all_items):
        raw_status = str(item.get("status") or "online").strip().lower()
        if raw_status in ("offline", "inactive", "0", "false"):
            continue
        raw_hls = str(item.get("hls_url") or "").strip()
        if not raw_hls or "rtsp://" in raw_hls.lower():
            continue
        stream_url = normalize_url(urljoin(_GRESIK_BASE, raw_hls))
        if not stream_url.lower().startswith("https://") or stream_url.lower() in seen_urls:
            continue
        seen_urls.add(stream_url.lower())

        raw_thumb = str(item.get("thumbnail") or "").strip()
        snap_url = normalize_url(urljoin(_GRESIK_BASE, raw_thumb)) if raw_thumb else None
        if snap_url and not snap_url.lower().startswith("https://"):
            snap_url = None

        name = str(item.get("name") or f"CCTV Gresik #{idx + 1}").strip()
        loc_name = str(item.get("location_name") or "").strip()
        raw_id = str(item.get("id") or name).strip()
        cam_id = f"gresik-{slugify(raw_id, 40)}"

        p_lat = parse_float(item.get("latitude") or item.get("lat"))
        p_lon = parse_float(item.get("longitude") or item.get("lon") or item.get("lng"))
        estimated = not is_east_java_coord(p_lat, p_lon)
        if estimated:
            use_lat, use_lon = offset_fallback_coord(_GRESIK_CENTER[0], _GRESIK_CENTER[1], idx)
        else:
            assert p_lat is not None and p_lon is not None
            use_lat, use_lon = p_lat, p_lon

        entries.append(
            CatalogEntry(
                id=cam_id,
                name=name,
                city="Gresik",
                province="Jawa Timur",
                category="STREET",
                toll_road_name=None,
                km_marker=None,
                search_aliases=build_search_aliases("gresik", "kab. gresik", "jawa timur", "jatim", name, loc_name, "bawean atcs"),
                source_portal=portal_name,
                protocol="HLS",
                stream_url=stream_url,
                snapshot_url=snap_url,
                latitude=use_lat,
                longitude=use_lon,
                referer_header=_GRESIK_BASE,
                coords_estimated=estimated,
            )
        )

    stats.fetch_status = "OK"
    stats.discovered_count = len(entries)
    return entries, stats


def collect_east_java_adapters() -> tuple[list[CatalogEntry], dict[str, PortalStats]]:
    """Runs dedicated East Java adapters concurrently."""
    adapters = [harvest_malang_kota, harvest_gresik]
    all_entries: list[CatalogEntry] = []
    stats_map: dict[str, PortalStats] = {}
    with ThreadPoolExecutor(max_workers=2) as pool:
        futures = [pool.submit(fn) for fn in adapters]
        for fut in as_completed(futures):
            entries, stats = fut.result()
            all_entries.extend(entries)
            stats_map[stats.portal_name] = stats
    return all_entries, stats_map
