package com.tkofficial.youfaa.feature.playlist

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Share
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.tkofficial.youfaa.core.database.LocalLibraryRepository
import com.tkofficial.youfaa.core.designsystem.LocalHapticsEnabled
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaColors
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaDimens
import com.tkofficial.youfaa.core.model.UiState
import com.tkofficial.youfaa.core.model.Video
import com.tkofficial.youfaa.core.ui.components.EmptyState
import com.tkofficial.youfaa.core.ui.components.ErrorState
import com.tkofficial.youfaa.core.ui.components.LoadingSkeleton
import com.tkofficial.youfaa.core.ui.components.SoftBrandBadge
import com.tkofficial.youfaa.core.ui.components.SoftButton
import com.tkofficial.youfaa.core.ui.components.SoftButtonVariant
import com.tkofficial.youfaa.core.ui.components.SoftCard
import com.tkofficial.youfaa.core.ui.components.SoftDialog
import com.tkofficial.youfaa.core.ui.components.SoftIconButton
import com.tkofficial.youfaa.core.ui.components.VideoCard
import com.tkofficial.youfaa.core.util.ShareHelper
import kotlinx.coroutines.launch

@Composable
fun PublicPlaylistScreen(
    viewModel: PublicPlaylistViewModel,
    onBack: () -> Unit,
    onOpenVideo: (Video, List<Video>) -> Unit,
    onOpenChannel: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalYouFaaColors.current
    val dimens = LocalYouFaaDimens.current
    val context = LocalContext.current

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isLoadingMore by viewModel.isLoadingMore.collectAsStateWithLifecycle()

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
            item(key = "pl_top") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SoftIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back_icon),
                        onClick = onBack,
                    )
                    (uiState as? UiState.Success)?.data?.let { playlist ->
                        SoftIconButton(
                            icon = Icons.Rounded.Share,
                            contentDescription = stringResource(R.string.action_share),
                            onClick = { ShareHelper.sharePlaylist(context, playlist) },
                        )
                    }
                }
            }

            when (val state = uiState) {
                UiState.Loading -> {
                    item(key = "pl_loading") { LoadingSkeleton(itemCount = 3) }
                }

                is UiState.Empty -> {
                    item(key = "pl_empty") {
                        EmptyState(
                            icon = Icons.Rounded.PlaylistPlay,
                            title = stringResource(R.string.state_empty_title),
                            message = stringResource(R.string.state_empty_message),
                        )
                    }
                }

                is UiState.Error -> {
                    item(key = "pl_error") {
                        ErrorState(failure = state.failure, onRetry = viewModel::loadPlaylist)
                    }
                }

                is UiState.Success -> {
                    val playlist = state.data
                    item(key = "pl_header") {
                        SoftCard(elevated = true) {
                            Column(verticalArrangement = Arrangement.spacedBy(dimens.xs)) {
                                SoftBrandBadge(label = stringResource(R.string.playlist_public_badge))
                                Text(
                                    text = playlist.title,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = colors.textPrimary,
                                )
                                val meta = listOfNotNull(
                                    playlist.authorName,
                                    playlist.videoCount?.let {
                                        stringResource(R.string.playlist_videos_count, it)
                                    },
                                ).joinToString(" · ")
                                if (meta.isNotBlank()) {
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                    )
                                }
                                if (playlist.videos.isNotEmpty()) {
                                    SoftButton(
                                        text = stringResource(R.string.action_play_all),
                                        leadingIcon = Icons.Rounded.PlayArrow,
                                        onClick = { onOpenVideo(playlist.videos.first(), playlist.videos) },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }

                    items(playlist.videos, key = { "pub_pl_${it.id}" }) { video ->
                        VideoCard(
                            video = video,
                            onClick = { onOpenVideo(video, playlist.videos) },
                            onChannelClick = {
                                if (video.channelId.isNotBlank()) onOpenChannel(video.channelId)
                            },
                        )
                    }

                    if (playlist.nextPageToken != null) {
                        item(key = "pl_load_more") {
                            SoftButton(
                                text = stringResource(R.string.action_load_more),
                                onClick = viewModel::loadMore,
                                loading = isLoadingMore,
                                variant = SoftButtonVariant.TONAL,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LocalPlaylistDetailScreen(
    playlistId: Long,
    localLibraryRepository: LocalLibraryRepository,
    onBack: () -> Unit,
    onOpenVideo: (Video, List<Video>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalYouFaaColors.current
    val dimens = LocalYouFaaDimens.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val playlist by localLibraryRepository.observePlaylist(playlistId)
        .collectAsStateWithLifecycle(initialValue = null)
    val items by localLibraryRepository.observePlaylistItems(playlistId)
        .collectAsStateWithLifecycle(initialValue = emptyList())

    var showRenameDialog by remember { mutableStateOf(false) }
    var renameText by remember { mutableStateOf("") }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val videos = remember(items) {
        items.map { item ->
            Video(
                id = item.videoId,
                title = item.title,
                channelId = item.channelId,
                channelName = item.channelName,
                thumbnailUrl = item.thumbnailUrl,
                durationSeconds = item.durationSeconds,
            )
        }
    }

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
            item(key = "local_pl_top") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SoftIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back_icon),
                        onClick = onBack,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(dimens.xs)) {
                        SoftIconButton(
                            icon = Icons.Rounded.Edit,
                            contentDescription = stringResource(R.string.action_rename),
                            onClick = {
                                renameText = playlist?.name.orEmpty()
                                showRenameDialog = true
                            },
                            modifier = Modifier.testTag("local_playlist_rename_button"),
                        )
                        SoftIconButton(
                            icon = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.action_delete),
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier.testTag("local_playlist_delete_button"),
                        )
                    }
                }
            }

            item(key = "local_pl_header") {
                SoftCard(elevated = true) {
                    Column(verticalArrangement = Arrangement.spacedBy(dimens.xs)) {
                        SoftBrandBadge(label = stringResource(R.string.playlist_local_badge))
                        Text(
                            text = playlist?.name ?: stringResource(R.string.library_playlists_title),
                            style = MaterialTheme.typography.headlineSmall,
                            color = colors.textPrimary,
                        )
                        val countText = stringResource(R.string.playlist_videos_count, videos.size)
                        Text(
                            text = "$countText · ${stringResource(R.string.library_local_notice)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                        if (videos.isNotEmpty()) {
                            SoftButton(
                                text = stringResource(R.string.action_play_all),
                                leadingIcon = Icons.Rounded.PlayArrow,
                                onClick = { onOpenVideo(videos.first(), videos) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }

            if (items.isEmpty()) {
                item(key = "local_pl_empty") {
                    EmptyState(
                        icon = Icons.Rounded.PlaylistPlay,
                        title = stringResource(R.string.library_empty_title),
                        message = stringResource(R.string.library_empty_subtitle),
                    )
                }
            } else {
                itemsIndexed(items, key = { _, item -> item.id }) { index, entity ->
                    val video = videos[index]
                    SoftCard(onClick = { onOpenVideo(video, videos) }) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(dimens.sm),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entity.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary,
                                    maxLines = 2,
                                )
                                Text(
                                    text = entity.channelName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (hapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    scope.launch { localLibraryRepository.movePlaylistItemUp(items, index) }
                                },
                                enabled = index > 0,
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowUpward,
                                    contentDescription = stringResource(R.string.cd_move_up),
                                    tint = if (index > 0) colors.textPrimary else colors.textDisabled,
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (hapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    scope.launch { localLibraryRepository.movePlaylistItemDown(items, index) }
                                },
                                enabled = index < items.lastIndex,
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDownward,
                                    contentDescription = stringResource(R.string.cd_move_down),
                                    tint = if (index < items.lastIndex) colors.textPrimary else colors.textDisabled,
                                )
                            }
                            IconButton(
                                onClick = {
                                    scope.launch { localLibraryRepository.removePlaylistItem(entity.id) }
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

    if (showRenameDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text(stringResource(R.string.action_rename)) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    placeholder = { Text(stringResource(R.string.library_playlist_name_hint)) },
                    singleLine = true,
                )
            },
            confirmButton = {
                SoftButton(
                    text = stringResource(R.string.action_save),
                    enabled = renameText.isNotBlank(),
                    onClick = {
                        val clean = renameText.trim()
                        showRenameDialog = false
                        scope.launch { localLibraryRepository.renamePlaylist(playlistId, clean) }
                    },
                )
            },
            dismissButton = {
                SoftButton(
                    text = stringResource(R.string.action_cancel),
                    onClick = { showRenameDialog = false },
                    variant = SoftButtonVariant.SECONDARY,
                )
            },
        )
    }

    if (showDeleteConfirm) {
        SoftDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = stringResource(R.string.action_delete),
            body = stringResource(R.string.library_local_notice),
            confirmLabel = stringResource(R.string.action_delete),
            dismissLabel = stringResource(R.string.action_cancel),
            onConfirm = {
                showDeleteConfirm = false
                scope.launch {
                    localLibraryRepository.deletePlaylist(playlistId)
                    onBack()
                }
            },
            icon = Icons.Rounded.DeleteOutline,
        )
    }
}
