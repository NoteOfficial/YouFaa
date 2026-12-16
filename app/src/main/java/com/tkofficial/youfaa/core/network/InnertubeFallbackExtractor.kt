package com.tkofficial.youfaa.core.network

import com.tkofficial.youfaa.core.model.ApiProviderType
import com.tkofficial.youfaa.core.model.ApiResult
import com.tkofficial.youfaa.core.model.AppError
import com.tkofficial.youfaa.core.model.AudioStream
import com.tkofficial.youfaa.core.model.CaptionTrack
import com.tkofficial.youfaa.core.model.StreamVariant
import com.tkofficial.youfaa.core.model.Video
import com.tkofficial.youfaa.core.network.mapper.ResponseMappers
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * Direct on-device YouTube player resolver used only as a fallback when public Piped/Invidious
 * proxy instances fail or block streams (e.g., datacenter IP restrictions or expired URLs).
 */
class InnertubeFallbackExtractor(
    private val httpClient: YouFaaHttpClient,
) {
    private data class ClientSpec(
        val clientName: String,
        val clientVersion: String,
        val userAgent: String,
        val osName: String,
        val osVersion: String,
        val deviceModel: String,
        val clientIdHeader: String,
    )

    private val clients = listOf(
        ClientSpec(
            clientName = "ANDROID_VR",
            clientVersion = "1.61.48",
            userAgent = "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
            osName = "Android",
            osVersion = "12L",
            deviceModel = "Quest 3",
            clientIdHeader = "28",
        ),
        ClientSpec(
            clientName = "IOS",
            clientVersion = "20.10.4",
            userAgent = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
            osName = "iOS",
            osVersion = "18.3.2.22D82",
            deviceModel = "iPhone16,2",
            clientIdHeader = "5",
        ),
        ClientSpec(
            clientName = "ANDROID",
            clientVersion = "20.10.38",
            userAgent = "com.google.android.youtube/20.10.38 (Linux; U; Android 14; Pixel 8) gzip",
            osName = "Android",
            osVersion = "14",
            deviceModel = "Pixel 8",
            clientIdHeader = "3",
        ),
        ClientSpec(
            clientName = "ANDROID_VR",
            clientVersion = "1.60.19",
            userAgent = "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; Quest 3 Build/SQ3A.220605.009.A1) gzip",
            osName = "Android",
            osVersion = "12L",
            deviceModel = "Quest 3",
            clientIdHeader = "28",
        ),
    )

    suspend fun fetchVideoDetail(videoId: String): ApiResult<Video> {
        val validId = UrlValidator.validateId(videoId)
            ?: return ApiResult.Failure(AppError.InvalidRequest("Invalid video ID"))
        if (!CANONICAL_YOUTUBE_ID_REGEX.matches(validId)) {
            return ApiResult.Failure(AppError.InvalidRequest("Non-canonical video ID"))
        }

        val visitorData = fetchVisitorData(validId)
        val playerUrl = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false".toHttpUrl()
        var lastError: AppError = AppError.ProviderUnavailable()

        for (spec in clients) {
            val visitorField = if (!visitorData.isNullOrBlank()) {
                "\"visitorData\": \"$visitorData\","
            } else {
                ""
            }
            val payload = """
                {
                  "context": {
                    "client": {
                      "clientName": "${spec.clientName}",
                      "clientVersion": "${spec.clientVersion}",
                      "userAgent": "${spec.userAgent}",
                      "osName": "${spec.osName}",
                      "osVersion": "${spec.osVersion}",
                      "deviceModel": "${spec.deviceModel}",
                      $visitorField
                      "hl": "en",
                      "gl": "US",
                      "utcOffsetMinutes": 0
                    }
                  },
                  "videoId": "$validId",
                  "racyCheckOk": true,
                  "contentCheckOk": true
                }
            """.trimIndent()

            val headers = buildMap {
                put("User-Agent", spec.userAgent)
                put("X-YouTube-Client-Name", spec.clientIdHeader)
                put("X-YouTube-Client-Version", spec.clientVersion)
                put("Origin", "https://www.youtube.com")
                if (!visitorData.isNullOrBlank()) {
                    put("X-Goog-Visitor-Id", visitorData)
                }
            }

            val response = httpClient.postJson(
                url = playerUrl,
                jsonBody = payload,
                extraHeaders = headers,
                endpointLabel = "innertube/player/${spec.clientName}",
            )

            when (response) {
                is ApiResult.Failure -> {
                    lastError = response.error
                }
                is ApiResult.Success -> {
                    val parsed = parsePlayerJson(validId, response.data, userAgent = spec.userAgent)
                    if (parsed != null && parsed.hasPlayableMedia) {
                        return ApiResult.Success(
                            data = parsed,
                            provider = ApiProviderType.INVIDIOUS,
                            instanceUrl = "https://www.youtube.com",
                        )
                    }
                    lastError = AppError.ProviderUnavailable("https://www.youtube.com")
                }
            }
        }

        return ApiResult.Failure(lastError)
    }

    private suspend fun fetchVisitorData(videoId: String): String? {
        val embedUrl = runCatching { "https://www.youtube.com/embed/$videoId".toHttpUrl() }.getOrNull()
            ?: return null
        val res = httpClient.getString(
            url = embedUrl,
            endpointLabel = "embed_visitor_data",
        )
        if (res !is ApiResult.Success) return null
        val match = VISITOR_DATA_REGEX.find(res.data) ?: return null
        val raw = match.groupValues.drop(1).firstOrNull { it.isNotBlank() } ?: return null
        return raw.takeIf { it.length in 6..120 && !it.contains('"') && !it.contains('\\') }
    }

    internal fun parsePlayerJson(
        videoId: String,
        rawJson: String,
        userAgent: String? = null,
    ): Video? {
        return runCatching {
            val root = httpClient.json.parseToJsonElement(rawJson) as? JsonObject ?: return null
            val playability = root["playabilityStatus"] as? JsonObject
            val status = (playability?.get("status") as? JsonPrimitive)?.contentOrNull
            if (status != null && !status.equals("OK", ignoreCase = true)) {
                return null
            }

            val streamingData = root["streamingData"] as? JsonObject ?: return null
            val details = root["videoDetails"] as? JsonObject
            val streamHeaders = userAgent?.takeIf { it.isNotBlank() }?.let { mapOf("User-Agent" to it) }.orEmpty()

            val title = (details?.get("title") as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                .ifBlank { "Video $videoId" }
            val author = (details?.get("author") as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val channelId = (details?.get("channelId") as? JsonPrimitive)?.contentOrNull.orEmpty()
            val lengthSeconds = (details?.get("lengthSeconds") as? JsonPrimitive)?.contentOrNull?.toLongOrNull() ?: 0L
            val viewCount = (details?.get("viewCount") as? JsonPrimitive)?.contentOrNull?.toLongOrNull()
            val isLive = (details?.get("isLiveContent") as? JsonPrimitive)?.booleanOrNull == true &&
                lengthSeconds == 0L
            val description = (details?.get("shortDescription") as? JsonPrimitive)?.contentOrNull

            val hlsUrl = (streamingData["hlsManifestUrl"] as? JsonPrimitive)?.contentOrNull
                ?.let { UrlValidator.normalizeHttpsUrl(it) }
            val dashUrl = (streamingData["dashManifestUrl"] as? JsonPrimitive)?.contentOrNull
                ?.let { UrlValidator.normalizeHttpsUrl(it) }

            val progressiveVariants = (streamingData["formats"] as? JsonArray).orEmpty()
                .mapNotNull { el -> mapFormatVariant(el as? JsonObject, videoOnly = false, streamHeaders = streamHeaders) }

            val adaptiveVideos = mutableListOf<StreamVariant>()
            val audioStreams = mutableListOf<AudioStream>()

            (streamingData["adaptiveFormats"] as? JsonArray).orEmpty().forEach { el ->
                val obj = el as? JsonObject ?: return@forEach
                val streamUrl = (obj["url"] as? JsonPrimitive)?.contentOrNull
                    ?.let { UrlValidator.normalizeHttpsUrl(it) } ?: return@forEach
                val rawMime = (obj["mimeType"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                val mimeOnly = rawMime.substringBefore(';').trim()
                val codec = rawMime.substringAfter("codecs=", "").trim('"', ' ')
                    .takeIf { it.isNotBlank() }
                val bitrate = (obj["bitrate"] as? JsonPrimitive)?.longOrNull ?: 0L

                if (mimeOnly.startsWith("audio/", ignoreCase = true)) {
                    audioStreams.add(
                        AudioStream(
                            url = streamUrl,
                            bitrate = bitrate,
                            mimeType = mimeOnly,
                            codec = codec,
                            qualityLabel = if (bitrate > 0) "${bitrate / 1000} kbps" else "Audio",
                            httpHeaders = streamHeaders,
                        ),
                    )
                } else if (mimeOnly.startsWith("video/", ignoreCase = true)) {
                    val height = (obj["height"] as? JsonPrimitive)?.intOrNull ?: 0
                    val width = (obj["width"] as? JsonPrimitive)?.intOrNull ?: 0
                    val fps = (obj["fps"] as? JsonPrimitive)?.intOrNull ?: 0
                    val qualityLabel = (obj["qualityLabel"] as? JsonPrimitive)?.contentOrNull
                        ?: if (height > 0) "${height}p" else "Adaptive"
                    adaptiveVideos.add(
                        StreamVariant(
                            url = streamUrl,
                            qualityLabel = qualityLabel,
                            height = height,
                            width = width,
                            fps = fps,
                            mimeType = mimeOnly,
                            codec = codec,
                            bitrate = bitrate,
                            videoOnly = true,
                            httpHeaders = streamHeaders,
                        ),
                    )
                }
            }

            val allVideos = (progressiveVariants + adaptiveVideos)
                .filterNot { it.mimeType.contains("3gpp", ignoreCase = true) }
                .ifEmpty { progressiveVariants + adaptiveVideos }
                .sortedWith(
                    compareByDescending<StreamVariant> { !it.videoOnly && it.height > 0 }
                        .thenByDescending { it.mimeType.contains("mp4", ignoreCase = true) }
                        .thenByDescending { it.height }
                        .thenByDescending { it.bitrate },
                )

            val captionsRoot = (root["captions"] as? JsonObject)
                ?.get("playerCaptionsTracklistRenderer") as? JsonObject
            val captionTracks = (captionsRoot?.get("captionTracks") as? JsonArray).orEmpty()
                .mapNotNull { el ->
                    val cap = el as? JsonObject ?: return@mapNotNull null
                    val capUrl = (cap["baseUrl"] as? JsonPrimitive)?.contentOrNull
                        ?.let { UrlValidator.normalizeHttpsUrl(it) } ?: return@mapNotNull null
                    val lang = (cap["languageCode"] as? JsonPrimitive)?.contentOrNull ?: "und"
                    val nameObj = cap["name"] as? JsonObject
                    val label = (nameObj?.get("simpleText") as? JsonPrimitive)?.contentOrNull ?: lang
                    CaptionTrack(
                        url = capUrl,
                        languageCode = lang,
                        label = label,
                        mimeType = "text/vtt",
                    )
                }

            val thumbHq = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
            val thumbMq = "https://i.ytimg.com/vi/$videoId/mqdefault.jpg"

            Video(
                id = videoId,
                title = title,
                description = description,
                thumbnailUrl = thumbHq,
                lowResThumbnailUrl = thumbMq,
                channelId = channelId,
                channelName = author,
                durationSeconds = if (isLive) 0L else lengthSeconds.coerceAtLeast(0L),
                viewCount = viewCount,
                viewsText = viewCount?.let(ResponseMappers::formatViewCount),
                isLive = isLive,
                isShort = !isLive && lengthSeconds in 1L..60L,
                hlsUrl = hlsUrl,
                dashUrl = dashUrl,
                videoStreams = allVideos,
                audioStreams = audioStreams.sortedByDescending { it.bitrate },
                captions = captionTracks,
                provider = ApiProviderType.INVIDIOUS,
                instanceBaseUrl = null,
                httpHeaders = streamHeaders,
            )
        }.getOrNull()
    }

    private fun mapFormatVariant(
        obj: JsonObject?,
        videoOnly: Boolean,
        streamHeaders: Map<String, String>,
    ): StreamVariant? {
        if (obj == null) return null
        val streamUrl = (obj["url"] as? JsonPrimitive)?.contentOrNull
            ?.let { UrlValidator.normalizeHttpsUrl(it) } ?: return null
        val rawMime = (obj["mimeType"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val mimeOnly = rawMime.substringBefore(';').trim().ifBlank { "video/mp4" }
        val codec = rawMime.substringAfter("codecs=", "").trim('"', ' ')
            .takeIf { it.isNotBlank() }
        val height = (obj["height"] as? JsonPrimitive)?.intOrNull ?: 0
        val width = (obj["width"] as? JsonPrimitive)?.intOrNull ?: 0
        val fps = (obj["fps"] as? JsonPrimitive)?.intOrNull ?: 0
        val bitrate = (obj["bitrate"] as? JsonPrimitive)?.longOrNull ?: 0L
        val qualityLabel = (obj["qualityLabel"] as? JsonPrimitive)?.contentOrNull
            ?: if (height > 0) "${height}p" else "Auto"
        return StreamVariant(
            url = streamUrl,
            qualityLabel = qualityLabel,
            height = height,
            width = width,
            fps = fps,
            mimeType = mimeOnly,
            codec = codec,
            bitrate = bitrate,
            videoOnly = videoOnly,
            httpHeaders = streamHeaders,
        )
    }

    companion object {
        val CANONICAL_YOUTUBE_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")
        private val VISITOR_DATA_REGEX = Regex(""""VISITOR_DATA":"([^"]+)"|"visitorData":"([^"]+)"""")
    }
}
