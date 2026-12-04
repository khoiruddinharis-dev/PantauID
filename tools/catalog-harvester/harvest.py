"""CLI entry point for PantauID live catalog harvesting, baseline preservation merge, & verification."""

from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path

from models import CatalogEntry, PortalStats, build_search_aliases
from preserve_merge import load_baseline_catalog, merge_catalog_with_baseline
from report import build_harvest_report
from sources_municipal import collect_all_municipal_candidates
from sources_tolls import collect_java_toll_candidates
from verifier import verify_candidates_batch
from lebak_streams import (
    is_lebak_camera_entry,
    prefer_one_lebak_stream_per_camera,
    retain_baseline_ids_for_live_lebak,
)

REPO_ROOT = Path(__file__).resolve().parents[2]
SEED_OUTPUT_PATH = REPO_ROOT / "app" / "src" / "main" / "assets" / "catalog_seed.json"
V2_OUTPUT_PATH = REPO_ROOT / "docs" / "catalog" / "pantauid_catalog_v2.json"
REPORT_OUTPUT_PATH = REPO_ROOT / "docs" / "evidence" / "phase-7a" / "harvest_report.md"

QA_TEST_STREAM = CatalogEntry(
    id="qa-mux-bbb",
    name="Uji Pemutar HD/FHD (Big Buck Bunny HLS)",
    city="Jakarta",
    province="DKI Jakarta",
    category="PUBLIC_FACILITY",
    toll_road_name=None,
    km_marker=None,
    search_aliases=build_search_aliases("jakarta mux test stream hd fhd"),
    source_portal="Mux Test Streams (QA Anchor)",
    protocol="HLS",
    stream_url="https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
    snapshot_url=None,
    latitude=-6.1944,
    longitude=106.8229,
    referer_header=None,
    coords_estimated=False,
)


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="PantauID Indonesian live CCTV catalog harvester")
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument(
        "--preserve-existing",
        action="store_true",
        help="Preserve verified baseline cameras that fail/timeout in this run (default behavior)",
    )
    mode.add_argument(
        "--prune-dead",
        action="store_true",
        help="Prune baseline cameras that fail verification in this run (manual local use only)",
    )
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    args = parse_args(argv)
    preserve_existing = not args.prune_dead

    loaded_baseline = load_baseline_catalog(V2_OUTPUT_PATH)
    baseline_entries = prefer_one_lebak_stream_per_camera(loaded_baseline)
    baseline_lebak_before = sum(is_lebak_camera_entry(entry) for entry in loaded_baseline)
    baseline_lebak_after = sum(is_lebak_camera_entry(entry) for entry in baseline_entries)
    if len(loaded_baseline) - baseline_lebak_before != len(baseline_entries) - baseline_lebak_after:
        raise RuntimeError("Lebak canonicalization changed non-Lebak baseline entries")
    print(
        f"[0/4] Baseline loaded: {len(loaded_baseline)} entries | "
        f"Lebak physical streams canonicalized {baseline_lebak_before}->{baseline_lebak_after} | mode="
        f"{'preserve-existing' if preserve_existing else 'prune-dead'}",
        flush=True,
    )

    print("[1/4] Collecting municipal portal candidates...", flush=True)
    muni_candidates, muni_stats, unavailable_logs = collect_all_municipal_candidates()
    print(f"      Municipal candidates collected: {len(muni_candidates)} across {len(muni_stats)} portals", flush=True)

    print("[2/4] Collecting Java toll corridor candidates (BPJT + Bina Marga)...", flush=True)
    toll_candidates, toll_stats, toll_diagnostics = collect_java_toll_candidates()
    print(f"      Toll candidates collected: {len(toll_candidates)} across {len(toll_stats)} corridors", flush=True)

    qa_stats = PortalStats(
        portal_name=QA_TEST_STREAM.source_portal,
        portal_url=QA_TEST_STREAM.stream_url,
        region="DKI Jakarta",
        category="PUBLIC_FACILITY",
        fetch_status="OK",
        discovered_count=1,
    )

    all_stats: dict[str, PortalStats] = {**muni_stats, **toll_stats, qa_stats.portal_name: qa_stats}
    all_candidates = [QA_TEST_STREAM, *muni_candidates, *toll_candidates]

    print(f"[3/4] Running strict live HTTP verification across {len(all_candidates)} candidates...", flush=True)
    live_entries = verify_candidates_batch(
        all_candidates,
        all_stats,
        max_workers=36,
        https_only=True,
        max_per_host=16,
    )
    live_entries = prefer_one_lebak_stream_per_camera(live_entries)
    live_entries = retain_baseline_ids_for_live_lebak(live_entries, baseline_entries)
    print(f"      Live verified cameras in this run: {len(live_entries)}", flush=True)

    merged_entries, merge_stats = merge_catalog_with_baseline(
        baseline=baseline_entries,
        live_entries=live_entries,
        preserve_existing=preserve_existing,
    )
    print(
        f"      Merge summary: final={merge_stats.final_count}, live={merge_stats.live_verified_count}, "
        f"preserved={merge_stats.preserved_baseline_count}, new={merge_stats.newly_added_count}, "
        f"updated={merge_stats.urls_updated_count}, pruned={merge_stats.pruned_count}",
        flush=True,
    )

    # Ensure deterministic sort: QA anchor first, then Yogyakarta/Bandung seed cities, then by province/city/name
    def sort_key(entry: CatalogEntry) -> tuple[int, str, str, str]:
        if entry.id == "qa-mux-bbb":
            return (0, "", "", "")
        if entry.city == "Yogyakarta":
            return (1, entry.province, entry.city, entry.name)
        if entry.city == "Bandung":
            return (2, entry.province, entry.city, entry.name)
        if entry.category == "STREET":
            return (3, entry.province, entry.city, entry.name)
        return (4, entry.province, entry.toll_road_name or "", entry.name)

    merged_entries.sort(key=sort_key)
    payload = [entry.to_dict() for entry in merged_entries]

    SEED_OUTPUT_PATH.parent.mkdir(parents=True, exist_ok=True)
    V2_OUTPUT_PATH.parent.mkdir(parents=True, exist_ok=True)
    REPORT_OUTPUT_PATH.parent.mkdir(parents=True, exist_ok=True)

    serialized = json.dumps(payload, indent=2, ensure_ascii=False) + "\n"
    SEED_OUTPUT_PATH.write_text(serialized, encoding="utf-8")
    V2_OUTPUT_PATH.write_text(serialized, encoding="utf-8")

    # Sanity check legacy test IDs used by instrumented/unit tests
    final_ids = {entry.id for entry in merged_entries}
    required_legacy_ids = ("qa-mux-bbb", "jogja-1", "jogja-2", "jogja-6", "jogja-14", "jogja-16", "jogja-17")
    missing_legacy = [cid for cid in required_legacy_ids if cid not in final_ids]
    if missing_legacy:
        toll_diagnostics.append(f"PERINGATAN: Seed ID lama tidak ada di katalog final: {', '.join(missing_legacy)}")
    else:
        toll_diagnostics.append("Seluruh seed ID pengujian Phase 1-6 (qa-mux-bbb & jogja-*) terjaga lengkap.")

    print("[4/4] Writing audit report...", flush=True)
    report_md = build_harvest_report(
        live_entries=merged_entries,
        municipal_stats=[*muni_stats.values(), qa_stats],
        toll_stats=list(toll_stats.values()),
        unavailable_logs=unavailable_logs,
        diagnostics=toll_diagnostics,
        seed_path=str(SEED_OUTPUT_PATH.relative_to(REPO_ROOT)),
        v2_path=str(V2_OUTPUT_PATH.relative_to(REPO_ROOT)),
        merge_stats=merge_stats,
    )
    REPORT_OUTPUT_PATH.write_text(report_md, encoding="utf-8")
    print(f"Done! Seed: {SEED_OUTPUT_PATH} | Report: {REPORT_OUTPUT_PATH}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
