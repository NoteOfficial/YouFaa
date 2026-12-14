package com.tkofficial.youfaa.feature.shorts

import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import kotlinx.coroutines.launch
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R
import com.tkofficial.youfaa.core.designsystem.LocalAppPreferences
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaColors
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaDimens
import com.tkofficial.youfaa.core.model.ApiResult
import com.tkofficial.youfaa.core.model.UiState
import com.tkofficial.youfaa.core.model.Video
import com.tkofficial.youfaa.core.network.UnifiedVideoRepository
import com.tkofficial.youfaa.core.ui.components.ChannelAvatar
import com.tkofficial.youfaa.core.ui.components.EmptyState
import com.tkofficial.youfaa.core.ui.components.ErrorState
import com.tkofficial.youfaa.core.ui.components.LoadingSkeleton
import com.tkofficial.youfaa.core.ui.components.ScallopedStarburstLoader
import com.tkofficial.youfaa.core.ui.components.SoftIconButton
import com.tkofficial.youfaa.core.ui.components.YouFaaLoaderSize
import com.tkofficial.youfaa.core.util.ShareHelper
import com.tkofficial.youfaa.player.YouFaaExoPlayerStore

@OptIn(UnstableApi::class)
@Composable
fun ShortsScreen(
    viewModel: ShortsViewModel,
    videoRepository: UnifiedVideoRepository,
    isScreenActive: Boolean,
    onOpenChannel: (String) -> Unit,
    onOpenComments: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalYouFaaColors.current
    val dimens = LocalYouFaaDimens.current
    val prefs = LocalAppPreferences.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var isResumed by remember { mutableStateOf(true) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isResumed = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> isResumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = dimens.contentMaxWidth)
                .fillMaxSize()
                .padding(bottom = dimens.navigationBottomClearance),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = dimens.md, vertical = dimens.sm),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.shorts_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = stringResource(R.string.shorts_disclaimer),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                        maxLines = 2,
                    )
                }
                SoftIconButton(
                    icon = Icons.Rounded.Refresh,
                    contentDescription = stringResource(R.string.action_refresh),
                    onClick = viewModel::refresh,
                    modifier = Modifier.testTag("shorts_refresh_button"),
                )
            }

            when (val state = uiState) {
                UiState.Loading -> {
                    Box(modifier = Modifier.padding(dimens.md)) {
                        LoadingSkeleton(itemCount = 1)
                    }
                }

                is UiState.Empty -> {
                    Box(modifier = Modifier.padding(dimens.md)) {
                        EmptyState(
                            icon = Icons.Rounded.Whatshot,
                            title = stringResource(state.reason.titleRes),
                            message = stringResource(state.reason.messageRes),
                            actionLabel = stringResource(R.string.action_refresh),
                            onAction = viewModel::refresh,
                        )
                    }
                }

                is UiState.Error -> {
                    Box(modifier = Modifier.padding(dimens.md)) {
                        ErrorState(
                            failure = state.failure,
                            onRetry = viewModel::retry,
                        )
                    }
                }

                is UiState.Success -> {
                    val shorts = state.data
                    val pagerState = rememberPagerState(pageCount = { shorts.size })
                    val shouldPlay = isScreenActive && isResumed

                    val shortsPlayer = remember {
                        val audioAttributes = AudioAttributes.Builder()
                            .setUsage(C.USAGE_MEDIA)
                            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                            .build()
                        ExoPlayer.Builder(context.applicationContext)
                            .setMediaSourceFactory(
                                DefaultMediaSourceFactory(YouFaaExoPlayerStore.getHttpDataSourceFactory()),
                            )
                            .setAudioAttributes(audioAttributes, true)
                            .setHandleAudioBecomingNoisy(true)
                            .build()
                            .apply { repeatMode = Player.REPEAT_MODE_ONE }
                    }

                    DisposableEffect(Unit) {
                        onDispose {
                            shortsPlayer.release()
                        }
                    }

                    LaunchedEffect(shouldPlay) {
                        if (!shouldPlay) {
                            shortsPlayer.pause()
                        } else if (shortsPlayer.mediaItemCount > 0) {
                            shortsPlayer.play()
                        }
                    }

                    val currentShort = shorts.getOrNull(pagerState.currentPage)
                    var resolvedShort by remember(currentShort?.id) { mutableStateOf<Video?>(null) }
                    var streamFailed by remember(currentShort?.id) { mutableStateOf(false) }
                    val triedShortUrls = remember(currentShort?.id) { mutableSetOf<String>() }
                    var triedDirectFallback by remember(currentShort?.id) { mutableStateOf(false) }
                    val coroutineScope = rememberCoroutineScope()

                    fun prepareShortDetail(detailed: Video): Boolean {
                        val httpFactory = YouFaaExoPlayerStore.getHttpDataSourceFactory()
                        val muxed = detailed.videoStreams.firstOrNull {
                            !it.videoOnly && !it.isHls && !it.isDash && triedShortUrls.add(it.url)
                        }
                        val hls = detailed.hlsUrl
                        val videoOnly = detailed.videoStreams.firstOrNull {
                            it.videoOnly && triedShortUrls.add(it.url)
                        }
                        val audio = detailed.audioStreams.firstOrNull()

                        when {
                            muxed != null -> {
                                shortsPlayer.setMediaItem(MediaItem.fromUri(muxed.url))
                            }
                            !hls.isNullOrBlank() && triedShortUrls.add("hls:$hls") -> {
                                shortsPlayer.setMediaItem(
                                    MediaItem.Builder()
                                        .setUri(hls)
                                        .setMimeType(MimeTypes.APPLICATION_M3U8)
                                        .build(),
                                )
                            }
                            videoOnly != null && audio != null -> {
                                val vs = DefaultMediaSourceFactory(httpFactory)
                                    .createMediaSource(MediaItem.fromUri(videoOnly.url))
                                val aus = ProgressiveMediaSource.Factory(httpFactory)
                                    .createMediaSource(MediaItem.fromUri(audio.url))
                                shortsPlayer.setMediaSource(MergingMediaSource(vs, aus))
                            }
                            else -> return false
                        }
                        shortsPlayer.prepare()
                        shortsPlayer.playWhenReady = shouldPlay
                        return true
                    }

                    DisposableEffect(shortsPlayer, currentShort?.id) {
                        val errListener = object : Player.Listener {
                            override fun onPlayerError(error: PlaybackException) {
                                val detail = resolvedShort ?: return
                                if (prepareShortDetail(detail)) return
                                if (!triedDirectFallback) {
                                    triedDirectFallback = true
                                    coroutineScope.launch {
                                        val fallback = videoRepository.getDirectFallbackVideo(prefs, detail.id)
                                        if (fallback is ApiResult.Success) {
                                            resolvedShort = fallback.data
                                            if (!prepareShortDetail(fallback.data)) {
                                                streamFailed = true
                                            }
                                        } else {
                                            streamFailed = true
                                        }
                                    }
                                } else {
                                    streamFailed = true
                                }
                            }
                        }
                        shortsPlayer.addListener(errListener)
                        onDispose { shortsPlayer.removeListener(errListener) }
                    }

                    LaunchedEffect(currentShort?.id, shouldPlay) {
                        val item = currentShort ?: return@LaunchedEffect
                        shortsPlayer.stop()
                        shortsPlayer.clearMediaItems()
                        streamFailed = false
                        resolvedShort = null
                        triedShortUrls.clear()
                        triedDirectFallback = false

                        if (!shouldPlay) return@LaunchedEffect

                        when (val detail = videoRepository.getVideoDetail(prefs, item.id)) {
                            is ApiResult.Failure -> {
                                streamFailed = true
                            }

                            is ApiResult.Success -> {
                                val detailed = detail.data
                                resolvedShort = detailed
                                if (!prepareShortDetail(detailed)) {
                                    streamFailed = true
                                }
                            }
                        }
                    }

                    VerticalPager(
                        state = pagerState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = dimens.md)
                            .clip(RoundedCornerShape(dimens.radiusLarge)),
                    ) { pageIndex ->
                        val short = shorts[pageIndex]
                        val isCurrentPage = pagerState.currentPage == pageIndex
                        var expandDesc by remember(short.id) { mutableStateOf(false) }
                        var isPausedManual by remember(short.id) { mutableStateOf(false) }

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(colors.playerBackground)
                                .clickable {
                                    if (isCurrentPage) {
                                        if (shortsPlayer.isPlaying) {
                                            shortsPlayer.pause()
                                            isPausedManual = true
                                        } else {
                                            shortsPlayer.play()
                                            isPausedManual = false
                                        }
                                    }
                                },
                        ) {
                            if (isCurrentPage && !streamFailed) {
                                AndroidView(
                                    factory = { ctx ->
                                        PlayerView(ctx).apply {
                                            useController = false
                                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                            layoutParams = ViewGroup.LayoutParams(
                                                ViewGroup.LayoutParams.MATCH_PARENT,
                                                ViewGroup.LayoutParams.MATCH_PARENT,
                                            )
                                            player = shortsPlayer
                                        }
                                    },
                                    update = { view ->
                                        if (view.player !== shortsPlayer) {
                                            view.player = shortsPlayer
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }

                            if (isCurrentPage && resolvedShort == null && !streamFailed) {
                                ScallopedStarburstLoader(
                                    size = YouFaaLoaderSize.MEDIUM,
                                    modifier = Modifier.align(Alignment.Center),
                                )
                            }

                            if (isCurrentPage && streamFailed) {
                                Text(
                                    text = stringResource(R.string.state_content_unavailable_message),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .padding(dimens.lg),
                                )
                            }

                            // Bottom metadata + actions overlay
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)),
                                        ),
                                    )
                                    .padding(dimens.md),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.Bottom,
                                    horizontalArrangement = Arrangement.spacedBy(dimens.sm),
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.clickable {
                                                if (short.channelId.isNotBlank()) onOpenChannel(short.channelId)
                                            },
                                        ) {
                                            ChannelAvatar(
                                                name = short.channelName.ifBlank { "Y" },
                                                avatarUrl = short.channelAvatarUrl,
                                                size = 34.dp,
                                            )
                                            Text(
                                                text = short.channelName,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = Color.White,
                                                maxLines = 1,
                                            )
                                        }
                                        Text(
                                            text = resolvedShort?.title ?: short.title,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = Color.White,
                                            maxLines = if (expandDesc) 6 else 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.clickable { expandDesc = !expandDesc },
                                        )
                                        val desc = resolvedShort?.description ?: short.description
                                        if (expandDesc && !desc.isNullOrBlank()) {
                                            Text(
                                                text = desc,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color.White.copy(alpha = 0.85f),
                                                maxLines = 4,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }

                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        SoftIconButton(
                                            icon = if (isPausedManual) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                            contentDescription = stringResource(R.string.cd_play_control),
                                            onClick = {
                                                if (shortsPlayer.isPlaying) {
                                                    shortsPlayer.pause()
                                                    isPausedManual = true
                                                } else {
                                                    shortsPlayer.play()
                                                    isPausedManual = false
                                                }
                                            },
                                        )
                                        SoftIconButton(
                                            icon = Icons.AutoMirrored.Rounded.Comment,
                                            contentDescription = stringResource(R.string.player_comments),
                                            onClick = { onOpenComments(short.id) },
                                        )
                                        SoftIconButton(
                                            icon = Icons.Rounded.Share,
                                            contentDescription = stringResource(R.string.action_share),
                                            onClick = { ShareHelper.shareVideo(context, short) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(dimens.xs))
                }
            }
        }
    }
}
