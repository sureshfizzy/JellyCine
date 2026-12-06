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

    suspend fun load(page: SmartRowPage, hideWatched: Boolean): List<SmartRowUi> {
        val readyIndex = index ?: loadIndex()?.also { index = it } ?: return emptyList()
        val event = UserDataRefreshSignals.refreshEvent.value
        val readyTaste = taste?.takeIf { event == tasteEvent } ?: coroutineScope {
            val history = async { mediaRepository.getSmartRowHistory().getOrNull().orEmpty() }
            val episodes = async { mediaRepository.getSmartRowEpisodeHistory().getOrNull().orEmpty() }
            val favorites = async { mediaRepository.getSmartRowFavorites().getOrNull().orEmpty() }
            val played = readyIndex.entries.flatMap { it.items }.filter { it.userData?.played == true }.mapNotNull { it.id }.toSet()
            val library = readyIndex.titles(true) + readyIndex.titles(false)
            SmartRowTaste.from(history.await(), episodes.await(), favorites.await(), played, library, readyIndex.canonicalSeries)
        }.also {
            taste = it
            tasteEvent = event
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
        if (libraryId == null) {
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

    private suspend fun loadIndex(): SmartRowIndex? = coroutineScope {
        val movies = async { mediaRepository.getSmartRowCandidates("Movie", libraryId).getOrNull().orEmpty() }
        val series = async { mediaRepository.getSmartRowCandidates("Series", libraryId).getOrNull().orEmpty() }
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
