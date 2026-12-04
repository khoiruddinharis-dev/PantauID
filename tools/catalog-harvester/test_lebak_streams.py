"""Offline tests for physical-camera selection and preserve-merge cleanup in Lebak."""

from __future__ import annotations

import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

from lebak_streams import prefer_one_lebak_stream_per_camera, retain_baseline_ids_for_live_lebak
from models import CatalogEntry
from preserve_merge import merge_catalog_with_baseline
from sources_municipal_lebak import parse_lebak_camera_payload


def _entry(camera: str, variant: str, *, cam_id: str | None = None) -> CatalogEntry:
    return CatalogEntry(
        id=cam_id or f"{camera}-{variant}",
        name=f"Camera {camera}",
        city="Lebak",
        province="Banten",
        category="STREET",
        toll_road_name=None,
        km_marker=None,
        search_aliases=f"camera {camera} lebak banten",
        source_portal="CCTV Kab. Lebak",
        protocol="HLS",
        stream_url=f"https://cctv.lebakkab.go.id/hls/{camera}/{variant}/index.m3u8",
        snapshot_url=None,
        latitude=-6.5644,
        longitude=106.2522,
        referer_header="https://cctv.lebakkab.go.id/api/public/cameras",
    )


class LebakStreamTest(unittest.TestCase):
    def test_parser_prefers_main_and_falls_back_to_valid_sub(self) -> None:
        payload = {
            "data": [
                {
                    "code": "CAM-001",
                    "name": "Simpang A",
                    "lat": -6.56,
                    "lng": 106.25,
                    "mainStreamUrl": "https://cctv.lebakkab.go.id/hls/CAM-001/main/index.m3u8",
                    "subStreamUrl": "https://cctv.lebakkab.go.id/hls/CAM-001/sub/index.m3u8",
                },
                {
                    "code": "CAM-002",
                    "name": "Simpang B",
                    "lat": -6.57,
                    "lng": 106.26,
                    "mainStreamUrl": "http://cctv.lebakkab.go.id/hls/CAM-002/main/index.m3u8",
                    "subStreamUrl": "https://cctv.lebakkab.go.id/hls/CAM-002/sub/index.m3u8",
                },
                {
                    "code": "CAM-003",
                    "name": "Simpang C",
                    "lat": -6.58,
                    "lng": 106.27,
                    "mainStreamUrl": "",
                    "subStreamUrl": "https://cctv.lebakkab.go.id/hls/CAM-003/sub/index.m3u8",
                },
            ]
        }

        entries = parse_lebak_camera_payload(payload)
        by_id = {entry.id: entry for entry in entries}

        self.assertEqual(3, len(entries))
        self.assertTrue(by_id["lebak-cam-001"].stream_url.endswith("/CAM-001/main/index.m3u8"))
        self.assertTrue(by_id["lebak-cam-002"].stream_url.endswith("/CAM-002/sub/index.m3u8"))
        self.assertTrue(by_id["lebak-cam-003"].stream_url.endswith("/CAM-003/sub/index.m3u8"))
        self.assertEqual(-6.56, by_id["lebak-cam-001"].latitude)

    def test_preserve_cleanup_keeps_one_stream_per_camera_and_all_other_entries(self) -> None:
        unrelated = CatalogEntry(
            id="other-camera",
            name="Other City Camera",
            city="Serang",
            province="Banten",
            category="STREET",
            toll_road_name=None,
            km_marker=None,
            search_aliases="other city camera",
            source_portal="Other Portal",
            protocol="HLS",
            stream_url="https://other.go.id/live.m3u8",
            snapshot_url=None,
            latitude=-6.1,
            longitude=106.1,
            referer_header=None,
        )
        baseline = [_entry("CAM-001", "sub"), _entry("CAM-001", "main"), _entry("CAM-002", "sub"), unrelated]
        canonical = prefer_one_lebak_stream_per_camera(baseline)
        fallback_live = parse_lebak_camera_payload(
            {
                "data": [
                    {
                        "code": "CAM-001",
                        "name": "Camera CAM-001",
                        "lat": -6.5644,
                        "lng": 106.2522,
                        "mainStreamUrl": "http://invalid.example/main.m3u8",
                        "subStreamUrl": "https://cctv.lebakkab.go.id/hls/CAM-001/sub/index.m3u8",
                    }
                ]
            }
        )
        reconciled = retain_baseline_ids_for_live_lebak(fallback_live, canonical)

        merged, stats = merge_catalog_with_baseline(canonical, reconciled, preserve_existing=True)
        lebak = [entry for entry in merged if entry.city == "Lebak"]

        self.assertEqual(2, len(lebak))
        self.assertTrue(any(entry.stream_url.endswith("/CAM-001/sub/index.m3u8") for entry in lebak))
        self.assertTrue(any(entry.stream_url.endswith("/CAM-002/sub/index.m3u8") for entry in lebak))
        self.assertEqual(1, sum(entry.id == "other-camera" for entry in merged))
        self.assertEqual(3, stats.final_count)


if __name__ == "__main__":
    unittest.main()
