package com.pantau.cctv.domain.model

import com.pantau.cctv.core.common.RegionMatcher

sealed interface SearchSuggestionTarget {
    data class City(val cityName: String) : SearchSuggestionTarget
    data class TollRoad(val tollRoadName: String) : SearchSuggestionTarget
}

data class SearchSuggestionChip(
    val label: String,
    val count: Int,
    val target: SearchSuggestionTarget
)

/**
 * Pure-Kotlin multi-token smart search matcher across city, province, toll corridor, KM, portal, and aliases.
 */
object SmartCameraSearchEngine {

    fun tokenize(query: String): List<String> {
        return query.trim()
            .lowercase()
            .replace('–', ' ')
            .replace('+', ' ')
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
    }

    fun primarySqlFilterToken(query: String): String {
        val tokens = tokenize(query)
        return if (tokens.size == 1) tokens.first() else ""
    }

    fun matches(camera: Camera, query: String): Boolean {
        val tokens = tokenize(query)
        if (tokens.isEmpty()) return true
        val haystack = buildHaystack(camera)
        return tokens.all { token -> haystack.contains(token) }
    }

    fun filterCameras(cameras: List<Camera>, query: String): List<Camera> {
        val tokens = tokenize(query)
        if (tokens.isEmpty()) return cameras
        return cameras.filter { cam ->
            val haystack = buildHaystack(cam)
            tokens.all { token -> haystack.contains(token) }
        }
    }

    fun buildSuggestions(
        query: String,
        regions: List<RegionSummary>,
        tollCorridors: List<TollCorridorSummary>,
        maxChips: Int = 8
    ): List<SearchSuggestionChip> {
        val tokens = tokenize(query)
        if (tokens.isEmpty()) return emptyList()

        val matches = mutableListOf<SearchSuggestionChip>()

        regions.forEach { region ->
            val extra = when (RegionMatcher.resolveCanonicalKey(region.city)) {
                "tangerang_selatan" -> "tangsel kota tangerang selatan serpong bsd"
                "kota_tangerang" -> "kota tangerang tangerang"
                "kab_tangerang" -> "kabupaten tangerang kab tangerang"
                "jakarta" -> "dki jakarta jakarta selatan barat timur utara pusat jkt"
                else -> ""
            }
            val regionText = "${region.city} ${region.province} $extra".lowercase()
            if (tokens.all { regionText.contains(it) }) {
                matches.add(
                    SearchSuggestionChip(
                        label = "${region.city} (${region.totalCameras})",
                        count = region.totalCameras,
                        target = SearchSuggestionTarget.City(region.city)
                    )
                )
            }
        }

        tollCorridors.forEach { corridor ->
            val corridorText = "${corridor.tollRoadName} tol jalan tol jawa".lowercase()
            if (tokens.all { corridorText.contains(it) }) {
                matches.add(
                    SearchSuggestionChip(
                        label = "${corridor.tollRoadName} (${corridor.totalCameras})",
                        count = corridor.totalCameras,
                        target = SearchSuggestionTarget.TollRoad(corridor.tollRoadName)
                    )
                )
            }
        }

        return matches.take(maxChips)
    }

    private fun buildHaystack(camera: Camera): String {
        val kmWhole = camera.kmMarker?.let { "km ${it.toInt()}" }.orEmpty()
        val kmFormatted = camera.formattedKmBadge().orEmpty().replace('+', ' ')
        val categoryHint = when (camera.category) {
            CameraCategory.TOLL -> "tol jalan tol jawa"
            CameraCategory.STREET -> "jalan arteri atcs"
            CameraCategory.PUBLIC_FACILITY -> "fasilitas publik"
        }
        val regionalSynonyms = RegionMatcher.searchSynonymsFor(camera)
        return buildString {
            append(camera.name.lowercase()).append(' ')
            append(camera.city.lowercase()).append(' ')
            append(camera.province.lowercase()).append(' ')
            append(camera.tollRoadName.orEmpty().lowercase()).append(' ')
            append(camera.sourcePortal.lowercase()).append(' ')
            append(camera.searchAliases.lowercase()).append(' ')
            append(regionalSynonyms).append(' ')
            append(kmWhole).append(' ')
            append(kmFormatted.lowercase()).append(' ')
            append(categoryHint)
        }
    }
}
