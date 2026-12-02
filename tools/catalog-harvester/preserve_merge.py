"""Baseline-preserving catalog merge helpers to prevent geo-block or transient pruning."""

from __future__ import annotations

import json
import re
from collections import Counter
from dataclasses import dataclass, replace
from pathlib import Path
from typing import Any

from models import (
    DEFAULT_USER_AGENT,
    CatalogEntry,
    is_valid_indonesia_coord,
    normalize_url,
    parse_float,
)


@dataclass(slots=True)
class MergeStats:
    """Telemetry summarizing additive merge between baseline catalog and newly verified live feeds."""

    baseline_count: int
    live_verified_count: int
    newly_added_count: int
    urls_updated_count: int
    preserved_baseline_count: int
    pruned_count: int
    final_count: int
    preserve_existing: bool


def _norm_key(text: str | None) -> str:
    return re.sub(r"\s+", " ", (text or "").strip().lower())


def entry_from_dict(raw: dict[str, Any]) -> CatalogEntry | None:
    """Reconstructs a [CatalogEntry] from serialized v2 JSON dictionary items."""
    cid = str(raw.get("id") or "").strip()
    stream_url = normalize_url(str(raw.get("streamUrl") or raw.get("stream_url") or ""))
    if not cid or not stream_url:
        return None
    lat = parse_float(raw.get("latitude")) or 0.0
    lon = parse_float(raw.get("longitude")) or 0.0
    snap_raw = raw.get("snapshotUrl") or raw.get("snapshot_url")
    snap_url = normalize_url(str(snap_raw)) if snap_raw else None
    referer = raw.get("refererHeader") or raw.get("referer_header")
    ua = raw.get("userAgentHeader") or raw.get("user_agent_header") or DEFAULT_USER_AGENT
    return CatalogEntry(
        id=cid,
        name=str(raw.get("name") or cid).strip(),
        city=str(raw.get("city") or "").strip(),
        province=str(raw.get("province") or "").strip(),
        category=str(raw.get("category") or "STREET").strip(),
        toll_road_name=(str(raw["tollRoadName"]).strip() if raw.get("tollRoadName") else None),
        km_marker=(str(raw["kmMarker"]).strip() if raw.get("kmMarker") else None),
        search_aliases=str(raw.get("searchAliases") or "").strip(),
        source_portal=str(raw.get("sourcePortal") or "PantauID Baseline").strip(),
        protocol=str(raw.get("protocol") or "HLS").strip(),
        stream_url=stream_url,
        snapshot_url=snap_url or None,
        latitude=lat,
        longitude=lon,
        referer_header=(str(referer).strip() if referer else None),
        user_agent_header=str(ua).strip() or DEFAULT_USER_AGENT,
        coords_estimated=False,
    )


def load_baseline_catalog(path: Path) -> list[CatalogEntry]:
    """Loads existing v2 catalog JSON as preservation baseline; returns empty list if absent."""
    if not path.exists():
        return []
    raw_text = path.read_text(encoding="utf-8")
    if not raw_text.strip():
        return []
    parsed = json.loads(raw_text)
    if isinstance(parsed, dict):
        items = parsed.get("cameras", [])
    elif isinstance(parsed, list):
        items = parsed
    else:
        return []

    entries: list[CatalogEntry] = []
    for item in items:
        if isinstance(item, dict):
            entry = entry_from_dict(item)
            if entry is not None:
                entries.append(entry)
    return entries


def merge_catalog_with_baseline(
    baseline: list[CatalogEntry],
    live_entries: list[CatalogEntry],
    *,
    preserve_existing: bool = True,
) -> tuple[list[CatalogEntry], MergeStats]:
    """
    Merges newly verified live cameras against baseline entries.
    Never removes baseline entries unless [preserve_existing] is False.
    """
    by_id: dict[str, int] = {}
    by_url: dict[str, int] = {}
    name_city_counts: Counter[tuple[str, str]] = Counter()
    name_toll_counts: Counter[tuple[str, str]] = Counter()

    for idx, entry in enumerate(baseline):
        by_id.setdefault(entry.id, idx)
        norm_stream = normalize_url(entry.stream_url)
        if norm_stream:
            by_url.setdefault(norm_stream, idx)
        nc_key = (_norm_key(entry.name), _norm_key(entry.city))
        if nc_key[0] and nc_key[1]:
            name_city_counts[nc_key] += 1
        if entry.toll_road_name:
            nt_key = (_norm_key(entry.name), _norm_key(entry.toll_road_name))
            if nt_key[0] and nt_key[1]:
                name_toll_counts[nt_key] += 1

    unique_name_city: dict[tuple[str, str], int] = {}
    unique_name_toll: dict[tuple[str, str], int] = {}
    for idx, entry in enumerate(baseline):
        nc_key = (_norm_key(entry.name), _norm_key(entry.city))
        if name_city_counts.get(nc_key) == 1:
            unique_name_city[nc_key] = idx
        if entry.toll_road_name:
            nt_key = (_norm_key(entry.name), _norm_key(entry.toll_road_name))
            if name_toll_counts.get(nt_key) == 1:
                unique_name_toll[nt_key] = idx

    matched_indices: set[int] = set()
    emitted: list[CatalogEntry] = []
    seen_ids: set[str] = set()
    seen_urls: set[str] = set()
    urls_updated_count = 0
    newly_added_count = 0

    for live in live_entries:
        norm_live_url = normalize_url(live.stream_url)
        if not live.id or not norm_live_url:
            continue

        match_idx = _find_matching_baseline_index(
            live=live,
            norm_live_url=norm_live_url,
            matched_indices=matched_indices,
            by_id=by_id,
            by_url=by_url,
            unique_name_city=unique_name_city,
            unique_name_toll=unique_name_toll,
        )

        if match_idx is not None:
            matched_indices.add(match_idx)
            base = baseline[match_idx]
            keep_base_coords = live.coords_estimated and is_valid_indonesia_coord(base.latitude, base.longitude)
            merged_entry = replace(
                live,
                id=base.id,
                stream_url=norm_live_url,
                snapshot_url=(normalize_url(live.snapshot_url) if live.snapshot_url else None),
                latitude=(base.latitude if keep_base_coords else live.latitude),
                longitude=(base.longitude if keep_base_coords else live.longitude),
                coords_estimated=(False if keep_base_coords else live.coords_estimated),
            )
            if _endpoint_changed(base, merged_entry):
                urls_updated_count += 1
            if merged_entry.id not in seen_ids and merged_entry.stream_url not in seen_urls:
                seen_ids.add(merged_entry.id)
                seen_urls.add(merged_entry.stream_url)
                emitted.append(merged_entry)
        else:
            candidate = replace(
                live,
                stream_url=norm_live_url,
                snapshot_url=(normalize_url(live.snapshot_url) if live.snapshot_url else None),
            )
            if candidate.id not in seen_ids and candidate.stream_url not in seen_urls:
                seen_ids.add(candidate.id)
                seen_urls.add(candidate.stream_url)
                emitted.append(candidate)
                newly_added_count += 1

    preserved_count = 0
    unmatched_count = 0
    for idx, base in enumerate(baseline):
        if idx in matched_indices:
            continue
        unmatched_count += 1
        if not preserve_existing:
            continue
        norm_base_url = normalize_url(base.stream_url)
        if not base.id or not norm_base_url:
            continue
        if base.id in seen_ids or norm_base_url in seen_urls:
            continue
        seen_ids.add(base.id)
        seen_urls.add(norm_base_url)
        emitted.append(replace(base, stream_url=norm_base_url))
        preserved_count += 1

    pruned_count = 0 if preserve_existing else unmatched_count
    stats = MergeStats(
        baseline_count=len(baseline),
        live_verified_count=len(live_entries),
        newly_added_count=newly_added_count,
        urls_updated_count=urls_updated_count,
        preserved_baseline_count=preserved_count,
        pruned_count=pruned_count,
        final_count=len(emitted),
        preserve_existing=preserve_existing,
    )
    return emitted, stats


def _find_matching_baseline_index(
    *,
    live: CatalogEntry,
    norm_live_url: str,
    matched_indices: set[int],
    by_id: dict[str, int],
    by_url: dict[str, int],
    unique_name_city: dict[tuple[str, str], int],
    unique_name_toll: dict[tuple[str, str], int],
) -> int | None:
    for candidate_idx in (
        by_id.get(live.id),
        by_url.get(norm_live_url),
        unique_name_city.get((_norm_key(live.name), _norm_key(live.city))),
        unique_name_toll.get((_norm_key(live.name), _norm_key(live.toll_road_name))) if live.toll_road_name else None,
    ):
        if candidate_idx is not None and candidate_idx not in matched_indices:
            return candidate_idx
    return None


def _endpoint_changed(base: CatalogEntry, live: CatalogEntry) -> bool:
    return (
        normalize_url(base.stream_url) != normalize_url(live.stream_url)
        or (base.snapshot_url or "") != (live.snapshot_url or "")
        or (base.referer_header or "") != (live.referer_header or "")
    )
