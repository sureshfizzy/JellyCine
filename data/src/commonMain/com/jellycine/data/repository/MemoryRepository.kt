package com.jellycine.data.repository

import com.jellycine.data.model.BaseItemDto
import kotlin.math.exp
import kotlin.math.ln
import kotlinx.datetime.*

private const val TOP_COUNT = 4
private const val PICKS_LIMIT = 12
private const val SERIES_BONUS = 0.25
private const val DAY_PART_MIN_WATCHES = 5

/** A watched title with the moment it was last played. */
data class PlayedEntry(val item: BaseItemDto, val dateTime: LocalDateTime) {
    val date: LocalDate get() = dateTime.date
}

enum class DayPart { MORNING, AFTERNOON, EVENING, NIGHT }

enum class TasteRange(val days: Int?, val fadeDays: Double) {
    MONTH(30, 30.0),
    YEAR(365, 90.0),
    ALL(null, 365.0)
}

data class TasteSummary(
    val genres: List<Pair<String, Float>>,
    val picks: Map<String, List<BaseItemDto>>,
    val busiestDayPart: DayPart?,
    val titleCount: Int
)

fun List<BaseItemDto>.toPlayedEntries(): List<PlayedEntry> = mapNotNull { item ->
    parseScreenTimeDateTime(item.userData?.lastPlayedDate)?.let { PlayedEntry(item, it) }
}

fun findOnThisDay(history: List<PlayedEntry>, today: LocalDate): List<PlayedEntry> =
    history
        .filter { it.date.month == today.month && it.date.day == today.day && it.date.year < today.year }
        .sortedWith(
            compareByDescending<PlayedEntry> { it.date.year }
                .thenBy { it.item.type != "Movie" }
                .thenByDescending { it.item.runMinutes() }
        )
        .distinctBy { it.date.year }

fun buildTasteSummary(
    allHistory: List<PlayedEntry>,
    today: LocalDate,
    series: Map<String, BaseItemDto> = emptyMap()
): Map<TasteRange, TasteSummary?> =
    TasteRange.entries.associateWith { range ->
        val history = allHistory.filter { entry -> range.days?.let { entry.date.daysUntil(today) <= it } ?: true }
        val fadeDays = range.fadeDays

        fun PlayedEntry.genres(): List<String> =
            item.genres.orEmpty().ifEmpty { item.seriesId?.let { series[it]?.genres }.orEmpty() }

        val weighted = history.groupBy { it.item.seriesId ?: it.item.id }.values.map { group ->
            val scored = group.map { entry ->
                val data = entry.item.userData
                val seriesFavorite = entry.item.seriesId?.let { series[it]?.userData?.isFavorite } == true
                val favorite = if (data?.isFavorite == true || seriesFavorite) 0.5 else 0.0
                val replay = if ((data?.playCount ?: 0) > 1) 0.3 else 0.0
                val age = entry.date.daysUntil(today).coerceAtLeast(0)
                val length = entry.item.runMinutes().takeIf { it > 0 }?.let { (it / 90.0).coerceIn(0.6, 1.5) } ?: 1.0
                entry to exp(-age / fadeDays) * (1.0 + favorite + replay) * length
            }
            val best = scored.maxBy { it.second }
            best.first to best.second * (1.0 + SERIES_BONUS * ln(group.size.toDouble()))
        }.sortedByDescending { it.second }

        val genreWeights = weighted
            .flatMap { (entry, weight) -> entry.genres().map { it to weight } }
            .groupBy({ it.first }, { it.second })
            .mapValues { it.value.sum() }
        val total = genreWeights.values.sum()
        if (total <= 0.0) return@associateWith null

        val genres = genreWeights.entries.sortedByDescending { it.value }.take(TOP_COUNT)
            .map { it.key to (it.value / total).toFloat() }

        TasteSummary(
            genres = genres,
            picks = genres.associate { (genre, _) ->
                genre to weighted.map { it.first }.filter { genre in it.genres() }.map { it.item }.take(PICKS_LIMIT)
            },
            busiestDayPart = findBusiestDayPart(history),
            titleCount = weighted.size
        )
    }

private fun findBusiestDayPart(history: List<PlayedEntry>): DayPart? {
    if (history.size < DAY_PART_MIN_WATCHES) return null
    val counts = buildPeakHours(history.map { it.item }).map { it.count }
    val peak = counts.max()
    return DayPart.entries.filterIndexed { index, _ -> counts[index] == peak }.singleOrNull()
}
