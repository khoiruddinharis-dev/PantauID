"""Unchanged legacy municipal camera adapters."""

from __future__ import annotations

from sources_municipal_common import *  # noqa: F403

def harvest_pekalongan_kab() -> tuple[list[CatalogEntry], PortalStats]:
    portal = "CCTV Kab. Pekalongan"
    url = "https://cctv.pekalongankab.go.id/cctv-json"
    stats = _init_stats(portal, url, "Jawa Tengah")
    st, data, err = fetch_json(url, timeout=15.0)
    if st != 200 or not isinstance(data, list):
        stats.fetch_status = err or f"HTTP_{st}"
        return [], stats

    entries: list[CatalogEntry] = []
    for idx, item in enumerate(data):
        raw_url = str(item.get("stream_url") or "").strip().rstrip("/")
        if not raw_url:
            continue
        stream = raw_url if raw_url.endswith(".m3u8") else f"{raw_url}/index.m3u8"
        cid = str(item.get("id") or idx)
        entry, _ = _make_entry(
            cam_id=f"pkl-{slugify(cid, 12)}",
            name=str(item.get("nama") or f"Kab. Pekalongan {cid}"),
            city="Kab. Pekalongan",
            province="Jawa Tengah",
            portal_name=portal,
            stream_url=stream,
            lat=item.get("latitude"),
            lon=item.get("longitude"),
            fallback_center=(-6.9600, 109.6200),
            fallback_index=idx,
            referer="https://cctv.pekalongankab.go.id/",
            extra_aliases=f"pekalongan {item.get('kecamatan') or ''}",
        )
        entries.append(entry)
    stats.discovered_count = len(entries)
    return entries, stats

def harvest_pemalang() -> tuple[list[CatalogEntry], PortalStats]:
    portal = "CCTV Kab. Pemalang"
    url = "https://cctv.pemalangkab.go.id/"
    stats = _init_stats(portal, url, "Jawa Tengah")
    st, html, err = fetch_text(url, timeout=15.0)
    if st != 200 or not html:
        stats.fetch_status = err or f"HTTP_{st}"
        return [], stats
    js_match = re.search(r'src="(/assets/index-[^"]+\.js)"', html)
    if not js_match:
        stats.fetch_status = "PARSE_ERROR"
        return [], stats
    st2, js_text, err2 = fetch_text(urljoin(url, js_match.group(1)), timeout=15.0, max_bytes=2_000_000)
    if st2 != 200 or not js_text:
        stats.fetch_status = err2 or f"HTTP_{st2}"
        return [], stats

    cams = re.findall(
        r'ke\("([^"]+)","([^"]+)","([^"]+)","(https://[^"]+\.m3u8)","([^"]+)"\)',
        js_text,
    )
    entries: list[CatalogEntry] = []
    for idx, (cid, _code, name, stream, area) in enumerate(cams):
        entry, _ = _make_entry(
            cam_id=f"pml-{slugify(cid, 16)}",
            name=name,
            city="Pemalang",
            province="Jawa Tengah",
            portal_name=portal,
            stream_url=stream,
            lat=None,
            lon=None,
            fallback_center=(-6.8906, 109.3806),
            fallback_index=idx,
            referer=url,
            extra_aliases=f"pemalang {area}",
        )
        entries.append(entry)
    stats.discovered_count = len(entries)
    return entries, stats

def harvest_solo() -> tuple[list[CatalogEntry], PortalStats]:
    portal = "CCRoom Dishub Surakarta (Snapshot JPEG)"
    url = "https://ccroom-dishub.surakarta.go.id/cctv"
    stats = _init_stats(portal, url, "Jawa Tengah")
    st, html, err = fetch_text(url, timeout=15.0)
    if st != 200 or not html:
        stats.fetch_status = err or f"HTTP_{st}"
        return [], stats

    raw_paths = sorted(set(re.findall(r'https://ccroom-dishub\.surakarta\.go\.id/stream/([^/"\']+)/thumb\.jpg', html)))
    entries: list[CatalogEntry] = []
    for idx, cam_name in enumerate(raw_paths):
        raw_url = f"https://ccroom-dishub.surakarta.go.id/stream/{cam_name}/thumb.jpg"
        entry, _ = _make_entry(
            cam_id=f"slo-{slugify(cam_name, 22)}",
            name=f"{cam_name.title()} (Snapshot Surakarta)",
            city="Surakarta",
            province="Jawa Tengah",
            portal_name=portal,
            stream_url=raw_url,
            lat=None,
            lon=None,
            fallback_center=(-7.5755, 110.8243),
            fallback_index=idx,
            referer=url,
            protocol="SNAPSHOT",
            snapshot_url=raw_url,
            extra_aliases="solo surakarta snapshot dishub",
        )
        entries.append(entry)
    stats.discovered_count = len(entries)
    stats.notes = "Portal CCROOM Surakarta hanya mengekspos live thumbnail JPEG (/thumb.jpg); pemutar video WebRTC internal tidak terbuka sebagai HLS publik."
    return entries, stats

def harvest_kendal() -> tuple[list[CatalogEntry], PortalStats]:
    portal = "CCTV Kab. Kendal (MJPEG/Snapshot)"
    url = "https://cctv.kendalkab.go.id/api/health"
    stats = _init_stats(portal, url, "Jawa Tengah")
    st, data, err = fetch_json(url, timeout=12.0)
    if st != 200 or not isinstance(data, dict):
        stats.fetch_status = err or f"HTTP_{st}"
        return [], stats

    entries: list[CatalogEntry] = []
    for idx, cam in enumerate(data.get("cameras") or []):
        rel = str(cam.get("stream_url") or "").strip()
        if not rel.startswith("/"):
            continue
        proto = "MJPEG" if str(cam.get("type")).lower() == "mjpeg" else "SNAPSHOT"
        full_url = f"https://cctv.kendalkab.go.id{rel}"
        entry, _ = _make_entry(
            cam_id=f"kdl-{slugify(str(cam.get('id') or idx), 16)}",
            name=str(cam.get("name") or f"Kendal {idx + 1}"),
            city="Kendal",
            province="Jawa Tengah",
            portal_name=portal,
            stream_url=full_url,
            lat=cam.get("lat"),
            lon=cam.get("lng"),
            fallback_center=(-6.9255, 110.2039),
            fallback_index=idx,
            referer="https://cctv.kendalkab.go.id/",
            protocol=proto,
            snapshot_url=full_url if proto == "SNAPSHOT" else None,
        )
        entries.append(entry)
    stats.discovered_count = len(entries)
    return entries, stats
