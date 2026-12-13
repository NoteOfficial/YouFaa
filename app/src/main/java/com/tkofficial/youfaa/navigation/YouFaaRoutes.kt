package com.tkofficial.youfaa.navigation

import kotlinx.serialization.Serializable

sealed interface YouFaaRoute {
    @Serializable
    data object Home : YouFaaRoute

    @Serializable
    data object Shorts : YouFaaRoute

    @Serializable
    data class Explore(val category: String? = null) : YouFaaRoute

    @Serializable
    data object Library : YouFaaRoute

    @Serializable
    data object You : YouFaaRoute

    @Serializable
    data object Search : YouFaaRoute

    @Serializable
    data object Settings : YouFaaRoute

    @Serializable
    data object ApiSettings : YouFaaRoute

    @Serializable
    data class Channel(val channelId: String) : YouFaaRoute

    @Serializable
    data class PublicPlaylist(val playlistId: String) : YouFaaRoute

    @Serializable
    data class LocalPlaylist(val playlistId: Long) : YouFaaRoute
}
