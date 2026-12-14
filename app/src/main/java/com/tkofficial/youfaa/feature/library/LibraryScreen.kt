package com.tkofficial.youfaa.feature.library

import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.tkofficial.youfaa.core.database.DownloadEntity
import com.tkofficial.youfaa.core.database.LocalLibraryRepository
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaColors
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaDimens
import com.tkofficial.youfaa.core.designsystem.softInsetSurface
import com.tkofficial.youfaa.core.download.DownloadRepository
import com.tkofficial.youfaa.core.model.DownloadStatus
import com.tkofficial.youfaa.core.model.Video
import com.tkofficial.youfaa.core.ui.components.ChannelAvatar
import com.tkofficial.youfaa.core.ui.components.EmptyState
import com.tkofficial.youfaa.core.ui.components.LiquidWaveFillLoader
import com.tkofficial.youfaa.core.ui.components.SoftButton
import com.tkofficial.youfaa.core.ui.components.SoftButtonVariant
import com.tkofficial.youfaa.core.ui.components.SoftCard
import com.tkofficial.youfaa.core.ui.components.SoftDialog
import com.tkofficial.youfaa.core.ui.components.ThemeChip
import com.tkofficial.youfaa.core.ui.components.VideoCard
import com.tkofficial.youfaa.core.ui.components.YouFaaLoaderSize
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

private enum class LibraryTab {
    HISTORY,
    WATCH_LATER,
    PLAYLISTS,
    SUBSCRIPTIONS,
    DOWNLOADS,
}

@Composable
fun LibraryScreen(
    localLibraryRepository: LocalLibraryRepository,
    downloadRepository: DownloadRepository? = null,
    onOpenVideo: (Video, List<Video>) -> Unit,
    onPlayLocalDownload: (DownloadEntity) -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    onOpenChannel: (String) -> Unit,
    onOpenLocalPlaylist: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalYouFaaColors.current
    val dimens = LocalYouFaaDimens.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val watchHistory by localLibraryRepository.watchHistory.collectAsStateWithLifecycle(initialValue = emptyList())
    val watchProgress by localLibraryRepository.watchProgress.collectAsStateWithLifecycle(initialValue = emptyList())
    val watchLater by localLibraryRepository.watchLater.collectAsStateWithLifecycle(initialValue = emptyList())
    val playlists by localLibraryRepository.localPlaylists.collectAsStateWithLifecycle(initialValue = emptyList())
    val subscriptions by localLibraryRepository.localSubscriptions.collectAsStateWithLifecycle(initialValue = emptyList())
    val downloads by (downloadRepository?.downloads ?: flowOf(emptyList()))
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val downloadSpeeds by (downloadRepository?.downloadSpeedsBytesPerSec ?: flowOf(emptyMap()))
        .collectAsStateWithLifecycle(initialValue = emptyMap())

    var pendingExportItem by remember { mutableStateOf<DownloadEntity?>(null) }
    val exportSuccessMsg = stringResource(R.string.download_export_success)
    val exportFailedMsg = stringResource(R.string.download_export_failed)
    val safExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*"),
    ) { targetUri ->
        val item = pendingExportItem
        pendingExportItem = null
        if (targetUri != null && item != null && downloadRepository != null) {
            scope.launch {
                val ok = downloadRepository.exportDownloadToUri(item.downloadId, targetUri)
                onShowMessage(if (ok) exportSuccessMsg else exportFailedMsg)
            }
        }
    }

    val progressMap = remember(watchProgress) {
        watchProgress.associate { entity ->
            val frac = if (entity.durationMs > 0L) {
                (entity.positionMs.toFloat() / entity.durationMs.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            entity.videoId to frac
        }
    }

    var selectedTab by remember { mutableStateOf(LibraryTab.HISTORY) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = dimens.contentMaxWidth)
                .fillMaxSize(),
            contentPadding = PaddingValues(
                start = dimens.md,
                end = dimens.md,
                top = dimens.md,
                bottom = dimens.navigationBottomClearance + 72.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(dimens.md),
        ) {
            item(key = "library_header") {
                Column(verticalArrangement = Arrangement.spacedBy(dimens.sm)) {
                    Text(
                        text = stringResource(R.string.library_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.textPrimary,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .softInsetSurface(
                                colors = colors,
                                shape = RoundedCornerShape(dimens.radiusMedium),
                                cornerRadius = dimens.radiusMedium,
                            )
                            .padding(horizontal = dimens.md, vertical = dimens.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(dimens.sm),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhoneAndroid,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(dimens.iconSm),
                        )
                        Text(
                            text = stringResource(R.string.library_local_notice),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.textPrimary,
                        )
                    }
                }
            }

            item(key = "library_tabs") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(dimens.xs)) {
                    item {
                        ThemeChip(
                            label = "${stringResource(R.string.library_history_title)} (${watchHistory.size})",
                            selected = selectedTab == LibraryTab.HISTORY,
                            leadingIcon = Icons.Rounded.History,
                            onClick = { selectedTab = LibraryTab.HISTORY },
                            modifier = Modifier.testTag("library_tab_history"),
                        )
                    }
                    item {
                        ThemeChip(
                            label = "${stringResource(R.string.library_watch_later_title)} (${watchLater.size})",
                            selected = selectedTab == LibraryTab.WATCH_LATER,
                            leadingIcon = Icons.Rounded.BookmarkBorder,
                            onClick = { selectedTab = LibraryTab.WATCH_LATER },
                            modifier = Modifier.testTag("library_tab_watch_later"),
                        )
                    }
                    item {
                        ThemeChip(
                            label = "${stringResource(R.string.library_playlists_title)} (${playlists.size})",
                            selected = selectedTab == LibraryTab.PLAYLISTS,
                            leadingIcon = Icons.Rounded.PlaylistPlay,
                            onClick = { selectedTab = LibraryTab.PLAYLISTS },
                            modifier = Modifier.testTag("library_tab_playlists"),
                        )
                    }
                    item {
                        ThemeChip(
                            label = "${stringResource(R.string.library_subscriptions_title)} (${subscriptions.size})",
                            selected = selectedTab == LibraryTab.SUBSCRIPTIONS,
                            leadingIcon = Icons.Rounded.NotificationsNone,
                            onClick = { selectedTab = LibraryTab.SUBSCRIPTIONS },
                            modifier = Modifier.testTag("library_tab_subscriptions"),
                        )
                    }
                    if (downloadRepository != null) {
                        item {
                            ThemeChip(
                                label = "${stringResource(R.string.library_downloads_title)} (${downloads.size})",
                                selected = selectedTab == LibraryTab.DOWNLOADS,
                                leadingIcon = Icons.Rounded.Download,
                                onClick = { selectedTab = LibraryTab.DOWNLOADS },
                                modifier = Modifier.testTag("library_tab_downloads"),
                            )
                        }
                    }
                }
            }

            when (selectedTab) {
                LibraryTab.HISTORY -> {
                    if (watchHistory.isEmpty()) {
                        item(key = "history_empty") {
                            EmptyState(
                                icon = Icons.Rounded.History,
                                title = stringResource(R.string.library_empty_title),
                                message = stringResource(R.string.library_empty_subtitle),
                            )
                        }
                    } else {
                        item(key = "history_clear") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                SoftButton(
                                    text = stringResource(R.string.action_clear),
                                    leadingIcon = Icons.Rounded.DeleteOutline,
                                    variant = SoftButtonVariant.SECONDARY,
                                    onClick = { showClearHistoryDialog = true },
                                )
                            }
                        }
                        val historyVideos = watchHistory.map {
                            Video(
                                id = it.videoId,
                                title = it.title,
                                channelId = it.channelId,
                                channelName = it.channelName,
                                thumbnailUrl = it.thumbnailUrl,
                                durationSeconds = it.durationSeconds,
                            )
                        }
                        items(historyVideos, key = { "hist_${it.id}" }) { video ->
                            VideoCard(
                                video = video,
                                onClick = { onOpenVideo(video, historyVideos) },
                                onChannelClick = {
                                    if (video.channelId.isNotBlank()) onOpenChannel(video.channelId)
                                },
                                progressFraction = progressMap[video.id],
                            )
                        }
                    }
                }

                LibraryTab.WATCH_LATER -> {
                    if (watchLater.isEmpty()) {
                        item(key = "wl_empty") {
                            EmptyState(
                                icon = Icons.Rounded.BookmarkBorder,
                                title = stringResource(R.string.library_empty_title),
                                message = stringResource(R.string.library_empty_subtitle),
                            )
                        }
                    } else {
                        val wlVideos = watchLater.map {
                            Video(
                                id = it.videoId,
                                title = it.title,
                                channelId = it.channelId,
                                channelName = it.channelName,
                                thumbnailUrl = it.thumbnailUrl,
                                durationSeconds = it.durationSeconds,
                            )
                        }
                        items(wlVideos, key = { "wl_${it.id}" }) { video ->
                            VideoCard(
                                video = video,
                                onClick = { onOpenVideo(video, wlVideos) },
                                onChannelClick = {
                                    if (video.channelId.isNotBlank()) onOpenChannel(video.channelId)
                                },
                                onMoreClick = {
                                    scope.launch { localLibraryRepository.removeWatchLater(video.id) }
                                },
                                progressFraction = progressMap[video.id],
                            )
                        }
                    }
                }

                LibraryTab.PLAYLISTS -> {
                    item(key = "pl_create") {
                        SoftButton(
                            text = stringResource(R.string.library_new_playlist),
                            leadingIcon = Icons.Rounded.Add,
                            onClick = { showCreatePlaylistDialog = true },
                            variant = SoftButtonVariant.TONAL,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("library_create_playlist_button"),
                        )
                    }
                    if (playlists.isEmpty()) {
                        item(key = "pl_empty") {
                            EmptyState(
                                icon = Icons.Rounded.VideoLibrary,
                                title = stringResource(R.string.library_empty_title),
                                message = stringResource(R.string.library_empty_subtitle),
                            )
                        }
                    } else {
                        items(playlists, key = { "lpl_${it.id}" }) { playlist ->
                            SoftCard(onClick = { onOpenLocalPlaylist(playlist.id) }) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(dimens.sm),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlaylistPlay,
                                        contentDescription = null,
                                        tint = colors.primary,
                                        modifier = Modifier.size(dimens.iconLg),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = playlist.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = colors.textPrimary,
                                        )
                                        Text(
                                            text = stringResource(R.string.playlist_local_badge),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary,
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = colors.textSecondary,
                                    )
                                }
                            }
                        }
                    }
                }

                LibraryTab.SUBSCRIPTIONS -> {
                    item(key = "subs_notice") {
                        Text(
                            text = stringResource(R.string.library_subscriptions_note),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary,
                        )
                    }
                    if (subscriptions.isEmpty()) {
                        item(key = "subs_empty") {
                            EmptyState(
                                icon = Icons.Rounded.NotificationsNone,
                                title = stringResource(R.string.library_empty_title),
                                message = stringResource(R.string.library_empty_subtitle),
                            )
                        }
                    } else {
                        items(subscriptions, key = { "sub_${it.channelId}" }) { sub ->
                            SoftCard(onClick = { onOpenChannel(sub.channelId) }) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(dimens.sm),
                                ) {
                                    ChannelAvatar(
                                        name = sub.channelName.ifBlank { "C" },
                                        avatarUrl = sub.avatarUrl,
                                        size = 44.dp,
                                    )
                                    Text(
                                        text = sub.channelName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.textPrimary,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(
                                        onClick = {
                                            scope.launch { localLibraryRepository.removeSubscription(sub.channelId) }
                                        },
                                        modifier = Modifier.size(48.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = stringResource(R.string.action_delete),
                                            tint = colors.textSecondary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                LibraryTab.DOWNLOADS -> {
                    if (downloads.isEmpty()) {
                        item(key = "dl_empty") {
                            EmptyState(
                                icon = Icons.Rounded.Download,
                                title = stringResource(R.string.download_empty_title),
                                message = stringResource(R.string.download_empty_subtitle),
                            )
                        }
                    } else {
                        items(downloads, key = { "dl_${it.downloadId}" }) { item ->
                            val status = runCatching { DownloadStatus.valueOf(item.status) }
                                .getOrDefault(DownloadStatus.FAILED)
                            val deletedLabel = stringResource(R.string.download_deleted)
                            SoftCard {
                                Column(verticalArrangement = Arrangement.spacedBy(dimens.sm)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(dimens.sm),
                                    ) {
                                        if (status == DownloadStatus.DOWNLOADING ||
                                            status == DownloadStatus.QUEUED ||
                                            status == DownloadStatus.PAUSED
                                        ) {
                                            LiquidWaveFillLoader(
                                                bytesDownloaded = item.bytesDownloaded,
                                                totalBytes = item.totalBytes,
                                                size = YouFaaLoaderSize.LARGE,
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .size(56.dp)
                                                    .softInsetSurface(
                                                        colors = colors,
                                                        shape = RoundedCornerShape(dimens.radiusMedium),
                                                        cornerRadius = dimens.radiusMedium,
                                                    ),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = when (status) {
                                                        DownloadStatus.COMPLETED -> if (item.isAudioOnly) {
                                                            Icons.Rounded.AudioFile
                                                        } else {
                                                            Icons.Rounded.VideoFile
                                                        }
                                                        DownloadStatus.FAILED -> Icons.Rounded.ErrorOutline
                                                        else -> Icons.Rounded.Close
                                                    },
                                                    contentDescription = null,
                                                    tint = when (status) {
                                                        DownloadStatus.COMPLETED -> colors.success
                                                        DownloadStatus.FAILED -> colors.error
                                                        else -> colors.textSecondary
                                                    },
                                                    modifier = Modifier.size(dimens.iconLg),
                                                )
                                            }
                                        }

                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            Text(
                                                text = item.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = colors.textPrimary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            val statusRes = when (status) {
                                                DownloadStatus.QUEUED -> R.string.download_status_queued
                                                DownloadStatus.DOWNLOADING -> R.string.download_status_downloading
                                                DownloadStatus.PAUSED -> R.string.download_status_paused
                                                DownloadStatus.COMPLETED -> R.string.download_status_completed
                                                DownloadStatus.FAILED -> R.string.download_status_failed
                                                DownloadStatus.CANCELLED -> R.string.download_status_cancelled
                                            }
                                            Text(
                                                text = "${stringResource(statusRes)} · ${item.qualityLabel}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = when (status) {
                                                    DownloadStatus.COMPLETED -> colors.success
                                                    DownloadStatus.FAILED -> colors.error
                                                    else -> colors.primary
                                                },
                                            )
                                            val speedBps = downloadSpeeds[item.downloadId]?.takeIf {
                                                status == DownloadStatus.DOWNLOADING && it > 0L
                                            }
                                            val bytesText = when {
                                                status == DownloadStatus.COMPLETED && item.bytesDownloaded > 0L ->
                                                    stringResource(
                                                        R.string.download_size_approx,
                                                        Formatter.formatShortFileSize(context, item.bytesDownloaded),
                                                    )
                                                item.totalBytes > 0L && speedBps != null ->
                                                    stringResource(
                                                        R.string.download_progress_bytes_speed,
                                                        Formatter.formatShortFileSize(context, item.bytesDownloaded),
                                                        Formatter.formatShortFileSize(context, item.totalBytes),
                                                        Formatter.formatShortFileSize(context, speedBps),
                                                    )
                                                item.totalBytes > 0L ->
                                                    stringResource(
                                                        R.string.download_progress_bytes,
                                                        Formatter.formatShortFileSize(context, item.bytesDownloaded),
                                                        Formatter.formatShortFileSize(context, item.totalBytes),
                                                    )
                                                status == DownloadStatus.DOWNLOADING && speedBps != null ->
                                                    stringResource(
                                                        R.string.download_progress_unknown_speed,
                                                        Formatter.formatShortFileSize(context, speedBps),
                                                    )
                                                status == DownloadStatus.DOWNLOADING ->
                                                    stringResource(R.string.download_progress_unknown)
                                                else -> null
                                            }
                                            bytesText?.let { label ->
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colors.textSecondary,
                                                )
                                            }
                                            if (status == DownloadStatus.FAILED && !item.errorMessage.isNullOrBlank()) {
                                                Text(
                                                    text = item.errorMessage,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colors.error,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(dimens.xs),
                                    ) {
                                        when (status) {
                                            DownloadStatus.QUEUED, DownloadStatus.DOWNLOADING -> {
                                                SoftButton(
                                                    text = stringResource(R.string.download_action_pause),
                                                    leadingIcon = Icons.Rounded.Pause,
                                                    variant = SoftButtonVariant.TONAL,
                                                    onClick = { downloadRepository?.pauseDownload(item.downloadId) },
                                                    modifier = Modifier.weight(1f),
                                                )
                                                SoftButton(
                                                    text = stringResource(R.string.download_action_cancel),
                                                    leadingIcon = Icons.Rounded.Close,
                                                    variant = SoftButtonVariant.SECONDARY,
                                                    onClick = { downloadRepository?.cancelDownload(item.downloadId) },
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }

                                            DownloadStatus.PAUSED -> {
                                                SoftButton(
                                                    text = stringResource(R.string.download_action_resume),
                                                    leadingIcon = Icons.Rounded.PlayArrow,
                                                    onClick = { downloadRepository?.resumeDownload(item.downloadId) },
                                                    modifier = Modifier.weight(1f),
                                                )
                                                SoftButton(
                                                    text = stringResource(R.string.download_action_cancel),
                                                    leadingIcon = Icons.Rounded.Close,
                                                    variant = SoftButtonVariant.SECONDARY,
                                                    onClick = { downloadRepository?.cancelDownload(item.downloadId) },
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }

                                            DownloadStatus.FAILED, DownloadStatus.CANCELLED -> {
                                                SoftButton(
                                                    text = stringResource(R.string.download_action_retry),
                                                    leadingIcon = Icons.Rounded.Refresh,
                                                    variant = SoftButtonVariant.TONAL,
                                                    onClick = { downloadRepository?.retryDownload(item.downloadId) },
                                                    modifier = Modifier.weight(1f),
                                                )
                                                SoftButton(
                                                    text = stringResource(R.string.action_delete),
                                                    leadingIcon = Icons.Rounded.DeleteOutline,
                                                    variant = SoftButtonVariant.SECONDARY,
                                                    onClick = {
                                                        scope.launch {
                                                            downloadRepository?.deleteDownload(item.downloadId)
                                                            onShowMessage(deletedLabel)
                                                        }
                                                    },
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }

                                            DownloadStatus.COMPLETED -> {
                                                if (!item.savedUriString.isNullOrBlank()) {
                                                    SoftButton(
                                                        text = stringResource(R.string.download_action_play_local),
                                                        leadingIcon = Icons.Rounded.PlayArrow,
                                                        onClick = { onPlayLocalDownload(item) },
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    IconButton(
                                                        onClick = {
                                                            pendingExportItem = item
                                                            safExportLauncher.launch(item.fileName)
                                                        },
                                                        modifier = Modifier.size(48.dp),
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.SaveAlt,
                                                            contentDescription = stringResource(R.string.download_action_export),
                                                            tint = colors.primary,
                                                        )
                                                    }
                                                }
                                                IconButton(
                                                    onClick = {
                                                        scope.launch {
                                                            downloadRepository?.deleteDownload(item.downloadId)
                                                            onShowMessage(deletedLabel)
                                                        }
                                                    },
                                                    modifier = Modifier.size(48.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.DeleteOutline,
                                                        contentDescription = stringResource(R.string.action_delete),
                                                        tint = colors.error,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearHistoryDialog) {
        SoftDialog(
            onDismissRequest = { showClearHistoryDialog = false },
            title = stringResource(R.string.library_history_title),
            body = stringResource(R.string.library_clear_history_confirm),
            confirmLabel = stringResource(R.string.action_clear),
            dismissLabel = stringResource(R.string.action_cancel),
            onConfirm = {
                showClearHistoryDialog = false
                scope.launch { localLibraryRepository.clearWatchHistory() }
            },
            icon = Icons.Rounded.History,
        )
    }

    if (showCreatePlaylistDialog) {
        AlertDialog(
            onDismissRequest = { showCreatePlaylistDialog = false },
            title = { Text(stringResource(R.string.library_new_playlist)) },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    placeholder = { Text(stringResource(R.string.library_playlist_name_hint)) },
                    singleLine = true,
                )
            },
            confirmButton = {
                SoftButton(
                    text = stringResource(R.string.action_create),
                    enabled = newPlaylistName.isNotBlank(),
                    onClick = {
                        val name = newPlaylistName.trim()
                        newPlaylistName = ""
                        showCreatePlaylistDialog = false
                        scope.launch { localLibraryRepository.createPlaylist(name) }
                    },
                )
            },
            dismissButton = {
                SoftButton(
                    text = stringResource(R.string.action_cancel),
                    onClick = { showCreatePlaylistDialog = false },
                    variant = SoftButtonVariant.SECONDARY,
                )
            },
        )
    }
}
