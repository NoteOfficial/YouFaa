package com.tkofficial.youfaa.core.network.dto

import kotlinx.serialization.Serializable

@Serializable
data class InvidiousStatsDto(
    val version: String? = null,
    val software: InvidiousSoftwareDto? = null,
    val openRegistrations: Boolean? = null,
    val playback: InvidiousPlaybackStatsDto? = null,
)

@Serializable
data class InvidiousSoftwareDto(
    val name: String? = null,
    val version: String? = null,
    val branch: String? = null,
)

@Serializable
data class InvidiousPlaybackStatsDto(
    val totalRequests: Long? = null,
    val successfulRequests: Long? = null,
)

@Serializable
data class InvidiousThumbnailDto(
    val quality: String? = null,
    val url: String? = null,
    val width: Int? = null,
    val height: Int? = null,
)

@Serializable
data class InvidiousAuthorThumbnailDto(
    val url: String? = null,
    val width: Int? = null,
    val height: Int? = null,
)

@Serializable
data class InvidiousVideoItemDto(
    val type: String? = null,
    val title: String? = null,
    val name: String? = null,
    val videoId: String? = null,
    val author: String? = null,
    val authorId: String? = null,
    val authorUrl: String? = null,
    val authorVerified: Boolean? = null,
    val authorThumbnails: List<InvidiousAuthorThumbnailDto>? = null,
    val videoThumbnails: List<InvidiousThumbnailDto>? = null,
    val description: String? = null,
    val viewCount: Long? = null,
    val viewCountText: String? = null,
    val published: Long? = null,
    val publishedText: String? = null,
    val lengthSeconds: Long? = null,
    val liveNow: Boolean? = null,
    val isUpcoming: Boolean? = null,
    val isShort: Boolean? = null,
    val subCount: Long? = null,
    val videoCount: Int? = null,
    val playlistId: String? = null,
    val playlistThumbnail: String? = null,
)

@Serializable
data class InvidiousVideoDetailDto(
    val type: String? = null,
    val title: String? = null,
    val videoId: String? = null,
    val videoThumbnails: List<InvidiousThumbnailDto>? = null,
    val description: String? = null,
    val published: Long? = null,
    val publishedText: String? = null,
    val viewCount: Long? = null,
    val likeCount: Long? = null,
    val genre: String? = null,
    val author: String? = null,
    val authorId: String? = null,
    val authorUrl: String? = null,
    val authorThumbnails: List<InvidiousAuthorThumbnailDto>? = null,
    val authorVerified: Boolean? = null,
    val subCountText: String? = null,
    val lengthSeconds: Long? = null,
    val liveNow: Boolean? = null,
    val isFamilyFriendly: Boolean? = null,
    val hlsUrl: String? = null,
    val dashUrl: String? = null,
    val adaptiveFormats: List<InvidiousAdaptiveFormatDto>? = null,
    val formatStreams: List<InvidiousFormatStreamDto>? = null,
    val captions: List<InvidiousCaptionDto>? = null,
    val recommendedVideos: List<InvidiousVideoItemDto>? = null,
    val error: String? = null,
)

@Serializable
data class InvidiousFormatStreamDto(
    val url: String? = null,
    val itag: String? = null,
    val type: String? = null,
    val quality: String? = null,
    val qualityLabel: String? = null,
    val container: String? = null,
    val resolution: String? = null,
    val size: String? = null,
)

@Serializable
data class InvidiousAdaptiveFormatDto(
    val url: String? = null,
    val itag: String? = null,
    val type: String? = null,
    val bitrate: String? = null,
    val container: String? = null,
    val encoding: String? = null,
    val qualityLabel: String? = null,
    val resolution: String? = null,
    val fps: Int? = null,
    val audioQuality: String? = null,
)

@Serializable
data class InvidiousCaptionDto(
    val label: String? = null,
    val languageCode: String? = null,
    val url: String? = null,
)

@Serializable
data class InvidiousCaptionsResponseDto(
    val captions: List<InvidiousCaptionDto>? = null,
)

@Serializable
data class InvidiousCommentsResponseDto(
    val commentCount: Long? = null,
    val videoId: String? = null,
    val comments: List<InvidiousCommentDto>? = null,
    val continuation: String? = null,
)

@Serializable
data class InvidiousCommentDto(
    val author: String? = null,
    val authorThumbnails: List<InvidiousAuthorThumbnailDto>? = null,
    val authorId: String? = null,
    val authorUrl: String? = null,
    val isEdited: Boolean? = null,
    val content: String? = null,
    val published: Long? = null,
    val publishedText: String? = null,
    val likeCount: Long? = null,
    val commentId: String? = null,
    val authorIsChannelOwner: Boolean? = null,
    val verified: Boolean? = null,
    val replies: InvidiousCommentRepliesDto? = null,
)

@Serializable
data class InvidiousCommentRepliesDto(
    val replyCount: Int? = null,
    val continuation: String? = null,
)

@Serializable
data class InvidiousSuggestionsDto(
    val query: String? = null,
    val suggestions: List<String>? = null,
)

@Serializable
data class InvidiousChannelDto(
    val author: String? = null,
    val authorId: String? = null,
    val authorUrl: String? = null,
    val authorBanners: List<InvidiousAuthorThumbnailDto>? = null,
    val authorThumbnails: List<InvidiousAuthorThumbnailDto>? = null,
    val subCount: Long? = null,
    val totalViews: Long? = null,
    val description: String? = null,
    val authorVerified: Boolean? = null,
    val latestVideos: List<InvidiousVideoItemDto>? = null,
    val tabs: List<String>? = null,
)

@Serializable
data class InvidiousChannelVideosPageDto(
    val videos: List<InvidiousVideoItemDto>? = null,
    val continuation: String? = null,
)

@Serializable
data class InvidiousChannelPlaylistsDto(
    val playlists: List<InvidiousVideoItemDto>? = null,
    val continuation: String? = null,
)

@Serializable
data class InvidiousPlaylistDto(
    val type: String? = null,
    val title: String? = null,
    val playlistId: String? = null,
    val playlistThumbnail: String? = null,
    val author: String? = null,
    val authorId: String? = null,
    val description: String? = null,
    val videoCount: Int? = null,
    val videos: List<InvidiousVideoItemDto>? = null,
    val continuation: String? = null,
)

@Serializable
data class InvidiousMixDto(
    val title: String? = null,
    val mixId: String? = null,
    val videos: List<InvidiousVideoItemDto>? = null,
)

@Serializable
data class InvidiousCommunityResponseDto(
    val authorId: String? = null,
    val comments: List<InvidiousCommunityPostDto>? = null,
    val continuation: String? = null,
)

@Serializable
data class InvidiousCommunityPostDto(
    val author: String? = null,
    val authorThumbnails: List<InvidiousAuthorThumbnailDto>? = null,
    val commentId: String? = null,
    val content: String? = null,
    val publishedText: String? = null,
    val likeCount: Long? = null,
)

@Serializable
data class InvidiousResolveUrlDto(
    val ucid: String? = null,
    val urlType: String? = null,
    val videoId: String? = null,
    val playlistId: String? = null,
    val pageUrl: String? = null,
)

@Serializable
data class InvidiousHashtagResponseDto(
    val results: List<InvidiousVideoItemDto>? = null,
    val videos: List<InvidiousVideoItemDto>? = null,
)
