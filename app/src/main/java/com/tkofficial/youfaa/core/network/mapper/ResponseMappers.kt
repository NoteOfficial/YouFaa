package com.tkofficial.youfaa.core.network.mapper

import com.tkofficial.youfaa.core.model.ApiProviderType
import com.tkofficial.youfaa.core.model.AudioStream
import com.tkofficial.youfaa.core.model.CaptionTrack
import com.tkofficial.youfaa.core.model.Channel
import com.tkofficial.youfaa.core.model.ChannelTabType
import com.tkofficial.youfaa.core.model.Comment
import com.tkofficial.youfaa.core.model.CommentsPage
import com.tkofficial.youfaa.core.model.CommunityPost
import com.tkofficial.youfaa.core.model.Playlist
import com.tkofficial.youfaa.core.model.SearchResultPage
import com.tkofficial.youfaa.core.model.StreamVariant
import com.tkofficial.youfaa.core.model.Video
import com.tkofficial.youfaa.core.network.UrlValidator
import com.tkofficial.youfaa.core.network.dto.InvidiousCaptionDto
import com.tkofficial.youfaa.core.network.dto.InvidiousChannelDto
import com.tkofficial.youfaa.core.network.dto.InvidiousCommentDto
import com.tkofficial.youfaa.core.network.dto.InvidiousCommentsResponseDto
import com.tkofficial.youfaa.core.network.dto.InvidiousCommunityPostDto
import com.tkofficial.youfaa.core.network.dto.InvidiousMixDto
import com.tkofficial.youfaa.core.network.dto.InvidiousPlaylistDto
import com.tkofficial.youfaa.core.network.dto.InvidiousThumbnailDto
import com.tkofficial.youfaa.core.network.dto.InvidiousVideoDetailDto
import com.tkofficial.youfaa.core.network.dto.InvidiousVideoItemDto
import com.tkofficial.youfaa.core.network.dto.PipedChannelResponseDto
import com.tkofficial.youfaa.core.network.dto.PipedCommentDto
import com.tkofficial.youfaa.core.network.dto.PipedCommentsResponseDto
import com.tkofficial.youfaa.core.network.dto.PipedPlaylistResponseDto
import com.tkofficial.youfaa.core.network.dto.PipedSearchResponseDto
import com.tkofficial.youfaa.core.network.dto.PipedStreamItemDto
import com.tkofficial.youfaa.core.network.dto.PipedStreamsResponseDto
import java.util.Locale

object ResponseMappers {

    fun mapPipedStreamItem(
        dto: PipedStreamItemDto,
        instanceBaseUrl: String?,
    ): Video? {
        val videoId = UrlValidator.extractVideoId(dto.url) ?: return null
        val title = dto.title?.trim().orEmpty().ifBlank { dto.name?.trim().orEmpty() }
        if (title.isBlank()) return null

        val duration = (dto.duration ?: 0L).coerceAtLeast(0L)
        val isLive = dto.isLive == true || (dto.duration != null && dto.duration < 0L)
        val isShort = dto.isShort == true ||
            (dto.url?.contains("/shorts/", ignoreCase = true) == true) ||
            (duration in 1L..60L && dto.isLive != true)

        val highThumb = normalizeYouTubeThumbnail(
            UrlValidator.resolveRelativeOrHttpsUrl(dto.thumbnail, instanceBaseUrl),
            videoId,
            highQuality = true,
        )
        val lowThumb = normalizeYouTubeThumbnail(
            UrlValidator.resolveRelativeOrHttpsUrl(dto.thumbnail, instanceBaseUrl),
            videoId,
            highQuality = false,
        )

        return Video(
            id = videoId,
            title = title,
            description = dto.shortDescription ?: dto.description,
            thumbnailUrl = highThumb,
            lowResThumbnailUrl = lowThumb ?: highThumb,
            channelId = UrlValidator.extractChannelId(dto.uploaderUrl).orEmpty(),
            channelName = dto.uploaderName?.trim().orEmpty(),
            channelAvatarUrl = UrlValidator.resolveRelativeOrHttpsUrl(dto.uploaderAvatar, instanceBaseUrl),
            channelVerified = dto.uploaderVerified == true,
            durationSeconds = if (isLive) 0L else duration,
            viewCount = dto.views,
            viewsText = dto.views?.let(::formatViewCount),
            publishedText = dto.uploadedDate,
            publishedEpochSeconds = dto.uploaded?.let { if (it > 10_000_000_000L) it / 1000L else it },
            isShort = isShort,
            isLive = isLive,
            provider = ApiProviderType.PIPED,
            instanceBaseUrl = instanceBaseUrl,
        )
    }

    fun mapPipedStreamDetail(
        videoId: String,
        dto: PipedStreamsResponseDto,
        instanceBaseUrl: String?,
    ): Video? {
        val validId = UrlValidator.validateId(videoId) ?: return null
        val title = dto.title?.trim().orEmpty()
        if (title.isBlank()) return null

        val hlsUrl = UrlValidator.resolveRelativeOrHttpsUrl(dto.hls, instanceBaseUrl)
        val dashUrl = UrlValidator.resolveRelativeOrHttpsUrl(dto.dash, instanceBaseUrl)

        val rawVideoStreams = dto.videoStreams.orEmpty().mapNotNull { stream ->
            val streamUrl = UrlValidator.resolveRelativeOrHttpsUrl(stream.url, instanceBaseUrl) ?: return@mapNotNull null
            val parsedHeight = stream.height ?: parseHeightFromLabel(stream.quality)
            val mime = stream.mimeType ?: "video/mp4"
            val isHlsStream = mime.contains("mpegurl", ignoreCase = true) || streamUrl.contains(".m3u8", ignoreCase = true)
            val isDashStream = mime.contains("dash+xml", ignoreCase = true) || streamUrl.contains(".mpd", ignoreCase = true)
            StreamVariant(
                url = streamUrl,
                qualityLabel = stream.quality?.takeIf { it.isNotBlank() }
                    ?: if (parsedHeight > 0) "${parsedHeight}p" else "Auto",
                height = parsedHeight,
                width = stream.width ?: 0,
                fps = stream.fps ?: 0,
                mimeType = mime,
                codec = stream.codec,
                bitrate = stream.bitrate ?: 0L,
                videoOnly = stream.videoOnly == true,
                isHls = isHlsStream,
                isDash = isDashStream,
            )
        }
        val videoStreams = rawVideoStreams
            .filterNot { it.mimeType.contains("3gpp", ignoreCase = true) }
            .ifEmpty { rawVideoStreams }
            .sortedWith(
                compareByDescending<StreamVariant> { !it.videoOnly && it.height > 0 }
                    .thenByDescending { it.height > 0 }
                    .thenByDescending { it.height }
                    .thenByDescending { it.bitrate },
            )

        val audioStreams = dto.audioStreams.orEmpty().mapNotNull { audio ->
            val audioUrl = UrlValidator.resolveRelativeOrHttpsUrl(audio.url, instanceBaseUrl) ?: return@mapNotNull null
            AudioStream(
                url = audioUrl,
                bitrate = audio.bitrate ?: 0L,
                mimeType = audio.mimeType ?: "audio/mp4",
                codec = audio.codec,
                qualityLabel = audio.quality?.takeIf { it.isNotBlank() }
                    ?: if ((audio.bitrate ?: 0L) > 0) "${(audio.bitrate ?: 0L) / 1000} kbps" else "Audio",
                languageCode = audio.audioTrackLocale,
                languageName = audio.audioTrackName,
            )
        }.sortedByDescending { it.bitrate }

        val captions = dto.subtitles.orEmpty().mapNotNull { sub ->
            val subUrl = UrlValidator.resolveRelativeOrHttpsUrl(sub.url, instanceBaseUrl) ?: return@mapNotNull null
            CaptionTrack(
                url = subUrl,
                languageCode = sub.code?.takeIf { it.isNotBlank() } ?: "und",
                label = sub.name?.takeIf { it.isNotBlank() } ?: (sub.code ?: "Captions"),
                mimeType = sub.mimeType ?: "text/vtt",
                autoGenerated = sub.autoGenerated == true,
            )
        }

        val related = dto.relatedStreams.orEmpty().mapNotNull { mapPipedStreamItem(it, instanceBaseUrl) }
        val duration = (dto.duration ?: 0L).coerceAtLeast(0L)
        val isLive = dto.livestream == true

        val detailHighThumb = normalizeYouTubeThumbnail(
            UrlValidator.resolveRelativeOrHttpsUrl(dto.thumbnailUrl, instanceBaseUrl),
            validId,
            highQuality = true,
        )
        val detailLowThumb = normalizeYouTubeThumbnail(
            UrlValidator.resolveRelativeOrHttpsUrl(dto.thumbnailUrl, instanceBaseUrl),
            validId,
            highQuality = false,
        )

        return Video(
            id = validId,
            title = title,
            description = dto.description,
            thumbnailUrl = detailHighThumb,
            lowResThumbnailUrl = detailLowThumb ?: detailHighThumb,
            channelId = UrlValidator.extractChannelId(dto.uploaderUrl).orEmpty(),
            channelName = dto.uploader?.trim().orEmpty(),
            channelAvatarUrl = UrlValidator.resolveRelativeOrHttpsUrl(dto.uploaderAvatar, instanceBaseUrl),
            channelVerified = dto.uploaderVerified == true,
            durationSeconds = if (isLive) 0L else duration,
            viewCount = dto.views,
            viewsText = dto.views?.let(::formatViewCount),
            likeCount = dto.likes,
            publishedText = dto.uploadDate,
            isLive = isLive,
            isShort = !isLive && duration in 1L..60L,
            hlsUrl = hlsUrl,
            dashUrl = dashUrl,
            videoStreams = videoStreams,
            audioStreams = audioStreams,
            captions = captions,
            relatedVideos = related,
            category = dto.category,
            provider = ApiProviderType.PIPED,
            instanceBaseUrl = instanceBaseUrl,
        )
    }

    fun mapPipedSearchResponse(
        dto: PipedSearchResponseDto,
        instanceBaseUrl: String?,
    ): SearchResultPage {
        val videos = mutableListOf<Video>()
        val channels = mutableListOf<Channel>()
        val playlists = mutableListOf<Playlist>()

        dto.items.orEmpty().forEach { item ->
            val itemType = item.type?.lowercase(Locale.US)
            when {
                itemType == "channel" || item.url?.contains("/channel/", ignoreCase = true) == true -> {
                    val chId = UrlValidator.extractChannelId(item.url)
                    val chName = item.name?.trim().orEmpty().ifBlank { item.title?.trim().orEmpty() }
                    if (chId != null && chName.isNotBlank()) {
                        channels.add(
                            Channel(
                                id = chId,
                                name = chName,
                                avatarUrl = UrlValidator.resolveRelativeOrHttpsUrl(item.thumbnail, instanceBaseUrl),
                                description = item.description ?: item.shortDescription,
                                subscriberCount = item.subscribers,
                                subscriberCountText = item.subscribers?.let(::formatSubscribers),
                                verified = item.verified == true || item.uploaderVerified == true,
                                provider = ApiProviderType.PIPED,
                            ),
                        )
                    }
                }

                itemType == "playlist" || item.url?.contains("list=", ignoreCase = true) == true -> {
                    mapPipedPlaylistItem(item, instanceBaseUrl)?.let(playlists::add)
                }

                else -> {
                    mapPipedStreamItem(item, instanceBaseUrl)?.let(videos::add)
                }
            }
        }

        return SearchResultPage(
            videos = videos.distinctBy { it.id },
            channels = channels.distinctBy { it.id },
            playlists = playlists.distinctBy { it.id },
            nextPageToken = dto.nextpage?.takeIf { it.isNotBlank() },
            correctedQuery = dto.suggestion?.takeIf { dto.corrected == true && it.isNotBlank() },
        )
    }

    fun mapPipedComments(
        dto: PipedCommentsResponseDto,
        instanceBaseUrl: String?,
    ): CommentsPage {
        val comments = dto.comments.orEmpty().mapNotNull { mapPipedComment(it, instanceBaseUrl) }
            .distinctBy { it.id }
        return CommentsPage(
            comments = comments,
            nextPageToken = dto.nextpage?.takeIf { it.isNotBlank() },
            commentsDisabled = dto.disabled == true,
        )
    }

    private fun mapPipedComment(dto: PipedCommentDto, instanceBaseUrl: String?): Comment? {
        val text = dto.commentText?.trim().orEmpty()
        if (text.isBlank()) return null
        val id = dto.commentId?.takeIf { it.isNotBlank() } ?: "${dto.author}_${text.hashCode()}"
        return Comment(
            id = id,
            authorName = dto.author?.trim().orEmpty().ifBlank { "Anonymous" },
            authorAvatarUrl = UrlValidator.resolveRelativeOrHttpsUrl(dto.thumbnail, instanceBaseUrl),
            authorChannelId = UrlValidator.extractChannelId(dto.commenterUrl),
            text = text,
            publishedText = dto.commentedTime,
            likeCount = dto.likeCount,
            replyCount = dto.replyCount ?: 0,
            repliesPageToken = dto.repliesPage?.takeIf { it.isNotBlank() },
            isPinned = dto.pinned == true,
            isVerified = dto.verified == true,
            isCreatorHearted = dto.hearted == true,
        )
    }

    fun mapPipedChannel(
        channelId: String,
        dto: PipedChannelResponseDto,
        instanceBaseUrl: String?,
    ): Channel {
        val resolvedId = UrlValidator.validateId(dto.id) ?: channelId
        val tabTokens = mutableMapOf<ChannelTabType, String>()
        val supportedTabs = mutableSetOf(ChannelTabType.VIDEOS, ChannelTabType.LATEST)

        dto.tabs.orEmpty().forEach { tab ->
            val dataToken = tab.data?.takeIf { it.isNotBlank() } ?: return@forEach
            when (tab.name?.lowercase(Locale.US)) {
                "shorts" -> {
                    supportedTabs.add(ChannelTabType.SHORTS)
                    tabTokens[ChannelTabType.SHORTS] = dataToken
                }
                "livestreams", "streams", "live" -> {
                    supportedTabs.add(ChannelTabType.STREAMS)
                    tabTokens[ChannelTabType.STREAMS] = dataToken
                }
                "playlists" -> {
                    supportedTabs.add(ChannelTabType.PLAYLISTS)
                    tabTokens[ChannelTabType.PLAYLISTS] = dataToken
                }
                "community" -> {
                    supportedTabs.add(ChannelTabType.COMMUNITY)
                    tabTokens[ChannelTabType.COMMUNITY] = dataToken
                }
            }
        }

        return Channel(
            id = resolvedId,
            name = dto.name?.trim().orEmpty().ifBlank { resolvedId },
            avatarUrl = UrlValidator.resolveRelativeOrHttpsUrl(dto.avatarUrl, instanceBaseUrl),
            bannerUrl = UrlValidator.resolveRelativeOrHttpsUrl(dto.bannerUrl, instanceBaseUrl),
            description = dto.description,
            subscriberCount = dto.subscriberCount,
            subscriberCountText = dto.subscriberCount?.let(::formatSubscribers),
            verified = dto.verified == true,
            videos = dto.relatedStreams.orEmpty().mapNotNull { mapPipedStreamItem(it, instanceBaseUrl) }
                .distinctBy { it.id },
            nextPageToken = dto.nextpage?.takeIf { it.isNotBlank() },
            supportedTabs = supportedTabs,
            pipedTabTokens = tabTokens,
            provider = ApiProviderType.PIPED,
        )
    }

    fun mapPipedPlaylist(
        playlistId: String,
        dto: PipedPlaylistResponseDto,
        instanceBaseUrl: String?,
    ): Playlist {
        return Playlist(
            id = playlistId,
            title = dto.name?.trim().orEmpty().ifBlank { playlistId },
            description = dto.description,
            thumbnailUrl = UrlValidator.resolveRelativeOrHttpsUrl(dto.thumbnailUrl, instanceBaseUrl),
            authorName = dto.uploader,
            authorId = UrlValidator.extractChannelId(dto.uploaderUrl),
            videoCount = dto.videos,
            videos = dto.relatedStreams.orEmpty().mapNotNull { mapPipedStreamItem(it, instanceBaseUrl) }
                .distinctBy { it.id },
            nextPageToken = dto.nextpage?.takeIf { it.isNotBlank() },
            provider = ApiProviderType.PIPED,
            isLocal = false,
        )
    }

    fun mapPipedPlaylistItem(
        item: PipedStreamItemDto,
        instanceBaseUrl: String?,
    ): Playlist? {
        val plId = UrlValidator.extractPlaylistId(item.url) ?: return null
        val plTitle = item.name?.trim().orEmpty().ifBlank { item.title?.trim().orEmpty() }
        if (plTitle.isBlank()) return null
        return Playlist(
            id = plId,
            title = plTitle,
            thumbnailUrl = UrlValidator.resolveRelativeOrHttpsUrl(item.thumbnail, instanceBaseUrl),
            authorName = item.uploaderName,
            authorId = UrlValidator.extractChannelId(item.uploaderUrl),
            videoCount = item.videos,
            provider = ApiProviderType.PIPED,
            isLocal = false,
        )
    }

    // --- Invidious Mappers ---

    fun mapInvidiousVideoItem(
        dto: InvidiousVideoItemDto,
        instanceBaseUrl: String?,
    ): Video? {
        val videoId = UrlValidator.validateId(dto.videoId) ?: return null
        val title = dto.title?.trim().orEmpty().ifBlank { dto.name?.trim().orEmpty() }
        if (title.isBlank()) return null

        val (rawHighThumb, rawLowThumb) = pickInvidiousThumbnails(dto.videoThumbnails, instanceBaseUrl)
        val highThumb = normalizeYouTubeThumbnail(rawHighThumb, videoId, highQuality = true)
        val lowThumb = normalizeYouTubeThumbnail(rawLowThumb ?: rawHighThumb, videoId, highQuality = false)
        val avatarUrl = pickBestAuthorThumbnail(dto.authorThumbnails, instanceBaseUrl)
        val duration = (dto.lengthSeconds ?: 0L).coerceAtLeast(0L)
        val isLive = dto.liveNow == true
        val isShort = dto.isShort == true ||
            dto.type.equals("short", ignoreCase = true) ||
            dto.type.equals("shortVideo", ignoreCase = true) ||
            dto.type.equals("shorts", ignoreCase = true) ||
            (!isLive && duration in 1L..60L)

        return Video(
            id = videoId,
            title = title,
            description = dto.description,
            thumbnailUrl = highThumb,
            lowResThumbnailUrl = lowThumb ?: highThumb,
            channelId = UrlValidator.validateId(dto.authorId)
                ?: UrlValidator.extractChannelId(dto.authorUrl).orEmpty(),
            channelName = dto.author?.trim().orEmpty(),
            channelAvatarUrl = avatarUrl,
            channelVerified = dto.authorVerified == true,
            durationSeconds = if (isLive) 0L else duration,
            viewCount = dto.viewCount,
            viewsText = dto.viewCountText?.takeIf { it.isNotBlank() } ?: dto.viewCount?.let(::formatViewCount),
            publishedText = dto.publishedText,
            publishedEpochSeconds = dto.published,
            isShort = isShort,
            isLive = isLive,
            provider = ApiProviderType.INVIDIOUS,
            instanceBaseUrl = instanceBaseUrl,
        )
    }

    fun mapInvidiousVideoDetail(
        videoId: String,
        dto: InvidiousVideoDetailDto,
        instanceBaseUrl: String?,
    ): Video? {
        val validId = UrlValidator.validateId(dto.videoId) ?: UrlValidator.validateId(videoId) ?: return null
        val title = dto.title?.trim().orEmpty()
        if (title.isBlank()) return null

        val (rawHighThumb, rawLowThumb) = pickInvidiousThumbnails(dto.videoThumbnails, instanceBaseUrl)
        val highThumb = normalizeYouTubeThumbnail(rawHighThumb, validId, highQuality = true)
        val lowThumb = normalizeYouTubeThumbnail(rawLowThumb ?: rawHighThumb, validId, highQuality = false)
        val avatarUrl = pickBestAuthorThumbnail(dto.authorThumbnails, instanceBaseUrl)

        val progressiveVariants = dto.formatStreams.orEmpty().mapNotNull { fmt ->
            val streamUrl = UrlValidator.resolveRelativeOrHttpsUrl(fmt.url, instanceBaseUrl) ?: return@mapNotNull null
            val height = parseHeightFromLabel(fmt.qualityLabel ?: fmt.resolution ?: fmt.quality)
            val mime = fmt.type?.substringBefore(';')?.trim() ?: "video/mp4"
            StreamVariant(
                url = streamUrl,
                qualityLabel = fmt.qualityLabel?.takeIf { it.isNotBlank() }
                    ?: fmt.resolution?.takeIf { it.isNotBlank() }
                    ?: if (height > 0) "${height}p" else "Auto",
                height = height,
                mimeType = mime,
                videoOnly = false,
                isHls = mime.contains("mpegurl", ignoreCase = true) || streamUrl.contains(".m3u8", ignoreCase = true),
                isDash = mime.contains("dash+xml", ignoreCase = true) || streamUrl.contains(".mpd", ignoreCase = true),
            )
        }

        val adaptiveVideos = mutableListOf<StreamVariant>()
        val adaptiveAudios = mutableListOf<AudioStream>()

        dto.adaptiveFormats.orEmpty().forEach { fmt ->
            val streamUrl = UrlValidator.resolveRelativeOrHttpsUrl(fmt.url, instanceBaseUrl) ?: return@forEach
            val rawType = fmt.type.orEmpty()
            val mimeOnly = rawType.substringBefore(';').trim()
            val codec = rawType.substringAfter("codecs=", "").trim('"', ' ')
                .takeIf { it.isNotBlank() }
            val bitrate = fmt.bitrate?.toLongOrNull() ?: 0L

            if (mimeOnly.startsWith("audio/", ignoreCase = true)) {
                adaptiveAudios.add(
                    AudioStream(
                        url = streamUrl,
                        bitrate = bitrate,
                        mimeType = mimeOnly,
                        codec = codec ?: fmt.encoding,
                        qualityLabel = fmt.audioQuality?.takeIf { it.isNotBlank() }
                            ?: if (bitrate > 0) "${bitrate / 1000} kbps" else "Audio",
                    ),
                )
            } else if (mimeOnly.startsWith("video/", ignoreCase = true)) {
                val height = parseHeightFromLabel(fmt.qualityLabel ?: fmt.resolution)
                adaptiveVideos.add(
                    StreamVariant(
                        url = streamUrl,
                        qualityLabel = fmt.qualityLabel?.takeIf { it.isNotBlank() }
                            ?: if (height > 0) "${height}p" else "Adaptive",
                        height = height,
                        fps = fmt.fps ?: 0,
                        mimeType = mimeOnly,
                        codec = codec ?: fmt.encoding,
                        bitrate = bitrate,
                        videoOnly = true,
                    ),
                )
            }
        }

        val rawCombined = progressiveVariants + adaptiveVideos
        val combinedVideos = rawCombined
            .filterNot { it.mimeType.contains("3gpp", ignoreCase = true) }
            .ifEmpty { rawCombined }
            .sortedWith(
                compareByDescending<StreamVariant> { !it.videoOnly && it.height > 0 }
                    .thenByDescending { it.height > 0 }
                    .thenByDescending { it.height }
                    .thenByDescending { it.bitrate },
            )

        val captions = mapInvidiousCaptions(dto.captions.orEmpty(), instanceBaseUrl)
        val related = dto.recommendedVideos.orEmpty().mapNotNull { mapInvidiousVideoItem(it, instanceBaseUrl) }
            .distinctBy { it.id }

        val duration = (dto.lengthSeconds ?: 0L).coerceAtLeast(0L)
        val isLive = dto.liveNow == true

        return Video(
            id = validId,
            title = title,
            description = dto.description,
            thumbnailUrl = highThumb,
            lowResThumbnailUrl = lowThumb ?: highThumb,
            channelId = UrlValidator.validateId(dto.authorId)
                ?: UrlValidator.extractChannelId(dto.authorUrl).orEmpty(),
            channelName = dto.author?.trim().orEmpty(),
            channelAvatarUrl = avatarUrl,
            channelVerified = dto.authorVerified == true,
            durationSeconds = if (isLive) 0L else duration,
            viewCount = dto.viewCount,
            viewsText = dto.viewCount?.let(::formatViewCount),
            likeCount = dto.likeCount,
            publishedText = dto.publishedText,
            publishedEpochSeconds = dto.published,
            isLive = isLive,
            isShort = !isLive && duration in 1L..60L,
            hlsUrl = UrlValidator.resolveRelativeOrHttpsUrl(dto.hlsUrl, instanceBaseUrl),
            dashUrl = UrlValidator.resolveRelativeOrHttpsUrl(dto.dashUrl, instanceBaseUrl),
            videoStreams = combinedVideos,
            audioStreams = adaptiveAudios.sortedByDescending { it.bitrate },
            captions = captions,
            relatedVideos = related,
            category = dto.genre,
            provider = ApiProviderType.INVIDIOUS,
            instanceBaseUrl = instanceBaseUrl,
        )
    }

    fun mapInvidiousCaptions(
        dtos: List<InvidiousCaptionDto>,
        instanceBaseUrl: String?,
    ): List<CaptionTrack> {
        return dtos.mapNotNull { cap ->
            val capUrl = UrlValidator.resolveRelativeOrHttpsUrl(cap.url, instanceBaseUrl) ?: return@mapNotNull null
            CaptionTrack(
                url = capUrl,
                languageCode = cap.languageCode?.takeIf { it.isNotBlank() } ?: "und",
                label = cap.label?.takeIf { it.isNotBlank() } ?: (cap.languageCode ?: "Captions"),
                mimeType = "text/vtt",
                autoGenerated = cap.label?.contains("auto", ignoreCase = true) == true,
            )
        }
    }

    fun mapInvidiousSearchResults(
        items: List<InvidiousVideoItemDto>,
        instanceBaseUrl: String?,
        currentPage: Int,
    ): SearchResultPage {
        val videos = mutableListOf<Video>()
        val channels = mutableListOf<Channel>()
        val playlists = mutableListOf<Playlist>()

        items.forEach { item ->
            when (item.type?.lowercase(Locale.US)) {
                "channel" -> {
                    val chId = UrlValidator.validateId(item.authorId)
                        ?: UrlValidator.extractChannelId(item.authorUrl)
                    val name = item.author?.trim().orEmpty().ifBlank { item.title?.trim().orEmpty() }
                    if (chId != null && name.isNotBlank()) {
                        channels.add(
                            Channel(
                                id = chId,
                                name = name,
                                avatarUrl = pickBestAuthorThumbnail(item.authorThumbnails, instanceBaseUrl),
                                description = item.description,
                                subscriberCount = item.subCount,
                                subscriberCountText = item.subCount?.let(::formatSubscribers),
                                verified = item.authorVerified == true,
                                provider = ApiProviderType.INVIDIOUS,
                            ),
                        )
                    }
                }

                "playlist" -> {
                    val plId = UrlValidator.validateId(item.playlistId)
                    val title = item.title?.trim().orEmpty()
                    if (plId != null && title.isNotBlank()) {
                        playlists.add(
                            Playlist(
                                id = plId,
                                title = title,
                                thumbnailUrl = UrlValidator.resolveRelativeOrHttpsUrl(item.playlistThumbnail, instanceBaseUrl),
                                authorName = item.author,
                                authorId = UrlValidator.validateId(item.authorId),
                                videoCount = item.videoCount,
                                provider = ApiProviderType.INVIDIOUS,
                            ),
                        )
                    }
                }

                else -> {
                    mapInvidiousVideoItem(item, instanceBaseUrl)?.let(videos::add)
                }
            }
        }

        val hasNext = items.isNotEmpty()
        return SearchResultPage(
            videos = videos.distinctBy { it.id },
            channels = channels.distinctBy { it.id },
            playlists = playlists.distinctBy { it.id },
            nextPageToken = if (hasNext) (currentPage + 1).toString() else null,
        )
    }

    fun mapInvidiousComments(
        dto: InvidiousCommentsResponseDto,
        instanceBaseUrl: String?,
    ): CommentsPage {
        val comments = dto.comments.orEmpty().mapNotNull { mapInvidiousComment(it, instanceBaseUrl) }
            .distinctBy { it.id }
        return CommentsPage(
            comments = comments,
            nextPageToken = dto.continuation?.takeIf { it.isNotBlank() },
            commentsDisabled = false,
        )
    }

    private fun mapInvidiousComment(dto: InvidiousCommentDto, instanceBaseUrl: String?): Comment? {
        val text = dto.content?.trim().orEmpty()
        if (text.isBlank()) return null
        val id = dto.commentId?.takeIf { it.isNotBlank() } ?: "${dto.author}_${text.hashCode()}"
        return Comment(
            id = id,
            authorName = dto.author?.trim().orEmpty().ifBlank { "Anonymous" },
            authorAvatarUrl = pickBestAuthorThumbnail(dto.authorThumbnails, instanceBaseUrl),
            authorChannelId = UrlValidator.validateId(dto.authorId),
            text = text,
            publishedText = dto.publishedText,
            likeCount = dto.likeCount,
            replyCount = dto.replies?.replyCount ?: 0,
            repliesPageToken = dto.replies?.continuation?.takeIf { it.isNotBlank() },
            isVerified = dto.verified == true,
            isCreatorHearted = dto.authorIsChannelOwner == true,
        )
    }

    fun mapInvidiousChannel(
        channelId: String,
        dto: InvidiousChannelDto,
        instanceBaseUrl: String?,
    ): Channel {
        val resolvedId = UrlValidator.validateId(dto.authorId) ?: channelId
        val tabs = mutableSetOf(ChannelTabType.VIDEOS, ChannelTabType.LATEST)
        dto.tabs.orEmpty().forEach { tabName ->
            when (tabName.lowercase(Locale.US)) {
                "shorts" -> tabs.add(ChannelTabType.SHORTS)
                "streams", "live" -> tabs.add(ChannelTabType.STREAMS)
                "playlists" -> tabs.add(ChannelTabType.PLAYLISTS)
                "community" -> tabs.add(ChannelTabType.COMMUNITY)
            }
        }
        return Channel(
            id = resolvedId,
            name = dto.author?.trim().orEmpty().ifBlank { resolvedId },
            avatarUrl = pickBestAuthorThumbnail(dto.authorThumbnails, instanceBaseUrl),
            bannerUrl = pickBestAuthorThumbnail(dto.authorBanners, instanceBaseUrl),
            description = dto.description,
            subscriberCount = dto.subCount,
            subscriberCountText = dto.subCount?.let(::formatSubscribers),
            verified = dto.authorVerified == true,
            videos = dto.latestVideos.orEmpty().mapNotNull { mapInvidiousVideoItem(it, instanceBaseUrl) }
                .distinctBy { it.id },
            supportedTabs = tabs,
            provider = ApiProviderType.INVIDIOUS,
        )
    }

    fun mapInvidiousPlaylist(
        playlistId: String,
        dto: InvidiousPlaylistDto,
        instanceBaseUrl: String?,
    ): Playlist {
        return Playlist(
            id = UrlValidator.validateId(dto.playlistId) ?: playlistId,
            title = dto.title?.trim().orEmpty().ifBlank { playlistId },
            description = dto.description,
            thumbnailUrl = UrlValidator.resolveRelativeOrHttpsUrl(dto.playlistThumbnail, instanceBaseUrl),
            authorName = dto.author,
            authorId = UrlValidator.validateId(dto.authorId),
            videoCount = dto.videoCount,
            videos = dto.videos.orEmpty().mapNotNull { mapInvidiousVideoItem(it, instanceBaseUrl) }
                .distinctBy { it.id },
            nextPageToken = dto.continuation?.takeIf { it.isNotBlank() },
            provider = ApiProviderType.INVIDIOUS,
            isLocal = false,
        )
    }

    fun mapInvidiousMix(
        mixId: String,
        dto: InvidiousMixDto,
        instanceBaseUrl: String?,
    ): Playlist {
        return Playlist(
            id = dto.mixId ?: mixId,
            title = dto.title?.trim().orEmpty().ifBlank { "Mix" },
            videos = dto.videos.orEmpty().mapNotNull { mapInvidiousVideoItem(it, instanceBaseUrl) }
                .distinctBy { it.id },
            provider = ApiProviderType.INVIDIOUS,
            isLocal = false,
        )
    }

    fun mapInvidiousCommunityPost(
        dto: InvidiousCommunityPostDto,
        instanceBaseUrl: String?,
    ): CommunityPost? {
        val content = dto.content?.trim().orEmpty()
        if (content.isBlank()) return null
        return CommunityPost(
            id = dto.commentId?.takeIf { it.isNotBlank() } ?: content.hashCode().toString(),
            authorName = dto.author?.trim().orEmpty(),
            authorAvatarUrl = pickBestAuthorThumbnail(dto.authorThumbnails, instanceBaseUrl),
            contentText = content,
            publishedText = dto.publishedText,
            likeCount = dto.likeCount,
        )
    }

    private fun pickInvidiousThumbnails(
        thumbs: List<InvidiousThumbnailDto>?,
        instanceBaseUrl: String?,
    ): Pair<String?, String?> {
        if (thumbs.isNullOrEmpty()) return null to null
        val sorted = thumbs.mapNotNull { t ->
            val resolved = UrlValidator.resolveRelativeOrHttpsUrl(t.url, instanceBaseUrl) ?: return@mapNotNull null
            resolved to (t.width ?: 0)
        }.sortedByDescending { it.second }
        val high = sorted.firstOrNull()?.first
        val low = sorted.lastOrNull()?.first
        return high to low
    }

    private fun pickBestAuthorThumbnail(
        thumbs: List<com.tkofficial.youfaa.core.network.dto.InvidiousAuthorThumbnailDto>?,
        instanceBaseUrl: String?,
    ): String? {
        return thumbs.orEmpty()
            .sortedByDescending { it.width ?: 0 }
            .firstNotNullOfOrNull { UrlValidator.resolveRelativeOrHttpsUrl(it.url, instanceBaseUrl) }
    }

    private val canonicalYouTubeIdRegex = Regex("^[A-Za-z0-9_-]{11}$")

    internal fun normalizeYouTubeThumbnail(
        resolvedUrl: String?,
        videoId: String,
        highQuality: Boolean,
    ): String? {
        if (!canonicalYouTubeIdRegex.matches(videoId)) return resolvedUrl
        val preferredVariant = if (highQuality) "hqdefault.jpg" else "mqdefault.jpg"
        if (resolvedUrl.isNullOrBlank()) {
            return "https://i.ytimg.com/vi/$videoId/$preferredVariant"
        }
        val lower = resolvedUrl.lowercase(Locale.US)
        if (lower.contains("ytimg.com")) return resolvedUrl
        if (resolvedUrl.contains("/vi/$videoId/", ignoreCase = true) ||
            resolvedUrl.contains("/vi_webp/$videoId/", ignoreCase = true)
        ) {
            return "https://i.ytimg.com/vi/$videoId/$preferredVariant"
        }
        return resolvedUrl
    }

    private fun parseHeightFromLabel(label: String?): Int {
        if (label.isNullOrBlank()) return 0
        val match = Regex("(\\d{3,4})p", RegexOption.IGNORE_CASE).find(label)
        if (match != null) {
            return match.groupValues[1].toIntOrNull() ?: 0
        }
        val dimMatch = Regex("\\d+x(\\d{3,4})", RegexOption.IGNORE_CASE).find(label)
        return dimMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
    }

    fun formatViewCount(views: Long): String {
        if (views < 0) return ""
        return when {
            views >= 1_000_000_000L -> String.format(Locale.US, "%.1fB views", views / 1_000_000_000.0)
            views >= 1_000_000L -> String.format(Locale.US, "%.1fM views", views / 1_000_000.0)
            views >= 1_000L -> String.format(Locale.US, "%.1fK views", views / 1_000.0)
            else -> "$views views"
        }
    }

    fun formatSubscribers(count: Long): String {
        if (count < 0) return ""
        return when {
            count >= 1_000_000L -> String.format(Locale.US, "%.1fM subscribers", count / 1_000_000.0)
            count >= 1_000L -> String.format(Locale.US, "%.1fK subscribers", count / 1_000.0)
            else -> "$count subscribers"
        }
    }
}
