package com.jellycine.data.model

import com.jellycine.data.repository.currentLocalDate

data class SmartRowSpec(
    val movies: Boolean,
    val id: String,
    val family: String,
    val slot: String,
    val groups: List<List<String>> = emptyList(),
    val atLeast: List<String> = emptyList(),
    val atLeastCount: Int = 0,
    val excluded: List<String> = emptyList(),
    val rating: String? = null,
    val ratingNot: String? = null,
    val minRating: Float? = null,
    val ratingFloor: Float? = null,
    val maxRating: Float? = null,
    val yearFrom: Int? = null,
    val yearTo: Int? = null,
    val minMinutes: Int? = null,
    val maxMinutes: Int? = null,
    val minEpisodes: Int? = null,
    val maxEpisodes: Int? = null,
    val minSeasons: Int? = null,
    val nameRegex: String? = null,
    val theme: String? = null,
    val scripted: Boolean = false,
    val months: List<Int> = emptyList(),
    val pages: List<String> = emptyList()
) {
    val key: String get() = (if (movies) "M:" else "S:") + id
    val nameMatcher: Regex? = nameRegex?.let { Regex(it) }
    val themeMatcher: Regex? = theme?.let { Regex(it) }
}

object SmartRowCatalog {
    val ratingSets: Map<String, Set<String>> = mapOf(
        "MAT" to setOf("R", "NC-17", "TV-MA", "18", "16"),
        "SAFE" to setOf("G", "PG", "TV-Y", "TV-Y7", "TV-G", "TV-PG"),
        "FAM" to setOf("G", "PG", "PG-13", "TV-G", "TV-PG", "TV-14", "TV-Y", "TV-Y7"),
        "LIGHT" to setOf("PG", "PG-13", "TV-PG", "TV-14"),
        "PG13" to setOf("PG-13", "PG"),
        "MATPG13" to setOf("R", "NC-17", "TV-MA", "18", "16", "PG-13", "PG"),
        "MATTV14" to setOf("R", "NC-17", "TV-MA", "18", "16", "TV-14"),
        "TV14" to setOf("TV-14"),
        "NC17" to setOf("NC-17")
    )

    val notScripted: Set<String> = setOf("Reality", "Game Show", "Talk Show", "News", "Food", "Travel", "Documentary", "Music")

    val junkTitle = Regex("extended look|\\btrailer$|\\blive (from|at|in)\\b|in concert|stand-?up|tribute|behind the scenes|making of|setlist|(world|comedy|concert) tour|[:|].*\\btour($| \\|| at\\b)|request hour|\\brecap\\b|reunion special|\\bspecial$", RegexOption.IGNORE_CASE)

    private val thisYear = currentLocalDate().year

    val rows: List<SmartRowSpec> = movieRows(thisYear) + showRows(thisYear)
}
