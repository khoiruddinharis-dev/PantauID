"""Markdown audit report generator for Phase 7A catalog harvest."""

from __future__ import annotations

from collections import Counter
from datetime import datetime, timezone

from models import CatalogEntry, PortalStats
from preserve_merge import MergeStats


def build_harvest_report(
    *,
    live_entries: list[CatalogEntry],
    municipal_stats: list[PortalStats],
    toll_stats: list[PortalStats],
    unavailable_logs: list[PortalStats],
    diagnostics: list[str],
    seed_path: str,
    v2_path: str,
    merge_stats: MergeStats | None = None,
) -> str:
    """Renders transparent verification statistics and coverage tables in Markdown."""
    now_iso = datetime.now(timezone.utc).astimezone().isoformat(timespec="seconds")
    cat_counts = Counter(e.category for e in live_entries)
    proto_counts = Counter(e.protocol for e in live_entries)
    city_counts = Counter((e.province, e.city) for e in live_entries if e.category != "TOLL")
    toll_counts = Counter(e.toll_road_name or "Lainnya" for e in live_entries if e.category == "TOLL")
    estimated_gps_count = sum(1 for e in live_entries if e.coords_estimated)

    total_discovered = sum(s.discovered_count for s in municipal_stats) + sum(s.discovered_count for s in toll_stats)
    total_failed = sum(s.failed_count for s in municipal_stats) + sum(s.failed_count for s in toll_stats)
    total_cleartext = sum(s.cleartext_skipped_count for s in municipal_stats) + sum(
        s.cleartext_skipped_count for s in toll_stats
    )

    lines: list[str] = [
        "# Phase 7A — Laporan Harvest & Verifikasi Live Katalog PantauID v2",
        "",
        f"- **Waktu Eksekusi:** `{now_iso}`",
        f"- **Output Seed Aplikasi Android:** `{seed_path}`",
        f"- **Output Katalog Referensi v2:** `{v2_path}`",
        f"- **Kebijakan Verifikasi:** Zero-Slop Strict Gate (`HTTPS` + `#EXTM3U` untuk `HLS`, `image/*` / `multipart` untuk `SNAPSHOT`/`MJPEG`)",
        "",
        "## Ringkasan Eksekutif",
        "",
        "| Metrik | Jumlah |",
        "| --- | ---: |",
        f"| Total Kandidat Unik Terkumpul (Discovered) | {total_discovered} |",
        f"| Kamera Terverifikasi Live pada Run Ini | {merge_stats.live_verified_count if merge_stats else len(live_entries)} |",
        f"| Kamera Dipertahankan dari Baseline (Preserved / Geo-Blocked) | {merge_stats.preserved_baseline_count if merge_stats else 0} |",
        f"| Kamera Baru Ditambahkan | {merge_stats.newly_added_count if merge_stats else 0} |",
        f"| URL / Metadata Diperbarui | {merge_stats.urls_updated_count if merge_stats else 0} |",
        f"| Kamera Baseline Dipangkas (`--prune-dead`) | {merge_stats.pruned_count if merge_stats else 0} |",
        f"| **Total Katalog Final (`pantauid_catalog_v2.json`)** | **{merge_stats.final_count if merge_stats else len(live_entries)}** |",
        f"| Ditolak Verifikasi Live pada Run Ini (404/403/Timeout/HTML/Empty) | {total_failed} |",
        f"| Dilewati karena HTTP Cleartext Only (`http://` non-HTTPS) | {total_cleartext} |",
        f"| Menggunakan Koordinat Pusat Kota Fallback (Portal tanpa GPS) | {estimated_gps_count} |",
        "",
        "### Distribusi Kategori & Protokol (Live)",
        "",
        f"- **STREET (Jalan Kota/Kabupaten):** {cat_counts.get('STREET', 0)}",
        f"- **TOLL (Jalan Tol Pulau Jawa):** {cat_counts.get('TOLL', 0)}",
        f"- **PUBLIC_FACILITY / QA Seed:** {cat_counts.get('PUBLIC_FACILITY', 0)}",
        f"- **Protokol:** `HLS` = {proto_counts.get('HLS', 0)}, `SNAPSHOT` = {proto_counts.get('SNAPSHOT', 0)}, `MJPEG` = {proto_counts.get('MJPEG', 0)}",
        "",
        "## Cakupan Portal Kota & Kabupaten (Terurut Provinsi)",
        "",
        "| Provinsi | Portal Sumber | Status | Ditemukan | Live | Gagal / Catatan |",
        "| --- | --- | --- | ---: | ---: | --- |",
    ]

    for stat in sorted(municipal_stats, key=lambda s: (s.region, s.portal_name)):
        fail_summary = ", ".join(f"{k}:{v}" for k, v in sorted(stat.failure_reasons.items())) or "-"
        extra = f" | {stat.notes}" if stat.notes else ""
        lines.append(
            f"| {stat.region} | [{stat.portal_name}]({stat.portal_url}) | {stat.fetch_status} | "
            f"{stat.discovered_count} | **{stat.verified_live_count}** | {fail_summary}{extra} |"
        )

    lines.extend(
        [
            "",
            "### Jumlah Kamera Live per Kota/Kabupaten (Non-Tol)",
            "",
            "| Provinsi | Kota / Kabupaten | Jumlah Live |",
            "| --- | --- | ---: |",
        ]
    )
    for (prov, city), count in sorted(city_counts.items()):
        lines.append(f"| {prov} | {city} | **{count}** |")

    lines.extend(
        [
            "",
            "## Cakupan Ruas Jalan Tol Pulau Jawa (BPJT + Bina Marga)",
            "",
            "| Wilayah | Ruas Jalan Tol / Sumber | Status | Ditemukan | Live | Gagal / Diagnosis |",
            "| --- | --- | --- | ---: | ---: | --- |",
        ]
    )
    for stat in sorted(toll_stats, key=lambda s: (s.verified_live_count == 0, s.region, s.portal_name)):
        fail_summary = ", ".join(f"{k}:{v}" for k, v in sorted(stat.failure_reasons.items())) or (stat.notes or "-")
        if stat.cleartext_skipped_count:
            fail_summary += f" (HTTP-only skipped: {stat.cleartext_skipped_count})"
        lines.append(
            f"| {stat.region} | {stat.portal_name} | {stat.fetch_status} | "
            f"{stat.discovered_count} | **{stat.verified_live_count}** | {fail_summary} |"
        )

    if toll_counts:
        lines.extend(
            [
                "",
                "### Rekap Kamera Live per Nama Ruas Tol (`tollRoadName`)",
                "",
                "| Nama Ruas Tol | Kamera Live |",
                "| --- | ---: |",
            ]
        )
        for road_name, count in sorted(toll_counts.items(), key=lambda x: (-x[1], x[0])):
            lines.append(f"| {road_name} | **{count}** |")

    lines.extend(
        [
            "",
            "## Portal / Ruas Tidak Tersedia, Terblokir, atau Token-Gated (Dilaporkan Apa Adanya)",
            "",
            "| Daerah / Portal | URL Diuji | Status | Diagnosis Nyata |",
            "| --- | --- | --- | --- |",
        ]
    )
    for stat in unavailable_logs:
        lines.append(f"| {stat.portal_name} | `{stat.portal_url}` | `{stat.fetch_status}` | {stat.notes} |")

    lines.extend(["", "## Diagnostik Teknis Tambahan", ""])
    for diag in diagnostics:
        lines.append(f"- {diag}")
    lines.append("")
    return "\n".join(lines)
