package com.tkofficial.youfaa.core.download

import com.tkofficial.youfaa.core.model.DownloadEligibility
import com.tkofficial.youfaa.core.model.DownloadOption
import com.tkofficial.youfaa.core.model.DownloadUnavailableReason
import com.tkofficial.youfaa.core.model.Video
import com.tkofficial.youfaa.core.network.UrlValidator

class DownloadEligibilityChecker(
    private val urlNormalizer: (String?) -> String? = UrlValidator::normalizeHttpsUrl,
) {
    fun evaluate(video: Video): DownloadEligibility {
        if (video.isLive) {
            return DownloadEligibility.Unavailable(DownloadUnavailableReason.LIVE_STREAM)
        }

        val options = mutableListOf<DownloadOption>()
        var sawInvalidUrl = false

        val muxedStreams = video.videoStreams
            .filter { !it.videoOnly }
            .sortedByDescending { it.height }

        muxedStreams.forEachIndexed { index, variant ->
            val validatedUrl = urlNormalizer(variant.url)
            if (validatedUrl == null) {
                sawInvalidUrl = true
            } else if (!isAdaptiveManifestUrl(validatedUrl)) {
                val ext = extensionForMime(variant.mimeType, defaultExt = "mp4")
                val mime = cleanMimeType(variant.mimeType, defaultMime = "video/mp4")
                val quality = variant.qualityLabel.ifBlank {
                    if (variant.height > 0) "${variant.height}p" else "Video ${index + 1}"
                }
                val fpsSuffix = if (variant.fps > 30) " ${variant.fps}fps" else ""
                options += DownloadOption(
                    id = "vid_${quality.lowercase().replace(Regex("[^a-z0-9]"), "")}_$index",
                    label = "$quality$fpsSuffix (${ext.uppercase()})",
                    streamUrl = validatedUrl,
                    mimeType = mime,
                    fileExtension = ext,
                    isAudioOnly = false,
                    qualityLabel = quality,
                    bitrateBps = variant.bitrate,
                    httpHeaders = variant.httpHeaders.ifEmpty { video.httpHeaders },
                )
            }
        }

        val audioStreams = video.audioStreams
            .sortedByDescending { it.bitrate }

        val seenAudioKeys = mutableSetOf<String>()
        audioStreams.forEachIndexed { index, audio ->
            if (seenAudioKeys.size >= 3) return@forEachIndexed
            val validatedUrl = urlNormalizer(audio.url)
            if (validatedUrl == null) {
                sawInvalidUrl = true
            } else if (!isAdaptiveManifestUrl(validatedUrl)) {
                val ext = extensionForMime(audio.mimeType, defaultExt = "m4a")
                val mime = cleanMimeType(audio.mimeType, defaultMime = "audio/mp4")
                val kbps = (audio.bitrate / 1000).takeIf { it > 0 }
                val dedupKey = "${kbps ?: index}_$ext"
                if (!seenAudioKeys.add(dedupKey)) return@forEachIndexed
                val label = when {
                    audio.qualityLabel.isNotBlank() -> "Audio · ${audio.qualityLabel} (${ext.uppercase()})"
                    kbps != null -> "Audio · ${kbps}kbps (${ext.uppercase()})"
                    else -> "Audio (${ext.uppercase()})"
                }
                options += DownloadOption(
                    id = if (index == 0) "aud_${audio.bitrate}" else "aud_${audio.bitrate}_$index",
                    label = label,
                    streamUrl = validatedUrl,
                    mimeType = mime,
                    fileExtension = ext,
                    isAudioOnly = true,
                    qualityLabel = audio.qualityLabel.ifBlank { kbps?.let { "${it}kbps" } ?: "Audio" },
                    bitrateBps = audio.bitrate,
                    httpHeaders = audio.httpHeaders.ifEmpty { video.httpHeaders },
                )
            }
        }

        if (options.isNotEmpty()) {
            return DownloadEligibility.Eligible(options)
        }

        if (sawInvalidUrl) {
            return DownloadEligibility.Unavailable(DownloadUnavailableReason.INVALID_URL)
        }

        if (!video.hlsUrl.isNullOrBlank() || !video.dashUrl.isNullOrBlank()) {
            return DownloadEligibility.Unavailable(DownloadUnavailableReason.HLS_OR_DASH_ONLY)
        }

        return DownloadEligibility.Unavailable(DownloadUnavailableReason.NO_DIRECT_STREAM)
    }

    private fun isAdaptiveManifestUrl(url: String): Boolean {
        val lower = url.lowercase().substringBefore('?')
        return lower.endsWith(".m3u8") || lower.endsWith(".mpd")
    }

    private fun cleanMimeType(rawMime: String, defaultMime: String): String {
        val base = rawMime.substringBefore(';').trim().lowercase()
        return if (base.startsWith("video/") || base.startsWith("audio/")) base else defaultMime
    }

    private fun extensionForMime(rawMime: String, defaultExt: String): String {
        val base = rawMime.substringBefore(';').trim().lowercase()
        return when {
            base.contains("webm") -> "webm"
            base.contains("mp4") || base.contains("m4a") -> if (base.startsWith("audio/")) "m4a" else "mp4"
            base.contains("ogg") || base.contains("opus") -> "ogg"
            base.contains("mpeg") || base.contains("mp3") -> "mp3"
            base.contains("3gp") -> "3gp"
            else -> defaultExt
        }
    }
}
