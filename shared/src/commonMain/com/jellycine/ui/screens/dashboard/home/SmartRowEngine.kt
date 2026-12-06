package com.jellycine.ui.screens.dashboard.home

import com.jellycine.data.model.*
import com.jellycine.data.repository.*
import kotlin.math.*
import kotlin.random.Random

private const val DynamicRows = 2
private const val PinnedGenreRows = 2
private const val DiscoveryRows = 2
private const val FormatOrEraRows = 2
private const val SeasonalRows = 1
private const val ExploreRows = 2
private const val MaxPerFamily = 2
private const val ExploreFirstPosition = 7
private const val ExploreSecondPosition = 10
private const val FitWeight = 0.55f
private const val EngagementWeight = 0.25f
private const val FreshnessWeight = 0.1f
private const val NoiseWeight = 0.1f
private const val StaleAfterDays = 7
private const val FamilyPenalty = 0.6f
private const val EngagementScale = 4f
private const val EngagementPriorShown = 8f
private const val StatsHalfLifeDays = 14f
private const val FitItems = 20
private const val FavoriteStrength = 1.5f
private const val RewatchStrength = 1.3f
private const val FinishedStrength = 1f
private const val PartialSeriesStrength = 0.7f
private const val PartialMovieStrength = 0.4f
private const val AbandonedStrength = -0.3f
private const val FinishedPercent = 90.0
private const val AbandonedPercent = 25.0
private const val AbandonedAfterDays = 14
private const val RecencyHalfLifeDays = 45f
private const val RecencyFloor = 0.15f
private const val UnknownRecency = 0.5f
private const val AffinitySmoothing = 2f
private const val ConfidenceHalf = 10f
private const val GenreShare = 0.85f
private const val DecadeShare = 0.15f
private const val QualityTasteCut = 0.6f
private const val QualityFloorRating = 5f
private const val QualityRange = 3.5f
private const val UnratedQuality = 0.35f
private const val TopPickGenreCap = 8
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

class SmartRowEntry(val spec: SmartRowSpec, val items: List<BaseItemDto>)

class SmartRowIndex(movies: List<BaseItemDto>, series: List<BaseItemDto>) {
    private val clean = mapOf(true to movies.smartRowTitles(), false to series.smartRowTitles())
    val canonicalSeries: Map<String, BaseItemDto> = series.smartRowCanonical()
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

internal fun List<BaseItemDto>.smartRowCanonical(): Map<String, BaseItemDto> {
    fun key(item: BaseItemDto) = item.name.orEmpty().trim().lowercase() to item.productionYear
    val kept = smartRowTitles().associateBy { key(it) }
    return mapNotNull { item -> item.id?.let { id -> kept[key(item)]?.let { id to it } } }.toMap()
}

class SmartRowTaste(
    private val genres: Map<String, Float>,
    private val decades: Map<String, Float>,
    private val confidence: Float,
    val playedIds: Set<String>,
    val watchedIds: Set<String>,
    val lastMovie: BaseItemDto?,
    val lastSeries: BaseItemDto?
) {
    fun score(item: BaseItemDto): Float {
        val genre = item.genres.orEmpty().map { genres[it] ?: 0f }.takeIf { it.isNotEmpty() }?.average()?.toFloat() ?: 0f
        val decade = item.decade()?.let { decades[it] } ?: 0f
        val quality = item.rating()?.let { ((it - QualityFloorRating) / QualityRange).coerceIn(0f, 1f) } ?: UnratedQuality
        return confidence * (GenreShare * genre + DecadeShare * decade) + (1f - QualityTasteCut * confidence) * quality
    }

    companion object {
        fun from(
            recent: List<BaseItemDto>,
            episodes: List<BaseItemDto>,
            favorites: List<BaseItemDto>,
            playedIds: Set<String>,
            library: List<BaseItemDto>,
            canonicalSeries: Map<String, BaseItemDto>
        ): SmartRowTaste {
            val episodeSeries = episodes
                .mapNotNull { episode ->
                    val id = episode.seriesId ?: return@mapNotNull null
                    (recent.firstOrNull { it.id == id } ?: canonicalSeries[id])?.let { it to episode }
                }
                .groupBy { it.first.id }
                .values
                .map { watched ->
                    val base = watched.first().first
                    base.copy(userData = (base.userData ?: UserItemDataDto()).copy(lastPlayedDate = watched.first().second.userData?.lastPlayedDate))
                }
            val episodeSeriesIds = episodeSeries.mapNotNull { it.id }.toSet()
            val history = (recent.filter { it.id !in episodeSeriesIds } + episodeSeries)
                .sortedByDescending { it.userData?.lastPlayedDate.orEmpty() }
            val unwatchedIds = recent.filter { it.userData?.played != true }.mapNotNull { it.id }.toSet()
            val watchedIds = playedIds - unwatchedIds + recent.filter { it.userData?.played == true }.mapNotNull { it.id }
            val today = currentLocalDate().toEpochDays().toLong()
            val favoriteIds = favorites.mapNotNull { it.id }.toSet()
            val signals = favorites.map { it to FavoriteStrength } +
                history.filter { it.id !in favoriteIds }.map { it to it.watchSignal(today) }
            fun affinity(keys: (BaseItemDto) -> List<String>): Map<String, Float> {
                val libraryCounts = library.flatMap(keys).groupingBy { it }.eachCount()
                val libraryTotal = libraryCounts.values.sum().coerceAtLeast(1).toFloat()
                val watched = mutableMapOf<String, Float>()
                signals.forEach { (item, weight) ->
                    keys(item).forEach { watched[it] = (watched[it] ?: 0f) + weight }
                }
                val watchedTotal = watched.values.filter { it > 0f }.sum()
                return libraryCounts.mapValues { (key, count) ->
                    val libraryShare = count / libraryTotal
                    val userShare = ((watched[key] ?: 0f) + AffinitySmoothing * libraryShare).coerceAtLeast(0f) /
                        (watchedTotal + AffinitySmoothing)
                    (userShare - libraryShare) / (userShare + libraryShare)
                }
            }
            val positives = signals.count { it.second > 0f }
            return SmartRowTaste(
                genres = affinity { it.genres.orEmpty() },
                decades = affinity { listOfNotNull(it.decade()) },
                confidence = positives / (positives + ConfidenceHalf),
                playedIds = playedIds + recent.mapNotNull { it.id },
                watchedIds = watchedIds,
                lastMovie = history.firstOrNull { it.type == "Movie" && it.genres.orEmpty().size >= SeedGenres },
                lastSeries = history.firstOrNull { it.type == "Series" && it.genres.orEmpty().size >= SeedGenres }
            )
        }
    }
}

private fun BaseItemDto.decade(): String? = productionYear?.takeIf { it > 0 }?.let { (it / 10).toString() }

private fun BaseItemDto.watchSignal(today: Long): Float {
    val days = parseScreenTimeDateTime(userData?.lastPlayedDate)?.date?.let { today - it.toEpochDays().toLong() }
    val percent = userData?.playedPercentage ?: 0.0
    val played = userData?.played == true
    val strength = when {
        played && (userData?.playCount ?: 0) > 1 -> RewatchStrength
        played -> FinishedStrength
        type == "Series" -> PartialSeriesStrength
        percent >= FinishedPercent -> FinishedStrength
        percent >= AbandonedPercent -> PartialMovieStrength
        percent > 0.0 && days != null && days >= AbandonedAfterDays -> AbandonedStrength
        else -> 0f
    }
    val recency = days?.let { 0.5f.pow(it.coerceAtLeast(0) / RecencyHalfLifeDays).coerceAtLeast(RecencyFloor) } ?: UnknownRecency
    return strength * recency
}

class SmartRowStats private constructor(
    private val shown: MutableMap<String, Float>,
    private val taps: MutableMap<String, Float>,
    private val last: MutableMap<String, Long>,
    private val before: MutableMap<String, Long>
) {
    var changed = false
        private set

    fun engagement(key: String, day: Long): Float {
        val today = if (last[key] == day) 1f else 0f
        val shownBefore = ((shown[key] ?: 0f) - today).coerceAtLeast(0f) * decay(key, day)
        val rate = ((taps[key] ?: 0f) * decay(key, day) + 1f) / (shownBefore + EngagementPriorShown)
        return (rate * EngagementScale).coerceAtMost(1f)
    }

    fun lastBefore(key: String, day: Long): Long? = if (last[key] == day) before[key] else last[key]

    fun recordShown(key: String, day: Long) {
        if (last[key] == day) return
        val factor = decay(key, day)
        last[key]?.let { before[key] = it }
        shown[key] = (shown[key] ?: 0f) * factor + 1f
        taps[key] = (taps[key] ?: 0f) * factor
        last[key] = day
        changed = true
    }

    fun recordTap(key: String) {
        taps[key] = (taps[key] ?: 0f) + 1f
        changed = true
    }

    private fun decay(key: String, day: Long): Float =
        last[key]?.let { 0.5f.pow((day - it).coerceAtLeast(0) / StatsHalfLifeDays) } ?: 1f

    fun encode(): String {
        changed = false
        return shown.keys.joinToString("\n") { "$it|${shown[it]}|${taps[it] ?: 0f}|${last[it] ?: -1}|${before[it] ?: -1}" }
    }

    companion object {
        fun decode(text: String?): SmartRowStats {
            val stats = SmartRowStats(mutableMapOf(), mutableMapOf(), mutableMapOf(), mutableMapOf())
            text.orEmpty().lines().forEach { line ->
                val parts = line.split('|')
                if (parts.size < 4) return@forEach
                stats.shown[parts[0]] = parts[1].toFloatOrNull() ?: 0f
                stats.taps[parts[0]] = parts[2].toFloatOrNull() ?: 0f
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
        val titleScores = mutableMapOf<String?, Float>()
        fun score(item: BaseItemDto) = titleScores.getOrPut(item.id) { taste.score(item) }
        val rawFit = candidates.associateWith { entry ->
            entry.items.asSequence()
                .filter { it.id !in taste.playedIds }
                .map { score(it) }
                .sortedDescending()
                .take(FitItems)
                .toList()
                .takeIf { it.isNotEmpty() }
                ?.average()?.toFloat() ?: 0f
        }
        val lowest = rawFit.values.minOrNull() ?: 0f
        val spread = ((rawFit.values.maxOrNull() ?: 0f) - lowest).takeIf { it > 0f } ?: 1f
        val fit = rawFit.mapValues { (it.value - lowest) / spread }
        val scores = candidates.associateWith { entry ->
            val last = stats.lastBefore(entry.spec.key, day)
            val fresh = if (last == null || last == day - 1 || day - last >= StaleAfterDays) 1f else 0f
            fit.getValue(entry) * FitWeight +
                stats.engagement(entry.spec.key, day) * EngagementWeight +
                fresh * FreshnessWeight +
                random.nextFloat() * NoiseWeight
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
        take(genreRows, PinnedGenreRows, true) { fit.getValue(it) }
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
            id != null && id !in used && !(hideWatched && id in taste.watchedIds)
        }
        val pool = candidates.flatMap { it.items.take(SmartRowConfig.TopPoolSize) }.distinctBy { it.id }
        val unseen = pool.filter { it.id !in taste.playedIds && eligible(it) && it.passesPersonalFloor() }

        val topPicksAll = unseen
            .sortedByDescending { score(it) }
            .take(SmartRowConfig.ViewAllLimit)
        val leading = mutableMapOf<String?, Int>()
        val (varied, overflow) = topPicksAll.partition { item ->
            val genre = item.genres?.firstOrNull()
            val count = (leading[genre] ?: 0) + 1
            leading[genre] = count
            count <= TopPickGenreCap
        }
        val topPicks = (varied + overflow).take(SmartRowConfig.ItemsPerRow)
        if (topPicks.size >= SmartRowConfig.MinTitlesShown) {
            used += topPicks.mapNotNull { it.id }
            rows += SmartRowUi("taste:top", "top_picks_for_you", topPicks, topPicksAll)
        }
        val seedItem = if (page == SmartRowPage.HOME) taste.lastMovie ?: taste.lastSeries else null
        if (seedItem != null) {
            val seedGenres = seedItem.genres.orEmpty().toSet()
            val similarAll = index.titles(seedItem.type != "Series")
                .filter { it.id != seedItem.id && it.id !in taste.playedIds && it.passesPersonalFloor() }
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
            rows += SmartRowUi(entry.spec.key, entry.spec.id, items, entry.items.filterNot { hideWatched && it.id in taste.watchedIds })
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
        hideWatched: Boolean,
        watched: List<BaseItemDto> = emptyList()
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
        val byId = titles.associateBy { it.id }
        val watchedHits = watched.mapNotNull { byId[it.seriesId ?: it.id] }.distinctBy { it.id }
        val watchedRow = watchedHits.takeIf { it.isNotEmpty() }?.let {
            shownIds += it.map { item -> item.id }
            SmartRowUi("genre:watched", "watched_picks", it, it, argument = genre, idPrefix = idPrefix)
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
        val (themed, plain) = others.partition { it.theme != null }
        val otherRows = (0 until maxOf(themed.size, plain.size))
            .flatMap { listOfNotNull(plain.getOrNull(it), themed.getOrNull(it)) }
            .mapNotNull { spec -> row(spec.key, spec.id, visible.filter { spec.matches(it) }, rotate = true) }
        return listOfNotNull(watchedRow, topRated) + recentRows + otherRows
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
    if (themeMatcher?.containsMatchIn("${item.overview.orEmpty()} ${item.tags.orEmpty().joinToString()}".lowercase()) == false) return false
    if (rating?.let { official !in SmartRowCatalog.ratingSets.getValue(it) } == true) return false
    if (ratingNot?.let { official in SmartRowCatalog.ratingSets.getValue(it) } == true) return false
    return true
}
