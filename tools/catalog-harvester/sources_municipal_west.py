"""Unchanged legacy municipal camera adapters."""

from __future__ import annotations

from sources_municipal_common import *  # noqa: F403

def harvest_yogyakarta() -> tuple[list[CatalogEntry], PortalStats]:
    portal = "CCTV JogjaKota (ATCS Yogyakarta)"
    url = "https://cctv.jogjakota.go.id/"
    stats = _init_stats(portal, url, "DI Yogyakarta")
    opener = new_cookie_opener()
    st, _, err = fetch_text("https://cctv.jogjakota.go.id/home", timeout=15.0, opener=opener)
    if st != 200:
        stats.fetch_status = err or f"HTTP_{st}"
        return [], stats
    st2, data, err2 = fetch_json(
        "https://cctv.jogjakota.go.id/home/getdata",
        headers={"Referer": "https://cctv.jogjakota.go.id/home", "X-Requested-With": "XMLHttpRequest"},
        timeout=15.0,
        opener=opener,
    )
    if st2 != 200 or not isinstance(data, list):
        stats.fetch_status = err2 or f"HTTP_{st2}"
        return [], stats

    entries: list[CatalogEntry] = []
    for idx, item in enumerate(data):
        link = str(item.get("cctv_link") or "").strip()
        if not link.startswith("http"):
            continue
        cid = str(item.get("cctv_id") or idx + 1).strip()
        title = str(item.get("cctv_title") or f"Yogyakarta {cid}").strip()
        entry, _ = _make_entry(
            cam_id=f"jogja-{cid}",
            name=title,
            city="Yogyakarta",
            province="DI Yogyakarta",
            portal_name=portal,
            stream_url=link,
            lat=item.get("cctv_latitude"),
            lon=item.get("cctv_longitude"),
            fallback_center=(-7.7956, 110.3695),
            fallback_index=idx,
            referer="https://cctv.jogjakota.go.id/",
            extra_aliases="jogja yogya diy atcs",
        )
        entries.append(entry)
    stats.discovered_count = len(entries)
    return entries, stats

def harvest_bandung() -> tuple[list[CatalogEntry], PortalStats]:
    portal = "Pelindung Bandung (ATCS Kota Bandung)"
    url = "https://pelindung.bandung.go.id:8443/api/cek"
    stats = _init_stats(portal, url, "Jawa Barat")
    st, data, err = fetch_json(url, headers={"Referer": "https://pelindung.bandung.go.id:8443/"}, timeout=15.0)
    if st != 200 or not isinstance(data, list):
        stats.fetch_status = err or f"HTTP_{st}"
        return [], stats

    entries: list[CatalogEntry] = []
    for idx, item in enumerate(data):
        stream = str(item.get("stream_cctv") or "").strip()
        if not stream.startswith("http"):
            continue
        raw_id = str(item.get("id") or idx)
        short_id = raw_id.split("-")[0][:8] if "-" in raw_id else raw_id[:8]
        entry, _ = _make_entry(
            cam_id=f"bdg-{short_id}",
            name=str(item.get("cctv_name") or f"Bandung {short_id}"),
            city="Bandung",
            province="Jawa Barat",
            portal_name=portal,
            stream_url=stream,
            lat=item.get("lat"),
            lon=item.get("lng"),
            fallback_center=(-6.9175, 107.6191),
            fallback_index=idx,
            referer="https://pelindung.bandung.go.id:8443/",
            extra_aliases="pelindung bandung atcs",
        )
        entries.append(entry)
    stats.discovered_count = len(entries)
    return entries, stats

def harvest_magelang() -> tuple[list[CatalogEntry], PortalStats]:
    portal = "CCTV Kota Magelang"
    url = "https://cctv.magelangkota.go.id/map"
    stats = _init_stats(portal, url, "Jawa Tengah")
    st, text, err = fetch_text(url, timeout=18.0)
    if st != 200 or not text:
        stats.fetch_status = err or f"HTTP_{st}"
        return [], stats

    cleaned = text.replace("\\/", "/")
    data = None
    for match in re.finditer(r'\[\s*\{\s*"id"\s*:', cleaned):
        try:
            candidate, _ = json.JSONDecoder().raw_decode(cleaned[match.start():])
        except json.JSONDecodeError:
            continue
        if isinstance(candidate, list) and candidate and isinstance(candidate[0], dict) and "monitor" in candidate[0]:
            data = candidate
            break
    if not isinstance(data, list):
        stats.fetch_status = "PARSE_ERROR"
        return [], stats

    entries: list[CatalogEntry] = []
    for idx, item in enumerate(data):
        mon = item.get("monitor") or {}
        stream = str(mon.get("hls_link") or "").strip()
        if ".m3u8" not in stream.lower():
            continue
        cid = str(item.get("id") or idx)
        title = str(item.get("name") or f"Magelang {cid}")
        entry, _ = _make_entry(
            cam_id=f"mgl-{slugify(cid, 16)}",
            name=title,
            city="Magelang",
            province="Jawa Tengah",
            portal_name=portal,
            stream_url=stream,
            lat=item.get("latitude"),
            lon=item.get("longitude"),
            fallback_center=(-7.4797, 110.2177),
            fallback_index=idx,
            referer="https://cctv.magelangkota.go.id/",
        )
        entries.append(entry)
    stats.discovered_count = len(entries)
    return entries, stats

def harvest_tasikmalaya() -> tuple[list[CatalogEntry], PortalStats]:
    portal = "ATCS Kota Tasikmalaya"
    url = "https://atcs.tasikmalayakota.go.id/"
    stats = _init_stats(portal, url, "Jawa Barat")
    st, text, err = fetch_text(url, timeout=15.0)
    if st != 200 or not text:
        stats.fetch_status = err or f"HTTP_{st}"
        return [], stats
    data = _decode_json_after_marker(text, r"var\s+cctv\s*=")
    if isinstance(data, dict):
        items = list(data.values())
    elif isinstance(data, list):
        items = data
    else:
        stats.fetch_status = "PARSE_ERROR"
        return [], stats

    entries: list[CatalogEntry] = []
    for idx, item in enumerate(items):
        if not isinstance(item, dict):
            continue
        stream = str(item.get("link") or "").strip()
        if ".m3u8" not in stream.lower():
            continue
        cid = str(item.get("id") or idx)
        title = str(item.get("nama") or f"Tasikmalaya {cid}")
        entry, _ = _make_entry(
            cam_id=f"tsm-{slugify(cid, 16)}",
            name=title,
            city="Tasikmalaya",
            province="Jawa Barat",
            portal_name=portal,
            stream_url=stream,
            lat=item.get("lokasi_lat"),
            lon=item.get("lokasi_lng"),
            fallback_center=(-7.3274, 108.2207),
            fallback_index=idx,
            referer=url,
            extra_aliases="tasik atcs",
        )
        entries.append(entry)
    stats.discovered_count = len(entries)
    return entries, stats
