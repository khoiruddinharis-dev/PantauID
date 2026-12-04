"""Shared helpers and imports for municipal CCTV adapters."""

from __future__ import annotations

import html as html_lib
import json
import re
from typing import Any
from urllib.parse import parse_qs, urljoin, urlsplit

from http_utils import fetch_json, fetch_text, new_cookie_opener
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

__all__ = [
    "html_lib", "json", "re", "Any", "parse_qs", "urljoin", "urlsplit",
    "fetch_json", "fetch_text", "new_cookie_opener", "CatalogEntry", "PortalStats",
    "build_search_aliases", "is_valid_indonesia_coord", "normalize_url",
    "offset_fallback_coord", "parse_float", "slugify",
    "_decode_json_after_marker", "_make_entry", "_init_stats",
]

def _decode_json_after_marker(text: str, marker_regex: str) -> Any | None:
    match = re.search(marker_regex, text)
    if not match:
        return None
    start = match.end()
    while start < len(text) and text[start] not in "[{":
        start += 1
    if start >= len(text):
        return None
    try:
        obj, _ = json.JSONDecoder().raw_decode(text[start:])
        return obj
    except json.JSONDecodeError:
        return None

def _make_entry(
    *,
    cam_id: str,
    name: str,
    city: str,
    province: str,
    portal_name: str,
    stream_url: str,
    lat: Any,
    lon: Any,
    fallback_center: tuple[float, float],
    fallback_index: int,
    referer: str,
    protocol: str = "HLS",
    snapshot_url: str | None = None,
    category: str = "STREET",
    extra_aliases: str = "",
) -> tuple[CatalogEntry, bool]:
    p_lat = parse_float(lat)
    p_lon = parse_float(lon)
    estimated = not is_valid_indonesia_coord(p_lat, p_lon)
    if estimated:
        use_lat, use_lon = offset_fallback_coord(fallback_center[0], fallback_center[1], fallback_index)
    else:
        assert p_lat is not None and p_lon is not None
        use_lat, use_lon = p_lat, p_lon
    clean_url = normalize_url(stream_url)
    clean_snap = normalize_url(snapshot_url) if snapshot_url else (clean_url if protocol == "SNAPSHOT" else None)
    entry = CatalogEntry(
        id=cam_id,
        name=re.sub(r"\s+", " ", name).strip(),
        city=city,
        province=province,
        category=category,
        toll_road_name=None,
        km_marker=None,
        search_aliases=build_search_aliases(city, province, name, extra_aliases),
        source_portal=portal_name,
        protocol=protocol,
        stream_url=clean_url,
        snapshot_url=clean_snap,
        latitude=use_lat,
        longitude=use_lon,
        referer_header=referer,
        coords_estimated=estimated,
    )
    return entry, estimated

def _init_stats(name: str, url: str, region: str, category: str = "STREET") -> PortalStats:
    return PortalStats(portal_name=name, portal_url=url, region=region, category=category, fetch_status="OK")
