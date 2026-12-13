package com.tkofficial.youfaa.core.network

import java.net.URI
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

object UrlValidator {

    const val YOUTUBE_VIDEO_BASE = "https://www.youtube.com/watch?v="
    const val YOUTUBE_CHANNEL_BASE = "https://youtube.com/channel/"
    const val YOUTUBE_PLAYLIST_BASE = "https://www.youtube.com/playlist?list="

    private val SAFE_ID_REGEX = Regex("^[A-Za-z0-9_-]{3,128}$")

    fun normalizeHttpsBaseUrl(rawUrl: String?): String? {
        if (rawUrl.isNullOrBlank()) return null
        val trimmed = rawUrl.trim()
        val parsed = trimmed.toHttpUrlOrNull() ?: return null
        if (!parsed.isHttps) return null
        val host = parsed.host
        if (host.isBlank() || host.equals("localhost", ignoreCase = true)) return null
        val portPart = if (parsed.port != 443) ":${parsed.port}" else ""
        val pathSegments = parsed.encodedPathSegments.filter { it.isNotEmpty() }
        val basePath = if (pathSegments.isEmpty()) "" else "/" + pathSegments.joinToString("/")
        return "https://$host$portPart$basePath"
    }

    fun normalizeHttpsUrl(rawUrl: String?): String? {
        if (rawUrl.isNullOrBlank()) return null
        val trimmed = rawUrl.trim()
        val parsed = trimmed.toHttpUrlOrNull() ?: return null
        if (!parsed.isHttps) return null
        val host = parsed.host
        if (host.isBlank() || host.equals("localhost", ignoreCase = true) || host == "127.0.0.1") {
            return null
        }
        return parsed.toString()
    }

    fun buildEndpointUrl(
        baseUrl: String,
        pathSegments: List<String>,
        queryParams: Map<String, String?> = emptyMap(),
    ): HttpUrl? {
        val normalized = normalizeHttpsBaseUrl(baseUrl) ?: return null
        val baseHttpUrl = normalized.toHttpUrlOrNull() ?: return null
        val builder = baseHttpUrl.newBuilder()
        pathSegments.filter { it.isNotBlank() }.forEach { segment ->
            builder.addPathSegment(segment.trim('/'))
        }
        queryParams.forEach { (key, value) ->
            if (!value.isNullOrBlank()) {
                builder.addQueryParameter(key, value)
            }
        }
        return builder.build()
    }

    fun resolveRelativeOrHttpsUrl(rawUrl: String?, instanceBaseUrl: String?): String? {
        if (rawUrl.isNullOrBlank()) return null
        val trimmed = rawUrl.trim()
        if (trimmed.startsWith("https://", ignoreCase = true)) {
            return trimmed.takeIf { it.toHttpUrlOrNull() != null }
        }
        if (trimmed.startsWith("http://", ignoreCase = true)) {
            val upgraded = "https://" + trimmed.removePrefix("http://")
            return upgraded.takeIf { it.toHttpUrlOrNull() != null }
        }
        if (trimmed.startsWith("//")) {
            val withScheme = "https:$trimmed"
            return withScheme.takeIf { it.toHttpUrlOrNull() != null }
        }
        val base = normalizeHttpsBaseUrl(instanceBaseUrl)?.toHttpUrlOrNull() ?: return null
        return base.resolve(trimmed)?.takeIf { it.isHttps }?.toString()
    }

    fun validateId(rawId: String?): String? {
        if (rawId.isNullOrBlank()) return null
        val clean = rawId.trim()
        return clean.takeIf { SAFE_ID_REGEX.matches(it) }
    }

    fun extractVideoId(rawUrlOrId: String?): String? {
        if (rawUrlOrId.isNullOrBlank()) return null
        val trimmed = rawUrlOrId.trim()
        validateId(trimmed)?.let { return it }

        val uri = runCatching { URI(if (trimmed.startsWith("/")) "https://placeholder.local$trimmed" else trimmed) }
            .getOrNull() ?: return null
        val query = uri.rawQuery.orEmpty()
        query.split("&").forEach { pair ->
            val parts = pair.split("=", limit = 2)
            if (parts.size == 2 && parts[0] == "v") {
                return validateId(parts[1])
            }
        }
        val path = uri.path.orEmpty().trim('/')
        val segments = path.split('/').filter { it.isNotBlank() }
        if (segments.size >= 2 && (segments[0] == "shorts" || segments[0] == "embed" || segments[0] == "live")) {
            return validateId(segments[1])
        }
        if (segments.size == 1 && uri.host?.contains("youtu.be", ignoreCase = true) == true) {
            return validateId(segments[0])
        }
        return null
    }

    fun extractChannelId(rawUrlOrId: String?): String? {
        if (rawUrlOrId.isNullOrBlank()) return null
        val trimmed = rawUrlOrId.trim()
        validateId(trimmed)?.let { return it }
        val cleanPath = trimmed.substringBefore('?').trim('/')
        val segments = cleanPath.split('/').filter { it.isNotBlank() }
        val idx = segments.indexOf("channel")
        if (idx >= 0 && idx + 1 < segments.size) {
            return validateId(segments[idx + 1])
        }
        return segments.lastOrNull()?.let(::validateId)
    }

    fun extractPlaylistId(rawUrlOrId: String?): String? {
        if (rawUrlOrId.isNullOrBlank()) return null
        val trimmed = rawUrlOrId.trim()
        validateId(trimmed)?.let { return it }
        val uri = runCatching { URI(if (trimmed.startsWith("/")) "https://placeholder.local$trimmed" else trimmed) }
            .getOrNull() ?: return null
        uri.rawQuery.orEmpty().split("&").forEach { pair ->
            val parts = pair.split("=", limit = 2)
            if (parts.size == 2 && parts[0] == "list") {
                return validateId(parts[1])
            }
        }
        val segments = uri.path.orEmpty().trim('/').split('/').filter { it.isNotBlank() }
        val idx = segments.indexOf("playlist")
        if (idx >= 0 && idx + 1 < segments.size) {
            return validateId(segments[idx + 1])
        }
        return null
    }

    fun buildVideoShareUrl(videoId: String): String? {
        val valid = validateId(videoId) ?: return null
        return "$YOUTUBE_VIDEO_BASE$valid"
    }

    fun buildChannelShareUrl(channelId: String): String? {
        val valid = validateId(channelId) ?: return null
        return "$YOUTUBE_CHANNEL_BASE$valid"
    }

    fun buildPlaylistShareUrl(playlistId: String): String? {
        val valid = validateId(playlistId) ?: return null
        return "$YOUTUBE_PLAYLIST_BASE$valid"
    }

    fun isSafeExternalHttpsUrl(rawUrl: String?): Boolean {
        val parsed = rawUrl?.trim()?.toHttpUrlOrNull() ?: return false
        return parsed.isHttps && parsed.host.isNotBlank()
    }
}
