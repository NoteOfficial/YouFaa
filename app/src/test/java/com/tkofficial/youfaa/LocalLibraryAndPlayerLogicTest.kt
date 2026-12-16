package com.tkofficial.youfaa

import com.tkofficial.youfaa.core.database.LocalLibraryRepository
import com.tkofficial.youfaa.core.database.LocalPlaylistDao
import com.tkofficial.youfaa.core.database.LocalPlaylistEntity
import com.tkofficial.youfaa.core.database.LocalPlaylistItemEntity
import com.tkofficial.youfaa.core.database.LocalSubscriptionDao
import com.tkofficial.youfaa.core.database.LocalSubscriptionEntity
import com.tkofficial.youfaa.core.database.SearchHistoryDao
import com.tkofficial.youfaa.core.database.SearchHistoryEntity
import com.tkofficial.youfaa.core.database.WatchHistoryDao
import com.tkofficial.youfaa.core.database.WatchHistoryEntity
import com.tkofficial.youfaa.core.database.WatchLaterDao
import com.tkofficial.youfaa.core.database.WatchLaterEntity
import com.tkofficial.youfaa.core.database.WatchProgressDao
import com.tkofficial.youfaa.core.database.WatchProgressEntity
import com.tkofficial.youfaa.core.model.Channel
import com.tkofficial.youfaa.core.model.PreferredVideoQuality
import com.tkofficial.youfaa.core.model.StreamVariant
import com.tkofficial.youfaa.core.model.UserPreferences
import com.tkofficial.youfaa.core.model.Video
import com.tkofficial.youfaa.player.YouFaaPlayerController
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalLibraryAndPlayerLogicTest {

    @Test
    fun `local library repository handles history progress watch later playlists and subscriptions`() = runBlocking {
        val repo = createFakeLocalLibraryRepo()
        val videoA = Video(id = "vidA123", title = "Video A", channelId = "ch1", channelName = "Chan 1", durationSeconds = 100)
        val videoB = Video(id = "vidB123", title = "Video B", channelId = "ch1", channelName = "Chan 1", durationSeconds = 200)

        repo.recordWatchHistory(videoA)
        assertEquals(1, repo.watchHistory.first().size)

        // Progress below threshold persists; >=96% marks completed and removes progress
        repo.saveWatchProgress(videoA.id, positionMs = 45_000L, durationMs = 100_000L)
        assertEquals(45_000L, repo.getWatchProgress(videoA.id)?.positionMs)
        repo.saveWatchProgress(videoA.id, positionMs = 97_000L, durationMs = 100_000L)
        assertNull(repo.getWatchProgress(videoA.id))

        repo.toggleWatchLater(videoA, currentlySaved = false)
        assertTrue(repo.observeIsWatchLater(videoA.id).first())
        repo.toggleWatchLater(videoA, currentlySaved = true)
        assertFalse(repo.observeIsWatchLater(videoA.id).first())

        val playlistId = repo.createPlaylist("Favorites")
        repo.addVideoToPlaylist(playlistId, videoA)
        repo.addVideoToPlaylist(playlistId, videoB)
        val initialItems = repo.observePlaylistItems(playlistId).first()
        assertEquals(listOf("vidA123", "vidB123"), initialItems.map { it.videoId })

        repo.movePlaylistItemUp(initialItems, 1)
        val reordered = repo.observePlaylistItems(playlistId).first()
        assertEquals(listOf("vidB123", "vidA123"), reordered.map { it.videoId })

        val channel = Channel(id = "ch1", name = "Chan 1")
        repo.toggleSubscription(channel, currentlySubscribed = false)
        assertTrue(repo.observeIsSubscribed("ch1").first())

        repo.clearWatchHistory()
        assertTrue(repo.watchHistory.first().isEmpty())
    }

    @Test
    fun `selectInitialQuality honors PreferredVideoQuality and caps at 480p when DataSaver enabled`() {
        val sampleVideo = Video(
            id = "qualTest1",
            title = "Quality Selection Test",
            videoStreams = listOf(
                StreamVariant("https://cdn.example.com/360.mp4", "360p", 360, videoOnly = false),
                StreamVariant("https://cdn.example.com/480.mp4", "480p", 480, videoOnly = false),
                StreamVariant("https://cdn.example.com/720.mp4", "720p", 720, videoOnly = false),
                StreamVariant("https://cdn.example.com/1080.mp4", "1080p", 1080, videoOnly = true),
            ),
        )

        val autoPick = YouFaaPlayerController.selectInitialQuality(
            sampleVideo,
            UserPreferences(preferredQuality = PreferredVideoQuality.AUTO, dataSaver = false),
        )
        assertEquals(720, autoPick?.height)

        val pick1080 = YouFaaPlayerController.selectInitialQuality(
            sampleVideo,
            UserPreferences(preferredQuality = PreferredVideoQuality.P1080, dataSaver = false),
        )
        assertEquals(1080, pick1080?.height)

        val pick360 = YouFaaPlayerController.selectInitialQuality(
            sampleVideo,
            UserPreferences(preferredQuality = PreferredVideoQuality.P360, dataSaver = false),
        )
        assertEquals(360, pick360?.height)

        val dataSaverOverride = YouFaaPlayerController.selectInitialQuality(
            sampleVideo,
            UserPreferences(preferredQuality = PreferredVideoQuality.P1080, dataSaver = true),
        )
        assertEquals(480, dataSaverOverride?.height)
    }

    @Test
    fun `selectInitialQuality prefers muxed and non-AV1 MP4 at equal resolution`() {
        val sampleVideo = Video(
            id = "codecPref1",
            title = "Codec Tie-Break Test",
            videoStreams = listOf(
                StreamVariant(
                    url = "https://cdn.example.com/720_av1.mp4",
                    qualityLabel = "720p",
                    height = 720,
                    mimeType = "video/mp4",
                    codec = "av01.0.05M.08",
                    bitrate = 2_000_000L,
                    videoOnly = true,
                ),
                StreamVariant(
                    url = "https://cdn.example.com/720_h264_muxed.mp4",
                    qualityLabel = "720p",
                    height = 720,
                    mimeType = "video/mp4",
                    codec = "avc1.64001F",
                    bitrate = 1_200_000L,
                    videoOnly = false,
                ),
            ),
        )

        val picked = YouFaaPlayerController.selectInitialQuality(
            sampleVideo,
            UserPreferences(preferredQuality = PreferredVideoQuality.P720, dataSaver = false),
        )
        assertEquals("https://cdn.example.com/720_h264_muxed.mp4", picked?.url)

        val autoPreferMuxed = YouFaaPlayerController.selectInitialQuality(
            sampleVideo.copy(
                videoStreams = sampleVideo.videoStreams + StreamVariant(
                    url = "https://cdn.example.com/1080_video_only.mp4",
                    qualityLabel = "1080p",
                    height = 1080,
                    mimeType = "video/mp4",
                    videoOnly = true,
                ),
            ),
            UserPreferences(preferredQuality = PreferredVideoQuality.AUTO, dataSaver = false),
        )
        assertEquals("https://cdn.example.com/720_h264_muxed.mp4", autoPreferMuxed?.url)
    }

    private fun createFakeLocalLibraryRepo(): LocalLibraryRepository {
        val historyFlow = MutableStateFlow<List<WatchHistoryEntity>>(emptyList())
        val progressFlow = MutableStateFlow<List<WatchProgressEntity>>(emptyList())
        val watchLaterFlow = MutableStateFlow<List<WatchLaterEntity>>(emptyList())
        val playlistsFlow = MutableStateFlow<List<LocalPlaylistEntity>>(emptyList())
        val itemsFlow = MutableStateFlow<List<LocalPlaylistItemEntity>>(emptyList())
        val subsFlow = MutableStateFlow<List<LocalSubscriptionEntity>>(emptyList())
        val searchFlow = MutableStateFlow<List<SearchHistoryEntity>>(emptyList())

        val historyDao = object : WatchHistoryDao {
            override fun observeAll(): Flow<List<WatchHistoryEntity>> = historyFlow
            override suspend fun upsert(item: WatchHistoryEntity) {
                historyFlow.value = listOf(item) + historyFlow.value.filterNot { it.videoId == item.videoId }
            }
            override suspend fun deleteByVideoId(videoId: String) {
                historyFlow.value = historyFlow.value.filterNot { it.videoId == videoId }
            }
            override suspend fun clearAll() {
                historyFlow.value = emptyList()
            }
        }

        val progressDao = object : WatchProgressDao {
            override suspend fun getForVideo(videoId: String) = progressFlow.value.firstOrNull { it.videoId == videoId }
            override fun observeAll(): Flow<List<WatchProgressEntity>> = progressFlow
            override suspend fun upsert(progress: WatchProgressEntity) {
                progressFlow.value = listOf(progress) + progressFlow.value.filterNot { it.videoId == progress.videoId }
            }
            override suspend fun deleteForVideo(videoId: String) {
                progressFlow.value = progressFlow.value.filterNot { it.videoId == videoId }
            }
            override suspend fun clearAll() {
                progressFlow.value = emptyList()
            }
        }

        val watchLaterDao = object : WatchLaterDao {
            override fun observeAll(): Flow<List<WatchLaterEntity>> = watchLaterFlow
            override fun observeIsSaved(videoId: String) = watchLaterFlow.map { l -> l.any { it.videoId == videoId } }
            override suspend fun upsert(item: WatchLaterEntity) {
                watchLaterFlow.value = listOf(item) + watchLaterFlow.value.filterNot { it.videoId == item.videoId }
            }
            override suspend fun deleteByVideoId(videoId: String) {
                watchLaterFlow.value = watchLaterFlow.value.filterNot { it.videoId == videoId }
            }
            override suspend fun clearAll() {
                watchLaterFlow.value = emptyList()
            }
        }

        var nextPlaylistId = 1L
        var nextItemId = 1L
        val playlistDao = object : LocalPlaylistDao {
            override fun observePlaylists(): Flow<List<LocalPlaylistEntity>> = playlistsFlow
            override fun observePlaylist(playlistId: Long) = playlistsFlow.map { l -> l.firstOrNull { it.id == playlistId } }
            override suspend fun insertPlaylist(playlist: LocalPlaylistEntity): Long {
                val created = playlist.copy(id = nextPlaylistId++)
                playlistsFlow.value = playlistsFlow.value + created
                return created.id
            }
            override suspend fun renamePlaylist(playlistId: Long, name: String, updatedAtMs: Long) {
                playlistsFlow.value = playlistsFlow.value.map {
                    if (it.id == playlistId) it.copy(name = name, updatedAtMs = updatedAtMs) else it
                }
            }
            override suspend fun deletePlaylist(playlistId: Long) {
                playlistsFlow.value = playlistsFlow.value.filterNot { it.id == playlistId }
                itemsFlow.value = itemsFlow.value.filterNot { it.playlistId == playlistId }
            }
            override fun observeItems(playlistId: Long) = itemsFlow.map { l ->
                l.filter { it.playlistId == playlistId }.sortedBy { it.sortOrder }
            }
            override suspend fun nextSortOrder(playlistId: Long): Int {
                return (itemsFlow.value.filter { it.playlistId == playlistId }.maxOfOrNull { it.sortOrder } ?: -1) + 1
            }
            override suspend fun upsertItem(item: LocalPlaylistItemEntity) {
                val created = if (item.id == 0L) item.copy(id = nextItemId++) else item
                itemsFlow.value = itemsFlow.value.filterNot { it.playlistId == item.playlistId && it.videoId == item.videoId } + created
            }
            override suspend fun updateSortOrder(itemId: Long, sortOrder: Int) {
                itemsFlow.value = itemsFlow.value.map { if (it.id == itemId) it.copy(sortOrder = sortOrder) else it }
            }
            override suspend fun deleteItem(itemId: Long) {
                itemsFlow.value = itemsFlow.value.filterNot { it.id == itemId }
            }
        }

        val subDao = object : LocalSubscriptionDao {
            override fun observeAll(): Flow<List<LocalSubscriptionEntity>> = subsFlow
            override fun observeIsSubscribed(channelId: String) = subsFlow.map { l -> l.any { it.channelId == channelId } }
            override suspend fun upsert(subscription: LocalSubscriptionEntity) {
                subsFlow.value = listOf(subscription) + subsFlow.value.filterNot { it.channelId == subscription.channelId }
            }
            override suspend fun delete(channelId: String) {
                subsFlow.value = subsFlow.value.filterNot { it.channelId == channelId }
            }
            override suspend fun clearAll() {
                subsFlow.value = emptyList()
            }
        }

        val searchDao = object : SearchHistoryDao {
            override fun observeRecent(): Flow<List<SearchHistoryEntity>> = searchFlow
            override suspend fun upsert(item: SearchHistoryEntity) {
                searchFlow.value = listOf(item) + searchFlow.value.filterNot { it.query == item.query }
            }
            override suspend fun delete(query: String) {
                searchFlow.value = searchFlow.value.filterNot { it.query == query }
            }
            override suspend fun clearAll() {
                searchFlow.value = emptyList()
            }
        }

        val repo = LocalLibraryRepository(historyDao, progressDao, watchLaterDao, playlistDao, subDao, searchDao)
        assertNotNull(repo)
        return repo
    }
}
