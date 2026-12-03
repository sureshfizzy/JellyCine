package com.jellycine.ui.screens.dashboard.home

import com.jellycine.data.model.*
import com.jellycine.data.repository.currentLocalDate
import kotlin.math.*
import kotlin.random.Random

private const val DynamicRows = 2
private const val PinnedGenreRows = 2
private const val DiscoveryRows = 2
private const val FormatOrEraRows = 2
private const val SeasonalRows = 1
private const val ExploreRows = 2
private const val MaxPerFamily = 2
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

internal object SmartRowConfig {
    const val PageRows = 14
    const val ItemsPerRow = 20
    const val TopSlots = 10
    const val DiscoverySlots = ItemsPerRow - TopSlots
    const val TopPoolSize = 36
    const val MinTitlesPerRow = 8
    const val MinTitlesShown = 6
    const val ViewAllLimit = 100
    const val PersonalRatingFloor = 5f
    const val NeutralRating = 5f
}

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
    private val clean = mapOf(true to movies.smartRowTitles(), false to series.smartRowTitles())
    val entries: List<SmartRowEntry> = SmartRowCatalog.rows.filter { it.slot != "page" }.mapNotNull { spec ->
        val hits = titles(spec.movies).filter { spec.matches(it) }
        if (hits.size >= SmartRowConfig.MinTitlesPerRow) SmartRowEntry(spec, hits) else null
    }

    fun titles(movies: Boolean): List<BaseItemDto> = clean.getValue(movies)
}

internal fun BaseItemDto.rating(): Float? = communityRating?.takeIf { it > 0f }

internal fun List<BaseItemDto>.smartRowTitles(): List<BaseItemDto> {
    return filter { !it.id.isNullOrBlank() && !it.name.isNullOrBlank() }
        .filterNot { SmartRowCatalog.junkTitle.containsMatchIn(it.name.orEmpty()) }
        .groupBy { it.name.orEmpty().trim().lowercase() to it.productionYear }
        .values
        .map { versions -> versions.maxWith(compareBy { it.rating() }) }
        .sortedWith(compareByDescending { it.rating() })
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
        repeat(SmartRowConfig.PageRows - DynamicRows - ExploreRows - chosen.size) {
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
        val pool = candidates.flatMap { it.items.take(SmartRowConfig.TopPoolSize) }.distinctBy { it.id }
        val unseen = pool.filter { it.id !in taste.playedIds && eligible(it) && it.passesPersonalFloor() }

        val topPicksAll = unseen
            .sortedByDescending { item -> item.genres.orEmpty().sumOf { (taste.genres[it] ?: 0f).toDouble() } + (item.rating() ?: SmartRowConfig.NeutralRating) * 0.1 }
            .take(SmartRowConfig.ViewAllLimit)
        val topPicks = topPicksAll.take(SmartRowConfig.ItemsPerRow)
        if (topPicks.size >= SmartRowConfig.MinTitlesShown) {
            used += topPicks.mapNotNull { it.id }
            rows += SmartRowUi("taste:top", "top_picks_for_you", topPicks, topPicksAll)
        }
        val seedItem = if (page == SmartRowPage.HOME) taste.lastMovie ?: taste.lastSeries else null
        if (seedItem != null) {
            val seedGenres = seedItem.genres.orEmpty().toSet()
            val similarAll = index.titles(seedItem.type != "Series")
                .filter { it.id != seedItem.id && it.id !in taste.playedIds && it.userData?.played != true && it.passesPersonalFloor() }
                .filter { candidate -> candidate.genres.orEmpty().count { it in seedGenres } >= SeedGenres }
                .take(SmartRowConfig.ViewAllLimit)
            val similar = similarAll.filter(eligible).take(SmartRowConfig.ItemsPerRow)
            if (similar.size >= SmartRowConfig.MinTitlesShown) {
                used += similar.mapNotNull { it.id }
                rows += SmartRowUi("taste:because", "because_you_watched", similar, similarAll, argument = seedItem.name.orEmpty())
            }
        }

        val previews = mutableMapOf<SmartRowEntry, List<BaseItemDto>>()
        fun fill(entry: SmartRowEntry): Boolean {
            val items = entry.items.preview(Random("${entry.spec.id}-$day".hashCode()), eligible)
            if (items.size < SmartRowConfig.MinTitlesShown) return false
            used += items.mapNotNull { it.id }
            previews[entry] = items
            return true
        }
        val fillOrder = pinned + ordered.filter { it !in pinned }.sortedBy { it.items.size }
        val unfilled = fillOrder.filterNot { fill(it) }.toSet()
        val backups = candidates
            .filter { it !in ordered && it.spec.slot != "seasonal" }
            .sortedByDescending { scores.getValue(it) }
            .iterator()
        ordered.indices.filter { ordered[it] in unfilled }.forEach { position ->
            while (backups.hasNext()) {
                val backup = backups.next()
                if (fill(backup)) {
                    ordered[position] = backup
                    break
                }
            }
        }

        ordered.forEach { entry ->
            val items = previews[entry] ?: return@forEach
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
                hits.filter(unshown).take(SmartRowConfig.ItemsPerRow)
            }
            if (items.size < SmartRowConfig.MinTitlesShown) return null
            shownIds += items.map { it.id }
            return SmartRowUi(key, titleId, items, hits, idPrefix = idPrefix)
        }
        val topRated = row("genre:top", "library_top_rated", visible.filter { it.rating() != null })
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

private fun BaseItemDto.passesPersonalFloor(): Boolean = rating()?.let { it >= SmartRowConfig.PersonalRatingFloor } != false

private fun List<BaseItemDto>.preview(random: Random, eligible: (BaseItemDto) -> Boolean): List<BaseItemDto> {
    val open = filter(eligible)
    val top = open.take(SmartRowConfig.TopPoolSize).shuffled(random)
    val rest = open.drop(SmartRowConfig.TopPoolSize).weightedOrder(random)
    val picked = top.take(SmartRowConfig.TopSlots) + rest.take(SmartRowConfig.DiscoverySlots)
    val fill = (top.drop(SmartRowConfig.TopSlots) + rest.drop(SmartRowConfig.DiscoverySlots))
        .take(SmartRowConfig.ItemsPerRow - picked.size)
    return (picked + fill).shuffled(random)
}

private fun List<BaseItemDto>.weightedOrder(random: Random): List<BaseItemDto> {
    return map { item ->
        val weight = (item.rating() ?: SmartRowConfig.NeutralRating).toDouble().pow(2)
        item to ln(1.0 - random.nextDouble()) / weight
    }.sortedByDescending { it.second }.map { it.first }
}

internal fun SmartRowSpec.matches(item: BaseItemDto): Boolean {
    val genres = item.genres.orEmpty().toSet()
    val score = item.rating()
    val year = item.productionYear ?: 0
    val minutes = (item.runTimeTicks ?: 0L) / MinuteTicks
    val episodes = item.recursiveItemCount ?: 0
    val official = item.officialRating
    if (minRating?.let { score == null || score < it } == true) return false
    if (maxRating?.let { score == null || score > it } == true) return false
    if (ratingFloor?.let { score != null && score < it } == true) return false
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
