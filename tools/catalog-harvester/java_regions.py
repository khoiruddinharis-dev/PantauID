"""Seed registry and geographic guards for Java-wide public CCTV auto-discovery."""

from __future__ import annotations

import math
from dataclasses import dataclass


@dataclass(frozen=True, slots=True)
class JavaPortalSeed:
    """Official public CCTV portal seed for a city, regency, or province in Java."""

    city: str
    province: str
    portal_name: str
    seed_urls: tuple[str, ...]
    fallback_lat: float
    fallback_lon: float
    extra_aliases: str = ""


def is_java_coord(lat: float | None, lon: float | None) -> bool:
    """Validates that coordinates fall within the Java Island bounding box."""
    if lat is None or lon is None:
        return False
    if math.isnan(lat) or math.isnan(lon) or math.isinf(lat) or math.isinf(lon):
        return False
    return -9.0 <= lat <= -5.5 and 105.0 <= lon <= 115.0


JAVA_PORTAL_SEEDS: tuple[JavaPortalSeed, ...] = (
    # --- JAWA TIMUR ---
    JavaPortalSeed(
        city="Surabaya",
        province="Jawa Timur",
        portal_name="SITS Dishub Kota Surabaya",
        seed_urls=(
            "https://sits.surabaya.go.id/",
            "https://cctv.surabaya.go.id/",
        ),
        fallback_lat=-7.257472,
        fallback_lon=112.752090,
        extra_aliases="surabaya sits jatim jawa timur atcs",
    ),
    JavaPortalSeed(
        city="Malang",
        province="Jawa Timur",
        portal_name="ATCS / CCTV Kota Malang",
        seed_urls=(
            "https://cctv.malangkota.go.id/",
            "https://atcs.malangkota.go.id/",
        ),
        fallback_lat=-7.966620,
        fallback_lon=112.632632,
        extra_aliases="malang jatim jawa timur atcs",
    ),
    JavaPortalSeed(
        city="Sidoarjo",
        province="Jawa Timur",
        portal_name="ATCS / CCTV Kab. Sidoarjo",
        seed_urls=(
            "https://cctv.sidoarjokab.go.id/",
            "https://atcs.sidoarjokab.go.id/",
        ),
        fallback_lat=-7.447800,
        fallback_lon=112.718300,
        extra_aliases="sidoarjo jatim jawa timur atcs",
    ),
    JavaPortalSeed(
        city="Gresik",
        province="Jawa Timur",
        portal_name="CCTV / ATCS Kab. Gresik",
        seed_urls=(
            "https://cctvkanjeng.gresikkab.go.id/",
            "https://atcs.gresikkab.go.id/",
        ),
        fallback_lat=-7.156600,
        fallback_lon=112.655500,
        extra_aliases="gresik jatim jawa timur atcs",
    ),
    JavaPortalSeed(
        city="Pasuruan",
        province="Jawa Timur",
        portal_name="CCTV Kota / Kab. Pasuruan",
        seed_urls=(
            "https://cctv.pasuruankota.go.id/",
            "https://cctv.pasuruankab.go.id/",
        ),
        fallback_lat=-7.646900,
        fallback_lon=112.899900,
        extra_aliases="pasuruan jatim jawa timur",
    ),
    JavaPortalSeed(
        city="Kediri",
        province="Jawa Timur",
        portal_name="CCTV Kota / Kab. Kediri",
        seed_urls=(
            "https://cctv.kedirikota.go.id/",
            "https://atcs.kedirikab.go.id/",
        ),
        fallback_lat=-7.848016,
        fallback_lon=112.017829,
        extra_aliases="kediri jatim jawa timur",
    ),
    JavaPortalSeed(
        city="Banyuwangi",
        province="Jawa Timur",
        portal_name="CCTV Kab. Banyuwangi",
        seed_urls=(
            "https://cctv.banyuwangikab.go.id/",
            "https://atcs.banyuwangikab.go.id/",
        ),
        fallback_lat=-8.219233,
        fallback_lon=114.369227,
        extra_aliases="banyuwangi jatim jawa timur",
    ),
    JavaPortalSeed(
        city="Batu",
        province="Jawa Timur",
        portal_name="CCTV / ATCS Kota Batu",
        seed_urls=(
            "https://cctv.batukota.go.id/",
            "https://atcs.batukota.go.id/",
        ),
        fallback_lat=-7.867100,
        fallback_lon=112.523900,
        extra_aliases="batu jatim jawa timur",
    ),
    JavaPortalSeed(
        city="Mojokerto",
        province="Jawa Timur",
        portal_name="CCTV Kota / Kab. Mojokerto",
        seed_urls=(
            "https://cctv.mojokertokota.go.id/",
            "https://cctv.mojokertokab.go.id/",
        ),
        fallback_lat=-7.470475,
        fallback_lon=112.440132,
        extra_aliases="mojokerto jatim jawa timur",
    ),
    JavaPortalSeed(
        city="Jember",
        province="Jawa Timur",
        portal_name="CCTV Kab. Jember",
        seed_urls=(
            "https://cctv.jemberkab.go.id/",
            "https://atcs.jemberkab.go.id/",
        ),
        fallback_lat=-8.184486,
        fallback_lon=113.668075,
        extra_aliases="jember jatim jawa timur",
    ),
    JavaPortalSeed(
        city="Blitar",
        province="Jawa Timur",
        portal_name="CCTV Kota / Kab. Blitar",
        seed_urls=(
            "https://cctv.blitarkota.go.id/",
            "https://cctv.blitarkab.go.id/",
        ),
        fallback_lat=-8.095463,
        fallback_lon=112.160906,
        extra_aliases="blitar jatim jawa timur",
    ),
    JavaPortalSeed(
        city="Tuban",
        province="Jawa Timur",
        portal_name="CCTV Kab. Tuban",
        seed_urls=("https://cctv.tubankab.go.id/",),
        fallback_lat=-6.897900,
        fallback_lon=112.064900,
        extra_aliases="tuban jatim jawa timur",
    ),
    JavaPortalSeed(
        city="Lamongan",
        province="Jawa Timur",
        portal_name="CCTV Kab. Lamongan",
        seed_urls=("https://cctv.lamongankab.go.id/",),
        fallback_lat=-7.116600,
        fallback_lon=112.416700,
        extra_aliases="lamongan jatim jawa timur",
    ),
    JavaPortalSeed(
        city="Bojonegoro",
        province="Jawa Timur",
        portal_name="CCTV Kab. Bojonegoro",
        seed_urls=("https://cctv.bojonegorokab.go.id/",),
        fallback_lat=-7.150200,
        fallback_lon=111.881700,
        extra_aliases="bojonegoro jatim jawa timur",
    ),
    # --- DI YOGYAKARTA ---
    JavaPortalSeed(
        city="Sleman",
        province="DI Yogyakarta",
        portal_name="CCTV / ATCS Kab. Sleman",
        seed_urls=(
            "https://cctv.slemankab.go.id/",
            "https://atcs.slemankab.go.id/",
        ),
        fallback_lat=-7.716100,
        fallback_lon=110.355600,
        extra_aliases="sleman diy yogyakarta jogja",
    ),
    JavaPortalSeed(
        city="Bantul",
        province="DI Yogyakarta",
        portal_name="CCTV / ATCS Kab. Bantul",
        seed_urls=(
            "https://cctv.bantulkab.go.id/",
            "https://atcs.bantulkab.go.id/",
        ),
        fallback_lat=-7.887900,
        fallback_lon=110.328900,
        extra_aliases="bantul diy yogyakarta jogja",
    ),
    JavaPortalSeed(
        city="Kulon Progo",
        province="DI Yogyakarta",
        portal_name="CCTV Kab. Kulon Progo",
        seed_urls=("https://cctv.kulonprogokab.go.id/",),
        fallback_lat=-7.826700,
        fallback_lon=110.164200,
        extra_aliases="kulon progo wates diy yogyakarta jogja",
    ),
    JavaPortalSeed(
        city="Gunungkidul",
        province="DI Yogyakarta",
        portal_name="CCTV Kab. Gunungkidul",
        seed_urls=("https://cctv.gunungkidulkab.go.id/",),
        fallback_lat=-7.966600,
        fallback_lon=110.602600,
        extra_aliases="gunungkidul wonosari diy yogyakarta jogja",
    ),
    # --- JAWA TENGAH ---
    JavaPortalSeed(
        city="Semarang",
        province="Jawa Tengah",
        portal_name="Dishub Prov. Jawa Tengah (Pantau Lalu Lintas)",
        seed_urls=(
            "https://dishub.jatengprov.go.id/",
            "https://cctv.jatengprov.go.id/",
        ),
        fallback_lat=-6.993200,
        fallback_lon=110.420300,
        extra_aliases="jateng jawa tengah pemprov dishub",
    ),
    JavaPortalSeed(
        city="Tegal",
        province="Jawa Tengah",
        portal_name="CCTV Kota / Kab. Tegal",
        seed_urls=(
            "https://cctv.tegalkota.go.id/",
            "https://cctv.tegalkab.go.id/",
        ),
        fallback_lat=-6.869400,
        fallback_lon=109.140200,
        extra_aliases="tegal jateng jawa tengah",
    ),
    JavaPortalSeed(
        city="Cilacap",
        province="Jawa Tengah",
        portal_name="CCTV Kab. Cilacap",
        seed_urls=("https://cctv.cilacapkab.go.id/",),
        fallback_lat=-7.727900,
        fallback_lon=109.009600,
        extra_aliases="cilacap jateng jawa tengah",
    ),
    JavaPortalSeed(
        city="Kudus",
        province="Jawa Tengah",
        portal_name="CCTV Kab. Kudus",
        seed_urls=("https://cctv.kuduskab.go.id/",),
        fallback_lat=-6.804800,
        fallback_lon=110.840500,
        extra_aliases="kudus jateng jawa tengah",
    ),
    JavaPortalSeed(
        city="Boyolali",
        province="Jawa Tengah",
        portal_name="CCTV Kab. Boyolali",
        seed_urls=("https://cctv.boyolali.go.id/",),
        fallback_lat=-7.533500,
        fallback_lon=110.595600,
        extra_aliases="boyolali jateng jawa tengah",
    ),
    JavaPortalSeed(
        city="Sukoharjo",
        province="Jawa Tengah",
        portal_name="CCTV Kab. Sukoharjo",
        seed_urls=("https://cctv.sukoharjokab.go.id/",),
        fallback_lat=-7.681500,
        fallback_lon=110.831700,
        extra_aliases="sukoharjo jateng jawa tengah",
    ),
    JavaPortalSeed(
        city="Klaten",
        province="Jawa Tengah",
        portal_name="CCTV Kab. Klaten",
        seed_urls=("https://cctv.klatenkab.go.id/",),
        fallback_lat=-7.705800,
        fallback_lon=110.606100,
        extra_aliases="klaten jateng jawa tengah",
    ),
    JavaPortalSeed(
        city="Sragen",
        province="Jawa Tengah",
        portal_name="CCTV Kab. Sragen",
        seed_urls=("https://cctv.sragenkab.go.id/",),
        fallback_lat=-7.427200,
        fallback_lon=111.022200,
        extra_aliases="sragen jateng jawa tengah",
    ),
    # --- JAWA BARAT ---
    JavaPortalSeed(
        city="Cimahi",
        province="Jawa Barat",
        portal_name="CCTV / ATCS Kota Cimahi",
        seed_urls=(
            "https://cctv.cimahikota.go.id/",
            "https://atcs.cimahikota.go.id/",
        ),
        fallback_lat=-6.872200,
        fallback_lon=107.542500,
        extra_aliases="cimahi jabar jawa barat",
    ),
    JavaPortalSeed(
        city="Sumedang",
        province="Jawa Barat",
        portal_name="CCTV Kab. Sumedang",
        seed_urls=("https://cctv.sumedangkab.go.id/",),
        fallback_lat=-6.858600,
        fallback_lon=107.920400,
        extra_aliases="sumedang jabar jawa barat",
    ),
    JavaPortalSeed(
        city="Sukabumi",
        province="Jawa Barat",
        portal_name="CCTV Kota / Kab. Sukabumi",
        seed_urls=(
            "https://cctv.sukabumikota.go.id/",
            "https://cctv.sukabumikab.go.id/",
        ),
        fallback_lat=-6.927700,
        fallback_lon=106.930000,
        extra_aliases="sukabumi jabar jawa barat",
    ),
    JavaPortalSeed(
        city="Cianjur",
        province="Jawa Barat",
        portal_name="CCTV Kab. Cianjur",
        seed_urls=("https://cctv.cianjurkab.go.id/",),
        fallback_lat=-6.816800,
        fallback_lon=107.142500,
        extra_aliases="cianjur puncak jabar jawa barat",
    ),
    JavaPortalSeed(
        city="Kuningan",
        province="Jawa Barat",
        portal_name="CCTV Kab. Kuningan",
        seed_urls=("https://cctv.kuningankab.go.id/",),
        fallback_lat=-6.976500,
        fallback_lon=108.483200,
        extra_aliases="kuningan jabar jawa barat",
    ),
    JavaPortalSeed(
        city="Majalengka",
        province="Jawa Barat",
        portal_name="CCTV Kab. Majalengka",
        seed_urls=("https://cctv.majalengkakab.go.id/",),
        fallback_lat=-6.836400,
        fallback_lon=108.227900,
        extra_aliases="majalengka jabar jawa barat",
    ),
    JavaPortalSeed(
        city="Ciamis",
        province="Jawa Barat",
        portal_name="CCTV Kab. Ciamis",
        seed_urls=("https://cctv.ciamiskab.go.id/",),
        fallback_lat=-7.325800,
        fallback_lon=108.353600,
        extra_aliases="ciamis jabar jawa barat",
    ),
    JavaPortalSeed(
        city="Pangandaran",
        province="Jawa Barat",
        portal_name="CCTV Kab. Pangandaran",
        seed_urls=("https://cctv.pangandarankab.go.id/",),
        fallback_lat=-7.684400,
        fallback_lon=108.650000,
        extra_aliases="pangandaran jabar jawa barat",
    ),
    # --- BANTEN ---
    JavaPortalSeed(
        city="Lebak",
        province="Banten",
        portal_name="CCTV Kab. Lebak",
        seed_urls=("https://cctv.lebakkab.go.id/",),
        fallback_lat=-6.564400,
        fallback_lon=106.252200,
        extra_aliases="lebak rangkasbitung banten",
    ),
)
