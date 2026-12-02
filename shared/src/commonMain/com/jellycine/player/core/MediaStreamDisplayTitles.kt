package com.jellycine.player.core

import com.jellycine.data.model.MediaStream

fun MediaStream.displayTitleOrNull(): String? {
    val label = displayTitle?.takeIf { it.isNotBlank() } ?: return null
    val isSdh = type == "Subtitle" &&
        (isHearingImpaired == true || title?.contains("SDH", ignoreCase = true) == true)
    return when {
        !isSdh || label.contains("SDH", ignoreCase = true) -> label
        " (" in label -> label.replaceFirst(" (", " SDH (")
        else -> "$label SDH"
    }
}

fun MediaStream.resolvedTitleOrNull(): String? {
    return displayTitleOrNull()
        ?: title?.takeIf { it.isNotBlank() }
        ?: language?.takeIf { it.isNotBlank() }
}

fun mediaStreamDisplayTitles(
    streams: List<MediaStream>,
    streamType: String
): List<String> {
    return streams
        .filter { it.type == streamType }
        .sortedBy { it.index ?: Int.MAX_VALUE }
        .mapNotNull { it.displayTitleOrNull() }
}

fun defaultSubtitleDisplayTitle(streams: List<MediaStream>): String {
    return streams
        .filter { it.type == "Subtitle" }
        .sortedBy { it.index ?: Int.MAX_VALUE }
        .firstOrNull { it.isDefault == true }
        ?.displayTitleOrNull()
        ?: "Off"
}