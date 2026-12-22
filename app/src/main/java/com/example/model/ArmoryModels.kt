package com.example.model

data class ArmorPiece(
    val name: String,
    val slot: String,
    val material: String,
    val colorHex: String
)

data class ScrapedImageCandidate(
    val url: String,
    val label: String
)

enum class ArmoryFilter(val label: String) {
    ALL("All"),
    MEDIEVAL("Medieval"),
    GOTHIC("Gothic"),
    FANTASY("Fantasy"),
    CYBERPUNK("Cyberpunk"),
    CUSTOM("Other")
}

data class CollectedArmoryItem(
    val id: String,
    val title: String,
    val styleTag: String,
    val category: String,
    val sourceLabel: String,
    val summary: String,
    val calloutPrompt: String,
    val paletteHexes: List<String>,
    val pieces: List<ArmorPiece>,
    val thumbnailPath: String,
    val createdAtMs: Long
) {
    fun matchesFilter(filter: ArmoryFilter): Boolean {
        if (filter == ArmoryFilter.ALL) return true
        val haystack = "$category $styleTag $title".lowercase()
        return when (filter) {
            ArmoryFilter.ALL -> true
            ArmoryFilter.MEDIEVAL -> haystack.contains("medieval") || haystack.contains("knight") || haystack.contains("crusader") || haystack.contains("plate")
            ArmoryFilter.GOTHIC -> haystack.contains("goth") || haystack.contains("vampire") || haystack.contains("victorian") || haystack.contains("cathedral")
            ArmoryFilter.FANTASY -> haystack.contains("fantasy") || haystack.contains("elv") || haystack.contains("angel") || haystack.contains("witch") || haystack.contains("paladin")
            ArmoryFilter.CYBERPUNK -> haystack.contains("cyber") || haystack.contains("chrome") || haystack.contains("tech") || haystack.contains("futur") || haystack.contains("sci-fi")
            ArmoryFilter.CUSTOM -> !matchesFilter(ArmoryFilter.MEDIEVAL) &&
                !matchesFilter(ArmoryFilter.GOTHIC) &&
                !matchesFilter(ArmoryFilter.FANTASY) &&
                !matchesFilter(ArmoryFilter.CYBERPUNK)
        }
    }
}

sealed interface ScrapeResult {
    data class DirectImage(val url: String, val bitmap: android.graphics.Bitmap) : ScrapeResult
    data class WebPageImages(val pageUrl: String, val candidates: List<ScrapedImageCandidate>) : ScrapeResult
}
