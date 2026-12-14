package com.tkofficial.youfaa.core.network

import com.tkofficial.youfaa.core.model.ApiProviderType
import com.tkofficial.youfaa.core.model.ApiResult
import com.tkofficial.youfaa.core.model.AppError
import com.tkofficial.youfaa.core.model.CaptionTrack
import com.tkofficial.youfaa.core.model.Channel
import com.tkofficial.youfaa.core.model.ChannelTabType
import com.tkofficial.youfaa.core.model.CommentsPage
import com.tkofficial.youfaa.core.model.CommunityPost
import com.tkofficial.youfaa.core.model.PagedVideos
import com.tkofficial.youfaa.core.model.Playlist
import com.tkofficial.youfaa.core.model.SearchFilterType
import com.tkofficial.youfaa.core.model.SearchResultPage
import com.tkofficial.youfaa.core.model.UserPreferences
import com.tkofficial.youfaa.core.model.Video
import com.tkofficial.youfaa.core.network.dto.InvidiousResolveUrlDto
import com.tkofficial.youfaa.core.network.mapper.ResponseMappers
import com.tkofficial.youfaa.core.network.service.InvidiousApiService
import com.tkofficial.youfaa.core.network.service.PipedApiService
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

data class RoutedPage<T>(
    val payload: T,
    val provider: ApiProviderType,
    val instanceUrl: String,
)

class UnifiedVideoRepository(
    private val pipedService: PipedApiService,
    private val invidiousService: InvidiousApiService,
    private val router: ProviderRouter,
    private val cache: RequestCache,
    private val innertubeExtractor: InnertubeFallbackExtractor? = null,
) {
    suspend fun getTrending(
        prefs: UserPreferences,
        region: String = prefs.regionCode,
        invidiousType: String? = null,
        forceRefresh: Boolean = false,
    ): ApiResult<List<Video>> {
        val cacheKey = "trending:${prefs.preferredProvider.name}:$region:${invidiousType.orEmpty()}"
        if (!forceRefresh) {
            cache.get<List<Video>>(cacheKey)?.let { cached ->
                return ApiResult.Success(cached, fromCache = true)
            }
        }

        val result = router.execute(
            preferredProvider = prefs.preferredProvider,
            manualInstanceUrl = prefs.manualInstanceUrl,
            autoFailover = prefs.autoFailover,
            endpointName = "trending",
        ) { instance ->
            when (instance.provider) {
                ApiProviderType.PIPED -> {
                    when (val res = pipedService.getTrending(instance.baseUrl, region)) {
                        is ApiResult.Failure -> res
                        is ApiResult.Success -> {
                            val mapped = res.data.mapNotNull {
                                ResponseMappers.mapPipedStreamItem(it, instance.baseUrl)
                            }.distinctBy { it.id }
                            ApiResult.Success(mapped, ApiProviderType.PIPED, instance.baseUrl)
                        }
                    }
                }

                ApiProviderType.INVIDIOUS -> {
                    when (val res = invidiousService.getTrending(instance.baseUrl, region, invidiousType)) {
                        is ApiResult.Failure -> res
                        is ApiResult.Success -> {
                            val mapped = res.data.mapNotNull {
                                ResponseMappers.mapInvidiousVideoItem(it, instance.baseUrl)
                            }.distinctBy { it.id }
                            ApiResult.Success(mapped, ApiProviderType.INVIDIOUS, instance.baseUrl)
                        }
                    }
                }
            }
        }

        if (result is ApiResult.Success && !prefs.dataSaver) {
            cache.put(cacheKey, result.data)
        }
        return result
    }

    suspend fun getPopular(
        prefs: UserPreferences,
        forceRefresh: Boolean = false,
    ): ApiResult<List<Video>> {
        val cacheKey = "popular:invidious"
        if (!forceRefresh) {
            cache.get<List<Video>>(cacheKey)?.let { return ApiResult.Success(it, fromCache = true) }
        }

        val result = router.execute(
            preferredProvider = ApiProviderType.INVIDIOUS,
            manualInstanceUrl = prefs.manualInstanceUrl,
            autoFailover = prefs.autoFailover,
            requiredProvider = ApiProviderType.INVIDIOUS,
            endpointName = "/api/v1/popular",
        ) { instance ->
            when (val res = invidiousService.getPopular(instance.baseUrl)) {
                is ApiResult.Failure -> res
                is ApiResult.Success -> {
                    val mapped = res.data.mapNotNull {
                        ResponseMappers.mapInvidiousVideoItem(it, instance.baseUrl)
                    }.distinctBy { it.id }
                    ApiResult.Success(mapped, ApiProviderType.INVIDIOUS, instance.baseUrl)
                }
            }
        }

        if (result is ApiResult.Success && !prefs.dataSaver) {
            cache.put(cacheKey, result.data)
        }
        return result
    }

    suspend fun getSubscriptionsFeed(
        prefs: UserPreferences,
        channelIds: List<String>,
    ): ApiResult<List<Video>> {
        val validIds = channelIds.mapNotNull { UrlValidator.validateId(it) }.distinct()
        if (validIds.isEmpty()) return ApiResult.Success(emptyList())

        val pipedResult = router.execute(
            preferredProvider = ApiProviderType.PIPED,
            manualInstanceUrl = prefs.manualInstanceUrl,
            autoFailover = prefs.autoFailover,
            requiredProvider = ApiProviderType.PIPED,
            endpointName = "/feed/unauthenticated",
        ) { instance ->
            when (val res = pipedService.getUnauthenticatedFeed(instance.baseUrl, validIds.take(25))) {
                is ApiResult.Failure -> res
                is ApiResult.Success -> {
                    val mapped = res.data.mapNotNull {
                        ResponseMappers.mapPipedStreamItem(it, instance.baseUrl)
                    }.distinctBy { it.id }
                    ApiResult.Success(mapped, ApiProviderType.PIPED, instance.baseUrl)
                }
            }
        }
        if (pipedResult is ApiResult.Success || !prefs.autoFailover) {
            return pipedResult
        }

        // Fallback via Invidious per-channel latest endpoint
        return router.execute(
            preferredProvider = ApiProviderType.INVIDIOUS,
            manualInstanceUrl = prefs.manualInstanceUrl,
            autoFailover = prefs.autoFailover,
            requiredProvider = ApiProviderType.INVIDIOUS,
            endpointName = "/api/v1/channels/latest",
        ) { instance ->
            coroutineScope {
                val results = validIds.take(8).map { chId ->
                    async { invidiousService.getChannelLatest(instance.baseUrl, chId) }
                }.awaitAll()
                val videos = results.filterIsInstance<ApiResult.Success<List<com.tkofficial.youfaa.core.network.dto.InvidiousVideoItemDto>>>()
                    .flatMap { it.data }
                    .mapNotNull { ResponseMappers.mapInvidiousVideoItem(it, instance.baseUrl) }
                    .distinctBy { it.id }
                    .sortedByDescending { it.publishedEpochSeconds ?: 0L }

                if (videos.isNotEmpty() || results.any { it is ApiResult.Success }) {
                    ApiResult.Success(videos, ApiProviderType.INVIDIOUS, instance.baseUrl)
                } else {
                    results.filterIsInstance<ApiResult.Failure>().firstOrNull()
                        ?: ApiResult.Failure(AppError.ProviderUnavailable(instance.baseUrl))
                }
            }
        }
    }

    suspend fun getVideoDetail(
        prefs: UserPreferences,
        videoId: String,
        requiredProvider: ApiProviderType? = null,
    ): ApiResult<Video> {
        val validId = UrlValidator.validateId(videoId)
            ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid video ID"))

        // Stream URLs expire; never serve stale stream URLs from permanent cache.
        val routerResult = router.execute(
            preferredProvider = requiredProvider ?: prefs.preferredProvider,
            manualInstanceUrl = prefs.manualInstanceUrl,
            autoFailover = prefs.autoFailover,
            requiredProvider = requiredProvider,
            endpointName = "streams/$validId",
        ) { instance ->
            when (instance.provider) {
                ApiProviderType.PIPED -> {
                    when (val res = pipedService.getStreams(instance.baseUrl, validId)) {
                        is ApiResult.Failure -> res
                        is ApiResult.Success -> {
                            val mapped = ResponseMappers.mapPipedStreamDetail(validId, res.data, instance.baseUrl)
                            if (mapped != null && mapped.hasPlayableMedia) {
                                ApiResult.Success(mapped, ApiProviderType.PIPED, instance.baseUrl)
                            } else {
                                ApiResult.Failure(AppError.InvalidResponse("No playable stream URLs returned"))
                            }
                        }
                    }
                }

                ApiProviderType.INVIDIOUS -> {
                    when (val res = invidiousService.getVideo(instance.baseUrl, validId)) {
                        is ApiResult.Failure -> res
                        is ApiResult.Success -> {
                            val mapped = ResponseMappers.mapInvidiousVideoDetail(validId, res.data, instance.baseUrl)
                            if (mapped != null && mapped.hasPlayableMedia) {
                                ApiResult.Success(mapped, ApiProviderType.INVIDIOUS, instance.baseUrl)
                            } else {
                                ApiResult.Failure(AppError.InvalidResponse("No playable stream URLs returned"))
                            }
                        }
                    }
                }
            }
        }

        if (routerResult is ApiResult.Success) return routerResult

        val canUseDirectFallback = innertubeExtractor != null &&
            prefs.autoFailover &&
            prefs.manualInstanceUrl == null &&
            requiredProvider == null &&
            routerResult is ApiResult.Failure &&
            routerResult.error !is AppError.NoNetwork &&
            routerResult.error !is AppError.ContentNotFound &&
            routerResult.error !is AppError.InvalidRequest

        if (canUseDirectFallback) {
            val directResult = innertubeExtractor.fetchVideoDetail(validId)
            if (directResult is ApiResult.Success) return directResult
        }

        return routerResult
    }

    suspend fun getDirectFallbackVideo(
        prefs: UserPreferences,
        videoId: String,
    ): ApiResult<Video> {
        val extractor = innertubeExtractor
            ?: return ApiResult.Failure(AppError.ProviderUnavailable())
        if (!prefs.autoFailover || prefs.manualInstanceUrl != null) {
            return ApiResult.Failure(AppError.ProviderUnavailable())
        }
        return extractor.fetchVideoDetail(videoId)
    }

    suspend fun getAlternativeProviderVideo(
        prefs: UserPreferences,
        videoId: String,
        failedProvider: ApiProviderType,
    ): ApiResult<Video> {
        val altProvider = if (failedProvider == ApiProviderType.PIPED) {
            ApiProviderType.INVIDIOUS
        } else {
            ApiProviderType.PIPED
        }
        val result = getVideoDetail(prefs = prefs, videoId = videoId, requiredProvider = altProvider)
        return when (result) {
            is ApiResult.Success -> {
                if (result.data.id == videoId && result.data.hasPlayableMedia) {
                    result
                } else {
                    ApiResult.Failure(AppError.ProviderUnavailable())
                }
            }
            is ApiResult.Failure -> result
        }
    }

    suspend fun getCaptions(
        prefs: UserPreferences,
        videoId: String,
    ): ApiResult<List<CaptionTrack>> {
        return router.execute(
            preferredProvider = ApiProviderType.INVIDIOUS,
            manualInstanceUrl = prefs.manualInstanceUrl,
            autoFailover = prefs.autoFailover,
            requiredProvider = ApiProviderType.INVIDIOUS,
            endpointName = "/api/v1/captions/$videoId",
        ) { instance ->
            when (val res = invidiousService.getCaptions(instance.baseUrl, videoId)) {
                is ApiResult.Failure -> res
                is ApiResult.Success -> ApiResult.Success(
                    ResponseMappers.mapInvidiousCaptions(res.data.captions.orEmpty(), instance.baseUrl),
                    ApiProviderType.INVIDIOUS,
                    instance.baseUrl,
                )
            }
        }
    }

    suspend fun getComments(
        prefs: UserPreferences,
        videoId: String,
        nextPageToken: String? = null,
        pinnedProvider: ApiProviderType? = null,
        pinnedInstanceUrl: String? = null,
    ): ApiResult<RoutedPage<CommentsPage>> {
        return router.execute(
            preferredProvider = pinnedProvider ?: prefs.preferredProvider,
            manualInstanceUrl = prefs.manualInstanceUrl,
            autoFailover = prefs.autoFailover && nextPageToken == null,
            requiredProvider = pinnedProvider,
            pinnedInstanceUrl = pinnedInstanceUrl,
            endpointName = "comments/$videoId",
        ) { instance ->
            when (instance.provider) {
                ApiProviderType.PIPED -> {
                    val res = if (nextPageToken.isNullOrBlank()) {
                        pipedService.getComments(instance.baseUrl, videoId)
                    } else {
                        pipedService.getCommentsNextPage(instance.baseUrl, videoId, nextPageToken)
                    }
                    when (res) {
                        is ApiResult.Failure -> res
                        is ApiResult.Success -> ApiResult.Success(
                            RoutedPage(
                                payload = ResponseMappers.mapPipedComments(res.data, instance.baseUrl),
                                provider = ApiProviderType.PIPED,
                                instanceUrl = instance.baseUrl,
                            ),
                            ApiProviderType.PIPED,
                            instance.baseUrl,
                        )
                    }
                }

                ApiProviderType.INVIDIOUS -> {
                    when (val res = invidiousService.getComments(instance.baseUrl, videoId, nextPageToken)) {
                        is ApiResult.Failure -> res
                        is ApiResult.Success -> ApiResult.Success(
                            RoutedPage(
                                payload = ResponseMappers.mapInvidiousComments(res.data, instance.baseUrl),
                                provider = ApiProviderType.INVIDIOUS,
                                instanceUrl = instance.baseUrl,
                            ),
                            ApiProviderType.INVIDIOUS,
                            instance.baseUrl,
                        )
                    }
                }
            }
        }
    }

    suspend fun search(
        prefs: UserPreferences,
        query: String,
        filter: SearchFilterType = SearchFilterType.ALL,
        nextPageToken: String? = null,
        pinnedProvider: ApiProviderType? = null,
        pinnedInstanceUrl: String? = null,
    ): ApiResult<RoutedPage<SearchResultPage>> {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) {
            return ApiResult.Success(
                RoutedPage(SearchResultPage(), prefs.preferredProvider, ""),
            )
        }

        return router.execute(
            preferredProvider = pinnedProvider ?: prefs.preferredProvider,
            manualInstanceUrl = prefs.manualInstanceUrl,
            autoFailover = prefs.autoFailover && nextPageToken == null,
            requiredProvider = pinnedProvider,
            pinnedInstanceUrl = pinnedInstanceUrl,
            endpointName = "search",
        ) { instance ->
            when (instance.provider) {
                ApiProviderType.PIPED -> {
                    val res = if (nextPageToken.isNullOrBlank()) {
                        pipedService.search(instance.baseUrl, cleanQuery, filter.pipedFilter)
                    } else {
                        pipedService.searchNextPage(instance.baseUrl, cleanQuery, filter.pipedFilter, nextPageToken)
                    }
                    when (res) {
                        is ApiResult.Failure -> res
                        is ApiResult.Success -> ApiResult.Success(
                            RoutedPage(
                                payload = ResponseMappers.mapPipedSearchResponse(res.data, instance.baseUrl),
                                provider = ApiProviderType.PIPED,
                                instanceUrl = instance.baseUrl,
                            ),
                            ApiProviderType.PIPED,
                            instance.baseUrl,
                        )
                    }
                }

                ApiProviderType.INVIDIOUS -> {
                    val pageNum = nextPageToken?.toIntOrNull()?.coerceAtLeast(1) ?: 1
                    when (val res = invidiousService.search(instance.baseUrl, cleanQuery, pageNum, filter.invidiousType)) {
                        is ApiResult.Failure -> res
                        is ApiResult.Success -> ApiResult.Success(
                            RoutedPage(
                                payload = ResponseMappers.mapInvidiousSearchResults(res.data, instance.baseUrl, pageNum),
                                provider = ApiProviderType.INVIDIOUS,
                                instanceUrl = instance.baseUrl,
                            ),
                            ApiProviderType.INVIDIOUS,
                            instance.baseUrl,
                        )
                    }
                }
            }
        }
    }

    suspend fun getSuggestions(
        prefs: UserPreferences,
        query: String,
    ): ApiResult<List<String>> {
        val clean = query.trim()
        if (clean.length < 2) return ApiResult.Success(emptyList())
        return router.execute(
            preferredProvider = prefs.preferredProvider,
            manualInstanceUrl = prefs.manualInstanceUrl,
            autoFailover = prefs.autoFailover,
            endpointName = "suggestions",
        ) { instance ->
            when (instance.provider) {
                ApiProviderType.PIPED -> pipedService.getSuggestions(instance.baseUrl, clean)
                ApiProviderType.INVIDIOUS -> invidiousService.getSuggestions(instance.baseUrl, clean)
            }
        }
    }

    suspend fun getChannel(
        prefs: UserPreferences,
        channelId: String,
    ): ApiResult<RoutedPage<Channel>> {
        val validId = UrlValidator.validateId(channelId)
            ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid channel ID"))
        return router.execute(
            preferredProvider = prefs.preferredProvider,
            manualInstanceUrl = prefs.manualInstanceUrl,
            autoFailover = prefs.autoFailover,
            endpointName = "channel/$validId",
        ) { instance ->
            when (instance.provider) {
                ApiProviderType.PIPED -> {
                    when (val res = pipedService.getChannel(instance.baseUrl, validId)) {
                        is ApiResult.Failure -> res
                        is ApiResult.Success -> ApiResult.Success(
                            RoutedPage(
                                payload = ResponseMappers.mapPipedChannel(validId, res.data, instance.baseUrl),
                                provider = ApiProviderType.PIPED,
                                instanceUrl = instance.baseUrl,
                            ),
                            ApiProviderType.PIPED,
                            instance.baseUrl,
                        )
                    }
                }

                ApiProviderType.INVIDIOUS -> {
                    when (val res = invidiousService.getChannel(instance.baseUrl, validId)) {
                        is ApiResult.Failure -> res
                        is ApiResult.Success -> ApiResult.Success(
                            RoutedPage(
                                payload = ResponseMappers.mapInvidiousChannel(validId, res.data, instance.baseUrl),
                                provider = ApiProviderType.INVIDIOUS,
                                instanceUrl = instance.baseUrl,
                            ),
                            ApiProviderType.INVIDIOUS,
                            instance.baseUrl,
                        )
                    }
                }
            }
        }
    }

    suspend fun getChannelVideosTab(
        prefs: UserPreferences,
        channel: Channel,
        tab: ChannelTabType,
        pinnedInstanceUrl: String?,
        continuation: String? = null,
    ): ApiResult<PagedVideos> {
        return router.execute(
            preferredProvider = channel.provider,
            manualInstanceUrl = prefs.manualInstanceUrl,
            autoFailover = prefs.autoFailover && continuation == null,
            requiredProvider = channel.provider,
            pinnedInstanceUrl = pinnedInstanceUrl,
            endpointName = "channel/${channel.id}/${tab.name.lowercase()}",
        ) { instance ->
            when (instance.provider) {
                ApiProviderType.PIPED -> {
                    if (tab == ChannelTabType.VIDEOS && !continuation.isNullOrBlank()) {
                        when (val res = pipedService.getChannelNextPage(instance.baseUrl, channel.id, continuation)) {
                            is ApiResult.Failure -> res
                            is ApiResult.Success -> ApiResult.Success(
                                PagedVideos(
                                    videos = res.data.content.orEmpty()
                                        .mapNotNull { ResponseMappers.mapPipedStreamItem(it, instance.baseUrl) }
                                        .distinctBy { it.id },
                                    nextPageToken = res.data.nextpage?.takeIf { it.isNotBlank() },
                                    hasMore = !res.data.nextpage.isNullOrBlank(),
                                ),
                                ApiProviderType.PIPED,
                                instance.baseUrl,
                            )
                        }
                    } else {
                        val token = channel.pipedTabTokens[tab]
                            ?: return@execute ApiResult.Failure(AppError.UnsupportedEndpoint("channels/tabs/${tab.name}"))
                        when (val res = pipedService.getChannelTab(instance.baseUrl, token)) {
                            is ApiResult.Failure -> res
                            is ApiResult.Success -> ApiResult.Success(
                                PagedVideos(
                                    videos = res.data.content.orEmpty()
                                        .mapNotNull { ResponseMappers.mapPipedStreamItem(it, instance.baseUrl) }
                                        .distinctBy { it.id },
                                    nextPageToken = res.data.nextpage?.takeIf { it.isNotBlank() },
                                    hasMore = !res.data.nextpage.isNullOrBlank(),
                                ),
                                ApiProviderType.PIPED,
                                instance.baseUrl,
                            )
                        }
                    }
                }

                ApiProviderType.INVIDIOUS -> {
                    when (tab) {
                        ChannelTabType.LATEST -> {
                            when (val res = invidiousService.getChannelLatest(instance.baseUrl, channel.id)) {
                                is ApiResult.Failure -> res
                                is ApiResult.Success -> ApiResult.Success(
                                    PagedVideos(
                                        videos = res.data.mapNotNull {
                                            ResponseMappers.mapInvidiousVideoItem(it, instance.baseUrl)
                                        }.distinctBy { it.id },
                                    ),
                                    ApiProviderType.INVIDIOUS,
                                    instance.baseUrl,
                                )
                            }
                        }

                        ChannelTabType.VIDEOS, ChannelTabType.SHORTS, ChannelTabType.STREAMS -> {
                            val res = when (tab) {
                                ChannelTabType.SHORTS -> invidiousService.getChannelShorts(instance.baseUrl, channel.id, continuation)
                                ChannelTabType.STREAMS -> invidiousService.getChannelStreams(instance.baseUrl, channel.id, continuation)
                                else -> invidiousService.getChannelVideos(instance.baseUrl, channel.id, continuation)
                            }
                            when (res) {
                                is ApiResult.Failure -> res
                                is ApiResult.Success -> ApiResult.Success(
                                    PagedVideos(
                                        videos = res.data.videos.orEmpty()
                                            .mapNotNull { ResponseMappers.mapInvidiousVideoItem(it, instance.baseUrl) }
                                            .distinctBy { it.id },
                                        nextPageToken = res.data.continuation?.takeIf { it.isNotBlank() },
                                        hasMore = !res.data.continuation.isNullOrBlank(),
                                    ),
                                    ApiProviderType.INVIDIOUS,
                                    instance.baseUrl,
                                )
                            }
                        }

                        else -> ApiResult.Failure(AppError.UnsupportedEndpoint(tab.name))
                    }
                }
            }
        }
    }

    suspend fun getChannelPlaylistsTab(
        prefs: UserPreferences,
        channel: Channel,
        pinnedInstanceUrl: String?,
    ): ApiResult<List<Playlist>> {
        val token = channel.pipedTabTokens[ChannelTabType.PLAYLISTS]
            ?: return ApiResult.Failure(AppError.UnsupportedEndpoint("channels/tabs/playlists"))
        return router.execute(
            preferredProvider = ApiProviderType.PIPED,
            manualInstanceUrl = prefs.manualInstanceUrl,
            autoFailover = prefs.autoFailover,
            requiredProvider = ApiProviderType.PIPED,
            pinnedInstanceUrl = pinnedInstanceUrl,
            endpointName = "channel/${channel.id}/playlists",
        ) { instance ->
            when (val res = pipedService.getChannelTab(instance.baseUrl, token)) {
                is ApiResult.Failure -> res
                is ApiResult.Success -> {
                    val playlists = res.data.content.orEmpty()
                        .mapNotNull { ResponseMappers.mapPipedPlaylistItem(it, instance.baseUrl) }
                        .distinctBy { it.id }
                    ApiResult.Success(playlists, ApiProviderType.PIPED, instance.baseUrl)
                }
            }
        }
    }

    suspend fun getChannelPlaylists(
        prefs: UserPreferences,
        channelId: String,
    ): ApiResult<List<Playlist>> {
        return router.execute(
            preferredProvider = ApiProviderType.INVIDIOUS,
            manualInstanceUrl = prefs.manualInstanceUrl,
            autoFailover = prefs.autoFailover,
            requiredProvider = ApiProviderType.INVIDIOUS,
            endpointName = "/api/v1/channels/$channelId/playlists",
        ) { instance ->
            when (val res = invidiousService.getChannelPlaylists(instance.baseUrl, channelId)) {
                is ApiResult.Failure -> res
                is ApiResult.Success -> {
                    val playlists = res.data.playlists.orEmpty().mapNotNull { item ->
                        val plId = UrlValidator.validateId(item.playlistId) ?: return@mapNotNull null
                        val title = item.title?.trim().orEmpty()
                        if (title.isBlank()) return@mapNotNull null
                        Playlist(
                            id = plId,
                            title = title,
                            thumbnailUrl = UrlValidator.resolveRelativeOrHttpsUrl(item.playlistThumbnail, instance.baseUrl),
                            authorName = item.author,
                            authorId = item.authorId,
                            videoCount = item.videoCount,
                            provider = ApiProviderType.INVIDIOUS,
                        )
                    }
                    ApiResult.Success(playlists, ApiProviderType.INVIDIOUS, instance.baseUrl)
                }
            }
        }
    }

    suspend fun getChannelCommunity(
        prefs: UserPreferences,
        channelId: String,
    ): ApiResult<List<CommunityPost>> {
        return router.execute(
            preferredProvider = ApiProviderType.INVIDIOUS,
            manualInstanceUrl = prefs.manualInstanceUrl,
            autoFailover = prefs.autoFailover,
            requiredProvider = ApiProviderType.INVIDIOUS,
            endpointName = "/api/v1/channels/$channelId/community",
        ) { instance ->
            when (val res = invidiousService.getChannelCommunity(instance.baseUrl, channelId)) {
                is ApiResult.Failure -> res
                is ApiResult.Success -> ApiResult.Success(
                    res.data.comments.orEmpty().mapNotNull {
                        ResponseMappers.mapInvidiousCommunityPost(it, instance.baseUrl)
                    },
                    ApiProviderType.INVIDIOUS,
                    instance.baseUrl,
                )
            }
        }
    }

    suspend fun getPlaylist(
        prefs: UserPreferences,
        playlistId: String,
        nextPageToken: String? = null,
        pinnedProvider: ApiProviderType? = null,
        pinnedInstanceUrl: String? = null,
    ): ApiResult<RoutedPage<Playlist>> {
        val validId = UrlValidator.validateId(playlistId)
            ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid playlist ID"))
        return router.execute(
            preferredProvider = pinnedProvider ?: prefs.preferredProvider,
            manualInstanceUrl = prefs.manualInstanceUrl,
            autoFailover = prefs.autoFailover && nextPageToken == null,
            requiredProvider = pinnedProvider,
            pinnedInstanceUrl = pinnedInstanceUrl,
            endpointName = "playlists/$validId",
        ) { instance ->
            when (instance.provider) {
                ApiProviderType.PIPED -> {
                    val res = if (nextPageToken.isNullOrBlank()) {
                        pipedService.getPlaylist(instance.baseUrl, validId)
                    } else {
                        pipedService.getPlaylistNextPage(instance.baseUrl, validId, nextPageToken)
                    }
                    when (res) {
                        is ApiResult.Failure -> res
                        is ApiResult.Success -> ApiResult.Success(
                            RoutedPage(
                                payload = ResponseMappers.mapPipedPlaylist(validId, res.data, instance.baseUrl),
                                provider = ApiProviderType.PIPED,
                                instanceUrl = instance.baseUrl,
                            ),
                            ApiProviderType.PIPED,
                            instance.baseUrl,
                        )
                    }
                }

                ApiProviderType.INVIDIOUS -> {
                    val pageNum = nextPageToken?.toIntOrNull()?.coerceAtLeast(1) ?: 1
                    when (val res = invidiousService.getPlaylist(instance.baseUrl, validId, pageNum)) {
                        is ApiResult.Failure -> res
                        is ApiResult.Success -> {
                            val mapped = ResponseMappers.mapInvidiousPlaylist(validId, res.data, instance.baseUrl)
                            val nextToken = if (mapped.videos.isNotEmpty() &&
                                (mapped.videoCount == null || pageNum * 100 < mapped.videoCount)
                            ) {
                                (pageNum + 1).toString()
                            } else {
                                null
                            }
                            ApiResult.Success(
                                RoutedPage(
                                    payload = mapped.copy(nextPageToken = nextToken),
                                    provider = ApiProviderType.INVIDIOUS,
                                    instanceUrl = instance.baseUrl,
                                ),
                                ApiProviderType.INVIDIOUS,
                                instance.baseUrl,
                            )
                        }
                    }
                }
            }
        }
    }

    suspend fun getMix(prefs: UserPreferences, mixId: String): ApiResult<Playlist> {
        return router.execute(
            preferredProvider = ApiProviderType.INVIDIOUS,
            manualInstanceUrl = prefs.manualInstanceUrl,
            autoFailover = prefs.autoFailover,
            requiredProvider = ApiProviderType.INVIDIOUS,
            endpointName = "/api/v1/mixes/$mixId",
        ) { instance ->
            when (val res = invidiousService.getMix(instance.baseUrl, mixId)) {
                is ApiResult.Failure -> res
                is ApiResult.Success -> ApiResult.Success(
                    ResponseMappers.mapInvidiousMix(mixId, res.data, instance.baseUrl),
                    ApiProviderType.INVIDIOUS,
                    instance.baseUrl,
                )
            }
        }
    }

    suspend fun getHashtag(prefs: UserPreferences, tag: String, page: Int = 1): ApiResult<List<Video>> {
        return router.execute(
            preferredProvider = ApiProviderType.INVIDIOUS,
            manualInstanceUrl = prefs.manualInstanceUrl,
            autoFailover = prefs.autoFailover,
            requiredProvider = ApiProviderType.INVIDIOUS,
            endpointName = "/api/v1/hashtag/$tag",
        ) { instance ->
            when (val res = invidiousService.getHashtag(instance.baseUrl, tag, page)) {
                is ApiResult.Failure -> res
                is ApiResult.Success -> ApiResult.Success(
                    res.data.mapNotNull { ResponseMappers.mapInvidiousVideoItem(it, instance.baseUrl) }
                        .distinctBy { it.id },
                    ApiProviderType.INVIDIOUS,
                    instance.baseUrl,
                )
            }
        }
    }

    suspend fun resolveUrl(prefs: UserPreferences, targetUrl: String): ApiResult<InvidiousResolveUrlDto> {
        return router.execute(
            preferredProvider = ApiProviderType.INVIDIOUS,
            manualInstanceUrl = prefs.manualInstanceUrl,
            autoFailover = prefs.autoFailover,
            requiredProvider = ApiProviderType.INVIDIOUS,
            endpointName = "/api/v1/resolveurl",
        ) { instance ->
            invidiousService.resolveUrl(instance.baseUrl, targetUrl)
        }
    }

    fun clearCache() {
        cache.clear()
    }

    fun cacheEntryCount(): Int = cache.entryCount()
}
