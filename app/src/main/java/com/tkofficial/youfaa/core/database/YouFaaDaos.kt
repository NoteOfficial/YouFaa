package com.tkofficial.youfaa.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface WatchHistoryDao {
    @Query("SELECT * FROM watch_history ORDER BY watchedAtMs DESC LIMIT 200")
    fun observeAll(): Flow<List<WatchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: WatchHistoryEntity)

    @Query("DELETE FROM watch_history WHERE videoId = :videoId")
    suspend fun deleteByVideoId(videoId: String)

    @Query("DELETE FROM watch_history")
    suspend fun clearAll()
}

@Dao
interface WatchProgressDao {
    @Query("SELECT * FROM watch_progress WHERE videoId = :videoId LIMIT 1")
    suspend fun getForVideo(videoId: String): WatchProgressEntity?

    @Query("SELECT * FROM watch_progress ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<WatchProgressEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(progress: WatchProgressEntity)

    @Query("DELETE FROM watch_progress WHERE videoId = :videoId")
    suspend fun deleteForVideo(videoId: String)

    @Query("DELETE FROM watch_progress")
    suspend fun clearAll()
}

@Dao
interface WatchLaterDao {
    @Query("SELECT * FROM watch_later ORDER BY addedAtMs DESC")
    fun observeAll(): Flow<List<WatchLaterEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM watch_later WHERE videoId = :videoId)")
    fun observeIsSaved(videoId: String): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: WatchLaterEntity)

    @Query("DELETE FROM watch_later WHERE videoId = :videoId")
    suspend fun deleteByVideoId(videoId: String)

    @Query("DELETE FROM watch_later")
    suspend fun clearAll()
}

@Dao
interface LocalPlaylistDao {
    @Query("SELECT * FROM local_playlists ORDER BY updatedAtMs DESC")
    fun observePlaylists(): Flow<List<LocalPlaylistEntity>>

    @Query("SELECT * FROM local_playlists WHERE id = :playlistId LIMIT 1")
    fun observePlaylist(playlistId: Long): Flow<LocalPlaylistEntity?>

    @Insert
    suspend fun insertPlaylist(playlist: LocalPlaylistEntity): Long

    @Query("UPDATE local_playlists SET name = :name, updatedAtMs = :updatedAtMs WHERE id = :playlistId")
    suspend fun renamePlaylist(playlistId: Long, name: String, updatedAtMs: Long)

    @Query("DELETE FROM local_playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Query("SELECT * FROM local_playlist_items WHERE playlistId = :playlistId ORDER BY sortOrder ASC, addedAtMs ASC")
    fun observeItems(playlistId: Long): Flow<List<LocalPlaylistItemEntity>>

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM local_playlist_items WHERE playlistId = :playlistId")
    suspend fun nextSortOrder(playlistId: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItem(item: LocalPlaylistItemEntity)

    @Query("UPDATE local_playlist_items SET sortOrder = :sortOrder WHERE id = :itemId")
    suspend fun updateSortOrder(itemId: Long, sortOrder: Int)

    @Query("DELETE FROM local_playlist_items WHERE id = :itemId")
    suspend fun deleteItem(itemId: Long)

    @Transaction
    suspend fun swapItemOrder(firstId: Long, firstOrder: Int, secondId: Long, secondOrder: Int) {
        updateSortOrder(firstId, secondOrder)
        updateSortOrder(secondId, firstOrder)
    }
}

@Dao
interface LocalSubscriptionDao {
    @Query("SELECT * FROM local_subscriptions ORDER BY subscribedAtMs DESC")
    fun observeAll(): Flow<List<LocalSubscriptionEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM local_subscriptions WHERE channelId = :channelId)")
    fun observeIsSubscribed(channelId: String): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(subscription: LocalSubscriptionEntity)

    @Query("DELETE FROM local_subscriptions WHERE channelId = :channelId")
    suspend fun delete(channelId: String)

    @Query("DELETE FROM local_subscriptions")
    suspend fun clearAll()
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history ORDER BY searchedAtMs DESC LIMIT 30")
    fun observeRecent(): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE `query` = :query")
    suspend fun delete(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clearAll()
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE videoId = :videoId ORDER BY createdAtMs DESC")
    fun observeForVideo(videoId: String): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE downloadId = :downloadId LIMIT 1")
    suspend fun getById(downloadId: String): DownloadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DownloadEntity)

    @Query(
        "UPDATE downloads SET status = :status, bytesDownloaded = :bytesDownloaded, totalBytes = :totalBytes, " +
            "savedUriString = :savedUriString, errorMessage = :errorMessage, updatedAtMs = :updatedAtMs " +
            "WHERE downloadId = :downloadId",
    )
    suspend fun updateState(
        downloadId: String,
        status: String,
        bytesDownloaded: Long,
        totalBytes: Long,
        savedUriString: String?,
        errorMessage: String?,
        updatedAtMs: Long,
    )

    @Query("DELETE FROM downloads WHERE downloadId = :downloadId")
    suspend fun deleteById(downloadId: String)
}
