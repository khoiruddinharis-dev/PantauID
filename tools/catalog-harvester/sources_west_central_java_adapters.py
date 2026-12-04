"""Verified public HLS adapters for Semarang PANTAUSEMAR and Cirebon Mata Hatiku."""

from __future__ import annotations

import hashlib
import html
import json
import re
from collections.abc import Callable
from concurrent.futures import ThreadPoolExecutor, as_completed
from typing import Any
from urllib.parse import quote, urlsplit

from http_utils import fetch_json, fetch_text
from models import CatalogEntry, PortalStats, build_search_aliases, normalize_url, parse_float, slugify

FetchTextFn = Callable[[str], tuple[int | None, str, str | None]]
FetchJsonFn = Callable[[str], tuple[int | None, Any, str | None]]

_SEMARANG_URL = "https://pantausemar.semarangkota.go.id/"
_SEMARANG_STREAM_HOST = "livepantau.semarangkota.go.id"
_CIREBON_URL = "https://cctv.cirebonkota.go.id/"
_CIREBON_API = _CIREBON_URL + "api/status"
_SEMARANG_BOUNDS = (-7.20, -6.85, 110.25, 110.55)
_CIREBON_BOUNDS = (-6.85, -6.60, 108.45, 108.66)
_AUTH_QUERY_KEYS = {"token", "access_token", "auth", "key", "api_key", "session", "password", "credential"}


def _stats(name: str, url: str, province: str) -> PortalStats:
    return PortalStats(name, url, province, "STREET", "UNREACHABLE")


def _default_text(url: str) -> tuple[int | None, str, str | None]:
    return fetch_text(url, timeout=8.0, max_bytes=2_000_000)


def _default_json(url: str) -> tuple[int | None, Any, str | None]:
    return fetch_json(url, timeout=8.0)


def _decode_after_marker(text: str, marker: str) -> Any | None:
    source = html.unescape(text).replace("\\/", "/")
    match = re.search(marker, source)
    if not match:
        return None
    start = match.end()
    while start < len(source) and source[start] not in "[{":
        start += 1
    if start == len(source):
        return None
    try:
        return json.JSONDecoder().raw_decode(source[start:])[0]
    except json.JSONDecodeError:
        return None


def _active(value: Any) -> bool:
    if value is None:
        return True
    return str(value).strip().lower() in {"1", "true", "online", "active", "aktif", "yes"}


def _inside(lat: float | None, lon: float | None, bounds: tuple[float, float, float, float]) -> bool:
    if lat is None or lon is None:
        return False
    min_lat, max_lat, min_lon, max_lon = bounds
    return min_lat <= lat <= max_lat and min_lon <= lon <= max_lon


def _safe_hls(url: str, host: str) -> str | None:
    cleaned = normalize_url(url)
    parts = urlsplit(cleaned)
    query_keys = {key.lower() for key in dict.fromkeys(re.findall(r"(?:^|&)([^=&]+)=", parts.query))}
    if (
        parts.scheme.lower() != "https"
        or (parts.hostname or "").lower() != host
        or parts.username
        or parts.password
        or not parts.path.lower().endswith(".m3u8")
        or _AUTH_QUERY_KEYS.intersection(query_keys)
    ):
        return None
    return cleaned


def harvest_semarang_pantausemar(fetch_text_fn: FetchTextFn | None = None) -> tuple[list[CatalogEntry], PortalStats]:
    """Parses public, active, geolocated Semarang HLS streams from the official portal page."""
    stats = _stats("Pantau Semar (Kota Semarang)", _SEMARANG_URL, "Jawa Tengah")
    fetcher = fetch_text_fn or _default_text
    try:
        status, text, error = fetcher(_SEMARANG_URL)
    except Exception as exc:
        stats.notes = f"{type(exc).__name__}: {exc}"
        return [], stats
    if status != 200 or not text:
        stats.fetch_status = error or f"HTTP_{status}"
        return [], stats

    data = _decode_after_marker(text, r"var\s+cctvs\s*=")
    if not isinstance(data, list):
        stats.fetch_status = "PARSE_ERROR"
        stats.notes = "PANTAUSEMAR cctvs payload is not a list"
        return [], stats

    entries: list[CatalogEntry] = []
    seen_urls: set[str] = set()
    for index, item in enumerate(data):
        if not isinstance(item, dict):
            continue
        lat = parse_float(item.get("lat"))
        lon = parse_float(item.get("lng"))
        if not _inside(lat, lon, _SEMARANG_BOUNDS):
            continue
        links = item.get("links")
        if not isinstance(links, list):
            continue
        stream = ""
        selected: dict[str, Any] = {}
        for link in links:
            if not isinstance(link, dict) or not _active(link.get("status")) or not _active(link.get("is_preview")):
                continue
            candidate = _safe_hls(str(link.get("url") or ""), _SEMARANG_STREAM_HOST)
            if candidate:
                stream, selected = candidate, link
                break
        if not stream or stream in seen_urls:
            continue
        seen_urls.add(stream)

        camera_id = str(item.get("cctv_id") or index).strip()
        name = str(selected.get("name") or item.get("name") or item.get("owner_name") or f"CCTV Semarang {camera_id}").strip()
        suffix = hashlib.sha256(stream.encode("utf-8")).hexdigest()[:8]
        entries.append(CatalogEntry(
            id=f"smg-{slugify(camera_id, 20)}-{suffix}",
            name=name,
            city="Semarang",
            province="Jawa Tengah",
            category="STREET",
            toll_road_name=None,
            km_marker=None,
            search_aliases=build_search_aliases("Semarang", "Jawa Tengah", name, str(item.get("owner_name") or ""), "Pantau Semar"),
            source_portal=stats.portal_name,
            protocol="HLS",
            stream_url=stream,
            snapshot_url=None,
            latitude=lat,
            longitude=lon,
            referer_header=_SEMARANG_URL,
            coords_estimated=False,
        ))

    stats.fetch_status = "OK"
    stats.discovered_count = len(entries)
    return entries, stats


def harvest_cirebon_matahatiku(fetch_json_fn: FetchJsonFn | None = None) -> tuple[list[CatalogEntry], PortalStats]:
    """Parses online, geolocated Cirebon HLS streams from the public Mata Hatiku API."""
    stats = _stats("CCTV Kota Cirebon", _CIREBON_API, "Jawa Barat")
    fetcher = fetch_json_fn or _default_json
    try:
        status, data, error = fetcher(_CIREBON_API)
    except Exception as exc:
        stats.notes = f"{type(exc).__name__}: {exc}"
        return [], stats
    if status != 200 or not isinstance(data, list):
        stats.fetch_status = error or f"HTTP_{status}"
        if status == 200:
            stats.fetch_status = "PARSE_ERROR"
            stats.notes = "Cirebon API payload is not a list"
        return [], stats

    entries: list[CatalogEntry] = []
    seen_urls: set[str] = set()
    seen_ids: set[str] = set()
    for item in data:
        if not isinstance(item, dict) or not _active(item.get("online")) or not item.get("online"):
            continue
        slug = str(item.get("slug") or "").strip()
        if not re.fullmatch(r"[A-Za-z0-9_-]+", slug):
            continue
        lat = parse_float(item.get("lat"))
        lon = parse_float(item.get("lon"))
        if not _inside(lat, lon, _CIREBON_BOUNDS):
            continue
        stream = _safe_hls(f"{_CIREBON_URL}hls/{quote(slug, safe='')}/index.m3u8", "cctv.cirebonkota.go.id")
        if not stream or stream in seen_urls:
            continue
        camera_id = f"crb-{slugify(slug, 24)}"
        if camera_id in seen_ids:
            continue
        seen_urls.add(stream)
        seen_ids.add(camera_id)
        name = str(item.get("name") or slug).strip()
        entries.append(CatalogEntry(
            id=camera_id,
            name=name,
            city="Cirebon",
            province="Jawa Barat",
            category="STREET",
            toll_road_name=None,
            km_marker=None,
            search_aliases=build_search_aliases("Cirebon", "Jawa Barat", name, "Mata Hatiku CCTV"),
            source_portal=stats.portal_name,
            protocol="HLS",
            stream_url=stream,
            snapshot_url=None,
            latitude=lat,
            longitude=lon,
            referer_header=_CIREBON_URL,
            coords_estimated=False,
        ))

    stats.fetch_status = "OK"
    stats.discovered_count = len(entries)
    return entries, stats


def _deduplicate(entries: list[CatalogEntry]) -> list[CatalogEntry]:
    unique: list[CatalogEntry] = []
    seen_urls: set[str] = set()
    seen_ids: set[str] = set()
    for entry in entries:
        url_key = normalize_url(entry.stream_url).lower()
        if not url_key or url_key in seen_urls:
            continue
        base_id = entry.id
        candidate_id = base_id
        if candidate_id in seen_ids:
            candidate_id = f"{base_id}-{hashlib.sha256(url_key.encode('utf-8')).hexdigest()[:8]}"
            suffix = 2
            while candidate_id in seen_ids:
                candidate_id = f"{base_id}-{suffix}"
                suffix += 1
            entry.id = candidate_id
        seen_urls.add(url_key)
        seen_ids.add(candidate_id)
        unique.append(entry)
    return unique


def collect_west_central_java_adapters(
    *, fetch_text_fn: FetchTextFn | None = None, fetch_json_fn: FetchJsonFn | None = None,
) -> tuple[list[CatalogEntry], dict[str, PortalStats]]:
    """Runs the West/Central Java adapters concurrently and deduplicates IDs and stream URLs."""
    adapters = (
        lambda: harvest_semarang_pantausemar(fetch_text_fn),
        lambda: harvest_cirebon_matahatiku(fetch_json_fn),
    )
    entries: list[CatalogEntry] = []
    stats: dict[str, PortalStats] = {}
    with ThreadPoolExecutor(max_workers=2) as pool:
        futures = [pool.submit(adapter) for adapter in adapters]
        for future in as_completed(futures):
            found, portal_stats = future.result()
            entries.extend(found)
            stats[portal_stats.portal_name] = portal_stats
    return _deduplicate(entries), stats
