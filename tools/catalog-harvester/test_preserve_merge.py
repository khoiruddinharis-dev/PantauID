"""Unit tests for baseline-preserving catalog merge & anti-geo-block protections."""

from __future__ import annotations

import json
import sys
import tempfile
import unittest
from pathlib import Path

HARVESTER_DIR = Path(__file__).resolve().parent
if str(HARVESTER_DIR) not in sys.path:
    sys.path.insert(0, str(HARVESTER_DIR))

from harvest import parse_args
from models import CatalogEntry
from preserve_merge import load_baseline_catalog, merge_catalog_with_baseline


def _entry(
    cid: str,
    name: str,
    city: str,
    url: str,
    *,
    category: str = "STREET",
    toll_road_name: str | None = None,
    portal: str = "Portal Daerah",
    lat: float = -6.20,
    lon: float = 106.82,
    estimated: bool = False,
) -> CatalogEntry:
    return CatalogEntry(
        id=cid,
        name=name,
        city=city,
        province="Jawa Barat",
        category=category,
        toll_road_name=toll_road_name,
        km_marker=("KM 10" if toll_road_name else None),
        search_aliases=f"{name.lower()} {city.lower()}",
        source_portal=portal,
        protocol="HLS",
        stream_url=url,
        snapshot_url=None,
        latitude=lat,
        longitude=lon,
        referer_header=None,
        coords_estimated=estimated,
    )


class PreserveMergeTest(unittest.TestCase):
    def test_geo_blocked_portal_cameras_are_preserved_when_live_run_yields_zero(self) -> None:
        baseline = [
            _entry("tol-1", "KM 10 Jakarta Cikampek", "Bekasi", "https://tol.example.id/1.m3u8", category="TOLL", toll_road_name="Tol Jakarta–Cikampek", portal="BPJT"),
            _entry("tol-2", "KM 12 Jakarta Cikampek", "Bekasi", "https://tol.example.id/2.m3u8", category="TOLL", toll_road_name="Tol Jakarta–Cikampek", portal="BPJT"),
            _entry("jogja-1", "Malioboro", "Yogyakarta", "https://jogja.example.id/1.m3u8", portal="Jogja"),
        ]
        # Simulated US runner: BPJT blocked (0 live), only jogja-1 verified + 1 new camera found
        live_run = [
            _entry("jogja-1", "Malioboro", "Yogyakarta", "https://jogja.example.id/1.m3u8", portal="Jogja"),
            _entry("garut-1", "Bundaran Tarogong", "Garut", "https://garut.example.id/1.m3u8", portal="Garut"),
        ]

        merged, stats = merge_catalog_with_baseline(baseline, live_run, preserve_existing=True)

        self.assertEqual(3, stats.baseline_count)
        self.assertEqual(2, stats.live_verified_count)
        self.assertEqual(2, stats.preserved_baseline_count)
        self.assertEqual(1, stats.newly_added_count)
        self.assertEqual(0, stats.urls_updated_count)
        self.assertEqual(0, stats.pruned_count)
        self.assertEqual(4, stats.final_count)
        merged_ids = {c.id for c in merged}
        self.assertEqual({"jogja-1", "garut-1", "tol-1", "tol-2"}, merged_ids)

    def test_existing_camera_updates_changed_url_and_deduplicates_new_urls(self) -> None:
        baseline = [
            _entry("bdg-1", "Alun Alun", "Bandung", "https://bdg.example.id/old.m3u8", lat=-6.9218, lon=107.6071),
            _entry("smg-1", "Simpang Lima", "Semarang", "https://smg.example.id/v1.m3u8"),
        ]
        live_run = [
            # Same ID, new URL; estimated fallback coords should keep baseline's real GPS
            _entry("bdg-1", "Alun Alun", "Bandung", "https://bdg.example.id/new.m3u8", lat=-6.9000, lon=107.6000, estimated=True),
            # Different ID, normalized name + city match -> keeps smg-1 ID and updates URL
            _entry("smg-new-slug", "  Simpang   Lima ", "SEMARANG", "https://smg.example.id/v2.m3u8"),
            # Duplicate live stream URL should be deduplicated
            _entry("smg-dup", "Duplikat", "Semarang", "https://smg.example.id/v2.m3u8"),
            # Brand new camera
            _entry("bgr-new", "Tugu Kujang", "Kota Bogor", "https://bogor.example.id/kujang.m3u8"),
        ]

        merged, stats = merge_catalog_with_baseline(baseline, live_run, preserve_existing=True)

        self.assertEqual(2, stats.urls_updated_count)
        self.assertEqual(1, stats.newly_added_count)
        self.assertEqual(0, stats.preserved_baseline_count)
        self.assertEqual(3, stats.final_count)

        by_id = {c.id: c for c in merged}
        self.assertEqual("https://bdg.example.id/new.m3u8", by_id["bdg-1"].stream_url)
        self.assertAlmostEqual(-6.9218, by_id["bdg-1"].latitude, places=4)
        self.assertIn("smg-1", by_id)
        self.assertNotIn("smg-new-slug", by_id)
        self.assertNotIn("smg-dup", by_id)
        self.assertEqual("https://smg.example.id/v2.m3u8", by_id["smg-1"].stream_url)
        self.assertIn("bgr-new", by_id)

    def test_duplicate_fallback_names_with_distinct_ids_do_not_collide(self) -> None:
        baseline = [
            _entry("bogor-a", "Recent Posts", "Kota Bogor", "https://bsw.bogor.id/a.m3u8"),
            _entry("bogor-b", "Recent Posts", "Kota Bogor", "https://bsw.bogor.id/b.m3u8"),
        ]
        # Live run detects one with new ID + same URL, and leaves bogor-b unreachable
        live_run = [
            _entry("bogor-a-v2", "Recent Posts", "Kota Bogor", "https://bsw.bogor.id/a.m3u8"),
        ]

        merged, stats = merge_catalog_with_baseline(baseline, live_run, preserve_existing=True)

        self.assertEqual(2, stats.final_count)
        self.assertEqual(1, stats.preserved_baseline_count)
        self.assertEqual({"https://bsw.bogor.id/a.m3u8", "https://bsw.bogor.id/b.m3u8"}, {c.stream_url for c in merged})

    def test_prune_dead_drops_unmatched_and_cli_flags_default_preserve(self) -> None:
        default_args = parse_args([])
        explicit_preserve = parse_args(["--preserve-existing"])
        prune_args = parse_args(["--prune-dead"])
        self.assertFalse(default_args.prune_dead)
        self.assertTrue(explicit_preserve.preserve_existing)
        self.assertTrue(prune_args.prune_dead)

        baseline = [
            _entry("cam-alive", "Hidup", "Bandung", "https://bdg.id/1.m3u8"),
            _entry("cam-dead", "Mati", "Bandung", "https://bdg.id/dead.m3u8"),
        ]
        live_run = [_entry("cam-alive", "Hidup", "Bandung", "https://bdg.id/1.m3u8")]

        merged, stats = merge_catalog_with_baseline(baseline, live_run, preserve_existing=False)
        self.assertEqual(1, stats.final_count)
        self.assertEqual(1, stats.pruned_count)
        self.assertEqual(["cam-alive"], [c.id for c in merged])

    def test_load_baseline_catalog_reads_list_json(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "catalog.json"
            sample = [_entry("cam-1", "Simpang 1", "Jakarta", "https://jkt.id/1.m3u8").to_dict()]
            path.write_text(json.dumps(sample), encoding="utf-8")
            loaded = load_baseline_catalog(path)
            self.assertEqual(1, len(loaded))
            self.assertEqual("cam-1", loaded[0].id)


if __name__ == "__main__":
    unittest.main()
