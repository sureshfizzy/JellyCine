package com.jellycine.app.ui.screens.dashboard.media

import android.content.Context
import androidx.lifecycle.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.*
import com.jellycine.data.repository.*
import com.jellycine.data.model.*
import com.jellycine.ui.screens.dashboard.home.*
import com.jellycine.ui.screens.dashboard.media.*

internal const val VIEW_ALL_COLUMNS = 7
private const val PAGE_SIZE = VIEW_ALL_COLUMNS * 8

class ViewAllViewModel(private val context: Context) : ViewModel() {

    private val mediaRepository: MediaRepository by lazy { MediaRepositoryProvider.getInstance(context) }
    private val authRepository by lazy { AuthRepositoryProvider.getInstance(context) }
    private val seerr by lazy { SeerrRepository(context) }

    private val _uiState = MutableStateFlow(ViewAllUiState())
    val uiState: StateFlow<ViewAllUiState> = _uiState.asStateFlow()

    private var request: ViewAllRequest? = null
    private var loadJob: Job? = null
    private var nextIndex = 0

    fun ensureItemsLoaded(
        contentType: ContentType,
        parentId: String? = null
    ) {
        val newRequest = ViewAllRequest(contentType, parentId)
        if (request == newRequest && _uiState.value.items.isNotEmpty()) return
        request = newRequest
        loadGenres(newRequest)
        reload()
    }

    private fun loadGenres(request: ViewAllRequest) {
        val includeItemTypes = request.contentType.genreItemTypes()
            ?.takeIf { request.parentId != WATCHED_VIEW_ALL_PARENT_ID }
            ?: return
        viewModelScope.launch {
            val genres = mediaRepository.getFilteredGenres(request.parentId, includeItemTypes)
                .getOrNull()
                .orEmpty()
                .mapNotNull { it.name?.trim()?.takeIf(String::isNotEmpty) }
            _uiState.update { it.copy(availableGenres = genres.sorted().distinct()) }
        }
    }

    fun onUserDataChanged() {
        val includesSeries = request?.contentType?.includesSeriesItems() == true
        if (includesSeries || _uiState.value.watchFilter != WatchFilter.ALL) refreshLoadedItems()
    }

    fun reload() {
        load(jumpLetter = null)
    }

    fun jumpToLetter(letter: Char) {
        _uiState.update { it.copy(sortBy = "SortName", sortOrder = "Ascending") }
        load(jumpLetter = letter)
    }

    fun setSort(sortBy: String, sortOrder: String) {
        _uiState.update { it.copy(sortBy = sortBy, sortOrder = sortOrder) }
        reload()
    }

    fun setWatchFilter(watchFilter: WatchFilter) {
        _uiState.update { it.copy(watchFilter = watchFilter) }
        reload()
    }

    fun toggleGenreFilter(genre: String) {
        _uiState.update { state ->
            val genres = LinkedHashSet(state.selectedGenres)
            if (!genres.remove(genre)) genres.add(genre)
            state.copy(selectedGenres = genres)
        }
        reload()
    }

    fun clearFilters() {
        _uiState.update { it.copy(watchFilter = WatchFilter.ALL, selectedGenres = emptySet()) }
        reload()
    }

    private fun load(jumpLetter: Char?) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }

            var start = 0
            if (jumpLetter != null && jumpLetter.isLetter()) {
                start = fetch(startIndex = 0, limit = 1, nameLessThan = jumpLetter.toString())
                    .getOrElse { return@launch showLoadError(it) }
                    .totalRecordCount ?: 0
            }

            var page = fetchUntilMatch(start).getOrElse { return@launch showLoadError(it) }
            if (page.items.isEmpty() && start > 0 && page.total > 0) {
                start = page.total - 1
                page = fetchUntilMatch(start).getOrElse { return@launch showLoadError(it) }
            }

            val items = page.items.matchingGenres()
            val jumpKey = items.firstOrNull()?.takeIf { jumpLetter != null }?.let(::viewAllItemKey)
            nextIndex = start + page.items.size
            _uiState.update {
                it.copy(
                    isLoading = false,
                    items = items,
                    windowStart = start,
                    leadingBlanks = 0,
                    totalItems = page.total,
                    hasMorePages = hasMorePages(page.items.size, page.total),
                    resetToken = it.resetToken + 1,
                    jumpKey = jumpKey
                )
            }
        }
    }

    private fun refreshLoadedItems() {
        if (loadJob?.isActive == true) return
        val start = _uiState.value.windowStart
        val limit = (nextIndex - start).coerceAtLeast(PAGE_SIZE)
        loadPage {
            var from = start
            var page = fetch(from, limit).getOrElse { return@loadPage Result.failure(it) }
            while (page.items.orEmpty().matchingGenres().isEmpty() && from > 0) {
                from = (minOf(from, page.totalRecordCount ?: 0) - PAGE_SIZE).coerceAtLeast(0)
                page = fetch(from, PAGE_SIZE).getOrElse { return@loadPage Result.failure(it) }
            }
            val fetched = page.items.orEmpty()
            val total = page.totalRecordCount ?: 0
            nextIndex = from + fetched.size
            val state = _uiState.value
            Result.success(
                state.copy(
                    items = fetched.matchingGenres(),
                    windowStart = from,
                    leadingBlanks = if (from == start) state.leadingBlanks else 0,
                    totalItems = total,
                    hasMorePages = hasMorePages(fetched.size, total)
                )
            )
        }
    }

    fun loadMoreItems() {
        if (loadJob?.isActive == true || !_uiState.value.hasMorePages) return
        val start = nextIndex
        loadPage {
            fetchUntilMatch(start).map { page ->
                nextIndex = start + page.items.size
                _uiState.value.copy(
                    items = _uiState.value.items + page.items.matchingGenres(),
                    totalItems = page.total,
                    hasMorePages = hasMorePages(page.items.size, page.total)
                )
            }
        }
    }

    fun loadPreviousItems() {
        if (loadJob?.isActive == true || _uiState.value.windowStart == 0) return
        loadPage {
            var start = _uiState.value.windowStart
            var total = _uiState.value.totalItems
            var previous = emptyList<BaseItemDto>()
            while (start > 0 && previous.isEmpty()) {
                val from = (start - PAGE_SIZE).coerceAtLeast(0)
                val page = fetch(from, start - from).getOrElse { return@loadPage Result.failure(it) }
                previous = page.items.orEmpty().matchingGenres()
                total = page.totalRecordCount ?: total
                start = from
            }
            val state = _uiState.value
            Result.success(
                state.copy(
                    items = previous + state.items,
                    windowStart = start,
                    leadingBlanks = (state.leadingBlanks - previous.size).mod(VIEW_ALL_COLUMNS),
                    totalItems = total
                )
            )
        }
    }

    private fun loadPage(request: suspend () -> Result<ViewAllUiState>) {
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            request().fold(
                onSuccess = { state -> _uiState.value = state.copy(isLoading = false, error = null) },
                onFailure = { exception ->
                    _uiState.update { it.copy(isLoading = false, error = exception.errorMessage()) }
                }
            )
        }
    }

    private suspend fun fetchUntilMatch(startIndex: Int): Result<FetchedItems> {
        val items = mutableListOf<BaseItemDto>()
        while (true) {
            val page = fetch(startIndex + items.size, PAGE_SIZE).getOrElse { return Result.failure(it) }
            val fetched = page.items.orEmpty()
            val total = page.totalRecordCount ?: 0
            items += fetched
            if (fetched.isEmpty() || items.matchingGenres().isNotEmpty() || startIndex + items.size >= total) {
                return Result.success(FetchedItems(items, total))
            }
        }
    }

    private fun showLoadError(exception: Throwable) {
        _uiState.update {
            it.copy(
                isLoading = false,
                error = exception.errorMessage(),
                items = emptyList(),
                windowStart = 0,
                leadingBlanks = 0,
                totalItems = 0,
                hasMorePages = false
            )
        }
    }

    private fun Throwable.errorMessage(): String = message ?: "Unknown error occurred"

    private fun hasMorePages(fetchedCount: Int, total: Int): Boolean {
        return request?.parentId != WATCHED_VIEW_ALL_PARENT_ID && fetchedCount > 0 && nextIndex < total
    }

    private fun List<BaseItemDto>.matchingGenres(): List<BaseItemDto> {
        return matchingAllGenres(_uiState.value.selectedGenres)
    }

    private suspend fun fetch(
        startIndex: Int,
        limit: Int,
        nameLessThan: String? = null
    ): Result<QueryResult<BaseItemDto>> = withContext(Dispatchers.IO) {
        val current = request ?: return@withContext Result.success(QueryResult<BaseItemDto>(items = emptyList()))
        if (current.contentType == ContentType.SMART_ROW) {
            val items = SmartRowRegistry.items(current.parentId.orEmpty())
            return@withContext Result.success(
                QueryResult(items = items.drop(startIndex).take(limit), totalRecordCount = items.size)
            )
        }
        val state = _uiState.value
        if (current.contentType.isSeerrCatalog()) {
            return@withContext mediaRepository.getSeerrCatalogItems(
                contentType = current.contentType,
                catalogId = current.parentId.orEmpty(),
                scopeId = authRepository.getActiveSessionSnapshot().activeServerId.orEmpty(),
                seerr = seerr,
                sortBy = state.sortBy,
                sortOrder = state.sortOrder,
                startIndex = startIndex,
                limit = limit
            )
        }
        mediaRepository.getViewAllItems(
            contentType = current.contentType,
            parentId = current.parentId,
            genreId = null,
            genres = state.selectedGenres,
            sortBy = state.sortBy,
            sortOrder = state.sortOrder,
            startIndex = startIndex,
            limit = limit,
            filters = state.watchFilter.apiValue,
            nameLessThan = nameLessThan
        )
    }
}

private data class FetchedItems(
    val items: List<BaseItemDto>,
    val total: Int
)

private data class ViewAllRequest(
    val contentType: ContentType,
    val parentId: String?
)

data class ViewAllUiState(
    val isLoading: Boolean = false,
    val error: String? = null,
    val items: List<BaseItemDto> = emptyList(),
    val windowStart: Int = 0,
    val leadingBlanks: Int = 0,
    val sortBy: String = "DateCreated",
    val sortOrder: String = "Descending",
    val watchFilter: WatchFilter = WatchFilter.ALL,
    val selectedGenres: Set<String> = emptySet(),
    val availableGenres: List<String> = emptyList(),
    val totalItems: Int = 0,
    val hasMorePages: Boolean = false,
    val resetToken: Int = 0,
    val jumpKey: String? = null
)

enum class WatchFilter(val apiValue: String?) {
    ALL(null), UNWATCHED("IsUnplayed"), FAVORITES("IsFavorite")
}
