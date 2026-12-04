"""Canonicalizes Lebak main/sub HLS variants as one physical camera."""

from __future__ import annotations

import re
from dataclasses import replace
from urllib.parse import urlsplit

from models import CatalogEntry

_LEBAK_HOST = "cctv.lebakkab.go.id"
_CAMERA_PATH = re.compile(r"^/hls/([^/]+)/(main|sub)/", re.IGNORECASE)


def lebak_camera_stream_key(entry: CatalogEntry) -> tuple[str, str] | None:
    if entry.province != "Banten" or entry.city != "Lebak" or entry.source_portal != "CCTV Kab. Lebak":
        return None
    parts = urlsplit(entry.stream_url)
    if parts.scheme != "https" or parts.hostname != _LEBAK_HOST:
        return None
    match = _CAMERA_PATH.match(parts.path)
    if match is None or not parts.path.lower().endswith(".m3u8"):
        return None
    return match.group(1).lower(), match.group(2).lower()


def is_lebak_camera_entry(entry: CatalogEntry) -> bool:
    return lebak_camera_stream_key(entry) is not None


def prefer_one_lebak_stream_per_camera(entries: list[CatalogEntry]) -> list[CatalogEntry]:
    """Keep main over sub, then prefer real coordinates when stream quality ties."""
    chosen: dict[str, tuple[tuple[int, int], CatalogEntry]] = {}
    other: list[CatalogEntry] = []
    for entry in entries:
        key = lebak_camera_stream_key(entry)
        if key is None:
            other.append(entry)
            continue
        camera_id, variant = key
        rank = (0 if variant == "main" else 1, 1 if entry.coords_estimated else 0)
        current = chosen.get(camera_id)
        if current is None or rank < current[0]:
            chosen[camera_id] = (rank, entry)
    return [*other, *(value[1] for value in chosen.values())]


def retain_baseline_ids_for_live_lebak(
    live_entries: list[CatalogEntry], baseline_entries: list[CatalogEntry]
) -> list[CatalogEntry]:
    baseline_ids = {
        key[0]: entry.id
        for entry in baseline_entries
        if (key := lebak_camera_stream_key(entry)) is not None
    }
    return [
        replace(entry, id=baseline_ids[key[0]])
        if (key := lebak_camera_stream_key(entry)) is not None and key[0] in baseline_ids
        else entry
        for entry in live_entries
    ]
