"""Java toll road harvester combining BPJT Open Data & Bina Marga CCTV Tol."""

from __future__ import annotations

import json
import re
from concurrent.futures import ThreadPoolExecutor, as_completed
from typing import Any

from http_utils import fetch_text
from models import (
    CatalogEntry,
    PortalStats,
    build_search_aliases,
    extract_km_marker,
    is_valid_indonesia_coord,
    normalize_url,
    offset_fallback_coord,
    parse_float,
    slugify,
)
from toll_metadata import (
    JAVA_TOLL_CORRIDORS,
    TollCorridorMeta,
    infer_city_province_from_coords,
    region_search_aliases,
    resolve_java_toll_meta,
)

BPJT_URL = "https://bpjt.pu.go.id/cctv/"
BINAMARGA_RUAS_URL = "https://binamarga.pu.go.id/contents/cctv_tol/?id_ruas={slug}"

_NON_STREAM_HOSTS = ("jid.jasamarga.com", "rtsp.me", "smr.web.id", "nusantarainfrastructure.com")


def _norm_cam_key(name: str) -> str:
    return re.sub(r"[^a-z0-9]+", "", name.lower())


def _is_direct_stream_candidate(url: str) -> tuple[bool, str | None]:
    low = url.lower()
    if any(h in low for h in _NON_STREAM_HOSTS):
        return False, "HTML_WRAPPER_OR_AUTH"
    if "play.html" in low or "#view" in low or low.endswith(".html"):
        return False, "HTML_PLAYER_PAGE"
    if ".m3u8" in low:
        return True, "HLS"
    if ".mjpg" in low or "video.mjpg" in low or "/mjpg/" in low:
        return True, "MJPEG"
    if ".jpg" in low or ".jpeg" in low or ".png" in low:
        return True, "SNAPSHOT"
    return False, "UNSUPPORTED_URL"


def _parse_bpjt_records() -> tuple[list[dict[str, Any]], str]:
    status, html, err = fetch_text(BPJT_URL, timeout=25.0, max_bytes=5_000_000)
    if status != 200 or not html:
        return [], f"HTTP_{status or err}"
    records: list[dict[str, Any]] = []
    # BPJT embeds raw JSON camera records in its frontend script
    for match in re.finditer(r'\{[^{}]*"nama_ruas"\s*:\s*"[^"]+"[^{}]*\}', html):
        raw = match.group(0)
        try:
            obj = json.loads(raw)
        except json.JSONDecodeError:
            continue
        if isinstance(obj, dict) and obj.get("nama_ruas"):
            records.append(obj)
    return records, f"OK ({len(records)} raw records)"


def _fetch_binamarga_ruas(meta: TollCorridorMeta) -> tuple[TollCorridorMeta, list[tuple[str, str]], str]:
    url = BINAMARGA_RUAS_URL.format(slug=meta.slug)
    status, html, _ = fetch_text(url, timeout=14.0, max_bytes=1_500_000)
    if status in (None, 502, 503):
        status, html, _ = fetch_text(url, timeout=14.0, max_bytes=1_500_000)
    if status != 200 or not html:
        return meta, [], f"HTTP_{status or 'ERR'}"
    pairs: list[tuple[str, str]] = []
    pattern = re.compile(
        r'<source\s+src="([^"]+)"[^>]*>.*?</video>.*?<h5[^>]*>(.*?)</h5>',
        re.S | re.IGNORECASE,
    )
    for src, title_html in pattern.findall(html):
        title = re.sub(r"\s+", " ", re.sub(r"<[^>]+>", "", title_html)).strip()
        if src and ".m3u8" in src.lower():
            pairs.append((title or meta.display_name, normalize_url(src)))
    return meta, pairs, f"OK ({len(pairs)} video cards)"


def collect_java_toll_candidates() -> tuple[list[CatalogEntry], dict[str, PortalStats], list[str]]:
    """Harvests Java toll CCTV candidates from BPJT + Bina Marga without unverified guesses."""
    candidates: list[CatalogEntry] = []
    stats_map: dict[str, PortalStats] = {}
    diagnostics: list[str] = []

    bpjt_records, bpjt_status = _parse_bpjt_records()
    diagnostics.append(f"BPJT portal fetch: {bpjt_status}")

    # Build BPJT GPS lookup keyed by (corridor_slug, normalized_camera_name) & (corridor_slug, km)
    gps_by_name: dict[tuple[str, str], tuple[float, float]] = {}
    gps_by_km: dict[tuple[str, str], tuple[float, float]] = {}
    non_java_count = 0

    def get_corridor_stats(meta: TollCorridorMeta, portal_url: str) -> PortalStats:
        key = f"BPJT / Bina Marga — {meta.display_name}"
        if key not in stats_map:
            stats_map[key] = PortalStats(
                portal_name=key,
                portal_url=portal_url,
                region=meta.default_province,
                category="TOLL",
                fetch_status="OK",
            )
        return stats_map[key]

    seen_urls: set[str] = set()
    fallback_counters: dict[str, int] = {}

    for obj in bpjt_records:
        raw_ruas = str(obj.get("nama_ruas") or "").strip()
        meta = resolve_java_toll_meta(raw_ruas)
        if meta is None:
            non_java_count += 1
            continue

        raw_name = str(obj.get("nama_km") or obj.get("nama_segment") or meta.display_name).strip()
        lat = parse_float(obj.get("lat"))
        lon = parse_float(obj.get("lon"))
        km = extract_km_marker(raw_name)
        if is_valid_indonesia_coord(lat, lon):
            assert lat is not None and lon is not None
            gps_by_name[(meta.slug, _norm_cam_key(raw_name))] = (lat, lon)
            if km:
                gps_by_km[(meta.slug, km)] = (lat, lon)

        stats = get_corridor_stats(meta, BPJT_URL)
        stream_raw = str(obj.get("streamhls") or obj.get("stream") or "").strip()
        if not stream_raw:
            continue
        stream_url = normalize_url(stream_raw)
        is_direct, proto_or_reason = _is_direct_stream_candidate(stream_url)
        if not is_direct:
            stats.record_failure(proto_or_reason or "HTML_ONLY")
            continue

        if stream_url.lower() in seen_urls:
            stats.duplicate_skipped_count += 1
            continue
        seen_urls.add(stream_url.lower())

        coords_estimated = not is_valid_indonesia_coord(lat, lon)
        if coords_estimated:
            idx = fallback_counters.get(meta.slug, 0)
            fallback_counters[meta.slug] = idx + 1
            use_lat, use_lon = offset_fallback_coord(meta.center_lat, meta.center_lon, idx, spread_deg=0.015)
        else:
            assert lat is not None and lon is not None
            use_lat, use_lon = lat, lon

        city, prov = infer_city_province_from_coords(use_lat, use_lon, meta.default_city, meta.default_province, meta.slug, raw_name)
        bujt = str(obj.get("bujt") or "").strip().lower()
        seg = str(obj.get("nama_segment") or "").strip()
        cam_id = f"tol-{slugify(meta.slug, 18)}-{slugify(raw_name, 22)}"
        stats.discovered_count += 1
        candidates.append(
            CatalogEntry(
                id=cam_id,
                name=raw_name,
                city=city,
                province=prov,
                category="TOLL",
                toll_road_name=meta.display_name,
                km_marker=km,
                search_aliases=build_search_aliases(
                    meta.display_name, raw_ruas, seg, bujt, km, city, prov,
                    region_search_aliases(city, prov, meta.slug, raw_name), "tol jalan tol"
                ),
                source_portal=stats.portal_name,
                protocol=proto_or_reason or "HLS",
                stream_url=stream_url,
                snapshot_url=stream_url if proto_or_reason == "SNAPSHOT" else None,
                latitude=use_lat,
                longitude=use_lon,
                referer_header="https://bpjt.pu.go.id/",
                coords_estimated=coords_estimated,
            )
        )

    diagnostics.append(f"BPJT non-Java corridors ignored per Java scope: {non_java_count}")

    # Fetch Bina Marga official per-corridor pages (unlocks live jmlive.jasamarga.com .m3u8 streams)
    bm_total_cards = 0
    with ThreadPoolExecutor(max_workers=12) as pool:
        futures = [pool.submit(_fetch_binamarga_ruas, meta) for meta in JAVA_TOLL_CORRIDORS]
        for fut in as_completed(futures):
            meta, cards, fetch_msg = fut.result()
            stats = get_corridor_stats(meta, BINAMARGA_RUAS_URL.format(slug=meta.slug))
            bm_total_cards += len(cards)
            if not cards and stats.discovered_count == 0 and stats.failed_count == 0:
                stats.fetch_status = "HTML_ONLY" if fetch_msg.startswith("OK") else fetch_msg
                stats.notes = f"Bina Marga: {fetch_msg}; tidak ada .m3u8 langsung"
                continue

            for title, stream_url in cards:
                if stream_url.lower() in seen_urls:
                    continue
                seen_urls.add(stream_url.lower())

                km = extract_km_marker(title)
                coord = gps_by_name.get((meta.slug, _norm_cam_key(title))) or (
                    gps_by_km.get((meta.slug, km)) if km else None
                )
                coords_estimated = coord is None
                if coord is not None:
                    use_lat, use_lon = coord
                else:
                    idx = fallback_counters.get(meta.slug, 0)
                    fallback_counters[meta.slug] = idx + 1
                    use_lat, use_lon = offset_fallback_coord(meta.center_lat, meta.center_lon, idx, spread_deg=0.015)

                city, prov = infer_city_province_from_coords(use_lat, use_lon, meta.default_city, meta.default_province, meta.slug, title)
                cam_id = f"tol-{slugify(meta.slug, 18)}-{slugify(title, 22)}"
                stats.discovered_count += 1
                candidates.append(
                    CatalogEntry(
                        id=cam_id,
                        name=title,
                        city=city,
                        province=prov,
                        category="TOLL",
                        toll_road_name=meta.display_name,
                        km_marker=km,
                        search_aliases=build_search_aliases(
                            meta.display_name, km, city, prov,
                            region_search_aliases(city, prov, meta.slug, title), "tol bina marga jasa marga"
                        ),
                        source_portal=stats.portal_name,
                        protocol="HLS",
                        stream_url=stream_url,
                        snapshot_url=None,
                        latitude=use_lat,
                        longitude=use_lon,
                        referer_header="https://binamarga.pu.go.id/",
                        coords_estimated=coords_estimated,
                    )
                )

    diagnostics.append(f"Bina Marga cards discovered across {len(JAVA_TOLL_CORRIDORS)} Java slugs: {bm_total_cards}")
    return candidates, stats_map, diagnostics
