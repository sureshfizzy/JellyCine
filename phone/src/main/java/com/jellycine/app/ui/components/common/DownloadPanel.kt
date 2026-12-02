package com.jellycine.app.ui.components.common

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.annotation.StringRes
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.jellycine.shared.R
import com.jellycine.data.model.DownloadStatus
import com.jellycine.data.model.ItemDownloadState
import com.jellycine.data.model.TrackedDownload
import com.jellycine.ui.theme.AppColors

enum class DownloadGroupState {
    IDLE,
    DOWNLOADING,
    QUEUED,
    PAUSED,
    COMPLETED
}

data class DownloadPanelState(
    val status: DownloadGroupState = DownloadGroupState.IDLE,
    val progress: Float = 0f,
    val activeItemIds: List<String> = emptyList(),
    val pausedItemIds: Set<String> = emptySet()
)

val DownloadPanelState.hasActiveDownloads: Boolean
    get() = activeItemIds.isNotEmpty()

val DownloadPanelState.canResumeDownloads: Boolean
    get() = hasActiveDownloads && activeItemIds.all(pausedItemIds::contains)

val DownloadPanelState.pausableItemIds: List<String>
    get() = activeItemIds.filterNot(pausedItemIds::contains)

fun pausedDownloadMessage(context: Context): String =
    context.getString(R.string.downloads_status_paused)

fun isPausedDownloadState(
    status: DownloadStatus,
    message: String?,
    pausedMessage: String
): Boolean {
    if (status != DownloadStatus.QUEUED) return false
    val normalizedMessage = message?.trim() ?: return false
    return normalizedMessage.equals(pausedMessage, ignoreCase = true)
}

fun isPausedDownloadState(
    state: ItemDownloadState,
    pausedMessage: String
): Boolean = isPausedDownloadState(
    status = state.status,
    message = state.message,
    pausedMessage = pausedMessage
)

fun isPausedTrackedDownload(
    entry: TrackedDownload,
    pausedMessage: String
): Boolean = isPausedDownloadState(entry.state, pausedMessage)

fun buildDownloadPanelState(
    entries: List<TrackedDownload>,
    expectedCount: Int? = null,
    pausedMessage: String
): DownloadPanelState {
    val activeEntries = entries.filter {
        it.state.status == DownloadStatus.DOWNLOADING || it.state.status == DownloadStatus.QUEUED
    }
    val pausedEntries = activeEntries.filter { isPausedTrackedDownload(it, pausedMessage) }
    val queuedEntries = activeEntries.filter {
        it.state.status == DownloadStatus.QUEUED && !isPausedTrackedDownload(it, pausedMessage)
    }
    val downloadingEntries = activeEntries.filter { it.state.status == DownloadStatus.DOWNLOADING }
    val completedCount = entries.count { it.isOfflineAvailable }

    val status = when {
        downloadingEntries.isNotEmpty() -> DownloadGroupState.DOWNLOADING
        queuedEntries.isNotEmpty() -> DownloadGroupState.QUEUED
        pausedEntries.isNotEmpty() -> DownloadGroupState.PAUSED
        expectedCount != null && expectedCount > 0 && completedCount >= expectedCount ->
            DownloadGroupState.COMPLETED
        else -> DownloadGroupState.IDLE
    }

    return DownloadPanelState(
        status = status,
        progress = downloadingEntries.maxOfOrNull(::trackedDownloadProgress) ?: 0f,
        activeItemIds = activeEntries.map { it.itemId },
        pausedItemIds = pausedEntries.mapTo(linkedSetOf()) { it.itemId }
    )
}

@Composable
fun rememberDownloadPanelState(
    entries: List<TrackedDownload>,
    expectedCount: Int? = null
): DownloadPanelState {
    val pausedMessage = stringResource(R.string.downloads_status_paused)
    return remember(entries, expectedCount, pausedMessage) {
        buildDownloadPanelState(
            entries = entries,
            expectedCount = expectedCount,
            pausedMessage = pausedMessage
        )
    }
}

@Composable
fun rememberDownloadPanelProgress(
    panelState: DownloadPanelState,
    label: String
): Float {
    return animateFloatAsState(
        targetValue = when (panelState.status) {
            DownloadGroupState.DOWNLOADING -> panelState.progress.coerceIn(0f, 0.99f)
            else -> 0f
        },
        animationSpec = tween(durationMillis = 350),
        label = label
    ).value
}

@Composable
fun DownloadLabelContent(
    icon: ImageVector,
    label: String,
    contentDescription: String = label,
    modifier: Modifier = Modifier,
    iconSize: Dp,
    fontSize: TextUnit,
    tint: Color? = null,
    textColor: Color? = null
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(iconSize),
            tint = tint ?: LocalContentColor.current
        )
        Spacer(modifier = Modifier.size(6.dp))
        Text(
            text = label,
            fontSize = fontSize,
            fontWeight = FontWeight.Medium,
            color = textColor ?: LocalContentColor.current
        )
    }
}

@Composable
fun DownloadActionMenu(
    expanded: Boolean,
    canResume: Boolean,
    hasActiveDownloads: Boolean,
    onDismissRequest: () -> Unit,
    onPauseResume: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    DropdownMenu(
        modifier = modifier.widthIn(min = 136.dp, max = 160.dp),
        expanded = expanded && hasActiveDownloads,
        onDismissRequest = onDismissRequest
    ) {
        DropdownMenuItem(
            text = {
                Text(
                    text = stringResource(
                        if (canResume) R.string.resume else R.string.downloads_action_pause
                    ),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp)
                )
            },
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            onClick = onPauseResume
        )
        DropdownMenuItem(
            text = {
                Text(
                    text = stringResource(R.string.downloads_action_cancel),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp)
                )
            },
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            onClick = onCancel
        )
    }
}

@Composable
fun DownloadContent(
    panelState: DownloadPanelState,
    isQueueing: Boolean = false,
    supportsCompleted: Boolean = false,
    progress: Float,
    @StringRes idleLabelRes: Int,
    modifier: Modifier = Modifier,
    fontSize: TextUnit,
    iconSize: Dp,
    progressSize: Dp,
    @StringRes completedLabelRes: Int = R.string.downloads_status_downloaded
) {
    val showingQueueing = isQueueing && !panelState.hasActiveDownloads
    AnimatedContent(
        targetState = panelState.status to showingQueueing,
        transitionSpec = {
            fadeIn(animationSpec = tween(220)) togetherWith
                fadeOut(animationSpec = tween(180))
        },
        label = "download_group_button_content"
    ) { (status, queueing) ->
        when {
            queueing -> {
                DownloadProgressContent(
                    modifier = modifier,
                    label = stringResource(R.string.downloads_status_queuing),
                    fontSize = fontSize,
                    progressSize = progressSize
                )
            }
            status == DownloadGroupState.DOWNLOADING -> {
                DownloadProgressContent(
                    modifier = modifier,
                    label = stringResource(R.string.downloads_status_downloading_short),
                    fontSize = fontSize,
                    progressSize = progressSize,
                    progress = progress.coerceIn(0f, 0.99f)
                )
            }
            status == DownloadGroupState.QUEUED -> {
                DownloadLabelContent(
                    icon = Icons.Rounded.Download,
                    label = stringResource(R.string.downloads_status_queued),
                    modifier = modifier,
                    iconSize = iconSize,
                    fontSize = fontSize
                )
            }
            status == DownloadGroupState.PAUSED -> {
                DownloadLabelContent(
                    icon = Icons.Rounded.PauseCircle,
                    label = stringResource(R.string.downloads_status_paused),
                    modifier = modifier,
                    iconSize = iconSize,
                    fontSize = fontSize,
                    tint = AppColors.Amber
                )
            }
            supportsCompleted && status == DownloadGroupState.COMPLETED -> {
                DownloadLabelContent(
                    icon = Icons.Rounded.CheckCircle,
                    label = stringResource(completedLabelRes),
                    modifier = modifier,
                    iconSize = iconSize,
                    fontSize = fontSize,
                    tint = AppColors.Success,
                    textColor = AppColors.Success
                )
            }
            else -> {
                DownloadLabelContent(
                    icon = Icons.Rounded.Download,
                    label = stringResource(idleLabelRes),
                    modifier = modifier,
                    iconSize = iconSize,
                    fontSize = fontSize
                )
            }
        }
    }
}

@Composable
private fun DownloadProgressContent(
    label: String,
    modifier: Modifier,
    fontSize: TextUnit,
    progressSize: Dp,
    progress: Float? = null
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (progress == null) {
            CircularProgressIndicator(
                modifier = Modifier.size(progressSize),
                strokeWidth = 2.dp,
                color = AppColors.Sky
            )
        } else {
            CircularProgressIndicator(
                progress = { progress },
                modifier = Modifier.size(progressSize),
                strokeWidth = 2.dp,
                color = AppColors.Sky
            )
        }
        Spacer(modifier = Modifier.size(6.dp))
        Text(
            text = label,
            fontSize = fontSize,
            fontWeight = FontWeight.Medium
        )
    }
}

private fun trackedDownloadProgress(entry: TrackedDownload): Float {
    val downloadedBytes = entry.state.downloadedBytes
    val totalBytes = entry.state.totalBytes
    if (downloadedBytes > 0L && totalBytes > 0L) {
        return (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
    }
    return 0f
}