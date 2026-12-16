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
import okhttp3.HttpUrl.Companion.toHttpUrl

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
    private val httpClient: YouFaaHttpClient? = null,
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
                                validateManifestOnlyDetail(mapped, ApiProviderType.PIPED, instance.baseUrl)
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
                                validateManifestOnlyDetail(mapped, ApiProviderType.INVIDIOUS, instance.baseUrl)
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

    private suspend fun validateManifestOnlyDetail(
        video: Video,
        provider: ApiProviderType,
        instanceUrl: String,
    ): ApiResult<Video> {
        if (video.videoStreams.isNotEmpty() || httpClient == null) {
            return ApiResult.Success(video, provider, instanceUrl)
        }
        val hls = video.hlsUrl?.takeIf { it.isNotBlank() }
        val dash = video.dashUrl?.takeIf { it.isNotBlank() }
        val probeUrl = hls ?: dash
            ?: return ApiResult.Failure(AppError.InvalidResponse("No playable stream URLs returned"))
        val httpUrl = runCatching { probeUrl.toHttpUrl() }.getOrNull()
            ?: return ApiResult.Failure(AppError.ProviderUnavailable(instanceUrl))
        return when (val probe = httpClient.getString(httpUrl, provider, instanceUrl, "manifest_probe")) {
            is ApiResult.Failure -> ApiResult.Failure(AppError.ProviderUnavailable(instanceUrl))
            is ApiResult.Success -> {
                val trimmed = probe.data.trimStart()
                val isHtml = trimmed.startsWith("<html", ignoreCase = true) ||
                    trimmed.startsWith("<!doctype", ignoreCase = true)
                val validManifest = if (hls != null) {
                    !isHtml && trimmed.contains("#EXTM3U", ignoreCase = true)
                } else {
                    !isHtml && trimmed.contains("<MPD", ignoreCase = true)
                }
                if (validManifest) {
                    ApiResult.Success(video, provider, instanceUrl)
                } else {
                    ApiResult.Failure(AppError.ProviderUnavailable(instanceUrl))
                }
            }
        }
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

    suspend fun resolveDownloadableVideo(
        prefs: UserPreferences,
        video: Video,
    ): Video {
        val hasDirect = video.videoStreams.any { !it.videoOnly && !it.isHls && !it.isDash } ||
            video.audioStreams.isNotEmpty()
        if (hasDirect) return video

        val detail = getVideoDetail(prefs, video.id)
        if (detail is ApiResult.Success) {
            val d = detail.data
            if (d.videoStreams.any { !it.videoOnly && !it.isHls && !it.isDash } || d.audioStreams.isNotEmpty()) {
                return d
            }
        }

        val extractor = innertubeExtractor
        if (extractor != null) {
            val direct = extractor.fetchVideoDetail(video.id)
            if (direct is ApiResult.Success) {
                val dv = direct.data
                if (dv.videoStreams.any { !it.videoOnly && !it.isHls && !it.isDash } || dv.audioStreams.isNotEmpty()) {
                    return dv
                }
            }
        }
        return (detail as? ApiResult.Success)?.data ?: video
    }

    suspend fun getChannelVideosTab(
        prefs: UserPreferences,
        channel: Channel,
        tab: ChannelTabType,
        pinnedInstanceUrl: String?,
        continuation: String? = null,
    ): ApiResult<PagedVideos> {
        // When paginating with an opaque continuation token, stay pinned to the channel's provider/instance.
        if (!continuation.isNullOrBlank()) {
            return router.execute(
                preferredProvider = channel.provider,
                manualInstanceUrl = prefs.manualInstanceUrl,
                autoFailover = false,
                requiredProvider = channel.provider,
                pinnedInstanceUrl = pinnedInstanceUrl,
                endpointName = "channel/${channel.id}/${tab.name.lowercase()}/next",
            ) { instance ->
                fetchChannelTabFromInstance(instance.provider, instance.baseUrl, channel, tab, continuation)
            }
        }

        // Initial page load: try channel's own provider first, then fail over across providers & YouTube RSS.
        val allowCrossProvider = prefs.autoFailover && prefs.manualInstanceUrl == null
        val primaryResult = router.execute(
            preferredProvider = channel.provider,
            manualInstanceUrl = prefs.manualInstanceUrl,
            autoFailover = prefs.autoFailover,
            requiredProvider = if (allowCrossProvider) channel.provider else channel.provider,
            pinnedInstanceUrl = if (allowCrossProvider) null else pinnedInstanceUrl,
            endpointName = "channel/${channel.id}/${tab.name.lowercase()}",
        ) { instance ->
            fetchChannelTabFromInstance(instance.provider, instance.baseUrl, channel, tab, continuation = null)
        }

        if (primaryResult is ApiResult.Success && primaryResult.data.videos.isNotEmpty()) {
            return primaryResult
        }

        if (allowCrossProvider) {
            val altProvider = if (channel.provider == ApiProviderType.PIPED) {
                ApiProviderType.INVIDIOUS
            } else {
                ApiProviderType.PIPED
            }
            val altResult = router.execute(
                preferredProvider = altProvider,
                manualInstanceUrl = null,
                autoFailover = true,
                requiredProvider = altProvider,
                pinnedInstanceUrl = null,
                endpointName = "channel/${channel.id}/${tab.name.lowercase()}/alt",
            ) { instance ->
                fetchChannelTabFromInstance(instance.provider, instance.baseUrl, channel, tab, continuation = null)
            }
            if (altResult is ApiResult.Success && altResult.data.videos.isNotEmpty()) {
                return altResult
            }
        }

        // Public YouTube Atom RSS feed fallback for Videos / Latest so channel uploads never show unavailable
        if (prefs.manualInstanceUrl == null && (tab == ChannelTabType.VIDEOS || tab == ChannelTabType.LATEST)) {
            val rssVideos = fetchChannelRssVideos(channel.id, channel.name, channel.avatarUrl)
            if (rssVideos.isNotEmpty()) {
                return ApiResult.Success(
                    PagedVideos(videos = rssVideos, nextPageToken = null, hasMore = false),
                    ApiProviderType.INVIDIOUS,
                    "https://www.youtube.com",
                )
            }
        }

        return primaryResult
    }

    private suspend fun fetchChannelTabFromInstance(
        provider: ApiProviderType,
        baseUrl: String,
        channel: Channel,
        tab: ChannelTabType,
        continuation: String?,
    ): ApiResult<PagedVideos> {
        return when (provider) {
            ApiProviderType.PIPED -> {
                if ((tab == ChannelTabType.VIDEOS || tab == ChannelTabType.LATEST) && continuation == null) {
                    if (channel.videos.isNotEmpty()) {
                        return ApiResult.Success(
                            PagedVideos(
                                videos = channel.videos,
                                nextPageToken = channel.nextPageToken,
                                hasMore = !channel.nextPageToken.isNullOrBlank(),
                            ),
                            ApiProviderType.PIPED,
                            baseUrl,
                        )
                    }
                    val initialNext = channel.nextPageToken?.takeIf { it.isNotBlank() }
                    if (initialNext != null) {
                        return when (val res = pipedService.getChannelNextPage(baseUrl, channel.id, initialNext)) {
                            is ApiResult.Failure -> res
                            is ApiResult.Success -> ApiResult.Success(
                                PagedVideos(
                                    videos = res.data.content.orEmpty()
                                        .mapNotNull { ResponseMappers.mapPipedStreamItem(it, baseUrl) }
                                        .distinctBy { it.id },
                                    nextPageToken = res.data.nextpage?.takeIf { it.isNotBlank() },
                                    hasMore = !res.data.nextpage.isNullOrBlank(),
                                ),
                                ApiProviderType.PIPED,
                                baseUrl,
                            )
                        }
                    }
                }
                if (tab == ChannelTabType.VIDEOS && !continuation.isNullOrBlank()) {
                    when (val res = pipedService.getChannelNextPage(baseUrl, channel.id, continuation)) {
                        is ApiResult.Failure -> res
                        is ApiResult.Success -> ApiResult.Success(
                            PagedVideos(
                                videos = res.data.content.orEmpty()
                                    .mapNotNull { ResponseMappers.mapPipedStreamItem(it, baseUrl) }
                                    .distinctBy { it.id },
                                nextPageToken = res.data.nextpage?.takeIf { it.isNotBlank() },
                                hasMore = !res.data.nextpage.isNullOrBlank(),
                            ),
                            ApiProviderType.PIPED,
                            baseUrl,
                        )
                    }
                } else {
                    val token = channel.pipedTabTokens[tab]
                        ?: return ApiResult.Failure(AppError.UnsupportedEndpoint("channels/tabs/${tab.name}"))
                    when (val res = pipedService.getChannelTab(baseUrl, token)) {
                        is ApiResult.Failure -> res
                        is ApiResult.Success -> ApiResult.Success(
                            PagedVideos(
                                videos = res.data.content.orEmpty()
                                    .mapNotNull { ResponseMappers.mapPipedStreamItem(it, baseUrl) }
                                    .distinctBy { it.id },
                                nextPageToken = res.data.nextpage?.takeIf { it.isNotBlank() },
                                hasMore = !res.data.nextpage.isNullOrBlank(),
                            ),
                            ApiProviderType.PIPED,
                            baseUrl,
                        )
                    }
                }
            }

            ApiProviderType.INVIDIOUS -> {
                when (tab) {
                    ChannelTabType.LATEST -> {
                        when (val res = invidiousService.getChannelLatest(baseUrl, channel.id)) {
                            is ApiResult.Failure -> res
                            is ApiResult.Success -> ApiResult.Success(
                                PagedVideos(
                                    videos = res.data.mapNotNull {
                                        ResponseMappers.mapInvidiousVideoItem(it, baseUrl)
                                    }.distinctBy { it.id },
                                ),
                                ApiProviderType.INVIDIOUS,
                                baseUrl,
                            )
                        }
                    }

                    ChannelTabType.VIDEOS, ChannelTabType.SHORTS, ChannelTabType.STREAMS -> {
                        val res = when (tab) {
                            ChannelTabType.SHORTS -> invidiousService.getChannelShorts(baseUrl, channel.id, continuation)
                            ChannelTabType.STREAMS -> invidiousService.getChannelStreams(baseUrl, channel.id, continuation)
                            else -> invidiousService.getChannelVideos(baseUrl, channel.id, continuation)
                        }
                        when (res) {
                            is ApiResult.Failure -> res
                            is ApiResult.Success -> ApiResult.Success(
                                PagedVideos(
                                    videos = res.data.videos.orEmpty()
                                        .mapNotNull { ResponseMappers.mapInvidiousVideoItem(it, baseUrl) }
                                        .distinctBy { it.id },
                                    nextPageToken = res.data.continuation?.takeIf { it.isNotBlank() },
                                    hasMore = !res.data.continuation.isNullOrBlank(),
                                ),
                                ApiProviderType.INVIDIOUS,
                                baseUrl,
                            )
                        }
                    }

                    else -> ApiResult.Failure(AppError.UnsupportedEndpoint(tab.name))
                }
            }
        }
    }

    private suspend fun fetchChannelRssVideos(
        channelId: String,
        channelName: String,
        channelAvatarUrl: String?,
    ): List<Video> {
        val client = httpClient ?: return emptyList()
        val validId = UrlValidator.validateId(channelId) ?: return emptyList()
        val rssUrl = UrlValidator.buildEndpointUrl(
            baseUrl = "https://www.youtube.com",
            pathSegments = listOf("feeds", "videos.xml"),
            queryParams = mapOf("channel_id" to validId),
        ) ?: return emptyList()
        val res = client.getString(
            url = rssUrl,
            provider = ApiProviderType.INVIDIOUS,
            instanceBaseUrl = "https://www.youtube.com",
            endpointLabel = "youtube/feeds/videos.xml",
        )
        if (res !is ApiResult.Success) return emptyList()

        val entryRegex = Regex("<entry>([\\s\\S]*?)</entry>")
        val videoIdRegex = Regex("<yt:videoId>([A-Za-z0-9_-]{11})</yt:videoId>")
        val titleRegex = Regex("<title>([\\s\\S]*?)</title>")
        val authorRegex = Regex("<author>\\s*<name>([\\s\\S]*?)</name>")
        val viewsRegex = Regex("<media:statistics\\s+views=\"(\\d+)\"")
        val publishedRegex = Regex("<published>([^<]+)</published>")

        return entryRegex.findAll(res.data).mapNotNull { match ->
            val block = match.groupValues[1]
            val vid = videoIdRegex.find(block)?.groupValues?.getOrNull(1) ?: return@mapNotNull null
            val rawTitle = titleRegex.find(block)?.groupValues?.getOrNull(1).orEmpty()
            val cleanTitle = decodeXmlEntities(rawTitle).trim()
            if (cleanTitle.isBlank()) return@mapNotNull null
            val authorName = decodeXmlEntities(
                authorRegex.find(block)?.groupValues?.getOrNull(1).orEmpty(),
            ).trim().ifBlank { channelName }
            val views = viewsRegex.find(block)?.groupValues?.getOrNull(1)?.toLongOrNull()
            val pubText = publishedRegex.find(block)?.groupValues?.getOrNull(1)?.substringBefore('T')
            Video(
                id = vid,
                title = cleanTitle,
                thumbnailUrl = "https://i.ytimg.com/vi/$vid/hqdefault.jpg",
                lowResThumbnailUrl = "https://i.ytimg.com/vi/$vid/mqdefault.jpg",
                channelId = validId,
                channelName = authorName,
                channelAvatarUrl = channelAvatarUrl,
                viewCount = views,
                viewsText = views?.let(ResponseMappers::formatViewCount),
                publishedText = pubText,
                isShort = false,
                provider = ApiProviderType.INVIDIOUS,
            )
        }.distinctBy { it.id }.toList()
    }

    private fun decodeXmlEntities(raw: String): String = raw
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")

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
