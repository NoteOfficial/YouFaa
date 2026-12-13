package com.tkofficial.youfaa.core.network.service

import com.tkofficial.youfaa.core.model.ApiProviderType
import com.tkofficial.youfaa.core.model.ApiResult
import com.tkofficial.youfaa.core.model.AppError
import com.tkofficial.youfaa.core.network.UrlValidator
import com.tkofficial.youfaa.core.network.YouFaaHttpClient
import com.tkofficial.youfaa.core.network.dto.PipedChannelResponseDto
import com.tkofficial.youfaa.core.network.dto.PipedChannelTabPageDto
import com.tkofficial.youfaa.core.network.dto.PipedCommentsResponseDto
import com.tkofficial.youfaa.core.network.dto.PipedPlaylistResponseDto
import com.tkofficial.youfaa.core.network.dto.PipedSearchResponseDto
import com.tkofficial.youfaa.core.network.dto.PipedStreamItemDto
import com.tkofficial.youfaa.core.network.dto.PipedStreamsResponseDto
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray

class PipedApiService(
    private val httpClient: YouFaaHttpClient,
) {
    suspend fun getUnauthenticatedFeed(
        baseUrl: String,
        channelIds: List<String>,
    ): ApiResult<List<PipedStreamItemDto>> {
        val validIds = channelIds.mapNotNull { UrlValidator.validateId(it) }
        if (validIds.isEmpty()) {
            return ApiResult.Success(emptyList(), ApiProviderType.PIPED, baseUrl)
        }
        val url = UrlValidator.buildEndpointUrl(
            baseUrl = baseUrl,
            pathSegments = listOf("feed", "unauthenticated"),
            queryParams = mapOf("channels" to validIds.joinToString(",")),
        ) ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid Piped URL"))

        return when (val raw = httpClient.getString(url, ApiProviderType.PIPED, baseUrl, "/feed/unauthenticated")) {
            is ApiResult.Failure -> raw
            is ApiResult.Success -> httpClient.decodeJson<List<PipedStreamItemDto>>(raw.data)
                .let { wrapResult(it, baseUrl) }
        }
    }

    suspend fun getTrending(
        baseUrl: String,
        region: String,
    ): ApiResult<List<PipedStreamItemDto>> {
        val url = UrlValidator.buildEndpointUrl(
            baseUrl = baseUrl,
            pathSegments = listOf("trending"),
            queryParams = mapOf("region" to region.ifBlank { "US" }),
        ) ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid Piped URL"))

        return when (val raw = httpClient.getString(url, ApiProviderType.PIPED, baseUrl, "/trending")) {
            is ApiResult.Failure -> raw
            is ApiResult.Success -> httpClient.decodeJson<List<PipedStreamItemDto>>(raw.data)
                .let { wrapResult(it, baseUrl) }
        }
    }

    suspend fun getStreams(
        baseUrl: String,
        videoId: String,
    ): ApiResult<PipedStreamsResponseDto> {
        val validId = UrlValidator.validateId(videoId)
            ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid video ID"))
        val url = UrlValidator.buildEndpointUrl(
            baseUrl = baseUrl,
            pathSegments = listOf("streams", validId),
        ) ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid Piped URL"))

        return when (val raw = httpClient.getString(url, ApiProviderType.PIPED, baseUrl, "/streams/$validId")) {
            is ApiResult.Failure -> raw
            is ApiResult.Success -> {
                when (val parsed = httpClient.decodeJson<PipedStreamsResponseDto>(raw.data)) {
                    is ApiResult.Failure -> parsed
                    is ApiResult.Success -> {
                        val dto = parsed.data
                        if (!dto.error.isNullOrBlank() || !dto.message.isNullOrBlank()) {
                            val msg = (dto.error ?: dto.message).orEmpty()
                            if (msg.contains("age", ignoreCase = true) ||
                                msg.contains("sign in", ignoreCase = true) ||
                                msg.contains("restricted", ignoreCase = true) ||
                                msg.contains("private", ignoreCase = true)
                            ) {
                                ApiResult.Failure(AppError.RestrictedContent(msg))
                            } else {
                                ApiResult.Failure(AppError.ProviderUnavailable(baseUrl))
                            }
                        } else {
                            ApiResult.Success(dto, ApiProviderType.PIPED, baseUrl)
                        }
                    }
                }
            }
        }
    }

    suspend fun getComments(
        baseUrl: String,
        videoId: String,
    ): ApiResult<PipedCommentsResponseDto> {
        val validId = UrlValidator.validateId(videoId)
            ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid video ID"))
        val url = UrlValidator.buildEndpointUrl(
            baseUrl = baseUrl,
            pathSegments = listOf("comments", validId),
        ) ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid Piped URL"))

        return when (val raw = httpClient.getString(url, ApiProviderType.PIPED, baseUrl, "/comments/$validId")) {
            is ApiResult.Failure -> raw
            is ApiResult.Success -> httpClient.decodeJson<PipedCommentsResponseDto>(raw.data)
                .let { wrapResult(it, baseUrl) }
        }
    }

    suspend fun getCommentsNextPage(
        baseUrl: String,
        videoId: String,
        nextPageToken: String,
    ): ApiResult<PipedCommentsResponseDto> {
        val validId = UrlValidator.validateId(videoId)
            ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid video ID"))
        val url = UrlValidator.buildEndpointUrl(
            baseUrl = baseUrl,
            pathSegments = listOf("nextpage", "comments", validId),
            queryParams = mapOf("nextpage" to nextPageToken),
        ) ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid Piped URL"))

        return when (val raw = httpClient.getString(url, ApiProviderType.PIPED, baseUrl, "/nextpage/comments/$validId")) {
            is ApiResult.Failure -> raw
            is ApiResult.Success -> httpClient.decodeJson<PipedCommentsResponseDto>(raw.data)
                .let { wrapResult(it, baseUrl) }
        }
    }

    suspend fun search(
        baseUrl: String,
        query: String,
        filter: String = "all",
    ): ApiResult<PipedSearchResponseDto> {
        val url = UrlValidator.buildEndpointUrl(
            baseUrl = baseUrl,
            pathSegments = listOf("search"),
            queryParams = mapOf("q" to query, "filter" to filter),
        ) ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid Piped URL"))

        return when (val raw = httpClient.getString(url, ApiProviderType.PIPED, baseUrl, "/search")) {
            is ApiResult.Failure -> raw
            is ApiResult.Success -> httpClient.decodeJson<PipedSearchResponseDto>(raw.data)
                .let { wrapResult(it, baseUrl) }
        }
    }

    suspend fun searchNextPage(
        baseUrl: String,
        query: String,
        filter: String = "all",
        nextPageToken: String,
    ): ApiResult<PipedSearchResponseDto> {
        val url = UrlValidator.buildEndpointUrl(
            baseUrl = baseUrl,
            pathSegments = listOf("nextpage", "search"),
            queryParams = mapOf("q" to query, "filter" to filter, "nextpage" to nextPageToken),
        ) ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid Piped URL"))

        return when (val raw = httpClient.getString(url, ApiProviderType.PIPED, baseUrl, "/nextpage/search")) {
            is ApiResult.Failure -> raw
            is ApiResult.Success -> httpClient.decodeJson<PipedSearchResponseDto>(raw.data)
                .let { wrapResult(it, baseUrl) }
        }
    }

    suspend fun getSuggestions(
        baseUrl: String,
        query: String,
    ): ApiResult<List<String>> {
        val url = UrlValidator.buildEndpointUrl(
            baseUrl = baseUrl,
            pathSegments = listOf("suggestions"),
            queryParams = mapOf("query" to query),
        ) ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid Piped URL"))

        return when (val raw = httpClient.getString(url, ApiProviderType.PIPED, baseUrl, "/suggestions")) {
            is ApiResult.Failure -> raw
            is ApiResult.Success -> parseSuggestionsPayload(raw.data, baseUrl)
        }
    }

    suspend fun getChannel(
        baseUrl: String,
        channelId: String,
    ): ApiResult<PipedChannelResponseDto> {
        val validId = UrlValidator.validateId(channelId)
            ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid channel ID"))
        val url = UrlValidator.buildEndpointUrl(
            baseUrl = baseUrl,
            pathSegments = listOf("channel", validId),
        ) ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid Piped URL"))

        return when (val raw = httpClient.getString(url, ApiProviderType.PIPED, baseUrl, "/channel/$validId")) {
            is ApiResult.Failure -> raw
            is ApiResult.Success -> httpClient.decodeJson<PipedChannelResponseDto>(raw.data)
                .let { wrapResult(it, baseUrl) }
        }
    }

    suspend fun getChannelNextPage(
        baseUrl: String,
        channelId: String,
        nextPageToken: String,
    ): ApiResult<PipedChannelTabPageDto> {
        val validId = UrlValidator.validateId(channelId)
            ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid channel ID"))
        val url = UrlValidator.buildEndpointUrl(
            baseUrl = baseUrl,
            pathSegments = listOf("nextpage", "channel", validId),
            queryParams = mapOf("nextpage" to nextPageToken),
        ) ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid Piped URL"))

        return when (val raw = httpClient.getString(url, ApiProviderType.PIPED, baseUrl, "/nextpage/channel/$validId")) {
            is ApiResult.Failure -> raw
            is ApiResult.Success -> httpClient.decodeJson<PipedChannelTabPageDto>(raw.data)
                .let { wrapResult(it, baseUrl) }
        }
    }

    suspend fun getChannelTab(
        baseUrl: String,
        dataToken: String,
    ): ApiResult<PipedChannelTabPageDto> {
        val url = UrlValidator.buildEndpointUrl(
            baseUrl = baseUrl,
            pathSegments = listOf("channels", "tabs"),
            queryParams = mapOf("data" to dataToken),
        ) ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid Piped URL"))

        return when (val raw = httpClient.getString(url, ApiProviderType.PIPED, baseUrl, "/channels/tabs")) {
            is ApiResult.Failure -> raw
            is ApiResult.Success -> httpClient.decodeJson<PipedChannelTabPageDto>(raw.data)
                .let { wrapResult(it, baseUrl) }
        }
    }

    suspend fun getPlaylist(
        baseUrl: String,
        playlistId: String,
    ): ApiResult<PipedPlaylistResponseDto> {
        val validId = UrlValidator.validateId(playlistId)
            ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid playlist ID"))
        val url = UrlValidator.buildEndpointUrl(
            baseUrl = baseUrl,
            pathSegments = listOf("playlists", validId),
        ) ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid Piped URL"))

        return when (val raw = httpClient.getString(url, ApiProviderType.PIPED, baseUrl, "/playlists/$validId")) {
            is ApiResult.Failure -> raw
            is ApiResult.Success -> httpClient.decodeJson<PipedPlaylistResponseDto>(raw.data)
                .let { wrapResult(it, baseUrl) }
        }
    }

    suspend fun getPlaylistNextPage(
        baseUrl: String,
        playlistId: String,
        nextPageToken: String,
    ): ApiResult<PipedPlaylistResponseDto> {
        val validId = UrlValidator.validateId(playlistId)
            ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid playlist ID"))
        val url = UrlValidator.buildEndpointUrl(
            baseUrl = baseUrl,
            pathSegments = listOf("nextpage", "playlists", validId),
            queryParams = mapOf("nextpage" to nextPageToken),
        ) ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid Piped URL"))

        return when (val raw = httpClient.getString(url, ApiProviderType.PIPED, baseUrl, "/nextpage/playlists/$validId")) {
            is ApiResult.Failure -> raw
            is ApiResult.Success -> httpClient.decodeJson<PipedPlaylistResponseDto>(raw.data)
                .let { wrapResult(it, baseUrl) }
        }
    }

    private fun parseSuggestionsPayload(raw: String, baseUrl: String): ApiResult<List<String>> {
        return try {
            val root = httpClient.json.parseToJsonElement(raw).jsonArray
            val list = when {
                root.isEmpty() -> emptyList()
                root.all { it is JsonPrimitive } -> root.mapNotNull { (it as? JsonPrimitive)?.content }
                root.size >= 2 && root[1] is JsonArray ->
                    root[1].jsonArray.mapNotNull { (it as? JsonPrimitive)?.content }
                else -> emptyList()
            }
            ApiResult.Success(list.filter { it.isNotBlank() }, ApiProviderType.PIPED, baseUrl)
        } catch (_: Throwable) {
            ApiResult.Failure(AppError.InvalidResponse("Malformed suggestions payload"))
        }
    }

    private fun <T> wrapResult(result: ApiResult<T>, baseUrl: String): ApiResult<T> = when (result) {
        is ApiResult.Success -> ApiResult.Success(result.data, ApiProviderType.PIPED, baseUrl)
        is ApiResult.Failure -> result
    }
}
