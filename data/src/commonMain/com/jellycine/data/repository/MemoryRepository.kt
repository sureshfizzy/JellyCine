package com.jellycine.data.repository

import com.jellycine.data.model.BaseItemDto
import kotlin.math.exp
import kotlinx.datetime.*

private const val TASTE_FADE_DAYS = 90.0
const val REWATCH_MIN_YEARS = 2
private const val REWATCH_MIN_AGE_DAYS = REWATCH_MIN_YEARS * 365
private const val REWATCH_LIMIT = 12
private const val TOP_COUNT = 4
private const val DAY_PART_MIN_WATCHES = 5

/** A watched title with the moment it was last played. */
data class PlayedEntry(val item: BaseItemDto, val dateTime: LocalDateTime) {
    val date: LocalDate get() = dateTime.date
}

enum class DayPart { MORNING, AFTERNOON, EVENING, NIGHT }

data class TasteSummary(
    val genres: List<Pair<String, Float>>,
    val favoriteDecade: Int?,
    val busiestDayPart: DayPart?,
    val shapedBy: List<BaseItemDto>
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

fun findRewatchCandidates(history: List<PlayedEntry>, today: LocalDate): List<PlayedEntry> =
    history
        .filter { it.item.type == "Movie" && it.date.daysUntil(today) >= REWATCH_MIN_AGE_DAYS }
        .filter { it.item.userData?.isFavorite == true || (it.item.userData?.playCount ?: 0) > 1 }
        .sortedBy { it.date }
        .take(REWATCH_LIMIT)

fun buildTasteSummary(history: List<PlayedEntry>, today: LocalDate): TasteSummary? {
    val weighted = history.map { entry ->
        val data = entry.item.userData
        val favorite = if (data?.isFavorite == true) 0.5 else 0.0
        val replay = if ((data?.playCount ?: 0) > 1) 0.3 else 0.0
        val age = entry.date.daysUntil(today).coerceAtLeast(0)
        entry to exp(-age / TASTE_FADE_DAYS) * (1.0 + favorite + replay)
    }.sortedByDescending { it.second }

    val genreWeights = weighted
        .flatMap { (entry, weight) -> entry.item.genres.orEmpty().map { it to weight } }
        .groupBy({ it.first }, { it.second })
        .mapValues { it.value.sum() }
    val total = genreWeights.values.sum()
    if (total <= 0.0) return null

    val genres = genreWeights.entries.sortedByDescending { it.value }.take(TOP_COUNT)
        .map { it.key to (it.value / total).toFloat() }

    return TasteSummary(
        genres = genres,
        favoriteDecade = history.mapNotNull { entry -> entry.item.productionYear?.let { it / 10 * 10 } }
            .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key,
        busiestDayPart = findBusiestDayPart(history),
        shapedBy = weighted.map { it.first.item }
            .filter { genres.first().first in it.genres.orEmpty() }
            .distinctBy { it.seriesId ?: it.id }
            .take(TOP_COUNT)
    )
}

private fun findBusiestDayPart(history: List<PlayedEntry>): DayPart? {
    if (history.size < DAY_PART_MIN_WATCHES) return null
    val counts = buildPeakHours(history.map { it.item }).map { it.count }
    val peak = counts.max()
    return DayPart.entries.filterIndexed { index, _ -> counts[index] == peak }.singleOrNull()
}
