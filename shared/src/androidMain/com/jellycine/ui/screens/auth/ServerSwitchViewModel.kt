package com.jellycine.ui.screens.auth

import android.app.Application
import androidx.lifecycle.*
import com.jellycine.data.repository.*
import com.jellycine.ui.components.common.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

private const val ARTWORK_WIDTH = 1920

data class ServerSwitchUiState(
    val isSwitching: Boolean = false,
    val isRemoving: Boolean = false
) {
    val isBusy: Boolean get() = isSwitching || isRemoving
}

class ServerSwitchViewModel(application: Application) : AndroidViewModel(application) {
    private val authRepository = AuthRepositoryProvider.getInstance(application)
    private val mediaRepository = MediaRepositoryProvider.getInstance(application)

    private val _uiState = MutableStateFlow(ServerSwitchUiState())
    val uiState: StateFlow<ServerSwitchUiState> = _uiState.asStateFlow()

    suspend fun recentArtwork(): SavedArtwork? {
        val item = mediaRepository.getRecentlyAddedMovies().getOrNull()
            ?.firstOrNull { !it.backdropImageTags.isNullOrEmpty() }
        val itemId = item?.id ?: return null
        val url = mediaRepository.getBackdropImageUrl(itemId = itemId, width = ARTWORK_WIDTH).first() ?: return null
        return SavedArtwork(url = url, title = item.name)
    }

    suspend fun storeArtwork(serverId: String?) {
        if (serverId == null) return
        val items = mediaRepository.loadPersistedHomeSnapshot()?.continueWatchingItems ?: return
        val item = items.firstOrNull()
        val backdropId = item?.run { parentBackdropItemId ?: seriesId ?: id }
        authRepository.updateSavedServerArtwork(
            serverId = serverId,
            artwork = SavedArtwork(
                url = backdropId?.let {
                    mediaRepository.getBackdropImageUrl(itemId = it, width = ARTWORK_WIDTH).first()
                },
                title = listOfNotNull(
                    item?.seriesName ?: item?.name,
                    item?.seasonEpisodeCode()?.takeIf { it.isNotBlank() }
                ).joinToString(" · "),
                progress = item?.playbackFraction() ?: 0f,
                timeLeft = item?.remainingRuntimeText()
            )
        )
    }

    fun switchServer(
        serverId: String,
        activeServerId: String?,
        onSwitchComplete: () -> Unit = {},
        onSwitchFailed: (Throwable) -> Unit = {}
    ) {
        if (serverId.isBlank()) return
        if (_uiState.value.isBusy) return
        if (activeServerId == serverId) {
            onSwitchComplete()
            return
        }

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isSwitching = true
            )

            val switchResult = try {
                authRepository.savedServer()
                storeArtwork(activeServerId)
                authRepository.switchServer(serverId)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Result.failure(error)
            }

            switchResult.fold(
                onSuccess = {
                    mediaRepository.clearPersistedHomeSnapshot()
                    _uiState.value = ServerSwitchUiState()
                    onSwitchComplete()
                },
                onFailure = { error ->
                    _uiState.value = _uiState.value.copy(
                        isSwitching = false
                    )
                    onSwitchFailed(error)
                }
            )
        }
    }

    fun removeServer(
        serverId: String,
        onRemoveComplete: () -> Unit = {},
        onRemoveFailed: (Throwable) -> Unit = {}
    ) {
        if (serverId.isBlank()) return
        if (_uiState.value.isBusy) return

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isRemoving = true
            )

            val removeResult = try {
                authRepository.savedServer()
                authRepository.removeSavedServer(serverId)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Result.failure(error)
            }

            removeResult.fold(
                onSuccess = {
                    _uiState.value = ServerSwitchUiState()
                    onRemoveComplete()
                },
                onFailure = { error ->
                    _uiState.value = _uiState.value.copy(
                        isRemoving = false
                    )
                    onRemoveFailed(error)
                }
            )
        }
    }
}
