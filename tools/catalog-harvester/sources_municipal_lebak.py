"""Dedicated parser for the Lebak public camera JSON feed."""

from __future__ import annotations

from collections.abc import Callable
from urllib.parse import urlsplit

from http_utils import fetch_json
from models import CatalogEntry, PortalStats, slugify
from sources_municipal_common import _init_stats, _make_entry

LEBAK_API_URL = "https://cctv.lebakkab.go.id/api/public/cameras"
_LEBAK_HOST = "cctv.lebakkab.go.id"


def _valid_lebak_hls(value: object) -> str | None:
    if not isinstance(value, str) or not value.strip():
        return None
    url = value.strip()
    parts = urlsplit(url)
    if parts.scheme != "https" or parts.hostname != _LEBAK_HOST or parts.username or parts.password:
        return None
    if not parts.path.lower().endswith(".m3u8"):
        return None
    if parts.query:
        return None
    return url


def parse_lebak_camera_payload(payload: object) -> list[CatalogEntry]:
    """Select one public HTTPS HLS stream per physical camera, preferring main."""
    if not isinstance(payload, dict) or not isinstance(payload.get("data"), list):
        return []

    entries: list[CatalogEntry] = []
    seen_codes: set[str] = set()
    for index, camera in enumerate(payload["data"]):
        if not isinstance(camera, dict):
            continue
        code = str(camera.get("code") or camera.get("id") or index + 1).strip()
        if not code or code in seen_codes:
            continue
        stream = _valid_lebak_hls(camera.get("mainStreamUrl"))
        if stream is None:
            stream = _valid_lebak_hls(camera.get("subStreamUrl"))
        if stream is None:
            continue

        entry, _ = _make_entry(
            cam_id=f"lebak-{slugify(code, 24)}",
            name=str(camera.get("name") or code),
            city="Lebak",
            province="Banten",
            portal_name="CCTV Kab. Lebak",
            stream_url=stream,
            lat=camera.get("lat"),
            lon=camera.get("lng"),
            fallback_center=(-6.5644, 106.2522),
            fallback_index=index,
            referer=LEBAK_API_URL,
            extra_aliases=f"{camera.get('district') or ''} {camera.get('address') or ''} lebak banten",
        )
        seen_codes.add(code)
        entries.append(entry)
    return entries


def harvest_lebak(
    fetch_json_fn: Callable[..., tuple[int | None, object, str | None]] | None = None,
) -> tuple[list[CatalogEntry], PortalStats]:
    """Fetches the official camera list and reports parse/fetch status."""
    stats = _init_stats("CCTV Kab. Lebak", LEBAK_API_URL, "Banten")
    fetch = fetch_json_fn or fetch_json
    status, payload, error = fetch(LEBAK_API_URL, timeout=8.0)
    if status != 200:
        stats.fetch_status = error or f"HTTP_{status}"
        return [], stats

    entries = parse_lebak_camera_payload(payload)
    if not entries:
        stats.fetch_status = "PARSE_ERROR"
        return [], stats
    stats.discovered_count = len(entries)
    return entries, stats
