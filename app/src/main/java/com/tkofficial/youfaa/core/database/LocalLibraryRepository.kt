package com.tkofficial.youfaa.core.database

import com.tkofficial.youfaa.core.model.Channel
import com.tkofficial.youfaa.core.model.Video
import kotlinx.coroutines.flow.Flow

class LocalLibraryRepository(
    private val historyDao: WatchHistoryDao,
    private val progressDao: WatchProgressDao,
    private val watchLaterDao: WatchLaterDao,
    private val playlistDao: LocalPlaylistDao,
    private val subscriptionDao: LocalSubscriptionDao,
    private val searchHistoryDao: SearchHistoryDao,
) {
    val watchHistory: Flow<List<WatchHistoryEntity>> = historyDao.observeAll()
    val watchProgress: Flow<List<WatchProgressEntity>> = progressDao.observeAll()
    val watchLater: Flow<List<WatchLaterEntity>> = watchLaterDao.observeAll()
    val localPlaylists: Flow<List<LocalPlaylistEntity>> = playlistDao.observePlaylists()
    val localSubscriptions: Flow<List<LocalSubscriptionEntity>> = subscriptionDao.observeAll()
    val searchHistory: Flow<List<SearchHistoryEntity>> = searchHistoryDao.observeRecent()

    fun observeIsWatchLater(videoId: String): Flow<Boolean> = watchLaterDao.observeIsSaved(videoId)
    fun observeIsSubscribed(channelId: String): Flow<Boolean> = subscriptionDao.observeIsSubscribed(channelId)
    fun observePlaylist(playlistId: Long): Flow<LocalPlaylistEntity?> = playlistDao.observePlaylist(playlistId)
    fun observePlaylistItems(playlistId: Long): Flow<List<LocalPlaylistItemEntity>> = playlistDao.observeItems(playlistId)

    suspend fun recordWatchHistory(video: Video) {
        historyDao.upsert(
            WatchHistoryEntity(
                videoId = video.id,
                title = video.title,
                channelId = video.channelId,
                channelName = video.channelName,
                thumbnailUrl = video.thumbnailUrl,
                durationSeconds = video.durationSeconds,
            ),
        )
    }

    suspend fun removeWatchHistory(videoId: String) = historyDao.deleteByVideoId(videoId)

    suspend fun clearWatchHistory() {
        historyDao.clearAll()
        progressDao.clearAll()
    }

    suspend fun getWatchProgress(videoId: String): WatchProgressEntity? = progressDao.getForVideo(videoId)

    suspend fun saveWatchProgress(videoId: String, positionMs: Long, durationMs: Long) {
        if (positionMs < 1500L) return
        val completed = durationMs > 0L && positionMs >= (durationMs * 0.96).toLong()
        if (completed) {
            progressDao.deleteForVideo(videoId)
        } else {
            progressDao.upsert(
                WatchProgressEntity(
                    videoId = videoId,
                    positionMs = positionMs,
                    durationMs = durationMs,
                ),
            )
        }
    }

    suspend fun toggleWatchLater(video: Video, currentlySaved: Boolean) {
        if (currentlySaved) {
            watchLaterDao.deleteByVideoId(video.id)
        } else {
            watchLaterDao.upsert(
                WatchLaterEntity(
                    videoId = video.id,
                    title = video.title,
                    channelId = video.channelId,
                    channelName = video.channelName,
                    thumbnailUrl = video.thumbnailUrl,
                    durationSeconds = video.durationSeconds,
                ),
            )
        }
    }

    suspend fun removeWatchLater(videoId: String) = watchLaterDao.deleteByVideoId(videoId)
    suspend fun clearWatchLater() = watchLaterDao.clearAll()

    suspend fun createPlaylist(name: String): Long {
        val clean = name.trim()
        require(clean.isNotBlank()) { "Playlist name cannot be blank" }
        return playlistDao.insertPlaylist(LocalPlaylistEntity(name = clean))
    }

    suspend fun renamePlaylist(playlistId: Long, newName: String) {
        val clean = newName.trim()
        if (clean.isNotBlank()) {
            playlistDao.renamePlaylist(playlistId, clean, System.currentTimeMillis())
        }
    }

    suspend fun deletePlaylist(playlistId: Long) = playlistDao.deletePlaylist(playlistId)

    suspend fun addVideoToPlaylist(playlistId: Long, video: Video) {
        val order = playlistDao.nextSortOrder(playlistId)
        playlistDao.upsertItem(
            LocalPlaylistItemEntity(
                playlistId = playlistId,
                videoId = video.id,
                title = video.title,
                channelId = video.channelId,
                channelName = video.channelName,
                thumbnailUrl = video.thumbnailUrl,
                durationSeconds = video.durationSeconds,
                sortOrder = order,
            ),
        )
    }

    suspend fun movePlaylistItemUp(items: List<LocalPlaylistItemEntity>, index: Int) {
        if (index <= 0 || index >= items.size) return
        val current = items[index]
        val previous = items[index - 1]
        playlistDao.swapItemOrder(current.id, current.sortOrder, previous.id, previous.sortOrder)
    }

    suspend fun movePlaylistItemDown(items: List<LocalPlaylistItemEntity>, index: Int) {
        if (index < 0 || index >= items.lastIndex) return
        val current = items[index]
        val next = items[index + 1]
        playlistDao.swapItemOrder(current.id, current.sortOrder, next.id, next.sortOrder)
    }

    suspend fun removePlaylistItem(itemId: Long) = playlistDao.deleteItem(itemId)

    suspend fun toggleSubscription(channel: Channel, currentlySubscribed: Boolean) {
        if (currentlySubscribed) {
            subscriptionDao.delete(channel.id)
        } else {
            subscriptionDao.upsert(
                LocalSubscriptionEntity(
                    channelId = channel.id,
                    channelName = channel.name,
                    avatarUrl = channel.avatarUrl,
                ),
            )
        }
    }

    suspend fun removeSubscription(channelId: String) = subscriptionDao.delete(channelId)
    suspend fun clearSubscriptions() = subscriptionDao.clearAll()

    suspend fun recordSearchQuery(query: String) {
        val clean = query.trim()
        if (clean.isNotBlank()) {
            searchHistoryDao.upsert(SearchHistoryEntity(query = clean))
        }
    }

    suspend fun removeSearchQuery(query: String) = searchHistoryDao.delete(query)
    suspend fun clearSearchHistory() = searchHistoryDao.clearAll()
}
