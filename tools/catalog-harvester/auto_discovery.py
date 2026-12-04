"""Java-wide public CCTV auto-discovery engine (1-hop same-origin, strict HTTPS, spatial dedup)."""

from __future__ import annotations

import html as html_lib
import json
import math
import os
import re
from collections.abc import Callable
from concurrent.futures import ThreadPoolExecutor, as_completed
from typing import Any
from urllib.parse import urljoin, urlsplit

from http_utils import fetch_text
from java_regions import JAVA_PORTAL_SEEDS, JavaPortalSeed, is_java_coord
from models import (
    CatalogEntry,
    PortalStats,
    build_search_aliases,
    normalize_province,
    normalize_url,
    offset_fallback_coord,
    parse_float,
    slugify,
)

FetchFn = Callable[[str, str | None], tuple[int | None, str]]

_CCTV_INDICATORS = (
    "cctv",
    "cam",
    "atcs",
    "snapshot",
    "capture",
    "stream",
    "traffic",
    "pantau",
)
_STATIC_ASSET_EXCLUDES = (
    "/logo",
    "/icon",
    "/banner",
    "/avatar",
    "/favicon",
    "/assets/",
    "/wp-content/",
)
_STREAM_REF_RE = re.compile(
    r"""(?i)(?:https?://[^\s"'<>\\]+|(?:/|\./)[a-z0-9_./~%-]+)"""
    r"""(?:\.m3u8(?:\?[^\s"'<>\\]*)?|\.jpe?g(?:\?[^\s"'<>\\]*)?|[^\s"'<>\\]*(?:mjpeg|mjpg)[^\s"'<>\\]*)"""
)
_ENDPOINT_REF_RE = re.compile(
    r"""(?i)(?:https?://[^\s"'<>\\]+|(?:/|\./)[a-z0-9_./~%-]+)"""
    r"""(?:\.(?:json|geojson)(?:\?[^\s"'<>\\]*)?|/(?:api|cctv|atcs|cameras?|streams?|map)[^\s"'<>\\]*)"""
)
_LAT_KEYS = ("lat", "latitude", "y", "coord_lat")
_LON_KEYS = ("lon", "lng", "long", "longitude", "x", "coord_lon")
_NAME_KEYS = ("name", "nama", "title", "lokasi", "location", "simpang", "cctv_name", "camera_name", "label")
_STREAM_KEYS = ("streamUrl", "stream_url", "stream", "url", "hls", "hls_url", "m3u8", "video_url", "src", "link")
_SNAP_KEYS = ("snapshotUrl", "snapshot_url", "snapshot", "thumb", "thumbnail", "image", "img")


def _default_fetch(url: str, referer: str | None) -> tuple[int | None, str]:
    headers = {"Referer": referer} if referer else None
    status, text, err = fetch_text(url, headers=headers, timeout=8.0, max_bytes=2_000_000)
    if err and status is None:
        return None, err
    return status, text


def _haversine_meters(lat1: float, lon1: float, lat2: float, lon2: float) -> float:
    r = 6_371_000.0
    p1, p2 = math.radians(lat1), math.radians(lat2)
    dp = math.radians(lat2 - lat1)
    dl = math.radians(lon2 - lon1)
    a = math.sin(dp / 2.0) ** 2 + math.cos(p1) * math.cos(p2) * math.sin(dl / 2.0) ** 2
    return 2.0 * r * math.atan2(math.sqrt(a), math.sqrt(1.0 - a))


def _norm_name(text: str) -> str:
    return re.sub(r"[^a-z0-9]+", " ", text.lower()).strip()


def _names_very_similar(a: str, b: str) -> bool:
    na, nb = _norm_name(a), _norm_name(b)
    if not na or not nb:
        return False
    if na == nb or na in nb or nb in na:
        return True
    ta, tb = set(na.split()), set(nb.split())
    if not ta or not tb:
        return False
    overlap = len(ta & tb) / max(len(ta), len(tb))
    return overlap >= 0.75


def _detect_protocol(url: str, context: str = "") -> str | None:
    low = url.lower().split("?", 1)[0]
    if low.endswith(".m3u8"):
        return "HLS"
    if "mjpeg" in url.lower() or "mjpg" in url.lower():
        return "MJPEG"
    if low.endswith(".jpg") or low.endswith(".jpeg"):
        if any(ex in low for ex in _STATIC_ASSET_EXCLUDES):
            return None
        combined = f"{url} {context}".lower()
        if any(ind in combined for ind in _CCTV_INDICATORS):
            return "SNAPSHOT"
        return None
    return None


def _resolve_https_url(raw_url: str, base_url: str) -> str | None:
    cleaned = html_lib.unescape(raw_url.strip().replace("\\/", "/"))
    if not cleaned:
        return None
    if cleaned.lower().startswith("http://"):
        return None
    joined = urljoin(base_url, cleaned)
    normalized = normalize_url(joined)
    if not normalized.lower().startswith("https://"):
        return None
    return normalized


def _extract_coords_from_dict(obj: dict[str, Any]) -> tuple[float | None, float | None]:
    lat = next((parse_float(obj.get(k)) for k in _LAT_KEYS if obj.get(k) is not None), None)
    lon = next((parse_float(obj.get(k)) for k in _LON_KEYS if obj.get(k) is not None), None)
    if is_java_coord(lat, lon):
        return lat, lon
    geom = obj.get("geometry")
    if isinstance(geom, dict):
        coords = geom.get("coordinates")
        if isinstance(coords, (list, tuple)) and len(coords) >= 2:
            g_lon, g_lat = parse_float(coords[0]), parse_float(coords[1])
            if is_java_coord(g_lat, g_lon):
                return g_lat, g_lon
    return None, None


def _walk_json_dicts(node: Any) -> list[dict[str, Any]]:
    dicts: list[dict[str, Any]] = []
    if isinstance(node, dict):
        dicts.append(node)
        for v in node.values():
            dicts.extend(_walk_json_dicts(v))
    elif isinstance(node, list):
        for item in node:
            dicts.extend(_walk_json_dicts(item))
    return dicts


def _build_entry(
    *,
    name: str,
    city: str,
    province: str,
    source_portal: str,
    protocol: str,
    stream_url: str,
    snapshot_url: str | None,
    lat: float | None,
    lon: float | None,
    fallback_center: tuple[float, float],
    fallback_idx: int,
    referer: str,
    extra_aliases: str,
) -> CatalogEntry:
    estimated = not is_java_coord(lat, lon)
    if estimated:
        use_lat, use_lon = offset_fallback_coord(fallback_center[0], fallback_center[1], fallback_idx)
    else:
        assert lat is not None and lon is not None
        use_lat, use_lon = lat, lon
    clean_name = re.sub(r"\s+", " ", name).strip() or f"CCTV {city}"
    cam_id = f"{slugify(city, 20)}-{slugify(clean_name, 36)}"
    return CatalogEntry(
        id=cam_id,
        name=clean_name,
        city=city,
        province=normalize_province(province, province),
        category="STREET",
        toll_road_name=None,
        km_marker=None,
        search_aliases=build_search_aliases(city, province, clean_name, extra_aliases),
        source_portal=source_portal,
        protocol=protocol,
        stream_url=stream_url,
        snapshot_url=snapshot_url or (stream_url if protocol == "SNAPSHOT" else None),
        latitude=use_lat,
        longitude=use_lon,
        referer_header=referer,
        coords_estimated=estimated,
    )


def extract_stream_candidates_from_text(
    text: str,
    base_url: str,
    source_portal: str,
    city: str,
    province: str,
    fallback_center: tuple[float, float],
    extra_aliases: str = "",
) -> list[CatalogEntry]:
    """Extracts verified-schema HTTPS CCTV candidates from JSON, GeoJSON, JS, or HTML text."""
    if not text or not text.strip():
        return []

    entries: list[CatalogEntry] = []
    seen_urls: set[str] = set()
    fallback_idx = 0

    stripped = text.strip()
    if stripped.startswith(("{", "[")):
        try:
            parsed = json.loads(stripped)
        except json.JSONDecodeError:
            parsed = None
        if parsed is not None:
            for obj in _walk_json_dicts(parsed):
                props = obj.get("properties") if isinstance(obj.get("properties"), dict) else {}
                merged = {**obj, **props}
                raw_stream = next((merged.get(k) for k in _STREAM_KEYS if isinstance(merged.get(k), str) and merged.get(k)), None)
                raw_snap = next((merged.get(k) for k in _SNAP_KEYS if isinstance(merged.get(k), str) and merged.get(k)), None)
                target_raw = raw_stream or raw_snap
                if not target_raw:
                    continue
                resolved = _resolve_https_url(target_raw, base_url)
                if not resolved or resolved.lower() in seen_urls:
                    continue
                proto = _detect_protocol(resolved, json.dumps(merged, ensure_ascii=False))
                if not proto:
                    continue
                snap_resolved = _resolve_https_url(raw_snap, base_url) if raw_snap else None
                raw_name = next((str(merged.get(k)) for k in _NAME_KEYS if merged.get(k)), f"CCTV {city} #{fallback_idx + 1}")
                lat, lon = _extract_coords_from_dict(obj)
                if lat is None:
                    lat, lon = _extract_coords_from_dict(merged)
                seen_urls.add(resolved.lower())
                entries.append(
                    _build_entry(
                        name=raw_name,
                        city=city,
                        province=province,
                        source_portal=source_portal,
                        protocol=proto,
                        stream_url=resolved,
                        snapshot_url=snap_resolved,
                        lat=lat,
                        lon=lon,
                        fallback_center=fallback_center,
                        fallback_idx=fallback_idx,
                        referer=base_url,
                        extra_aliases=extra_aliases,
                    )
                )
                fallback_idx += 1
            if entries:
                return entries

    for match in _STREAM_REF_RE.finditer(text):
        raw_url = match.group(0)
        resolved = _resolve_https_url(raw_url, base_url)
        if not resolved or resolved.lower() in seen_urls:
            continue
        ctx_start = max(0, match.start() - 280)
        ctx_end = min(len(text), match.end() + 280)
        context = text[ctx_start:ctx_end]
        proto = _detect_protocol(resolved, context)
        if not proto:
            continue
        name_match = re.search(r"""(?:name|nama|title|lokasi|alt)\s*[:=]\s*["']([^"']{3,80})["']""", context, re.IGNORECASE)
        lat_match = re.search(r"""(?:lat|latitude)\s*[:=]\s*["']?(-?\d+\.\d+)["']?""", context, re.IGNORECASE)
        lon_match = re.search(r"""(?:lon|lng|longitude)\s*[:=]\s*["']?(\d+\.\d+)["']?""", context, re.IGNORECASE)
        raw_name = name_match.group(1) if name_match else f"CCTV {city} #{fallback_idx + 1}"
        lat = parse_float(lat_match.group(1)) if lat_match else None
        lon = parse_float(lon_match.group(1)) if lon_match else None
        seen_urls.add(resolved.lower())
        entries.append(
            _build_entry(
                name=raw_name,
                city=city,
                province=province,
                source_portal=source_portal,
                protocol=proto,
                stream_url=resolved,
                snapshot_url=None,
                lat=lat,
                lon=lon,
                fallback_center=fallback_center,
                fallback_idx=fallback_idx,
                referer=base_url,
                extra_aliases=extra_aliases,
            )
        )
        fallback_idx += 1

    return entries


def discover_same_origin_endpoints(
    html_text: str,
    base_url: str,
    max_endpoints: int = 6,
) -> list[str]:
    """Extracts up to [max_endpoints] same-origin HTTPS JSON/API/GeoJSON endpoints referenced in HTML."""
    base_host = urlsplit(base_url).netloc.lower()
    if not base_host or not html_text:
        return []
    found: list[str] = []
    seen: set[str] = set()
    for match in _ENDPOINT_REF_RE.finditer(html_text):
        resolved = _resolve_https_url(match.group(0), base_url)
        if not resolved:
            continue
        if urlsplit(resolved).netloc.lower() != base_host:
            continue
        low = resolved.lower()
        if any(low.endswith(ext) for ext in (".css", ".png", ".svg", ".woff", ".woff2", ".ico")):
            continue
        if low in seen or low == normalize_url(base_url).lower():
            continue
        seen.add(low)
        found.append(resolved)
        if len(found) >= max_endpoints:
            break
    return found


def deduplicate_candidates(
    entries: list[CatalogEntry],
    min_distance_meters: float = 25.0,
) -> list[CatalogEntry]:
    """Deduplicates candidates by stream_url and spatial proximity (< min_distance_meters) in same city."""
    by_url: dict[str, CatalogEntry] = {}
    for entry in entries:
        key = entry.stream_url.lower()
        existing = by_url.get(key)
        if existing is None or (existing.coords_estimated and not entry.coords_estimated):
            by_url[key] = entry

    ordered = sorted(by_url.values(), key=lambda e: (e.coords_estimated, e.id))
    kept: list[CatalogEntry] = []
    for candidate in ordered:
        duplicate = False
        for prev in kept:
            if prev.city.lower() != candidate.city.lower():
                continue
            if _haversine_meters(prev.latitude, prev.longitude, candidate.latitude, candidate.longitude) < min_distance_meters:
                if _names_very_similar(prev.name, candidate.name):
                    duplicate = True
                    break
        if not duplicate:
            kept.append(candidate)
    return kept


def _probe_single_seed(seed: JavaPortalSeed, fetch_fn: FetchFn) -> tuple[list[CatalogEntry], PortalStats]:
    portal_url = seed.seed_urls[0]
    stats = PortalStats(
        portal_name=seed.portal_name,
        portal_url=portal_url,
        region=seed.province,
        category="STREET",
        fetch_status="UNREACHABLE",
    )
    collected: list[CatalogEntry] = []
    errors: list[str] = []

    for seed_url in seed.seed_urls:
        try:
            status, body = fetch_fn(seed_url, seed_url)
        except Exception as exc:
            errors.append(f"{seed_url}: {type(exc).__name__}")
            continue
        if status is None:
            errors.append(f"{seed_url}: {body or 'CONN_ERROR'}")
            continue
        if status in (401, 403):
            stats.fetch_status = "BLOCKED"
            errors.append(f"{seed_url}: HTTP_{status}")
            continue
        if status >= 400:
            stats.fetch_status = "HTTP_ERROR"
            errors.append(f"{seed_url}: HTTP_{status}")
            continue

        stats.fetch_status = "OK"
        direct = extract_stream_candidates_from_text(
            text=body,
            base_url=seed_url,
            source_portal=seed.portal_name,
            city=seed.city,
            province=seed.province,
            fallback_center=(seed.fallback_lat, seed.fallback_lon),
            extra_aliases=seed.extra_aliases,
        )
        collected.extend(direct)

        if "<html" in body[:500].lower() or "<!doctype" in body[:500].lower():
            for ep in discover_same_origin_endpoints(body, seed_url):
                try:
                    ep_status, ep_body = fetch_fn(ep, seed_url)
                except Exception as exc:
                    errors.append(f"{ep}: {type(exc).__name__}")
                    continue
                if ep_status == 200 and ep_body:
                    collected.extend(
                        extract_stream_candidates_from_text(
                            text=ep_body,
                            base_url=ep,
                            source_portal=seed.portal_name,
                            city=seed.city,
                            province=seed.province,
                            fallback_center=(seed.fallback_lat, seed.fallback_lon),
                            extra_aliases=seed.extra_aliases,
                        )
                    )

    deduped = deduplicate_candidates(collected)
    stats.discovered_count = len(deduped)
    if deduped:
        stats.fetch_status = "OK"
    elif stats.fetch_status == "OK":
        stats.fetch_status = "HTML_ONLY"
    if errors:
        stats.notes = "; ".join(errors[:3])
    return deduped, stats


def discover_java_public_cctv(
    fetch_fn: FetchFn | None = None,
    max_workers: int = 8,
) -> tuple[list[CatalogEntry], list[PortalStats]]:
    """Concurrently discovers public CCTV streams across Java portal seeds with 1-hop JSON lookup."""
    if fetch_fn is None and os.environ.get("PANTAU_DISABLE_AUTO_DISCOVERY") == "1":
        return [], []

    active_fetch = fetch_fn or _default_fetch
    all_entries: list[CatalogEntry] = []
    all_stats: list[PortalStats] = []

    with ThreadPoolExecutor(max_workers=max_workers) as pool:
        futures = [pool.submit(_probe_single_seed, seed, active_fetch) for seed in JAVA_PORTAL_SEEDS]
        for fut in as_completed(futures):
            entries, stats = fut.result()
            all_entries.extend(entries)
            all_stats.append(stats)

    return deduplicate_candidates(all_entries), all_stats
