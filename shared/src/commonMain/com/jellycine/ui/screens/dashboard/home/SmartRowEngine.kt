package com.jellycine.ui.screens.dashboard.home

import com.jellycine.data.model.*
import com.jellycine.data.repository.currentLocalDate
import kotlin.math.pow
import kotlin.random.Random

private const val PageRows = 14
private const val DynamicRows = 2
private const val PinnedGenreRows = 2
private const val DiscoveryRows = 2
private const val FormatOrEraRows = 2
private const val SeasonalRows = 1
private const val ExploreRows = 2
private const val MaxPerFamily = 2
private const val MinTitlesPerRow = 12
private const val MinTitlesShown = 6
private const val TopPoolSize = 36
private const val PreviewPoolSize = 300
private const val TopSlots = 6
private const val ItemsPerRow = 12
private const val VectorItems = 60
private const val ExploreFirstPosition = 7
private const val ExploreSecondPosition = 10
private const val Stickiness = 0.5f
private const val StaleBonus = 0.5f
private const val StaleAfterDays = 7
private const val Noise = 0.3f
private const val TasteWeight = 0.6f
private const val FamilyPenalty = 0.6f
private const val DeadRowPenalty = 0.5f
private const val DeadRowAfterShown = 4
private const val MaxTaste = 3f
private const val TasteDecay = 0.985f
private const val FavoriteWeight = 1.5f
private const val MinuteTicks = 600_000_000.0
private const val SeedGenres = 2
private const val ViewAllLimit = 60

enum class SmartRowPage(val movies: Boolean, val series: Boolean) {
    HOME(true, true),
    MOVIES(true, false),
    TV_SHOWS(false, true)
}

data class SmartRowUi(
    val key: String,
    val titleId: String,
    val items: List<BaseItemDto>,
    val all: List<BaseItemDto> = items,
    val argument: String? = null,
    val idPrefix: String = ""
) {
    val viewAllId: String get() = (idPrefix + key).hashCode().toString()
}

class SmartRowEntry(val spec: SmartRowSpec, val items: List<BaseItemDto>) {
    val vector: Map<String, Float> = run {
        val counts = items.take(VectorItems).flatMap { it.genres.orEmpty() }.groupingBy { it }.eachCount()
        val total = counts.values.sum().coerceAtLeast(1).toFloat()
        counts.mapValues { it.value / total }
    }
}

class SmartRowIndex(movies: List<BaseItemDto>, series: List<BaseItemDto>) {
    val entries: List<SmartRowEntry>

    init {
        val clean = mapOf(true to movies.smartRowTitles(), false to series.smartRowTitles())
        entries = SmartRowCatalog.rows.filter { it.slot != "page" }.mapNotNull { spec ->
            val hits = clean.getValue(spec.movies).filter { spec.matches(it) }
            if (hits.size >= MinTitlesPerRow) SmartRowEntry(spec, hits) else null
        }
    }
}

internal fun List<BaseItemDto>.smartRowTitles(): List<BaseItemDto> {
    return filter { !it.id.isNullOrBlank() && !it.name.isNullOrBlank() && (it.communityRating ?: 0f) > 0f }
        .filterNot { SmartRowCatalog.junkTitle.containsMatchIn(it.name.orEmpty()) }
        .groupBy { it.name.orEmpty().trim().lowercase() to it.productionYear }
        .values
        .map { versions -> versions.maxBy { it.communityRating ?: 0f } }
        .sortedByDescending { it.communityRating ?: 0f }
}

class SmartRowTaste(
    val genres: Map<String, Float>,
    val playedIds: Set<String>,
    val lastMovie: BaseItemDto?,
    val lastSeries: BaseItemDto?
) {
    companion object {
        fun from(
            history: List<BaseItemDto>,
            favorites: List<BaseItemDto>,
            playedIds: Set<String>
        ): SmartRowTaste {
            val weights = mutableMapOf<String, Float>()
            history.forEachIndexed { rank, item ->
                val weight = TasteDecay.pow(rank)
                item.genres.orEmpty().forEach { weights[it] = (weights[it] ?: 0f) + weight }
            }
            favorites.forEach { item ->
                item.genres.orEmpty().forEach { weights[it] = (weights[it] ?: 0f) + FavoriteWeight }
            }
            val peak = weights.values.maxOrNull() ?: 0f
            val scale = if (peak > 0f) MaxTaste / peak else 0f
            return SmartRowTaste(
                genres = weights.mapValues { it.value * scale },
                playedIds = playedIds + history.mapNotNull { it.id },
                lastMovie = history.firstOrNull { it.type == "Movie" && it.genres.orEmpty().size >= SeedGenres },
                lastSeries = history.firstOrNull { it.type == "Series" && it.genres.orEmpty().size >= SeedGenres }
            )
        }
    }
}

class SmartRowStats private constructor(
    private val shown: MutableMap<String, Int>,
    private val taps: MutableMap<String, Int>,
    private val last: MutableMap<String, Long>,
    private val before: MutableMap<String, Long>
) {
    var changed = false
        private set

    fun shownBefore(key: String, day: Long): Int = (shown[key] ?: 0) - if (last[key] == day) 1 else 0
    fun taps(key: String) = taps[key] ?: 0
    fun lastBefore(key: String, day: Long): Long? = if (last[key] == day) before[key] else last[key]

    fun recordShown(key: String, day: Long) {
        if (last[key] == day) return
        last[key]?.let { before[key] = it }
        shown[key] = (shown[key] ?: 0) + 1
        last[key] = day
        changed = true
    }

    fun recordTap(key: String) {
        taps[key] = taps(key) + 1
        changed = true
    }

    fun encode(): String {
        changed = false
        return shown.keys.joinToString("\n") { "$it|${shown[it]}|${taps(it)}|${last[it] ?: -1}|${before[it] ?: -1}" }
    }

    companion object {
        fun decode(text: String?): SmartRowStats {
            val stats = SmartRowStats(mutableMapOf(), mutableMapOf(), mutableMapOf(), mutableMapOf())
            text.orEmpty().lines().forEach { line ->
                val parts = line.split('|')
                if (parts.size < 4) return@forEach
                stats.shown[parts[0]] = parts[1].toIntOrNull() ?: 0
                stats.taps[parts[0]] = parts[2].toIntOrNull() ?: 0
                parts[3].toLongOrNull()?.takeIf { it >= 0 }?.let { stats.last[parts[0]] = it }
                parts.getOrNull(4)?.toLongOrNull()?.takeIf { it >= 0 }?.let { stats.before[parts[0]] = it }
            }
            return stats
        }
    }
}

object SmartRowEngine {
    fun page(
        index: SmartRowIndex,
        page: SmartRowPage,
        taste: SmartRowTaste,
        stats: SmartRowStats,
        day: Long,
        hideWatched: Boolean
    ): List<SmartRowUi> {
        val random = Random("${page.name}-$day".hashCode())
        val month = monthOfEpochDay(day)
        val candidates = index.entries.filter {
            (if (it.spec.movies) page.movies else page.series) &&
                (it.spec.slot != "seasonal" || month in it.spec.months)
        }
        val affinity = candidates.associateWith { entry ->
            entry.vector.entries.sumOf { (taste.genres[it.key] ?: 0f).toDouble() * it.value }.toFloat()
        }
        val scores = candidates.associateWith { entry ->
            val shown = stats.shownBefore(entry.spec.key, day)
            val last = stats.lastBefore(entry.spec.key, day)
            val sticky = if (last == day - 1) Stickiness else 0f
            val fresh = if (last == null || day - last >= StaleAfterDays) StaleBonus else 0f
            val dead = if (shown > DeadRowAfterShown && stats.taps(entry.spec.key) == 0) {
                -DeadRowPenalty * (shown - DeadRowAfterShown)
            } else 0f
            affinity.getValue(entry) * TasteWeight + sticky + fresh + dead + random.nextFloat() * Noise
        }

        val chosen = mutableListOf<SmartRowEntry>()
        val families = mutableMapOf<String, Int>()
        fun take(pool: List<SmartRowEntry>, count: Int, capFamily: Boolean, key: (SmartRowEntry) -> Float) {
            var taken = 0
            for (entry in pool.sortedByDescending(key)) {
                if (taken == count) break
                if (entry in chosen || (capFamily && (families[entry.spec.family] ?: 0) >= MaxPerFamily)) continue
                chosen += entry
                families[entry.spec.family] = (families[entry.spec.family] ?: 0) + 1
                taken++
            }
        }

        val genreRows = candidates.filter { it.spec.slot == "genre" }
        take(genreRows, PinnedGenreRows, true) { affinity.getValue(it) }
        val pinned = chosen.toList()
        take(candidates.filter { it.spec.slot == "discovery" }, DiscoveryRows, false) { scores.getValue(it) }
        take(candidates.filter { it.spec.slot == "format" || it.spec.slot == "era" }, FormatOrEraRows, false) { scores.getValue(it) }
        take(candidates.filter { it.spec.slot == "seasonal" }, SeasonalRows, false) { scores.getValue(it) }
        repeat(PageRows - DynamicRows - ExploreRows - chosen.size) {
            val best = genreRows
                .filter { it !in chosen }
                .maxByOrNull { scores.getValue(it) * FamilyPenalty.pow(families[it.spec.family] ?: 0) }
                ?: return@repeat
            chosen += best
            families[best.spec.family] = (families[best.spec.family] ?: 0) + 1
        }

        val lowPool = candidates
            .filter { it !in chosen }
            .sortedBy { scores.getValue(it) }
            .take((candidates.size / 2).coerceAtLeast(ExploreRows))
            .toMutableList()
        val explore = List(ExploreRows.coerceAtMost(lowPool.size)) { lowPool.removeAt(random.nextInt(lowPool.size)) }
        val ordered = (pinned + chosen.filter { it !in pinned }.sortedByDescending { scores.getValue(it) }).toMutableList()
        listOf(ExploreFirstPosition, ExploreSecondPosition).zip(explore).forEach { (position, entry) ->
            ordered.add(position.coerceAtMost(ordered.size), entry)
        }

        val used = mutableSetOf<String>()
        val rows = mutableListOf<SmartRowUi>()
        val eligible = { item: BaseItemDto ->
            val id = item.id
            id != null && id !in used && !(hideWatched && item.userData?.played == true)
        }
        val pool = candidates.flatMap { it.items.take(TopPoolSize) }.distinctBy { it.id }
        val unseen = pool.filter { it.id !in taste.playedIds && eligible(it) }

        val topPicksAll = unseen
            .sortedByDescending { item -> item.genres.orEmpty().sumOf { (taste.genres[it] ?: 0f).toDouble() } + (item.communityRating ?: 0f) * 0.1 }
            .take(ViewAllLimit)
        val topPicks = topPicksAll.take(ItemsPerRow)
        if (topPicks.size >= MinTitlesShown) {
            used += topPicks.mapNotNull { it.id }
            rows += SmartRowUi("taste:top", "top_picks_for_you", topPicks, topPicksAll)
        }
        val seedItem = if (page == SmartRowPage.HOME) taste.lastMovie ?: taste.lastSeries else null
        if (seedItem != null) {
            val seedGenres = seedItem.genres.orEmpty().toSet()
            val similar = unseen
                .filter { it.id != seedItem.id && it.id !in used && (it.type == "Series") == (seedItem.type == "Series") }
                .filter { candidate -> candidate.genres.orEmpty().count { it in seedGenres } >= SeedGenres }
                .sortedByDescending { it.communityRating ?: 0f }
                .take(ItemsPerRow)
            if (similar.size >= MinTitlesShown) {
                used += similar.mapNotNull { it.id }
                rows += SmartRowUi("taste:because", "because_you_watched", similar, argument = seedItem.name.orEmpty())
            }
        }

        ordered.forEach { entry ->
            val items = entry.items.preview(Random("${entry.spec.id}-$day".hashCode()), eligible)
            if (items.size < MinTitlesShown) return@forEach
            used += items.mapNotNull { it.id }
            stats.recordShown(entry.spec.key, day)
            rows += SmartRowUi(entry.spec.key, entry.spec.id, items, entry.items.filterNot { hideWatched && it.userData?.played == true })
        }
        return rows
    }

    private fun monthOfEpochDay(day: Long): Int {
        val shifted = day + 719468L
        val era = shifted.floorDiv(146097L)
        val dayOfEra = shifted - era * 146097L
        val yearOfEra = (dayOfEra - dayOfEra / 1460L + dayOfEra / 36524L - dayOfEra / 146096L) / 365L
        val dayOfYear = dayOfEra - (365L * yearOfEra + yearOfEra / 4L - yearOfEra / 100L)
        val monthIndex = (5L * dayOfYear + 2L) / 153L
        return (if (monthIndex < 10L) monthIndex + 3L else monthIndex - 9L).toInt()
    }

    fun genreRows(
        libraryId: String,
        genre: String,
        titles: List<BaseItemDto>,
        movies: Boolean,
        hideWatched: Boolean
    ): List<SmartRowUi> {
        val visible = titles.smartRowTitles().filterNot { hideWatched && it.userData?.played == true }
        val idPrefix = "$libraryId:$genre"
        val shownIds = mutableSetOf<String?>()
        val today = currentLocalDate()
        fun row(key: String, titleId: String, hits: List<BaseItemDto>, rotate: Boolean = false): SmartRowUi? {
            val unshown = { item: BaseItemDto -> item.id !in shownIds }
            val items = if (rotate) {
                hits.preview(Random("$idPrefix$key-$today".hashCode()), unshown)
            } else {
                hits.filter(unshown).take(ItemsPerRow)
            }
            if (items.size < MinTitlesShown) return null
            shownIds += items.map { it.id }
            return SmartRowUi(key, titleId, items, hits, idPrefix = idPrefix)
        }
        val topRated = row("genre:top", "library_top_rated", visible)
        val month = today.month.ordinal + 1
        val (recent, others) = SmartRowCatalog.rows
            .filter { spec ->
                spec.movies == movies &&
                    (if (spec.pages.isEmpty()) listOf(genre) in spec.groups else genre in spec.pages) &&
                    (spec.months.isEmpty() || month in spec.months)
            }
            .partition { it.id.startsWith("recent_") }
        val newest = visible.sortedWith(compareByDescending<BaseItemDto> { it.productionYear }.thenByDescending { it.premiereDate })
        val recentRows = recent.mapNotNull { spec -> row(spec.key, spec.id, newest.filter { spec.matches(it) }) }
        val otherRows = others.mapNotNull { spec -> row(spec.key, spec.id, visible.filter { spec.matches(it) }, rotate = true) }
        return listOfNotNull(topRated) + recentRows + otherRows
    }
}

private fun List<BaseItemDto>.preview(random: Random, eligible: (BaseItemDto) -> Boolean): List<BaseItemDto> {
    val top = take(TopPoolSize).shuffled(random).filter(eligible)
    val rest = drop(TopPoolSize).take(PreviewPoolSize - TopPoolSize).shuffled(random).filter(eligible)
    val restSlots = ItemsPerRow - TopSlots
    val picked = top.take(TopSlots) + rest.take(restSlots)
    val fill = (top.drop(TopSlots) + rest.drop(restSlots)).take(ItemsPerRow - picked.size)
    return (picked + fill).shuffled(random)
}

internal fun SmartRowSpec.matches(item: BaseItemDto): Boolean {
    val genres = item.genres.orEmpty().toSet()
    val score = item.communityRating ?: 0f
    val year = item.productionYear ?: 0
    val minutes = (item.runTimeTicks ?: 0L) / MinuteTicks
    val episodes = item.recursiveItemCount ?: 0
    val official = item.officialRating
    if (score < minRating || maxRating?.let { score > it } == true) return false
    if (yearFrom?.let { year < it } == true) return false
    if (yearTo?.let { year !in 1..it } == true) return false
    if (minMinutes?.let { minutes < it } == true) return false
    if (maxMinutes?.let { minutes <= 0.0 || minutes > it } == true) return false
    if (minEpisodes?.let { episodes < it } == true) return false
    if (maxEpisodes?.let { episodes !in 1..it } == true) return false
    if (minSeasons?.let { (item.childCount ?: 0) < it } == true) return false
    if (scripted && genres.any { it in SmartRowCatalog.notScripted }) return false
    if (genres.any { it in excluded }) return false
    if (groups.any { group -> genres.none { it in group } }) return false
    if (atLeastCount > 0 && genres.count { it in atLeast } < atLeastCount) return false
    if (nameMatcher?.containsMatchIn(item.name.orEmpty().lowercase()) == false) return false
    if (rating?.let { official !in SmartRowCatalog.ratingSets.getValue(it) } == true) return false
    if (ratingNot?.let { official in SmartRowCatalog.ratingSets.getValue(it) } == true) return false
    return true
}
