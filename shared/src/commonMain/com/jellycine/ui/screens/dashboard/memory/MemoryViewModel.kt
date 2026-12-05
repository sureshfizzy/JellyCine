package com.jellycine.ui.screens.dashboard.memory

import androidx.lifecycle.*
import com.jellycine.data.model.BaseItemDto
import com.jellycine.data.repository.*
import com.jellycine.ui.screens.screentime.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

data class MemoryUiState(
    val isLoading: Boolean = true,
    val history: List<PlayedEntry> = emptyList(),
    val onThisDay: List<PlayedEntry> = emptyList(),
    val taste: TasteSummary? = null,
    val rewatch: List<PlayedEntry> = emptyList(),
    /** Null when nothing was watched this year. */
    val screenTime: ScreenTimeUiState? = null,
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

    init {
        viewModelScope.launch {
            authRepository.observeActiveSession().collectLatest { session ->
                _state.update { it.copy(serverName = session.serverName, serverType = session.serverType) }
            }
        }
        viewModelScope.launch {
            val headers = mediaRepository.getImageAuthHeaders()
            _state.update { it.copy(imageHeaders = headers) }
            mediaRepository.getUserProfileImageUrl()?.let { url -> _state.update { it.copy(profileImageUrl = url) } }
        }
        viewModelScope.launch {
            val items = loadScreenTimeItems(mediaRepository)
            val history = items.toPlayedEntries()
            val today = currentLocalDate()
            val seriesGenres = loadSeriesGenres(items)
            _state.update {
                it.copy(
                    isLoading = false,
                    history = history,
                    onThisDay = findOnThisDay(history, today),
                    taste = buildTasteSummary(history, today, seriesGenres),
                    rewatch = findRewatchCandidates(history, today),
                    screenTime = summarizeScreenTime(items, today)
                )
            }
        }
    }

    private suspend fun loadSeriesGenres(items: List<BaseItemDto>): Map<String, List<String>> {
        if (items.none { it.type == "Episode" && it.genres.isNullOrEmpty() }) return emptyMap()
        val series = mediaRepository.getUserItems(
            includeItemTypes = "Series",
            recursive = true,
            fields = "Genres"
        ).getOrNull()?.items.orEmpty()
        return series.mapNotNull { show -> show.id?.let { id -> show.genres?.takeIf { it.isNotEmpty() }?.let { id to it } } }.toMap()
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
