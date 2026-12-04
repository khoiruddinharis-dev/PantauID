"""Unchanged legacy municipal camera adapters."""

from __future__ import annotations

from sources_municipal_common import *  # noqa: F403

def harvest_kota_bogor() -> tuple[list[CatalogEntry], PortalStats]:
    portal = "BSW Kota Bogor"
    url = "https://bsw.kotabogor.go.id/cctv"
    stats = _init_stats(portal, url, "Jawa Barat")
    st, text, err = fetch_text(url, timeout=22.0)
    if st != 200 or not text:
        stats.fetch_status = err or f"HTTP_{st}"
        return [], stats

    detail_ids = sorted(set(re.findall(r"/cctv/(\d+)/detail", text)))
    if not detail_ids:
        stats.fetch_status = "PARSE_ERROR"
        return [], stats

    def fetch_detail(cid: str) -> tuple[str, str, str | None, str | None, str | None]:
        d_url = f"https://bsw.kotabogor.go.id/cctv/{cid}/detail"
        dst, body, _ = fetch_text(d_url, timeout=10.0)
        if dst != 200 or not body:
            return cid, "", None, None, None
        m_stream = re.search(r'https://[^\s"\'<>]+\.m3u8[^\s"\'<>]*', body)
        m_title = re.search(r"<h[1-4][^>]*>(.*?)</h[1-4]>", body, re.S | re.I)
        title = re.sub(r"\s+", " ", re.sub(r"<[^>]+>", "", m_title.group(1))).strip() if m_title else f"Kota Bogor #{cid}"
        if title.lower().startswith("detail cctv") or len(title) < 3:
            title = f"Simpang Bogor #{cid}"
        return cid, title, (m_stream.group(0) if m_stream else None), None, None

    entries: list[CatalogEntry] = []
    with ThreadPoolExecutor(max_workers=12) as pool:
        for idx, (cid, title, stream, lat, lon) in enumerate(pool.map(fetch_detail, detail_ids)):
            if not stream:
                continue
            entry, _ = _make_entry(
                cam_id=f"bgr-{cid}",
                name=title,
                city="Kota Bogor",
                province="Jawa Barat",
                portal_name=portal,
                stream_url=stream,
                lat=lat,
                lon=lon,
                fallback_center=(-6.5971, 106.8060),
                fallback_index=idx,
                referer="https://bsw.kotabogor.go.id/",
                extra_aliases="bogor kota bsw",
            )
            entries.append(entry)
    stats.discovered_count = len(entries)
    return entries, stats

def harvest_garut() -> tuple[list[CatalogEntry], PortalStats]:
    portal = "CCTV Kab. Garut"
    url = "https://cctv.garutkab.go.id/api/public/cameras"
    stats = _init_stats(portal, url, "Jawa Barat")
    st, data, err = fetch_json(url, timeout=22.0)
    if st != 200 or data is None:
        stats.fetch_status = err or f"HTTP_{st}"
        return [], stats
    items = data.get("data", data) if isinstance(data, dict) else data
    if not isinstance(items, list):
        stats.fetch_status = "PARSE_ERROR"
        return [], stats

    entries: list[CatalogEntry] = []
    for idx, item in enumerate(items):
        stream = str(
            item.get("stream_url_hls") or item.get("hls_url") or item.get("stream_url") or item.get("url") or ""
        ).strip()
        if stream and stream.startswith("/"):
            stream = urljoin("https://cctv.garutkab.go.id", stream)
        elif not stream and item.get("stream_key"):
            stream = f"https://cctv.garutkab.go.id/streams/{item['stream_key']}/live.m3u8"
        if ".m3u8" not in stream.lower():
            continue
        cid = str(item.get("id") or idx)
        title = str(item.get("name") or item.get("title") or f"Garut {cid}")
        entry, _ = _make_entry(
            cam_id=f"grt-{slugify(cid, 16)}",
            name=title,
            city="Garut",
            province="Jawa Barat",
            portal_name=portal,
            stream_url=stream,
            lat=item.get("latitude") or item.get("lat"),
            lon=item.get("longitude") or item.get("lng"),
            fallback_center=(-7.2279, 107.9087),
            fallback_index=idx,
            referer="https://cctv.garutkab.go.id/",
        )
        entries.append(entry)
    stats.discovered_count = len(entries)
    return entries, stats

def harvest_indramayu() -> tuple[list[CatalogEntry], PortalStats]:
    portal = "CCTV Kab. Indramayu"
    url = "https://cctv.indramayukab.go.id/"
    stats = _init_stats(portal, url, "Jawa Barat")
    st, text, err = fetch_text(url, timeout=18.0)
    if st != 200 or not text:
        stats.fetch_status = err or f"HTTP_{st}"
        return [], stats
    data = _decode_json_after_marker(text, r"const\s+allStreams\s*=")
    if not isinstance(data, list):
        stats.fetch_status = "PARSE_ERROR"
        return [], stats

    entries: list[CatalogEntry] = []
    for idx, item in enumerate(data):
        stream = str(item.get("hls_url") or "").strip()
        if ".m3u8" not in stream.lower():
            continue
        cid = str(item.get("code") or item.get("id") or idx)
        entry, _ = _make_entry(
            cam_id=f"idm-{slugify(cid, 18)}",
            name=str(item.get("name") or f"Indramayu {cid}"),
            city="Indramayu",
            province="Jawa Barat",
            portal_name=portal,
            stream_url=stream,
            lat=item.get("lat") or item.get("latitude"),
            lon=item.get("lng") or item.get("longitude"),
            fallback_center=(-6.3276, 108.3249),
            fallback_index=idx,
            referer=url,
        )
        entries.append(entry)
    stats.discovered_count = len(entries)
    return entries, stats

def harvest_banyumas() -> tuple[list[CatalogEntry], PortalStats]:
    portal = "ATCS Kab. Banyumas (Purwokerto)"
    url = "https://atcs.banyumaskab.go.id/"
    stats = _init_stats(portal, url, "Jawa Tengah")
    st, text, err = fetch_text(url, timeout=15.0)
    if st != 200 or not text:
        stats.fetch_status = err or f"HTTP_{st}"
        return [], stats

    pattern = re.compile(
        r'lokasiCCTV\["([^"_]+)_([^"]+)"\]\.push\(\{\s*url:\s*"([^"]+)",\s*name:\s*"([^"]+)"',
        re.S,
    )
    matches = pattern.findall(text)
    if not matches:
        stats.fetch_status = "PARSE_ERROR"
        return [], stats

    entries: list[CatalogEntry] = []
    for idx, (lat, lon, stream, name) in enumerate(matches):
        if ".m3u8" not in stream.lower():
            continue
        entry, _ = _make_entry(
            cam_id=f"bms-{slugify(name, 26)}",
            name=name,
            city="Purwokerto / Banyumas",
            province="Jawa Tengah",
            portal_name=portal,
            stream_url=stream,
            lat=lat,
            lon=lon,
            fallback_center=(-7.4243, 109.2396),
            fallback_index=idx,
            referer=url,
            extra_aliases="purwokerto banyumas atcs",
        )
        entries.append(entry)
    stats.discovered_count = len(entries)
    return entries, stats

def harvest_salatiga() -> tuple[list[CatalogEntry], PortalStats]:
    portal = "CCTV Kota Salatiga"
    url = "https://cctv.salatiga.go.id/"
    stats = _init_stats(portal, url, "Jawa Tengah")
    st, text, err = fetch_text(url, timeout=18.0)
    if st != 200 or not text:
        stats.fetch_status = err or f"HTTP_{st}"
        return [], stats
    cams = _decode_json_after_marker(text.replace("\\/", "/"), r"cams\s*:")
    if not isinstance(cams, list):
        stats.fetch_status = "PARSE_ERROR"
        return [], stats

    entries: list[CatalogEntry] = []
    for idx, item in enumerate(cams):
        stream = str(item.get("tautan") or "").strip()
        if ".m3u8" not in stream.lower():
            continue
        cid = str(item.get("id") or idx)
        title = str(item.get("nama") or f"Salatiga {cid}")
        if item.get("lokasi"):
            title = f"{title} ({item['lokasi']})"
        entry, _ = _make_entry(
            cam_id=f"slt-{slugify(cid.split('-')[0], 14)}",
            name=title,
            city="Salatiga",
            province="Jawa Tengah",
            portal_name=portal,
            stream_url=stream,
            lat=item.get("lat") or item.get("latitude"),
            lon=item.get("lng") or item.get("longitude"),
            fallback_center=(-7.3305, 110.5084),
            fallback_index=idx,
            referer=url,
            snapshot_url=item.get("gambar"),
        )
        entries.append(entry)
    stats.discovered_count = len(entries)
    return entries, stats
