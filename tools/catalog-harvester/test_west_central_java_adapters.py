"""Offline tests for the West/Central Java public CCTV adapters."""

from __future__ import annotations

import json
import sys
import unittest
from pathlib import Path
from unittest.mock import Mock, patch

sys.path.insert(0, str(Path(__file__).resolve().parent))

from models import CatalogEntry, PortalStats  # noqa: E402
from sources_west_central_java_adapters import (  # noqa: E402
    collect_west_central_java_adapters,
    harvest_cirebon_matahatiku,
    harvest_semarang_pantausemar,
)


class WestCentralJavaAdaptersTest(unittest.TestCase):
    def test_semarang_parses_valid_active_hls_and_rejects_bad_coordinates_or_urls(self) -> None:
        payload = [
            {
                "cctv_id": 414,
                "owner_name": "Dishub Semarang",
                "lat": "-6.9874484",
                "lng": "110.417212",
                "links": [
                    {"name": "Simpang A", "url": "http://livepantau.semarangkota.go.id/bad/index.m3u8", "status": 1, "is_preview": 1},
                    {"name": "Simpang A", "url": "https:\\/\\/livepantau.semarangkota.go.id\\/good\\/index.m3u8", "status": 1, "is_preview": 1},
                    {"name": "Simpang A", "url": "https://livepantau.semarangkota.go.id/private/index.m3u8?token=secret", "status": 1, "is_preview": 1},
                ],
            },
            {"cctv_id": 415, "lat": None, "lng": "110.42", "links": [{"url": "https://livepantau.semarangkota.go.id/no-coord/index.m3u8"}]},
            {"cctv_id": 416, "lat": "-6.0", "lng": "110.42", "links": [{"url": "https://livepantau.semarangkota.go.id/outside/index.m3u8"}]},
            {"cctv_id": 417, "lat": "-6.99", "lng": "110.42", "links": [{"url": "https://other.example/live.m3u8"}]},
            {"cctv_id": 418, "lat": "-6.99", "lng": "110.42", "links": [{"url": "https://livepantau.semarangkota.go.id/offline/index.m3u8", "status": 0}]},
        ]
        html = "<html><script>var cctvs = " + json.dumps(payload) + ";</script></html>"
        entries, stats = harvest_semarang_pantausemar(fetch_text_fn=lambda _: (200, html, None))

        self.assertEqual(stats.fetch_status, "OK")
        self.assertEqual(stats.discovered_count, 1)
        self.assertEqual(len(entries), 1)
        self.assertEqual(entries[0].name, "Simpang A")
        self.assertEqual(entries[0].stream_url, "https://livepantau.semarangkota.go.id/good/index.m3u8")
        self.assertEqual((entries[0].latitude, entries[0].longitude), (-6.9874484, 110.417212))
        self.assertFalse(entries[0].coords_estimated)

    def test_cirebon_filters_offline_invalid_coordinates_and_duplicate_slugs(self) -> None:
        payload = [
            {"slug": "satpol-pp", "name": "Satpol PP", "lat": "-6.73469", "lon": "108.560789", "online": True},
            {"slug": "satpol-pp", "name": "Duplicate", "lat": "-6.73469", "lon": "108.560789", "online": True},
            {"slug": "offline", "name": "Offline", "lat": "-6.73", "lon": "108.55", "online": False},
            {"slug": "bad-coord", "name": "Bad coordinate", "lat": "0", "lon": "108.55", "online": True},
            {"slug": "outside", "name": "Outside Cirebon", "lat": "-6.73", "lon": "107.9", "online": True},
            {"slug": "bad/slug", "name": "Unsafe slug", "lat": "-6.73", "lon": "108.55", "online": True},
        ]
        entries, stats = harvest_cirebon_matahatiku(fetch_json_fn=lambda _: (200, payload, None))

        self.assertEqual(stats.fetch_status, "OK")
        self.assertEqual(len(entries), 1)
        self.assertEqual(entries[0].id, "crb-satpol-pp")
        self.assertEqual(entries[0].stream_url, "https://cctv.cirebonkota.go.id/hls/satpol-pp/index.m3u8")
        self.assertEqual(entries[0].city, "Cirebon")
        self.assertFalse(entries[0].coords_estimated)

    def test_collector_deduplicates_streams_and_java_hook_registers_it(self) -> None:
        semarang = [{"cctv_id": 1, "name": "Semarang", "lat": -6.99, "lng": 110.42,
                     "links": [{"url": "https://livepantau.semarangkota.go.id/shared/index.m3u8", "status": 1, "is_preview": 1}]}]
        cirebon = [{"slug": "cirebon", "name": "Cirebon", "lat": -6.73, "lon": 108.55, "online": True}]
        html = "<script>var cctvs = " + json.dumps(semarang) + ";</script>"
        entries, stats = collect_west_central_java_adapters(
            fetch_text_fn=lambda _: (200, html, None), fetch_json_fn=lambda _: (200, cirebon, None)
        )
        self.assertEqual(len(entries), 2)
        self.assertEqual(len({entry.id for entry in entries}), 2)
        self.assertEqual(len({entry.stream_url for entry in entries}), 2)
        self.assertEqual(set(stats), {"Pantau Semar (Kota Semarang)", "CCTV Kota Cirebon"})

        import sources_java_adapters as java_adapters

        def empty_adapter() -> tuple[list[CatalogEntry], PortalStats]:
            return [], PortalStats("test", "https://example.go.id", "Jawa Tengah", "STREET", "OK")

        west_central_hook = Mock(return_value=(entries, stats))
        with (
            patch.object(java_adapters, "harvest_kebumen", empty_adapter),
            patch.object(java_adapters, "harvest_pekalongan_kota", empty_adapter),
            patch.object(java_adapters, "collect_east_java_adapters", lambda: ([], {})),
            patch.object(java_adapters, "collect_west_central_java_adapters", west_central_hook),
        ):
            registered, registered_stats = java_adapters.collect_dedicated_java_adapters()
        self.assertEqual(registered, entries)
        west_central_hook.assert_called_once_with()
        for portal_name, expected_stats in stats.items():
            with self.subTest(portal=portal_name):
                self.assertEqual(registered_stats[portal_name], expected_stats)


if __name__ == "__main__":
    unittest.main()
