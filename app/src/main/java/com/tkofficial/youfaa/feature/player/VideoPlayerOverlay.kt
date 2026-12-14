package com.tkofficial.youfaa.feature.player

import android.app.Activity
import android.content.pm.ActivityInfo
import android.text.format.Formatter
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.R
import com.tkofficial.youfaa.core.database.LocalLibraryRepository
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaColors
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaDimens
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaMotion
import com.tkofficial.youfaa.core.designsystem.softInsetSurface
import com.tkofficial.youfaa.core.designsystem.softRaisedSurface
import com.tkofficial.youfaa.core.download.DownloadEligibilityChecker
import com.tkofficial.youfaa.core.download.DownloadRepository
import com.tkofficial.youfaa.core.model.DownloadEligibility
import com.tkofficial.youfaa.core.model.DownloadOption
import com.tkofficial.youfaa.core.model.DownloadStatus
import com.tkofficial.youfaa.core.model.DownloadUnavailableReason
import com.tkofficial.youfaa.core.model.Video
import com.tkofficial.youfaa.core.network.mapper.ApiErrorMapper
import com.tkofficial.youfaa.core.ui.components.ChannelAvatar
import com.tkofficial.youfaa.core.ui.components.ErrorState
import com.tkofficial.youfaa.core.ui.components.LiquidWaveFillLoader
import com.tkofficial.youfaa.core.ui.components.ScallopedStarburstLoader
import com.tkofficial.youfaa.core.ui.components.SoftBottomSheet
import com.tkofficial.youfaa.core.ui.components.SoftButton
import com.tkofficial.youfaa.core.ui.components.SoftButtonVariant
import com.tkofficial.youfaa.core.ui.components.SoftCard
import com.tkofficial.youfaa.core.ui.components.SoftIconButton
import com.tkofficial.youfaa.core.ui.components.ThemeChip
import com.tkofficial.youfaa.core.ui.components.VideoCard
import com.tkofficial.youfaa.core.ui.components.YouFaaLoaderSize
import com.tkofficial.youfaa.core.ui.components.formatDuration
import com.tkofficial.youfaa.core.util.ShareHelper
import com.tkofficial.youfaa.player.PlayerUiState
import com.tkofficial.youfaa.player.YouFaaPlayerController
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

@Composable
fun MiniPlayerBar(
    state: PlayerUiState,
    onExpand: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val video = state.activeVideo ?: return
    val colors = LocalYouFaaColors.current
    val dimens = LocalYouFaaDimens.current

    SoftCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("mini_player_bar"),
        elevated = true,
        contentPadding = PaddingValues(horizontal = dimens.sm, vertical = dimens.xs),
        onClick = onExpand,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dimens.sm),
        ) {
            Box(
                modifier = Modifier
                    .width(72.dp)
                    .height(44.dp)
                    .clip(RoundedCornerShape(dimens.radiusSmall))
                    .background(colors.playerBackground),
            ) {
                if (!video.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = video.thumbnailUrl,
                        contentDescription = stringResource(R.string.cd_video_thumbnail, video.title),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = video.channelName,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            IconButton(
                onClick = onTogglePlay,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("mini_player_play_button"),
            ) {
                Icon(
                    imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(
                        if (state.isPlaying) R.string.cd_pause_control else R.string.cd_play_control,
                    ),
                    tint = colors.primary,
                )
            }

            if (state.queueIndex + 1 in state.queue.indices) {
                IconButton(
                    onClick = onNext,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("mini_player_next_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = stringResource(R.string.cd_next_video),
                        tint = colors.textPrimary,
                    )
                }
            }

            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("mini_player_close_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.action_close),
                    tint = colors.textSecondary,
                )
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerOverlay(
    playerController: YouFaaPlayerController,
    localLibraryRepository: LocalLibraryRepository,
    downloadRepository: DownloadRepository? = null,
    isInPipMode: Boolean,
    canEnterPip: Boolean,
    onEnterPip: () -> Unit,
    onToggleAudioOnly: (Boolean) -> Unit = { playerController.setAudioOnlyMode(it) },
    onOpenChannel: (String) -> Unit,
    onOpenComments: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by playerController.state.collectAsStateWithLifecycle()
    val video = state.activeVideo ?: return
    val colors = LocalYouFaaColors.current
    val dimens = LocalYouFaaDimens.current
    val motion = LocalYouFaaMotion.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var controlsVisible by remember { mutableStateOf(true) }
    var expandDescription by remember(video.id) { mutableStateOf(false) }
    var showQualitySheet by remember { mutableStateOf(false) }
    var showAudioSheet by remember { mutableStateOf(false) }
    var showCaptionSheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showPlaylistSheet by remember { mutableStateOf(false) }
    var showDownloadSheet by remember { mutableStateOf(false) }
    var selectedDownloadOption by remember(video.id) { mutableStateOf<DownloadOption?>(null) }
    var newPlaylistName by remember { mutableStateOf("") }

    val eligibilityChecker = remember { DownloadEligibilityChecker() }
    val downloadEligibility = remember(video) { eligibilityChecker.evaluate(video) }
    val videoDownloads by (downloadRepository?.observeForVideo(video.id) ?: flowOf(emptyList()))
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val downloadSpeeds by (downloadRepository?.downloadSpeedsBytesPerSec ?: flowOf(emptyMap()))
        .collectAsStateWithLifecycle(initialValue = emptyMap())
    val activeDownload = videoDownloads.firstOrNull {
        it.status == DownloadStatus.DOWNLOADING.name || it.status == DownloadStatus.QUEUED.name
    }

    val isWatchLater by localLibraryRepository.observeIsWatchLater(video.id)
        .collectAsStateWithLifecycle(initialValue = false)
    val isSubscribed by localLibraryRepository.observeIsSubscribed(video.channelId)
        .collectAsStateWithLifecycle(initialValue = false)
    val localPlaylists by localLibraryRepository.localPlaylists
        .collectAsStateWithLifecycle(initialValue = emptyList())

    BackHandler(enabled = state.isExpanded) {
        if (state.isFullscreen) {
            playerController.setFullscreen(false)
        } else {
            playerController.collapseToMiniPlayer()
        }
    }

    val activity = context as? Activity
    DisposableEffect(state.isFullscreen, isInPipMode) {
        if (activity != null && !isInPipMode) {
            activity.requestedOrientation = if (state.isFullscreen) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
        onDispose {
            if (activity != null && !state.isFullscreen) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    if (isInPipMode) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            ExoPlayerSurface(
                playerController = playerController,
                modifier = Modifier.fillMaxSize(),
            )
        }
        return
    }

    val containerModifier = modifier
        .fillMaxSize()
        .background(if (state.isFullscreen) Color.Black else colors.background)
        .then(
            if (state.isFullscreen) {
                Modifier
            } else {
                Modifier
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars)
            },
        )

    Column(modifier = containerModifier) {
        val videoAreaModifier = if (state.isFullscreen) {
            Modifier.fillMaxSize()
        } else {
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
        }

        Box(
            modifier = videoAreaModifier
                .background(colors.playerBackground)
                .clickable { controlsVisible = !controlsVisible },
        ) {
            ExoPlayerSurface(
                playerController = playerController,
                modifier = Modifier.fillMaxSize(),
            )

            if (state.isAudioOnly) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.playerBackground),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!video.thumbnailUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = video.thumbnailUrl,
                            contentDescription = stringResource(R.string.cd_video_thumbnail, video.title),
                            contentScale = ContentScale.Crop,
                            alpha = 0.25f,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(dimens.md),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .softInsetSurface(
                                    colors = colors,
                                    shape = RoundedCornerShape(28.dp),
                                    containerColor = colors.surface.copy(alpha = 0.85f),
                                    cornerRadius = 28.dp,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Headphones,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                        Text(
                            text = stringResource(R.string.player_audio_only_badge),
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                        )
                    }
                }
            }

            if (state.isLoadingStream || state.isBuffering) {
                ScallopedStarburstLoader(
                    size = YouFaaLoaderSize.MEDIUM,
                    modifier = Modifier.align(Alignment.Center),
                )
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = controlsVisible,
                enter = fadeIn(motion.fastTween()),
                exit = fadeOut(motion.fastTween()),
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.44f))
                        .padding(dimens.sm),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = {
                                if (state.isFullscreen) {
                                    playerController.setFullscreen(false)
                                } else {
                                    playerController.collapseToMiniPlayer()
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("player_collapse_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = stringResource(R.string.action_back),
                                tint = Color.White,
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            if (canEnterPip) {
                                IconButton(
                                    onClick = onEnterPip,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("player_pip_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PictureInPictureAlt,
                                        contentDescription = stringResource(R.string.player_pip),
                                        tint = Color.White,
                                    )
                                }
                            }
                            IconButton(
                                onClick = { showQualitySheet = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("player_quality_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.HighQuality,
                                    contentDescription = stringResource(R.string.player_quality),
                                    tint = Color.White,
                                )
                            }
                            if (video.audioStreams.size > 1) {
                                IconButton(
                                    onClick = { showAudioSheet = true },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("player_audio_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.GraphicEq,
                                        contentDescription = stringResource(R.string.player_audio),
                                        tint = Color.White,
                                    )
                                }
                            }
                            if (video.captions.isNotEmpty()) {
                                IconButton(
                                    onClick = { showCaptionSheet = true },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("player_captions_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ClosedCaption,
                                        contentDescription = stringResource(R.string.player_captions),
                                        tint = if (state.selectedCaption != null) colors.primary else Color.White,
                                    )
                                }
                            }
                            IconButton(
                                onClick = { showSpeedSheet = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("player_speed_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Speed,
                                    contentDescription = stringResource(R.string.player_speed),
                                    tint = Color.White,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = playerController::playPreviousInQueue,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("player_previous_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipPrevious,
                                contentDescription = stringResource(R.string.cd_previous_video),
                                tint = Color.White,
                            )
                        }
                        IconButton(
                            onClick = { playerController.seekRelative(-10_000L) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("player_replay_10_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Replay10,
                                contentDescription = stringResource(R.string.cd_replay_10s),
                                tint = Color.White,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .softRaisedSurface(
                                    colors = colors,
                                    shape = RoundedCornerShape(28.dp),
                                    containerColor = colors.primary,
                                    cornerRadius = 28.dp,
                                )
                                .clickable { playerController.togglePlayPause() }
                                .testTag("player_play_button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(
                                    if (state.isPlaying) R.string.cd_pause_control else R.string.cd_play_control,
                                ),
                                tint = colors.onPrimary,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                        IconButton(
                            onClick = { playerController.seekRelative(10_000L) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("player_forward_10_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Forward10,
                                contentDescription = stringResource(R.string.cd_forward_10s),
                                tint = Color.White,
                            )
                        }
                        IconButton(
                            onClick = playerController::playNextInQueue,
                            enabled = state.queueIndex + 1 in state.queue.indices,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("player_next_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = stringResource(R.string.cd_next_video),
                                tint = if (state.queueIndex + 1 in state.queue.indices) Color.White else Color.White.copy(alpha = 0.4f),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = formatDuration(state.positionMs / 1000L),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                        )
                        val durationFloat = state.durationMs.coerceAtLeast(1L).toFloat()
                        Slider(
                            value = (state.positionMs.coerceIn(0L, state.durationMs.coerceAtLeast(0L))).toFloat(),
                            onValueChange = { playerController.seekTo(it.toLong()) },
                            valueRange = 0f..durationFloat,
                            enabled = !video.isLive && state.durationMs > 0L,
                            colors = SliderDefaults.colors(
                                thumbColor = colors.primary,
                                activeTrackColor = colors.primary,
                                inactiveTrackColor = Color.White.copy(alpha = 0.35f),
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = if (video.isLive) {
                                stringResource(R.string.player_live)
                            } else {
                                formatDuration(state.durationMs / 1000L)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (video.isLive) colors.error else Color.White,
                        )
                        IconButton(
                            onClick = { playerController.setFullscreen(!state.isFullscreen) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("player_fullscreen_button"),
                        ) {
                            Icon(
                                imageVector = if (state.isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                contentDescription = stringResource(
                                    if (state.isFullscreen) R.string.cd_fullscreen_exit else R.string.cd_fullscreen_enter,
                                ),
                                tint = Color.White,
                            )
                        }
                    }
                }
            }
        }

        if (!state.isFullscreen) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.TopCenter,
            ) {
                LazyColumn(
                    modifier = Modifier
                        .widthIn(max = dimens.contentMaxWidth)
                        .fillMaxSize(),
                    contentPadding = PaddingValues(dimens.md),
                    verticalArrangement = Arrangement.spacedBy(dimens.md),
                ) {
                    state.error?.let { err ->
                        item(key = "player_error") {
                            ErrorState(
                                failure = ApiErrorMapper.toAppFailure(err),
                                onRetry = playerController::retryActive,
                            )
                        }
                    }

                    item(key = "player_details") {
                        SoftCard(contentPadding = PaddingValues(dimens.md)) {
                            Column(
                                modifier = Modifier.animateContentSize(motion.navSpring()),
                                verticalArrangement = Arrangement.spacedBy(dimens.sm),
                            ) {
                                Text(
                                    text = video.title,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = colors.textPrimary,
                                    modifier = Modifier.clickable { expandDescription = !expandDescription },
                                )
                                val likesLabel = video.likeCount?.let {
                                    stringResource(R.string.player_likes_count, it.toString())
                                }
                                val meta = listOfNotNull(
                                    video.viewsText,
                                    likesLabel,
                                    video.publishedText,
                                    state.selectedQuality?.qualityLabel,
                                )
                                if (meta.isNotEmpty()) {
                                    Text(
                                        text = meta.joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                    )
                                }
                                if (expandDescription && !video.description.isNullOrBlank()) {
                                    Text(
                                        text = video.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(dimens.sm),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable(enabled = video.channelId.isNotBlank()) {
                                                playerController.collapseToMiniPlayer()
                                                onOpenChannel(video.channelId)
                                            },
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(dimens.sm),
                                    ) {
                                        ChannelAvatar(
                                            name = video.channelName.ifBlank { "Y" },
                                            avatarUrl = video.channelAvatarUrl,
                                            size = 40.dp,
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Text(
                                                text = video.channelName,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (video.channelVerified) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Verified,
                                                    contentDescription = stringResource(R.string.cd_verified_badge),
                                                    tint = colors.primary,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                            }
                                        }
                                    }
                                    if (video.channelId.isNotBlank()) {
                                        SoftButton(
                                            text = stringResource(
                                                if (isSubscribed) R.string.player_subscribed_local else R.string.player_subscribe_local,
                                            ),
                                            onClick = {
                                                scope.launch {
                                                    localLibraryRepository.toggleSubscription(
                                                        channel = com.tkofficial.youfaa.core.model.Channel(
                                                            id = video.channelId,
                                                            name = video.channelName,
                                                            avatarUrl = video.channelAvatarUrl,
                                                        ),
                                                        currentlySubscribed = isSubscribed,
                                                    )
                                                }
                                            },
                                            variant = if (isSubscribed) SoftButtonVariant.TONAL else SoftButtonVariant.PRIMARY,
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                        )
                                    }
                                }

                                LazyRow(horizontalArrangement = Arrangement.spacedBy(dimens.xs)) {
                                    item(key = "act_wl") {
                                        ThemeChip(
                                            label = stringResource(
                                                if (isWatchLater) R.string.player_saved else R.string.player_watch_later,
                                            ),
                                            selected = isWatchLater,
                                            leadingIcon = if (isWatchLater) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                            onClick = {
                                                scope.launch {
                                                    localLibraryRepository.toggleWatchLater(video, isWatchLater)
                                                }
                                            },
                                        )
                                    }
                                    item(key = "act_pl") {
                                        ThemeChip(
                                            label = stringResource(R.string.player_save_playlist),
                                            selected = false,
                                            leadingIcon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                            onClick = { showPlaylistSheet = true },
                                        )
                                    }
                                    item(key = "act_audio_only") {
                                        ThemeChip(
                                            label = stringResource(
                                                if (state.isAudioOnly) R.string.player_video_mode else R.string.player_audio_only,
                                            ),
                                            selected = state.isAudioOnly,
                                            leadingIcon = if (state.isAudioOnly) Icons.Rounded.Videocam else Icons.Rounded.Headphones,
                                            onClick = { onToggleAudioOnly(!state.isAudioOnly) },
                                            modifier = Modifier.testTag("player_audio_only_chip"),
                                        )
                                    }
                                    if (downloadRepository != null && !state.isLocalFile) {
                                        item(key = "act_download") {
                                            ThemeChip(
                                                label = if (activeDownload != null) {
                                                    stringResource(R.string.download_status_downloading)
                                                } else {
                                                    stringResource(R.string.player_download)
                                                },
                                                selected = activeDownload != null,
                                                leadingIcon = Icons.Rounded.Download,
                                                onClick = {
                                                    if (downloadEligibility is DownloadEligibility.Eligible) {
                                                        selectedDownloadOption = downloadEligibility.options.firstOrNull()
                                                    }
                                                    showDownloadSheet = true
                                                },
                                                modifier = Modifier.testTag("player_download_chip"),
                                            )
                                        }
                                    }
                                    item(key = "act_comments") {
                                        ThemeChip(
                                            label = stringResource(R.string.player_comments),
                                            selected = false,
                                            leadingIcon = Icons.AutoMirrored.Rounded.Comment,
                                            onClick = { onOpenComments(video.id) },
                                        )
                                    }
                                    item(key = "act_share") {
                                        ThemeChip(
                                            label = stringResource(R.string.action_share),
                                            selected = false,
                                            leadingIcon = Icons.Rounded.Share,
                                            onClick = { ShareHelper.shareVideo(context, video) },
                                        )
                                    }
                                }
                                if (activeDownload != null) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .softInsetSurface(
                                                colors = colors,
                                                shape = RoundedCornerShape(dimens.radiusMedium),
                                                cornerRadius = dimens.radiusMedium,
                                            )
                                            .padding(dimens.sm),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(dimens.sm),
                                    ) {
                                        LiquidWaveFillLoader(
                                            bytesDownloaded = activeDownload.bytesDownloaded,
                                            totalBytes = activeDownload.totalBytes,
                                            size = YouFaaLoaderSize.MEDIUM,
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = activeDownload.qualityLabel,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = colors.textPrimary,
                                            )
                                            val speedBps = downloadSpeeds[activeDownload.downloadId]?.takeIf {
                                                activeDownload.status == DownloadStatus.DOWNLOADING.name && it > 0L
                                            }
                                            Text(
                                                text = when {
                                                    activeDownload.totalBytes > 0L && speedBps != null ->
                                                        stringResource(
                                                            R.string.download_progress_bytes_speed,
                                                            Formatter.formatShortFileSize(context, activeDownload.bytesDownloaded),
                                                            Formatter.formatShortFileSize(context, activeDownload.totalBytes),
                                                            Formatter.formatShortFileSize(context, speedBps),
                                                        )
                                                    activeDownload.totalBytes > 0L ->
                                                        stringResource(
                                                            R.string.download_progress_bytes,
                                                            Formatter.formatShortFileSize(context, activeDownload.bytesDownloaded),
                                                            Formatter.formatShortFileSize(context, activeDownload.totalBytes),
                                                        )
                                                    speedBps != null ->
                                                        stringResource(
                                                            R.string.download_progress_unknown_speed,
                                                            Formatter.formatShortFileSize(context, speedBps),
                                                        )
                                                    else -> stringResource(R.string.download_progress_unknown)
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textSecondary,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val upNext = state.queue.filter { it.id != video.id }
                    if (upNext.isNotEmpty()) {
                        item(key = "up_next_header") {
                            Text(
                                text = stringResource(R.string.player_related),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary,
                            )
                        }
                        items(upNext, key = { "rel_${it.id}" }) { nextVideo ->
                            VideoCard(
                                video = nextVideo,
                                onClick = { playerController.openVideo(nextVideo, state.queue) },
                                onChannelClick = {
                                    if (nextVideo.channelId.isNotBlank()) {
                                        playerController.collapseToMiniPlayer()
                                        onOpenChannel(nextVideo.channelId)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showQualitySheet) {
        SoftBottomSheet(
            onDismissRequest = { showQualitySheet = false },
            title = stringResource(R.string.player_quality),
        ) {
            if (!video.hlsUrl.isNullOrBlank() || !video.dashUrl.isNullOrBlank()) {
                SoftButton(
                    text = stringResource(R.string.player_auto_adaptive),
                    onClick = {
                        playerController.selectQuality(null)
                        showQualitySheet = false
                    },
                    variant = if (state.selectedQuality == null) SoftButtonVariant.PRIMARY else SoftButtonVariant.SECONDARY,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            video.videoStreams.forEach { variant ->
                val selected = state.selectedQuality?.url == variant.url
                SoftButton(
                    text = variant.qualityLabel + if (variant.fps > 30) " ${variant.fps}fps" else "",
                    onClick = {
                        playerController.selectQuality(variant)
                        showQualitySheet = false
                    },
                    variant = if (selected) SoftButtonVariant.PRIMARY else SoftButtonVariant.SECONDARY,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (showAudioSheet) {
        SoftBottomSheet(
            onDismissRequest = { showAudioSheet = false },
            title = stringResource(R.string.player_audio),
        ) {
            video.audioStreams.forEach { audio ->
                val label = listOfNotNull(
                    audio.languageName ?: audio.languageCode,
                    audio.qualityLabel.takeIf { it.isNotBlank() },
                ).joinToString(" · ").ifBlank {
                    stringResource(R.string.player_audio_kbps, audio.bitrate / 1000)
                }
                val selected = state.selectedAudio?.url == audio.url
                SoftButton(
                    text = label,
                    onClick = {
                        playerController.selectAudio(audio)
                        showAudioSheet = false
                    },
                    variant = if (selected) SoftButtonVariant.PRIMARY else SoftButtonVariant.SECONDARY,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (showCaptionSheet) {
        SoftBottomSheet(
            onDismissRequest = { showCaptionSheet = false },
            title = stringResource(R.string.player_captions),
        ) {
            SoftButton(
                text = stringResource(R.string.player_captions_off),
                onClick = {
                    playerController.selectCaption(null)
                    showCaptionSheet = false
                },
                variant = if (state.selectedCaption == null) SoftButtonVariant.PRIMARY else SoftButtonVariant.SECONDARY,
                modifier = Modifier.fillMaxWidth(),
            )
            video.captions.forEach { caption ->
                val selected = state.selectedCaption?.url == caption.url
                SoftButton(
                    text = caption.label,
                    onClick = {
                        playerController.selectCaption(caption)
                        showCaptionSheet = false
                    },
                    variant = if (selected) SoftButtonVariant.PRIMARY else SoftButtonVariant.SECONDARY,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (showSpeedSheet) {
        val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
        SoftBottomSheet(
            onDismissRequest = { showSpeedSheet = false },
            title = stringResource(R.string.player_speed),
        ) {
            speeds.forEach { spd ->
                val selected = kotlin.math.abs(state.playbackSpeed - spd) < 0.01f
                SoftButton(
                    text = "${spd}x",
                    onClick = {
                        playerController.setPlaybackSpeed(spd)
                        showSpeedSheet = false
                    },
                    variant = if (selected) SoftButtonVariant.PRIMARY else SoftButtonVariant.SECONDARY,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (showPlaylistSheet) {
        SoftBottomSheet(
            onDismissRequest = { showPlaylistSheet = false },
            title = stringResource(R.string.library_playlists_title),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(dimens.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    placeholder = { Text(stringResource(R.string.library_playlist_name_hint)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                SoftButton(
                    text = stringResource(R.string.action_create),
                    enabled = newPlaylistName.isNotBlank(),
                    onClick = {
                        val name = newPlaylistName.trim()
                        newPlaylistName = ""
                        scope.launch {
                            val id = localLibraryRepository.createPlaylist(name)
                            localLibraryRepository.addVideoToPlaylist(id, video)
                            onShowMessage(name)
                            showPlaylistSheet = false
                        }
                    },
                )
            }
            Spacer(modifier = Modifier.height(dimens.xs))
            localPlaylists.forEach { pl ->
                SoftButton(
                    text = pl.name,
                    onClick = {
                        scope.launch {
                            localLibraryRepository.addVideoToPlaylist(pl.id, video)
                            onShowMessage(pl.name)
                            showPlaylistSheet = false
                        }
                    },
                    variant = SoftButtonVariant.TONAL,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (showDownloadSheet && downloadRepository != null) {
        SoftBottomSheet(
            onDismissRequest = { showDownloadSheet = false },
            title = stringResource(R.string.download_sheet_title),
        ) {
            when (val eligibility = downloadEligibility) {
                is DownloadEligibility.Unavailable -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .softInsetSurface(
                                colors = colors,
                                shape = RoundedCornerShape(dimens.radiusMedium),
                                cornerRadius = dimens.radiusMedium,
                            )
                            .padding(dimens.md),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(dimens.sm),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = colors.warning,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = stringResource(R.string.download_unavailable_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary,
                            )
                            val reasonRes = when (eligibility.reason) {
                                DownloadUnavailableReason.LIVE_STREAM -> R.string.download_reason_live
                                DownloadUnavailableReason.HLS_OR_DASH_ONLY -> R.string.download_reason_hls_dash_only
                                DownloadUnavailableReason.NO_DIRECT_STREAM -> R.string.download_reason_no_direct_stream
                                DownloadUnavailableReason.INVALID_URL -> R.string.download_reason_invalid_url
                            }
                            Text(
                                text = stringResource(reasonRes),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                        }
                    }
                }

                is DownloadEligibility.Eligible -> {
                    Text(
                        text = stringResource(R.string.download_rights_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                    eligibility.options.forEach { option ->
                        val chosen = selectedDownloadOption?.id == option.id
                        SoftButton(
                            text = option.label,
                            onClick = { selectedDownloadOption = option },
                            variant = if (chosen) SoftButtonVariant.PRIMARY else SoftButtonVariant.SECONDARY,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    val activeOption = selectedDownloadOption ?: eligibility.options.first()
                    val startedText = stringResource(R.string.download_started, activeOption.qualityLabel)
                    SoftButton(
                        text = stringResource(R.string.download_confirm_start),
                        leadingIcon = Icons.Rounded.Download,
                        onClick = {
                            showDownloadSheet = false
                            scope.launch {
                                downloadRepository.enqueueDownload(video, activeOption)
                                onShowMessage(startedText)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("confirm_download_button"),
                    )
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun ExoPlayerSurface(
    playerController: YouFaaPlayerController,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                player = playerController.exoPlayer
            }
        },
        update = { view ->
            if (view.player !== playerController.exoPlayer) {
                view.player = playerController.exoPlayer
            }
        },
        modifier = modifier,
    )
}
