package com.jellycine.ui.components.common

import com.jellycine.data.model.BaseItemDto
import com.jellycine.util.formatRuntime

fun BaseItemDto.remainingRuntimeText(): String? {
    val runtime = runTimeTicks ?: return null
    val position = userData?.playbackPositionTicks ?: 0L
    return if (position > 0L && position < runtime) "${formatRuntime(runtime - position)} left" else null
}

fun BaseItemDto.playbackFraction(): Float {
    val runtime = runTimeTicks?.takeIf { it > 0L } ?: return 0f
    return ((userData?.playbackPositionTicks ?: 0L).toFloat() / runtime).coerceIn(0f, 1f)
}

fun BaseItemDto.preferredDisplayTitle(
    unknownTitle: String,
    unknownEpisode: String = unknownTitle
): String {
    val cleanName = name?.takeIf { it.isNotBlank() }
    val cleanSeriesName = seriesName?.takeIf { it.isNotBlank() }
    val cleanSeasonName = seasonName?.takeIf { it.isNotBlank() }
    val cleanEpisodeTitle = episodeTitle?.takeIf { it.isNotBlank() }

    return when (type) {
        "Episode" -> cleanSeriesName ?: cleanName ?: cleanEpisodeTitle ?: unknownEpisode
        "Season" -> cleanSeriesName ?: cleanSeasonName ?: cleanName ?: unknownTitle
        else -> cleanName ?: unknownTitle
    }
}

fun BaseItemDto.episodeSeriesTitle(
    unknownTitle: String,
    unknownEpisode: String = unknownTitle
): String {
    return seriesName?.takeIf { it.isNotBlank() }
        ?: preferredDisplayTitle(unknownTitle, unknownEpisode)
}

fun BaseItemDto.seasonEpisodeCode(): String = when {
    parentIndexNumber != null && indexNumber != null ->
        "S${parentIndexNumber.toString().padStart(2, '0')} E${indexNumber.toString().padStart(2, '0')}"
    parentIndexNumber != null -> "S${parentIndexNumber.toString().padStart(2, '0')}"
    indexNumber != null -> "E${indexNumber.toString().padStart(2, '0')}"
    !seasonName.isNullOrBlank() -> seasonName.orEmpty()
    else -> ""
}

fun BaseItemDto.episodeDisplaySubtitle(fallback: String = ""): String {
    val cleanName = name?.takeIf { it.isNotBlank() }
    val cleanEpisodeTitle = episodeTitle?.takeIf { it.isNotBlank() }
    val episodeLabel = when {
        !cleanEpisodeTitle.isNullOrBlank() -> cleanEpisodeTitle
        !cleanName.isNullOrBlank() && cleanName != seriesName -> cleanName
        else -> fallback
    }
    val seasonEpisodeCode = seasonEpisodeCode()

    return listOfNotNull(
        seasonEpisodeCode.takeIf { it.isNotBlank() },
        episodeLabel.takeIf { it.isNotBlank() && !(it == fallback && seasonEpisodeCode.isBlank()) }
    ).joinToString(" - ").ifBlank { fallback }
}