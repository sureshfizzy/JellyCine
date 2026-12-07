package com.jellycine.ui.screens.dashboard.home

import com.jellycine.data.model.*
import com.jellycine.data.repository.MediaRepository
import com.jellycine.data.util.*
import com.jellycine.playback.*
import com.jellycine.resources.*
import kotlinx.coroutines.*

class SmartRowLoader(
    private val mediaRepository: MediaRepository,
    savedStats: String?,
    private val libraryId: String? = null,
    private val saveStats: (String) -> Unit
) {
    private val stats = SmartRowStats.decode(savedStats)
    private var index: SmartRowIndex? = null
    private var taste: SmartRowTaste? = null
    private var tasteEvent: UserDataRefreshEvent? = null

    private class TasteSources(
        val history: Deferred<List<BaseItemDto>>,
        val episodes: Deferred<List<BaseItemDto>>,
        val favorites: Deferred<List<BaseItemDto>>
    )

    suspend fun load(page: SmartRowPage, hideWatched: Boolean, onPartial: (List<SmartRowUi>) -> Unit = {}): List<SmartRowUi> = coroutineScope {
        val event = UserDataRefreshSignals.refreshEvent.value
        val sources = if (taste != null && event == tasteEvent) null else TasteSources(
            async { mediaRepository.getSmartRowHistory().getOrNull().orEmpty() },
            async { mediaRepository.getSmartRowEpisodeHistory().getOrNull().orEmpty() },
            async { mediaRepository.getSmartRowFavorites().getOrNull().orEmpty() }
        )
        val readyIndex = index
            ?: loadIndex { partial -> onPartial(rows(partial, page, hideWatched, sources, event, final = false)) }?.also { index = it }
            ?: return@coroutineScope emptyList()
        rows(readyIndex, page, hideWatched, sources, event, final = true)
    }

    private suspend fun rows(
        readyIndex: SmartRowIndex,
        page: SmartRowPage,
        hideWatched: Boolean,
        sources: TasteSources?,
        event: UserDataRefreshEvent?,
        final: Boolean
    ): List<SmartRowUi> {
        val readyTaste = taste?.takeIf { event == tasteEvent } ?: run {
            val played = readyIndex.entries.flatMap { it.items }.filter { it.userData?.played == true }.mapNotNull { it.id }.toSet()
            val library = readyIndex.titles(true) + readyIndex.titles(false)
            SmartRowTaste.from(sources!!.history.await(), sources.episodes.await(), sources.favorites.await(), played, library, readyIndex.canonicalSeries)
        }.also {
            if (final) {
                taste = it
                tasteEvent = event
            }
        }
        val pageRows = withContext(Dispatchers.Default) {
            SmartRowEngine.page(
                index = readyIndex,
                page = page,
                taste = readyTaste,
                stats = stats,
                day = currentTimeMillis() / MillisPerDay,
                hideWatched = hideWatched
            )
        }
        val rows = libraryId?.let { id -> pageRows.map { it.copy(idPrefix = id) } } ?: pageRows
        rows.forEach { SmartRowRegistry.put(it.viewAllId, it.all) }
        if (libraryId == null && final) {
            SmartRowRegistry.putPage(page, rows)
            if (rows.isNotEmpty()) {
                mediaRepository.persistHomeSnapshot(
                    smartRows = mapOf(page.name to rows.map { SmartRowData(it.key, it.titleId, it.items, it.argument) })
                )
            }
        }
        if (stats.changed) saveStats(stats.encode())
        return rows
    }

    private suspend fun loadIndex(onPartial: suspend (SmartRowIndex) -> Unit): SmartRowIndex? = coroutineScope {
        val firstMovies = CompletableDeferred<List<BaseItemDto>>()
        val firstSeries = CompletableDeferred<List<BaseItemDto>>()
        val movies = async {
            mediaRepository.getSmartRowCandidates("Movie", libraryId, onFirstPage = { firstMovies.complete(it) }).getOrNull().orEmpty()
                .also { firstMovies.complete(it) }
        }
        val series = async {
            mediaRepository.getSmartRowCandidates("Series", libraryId, onFirstPage = { firstSeries.complete(it) }).getOrNull().orEmpty()
                .also { firstSeries.complete(it) }
        }
        launch {
            val partialMovies = firstMovies.await()
            val partialSeries = firstSeries.await()
            if (movies.isActive && series.isActive && (partialMovies.isNotEmpty() || partialSeries.isNotEmpty())) {
                onPartial(withContext(Dispatchers.Default) { SmartRowIndex(partialMovies, partialSeries) })
            }
        }
        val loaded = movies.await() to series.await()
        if (loaded.first.isEmpty() && loaded.second.isEmpty()) {
            null
        } else {
            withContext(Dispatchers.Default) { SmartRowIndex(loaded.first, loaded.second) }
        }
    }

    fun recordTap(key: String) {
        stats.recordTap(key)
        saveStats(stats.encode())
    }
}

object SmartRowRegistry {
    private val lists = mutableMapOf<String, List<BaseItemDto>>()
    private var watchedGenre: String? = null
    private var watchedTitles: List<BaseItemDto> = emptyList()

    fun putWatched(genre: String, titles: List<BaseItemDto>) {
        watchedGenre = genre
        watchedTitles = titles
    }

    fun watched(genre: String?): List<BaseItemDto> = if (genre != null && genre == watchedGenre) watchedTitles else emptyList()
    private val pages = mutableMapOf<SmartRowPage, List<SmartRowUi>>()

    fun putPage(page: SmartRowPage, rows: List<SmartRowUi>) {
        pages[page] = rows
    }

    fun page(page: SmartRowPage): List<SmartRowUi> = pages[page].orEmpty()

    fun put(id: String, items: List<BaseItemDto>) {
        lists[id] = items
    }

    fun items(id: String): List<BaseItemDto> = lists[id].orEmpty()
}

fun savedSmartRows(page: SmartRowPage, snapshot: PersistedHomeSnapshot?): List<SmartRowUi>? {
    SmartRowRegistry.page(page).takeIf { it.isNotEmpty() }?.let { return it }
    val rows = snapshot?.smartRows?.get(page.name).orEmpty()
        .filter { Res.allStringResources.containsKey("smart_row_${it.titleId}") }
        .map { SmartRowUi(it.key, it.titleId, it.items, argument = it.argument) }
    rows.forEach { SmartRowRegistry.put(it.viewAllId, it.items) }
    return rows.takeIf { it.isNotEmpty() }
}

fun smartRowPage(category: String): SmartRowPage = when (category) {
    HomeCategory.MOVIES -> SmartRowPage.MOVIES
    HomeCategory.TV_SHOWS -> SmartRowPage.TV_SHOWS
    else -> SmartRowPage.HOME
}
