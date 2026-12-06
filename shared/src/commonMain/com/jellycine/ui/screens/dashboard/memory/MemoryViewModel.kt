package com.jellycine.ui.screens.dashboard.memory

import androidx.lifecycle.*
import com.jellycine.data.model.BaseItemDto
import com.jellycine.data.repository.*
import com.jellycine.ui.screens.dashboard.home.*
import com.jellycine.ui.screens.screentime.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

private const val PICKER_GENRES = 6
private const val PICKER_TITLES = 12

class TastePicker(val library: BaseItemDto, val genres: List<Pair<String, List<BaseItemDto>>>)

data class MemoryUiState(
    val isLoading: Boolean = true,
    val history: List<PlayedEntry> = emptyList(),
    val onThisDay: List<PlayedEntry> = emptyList(),
    val taste: Map<TasteRange, TasteSummary?> = emptyMap(),
    /** Null when nothing was watched this year. */
    val screenTime: ScreenTimeUiState? = null,
    val libraries: List<BaseItemDto> = emptyList(),
    val picker: TastePicker? = null,
    val serverName: String? = null,
    val serverType: String? = null,
    val profileImageUrl: String? = null,
    val imageHeaders: Map<String, String> = emptyMap()
)

class MemoryViewModel(
    private val mediaRepository: MediaRepository,
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _state = MutableStateFlow(MemoryUiState())
    val state: StateFlow<MemoryUiState> = _state.asStateFlow()

    private var pickerLoading = false

    init {
        viewModelScope.launch {
            authRepository.observeActiveSession().collectLatest { session ->
                _state.update { it.copy(serverName = session.serverName, serverType = session.serverType) }
            }
        }
        viewModelScope.launch {
            authRepository.observeActiveSession()
                .distinctUntilChangedBy { it.activeServerId to it.username }
                .collectLatest { session ->
                    pickerLoading = false
                    _state.value = MemoryUiState(serverName = session.serverName, serverType = session.serverType)
                    load()
                }
        }
    }

    private suspend fun load() {
        val headers = mediaRepository.getImageAuthHeaders()
        _state.update { it.copy(imageHeaders = headers) }
        mediaRepository.getUserViews().getOrNull()?.items?.let { views -> _state.update { it.copy(libraries = views) } }
        mediaRepository.getUserProfileImageUrl()?.let { url -> _state.update { it.copy(profileImageUrl = url) } }
        val items = loadScreenTimeItems(mediaRepository)
        val history = items.toPlayedEntries()
        val today = currentLocalDate()
        val series = loadSeries(items)
        _state.update {
            it.copy(
                isLoading = false,
                history = history,
                onThisDay = findOnThisDay(history, today),
                taste = buildTasteSummary(history, today, series),
                screenTime = summarizeScreenTime(items, today)
            )
        }
    }

    fun loadPicker() {
        val libraries = _state.value.libraries
        if (pickerLoading || _state.value.picker != null) return
        val library = libraries.firstOrNull { it.collectionType == "movies" }
            ?: libraries.firstOrNull { it.collectionType == "tvshows" }
            ?: return
        pickerLoading = true
        viewModelScope.launch {
            val titles = mediaRepository
                .getSmartRowCandidates(if (library.collectionType == "movies") "Movie" else "Series", library.id)
                .getOrNull().orEmpty().smartRowTitles()
            val genres = titles.flatMap { item -> item.genres.orEmpty().map { it to item } }
                .groupBy({ it.first }, { it.second })
                .toList()
                .sortedByDescending { it.second.size }
                .take(PICKER_GENRES)
                .map { (genre, items) -> genre to items.take(PICKER_TITLES) }
            _state.update { it.copy(picker = TastePicker(library, genres)) }
            pickerLoading = false
        }
    }

    private suspend fun loadSeries(items: List<BaseItemDto>): Map<String, BaseItemDto> {
        if (items.none { it.type == "Episode" }) return emptyMap()
        val series = mediaRepository.getUserItems(
            includeItemTypes = "Series",
            recursive = true,
            fields = "Genres",
            enableUserData = true
        ).getOrNull()?.items.orEmpty()
        return series.mapNotNull { show -> show.id?.let { it to show } }.toMap()
    }
}

/** Screen Time for the shortest period (week, then month, then year) with something watched. */
private fun summarizeScreenTime(items: List<BaseItemDto>, today: LocalDate): ScreenTimeUiState? =
    ScreenTimePeriod.entries.firstNotNullOfOrNull { period ->
        val (start, end) = resolveRange(period, today, today.year, monthOffset = 0, weekOffset = 0)
        val current = filterScreenTimeItems(items, start, end)
        if (current.isEmpty()) return@firstNotNullOfOrNull null

        val (previousStart, previousEnd) = previousRange(start, end)
        val previous = filterScreenTimeItems(items, previousStart, previousEnd)
        ScreenTimeUiState(
            period = period,
            stats = computeScreenTimeStats(current, previous, start, end),
            items = current,
            isLoading = false
        )
    }
