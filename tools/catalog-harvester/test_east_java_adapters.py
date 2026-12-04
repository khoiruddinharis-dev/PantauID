"""Offline unit tests for East Java adapters (Kota Malang & Kab. Gresik)."""

from __future__ import annotations

import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

from sources_east_java_adapters import (  # noqa: E402
    harvest_gresik,
    harvest_malang_kota,
    is_east_java_coord,
)


class EastJavaAdaptersTest(unittest.TestCase):
    def test_is_east_java_coord_accepts_mainland_and_bawean(self) -> None:
        self.assertTrue(is_east_java_coord(-7.9666, 112.6326))  # Malang
        self.assertTrue(is_east_java_coord(-7.1566, 112.6555))  # Gresik mainland
        self.assertTrue(is_east_java_coord(-5.7800, 112.6600))  # Pulau Bawean
        self.assertFalse(is_east_java_coord(-6.2000, 106.8200))  # Jakarta (west of East Java)
        self.assertFalse(is_east_java_coord(0.0, 0.0))

    def test_harvest_malang_kota_parses_active_list_data_and_fallbacks(self) -> None:
        payload = {
            "msg_main": {"status": True, "msg": "get data success"},
            "msg_detail": {
                "list_data": [
                    {
                        "id": "dc90c792",
                        "name": "Jl. Borobudur Arah Barat",
                        "stream_id": "307023650278212238808482",
                        "latitude": "-7.941695",
                        "longitude": "112.642035",
                        "status": "1",
                        "nama_kecamatan": "Blimbing",
                    },
                    {
                        "id": "off-1",
                        "name": "Kamera Mati",
                        "stream_id": "999999",
                        "latitude": "-7.95",
                        "longitude": "112.64",
                        "status": "0",
                    },
                    {
                        "id": "nogps-2",
                        "name": "Simpang Tanpa GPS",
                        "stream_id": "111222333",
                        "latitude": "0",
                        "longitude": "0",
                        "status": "1",
                    },
                ]
            },
        }

        entries, stats = harvest_malang_kota(fetch_fn=lambda: (200, payload, None))
        self.assertEqual(stats.fetch_status, "OK")
        self.assertEqual(stats.discovered_count, 2)
        self.assertEqual(len(entries), 2)
        self.assertEqual(entries[0].city, "Malang")
        self.assertEqual(entries[0].province, "Jawa Timur")
        self.assertEqual(entries[0].category, "STREET")
        self.assertEqual(
            entries[0].stream_url,
            "https://cctv.malangkota.go.id/cctv-stream/streams/307023650278212238808482.m3u8",
        )
        self.assertFalse(entries[0].coords_estimated)
        self.assertTrue(entries[1].coords_estimated)

    def test_harvest_gresik_paginates_supports_bawean_and_rejects_insecure_urls(self) -> None:
        pages = {
            "page=1": {
                "total": 3,
                "page": 1,
                "page_size": 100,
                "items": [
                    {
                        "id": "bawean-1",
                        "name": "BANDARA BAWEAN 1",
                        "status": "online",
                        "thumbnail": "/uploads/thumbnails/bawean-1.jpg",
                        "hls_url": "/hls/bandara-bawean-1/index.m3u8",
                        "latitude": -5.78,
                        "longitude": 112.66,
                        "location_name": "BANDARA UDARA",
                    },
                    {
                        "id": "bad-rtsp",
                        "name": "Kamera RTSP",
                        "status": "online",
                        "hls_url": "rtsp://10.0.0.1/stream",
                        "latitude": -7.15,
                        "longitude": 112.65,
                    },
                    {
                        "id": "offline-1",
                        "name": "Kamera Offline",
                        "status": "offline",
                        "hls_url": "/hls/off/index.m3u8",
                        "latitude": -7.15,
                        "longitude": 112.65,
                    },
                ],
            },
            "page=2": {
                "total": 3,
                "page": 2,
                "page_size": 100,
                "items": [
                    {
                        "id": "gresik-kota",
                        "name": "Simpang Petro",
                        "status": "online",
                        "thumbnail": "http://insecure.local/thumb.jpg",
                        "hls_url": "/hls/petro/index.m3u8",
                        "latitude": -7.1566,
                        "longitude": 112.6350,
                    }
                ],
            },
        }

        def fake_fetch(url: str, referer: str) -> tuple[int | None, dict[str, object], str | None]:
            if "page=1" in url:
                return 200, pages["page=1"], None
            if "page=2" in url:
                return 200, pages["page=2"], None
            return 200, {"total": 3, "items": []}, None

        # Simulate page_size=2 total=3 by returning 2 valid+filtered items on page 1 -> actually total=3 triggers page=2 only if len(all_items) < total;
        # page=1 has 3 items in raw batch so let's set total=4 to force multi-page fetch in test.
        pages["page=1"]["total"] = 4
        pages["page=2"]["total"] = 4

        entries, stats = harvest_gresik(fetch_json_fn=fake_fetch)
        self.assertEqual(stats.fetch_status, "OK")
        self.assertEqual(len(entries), 2)
        self.assertEqual(entries[0].city, "Gresik")
        self.assertEqual(entries[0].province, "Jawa Timur")
        self.assertEqual(entries[0].stream_url, "https://cctvkanjeng.gresikkab.go.id/hls/bandara-bawean-1/index.m3u8")
        self.assertEqual(entries[0].snapshot_url, "https://cctvkanjeng.gresikkab.go.id/uploads/thumbnails/bawean-1.jpg")
        self.assertFalse(entries[0].coords_estimated)
        self.assertAlmostEqual(entries[0].latitude, -5.78, places=2)
        self.assertIsNone(entries[1].snapshot_url)


if __name__ == "__main__":
    unittest.main()
