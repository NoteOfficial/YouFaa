package com.tkofficial.youfaa.feature.shorts

import android.view.LayoutInflater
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
import androidx.compose.runtime.mutableIntStateOf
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
import kotlinx.coroutines.delay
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
import com.tkofficial.youfaa.core.network.InnertubeFallbackExtractor
import com.tkofficial.youfaa.core.network.UnifiedVideoRepository
import com.tkofficial.youfaa.core.ui.components.ChannelAvatar
import com.tkofficial.youfaa.core.ui.components.EmptyState
import com.tkofficial.youfaa.core.ui.components.ErrorState
import com.tkofficial.youfaa.core.ui.components.LoadingSkeleton
import com.tkofficial.youfaa.core.ui.components.ScallopedStarburstLoader
import com.tkofficial.youfaa.core.ui.components.SoftButton
import com.tkofficial.youfaa.core.ui.components.SoftIconButton
import com.tkofficial.youfaa.core.ui.components.YouFaaLoaderSize
import com.tkofficial.youfaa.core.util.ShareHelper
import com.tkofficial.youfaa.feature.player.YouTubeEmbedFallbackSurface
import com.tkofficial.youfaa.player.YouFaaAudioFocusHelper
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
                            .setAudioAttributes(audioAttributes, false)
                            .setHandleAudioBecomingNoisy(true)
                            .build()
                            .apply { repeatMode = Player.REPEAT_MODE_ONE }
                    }
                    val shortsAudioFocus = remember(shortsPlayer) {
                        YouFaaAudioFocusHelper(
                            context = context.applicationContext,
                            onPauseRequested = { shortsPlayer.pause() },
                            onResumeRequested = {
                                if (shouldPlay && shortsPlayer.mediaItemCount > 0) {
                                    shortsPlayer.play()
                                }
                            },
                            onDuckChanged = { ducked ->
                                shortsPlayer.volume = if (ducked) 0.3f else 1.0f
                            },
                        )
                    }

                    DisposableEffect(Unit) {
                        onDispose {
                            shortsAudioFocus.abandonFocus()
                            shortsPlayer.release()
                        }
                    }

                    val currentShort = shorts.getOrNull(pagerState.currentPage)
                    var resolvedShort by remember(currentShort?.id) { mutableStateOf<Video?>(null) }
                    var streamFailed by remember(currentShort?.id) { mutableStateOf(false) }
                    var useWebEmbed by remember(currentShort?.id) { mutableStateOf(false) }
                    var isResolvingShort by remember(currentShort?.id) { mutableStateOf(false) }
                    var isBuffering by remember(currentShort?.id) { mutableStateOf(false) }
                    var isPlaying by remember(currentShort?.id) { mutableStateOf(false) }
                    var isPausedByUser by remember(currentShort?.id) { mutableStateOf(false) }
                    var reloadNonce by remember(currentShort?.id) { mutableIntStateOf(0) }
                    val triedShortUrls = remember(currentShort?.id) { mutableSetOf<String>() }
                    var triedDirectFallback by remember(currentShort?.id) { mutableStateOf(false) }
                    val coroutineScope = rememberCoroutineScope()

                    LaunchedEffect(shouldPlay, useWebEmbed) {
                        if (!shouldPlay || useWebEmbed) {
                            shortsPlayer.pause()
                            shortsAudioFocus.abandonFocus()
                        } else if (shortsPlayer.mediaItemCount > 0 && !isPausedByUser) {
                            shortsAudioFocus.requestFocus()
                            shortsPlayer.play()
                        }
                    }

                    fun activateEmbedOrFail(videoId: String?) {
                        shortsPlayer.stop()
                        shortsPlayer.clearMediaItems()
                        isResolvingShort = false
                        isBuffering = false
                        isPlaying = false
                        if (videoId != null && InnertubeFallbackExtractor.CANONICAL_YOUTUBE_ID_REGEX.matches(videoId)) {
                            useWebEmbed = true
                            streamFailed = false
                        } else {
                            useWebEmbed = false
                            streamFailed = true
                        }
                    }

                    fun prepareShortDetail(detailed: Video): Boolean {
                        val muxed = detailed.videoStreams.firstOrNull {
                            !it.videoOnly && !it.isHls && !it.isDash && triedShortUrls.add(it.url)
                        }
                        val hls = detailed.hlsUrl
                        val videoOnly = detailed.videoStreams.firstOrNull {
                            it.videoOnly && triedShortUrls.add(it.url)
                        }
                        val audio = detailed.audioStreams.firstOrNull()

                        val headers = muxed?.httpHeaders?.takeIf { it.isNotEmpty() }
                            ?: videoOnly?.httpHeaders?.takeIf { it.isNotEmpty() }
                            ?: audio?.httpHeaders?.takeIf { it.isNotEmpty() }
                            ?: detailed.httpHeaders
                        val httpFactory = YouFaaExoPlayerStore.createHttpDataSourceFactory(headers)
                        val mediaSourceFactory = DefaultMediaSourceFactory(httpFactory)

                        when {
                            muxed != null -> {
                                shortsPlayer.setMediaSource(
                                    mediaSourceFactory.createMediaSource(MediaItem.fromUri(muxed.url)),
                                )
                            }
                            !hls.isNullOrBlank() && triedShortUrls.add("hls:$hls") -> {
                                val item = MediaItem.Builder()
                                    .setUri(hls)
                                    .setMimeType(MimeTypes.APPLICATION_M3U8)
                                    .build()
                                shortsPlayer.setMediaSource(mediaSourceFactory.createMediaSource(item))
                            }
                            videoOnly != null && audio != null -> {
                                val vs = mediaSourceFactory.createMediaSource(MediaItem.fromUri(videoOnly.url))
                                val aus = ProgressiveMediaSource.Factory(httpFactory)
                                    .createMediaSource(MediaItem.fromUri(audio.url))
                                shortsPlayer.setMediaSource(MergingMediaSource(vs, aus))
                            }
                            else -> return false
                        }
                        if (shouldPlay && !isPausedByUser) {
                            shortsAudioFocus.requestFocus()
                        }
                        shortsPlayer.prepare()
                        shortsPlayer.playWhenReady = shouldPlay && !isPausedByUser
                        if (shouldPlay && !isPausedByUser) {
                            shortsPlayer.play()
                        }
                        return true
                    }

                    fun tryNextOrEmbedFallback(detail: Video?, targetId: String?) {
                        if (detail != null && prepareShortDetail(detail)) return
                        if (!triedDirectFallback && targetId != null) {
                            triedDirectFallback = true
                            isResolvingShort = true
                            coroutineScope.launch {
                                val fallback = videoRepository.getDirectFallbackVideo(prefs, targetId)
                                isResolvingShort = false
                                if (fallback is ApiResult.Success) {
                                    resolvedShort = fallback.data
                                    if (!prepareShortDetail(fallback.data)) {
                                        activateEmbedOrFail(targetId)
                                    }
                                } else {
                                    activateEmbedOrFail(targetId)
                                }
                            }
                        } else {
                            activateEmbedOrFail(targetId)
                        }
                    }

                    DisposableEffect(shortsPlayer, currentShort?.id) {
                        val playerListener = object : Player.Listener {
                            override fun onIsPlayingChanged(playing: Boolean) {
                                isPlaying = playing
                                if (playing) {
                                    isBuffering = false
                                }
                            }

                            override fun onPlaybackStateChanged(playbackState: Int) {
                                isBuffering = playbackState == Player.STATE_BUFFERING
                                if (playbackState == Player.STATE_READY && shortsPlayer.isPlaying) {
                                    isBuffering = false
                                }
                            }

                            override fun onPlayerError(error: PlaybackException) {
                                val detail = resolvedShort
                                val id = detail?.id ?: currentShort?.id
                                tryNextOrEmbedFallback(detail, id)
                            }
                        }
                        shortsPlayer.addListener(playerListener)
                        onDispose { shortsPlayer.removeListener(playerListener) }
                    }

                    LaunchedEffect(currentShort?.id, shouldPlay, reloadNonce) {
                        val item = currentShort ?: return@LaunchedEffect
                        shortsPlayer.stop()
                        shortsPlayer.clearMediaItems()
                        streamFailed = false
                        useWebEmbed = false
                        isPlaying = false
                        isBuffering = false
                        isPausedByUser = false
                        resolvedShort = null
                        triedShortUrls.clear()
                        triedDirectFallback = false

                        if (!shouldPlay) {
                            isResolvingShort = false
                            return@LaunchedEffect
                        }

                        isResolvingShort = true
                        when (val detail = videoRepository.getVideoDetail(prefs, item.id)) {
                            is ApiResult.Failure -> {
                                isResolvingShort = false
                                tryNextOrEmbedFallback(null, item.id)
                            }

                            is ApiResult.Success -> {
                                val detailed = detail.data
                                resolvedShort = detailed
                                isResolvingShort = false
                                if (!prepareShortDetail(detailed)) {
                                    tryNextOrEmbedFallback(detailed, detailed.id)
                                }
                            }
                        }
                    }

                    LaunchedEffect(
                        currentShort?.id,
                        shouldPlay,
                        isPlaying,
                        isPausedByUser,
                        isResolvingShort,
                        useWebEmbed,
                        streamFailed,
                        reloadNonce,
                    ) {
                        val item = currentShort ?: return@LaunchedEffect
                        if (!shouldPlay || isPlaying || isPausedByUser || isResolvingShort || useWebEmbed || streamFailed) {
                            return@LaunchedEffect
                        }
                        val startPos = shortsPlayer.currentPosition
                        delay(7_000L)
                        if (shouldPlay && !isPlaying && !isPausedByUser && !useWebEmbed && !streamFailed &&
                            shortsPlayer.currentPosition <= startPos + 150L
                        ) {
                            tryNextOrEmbedFallback(resolvedShort, item.id)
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

                        fun toggleShortPlayPause() {
                            if (!isCurrentPage) return
                            if (useWebEmbed) {
                                reloadNonce++
                                return
                            }
                            if (shortsPlayer.isPlaying) {
                                shortsPlayer.pause()
                                isPausedByUser = true
                                isPlaying = false
                            } else {
                                isPausedByUser = false
                                if (shortsPlayer.playbackState == Player.STATE_IDLE || shortsPlayer.mediaItemCount == 0) {
                                    reloadNonce++
                                } else {
                                    shortsAudioFocus.requestFocus()
                                    shortsPlayer.playWhenReady = true
                                    shortsPlayer.play()
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(colors.playerBackground)
                                .then(
                                    if (isCurrentPage && useWebEmbed) {
                                        Modifier
                                    } else {
                                        Modifier.clickable { toggleShortPlayPause() }
                                    },
                                ),
                        ) {
                            if (isCurrentPage && useWebEmbed && !streamFailed) {
                                YouTubeEmbedFallbackSurface(
                                    videoId = short.id,
                                    onPlaybackChanged = { playing -> isPlaying = playing },
                                    onFailed = {
                                        useWebEmbed = false
                                        streamFailed = true
                                    },
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else if (isCurrentPage && !streamFailed) {
                                AndroidView(
                                    factory = { ctx ->
                                        val inflated = LayoutInflater.from(ctx)
                                            .inflate(R.layout.youfaa_player_view, null, false) as PlayerView
                                        inflated.apply {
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

                            if (isCurrentPage && !useWebEmbed && !streamFailed &&
                                (isResolvingShort || isBuffering) && !isPlaying
                            ) {
                                ScallopedStarburstLoader(
                                    size = YouFaaLoaderSize.MEDIUM,
                                    modifier = Modifier.align(Alignment.Center),
                                )
                            }

                            if (isCurrentPage && streamFailed) {
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .padding(dimens.lg),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(dimens.sm),
                                ) {
                                    Text(
                                        text = stringResource(R.string.state_content_unavailable_message),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White,
                                    )
                                    SoftButton(
                                        text = stringResource(R.string.action_retry),
                                        leadingIcon = Icons.Rounded.Refresh,
                                        onClick = { reloadNonce++ },
                                    )
                                }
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
                                            text = (if (isCurrentPage) resolvedShort?.title else null) ?: short.title,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = Color.White,
                                            maxLines = if (expandDesc) 6 else 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.clickable { expandDesc = !expandDesc },
                                        )
                                        val desc = (if (isCurrentPage) resolvedShort?.description else null) ?: short.description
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
                                            icon = if (isCurrentPage && isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = stringResource(
                                                if (isCurrentPage && isPlaying) R.string.cd_pause_control else R.string.cd_play_control,
                                            ),
                                            onClick = { toggleShortPlayPause() },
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
