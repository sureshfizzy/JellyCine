package com.jellycine.data.model

import kotlinx.serialization.Serializable

@Serializable
data class HomeLibrarySectionData(
    val library: BaseItemDto,
    val items: List<BaseItemDto>
)

@Serializable
data class SmartRowData(
    val key: String,
    val titleId: String = "",
    val items: List<BaseItemDto>,
    val argument: String? = null
)

@Serializable
data class PersistedHomeSnapshot(
    val snapshotKey: String,
    val updatedAt: Long,
    val featuredHomeItems: List<BaseItemDto>,
    val continueWatchingItems: List<BaseItemDto>,
    val nextUpItems: List<BaseItemDto>? = null,
    val homeLibrarySections: List<HomeLibrarySectionData>,
    val myMediaLibraries: List<BaseItemDto>? = null,
    val username: String? = null,
    val serverName: String? = null,
    val serverUrl: String? = null,
    val profileImageUrl: String? = null,
    val isAdministrator: Boolean? = null,
    val isVideoTranscodingAllowed: Boolean? = null,
    val isAudioTranscodingAllowed: Boolean? = null,
    val isSyncTranscodingAllowed: Boolean? = null,
    val canManageSubtitles: Boolean? = null,
    val subtitleLanguagePreference: String? = null,
    val smartRows: Map<String, List<SmartRowData>>? = null,
    val studioNames: Set<String>? = null
)
