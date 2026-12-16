package com.tkofficial.youfaa.player

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.tkofficial.youfaa.core.database.LocalLibraryRepository
import com.tkofficial.youfaa.core.model.ApiResult
import com.tkofficial.youfaa.core.model.AppError
import com.tkofficial.youfaa.core.model.AudioStream
import com.tkofficial.youfaa.core.model.CaptionTrack
import com.tkofficial.youfaa.core.model.StreamVariant
import com.tkofficial.youfaa.core.model.UserPreferences
import com.tkofficial.youfaa.core.model.Video
import com.tkofficial.youfaa.core.network.InnertubeFallbackExtractor
import com.tkofficial.youfaa.core.network.UnifiedVideoRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlayerUiState(
    val activeVideo: Video? = null,
    val queue: List<Video> = emptyList(),
    val queueIndex: Int = -1,
    val isExpanded: Boolean = false,
    val isFullscreen: Boolean = false,
    val isLoadingStream: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val selectedQuality: StreamVariant? = null,
    val selectedAudio: AudioStream? = null,
    val selectedCaption: CaptionTrack? = null,
    val error: AppError? = null,
    val fallbackAttempted: Boolean = false,
    val isAudioOnly: Boolean = false,
    val isLocalFile: Boolean = false,
    val isWebEmbedFallback: Boolean = false,
)

@OptIn(UnstableApi::class)
class YouFaaPlayerController(
    private val context: Context,
    private val videoRepository: UnifiedVideoRepository,
    private val localLibraryRepository: LocalLibraryRepository,
    private val preferencesProvider: () -> UserPreferences,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val exoPlayer: ExoPlayer = YouFaaExoPlayerStore.getOrCreate(context)

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private val audioFocusHelper = YouFaaAudioFocusHelper(
        context = context,
        onPauseRequested = { exoPlayer.pause() },
        onResumeRequested = {
            if (!_state.value.isWebEmbedFallback && exoPlayer.mediaItemCount > 0) {
                exoPlayer.play()
            }
        },
        onDuckChanged = { ducked ->
            exoPlayer.volume = if (ducked) 0.3f else 1.0f
        },
    )

    private var loadJob: Job? = null
    private var progressTickerJob: Job? = null
    private var stallWatchdogJob: Job? = null
    private var serviceStarted = false
    private var mediaControllerFuture: ListenableFuture<MediaController>? = null
    private var preparedAudioOnlyStream = false
    private var directFallbackAttempted = false
    private var lastNativeError: AppError? = null
    private val attemptedStreamKeys = mutableSetOf<String>()

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (_state.value.isWebEmbedFallback) return
            _state.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) {
                stallWatchdogJob?.cancel()
                promoteForegroundServiceIfEnabled()
                startProgressTicker()
            } else {
                persistCurrentProgress()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (_state.value.isWebEmbedFallback) return
            val buffering = playbackState == Player.STATE_BUFFERING
            val duration = exoPlayer.duration.takeIf { it > 0L } ?: _state.value.durationMs
            _state.update { it.copy(isBuffering = buffering, durationMs = duration) }
            if (playbackState == Player.STATE_ENDED) {
                stallWatchdogJob?.cancel()
                persistCurrentProgress()
                audioFocusHelper.abandonFocus()
                if (preferencesProvider().autoplayNext) {
                    playNextInQueue()
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            stallWatchdogJob?.cancel()
            val current = _state.value
            val activeVideo = current.activeVideo
            if (activeVideo == null || current.isLocalFile) {
                audioFocusHelper.abandonFocus()
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        error = AppError.ProviderUnavailable(activeVideo?.instanceBaseUrl),
                    )
                }
                return
            }

            handleStreamFailureOrFallback(activeVideo, current.positionMs, current.fallbackAttempted)
        }
    }

    init {
        exoPlayer.addListener(listener)
    }

    private fun handleStreamFailureOrFallback(
        activeVideo: Video,
        positionMs: Long,
        fallbackAttempted: Boolean,
    ) {
        if (attemptNextCandidateStream(activeVideo, positionMs)) {
            return
        }

        if (!fallbackAttempted) {
            attemptAlternativeProviderPlayback(activeVideo, positionMs)
        } else if (!directFallbackAttempted) {
            attemptDirectFallbackPlayback(activeVideo, positionMs, lastNativeError)
        } else {
            val finalError = lastNativeError ?: AppError.ProviderUnavailable(activeVideo.instanceBaseUrl)
            finishWithNativeFailure(activeVideo, finalError)
        }
    }

    fun openVideo(
        video: Video,
        queue: List<Video> = emptyList(),
        expandPlayer: Boolean = true,
    ) {
        loadJob?.cancel()
        stallWatchdogJob?.cancel()
        persistCurrentProgress()
        attemptedStreamKeys.clear()
        directFallbackAttempted = false
        lastNativeError = null

        val effectiveQueue = if (queue.isNotEmpty()) queue else listOf(video)
        val index = effectiveQueue.indexOfFirst { it.id == video.id }.let { if (it >= 0) it else 0 }

        _state.update {
            it.copy(
                activeVideo = video,
                queue = effectiveQueue,
                queueIndex = index,
                isExpanded = expandPlayer,
                isLoadingStream = true,
                error = null,
                fallbackAttempted = false,
                isAudioOnly = preferencesProvider().audioOnlyMode,
                isLocalFile = false,
                isWebEmbedFallback = false,
                selectedQuality = null,
                selectedAudio = null,
                selectedCaption = null,
                positionMs = 0L,
                durationMs = (video.durationSeconds * 1000L).coerceAtLeast(0L),
            )
        }

        loadJob = scope.launch {
            val prefs = preferencesProvider()
            val savedProgress = localLibraryRepository.getWatchProgress(video.id)
            val resumeMs = savedProgress?.positionMs ?: 0L

            when (val detailResult = videoRepository.getVideoDetail(prefs, video.id)) {
                is ApiResult.Failure -> {
                    lastNativeError = detailResult.error
                    finishWithNativeFailure(video, detailResult.error)
                }

                is ApiResult.Success -> {
                    val detailed = detailResult.data
                    val captions = if (detailed.captions.isEmpty()) {
                        when (val capRes = videoRepository.getCaptions(prefs, detailed.id)) {
                            is ApiResult.Success -> capRes.data
                            is ApiResult.Failure -> emptyList()
                        }
                    } else {
                        detailed.captions
                    }

                    val finalVideo = detailed.copy(captions = captions)
                    localLibraryRepository.recordWatchHistory(finalVideo)

                    val defaultQuality = selectInitialQuality(finalVideo, prefs)
                    val defaultAudio = finalVideo.audioStreams.firstOrNull()

                    val mergedQueue = if (effectiveQueue.size <= 1 && finalVideo.relatedVideos.isNotEmpty()) {
                        listOf(finalVideo) + finalVideo.relatedVideos.take(15)
                    } else {
                        effectiveQueue
                    }

                    _state.update {
                        it.copy(
                            activeVideo = finalVideo,
                            queue = mergedQueue,
                            queueIndex = mergedQueue.indexOfFirst { q -> q.id == finalVideo.id }.coerceAtLeast(0),
                            isLoadingStream = false,
                            selectedQuality = defaultQuality,
                            selectedAudio = defaultAudio,
                            durationMs = (finalVideo.durationSeconds * 1000L).coerceAtLeast(0L),
                        )
                    }

                    prepareAndPlay(
                        video = finalVideo,
                        variant = defaultQuality,
                        audio = defaultAudio,
                        caption = null,
                        startPositionMs = resumeMs,
                    )
                }
            }
        }
    }

    private fun attemptNextCandidateStream(video: Video, positionMs: Long): Boolean {
        val currentState = _state.value
        val fallbackAudio = currentState.selectedAudio ?: video.audioStreams.firstOrNull()

        // 1. Try untried muxed stream
        val untriedMuxed = video.videoStreams.firstOrNull {
            !it.videoOnly && !it.isHls && !it.isDash && attemptedStreamKeys.add("v:${it.url}")
        }
        if (untriedMuxed != null) {
            _state.update { it.copy(selectedQuality = untriedMuxed, error = null) }
            prepareAndPlay(video, untriedMuxed, fallbackAudio, currentState.selectedCaption, positionMs)
            return true
        }

        // 2. Try HLS manifest
        val hls = video.hlsUrl
        if (!hls.isNullOrBlank() && attemptedStreamKeys.add("hls:$hls")) {
            _state.update { it.copy(selectedQuality = null, error = null) }
            prepareAndPlay(video, null, fallbackAudio, currentState.selectedCaption, positionMs)
            return true
        }

        // 3. Try untried adaptive stream paired with audio
        if (fallbackAudio != null) {
            val untriedAdaptive = video.videoStreams.firstOrNull {
                it.videoOnly && attemptedStreamKeys.add("v:${it.url}")
            }
            if (untriedAdaptive != null) {
                _state.update { it.copy(selectedQuality = untriedAdaptive, selectedAudio = fallbackAudio, error = null) }
                prepareAndPlay(video, untriedAdaptive, fallbackAudio, currentState.selectedCaption, positionMs)
                return true
            }
        }

        return false
    }

    private fun attemptAlternativeProviderPlayback(failedVideo: Video, positionMs: Long) {
        loadJob?.cancel()
        stallWatchdogJob?.cancel()
        loadJob = scope.launch {
            _state.update { it.copy(isLoadingStream = true, fallbackAttempted = true, error = null) }
            val prefs = preferencesProvider()
            when (val alt = videoRepository.getAlternativeProviderVideo(prefs, failedVideo.id, failedVideo.provider)) {
                is ApiResult.Success -> {
                    val altVideo = alt.data
                    val quality = selectInitialQuality(altVideo, prefs)
                    val audio = altVideo.audioStreams.firstOrNull()
                    _state.update {
                        it.copy(
                            activeVideo = altVideo,
                            isLoadingStream = false,
                            selectedQuality = quality,
                            selectedAudio = audio,
                        )
                    }
                    prepareAndPlay(altVideo, quality, audio, _state.value.selectedCaption, positionMs)
                }

                is ApiResult.Failure -> {
                    lastNativeError = alt.error
                    attemptDirectFallbackPlayback(failedVideo, positionMs, alt.error)
                }
            }
        }
    }

    private fun attemptDirectFallbackPlayback(
        failedVideo: Video,
        positionMs: Long,
        previousError: AppError? = null,
    ) {
        if (directFallbackAttempted) {
            finishWithNativeFailure(
                failedVideo,
                previousError ?: AppError.ProviderUnavailable(failedVideo.instanceBaseUrl),
            )
            return
        }
        directFallbackAttempted = true
        loadJob?.cancel()
        stallWatchdogJob?.cancel()
        loadJob = scope.launch {
            _state.update { it.copy(isLoadingStream = true, error = null) }
            val prefs = preferencesProvider()
            when (val direct = videoRepository.getDirectFallbackVideo(prefs, failedVideo.id)) {
                is ApiResult.Success -> {
                    val directVideo = direct.data
                    val quality = selectInitialQuality(directVideo, prefs)
                    val audio = directVideo.audioStreams.firstOrNull()
                    _state.update {
                        it.copy(
                            activeVideo = directVideo,
                            isLoadingStream = false,
                            selectedQuality = quality,
                            selectedAudio = audio,
                        )
                    }
                    prepareAndPlay(directVideo, quality, audio, _state.value.selectedCaption, positionMs)
                }

                is ApiResult.Failure -> {
                    lastNativeError = direct.error
                    finishWithNativeFailure(failedVideo, previousError ?: direct.error)
                }
            }
        }
    }

    private fun finishWithNativeFailure(video: Video, error: AppError) {
        stallWatchdogJob?.cancel()
        lastNativeError = error
        audioFocusHelper.abandonFocus()
        val canUseEmbed = !_state.value.isAudioOnly &&
            !_state.value.isLocalFile &&
            InnertubeFallbackExtractor.CANONICAL_YOUTUBE_ID_REGEX.matches(video.id) &&
            error !is AppError.NoNetwork &&
            error !is AppError.ContentNotFound &&
            error !is AppError.InvalidRequest

        if (canUseEmbed) {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            scope.launch(Dispatchers.IO) {
                localLibraryRepository.recordWatchHistory(video)
            }
            _state.update {
                it.copy(
                    isLoadingStream = false,
                    isPlaying = false,
                    isBuffering = false,
                    error = null,
                    isWebEmbedFallback = true,
                )
            }
        } else {
            _state.update {
                it.copy(
                    isLoadingStream = false,
                    isPlaying = false,
                    isBuffering = false,
                    error = error,
                    isWebEmbedFallback = false,
                )
            }
        }
    }

    fun onWebEmbedFailed() {
        val current = _state.value
        if (!current.isWebEmbedFallback) return
        _state.update {
            it.copy(
                isWebEmbedFallback = false,
                isLoadingStream = false,
                isPlaying = false,
                isBuffering = false,
                error = lastNativeError ?: AppError.ProviderUnavailable(current.activeVideo?.instanceBaseUrl),
            )
        }
    }

    fun onWebEmbedPlaybackChanged(playing: Boolean) {
        if (!_state.value.isWebEmbedFallback) return
        _state.update { it.copy(isPlaying = playing) }
    }

    private fun prepareAndPlay(
        video: Video,
        variant: StreamVariant?,
        audio: AudioStream?,
        caption: CaptionTrack?,
        startPositionMs: Long,
    ) {
        stallWatchdogJob?.cancel()
        connectMediaSessionController()
        val metadata = MediaMetadata.Builder()
            .setTitle(video.title)
            .setArtist(video.channelName)
            .setArtworkUri(video.thumbnailUrl?.let(Uri::parse))
            .build()

        val subtitleConfigs = if (caption != null) {
            listOf(
                MediaItem.SubtitleConfiguration.Builder(Uri.parse(caption.url))
                    .setMimeType(caption.mimeType.ifBlank { MimeTypes.TEXT_VTT })
                    .setLanguage(caption.languageCode)
                    .setLabel(caption.label)
                    .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                    .build(),
            )
        } else {
            emptyList()
        }

        val streamHeaders = variant?.httpHeaders?.takeIf { it.isNotEmpty() }
            ?: audio?.httpHeaders?.takeIf { it.isNotEmpty() }
            ?: video.httpHeaders
        val httpFactory = YouFaaExoPlayerStore.createHttpDataSourceFactory(streamHeaders)
        val mediaSourceFactory = DefaultMediaSourceFactory(httpFactory)
        val audioOnly = _state.value.isAudioOnly
        preparedAudioOnlyStream = false
        _state.update { it.copy(isWebEmbedFallback = false, error = null) }

        // When audio-only mode is active and a dedicated audio stream is available, stream audio directly
        if (audioOnly && audio != null) {
            attemptedStreamKeys.add("a:${audio.url}")
            val item = MediaItem.Builder()
                .setUri(audio.url)
                .setMediaId(video.id)
                .setMediaMetadata(metadata)
                .setSubtitleConfigurations(subtitleConfigs)
                .build()
            exoPlayer.setMediaSource(ProgressiveMediaSource.Factory(httpFactory).createMediaSource(item), startPositionMs)
            preparedAudioOnlyStream = true
        } else if (variant == null && !video.hlsUrl.isNullOrBlank()) {
            attemptedStreamKeys.add("hls:${video.hlsUrl}")
            val item = MediaItem.Builder()
                .setUri(video.hlsUrl)
                .setMimeType(MimeTypes.APPLICATION_M3U8)
                .setMediaId(video.id)
                .setMediaMetadata(metadata)
                .setSubtitleConfigurations(subtitleConfigs)
                .build()
            exoPlayer.setMediaSource(mediaSourceFactory.createMediaSource(item), startPositionMs)
        } else if (variant == null && !video.dashUrl.isNullOrBlank()) {
            attemptedStreamKeys.add("dash:${video.dashUrl}")
            val item = MediaItem.Builder()
                .setUri(video.dashUrl)
                .setMimeType(MimeTypes.APPLICATION_MPD)
                .setMediaId(video.id)
                .setMediaMetadata(metadata)
                .setSubtitleConfigurations(subtitleConfigs)
                .build()
            exoPlayer.setMediaSource(mediaSourceFactory.createMediaSource(item), startPositionMs)
        } else if (variant != null && (variant.isHls || variant.url.contains(".m3u8", ignoreCase = true))) {
            attemptedStreamKeys.add("v:${variant.url}")
            val item = MediaItem.Builder()
                .setUri(variant.url)
                .setMimeType(MimeTypes.APPLICATION_M3U8)
                .setMediaId(video.id)
                .setMediaMetadata(metadata)
                .setSubtitleConfigurations(subtitleConfigs)
                .build()
            exoPlayer.setMediaSource(mediaSourceFactory.createMediaSource(item), startPositionMs)
        } else if (variant != null && variant.videoOnly && audio != null) {
            attemptedStreamKeys.add("v:${variant.url}")
            val videoItem = MediaItem.Builder()
                .setUri(variant.url)
                .setMediaId(video.id)
                .setMediaMetadata(metadata)
                .setSubtitleConfigurations(subtitleConfigs)
                .build()
            val audioItem = MediaItem.fromUri(audio.url)
            val videoSource = mediaSourceFactory.createMediaSource(videoItem)
            val audioSource = ProgressiveMediaSource.Factory(httpFactory).createMediaSource(audioItem)
            exoPlayer.setMediaSource(MergingMediaSource(videoSource, audioSource), startPositionMs)
        } else {
            val fallbackUrl = variant?.url
                ?: video.videoStreams.firstOrNull { !it.videoOnly }?.url
                ?: video.hlsUrl
                ?: video.dashUrl
            if (fallbackUrl.isNullOrBlank()) {
                _state.update { it.copy(error = AppError.InvalidResponse("No playable stream URL")) }
                return
            }
            attemptedStreamKeys.add("v:$fallbackUrl")
            val itemBuilder = MediaItem.Builder()
                .setUri(fallbackUrl)
                .setMediaId(video.id)
                .setMediaMetadata(metadata)
                .setSubtitleConfigurations(subtitleConfigs)
            if (fallbackUrl.contains(".m3u8", ignoreCase = true)) {
                itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
            } else if (fallbackUrl.contains(".mpd", ignoreCase = true)) {
                itemBuilder.setMimeType(MimeTypes.APPLICATION_MPD)
            }
            exoPlayer.setMediaSource(mediaSourceFactory.createMediaSource(itemBuilder.build()), startPositionMs)
        }

        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, caption == null)
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, audioOnly)
            .build()

        exoPlayer.playbackParameters = PlaybackParameters(_state.value.playbackSpeed)
        audioFocusHelper.requestFocus()
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
        exoPlayer.play()
        startStallWatchdog(timeoutMs = if (video.isLive) 12_000L else 8_000L)
    }

    private fun startStallWatchdog(timeoutMs: Long = 8_000L) {
        stallWatchdogJob?.cancel()
        val expectedVideoId = _state.value.activeVideo?.id ?: return
        stallWatchdogJob = scope.launch {
            val startPos = exoPlayer.currentPosition
            delay(timeoutMs)
            val current = _state.value
            if (current.activeVideo?.id != expectedVideoId ||
                current.isWebEmbedFallback ||
                current.isLocalFile ||
                current.isLoadingStream ||
                current.error != null ||
                !exoPlayer.playWhenReady
            ) {
                return@launch
            }
            val advanced = exoPlayer.currentPosition > startPos + 150L
            if (!exoPlayer.isPlaying && !advanced) {
                handleStreamFailureOrFallback(current.activeVideo, current.positionMs, current.fallbackAttempted)
            }
        }
    }

    fun openLocalMediaFile(video: Video, localUriString: String, isAudioFile: Boolean = false) {
        loadJob?.cancel()
        stallWatchdogJob?.cancel()
        persistCurrentProgress()
        connectMediaSessionController()
        val metadata = MediaMetadata.Builder()
            .setTitle(video.title)
            .setArtist(video.channelName)
            .setArtworkUri(video.thumbnailUrl?.let(Uri::parse))
            .build()

        val audioOnly = isAudioFile || preferencesProvider().audioOnlyMode
        preparedAudioOnlyStream = isAudioFile
        _state.update {
            PlayerUiState(
                activeVideo = video,
                queue = listOf(video),
                queueIndex = 0,
                isExpanded = true,
                isLoadingStream = false,
                isAudioOnly = audioOnly,
                isLocalFile = true,
                durationMs = (video.durationSeconds * 1000L).coerceAtLeast(0L),
            )
        }
        val item = MediaItem.Builder()
            .setUri(Uri.parse(localUriString))
            .setMediaId(video.id)
            .setMediaMetadata(metadata)
            .build()
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, audioOnly)
            .build()
        exoPlayer.setMediaItem(item, 0L)
        audioFocusHelper.requestFocus()
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
        exoPlayer.play()
    }

    fun togglePlayPause() {
        val current = _state.value
        when {
            current.error != null -> retryActive()
            current.isWebEmbedFallback -> expandPlayer()
            current.isLoadingStream -> Unit
            exoPlayer.playbackState == Player.STATE_IDLE -> retryActive()
            exoPlayer.playbackState == Player.STATE_ENDED -> {
                exoPlayer.seekTo(0L)
                audioFocusHelper.requestFocus()
                exoPlayer.playWhenReady = true
                exoPlayer.play()
            }
            exoPlayer.isPlaying -> {
                stallWatchdogJob?.cancel()
                exoPlayer.pause()
                audioFocusHelper.abandonFocus()
            }
            else -> {
                if (exoPlayer.mediaItemCount == 0) {
                    retryActive()
                    return
                }
                audioFocusHelper.requestFocus()
                exoPlayer.playWhenReady = true
                exoPlayer.play()
                // If user taps Play while stalled at 0:00 (buffering or stuck READY), give 2.5s then fail over
                if (exoPlayer.currentPosition == 0L || exoPlayer.playbackState == Player.STATE_BUFFERING) {
                    startStallWatchdog(timeoutMs = 2_800L)
                }
            }
        }
    }

    fun pause() {
        stallWatchdogJob?.cancel()
        exoPlayer.pause()
        audioFocusHelper.abandonFocus()
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        exoPlayer.seekTo(clamped)
        _state.update { it.copy(positionMs = clamped) }
    }

    fun seekRelative(deltaMs: Long) {
        val target = (exoPlayer.currentPosition + deltaMs).coerceIn(0L, _state.value.durationMs.coerceAtLeast(exoPlayer.currentPosition))
        seekTo(target)
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 2.5f)
        exoPlayer.playbackParameters = PlaybackParameters(clamped)
        _state.update { it.copy(playbackSpeed = clamped) }
    }

    fun selectQuality(variant: StreamVariant?) {
        val video = _state.value.activeVideo ?: return
        val pos = exoPlayer.currentPosition
        _state.update { it.copy(selectedQuality = variant) }
        prepareAndPlay(video, variant, _state.value.selectedAudio, _state.value.selectedCaption, pos)
    }

    fun selectAudio(audio: AudioStream) {
        val video = _state.value.activeVideo ?: return
        val pos = exoPlayer.currentPosition
        _state.update { it.copy(selectedAudio = audio) }
        prepareAndPlay(video, _state.value.selectedQuality, audio, _state.value.selectedCaption, pos)
    }

    fun selectCaption(caption: CaptionTrack?) {
        val video = _state.value.activeVideo ?: return
        val pos = exoPlayer.currentPosition
        _state.update { it.copy(selectedCaption = caption) }
        prepareAndPlay(video, _state.value.selectedQuality, _state.value.selectedAudio, caption, pos)
    }

    fun playNextInQueue() {
        val current = _state.value
        val nextIndex = current.queueIndex + 1
        if (nextIndex in current.queue.indices) {
            openVideo(current.queue[nextIndex], current.queue, expandPlayer = current.isExpanded)
        }
    }

    fun playPreviousInQueue() {
        val current = _state.value
        if (exoPlayer.currentPosition > 4000L) {
            seekTo(0L)
            return
        }
        val prevIndex = current.queueIndex - 1
        if (prevIndex in current.queue.indices) {
            openVideo(current.queue[prevIndex], current.queue, expandPlayer = current.isExpanded)
        }
    }

    fun enqueue(video: Video) {
        _state.update { state ->
            if (state.queue.any { it.id == video.id }) state
            else state.copy(queue = state.queue + video)
        }
    }

    fun retryActive() {
        val active = _state.value.activeVideo ?: return
        openVideo(active, _state.value.queue, expandPlayer = _state.value.isExpanded)
    }

    fun expandPlayer() {
        _state.update { it.copy(isExpanded = true) }
    }

    fun collapseToMiniPlayer() {
        _state.update {
            it.copy(
                isExpanded = false,
                isFullscreen = false,
                isPlaying = if (it.isWebEmbedFallback) false else it.isPlaying,
            )
        }
    }

    fun setFullscreen(fullscreen: Boolean) {
        _state.update { it.copy(isFullscreen = fullscreen) }
    }

    fun setAudioOnlyMode(enabled: Boolean) {
        val current = _state.value
        if (current.isAudioOnly == enabled) return
        _state.update { it.copy(isAudioOnly = enabled) }
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, enabled)
            .build()

        val video = current.activeVideo ?: return
        if (current.isWebEmbedFallback && enabled) {
            _state.update { it.copy(isWebEmbedFallback = false) }
            retryActive()
            return
        }
        if (current.isLocalFile) return
        val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
        if (!enabled && preparedAudioOnlyStream) {
            prepareAndPlay(video, current.selectedQuality, current.selectedAudio, current.selectedCaption, pos)
        } else if (enabled && !preparedAudioOnlyStream && current.selectedAudio != null && !video.isLive) {
            prepareAndPlay(video, current.selectedQuality, current.selectedAudio, current.selectedCaption, pos)
        }
    }

    fun pauseForBackgroundIfDisabled(backgroundAudioEnabled: Boolean, isInPipMode: Boolean) {
        if (!isInPipMode && !backgroundAudioEnabled && exoPlayer.isPlaying) {
            stallWatchdogJob?.cancel()
            exoPlayer.pause()
            audioFocusHelper.abandonFocus()
        }
    }

    fun dismissPlayer() {
        loadJob?.cancel()
        stallWatchdogJob?.cancel()
        persistCurrentProgress()
        progressTickerJob?.cancel()
        audioFocusHelper.abandonFocus()
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        preparedAudioOnlyStream = false
        attemptedStreamKeys.clear()
        directFallbackAttempted = false
        lastNativeError = null
        serviceStarted = false
        releaseMediaController()
        PlaybackService.stopService(context)
        _state.value = PlayerUiState()
    }

    private fun startProgressTicker() {
        if (progressTickerJob?.isActive == true) return
        progressTickerJob = scope.launch {
            var tick = 0
            while (isActive && exoPlayer.isPlaying) {
                val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                val dur = exoPlayer.duration.takeIf { it > 0L } ?: _state.value.durationMs
                _state.update { it.copy(positionMs = pos, durationMs = dur) }
                tick++
                if (tick % 8 == 0) {
                    persistCurrentProgress()
                }
                delay(500L)
            }
        }
    }

    private fun persistCurrentProgress() {
        val video = _state.value.activeVideo ?: return
        if (video.isLive) return
        val pos = exoPlayer.currentPosition
        val dur = exoPlayer.duration.takeIf { it > 0L } ?: _state.value.durationMs
        if (pos > 0L) {
            scope.launch(Dispatchers.IO) {
                localLibraryRepository.saveWatchProgress(video.id, pos, dur)
            }
        }
    }

    private fun connectMediaSessionController() {
        val appContext = context.applicationContext
        if (mediaControllerFuture == null) {
            runCatching {
                val sessionToken = SessionToken(
                    appContext,
                    ComponentName(appContext, PlaybackService::class.java),
                )
                mediaControllerFuture = MediaController.Builder(appContext, sessionToken).buildAsync()
            }
        }
    }

    private fun promoteForegroundServiceIfEnabled() {
        if (serviceStarted || !preferencesProvider().backgroundAudioEnabled) return
        val appContext = context.applicationContext
        val serviceIntent = Intent(appContext, PlaybackService::class.java)
        runCatching {
            ContextCompat.startForegroundService(appContext, serviceIntent)
            serviceStarted = true
        }.onFailure {
            runCatching {
                appContext.startService(serviceIntent)
                serviceStarted = true
            }
        }
    }

    private fun releaseMediaController() {
        mediaControllerFuture?.let { future ->
            runCatching { MediaController.releaseFuture(future) }
        }
        mediaControllerFuture = null
    }

    fun release() {
        loadJob?.cancel()
        stallWatchdogJob?.cancel()
        progressTickerJob?.cancel()
        persistCurrentProgress()
        audioFocusHelper.abandonFocus()
        exoPlayer.removeListener(listener)
        releaseMediaController()
    }

    companion object {
        internal fun selectInitialQuality(video: Video, prefs: UserPreferences): StreamVariant? {
            if (video.isLive && !video.hlsUrl.isNullOrBlank()) return null
            if (video.videoStreams.isEmpty()) return null
            val maxTargetHeight = listOfNotNull(
                prefs.preferredQuality.maxHeight,
                if (prefs.dataSaver) 480 else null,
            ).minOrNull() ?: 720
            val muxed = video.videoStreams.filter { !it.videoOnly }
            // In AUTO or Data Saver, prefer progressive muxed streams (when at least 360p exists)
            // to avoid flaky split-track MergingMediaSource stalls. Explicit HD choices keep full pool.
            val pool = when {
                muxed.isNotEmpty() && prefs.dataSaver -> muxed
                muxed.any { it.height >= 360 } &&
                    prefs.preferredQuality == com.tkofficial.youfaa.core.model.PreferredVideoQuality.AUTO -> muxed
                else -> video.videoStreams
            }
            val comparator = compareBy<StreamVariant> { it.height }
                .thenBy { !it.videoOnly }
                .thenBy { it.codec?.startsWith("av01", ignoreCase = true) != true }
                .thenBy { it.mimeType.contains("mp4", ignoreCase = true) }
                .thenBy { it.bitrate }
            return pool.filter { it.height in 1..maxTargetHeight }.maxWithOrNull(comparator)
                ?: pool.minByOrNull { if (it.height > 0) it.height else Int.MAX_VALUE }
        }
    }
}
