"""Unit tests for Java-wide public CCTV auto-discovery and municipal hook."""

from __future__ import annotations

import json
import os
import sys
import unittest
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parent))

import sources_municipal  # noqa: E402
from auto_discovery import (  # noqa: E402
    deduplicate_candidates,
    discover_java_public_cctv,
    discover_same_origin_endpoints,
    extract_stream_candidates_from_text,
)
from java_regions import JAVA_PORTAL_SEEDS, is_java_coord  # noqa: E402
from models import CatalogEntry, PortalStats, build_search_aliases  # noqa: E402


class AutoDiscoveryTest(unittest.TestCase):
    def test_extracts_hls_snapshot_and_mjpeg_from_json_and_geojson(self) -> None:
        geojson_payload = json.dumps(
            {
                "type": "FeatureCollection",
                "features": [
                    {
                        "type": "Feature",
                        "geometry": {"type": "Point", "coordinates": [112.7521, -7.2575]},
                        "properties": {
                            "name": "Simpang Tunjungan",
                            "streamUrl": "https://sits.surabaya.go.id/hls/tunjungan/index.m3u8",
                        },
                    },
                    {
                        "type": "Feature",
                        "geometry": {"type": "Point", "coordinates": [112.6326, -7.9666]},
                        "properties": {
                            "nama": "Alun-Alun Malang",
                            "snapshot": "/capture/cctv/alun-alun.jpg",
                        },
                    },
                    {
                        "type": "Feature",
                        "geometry": {"type": "Point", "coordinates": [106.8272, -6.1754]},
                        "properties": {
                            "title": "Bundaran HI MJPEG",
                            "stream": "https://jakcctv.jakarta.go.id/live/hi.mjpg",
                        },
                    },
                ],
            }
        )
        entries = extract_stream_candidates_from_text(
            text=geojson_payload,
            base_url="https://sits.surabaya.go.id/map",
            source_portal="Test Portal",
            city="Surabaya",
            province="Jawa Timur",
            fallback_center=(-7.257472, 112.752090),
        )
        self.assertEqual(len(entries), 3)
        by_proto = {e.protocol: e for e in entries}
        self.assertIn("HLS", by_proto)
        self.assertIn("SNAPSHOT", by_proto)
        self.assertIn("MJPEG", by_proto)
        self.assertEqual(by_proto["SNAPSHOT"].stream_url, "https://sits.surabaya.go.id/capture/cctv/alun-alun.jpg")
        self.assertFalse(by_proto["HLS"].coords_estimated)
        self.assertAlmostEqual(by_proto["HLS"].latitude, -7.2575, places=4)

    def test_rejects_cleartext_http_and_static_web_images(self) -> None:
        html_payload = """
        <html><body>
          <img src="https://cctv.malangkota.go.id/assets/logo.jpg" alt="Logo Pemkot" />
          <img src="https://cctv.malangkota.go.id/wp-content/banner.jpeg" alt="Banner" />
          <video src="http://cctv.malangkota.go.id/insecure/cam1.m3u8"></video>
          <div data-name="Simpang Kayutangan" data-lat="-7.9771" data-lon="112.6340">
            <source src="https://cctv.malangkota.go.id/hls/kayutangan.m3u8" />
          </div>
        </body></html>
        """
        entries = extract_stream_candidates_from_text(
            text=html_payload,
            base_url="https://cctv.malangkota.go.id/",
            source_portal="ATCS / CCTV Kota Malang",
            city="Malang",
            province="Jawa Timur",
            fallback_center=(-7.966620, 112.632632),
        )
        self.assertEqual(len(entries), 1)
        self.assertEqual(entries[0].stream_url, "https://cctv.malangkota.go.id/hls/kayutangan.m3u8")
        self.assertEqual(entries[0].protocol, "HLS")

    def test_discover_same_origin_endpoints_blocks_external_hosts(self) -> None:
        html_text = """
        <script>
          const apiLocal = "/api/v1/cameras.json";
          const geoLocal = "https://sits.surabaya.go.id/data/cctv.geojson";
          const external = "https://evil-tracker.example.com/api/cameras.json";
          const cleartext = "http://sits.surabaya.go.id/api/old.json";
          const styleAsset = "/assets/main.css";
        </script>
        """
        endpoints = discover_same_origin_endpoints(html_text, "https://sits.surabaya.go.id/")
        self.assertEqual(
            endpoints,
            [
                "https://sits.surabaya.go.id/api/v1/cameras.json",
                "https://sits.surabaya.go.id/data/cctv.geojson",
            ],
        )

    def test_deduplicate_candidates_url_and_spatial_haversine_prefers_non_estimated(self) -> None:
        estimated_entry = CatalogEntry(
            id="sby-1",
            name="Simpang Darmo",
            city="Surabaya",
            province="Jawa Timur",
            category="STREET",
            toll_road_name=None,
            km_marker=None,
            search_aliases=build_search_aliases("surabaya", "simpang darmo"),
            source_portal="SITS",
            protocol="HLS",
            stream_url="https://sits.surabaya.go.id/hls/darmo-a.m3u8",
            snapshot_url=None,
            latitude=-7.289000,
            longitude=112.734000,
            referer_header="https://sits.surabaya.go.id/",
            coords_estimated=True,
        )
        exact_entry = CatalogEntry(
            id="sby-2",
            name="Simpang Darmo",
            city="Surabaya",
            province="Jawa Timur",
            category="STREET",
            toll_road_name=None,
            km_marker=None,
            search_aliases=build_search_aliases("surabaya", "simpang darmo"),
            source_portal="SITS",
            protocol="HLS",
            stream_url="https://sits.surabaya.go.id/hls/darmo-b.m3u8",
            snapshot_url=None,
            latitude=-7.289050,  # ~5.5 meters away
            longitude=112.734020,
            referer_header="https://sits.surabaya.go.id/",
            coords_estimated=False,
        )
        dup_url_entry = CatalogEntry(
            id="sby-3",
            name="Simpang Darmo Mirror",
            city="Surabaya",
            province="Jawa Timur",
            category="STREET",
            toll_road_name=None,
            km_marker=None,
            search_aliases=build_search_aliases("surabaya", "simpang darmo"),
            source_portal="SITS",
            protocol="HLS",
            stream_url="HTTPS://sits.surabaya.go.id/hls/darmo-b.m3u8",
            snapshot_url=None,
            latitude=-7.300000,
            longitude=112.740000,
            referer_header="https://sits.surabaya.go.id/",
            coords_estimated=False,
        )

        deduped = deduplicate_candidates([estimated_entry, exact_entry, dup_url_entry], min_distance_meters=25.0)
        self.assertEqual(len(deduped), 1)
        self.assertEqual(deduped[0].id, "sby-2")
        self.assertFalse(deduped[0].coords_estimated)

    def test_discover_java_public_cctv_end_to_end_one_hop_and_env_guard(self) -> None:
        def fake_fetcher(url: str, referer: str | None) -> tuple[int | None, str]:
            if url == "https://sits.surabaya.go.id/":
                return 200, "<!doctype html><html><script>fetch('/api/cameras.json')</script></html>"
            if url == "https://sits.surabaya.go.id/api/cameras.json":
                return 200, json.dumps(
                    [
                        {
                            "name": "Simpang Gubeng",
                            "lat": -7.2655,
                            "lon": 112.7501,
                            "streamUrl": "https://sits.surabaya.go.id/hls/gubeng.m3u8",
                        }
                    ]
                )
            if url == "https://cctv.malangkota.go.id/":
                return 403, "Forbidden"
            return None, "DNS_ERROR"

        entries, stats = discover_java_public_cctv(fetch_fn=fake_fetcher, max_workers=4)
        self.assertEqual(len(entries), 1)
        self.assertEqual(entries[0].city, "Surabaya")
        self.assertEqual(entries[0].stream_url, "https://sits.surabaya.go.id/hls/gubeng.m3u8")
        self.assertEqual(len(stats), len(JAVA_PORTAL_SEEDS))
        by_portal = {s.portal_name: s for s in stats}
        self.assertEqual(by_portal["SITS Dishub Kota Surabaya"].fetch_status, "OK")
        self.assertEqual(by_portal["SITS Dishub Kota Surabaya"].discovered_count, 1)
        self.assertEqual(by_portal["ATCS / CCTV Kota Malang"].fetch_status, "BLOCKED")

        with patch.dict(os.environ, {"PANTAU_DISABLE_AUTO_DISCOVERY": "1"}):
            disabled_entries, disabled_stats = discover_java_public_cctv(fetch_fn=None)
            self.assertEqual(disabled_entries, [])
            self.assertEqual(disabled_stats, [])

    def test_collect_all_municipal_candidates_integrates_auto_discovery_offline(self) -> None:
        fake_entry = CatalogEntry(
            id="sby-gubeng",
            name="Simpang Gubeng",
            city="Surabaya",
            province="Jawa Timur",
            category="STREET",
            toll_road_name=None,
            km_marker=None,
            search_aliases="surabaya jawa timur simpang gubeng",
            source_portal="SITS Dishub Kota Surabaya",
            protocol="HLS",
            stream_url="https://sits.surabaya.go.id/hls/gubeng.m3u8",
            snapshot_url=None,
            latitude=-7.2655,
            longitude=112.7501,
            referer_header="https://sits.surabaya.go.id/",
        )
        fake_stat = PortalStats(
            portal_name="SITS Dishub Kota Surabaya",
            portal_url="https://sits.surabaya.go.id/",
            region="Jawa Timur",
            category="STREET",
            fetch_status="OK",
            discovered_count=1,
        )

        # Patch all 17 remaining legacy harvesters, Lebak, and probes to stay offline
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
        patchers.append(patch.object(sources_municipal, "collect_unavailable_portal_logs", return_value=[]))
        patchers.append(patch.object(sources_municipal, "collect_dedicated_java_adapters", return_value=([], {})))
        patchers.append(
            patch.object(
                sources_municipal,
                "harvest_lebak",
                return_value=([], PortalStats("CCTV Kab. Lebak", "https://cctv.lebakkab.go.id/api/public/cameras", "Banten", "STREET", "OK")),
            )
        )
        patchers.append(
            patch.object(
                sources_municipal,
                "discover_java_public_cctv",
                return_value=([fake_entry], [fake_stat]),
            )
        )
        for p in patchers:
            p.start()
        try:
            entries, stats_map, unavailable = sources_municipal.collect_all_municipal_candidates()
        finally:
            for p in patchers:
                p.stop()

        self.assertEqual(len(entries), 1)
        self.assertEqual(entries[0].id, "sby-gubeng")
        self.assertIn("SITS Dishub Kota Surabaya", stats_map)
        self.assertEqual(unavailable, [])
        self.assertTrue(is_java_coord(-7.2655, 112.7501))
        self.assertFalse(is_java_coord(0.0, 0.0))
        self.assertNotIn("harvest_semarang", vars(sources_municipal))
        self.assertNotIn("harvest_cirebon", vars(sources_municipal))


if __name__ == "__main__":
    unittest.main()
