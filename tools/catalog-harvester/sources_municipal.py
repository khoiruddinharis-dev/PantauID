"""Modular harvesters and live status probes for Indonesian city/regency CCTV portals."""

from __future__ import annotations

import html as html_lib
import json
import re
from concurrent.futures import ThreadPoolExecutor, as_completed
from typing import Any
from urllib.parse import parse_qs, urljoin, urlsplit

from auto_discovery import discover_java_public_cctv
from http_utils import fetch_json, fetch_text, new_cookie_opener
from sources_java_adapters import collect_dedicated_java_adapters
from models import (
    CatalogEntry,
    PortalStats,
    build_search_aliases,
    is_valid_indonesia_coord,
    normalize_url,
    offset_fallback_coord,
    parse_float,
    slugify,
)


def _decode_json_after_marker(text: str, marker_regex: str) -> Any | None:
    match = re.search(marker_regex, text)
    if not match:
        return None
    start = match.end()
    while start < len(text) and text[start] not in "[{":
        start += 1
    if start >= len(text):
        return None
    try:
        obj, _ = json.JSONDecoder().raw_decode(text[start:])
        return obj
    except json.JSONDecodeError:
        return None


def _make_entry(
    *,
    cam_id: str,
    name: str,
    city: str,
    province: str,
    portal_name: str,
    stream_url: str,
    lat: Any,
    lon: Any,
    fallback_center: tuple[float, float],
    fallback_index: int,
    referer: str,
    protocol: str = "HLS",
    snapshot_url: str | None = None,
    category: str = "STREET",
    extra_aliases: str = "",
) -> tuple[CatalogEntry, bool]:
    p_lat = parse_float(lat)
    p_lon = parse_float(lon)
    estimated = not is_valid_indonesia_coord(p_lat, p_lon)
    if estimated:
        use_lat, use_lon = offset_fallback_coord(fallback_center[0], fallback_center[1], fallback_index)
    else:
        assert p_lat is not None and p_lon is not None
        use_lat, use_lon = p_lat, p_lon
    clean_url = normalize_url(stream_url)
    clean_snap = normalize_url(snapshot_url) if snapshot_url else (clean_url if protocol == "SNAPSHOT" else None)
    entry = CatalogEntry(
        id=cam_id,
        name=re.sub(r"\s+", " ", name).strip(),
        city=city,
        province=province,
        category=category,
        toll_road_name=None,
        km_marker=None,
        search_aliases=build_search_aliases(city, province, name, extra_aliases),
        source_portal=portal_name,
        protocol=protocol,
        stream_url=clean_url,
        snapshot_url=clean_snap,
        latitude=use_lat,
        longitude=use_lon,
        referer_header=referer,
        coords_estimated=estimated,
    )
    return entry, estimated


def _init_stats(name: str, url: str, region: str, category: str = "STREET") -> PortalStats:
    return PortalStats(portal_name=name, portal_url=url, region=region, category=category, fetch_status="OK")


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


def harvest_semarang() -> tuple[list[CatalogEntry], PortalStats]:
    portal = "Pantau Semar (Kota Semarang)"
    url = "https://pantausemar.semarangkota.go.id/"
    stats = _init_stats(portal, url, "Jawa Tengah")
    st, text, err = fetch_text(url, timeout=18.0)
    if st != 200 or not text:
        stats.fetch_status = err or f"HTTP_{st}"
        return [], stats
    data = _decode_json_after_marker(text, r"var\s+cctvs\s*=")
    if not isinstance(data, list):
        stats.fetch_status = "PARSE_ERROR"
        return [], stats

    entries: list[CatalogEntry] = []
    for idx, item in enumerate(data):
        links = item.get("links") or []
        stream = ""
        if isinstance(links, list):
            for lnk in links:
                u = str((lnk or {}).get("url") or "").strip()
                if ".m3u8" in u.lower():
                    stream = u
                    break
        if not stream:
            continue
        cid = str(item.get("cctv_id") or idx)
        title = str(item.get("name") or item.get("owner_name") or f"Semarang {cid}")
        entry, _ = _make_entry(
            cam_id=f"smg-{slugify(cid, 20)}",
            name=title,
            city="Semarang",
            province="Jawa Tengah",
            portal_name=portal,
            stream_url=stream,
            lat=item.get("lat"),
            lon=item.get("lng"),
            fallback_center=(-6.9667, 110.4167),
            fallback_index=idx,
            referer=url,
            extra_aliases=f"pantau semar {item.get('owner_name') or ''}",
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


def harvest_cirebon() -> tuple[list[CatalogEntry], PortalStats]:
    portal = "CCTV Kota Cirebon"
    url = "https://cctv.cirebonkota.go.id/api/status"
    stats = _init_stats(portal, url, "Jawa Barat")
    st, data, err = fetch_json(url, timeout=15.0)
    if st != 200 or not isinstance(data, list):
        stats.fetch_status = err or f"HTTP_{st}"
        return [], stats

    entries: list[CatalogEntry] = []
    for idx, item in enumerate(data):
        slug = str(item.get("slug") or "").strip()
        if not slug:
            continue
        stream = f"https://cctv.cirebonkota.go.id/hls/{slug}/index.m3u8"
        entry, _ = _make_entry(
            cam_id=f"crb-{slugify(slug, 24)}",
            name=str(item.get("name") or slug),
            city="Cirebon",
            province="Jawa Barat",
            portal_name=portal,
            stream_url=stream,
            lat=item.get("lat"),
            lon=item.get("lon"),
            fallback_center=(-6.7320, 108.5523),
            fallback_index=idx,
            referer="https://cctv.cirebonkota.go.id/",
        )
        entries.append(entry)
    stats.discovered_count = len(entries)
    return entries, stats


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


UNAVAILABLE_PORTAL_PROBES: tuple[tuple[str, str, str, str, str], ...] = (
    ("DKI Jakarta SmartCity", "https://smartcity.jakarta.go.id/cctv", "DKI Jakarta", "BLOCKED", "Mengembalikan halaman 'Akses Dibatasi' tanpa feed publik"),
    ("Jakarta Balitower CCTV", "https://cctv.balitower.co.id/", "DKI Jakarta", "UNREACHABLE", "Koneksi timeout saat diakses dari luar jaringan internal"),
    ("Kota Surabaya (SITS Dishub)", "https://sits.surabaya.go.id/", "Jawa Timur", "UNREACHABLE", "DNS NXDOMAIN; dishub.surabaya.go.id hanya menautkan aplikasi Android SITS"),
    ("Kota Tangerang", "https://live.tangerangkota.go.id/", "Banten", "UNREACHABLE", "DNS NXDOMAIN pada subdomain live/cctv/atcs.tangerangkota.go.id"),
    ("Kota Tangerang Selatan", "https://cctv.tangerangselatankota.go.id/", "Banten", "UNREACHABLE", "DNS NXDOMAIN pada portal Tangsel"),
    ("Kab. Bogor ITS CCTV", "https://itscctv-dishub.bogorkab.go.id/api/v3/pv/ldevice", "Jawa Barat", "UNREACHABLE", "API daftar lokasi aktif namun proxy stream HLS timeout / HTML"),
    ("Kota Malang", "https://cctv.malangkota.go.id/", "Jawa Timur", "TOKEN_GATED", "Daftar kamera tersedia di API v2 namun endpoint HLS mengembalikan 403/404"),
    ("Kab. Brebes", "https://cctv.brebeskab.go.id/api/gis/cameras", "Jawa Tengah", "BLOCKED", "Endpoint GIS kamera mengembalikan HTTP 401 Unauthorized"),
    ("Kab. Jombang", "https://cctv.jombangkab.go.id/", "Jawa Timur", "TOKEN_GATED", "Menggunakan ZoneMinder nph-zms dengan JWT token singkat (kedaluwarsa)"),
    ("Kab. Tuban", "https://cctv.tubankab.go.id/api/geometries", "Jawa Timur", "UNREACHABLE", "Stream port :8888 HTTP timeout & ditolak kebijakan cleartext Android"),
    ("Kab. Sidoarjo", "https://atcs.sidoarjokab.go.id/", "Jawa Timur", "UNREACHABLE", "Connection refused / timeout"),
    ("Kab. Sleman & Kab. Bantul", "https://cctv.slemankab.go.id/", "DI Yogyakarta", "UNREACHABLE", "DNS NXDOMAIN pada subdomain cctv.slemankab / cctv.bantulkab"),
    ("Kab. Karawang & Kota Sukabumi", "https://cctv.karawangkab.go.id/", "Jawa Barat", "UNREACHABLE", "DNS NXDOMAIN pada subdomain cctv/atcs publik"),
    ("RTTMC Kemenhub (Nasional)", "https://rttmc.dephub.go.id/", "Nasional", "UNREACHABLE", "DNS NXDOMAIN pada portal publik RTTMC/Hubdat"),
)


def collect_unavailable_portal_logs() -> list[PortalStats]:
    """Probes major unavailable/gated portals live to verify current status honestly."""
    def check_one(item: tuple[str, str, str, str, str]) -> PortalStats:
        name, url, region, default_status, note = item
        st, text, err = fetch_text(url, timeout=6.0, max_bytes=32768)
        observed = note
        if st is None:
            status_code = "UNREACHABLE"
            if "getaddrinfo" in (err or ""):
                observed = f"{note} (terkonfirmasi: DNS_ERROR)"
            else:
                observed = f"{note} ({err or 'timeout'})"
        elif st in (401, 403):
            status_code = "BLOCKED"
            observed = f"{note} (terkonfirmasi HTTP {st})"
        elif "akses dibatasi" in text.lower():
            status_code = "BLOCKED"
            observed = f"{note} (terkonfirmasi HTTP {st}: Akses Dibatasi)"
        else:
            status_code = default_status
            observed = f"{note} (status portal HTTP {st})"
        return PortalStats(
            portal_name=name,
            portal_url=url,
            region=region,
            category="STREET",
            fetch_status=status_code,
            notes=observed,
        )

    with ThreadPoolExecutor(max_workers=8) as pool:
        return list(pool.map(check_one, UNAVAILABLE_PORTAL_PROBES))


def collect_all_municipal_candidates() -> tuple[list[CatalogEntry], dict[str, PortalStats], list[PortalStats]]:
    """Runs all municipal portal adapters concurrently and returns candidates + audit telemetry."""
    harvesters = [
        harvest_yogyakarta,
        harvest_bandung,
        harvest_semarang,
        harvest_magelang,
        harvest_tasikmalaya,
        harvest_cirebon,
        harvest_depok,
        harvest_bekasi,
        harvest_kab_tangerang,
        harvest_kota_serang,
        harvest_kota_bogor,
        harvest_garut,
        harvest_indramayu,
        harvest_banyumas,
        harvest_salatiga,
        harvest_pekalongan_kab,
        harvest_pemalang,
        harvest_solo,
        harvest_kendal,
    ]
    all_entries: list[CatalogEntry] = []
    stats_map: dict[str, PortalStats] = {}
    with ThreadPoolExecutor(max_workers=8) as pool:
        futures = [pool.submit(fn) for fn in harvesters]
        for fut in as_completed(futures):
            entries, stats = fut.result()
            all_entries.extend(entries)
            stats_map[stats.portal_name] = stats

    adapter_entries, adapter_stats = collect_dedicated_java_adapters()
    all_entries.extend(adapter_entries)
    stats_map.update(adapter_stats)

    discovered_entries, discovered_stats = discover_java_public_cctv()
    all_entries.extend(discovered_entries)
    for d_stat in discovered_stats:
        stats_map[d_stat.portal_name] = d_stat

    unavailable = collect_unavailable_portal_logs()
    return all_entries, stats_map, unavailable
