package com.pantau.cctv.core.common

import com.pantau.cctv.domain.model.Camera

/**
 * Structured Indonesian administrative region normalizer and zero-false-positive matcher.
 * Bridges administrative prefix variations ("Kota Tangerang" <-> "Tangerang",
 * "DKI Jakarta" <-> "Jakarta" <-> "Jakarta Selatan/Barat/...", "Tangerang Selatan" <-> "Tangsel")
 * while preventing cross-city collisions (e.g., Tol Jakarta-Cikampek in Karawang != Jakarta).
 */
object RegionMatcher {

    private val JAKARTA_AREAS = setOf(
        "jakarta", "dki jakarta", "jakarta selatan", "jakarta barat",
        "jakarta timur", "jakarta utara", "jakarta pusat",
        "jaksel", "jakbar", "jaktim", "jakut", "jakpus"
    )

    private val KOTA_TANGERANG_ALIASES = setOf(
        "kota tangerang", "tangerang", "tangerang kota"
    )

    private val KAB_TANGERANG_ALIASES = setOf(
        "kab. tangerang", "kab tangerang", "kabupaten tangerang"
    )

    private val TANGSEL_ALIASES = setOf(
        "tangerang selatan", "kota tangerang selatan", "tangsel", "serpong", "bsd"
    )

    private val ADMIN_PREFIX_REGEX = Regex(
        """^(kota\s+administrasi|kabupaten|kab\.?|kota|dki)\s+""",
        RegexOption.IGNORE_CASE
    )

    fun stripAdminPrefix(raw: String): String {
        var current = raw.trim().lowercase().replace(Regex("""\s+"""), " ")
        repeat(2) {
            val next = ADMIN_PREFIX_REGEX.replaceFirst(current, "").trim()
            if (next.isNotEmpty() && next != current) current = next
        }
        return current
    }

    fun resolveCanonicalKey(regionLabel: String?): String? {
        val norm = normalizeSpace(regionLabel)
        if (norm.isEmpty()) return null
        return when {
            norm in JAKARTA_AREAS -> "jakarta"
            norm in TANGSEL_ALIASES -> "tangerang_selatan"
            norm in KAB_TANGERANG_ALIASES -> "kab_tangerang"
            norm in KOTA_TANGERANG_ALIASES -> "kota_tangerang"
            norm == "kota bogor" || norm == "bogor kota" || norm == "bogor" -> "kota_bogor"
            norm == "kab. bogor" || norm == "kab bogor" || norm == "kabupaten bogor" -> "kab_bogor"
            norm.startsWith("kab.") || norm.startsWith("kab ") || norm.startsWith("kabupaten ") ->
                "kab_${stripAdminPrefix(norm)}"
            else -> "city_${stripAdminPrefix(norm)}"
        }
    }

    fun canonicalDisplayCity(rawCity: String): String {
        val norm = normalizeSpace(rawCity)
        return when {
            norm in KOTA_TANGERANG_ALIASES -> "Kota Tangerang"
            norm in KAB_TANGERANG_ALIASES -> "Kab. Tangerang"
            norm in TANGSEL_ALIASES -> "Tangerang Selatan"
            norm in JAKARTA_AREAS -> "Jakarta"
            else -> rawCity.trim()
        }
    }

    fun sqlCandidateToken(regionFilter: String?): String? {
        val trimmed = regionFilter?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return when (resolveCanonicalKey(trimmed)) {
            "jakarta" -> "Jakarta"
            "kota_tangerang", "kab_tangerang", "tangerang_selatan" -> "Tangerang"
            "kota_bogor", "kab_bogor" -> "Bogor"
            else -> {
                val stripped = stripAdminPrefix(trimmed)
                if (stripped.equals(trimmed, ignoreCase = true)) trimmed else stripped
            }
        }
    }

    fun matchesRegion(camera: Camera, selectedRegion: String?): Boolean {
        return matchesRegion(
            cameraCity = camera.city,
            cameraProvince = camera.province,
            searchAliases = camera.searchAliases,
            selectedRegion = selectedRegion
        )
    }

    fun matchesRegion(
        cameraCity: String,
        cameraProvince: String,
        searchAliases: String,
        selectedRegion: String?
    ): Boolean {
        val rawSelected = selectedRegion?.trim().orEmpty()
        if (rawSelected.isEmpty()) return true

        val targetKey = resolveCanonicalKey(rawSelected) ?: return true
        val camCityKey = resolveCanonicalKey(cameraCity)
        if (camCityKey == targetKey) return true

        val normProv = normalizeSpace(cameraProvince)
        val normAliases = normalizeSpace(searchAliases)

        return when (targetKey) {
            "jakarta" -> {
                normProv == "dki jakarta" ||
                    containsAnyPhrase(normAliases, "dki jakarta", "jakarta selatan", "jakarta barat", "jakarta timur", "jakarta utara", "jakarta pusat")
            }
            "kota_tangerang" -> {
                camCityKey != "tangerang_selatan" &&
                    camCityKey != "kab_tangerang" &&
                    containsAnyPhrase(normAliases, "kota tangerang")
            }
            "kab_tangerang" -> {
                containsAnyPhrase(normAliases, "kab. tangerang", "kabupaten tangerang")
            }
            "tangerang_selatan" -> {
                containsAnyPhrase(normAliases, "tangerang selatan", "tangsel")
            }
            else -> false
        }
    }

    fun searchSynonymsFor(camera: Camera): String {
        val key = resolveCanonicalKey(camera.city)
        val prov = normalizeSpace(camera.province)
        return when {
            key == "jakarta" || prov == "dki jakarta" ->
                "jakarta dki jakarta jkt jakarta pusat selatan barat timur utara"
            key == "kota_tangerang" -> "kota tangerang tangerang banten"
            key == "kab_tangerang" -> "kab. tangerang kabupaten tangerang kab tangerang tangerang banten"
            key == "tangerang_selatan" -> "tangerang selatan kota tangerang selatan tangsel serpong bsd banten"
            key == "kota_bogor" -> "kota bogor bogor"
            key == "kab_bogor" -> "kab. bogor kabupaten bogor kab bogor bogor"
            else -> stripAdminPrefix(camera.city)
        }
    }

    private fun containsAnyPhrase(haystack: String, vararg phrases: String): Boolean {
        if (haystack.isEmpty()) return false
        return phrases.any { haystack.contains(it) }
    }

    private fun normalizeSpace(raw: String?): String {
        return raw?.trim()?.lowercase()?.replace(Regex("""\s+"""), " ").orEmpty()
    }
}
