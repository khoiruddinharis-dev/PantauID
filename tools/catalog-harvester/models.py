"""Data models and normalization helpers for the PantauID v2 catalog."""

from __future__ import annotations

import hashlib
import math
import re
from dataclasses import dataclass, field
from typing import Any
from urllib.parse import quote, urlsplit, urlunsplit

DEFAULT_USER_AGENT = "Mozilla/5.0 (Linux; Android 15; Redmi Pad 2) AppleWebKit/537.36"

PROVINCE_NORMALIZATION: dict[str, str] = {
    "dki jakarta": "DKI Jakarta",
    "jakarta": "DKI Jakarta",
    "banten": "Banten",
    "jawa barat": "Jawa Barat",
    "jabar": "Jawa Barat",
    "jawa tengah": "Jawa Tengah",
    "jateng": "Jawa Tengah",
    "di yogyakarta": "DI Yogyakarta",
    "diy": "DI Yogyakarta",
    "yogyakarta": "DI Yogyakarta",
    "jawa timur": "Jawa Timur",
    "jatim": "Jawa Timur",
}


@dataclass(slots=True)
class CatalogEntry:
    """Normalized v2 camera entry compatible with CameraCatalogParser.kt."""

    id: str
    name: str
    city: str
    province: str
    category: str  # STREET | TOLL | PUBLIC_FACILITY
    toll_road_name: str | None
    km_marker: str | None
    search_aliases: str
    source_portal: str
    protocol: str  # HLS | MJPEG | SNAPSHOT
    stream_url: str
    snapshot_url: str | None
    latitude: float
    longitude: float
    referer_header: str | None
    user_agent_header: str = DEFAULT_USER_AGENT
    coords_estimated: bool = False

    def to_dict(self) -> dict[str, Any]:
        return {
            "id": self.id,
            "name": self.name,
            "city": self.city,
            "province": self.province,
            "category": self.category,
            "tollRoadName": self.toll_road_name,
            "kmMarker": self.km_marker,
            "searchAliases": self.search_aliases,
            "sourcePortal": self.source_portal,
            "protocol": self.protocol,
            "streamUrl": self.stream_url,
            "snapshotUrl": self.snapshot_url,
            "latitude": round(self.latitude, 6),
            "longitude": round(self.longitude, 6),
            "refererHeader": self.referer_header,
            "userAgentHeader": self.user_agent_header,
        }


@dataclass(slots=True)
class VerifyResult:
    """Live HTTP verification verdict for a candidate stream URL."""

    ok: bool
    status_code: int | None
    reason: str
    content_type: str | None = None
    final_url: str | None = None


@dataclass(slots=True)
class PortalStats:
    """Audit telemetry recorded per source portal or toll corridor."""

    portal_name: str
    portal_url: str
    region: str
    category: str
    fetch_status: str  # OK | HTTP_ERROR | BLOCKED | UNREACHABLE | HTML_ONLY | TOKEN_GATED
    discovered_count: int = 0
    cleartext_skipped_count: int = 0
    duplicate_skipped_count: int = 0
    verified_live_count: int = 0
    failed_count: int = 0
    missing_coords_count: int = 0
    failure_reasons: dict[str, int] = field(default_factory=dict)
    notes: str = ""

    def record_failure(self, reason: str) -> None:
        self.failed_count += 1
        self.failure_reasons[reason] = self.failure_reasons.get(reason, 0) + 1


def slugify(text: str, max_len: int = 48) -> str:
    """Builds a lowercase hyphenated identifier fragment."""
    cleaned = re.sub(r"[^a-z0-9]+", "-", text.lower()).strip("-")
    if not cleaned:
        cleaned = hashlib.sha1(text.encode("utf-8")).hexdigest()[:10]
    return cleaned[:max_len].strip("-")


def normalize_url(url: str) -> str:
    """Normalizes escaped slashes and percent-encodes unsafe path characters."""
    cleaned = url.strip().replace("\\/", "/")
    if not cleaned:
        return ""
    parts = urlsplit(cleaned)
    safe_path = quote(parts.path, safe="/:@-._~!$&'()*+,;=%")
    return urlunsplit((parts.scheme.lower(), parts.netloc, safe_path, parts.query, ""))


def parse_float(value: Any) -> float | None:
    """Parses valid non-zero geographic coordinates."""
    if value is None:
        return None
    try:
        parsed = float(str(value).strip().replace(",", "."))
    except (ValueError, TypeError):
        return None
    if math.isnan(parsed) or math.isinf(parsed) or abs(parsed) < 1e-6:
        return None
    return parsed


def is_valid_indonesia_coord(lat: float | None, lon: float | None) -> bool:
    """Checks rough Indonesia geographic bounding box."""
    if lat is None or lon is None:
        return False
    return -11.5 <= lat <= 6.5 and 94.0 <= lon <= 141.5


def offset_fallback_coord(
    base_lat: float,
    base_lon: float,
    index: int,
    spread_deg: float = 0.0022,
) -> tuple[float, float]:
    """Spreads fallback city markers in a tight golden-angle spiral (~250m) so pins don't overlap."""
    angle = index * 2.39996323
    radius = spread_deg * math.sqrt((index % 40) + 1) / math.sqrt(40)
    return base_lat + radius * math.sin(angle), base_lon + radius * math.cos(angle)


def extract_km_marker(text: str) -> str | None:
    """Extracts standardized KM marker like 'KM 10+400' from a camera name."""
    match = re.search(r"\bKM\s*0*(\d+(?:[.+]\d+)?(?:\s*[AB])?)\b", text, re.IGNORECASE)
    if not match:
        return None
    raw = re.sub(r"\s+", " ", match.group(1).strip().upper())
    return f"KM {raw}"


def build_search_aliases(*parts: str | None) -> str:
    """Builds deduplicated lowercase search tokens for SearchFilter."""
    tokens: list[str] = []
    seen: set[str] = set()
    for part in parts:
        if not part:
            continue
        cleaned = re.sub(r"\s+", " ", part.strip().lower())
        if cleaned and cleaned not in seen:
            seen.add(cleaned)
            tokens.append(cleaned)
    return " ".join(tokens)


def normalize_province(raw: str | None, fallback: str = "") -> str:
    """Normalizes Indonesian province naming conventions."""
    key = (raw or "").strip().lower()
    return PROVINCE_NORMALIZATION.get(key, raw.strip() if raw and raw.strip() else fallback)
