package com.jellycine.data.repository

import kotlinx.serialization.*

@Serializable
data class SavedServer(
    @SerialName("id")
    val id: String,
    @SerialName("serverUrl")
    val serverUrl: String,
    @SerialName("serverName")
    val serverName: String,
    @SerialName("serverTypeRaw")
    val serverTypeRaw: String,
    @SerialName("username")
    val username: String,
    @SerialName("userId")
    val userId: String,
    @SerialName("profileImageUrl")
    val profileImageUrl: String? = null,
    @SerialName("lastUsedAt")
    val lastUsedAt: Long,
    @SerialName("artwork")
    val artwork: SavedArtwork? = null
)

@Serializable
data class SavedArtwork(
    val url: String? = null,
    val title: String? = null,
    val progress: Float = 0f,
    val timeLeft: String? = null
)

data class ActiveSessionSnapshot(
    val serverName: String?,
    val serverUrl: String?,
    val serverType: String?,
    val username: String?,
    val savedServers: List<SavedServer>,
    val activeServerId: String?
) {
    val activeServer get() = savedServers.firstOrNull { it.id == activeServerId }
    val activeServerUsers get() = savedServers.filter { it.serverUrl == activeServer?.serverUrl }
}
