"""Metadata mapping for Java toll corridors, BUJTs, and city/province assignment."""

from __future__ import annotations

import math
from dataclasses import dataclass

from models import slugify


@dataclass(frozen=True, slots=True)
class TollCorridorMeta:
    slug: str
    display_name: str
    default_city: str
    default_province: str
    center_lat: float
    center_lon: float


# Order preserved roughly West -> East + Greater Jakarta / Bandung / Surabaya aglomerasi
JAVA_TOLL_CORRIDORS: tuple[TollCorridorMeta, ...] = (
    TollCorridorMeta("serang-panimbang-seksi-1-serang-rangkasbitung", "Tol Serang–Panimbang", "Serang", "Banten", -6.1910, 106.2120),
    TollCorridorMeta("tangerang-merak", "Tol Tangerang–Merak", "Tangerang", "Banten", -6.1430, 106.3510),
    TollCorridorMeta("serpong-balaraja-seksi-1", "Tol Serpong–Balaraja", "Kab. Tangerang", "Banten", -6.2860, 106.5970),
    TollCorridorMeta("jakarta-tangerang", "Tol Jakarta–Tangerang", "Tangerang", "Banten", -6.2040, 106.6650),
    TollCorridorMeta("jorr-2-kunciran-cengkareng", "Tol Kunciran–Cengkareng (JORR 2)", "Tangerang", "Banten", -6.1490, 106.6780),
    TollCorridorMeta("kunciran-serpong", "Tol Kunciran–Serpong", "Tangerang Selatan", "Banten", -6.2450, 106.6680),
    TollCorridorMeta("jorr-2-serpong-kunciran", "Tol Kunciran–Serpong (JORR 2)", "Tangerang Selatan", "Banten", -6.2450, 106.6680),
    TollCorridorMeta("pondok-aren-serpong", "Tol Pondok Aren–Serpong", "Tangerang Selatan", "Banten", -6.2820, 106.6960),
    TollCorridorMeta("serpong-cinere", "Tol Serpong–Cinere", "Tangerang Selatan", "Banten", -6.3180, 106.7270),
    TollCorridorMeta("jorr-2-serpong-cinere", "Tol Serpong–Cinere (JORR 2)", "Tangerang Selatan", "Banten", -6.3180, 106.7270),
    TollCorridorMeta("jorr-w1", "Tol JORR W1 (Kebon Jeruk–Penjaringan)", "Jakarta", "DKI Jakarta", -6.1530, 106.7280),
    TollCorridorMeta("jorr-w2-utara-kebon-jeruk-ulujami", "Tol JORR W2 Utara", "Jakarta", "DKI Jakarta", -6.2120, 106.7430),
    TollCorridorMeta("jorr-w2u-ulujami-kembangan", "Tol JORR W2U", "Jakarta", "DKI Jakarta", -6.2120, 106.7430),
    TollCorridorMeta("jorr-w2s-pondok-ranji-ulujami-pondok-pinang", "Tol JORR W2S", "Jakarta", "DKI Jakarta", -6.2690, 106.7680),
    TollCorridorMeta("sedyatmo", "Tol Prof. Dr. Sedyatmo (Bandara Soekarno-Hatta)", "Jakarta", "DKI Jakarta", -6.1120, 106.7420),
    TollCorridorMeta("dalam-kota", "Tol Dalam Kota Jakarta", "Jakarta", "DKI Jakarta", -6.2180, 106.8260),
    TollCorridorMeta("cawang-tj-priok-ancol-timur-jembatan-tigapluit", "Tol Ir. Wiyoto Wiyono (CMNP)", "Jakarta", "DKI Jakarta", -6.1640, 106.8780),
    TollCorridorMeta("akses-tanjung-priok", "Tol Akses Tanjung Priok", "Jakarta", "DKI Jakarta", -6.1170, 106.9010),
    TollCorridorMeta("6-tol-dalam-kota-kelapa-gading-pulo-gebang", "Tol Kelapa Gading–Pulo Gebang", "Jakarta", "DKI Jakarta", -6.1780, 106.9250),
    TollCorridorMeta("jorr-s", "Tol JORR S (Pondok Pinang–TMII)", "Jakarta", "DKI Jakarta", -6.2990, 106.8370),
    TollCorridorMeta("jorr-e-bambu-apus-rorotan", "Tol JORR E (Bambu Apus–Rorotan)", "Jakarta", "DKI Jakarta", -6.2450, 106.9430),
    TollCorridorMeta("depok-antasari", "Tol Depok–Antasari (Desari)", "Depok", "Jawa Barat", -6.3690, 106.7980),
    TollCorridorMeta("cinere-jagorawi", "Tol Cinere–Jagorawi (Cijago)", "Depok", "Jawa Barat", -6.3730, 106.8440),
    TollCorridorMeta("bekasi-cawang-kampung-melayu", "Tol Becakayu", "Bekasi", "Jawa Barat", -6.2460, 106.9350),
    TollCorridorMeta("jakarta-bogor-ciawi", "Tol Jagorawi", "Bogor", "Jawa Barat", -6.4730, 106.8670),
    TollCorridorMeta("borr-sentul-barat-simpang-yasmin", "Tol Bogor Outer Ring Road (BORR)", "Kota Bogor", "Jawa Barat", -6.5510, 106.7960),
    TollCorridorMeta("ciawi-sukabumi-ciawi-cibadak", "Tol Bocimi (Ciawi–Sukabumi)", "Kab. Bogor", "Jawa Barat", -6.7270, 106.8140),
    TollCorridorMeta("cimanggis-cibitung", "Tol Cimanggis–Cibitung", "Bekasi", "Jawa Barat", -6.3420, 107.0180),
    TollCorridorMeta("cibitung-cilincing", "Tol Cibitung–Cilincing", "Bekasi", "Jawa Barat", -6.1880, 107.0430),
    TollCorridorMeta("jakarta-cikampek", "Tol Jakarta–Cikampek", "Bekasi", "Jawa Barat", -6.2920, 107.2040),
    TollCorridorMeta("jalan-layang-mbz", "Tol Layang MBZ (Jakarta–Cikampek II)", "Bekasi", "Jawa Barat", -6.2760, 107.1430),
    TollCorridorMeta("jakarta-cikampek-ii-selatan", "Tol Jakarta–Cikampek II Selatan", "Karawang", "Jawa Barat", -6.4050, 107.2240),
    TollCorridorMeta("cipularang", "Tol Cipularang", "Purwakarta", "Jawa Barat", -6.6470, 107.4250),
    TollCorridorMeta("padalarang-cileunyi", "Tol Padaleunyi", "Bandung", "Jawa Barat", -6.9440, 107.6180),
    TollCorridorMeta("soreang-pasirkoja", "Tol Soroja (Soreang–Pasirkoja)", "Kab. Bandung", "Jawa Barat", -6.9820, 107.5520),
    TollCorridorMeta("soroja-integrasi", "Tol Soroja", "Kab. Bandung", "Jawa Barat", -6.9820, 107.5520),
    TollCorridorMeta("cileunyi-sumedang-dawuan", "Tol Cisumdawu", "Sumedang", "Jawa Barat", -6.8240, 107.9430),
    TollCorridorMeta("cikampek-palimanan", "Tol Cikopo–Palimanan (Cipali)", "Subang", "Jawa Barat", -6.5440, 107.9710),
    TollCorridorMeta("palimanan-kanci", "Tol Palimanan–Kanci (Palikanci)", "Cirebon", "Jawa Barat", -6.7590, 108.5320),
    TollCorridorMeta("kanci-pejagan", "Tol Kanci–Pejagan", "Brebes", "Jawa Tengah", -6.8540, 108.7710),
    TollCorridorMeta("pejagan-pemalang", "Tol Pejagan–Pemalang", "Pemalang", "Jawa Tengah", -6.9120, 109.1650),
    TollCorridorMeta("pemalang-batang", "Tol Pemalang–Batang", "Pekalongan", "Jawa Tengah", -6.9140, 109.5660),
    TollCorridorMeta("semarang-batang", "Tol Batang–Semarang", "Kendal", "Jawa Tengah", -6.9680, 110.1180),
    TollCorridorMeta("semarang-abc", "Tol Semarang ABC", "Semarang", "Jawa Tengah", -7.0110, 110.4220),
    TollCorridorMeta("semarang-demak", "Tol Semarang–Demak", "Semarang", "Jawa Tengah", -6.9410, 110.5060),
    TollCorridorMeta("semarang-demak-seksi-2-sayung-demak", "Tol Semarang–Demak", "Semarang", "Jawa Tengah", -6.9140, 110.5620),
    TollCorridorMeta("semarang-solo", "Tol Semarang–Solo", "Salatiga", "Jawa Tengah", -7.3020, 110.5250),
    TollCorridorMeta("jogja-solo", "Tol Jogja–Solo", "Klaten", "Jawa Tengah", -7.6510, 110.6780),
    TollCorridorMeta("solo-ngawi", "Tol Solo–Ngawi", "Sragen", "Jawa Tengah", -7.4240, 111.1240),
    TollCorridorMeta("ngawi-kertosono-kediri", "Tol Ngawi–Kertosono–Kediri", "Madiun", "Jawa Timur", -7.5470, 111.7450),
    TollCorridorMeta("kertosono-mojokerto", "Tol Kertosono–Mojokerto", "Jombang", "Jawa Timur", -7.5350, 112.2380),
    TollCorridorMeta("mojokerto-surabaya", "Tol Surabaya–Mojokerto", "Mojokerto", "Jawa Timur", -7.4190, 112.5670),
    TollCorridorMeta("krian-legundi-bunder-manyar-krian-legundi-bunder", "Tol Krian–Legundi–Bunder–Manyar", "Gresik", "Jawa Timur", -7.2890, 112.5730),
    TollCorridorMeta("surabaya-gresik", "Tol Surabaya–Gresik", "Gresik", "Jawa Timur", -7.1930, 112.6650),
    TollCorridorMeta("surabaya-gempol", "Tol Surabaya–Gempol", "Surabaya", "Jawa Timur", -7.3810, 112.7190),
    TollCorridorMeta("simpang-susun-waru-bandara-juanda", "Tol Waru–Juanda", "Sidoarjo", "Jawa Timur", -7.3670, 112.7610),
    TollCorridorMeta("gempol-pandaan", "Tol Gempol–Pandaan", "Pasuruan", "Jawa Timur", -7.6060, 112.7070),
    TollCorridorMeta("pandaan-malang", "Tol Pandaan–Malang", "Malang", "Jawa Timur", -7.8120, 112.6950),
    TollCorridorMeta("gempol-pasuruan", "Tol Gempol–Pasuruan", "Pasuruan", "Jawa Timur", -7.6480, 112.8450),
    TollCorridorMeta("pasuruan-probolinggo", "Tol Pasuruan–Probolinggo (Paspro)", "Probolinggo", "Jawa Timur", -7.7570, 113.1180),
    TollCorridorMeta("probolinggo-banyuwangi", "Tol Probolinggo–Banyuwangi", "Probolinggo", "Jawa Timur", -7.7420, 113.4890),
)

JAVA_TOLL_BY_SLUG: dict[str, TollCorridorMeta] = {m.slug: m for m in JAVA_TOLL_CORRIDORS}

# Alias variations between BPJT `nama_ruas` and Bina Marga `id_ruas`
RUAS_ALIASES: dict[str, str] = {
    "krian-legundi-bunder-manyar": "krian-legundi-bunder-manyar-krian-legundi-bunder",
    "jorr-w2-utara": "jorr-w2-utara-kebon-jeruk-ulujami",
    "jorr-2-serpong-balaraja-seksi-1": "serpong-balaraja-seksi-1",
    "ciawi-sukabumi": "ciawi-sukabumi-ciawi-cibadak",
    "ngawi-kertosono": "ngawi-kertosono-kediri",
    "surabaya-mojokerto": "mojokerto-surabaya",
    "batang-semarang": "semarang-batang",
    "jagorawi": "jakarta-bogor-ciawi",
    "becakayu": "bekasi-cawang-kampung-melayu",
    "soroja": "soreang-pasirkoja",
    "mbz": "jalan-layang-mbz",
    "paspro": "pasuruan-probolinggo",
}

JAVA_CITY_ANCHORS: tuple[tuple[str, str, float, float], ...] = (
    ("Serang", "Banten", -6.1104, 106.1639),
    ("Tangerang", "Banten", -6.1783, 106.6319),
    ("Tangerang Selatan", "Banten", -6.2886, 106.7179),
    ("Jakarta", "DKI Jakarta", -6.2088, 106.8456),
    ("Depok", "Jawa Barat", -6.4025, 106.7942),
    ("Kota Bogor", "Jawa Barat", -6.5971, 106.8060),
    ("Bekasi", "Jawa Barat", -6.2383, 106.9756),
    ("Karawang", "Jawa Barat", -6.3054, 107.2966),
    ("Purwakarta", "Jawa Barat", -6.5561, 107.4421),
    ("Bandung", "Jawa Barat", -6.9175, 107.6191),
    ("Subang", "Jawa Barat", -6.5716, 107.7587),
    ("Sumedang", "Jawa Barat", -6.8586, 107.9200),
    ("Cirebon", "Jawa Barat", -6.7320, 108.5523),
    ("Brebes", "Jawa Tengah", -6.8732, 109.0422),
    ("Pemalang", "Jawa Tengah", -6.8906, 109.3806),
    ("Pekalongan", "Jawa Tengah", -6.8898, 109.6746),
    ("Kendal", "Jawa Tengah", -6.9255, 110.2039),
    ("Semarang", "Jawa Tengah", -6.9667, 110.4167),
    ("Salatiga", "Jawa Tengah", -7.3305, 110.5084),
    ("Klaten", "Jawa Tengah", -7.7058, 110.6063),
    ("Yogyakarta", "DI Yogyakarta", -7.7956, 110.3695),
    ("Surakarta", "Jawa Tengah", -7.5755, 110.8243),
    ("Sragen", "Jawa Tengah", -7.4275, 111.0222),
    ("Madiun", "Jawa Timur", -7.6298, 111.5239),
    ("Jombang", "Jawa Timur", -7.5461, 112.2331),
    ("Mojokerto", "Jawa Timur", -7.4705, 112.4337),
    ("Gresik", "Jawa Timur", -7.1566, 112.6555),
    ("Surabaya", "Jawa Timur", -7.2575, 112.7521),
    ("Sidoarjo", "Jawa Timur", -7.4478, 112.7183),
    ("Pasuruan", "Jawa Timur", -7.6453, 112.9075),
    ("Malang", "Jawa Timur", -7.9666, 112.6326),
    ("Probolinggo", "Jawa Timur", -7.7543, 113.2159),
)


def resolve_java_toll_meta(raw_ruas_name: str | None, slug_hint: str | None = None) -> TollCorridorMeta | None:
    """Resolves a raw BPJT/Bina Marga toll name or slug to Java TollCorridorMeta, else None."""
    if slug_hint and slug_hint in JAVA_TOLL_BY_SLUG:
        return JAVA_TOLL_BY_SLUG[slug_hint]
    key = slugify(raw_ruas_name or "", max_len=80)
    if key in JAVA_TOLL_BY_SLUG:
        return JAVA_TOLL_BY_SLUG[key]
    if key in RUAS_ALIASES and RUAS_ALIASES[key] in JAVA_TOLL_BY_SLUG:
        return JAVA_TOLL_BY_SLUG[RUAS_ALIASES[key]]
    for slug, meta in JAVA_TOLL_BY_SLUG.items():
        if slug in key or key in slug:
            return meta
    return None


def infer_city_province_from_coords(
    lat: float,
    lon: float,
    fallback_city: str,
    fallback_province: str,
) -> tuple[str, str]:
    """Finds the nearest major Java city/province anchor for a verified toll coordinate."""
    best_dist = float("inf")
    best_pair = (fallback_city, fallback_province)
    for city, prov, anchor_lat, anchor_lon in JAVA_CITY_ANCHORS:
        d_lat = lat - anchor_lat
        d_lon = (lon - anchor_lon) * math.cos(math.radians(anchor_lat))
        dist = d_lat * d_lat + d_lon * d_lon
        if dist < best_dist:
            best_dist = dist
            best_pair = (city, prov)
    return best_pair
