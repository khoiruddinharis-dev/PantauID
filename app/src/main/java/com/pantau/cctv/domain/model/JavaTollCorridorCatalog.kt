package com.pantau.cctv.domain.model

/**
 * Geographic West -> East corridor catalog metadata for Java Toll Roads.
 */
object JavaTollCorridorCatalog {

    private val orderedRoadNames: List<String> = listOf(
        "Tol Serang–Panimbang",
        "Tol Tangerang–Merak",
        "Tol Serpong–Balaraja",
        "Tol Jakarta–Tangerang",
        "Tol Kunciran–Cengkareng (JORR 2)",
        "Tol Kunciran–Serpong",
        "Tol Kunciran–Serpong (JORR 2)",
        "Tol Pondok Aren–Serpong",
        "Tol Serpong–Cinere",
        "Tol Serpong–Cinere (JORR 2)",
        "Tol JORR W1 (Kebon Jeruk–Penjaringan)",
        "Tol JORR W2 Utara",
        "Tol JORR W2U",
        "Tol JORR W2S",
        "Tol Prof. Dr. Sedyatmo (Bandara Soekarno-Hatta)",
        "Tol Dalam Kota Jakarta",
        "Tol Ir. Wiyoto Wiyono (CMNP)",
        "Tol Akses Tanjung Priok",
        "Tol Kelapa Gading–Pulo Gebang",
        "Tol JORR S (Pondok Pinang–TMII)",
        "Tol JORR E (Bambu Apus–Rorotan)",
        "Tol Depok–Antasari (Desari)",
        "Tol Cinere–Jagorawi (Cijago)",
        "Tol Becakayu",
        "Tol Jagorawi",
        "Tol Bogor Outer Ring Road (BORR)",
        "Tol Bocimi (Ciawi–Sukabumi)",
        "Tol Cimanggis–Cibitung",
        "Tol Cibitung–Cilincing",
        "Tol Jakarta–Cikampek",
        "Tol Layang MBZ (Jakarta–Cikampek II)",
        "Tol Jakarta–Cikampek II Selatan",
        "Tol Cipularang",
        "Tol Padaleunyi",
        "Tol Soroja",
        "Tol Soroja (Soreang–Pasirkoja)",
        "Tol Cisumdawu",
        "Tol Cikopo–Palimanan (Cipali)",
        "Tol Palimanan–Kanci (Palikanci)",
        "Tol Kanci–Pejagan",
        "Tol Pejagan–Pemalang",
        "Tol Pemalang–Batang",
        "Tol Batang–Semarang",
        "Tol Semarang ABC",
        "Tol Semarang–Demak",
        "Tol Semarang–Solo",
        "Tol Jogja–Solo",
        "Tol Solo–Ngawi",
        "Tol Ngawi–Kertosono–Kediri",
        "Tol Kertosono–Mojokerto",
        "Tol Surabaya–Mojokerto",
        "Tol Krian–Legundi–Bunder–Manyar",
        "Tol Surabaya–Gresik",
        "Tol Surabaya–Gempol",
        "Tol Waru–Juanda",
        "Tol Gempol–Pandaan",
        "Tol Pandaan–Malang",
        "Tol Gempol–Pasuruan",
        "Tol Pasuruan–Probolinggo (Paspro)",
        "Tol Probolinggo–Banyuwangi"
    )

    private val rankByNormalizedName: Map<String, Int> = orderedRoadNames
        .mapIndexed { idx, name -> normalize(name) to idx }
        .toMap()

    fun geoOrderRank(tollRoadName: String?): Int {
        if (tollRoadName.isNullOrBlank()) return Int.MAX_VALUE
        val key = normalize(tollRoadName)
        rankByNormalizedName[key]?.let { return it }
        orderedRoadNames.forEachIndexed { idx, candidate ->
            val candKey = normalize(candidate)
            if (candKey.contains(key) || key.contains(candKey)) {
                return idx
            }
        }
        return Int.MAX_VALUE - 1
    }

    fun buildOrderedSummaries(cameras: List<Camera>): List<TollCorridorSummary> {
        return cameras
            .filter { it.category == CameraCategory.TOLL && !it.tollRoadName.isNullOrBlank() }
            .groupBy { it.tollRoadName!! }
            .map { (roadName, list) ->
                TollCorridorSummary(
                    tollRoadName = roadName,
                    totalCameras = list.size,
                    onlineCameras = list.count { it.isOnline },
                    geoOrderRank = geoOrderRank(roadName)
                )
            }
            .sortedWith(
                compareBy<TollCorridorSummary> { it.geoOrderRank }
                    .thenBy { it.tollRoadName }
            )
    }

    fun sortTollCamerasChronologically(cameras: List<Camera>): List<Camera> {
        return cameras.sortedWith(
            compareBy<Camera> { geoOrderRank(it.tollRoadName) }
                .thenBy { it.kmMarker ?: Double.MAX_VALUE }
                .thenBy { it.name }
        )
    }

    private fun normalize(raw: String): String {
        return raw.lowercase()
            .replace('–', '-')
            .replace('—', '-')
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
