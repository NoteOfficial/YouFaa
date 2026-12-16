package com.tkofficial.youfaa.core.network.service

import com.tkofficial.youfaa.core.model.ApiProviderType
import com.tkofficial.youfaa.core.model.ApiResult
import com.tkofficial.youfaa.core.model.AppError
import com.tkofficial.youfaa.core.network.UrlValidator
import com.tkofficial.youfaa.core.network.YouFaaHttpClient
import com.tkofficial.youfaa.core.network.dto.InvidiousCaptionsResponseDto
import com.tkofficial.youfaa.core.network.dto.InvidiousChannelDto
import com.tkofficial.youfaa.core.network.dto.InvidiousChannelPlaylistsDto
import com.tkofficial.youfaa.core.network.dto.InvidiousChannelVideosPageDto
import com.tkofficial.youfaa.core.network.dto.InvidiousCommentsResponseDto
import com.tkofficial.youfaa.core.network.dto.InvidiousCommunityResponseDto
import com.tkofficial.youfaa.core.network.dto.InvidiousHashtagResponseDto
import com.tkofficial.youfaa.core.network.dto.InvidiousMixDto
import com.tkofficial.youfaa.core.network.dto.InvidiousPlaylistDto
import com.tkofficial.youfaa.core.network.dto.InvidiousResolveUrlDto
import com.tkofficial.youfaa.core.network.dto.InvidiousStatsDto
import com.tkofficial.youfaa.core.network.dto.InvidiousSuggestionsDto
import com.tkofficial.youfaa.core.network.dto.InvidiousVideoDetailDto
import com.tkofficial.youfaa.core.network.dto.InvidiousVideoItemDto
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement

class InvidiousApiService(
    private val httpClient: YouFaaHttpClient,
) {
    suspend fun getStats(baseUrl: String): ApiResult<InvidiousStatsDto> {
        val url = UrlValidator.buildEndpointUrl(baseUrl, listOf("api", "v1", "stats"))
            ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid Invidious URL"))
        return when (val raw = httpClient.getString(url, ApiProviderType.INVIDIOUS, baseUrl, "/api/v1/stats")) {
            is ApiResult.Failure -> raw
            is ApiResult.Success -> httpClient.decodeJson<InvidiousStatsDto>(raw.data)
                .let { wrapResult(it, baseUrl) }
        }
    }

    suspend fun getTrending(
        baseUrl: String,
        region: String,
        type: String? = null,
    ): ApiResult<List<InvidiousVideoItemDto>> {
        val url = UrlValidator.buildEndpointUrl(
            baseUrl = baseUrl,
            pathSegments = listOf("api", "v1", "trending"),
            queryParams = mapOf(
                "region" to region.ifBlank { "US" },
                "type" to type,
            ),
        ) ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid Invidious URL"))
        return when (val raw = httpClient.getString(url, ApiProviderType.INVIDIOUS, baseUrl, "/api/v1/trending")) {
            is ApiResult.Failure -> raw
            is ApiResult.Success -> httpClient.decodeJson<List<InvidiousVideoItemDto>>(raw.data)
                .let { wrapResult(it, baseUrl) }
        }
    }

    suspend fun getPopular(baseUrl: String): ApiResult<List<InvidiousVideoItemDto>> {
        val url = UrlValidator.buildEndpointUrl(baseUrl, listOf("api", "v1", "popular"))
            ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid Invidious URL"))
        return when (val raw = httpClient.getString(url, ApiProviderType.INVIDIOUS, baseUrl, "/api/v1/popular")) {
            is ApiResult.Failure -> raw
            is ApiResult.Success -> httpClient.decodeJson<List<InvidiousVideoItemDto>>(raw.data)
                .let { wrapResult(it, baseUrl) }
        }
    }

    suspend fun search(
        baseUrl: String,
        query: String,
        page: Int = 1,
        type: String = "all",
    ): ApiResult<List<InvidiousVideoItemDto>> {
        val url = UrlValidator.buildEndpointUrl(
            baseUrl = baseUrl,
            pathSegments = listOf("api", "v1", "search"),
            queryParams = mapOf(
                "q" to query,
                "page" to page.coerceAtLeast(1).toString(),
                "type" to type,
            ),
        ) ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid Invidious URL"))
        return when (val raw = httpClient.getString(url, ApiProviderType.INVIDIOUS, baseUrl, "/api/v1/search")) {
            is ApiResult.Failure -> raw
            is ApiResult.Success -> httpClient.decodeJson<List<InvidiousVideoItemDto>>(raw.data)
                .let { wrapResult(it, baseUrl) }
        }
    }

    suspend fun getSuggestions(
        baseUrl: String,
        query: String,
    ): ApiResult<List<String>> {
        val url = UrlValidator.buildEndpointUrl(
            baseUrl = baseUrl,
            pathSegments = listOf("api", "v1", "search", "suggestions"),
            queryParams = mapOf("q" to query),
        ) ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid Invidious URL"))
        return when (val raw = httpClient.getString(url, ApiProviderType.INVIDIOUS, baseUrl, "/api/v1/search/suggestions")) {
            is ApiResult.Failure -> raw
            is ApiResult.Success -> when (val dto = httpClient.decodeJson<InvidiousSuggestionsDto>(raw.data)) {
                is ApiResult.Failure -> dto
                is ApiResult.Success -> ApiResult.Success(
                    dto.data.suggestions.orEmpty().filter { it.isNotBlank() },
                    ApiProviderType.INVIDIOUS,
                    baseUrl,
                )
            }
        }
    }

    suspend fun getVideo(
        baseUrl: String,
        videoId: String,
    ): ApiResult<InvidiousVideoDetailDto> {
        val validId = UrlValidator.validateId(videoId)
            ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid video ID"))
        val url = UrlValidator.buildEndpointUrl(baseUrl, listOf("api", "v1", "videos", validId))
            ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid Invidious URL"))
        return when (val raw = httpClient.getString(url, ApiProviderType.INVIDIOUS, baseUrl, "/api/v1/videos/$validId")) {
            is ApiResult.Failure -> raw
            is ApiResult.Success -> when (val parsed = httpClient.decodeJson<InvidiousVideoDetailDto>(raw.data)) {
                is ApiResult.Failure -> parsed
                is ApiResult.Success -> {
                    val err = parsed.data.error
                    if (!err.isNullOrBlank()) {
                        if (com.tkofficial.youfaa.core.network.mapper.ApiErrorMapper.isGenuineContentRestrictionMessage(err)) {
                            ApiResult.Failure(AppError.RestrictedContent(err))
                        } else {
                            ApiResult.Failure(AppError.ProviderUnavailable(baseUrl))
                        }
                    } else {
                        ApiResult.Success(parsed.data, ApiProviderType.INVIDIOUS, baseUrl)
                    }
                }
            }
        }
    }

    suspend fun getComments(
        baseUrl: String,
        videoId: String,
        continuation: String? = null,
    ): ApiResult<InvidiousCommentsResponseDto> {
        val validId = UrlValidator.validateId(videoId)
            ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid video ID"))
        val url = UrlValidator.buildEndpointUrl(
            baseUrl = baseUrl,
            pathSegments = listOf("api", "v1", "comments", validId),
            queryParams = mapOf("continuation" to continuation),
        ) ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid Invidious URL"))
        return when (val raw = httpClient.getString(url, ApiProviderType.INVIDIOUS, baseUrl, "/api/v1/comments/$validId")) {
            is ApiResult.Failure -> raw
            is ApiResult.Success -> httpClient.decodeJson<InvidiousCommentsResponseDto>(raw.data)
                .let { wrapResult(it, baseUrl) }
        }
    }

    suspend fun getCaptions(
        baseUrl: String,
        videoId: String,
    ): ApiResult<InvidiousCaptionsResponseDto> {
        val validId = UrlValidator.validateId(videoId)
            ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid video ID"))
        val url = UrlValidator.buildEndpointUrl(baseUrl, listOf("api", "v1", "captions", validId))
            ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid Invidious URL"))
        return when (val raw = httpClient.getString(url, ApiProviderType.INVIDIOUS, baseUrl, "/api/v1/captions/$validId")) {
            is ApiResult.Failure -> raw
            is ApiResult.Success -> httpClient.decodeJson<InvidiousCaptionsResponseDto>(raw.data)
                .let { wrapResult(it, baseUrl) }
        }
    }

    suspend fun getChannel(
        baseUrl: String,
        channelId: String,
    ): ApiResult<InvidiousChannelDto> {
        val validId = UrlValidator.validateId(channelId)
            ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid channel ID"))
        val url = UrlValidator.buildEndpointUrl(baseUrl, listOf("api", "v1", "channels", validId))
            ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid Invidious URL"))
        return when (val raw = httpClient.getString(url, ApiProviderType.INVIDIOUS, baseUrl, "/api/v1/channels/$validId")) {
            is ApiResult.Failure -> raw
            is ApiResult.Success -> httpClient.decodeJson<InvidiousChannelDto>(raw.data)
                .let { wrapResult(it, baseUrl) }
        }
    }

    suspend fun getChannelLatest(
        baseUrl: String,
        channelId: String,
    ): ApiResult<List<InvidiousVideoItemDto>> {
        val validId = UrlValidator.validateId(channelId)
            ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid channel ID"))
        val url = UrlValidator.buildEndpointUrl(baseUrl, listOf("api", "v1", "channels", validId, "latest"))
            ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid Invidious URL"))
        return when (val raw = httpClient.getString(url, ApiProviderType.INVIDIOUS, baseUrl, "/api/v1/channels/$validId/latest")) {
            is ApiResult.Failure -> raw
            is ApiResult.Success -> when (val parsed = parseChannelVideosOrArray(raw.data, baseUrl)) {
                is ApiResult.Failure -> parsed
                is ApiResult.Success -> ApiResult.Success(
                    parsed.data.videos.orEmpty(),
                    ApiProviderType.INVIDIOUS,
                    baseUrl,
                )
            }
        }
    }

    suspend fun getChannelVideos(
        baseUrl: String,
        channelId: String,
        continuation: String? = null,
    ): ApiResult<InvidiousChannelVideosPageDto> =
        fetchChannelVideoTab(baseUrl, channelId, "videos", continuation)

    suspend fun getChannelShorts(
        baseUrl: String,
        channelId: String,
        continuation: String? = null,
    ): ApiResult<InvidiousChannelVideosPageDto> =
        fetchChannelVideoTab(baseUrl, channelId, "shorts", continuation)

    suspend fun getChannelStreams(
        baseUrl: String,
        channelId: String,
        continuation: String? = null,
    ): ApiResult<InvidiousChannelVideosPageDto> =
        fetchChannelVideoTab(baseUrl, channelId, "streams", continuation)

    suspend fun getChannelPlaylists(
        baseUrl: String,
        channelId: String,
        continuation: String? = null,
    ): ApiResult<InvidiousChannelPlaylistsDto> {
        val validId = UrlValidator.validateId(channelId)
            ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid channel ID"))
        val url = UrlValidator.buildEndpointUrl(
            baseUrl = baseUrl,
            pathSegments = listOf("api", "v1", "channels", validId, "playlists"),
            queryParams = mapOf("continuation" to continuation),
        ) ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid Invidious URL"))
        return when (val raw = httpClient.getString(url, ApiProviderType.INVIDIOUS, baseUrl, "/api/v1/channels/$validId/playlists")) {
            is ApiResult.Failure -> raw
            is ApiResult.Success -> httpClient.decodeJson<InvidiousChannelPlaylistsDto>(raw.data)
                .let { wrapResult(it, baseUrl) }
        }
    }

    suspend fun getChannelCommunity(
        baseUrl: String,
        channelId: String,
        continuation: String? = null,
    ): ApiResult<InvidiousCommunityResponseDto> {
        val validId = UrlValidator.validateId(channelId)
            ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid channel ID"))
        val url = UrlValidator.buildEndpointUrl(
            baseUrl = baseUrl,
            pathSegments = listOf("api", "v1", "channels", validId, "community"),
            queryParams = mapOf("continuation" to continuation),
        ) ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid Invidious URL"))
        return when (val raw = httpClient.getString(url, ApiProviderType.INVIDIOUS, baseUrl, "/api/v1/channels/$validId/community")) {
            is ApiResult.Failure -> raw
            is ApiResult.Success -> httpClient.decodeJson<InvidiousCommunityResponseDto>(raw.data)
                .let { wrapResult(it, baseUrl) }
        }
    }

    suspend fun getPlaylist(
        baseUrl: String,
        playlistId: String,
        page: Int = 1,
    ): ApiResult<InvidiousPlaylistDto> {
        val validId = UrlValidator.validateId(playlistId)
            ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid playlist ID"))
        val url = UrlValidator.buildEndpointUrl(
            baseUrl = baseUrl,
            pathSegments = listOf("api", "v1", "playlists", validId),
            queryParams = mapOf("page" to page.coerceAtLeast(1).toString()),
        ) ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid Invidious URL"))
        return when (val raw = httpClient.getString(url, ApiProviderType.INVIDIOUS, baseUrl, "/api/v1/playlists/$validId")) {
            is ApiResult.Failure -> raw
            is ApiResult.Success -> httpClient.decodeJson<InvidiousPlaylistDto>(raw.data)
                .let { wrapResult(it, baseUrl) }
        }
    }

    suspend fun getMix(
        baseUrl: String,
        mixId: String,
    ): ApiResult<InvidiousMixDto> {
        val validId = UrlValidator.validateId(mixId)
            ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid mix ID"))
        val url = UrlValidator.buildEndpointUrl(baseUrl, listOf("api", "v1", "mixes", validId))
            ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid Invidious URL"))
        return when (val raw = httpClient.getString(url, ApiProviderType.INVIDIOUS, baseUrl, "/api/v1/mixes/$validId")) {
            is ApiResult.Failure -> raw
            is ApiResult.Success -> httpClient.decodeJson<InvidiousMixDto>(raw.data)
                .let { wrapResult(it, baseUrl) }
        }
    }

    suspend fun getHashtag(
        baseUrl: String,
        tag: String,
        page: Int = 1,
    ): ApiResult<List<InvidiousVideoItemDto>> {
        val cleanTag = tag.trim().removePrefix("#")
        if (cleanTag.isBlank()) {
            return ApiResult.Failure(AppError.InvalidRequest("Hashtag cannot be empty"))
        }
        val url = UrlValidator.buildEndpointUrl(
            baseUrl = baseUrl,
            pathSegments = listOf("api", "v1", "hashtag", cleanTag),
            queryParams = mapOf("page" to page.coerceAtLeast(1).toString()),
        ) ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid Invidious URL"))
        return when (val raw = httpClient.getString(url, ApiProviderType.INVIDIOUS, baseUrl, "/api/v1/hashtag/$cleanTag")) {
            is ApiResult.Failure -> raw
            is ApiResult.Success -> parseHashtagVideosOrArray(raw.data, baseUrl)
        }
    }

    suspend fun resolveUrl(
        baseUrl: String,
        targetUrl: String,
    ): ApiResult<InvidiousResolveUrlDto> {
        val url = UrlValidator.buildEndpointUrl(
            baseUrl = baseUrl,
            pathSegments = listOf("api", "v1", "resolveurl"),
            queryParams = mapOf("url" to targetUrl),
        ) ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid Invidious URL"))
        return when (val raw = httpClient.getString(url, ApiProviderType.INVIDIOUS, baseUrl, "/api/v1/resolveurl")) {
            is ApiResult.Failure -> raw
            is ApiResult.Success -> httpClient.decodeJson<InvidiousResolveUrlDto>(raw.data)
                .let { wrapResult(it, baseUrl) }
        }
    }

    private suspend fun fetchChannelVideoTab(
        baseUrl: String,
        channelId: String,
        tabSegment: String,
        continuation: String?,
    ): ApiResult<InvidiousChannelVideosPageDto> {
        val validId = UrlValidator.validateId(channelId)
            ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid channel ID"))
        val url = UrlValidator.buildEndpointUrl(
            baseUrl = baseUrl,
            pathSegments = listOf("api", "v1", "channels", validId, tabSegment),
            queryParams = mapOf("continuation" to continuation),
        ) ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid Invidious URL"))

        return when (val raw = httpClient.getString(url, ApiProviderType.INVIDIOUS, baseUrl, "/api/v1/channels/$validId/$tabSegment")) {
            is ApiResult.Failure -> raw
            is ApiResult.Success -> parseChannelVideosOrArray(raw.data, baseUrl)
        }
    }

    private fun parseChannelVideosOrArray(
        raw: String,
        baseUrl: String,
    ): ApiResult<InvidiousChannelVideosPageDto> {
        return try {
            val element = httpClient.json.parseToJsonElement(raw)
            val dto = when (element) {
                is JsonObject -> httpClient.json.decodeFromJsonElement<InvidiousChannelVideosPageDto>(element)
                is JsonArray -> InvidiousChannelVideosPageDto(
                    videos = httpClient.json.decodeFromJsonElement<List<InvidiousVideoItemDto>>(element),
                    continuation = null,
                )
                else -> return ApiResult.Failure(AppError.InvalidResponse("Unexpected channel videos JSON"))
            }
            ApiResult.Success(dto, ApiProviderType.INVIDIOUS, baseUrl)
        } catch (_: Throwable) {
            ApiResult.Failure(AppError.InvalidResponse("Failed to parse channel videos"))
        }
    }

    private fun parseHashtagVideosOrArray(
        raw: String,
        baseUrl: String,
    ): ApiResult<List<InvidiousVideoItemDto>> {
        val trimmed = raw.trimStart()
        if (trimmed.startsWith("<")) {
            return ApiResult.Failure(AppError.ProviderUnavailable(instanceUrl = baseUrl))
        }
        return try {
            val element = httpClient.json.parseToJsonElement(raw)
            val list = when (element) {
                is JsonObject -> {
                    val dto = httpClient.json.decodeFromJsonElement<InvidiousHashtagResponseDto>(element)
                    dto.results ?: dto.videos.orEmpty()
                }
                is JsonArray -> httpClient.json.decodeFromJsonElement<List<InvidiousVideoItemDto>>(element)
                else -> return ApiResult.Failure(AppError.InvalidResponse("Unexpected hashtag JSON"))
            }
            ApiResult.Success(list, ApiProviderType.INVIDIOUS, baseUrl)
        } catch (_: Throwable) {
            ApiResult.Failure(AppError.InvalidResponse("Failed to parse hashtag videos"))
        }
    }

    private fun <T> wrapResult(result: ApiResult<T>, baseUrl: String): ApiResult<T> = when (result) {
        is ApiResult.Success -> ApiResult.Success(result.data, ApiProviderType.INVIDIOUS, baseUrl)
        is ApiResult.Failure -> result
    }
}
