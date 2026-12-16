package com.tkofficial.youfaa.core.model

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED,
}

enum class DownloadUnavailableReason {
    LIVE_STREAM,
    HLS_OR_DASH_ONLY,
    NO_DIRECT_STREAM,
    INVALID_URL,
}

data class DownloadOption(
    val id: String,
    val label: String,
    val streamUrl: String,
    val mimeType: String,
    val fileExtension: String,
    val isAudioOnly: Boolean,
    val qualityLabel: String,
    val bitrateBps: Long = 0L,
    val httpHeaders: Map<String, String> = emptyMap(),
)

sealed class DownloadEligibility {
    data class Eligible(val options: List<DownloadOption>) : DownloadEligibility()
    data class Unavailable(val reason: DownloadUnavailableReason) : DownloadEligibility()
}
