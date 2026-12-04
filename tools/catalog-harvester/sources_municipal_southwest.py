"""Unchanged legacy municipal camera adapters."""

from __future__ import annotations

from sources_municipal_common import *  # noqa: F403

def harvest_depok() -> tuple[list[CatalogEntry], PortalStats]:
    portal = "Dishub Kota Depok"
    url = "https://dishub.depok.go.id/cctv"
    stats = _init_stats(portal, url, "Jawa Barat")
    st, text, err = fetch_text(url, timeout=15.0)
    if st != 200 or not text:
        stats.fetch_status = err or f"HTTP_{st}"
        return [], stats
    data = _decode_json_after_marker(text, r"(?:const|let|var)?\s*dataCCTV\s*=")
    if not isinstance(data, list):
        stats.fetch_status = "PARSE_ERROR"
        return [], stats

    entries: list[CatalogEntry] = []
    for idx, item in enumerate(data):
        ip = str(item.get("ip") or "").strip()
        if not ip:
            continue
        ip_no_dots = ip.replace(".", "")
        stream = f"https://dishub.depok.go.id/vi/{ip_no_dots}.m3u8"
        title = str(item.get("nama_cctv") or f"Depok {ip}")
        entry, _ = _make_entry(
            cam_id=f"dpk-{ip_no_dots}",
            name=title,
            city="Depok",
            province="Jawa Barat",
            portal_name=portal,
            stream_url=stream,
            lat=item.get("latitude"),
            lon=item.get("longitude"),
            fallback_center=(-6.4025, 106.7942),
            fallback_index=idx,
            referer=url,
        )
        entries.append(entry)
    stats.discovered_count = len(entries)
    return entries, stats

def harvest_bekasi() -> tuple[list[CatalogEntry], PortalStats]:
    portal = "Bekasi Kota CCTV (Adudondang)"
    url = "https://adudondang.bekasikota.go.id/cctv.json"
    stats = _init_stats(portal, url, "Jawa Barat")
    st, data, err = fetch_json(url, timeout=15.0)
    if st != 200 or not isinstance(data, list):
        stats.fetch_status = err or f"HTTP_{st}"
        return [], stats

    entries: list[CatalogEntry] = []
    for idx, item in enumerate(data):
        path = str(item.get("path") or "").strip().lstrip("/")
        if not path:
            continue
        stream = f"https://eofficev2.bekasikota.go.id/backupcctv/m3/{path}"
        title = str(item.get("name") or path)
        entry, _ = _make_entry(
            cam_id=f"bks-{slugify(title, 26)}",
            name=title,
            city="Bekasi",
            province="Jawa Barat",
            portal_name=portal,
            stream_url=stream,
            lat=item.get("lat"),
            lon=item.get("lng"),
            fallback_center=(-6.2383, 106.9756),
            fallback_index=idx,
            referer="https://adudondang.bekasikota.go.id/",
            extra_aliases="jabodetabek bekasi",
        )
        entries.append(entry)
    stats.discovered_count = len(entries)
    return entries, stats

def harvest_kab_tangerang() -> tuple[list[CatalogEntry], PortalStats]:
    portal = "Dishub Kab. Tangerang"
    url = "https://cctv-dishub.tangerangkab.go.id/cctv-map"
    stats = _init_stats(portal, url, "Banten")
    st, text, err = fetch_text(url, timeout=18.0)
    if st != 200 or not text:
        stats.fetch_status = err or f"HTTP_{st}"
        return [], stats

    unescaped = html_lib.unescape(text).replace("\\/", "/")
    raw_cameras = _decode_json_after_marker(unescaped, r'"cameras"\s*:')
    if (
        isinstance(raw_cameras, list)
        and len(raw_cameras) == 2
        and isinstance(raw_cameras[0], list)
        and isinstance(raw_cameras[1], dict)
    ):
        data = raw_cameras[0]
    else:
        data = raw_cameras
    if not isinstance(data, list):
        stats.fetch_status = "PARSE_ERROR"
        return [], stats

    entries: list[CatalogEntry] = []
    for idx, raw_item in enumerate(data):
        # Livewire wire:snapshot wraps objects in [dict, {"s": "arr"}]
        item = raw_item[0] if isinstance(raw_item, list) and raw_item and isinstance(raw_item[0], dict) else raw_item
        if not isinstance(item, dict):
            continue
        stream = str(item.get("url") or "").strip()
        if ".m3u8" not in stream.lower():
            continue
        cid = str(item.get("id") or idx)
        entry, _ = _make_entry(
            cam_id=f"kbtng-{slugify(cid, 16)}",
            name=str(item.get("name") or f"Kab. Tangerang {cid}"),
            city="Kab. Tangerang",
            province="Banten",
            portal_name=portal,
            stream_url=stream,
            lat=item.get("latitude"),
            lon=item.get("longitude"),
            fallback_center=(-6.1745, 106.4820),
            fallback_index=idx,
            referer=url,
            extra_aliases="tangerang kab. tangerang kabupaten tangerang cikupa jayanti cisauk pasar kemis banten",
        )
        entries.append(entry)
    stats.discovered_count = len(entries)
    return entries, stats

def harvest_kota_serang() -> tuple[list[CatalogEntry], PortalStats]:
    portal = "Diskominfo Kota Serang"
    url = "https://cctv.serangkota.go.id/api/cctv"
    stats = _init_stats(portal, url, "Banten")
    st, data, err = fetch_json(url, timeout=15.0)
    if st != 200 or not isinstance(data, dict):
        stats.fetch_status = err or f"HTTP_{st}"
        return [], stats

    features = data.get("features") or []
    entries: list[CatalogEntry] = []
    for idx, feat in enumerate(features):
        props = (feat or {}).get("properties") or {}
        rtsp_ip = str(props.get("rtsp_ip") or "").strip()
        qs = parse_qs(urlsplit(rtsp_ip.replace("https://stream.serangkota.go.id:", "https://stream.serangkota.go.id")).query)
        cam_name = (qs.get("name") or [""])[0].strip()
        if not cam_name:
            continue
        stream = f"https://stream.serangkota.go.id/LiveApp/streams/{cam_name}.m3u8"
        cid = str(props.get("id") or cam_name)
        entry, _ = _make_entry(
            cam_id=f"srg-{slugify(cam_name, 22)}",
            name=str(props.get("place_name") or f"Serang {cid}"),
            city="Serang",
            province="Banten",
            portal_name=portal,
            stream_url=stream,
            lat=props.get("latitude"),
            lon=props.get("longitude"),
            fallback_center=(-6.1104, 106.1639),
            fallback_index=idx,
            referer="https://cctv.serangkota.go.id/",
            extra_aliases=str(props.get("address") or ""),
        )
        entries.append(entry)
    stats.discovered_count = len(entries)
    return entries, stats
