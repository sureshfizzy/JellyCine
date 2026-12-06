package com.jellycine.ui.screens.screentime

import androidx.lifecycle.*
import com.jellycine.data.repository.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class ScreenTimeProfile(
    val imageUrl: String? = null,
    val serverType: String? = null,
    val imageHeaders: Map<String, String> = emptyMap()
)

class ScreenTimeViewModel(
    private val mediaRepository: MediaRepository,
    authRepository: AuthRepository
) : ViewModel() {

    suspend fun getItemImageUrl(itemId: String, seriesId: String? = null, type: String? = null): String? {
        val targetId = if (type.equals("Episode", ignoreCase = true) && !seriesId.isNullOrBlank()) seriesId else itemId
        return mediaRepository.getImageUrlString(
            itemId = targetId,
            imageType = "Primary",
            width = 200,
            quality = 85,
            enableImageEnhancers = false
        )
    }

    private val _screenTimeState = MutableStateFlow(ScreenTimeUiState())
    val screenTimeState: StateFlow<ScreenTimeUiState> = _screenTimeState.asStateFlow()

    private val _profile = MutableStateFlow(ScreenTimeProfile())
    val profile: StateFlow<ScreenTimeProfile> = _profile.asStateFlow()

    private var loadJob: Job? = null

    init {
        loadScreenTime()
        viewModelScope.launch {
            authRepository.observeActiveSession()
                .distinctUntilChangedBy { it.activeServerId to it.username }
                .collectLatest { session ->
                    _profile.value = ScreenTimeProfile(serverType = session.serverType)
                    val headers = mediaRepository.getImageAuthHeaders()
                    val url = mediaRepository.getUserProfileImageUrl()
                    _profile.value = ScreenTimeProfile(url, session.serverType, headers)
                }
        }
    }

    fun loadScreenTime(
        period: ScreenTimePeriod = ScreenTimePeriod.WEEK,
        year: Int = currentLocalDate().year,
        monthOffset: Int = 0,
        weekOffset: Int = 0
    ) {
        _screenTimeState.value = ScreenTimeUiState(
            period = period,
            year = year,
            monthOffset = monthOffset,
            weekOffset = weekOffset,
            isLoading = true
        )
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val (startDate, endDate) = resolveRange(period, currentLocalDate(), year, monthOffset, weekOffset)

            val (prevStart, prevEnd) = previousRange(startDate, endDate)

            val playedItems = loadScreenTimeItems(mediaRepository)
            val currentItems = filterScreenTimeItems(playedItems, startDate, endDate)
            val previousItems = filterScreenTimeItems(playedItems, prevStart, prevEnd)

            val stats = withContext(Dispatchers.Default) {
                computeScreenTimeStats(currentItems, previousItems, startDate, endDate)
            }
            _screenTimeState.value = _screenTimeState.value.copy(
                stats = stats,
                items = currentItems,
                isLoading = false
            )
        }
    }
}
