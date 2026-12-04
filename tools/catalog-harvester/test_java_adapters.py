"""Offline unit tests for dedicated Java municipal adapters (Kebumen & Kota Pekalongan)."""

from __future__ import annotations

import json
import sys
import unittest
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parent))

import sources_municipal  # noqa: E402
from models import PortalStats  # noqa: E402
from sources_java_adapters import harvest_kebumen, harvest_pekalongan_kota  # noqa: E402


class JavaAdaptersTest(unittest.TestCase):
    def test_harvest_kebumen_parses_active_entries_and_skips_inactive(self) -> None:
        sample_payload = [
            {
                "id": "2",
                "nama": "Jl. Soetta",
                "lat": "-7.670680550168708",
                "long": "109.66064417508508",
                "cctv_links": "assets/video/pasar_timur/stream.m3u8",
                "active": "1",
            },
            {
                "id": "99",
                "nama": "Kamera Nonaktif",
                "lat": "-7.6700",
                "long": "109.6600",
                "cctv_links": "assets/video/offline/stream.m3u8",
                "active": "0",
            },
            {
                "id": "100",
                "nama": "Kamera Tanpa GPS",
                "lat": "0",
                "long": "0",
                "cctv_links": "assets/video/alun_alun/stream.m3u8",
                "active": "1",
            },
        ]

        def fake_fetch(url: str, referer: str) -> tuple[int | None, list[dict[str, str]], str | None]:
            return 200, sample_payload, None

        entries, stats = harvest_kebumen(fetch_json_fn=fake_fetch)
        self.assertEqual(stats.fetch_status, "OK")
        self.assertEqual(stats.discovered_count, 2)
        self.assertEqual(len(entries), 2)
        self.assertEqual(entries[0].id, "kebumen-2")
        self.assertEqual(entries[0].city, "Kebumen")
        self.assertEqual(entries[0].province, "Jawa Tengah")
        self.assertEqual(
            entries[0].stream_url,
            "https://cctv.kebumenkab.go.id/assets/video/pasar_timur/stream.m3u8",
        )
        self.assertFalse(entries[0].coords_estimated)
        self.assertTrue(entries[1].coords_estimated)

    def test_harvest_pekalongan_kota_strips_rtsp_credentials_and_filters_private(self) -> None:
        sample_config = {
            "server": {"http_port": ":8891"},
            "streams": {
                "089e9315-6dd5-4d33-a8eb-cd9b164cff32": {
                    "category": "atcs",
                    "channels": {
                        "0": {
                            "latitude": "-6.8897",
                            "longitude": "109.6780",
                            "name": "ATCS Simpang Dr. Cipto PTZ",
                            "on_demand": 1,
                            "public": 1,
                            "url": "rtsp://admin:secretpass123@10.28.110.54:554/Streaming/Channels/101",
                        },
                        "1": {
                            "latitude": "-6.8900",
                            "longitude": "109.6790",
                            "name": "Internal Ruangan Server",
                            "on_demand": 1,
                            "public": 0,
                            "url": "rtsp://admin:secretpass123@10.28.110.55:554/Streaming/Channels/101",
                        },
                    },
                }
            },
        }

        def fake_fetch(url: str, referer: str) -> tuple[int | None, dict[str, object], str | None]:
            return 200, sample_config, None

        entries, stats = harvest_pekalongan_kota(fetch_json_fn=fake_fetch)
        self.assertEqual(stats.fetch_status, "OK")
        self.assertEqual(stats.discovered_count, 1)
        self.assertEqual(len(entries), 1)

        entry = entries[0]
        self.assertEqual(entry.city, "Pekalongan")
        self.assertEqual(entry.province, "Jawa Tengah")
        self.assertEqual(
            entry.stream_url,
            "https://cctv.pekalongankota.go.id/stream/089e9315-6dd5-4d33-a8eb-cd9b164cff32/channel/0/hls/live/index.m3u8",
        )
        serialized = json.dumps(entry.to_dict())
        self.assertNotIn("rtsp://", serialized.lower())
        self.assertNotIn("secretpass123", serialized)
        self.assertNotIn("10.28.110.54", serialized)

    def test_collect_all_municipal_candidates_integrates_dedicated_adapters_offline(self) -> None:
        kebumen_entries, kebumen_stat = harvest_kebumen(
            fetch_json_fn=lambda u, r: (
                200,
                [{"id": "2", "nama": "Jl. Soetta", "lat": "-7.6706", "long": "109.6606", "cctv_links": "assets/video/a/stream.m3u8", "active": "1"}],
                None,
            )
        )
        legacy_fn_names = [
            "harvest_yogyakarta", "harvest_bandung", "harvest_magelang", "harvest_tasikmalaya",
            "harvest_depok", "harvest_bekasi",
            "harvest_kab_tangerang", "harvest_kota_serang", "harvest_kota_bogor", "harvest_garut",
            "harvest_indramayu", "harvest_banyumas", "harvest_salatiga", "harvest_pekalongan_kab",
            "harvest_pemalang", "harvest_solo", "harvest_kendal",
        ]
        patchers = [
            patch.object(
                sources_municipal,
                fn_name,
                return_value=([], PortalStats(fn_name, "https://example.go.id/", "Java", "STREET", "OK")),
            )
            for fn_name in legacy_fn_names
        ]
        patchers.append(
            patch.object(
                sources_municipal,
                "collect_dedicated_java_adapters",
                return_value=(kebumen_entries, {kebumen_stat.portal_name: kebumen_stat}),
            )
        )
        patchers.append(patch.object(sources_municipal, "discover_java_public_cctv", return_value=([], [])))
        patchers.append(
            patch.object(
                sources_municipal,
                "harvest_lebak",
                return_value=([], PortalStats("CCTV Kab. Lebak", "https://cctv.lebakkab.go.id/api/public/cameras", "Banten", "STREET", "OK")),
            )
        )
        patchers.append(patch.object(sources_municipal, "collect_unavailable_portal_logs", return_value=[]))

        for p in patchers:
            p.start()
        try:
            entries, stats_map, _ = sources_municipal.collect_all_municipal_candidates()
        finally:
            for p in patchers:
                p.stop()

        self.assertEqual(len(entries), 1)
        self.assertEqual(entries[0].id, "kebumen-2")
        self.assertIn("CCTV Kab. Kebumen", stats_map)
        self.assertNotIn("harvest_semarang", vars(sources_municipal))
        self.assertNotIn("harvest_cirebon", vars(sources_municipal))


if __name__ == "__main__":
    unittest.main()
