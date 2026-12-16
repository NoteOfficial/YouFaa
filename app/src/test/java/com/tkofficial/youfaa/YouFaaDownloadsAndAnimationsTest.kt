package com.tkofficial.youfaa

import android.net.Uri
import com.tkofficial.youfaa.core.database.DownloadDao
import com.tkofficial.youfaa.core.database.DownloadEntity
import com.tkofficial.youfaa.core.download.DownloadEligibilityChecker
import com.tkofficial.youfaa.core.download.DownloadRepository
import com.tkofficial.youfaa.core.download.MediaOutputPublisher
import com.tkofficial.youfaa.core.model.AudioStream
import com.tkofficial.youfaa.core.model.DownloadEligibility
import com.tkofficial.youfaa.core.model.DownloadOption
import com.tkofficial.youfaa.core.model.DownloadStatus
import com.tkofficial.youfaa.core.model.DownloadUnavailableReason
import com.tkofficial.youfaa.core.model.StreamVariant
import com.tkofficial.youfaa.core.model.Video
import com.tkofficial.youfaa.core.ui.components.calculateDownloadProgressFraction
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YouFaaDownloadsAndAnimationsTest {

    @Test
    fun `calculateDownloadProgressFraction computes true fraction or null when totalBytes unknown`() {
        assertNull(calculateDownloadProgressFraction(bytesDownloaded = 512L, totalBytes = -1L))
        assertNull(calculateDownloadProgressFraction(bytesDownloaded = 0L, totalBytes = 0L))
        assertEquals(0f, calculateDownloadProgressFraction(0L, 1000L)!!, 0.0001f)
        assertEquals(0.25f, calculateDownloadProgressFraction(250L, 1000L)!!, 0.0001f)
        assertEquals(1f, calculateDownloadProgressFraction(1000L, 1000L)!!, 0.0001f)
        assertEquals(1f, calculateDownloadProgressFraction(1500L, 1000L)!!, 0.0001f)
    }

    @Test
    fun `eligibility checker blocks live, hls-only, video-only without progressive, and insecure urls`() {
        val checker = DownloadEligibilityChecker()

        val liveVideo = Video(
            id = "live123",
            title = "Live Stream",
            isLive = true,
            videoStreams = listOf(
                StreamVariant(
                    url = "https://cdn.example.com/live.mp4",
                    qualityLabel = "720p",
                    height = 720,
                    videoOnly = false,
                ),
            ),
        )
        assertEquals(
            DownloadEligibility.Unavailable(DownloadUnavailableReason.LIVE_STREAM),
            checker.evaluate(liveVideo),
        )

        val hlsOnlyVideo = Video(
            id = "hls123",
            title = "HLS Stream",
            hlsUrl = "https://cdn.example.com/master.m3u8",
        )
        assertEquals(
            DownloadEligibility.Unavailable(DownloadUnavailableReason.HLS_OR_DASH_ONLY),
            checker.evaluate(hlsOnlyVideo),
        )

        val videoOnlyNoAudio = Video(
            id = "vonly123",
            title = "Video Only",
            videoStreams = listOf(
                StreamVariant(
                    url = "https://cdn.example.com/v.mp4",
                    qualityLabel = "1080p",
                    height = 1080,
                    videoOnly = true,
                ),
            ),
        )
        assertEquals(
            DownloadEligibility.Unavailable(DownloadUnavailableReason.NO_DIRECT_STREAM),
            checker.evaluate(videoOnlyNoAudio),
        )

        val insecureVideo = Video(
            id = "http123",
            title = "Insecure Stream",
            videoStreams = listOf(
                StreamVariant(
                    url = "http://cdn.example.com/v.mp4",
                    qualityLabel = "480p",
                    height = 480,
                    videoOnly = false,
                ),
            ),
        )
        assertEquals(
            DownloadEligibility.Unavailable(DownloadUnavailableReason.INVALID_URL),
            checker.evaluate(insecureVideo),
        )

        val eligibleVideo = Video(
            id = "ok1234",
            title = "Public Talk",
            videoStreams = listOf(
                StreamVariant(
                    url = "https://cdn.example.com/720.mp4",
                    qualityLabel = "720p",
                    height = 720,
                    mimeType = "video/mp4",
                    videoOnly = false,
                ),
            ),
            audioStreams = listOf(
                AudioStream(
                    url = "https://cdn.example.com/audio.m4a",
                    qualityLabel = "128kbps",
                    bitrate = 128_000L,
                    mimeType = "audio/mp4",
                ),
            ),
        )
        val result = checker.evaluate(eligibleVideo)
        assertTrue(result is DownloadEligibility.Eligible)
        val options = (result as DownloadEligibility.Eligible).options
        assertEquals(2, options.size)
        assertFalse(options[0].isAudioOnly)
        assertTrue(options[1].isAudioOnly)
    }

    @Test
    fun `download repository streams bytes, publishes file, rejects html error, and cleans up on delete`() = runBlocking {
        val tempRoot = Files.createTempDirectory("youfaa_dl_test").toFile()
        val stagingDir = File(tempRoot, "staging")
        val publishedDir = File(tempRoot, "published").apply { mkdirs() }
        val dao = FakeDownloadDao()
        val payloadBytes = ByteArray(128 * 1024) { (it % 127).toByte() }

        val okHttp = OkHttpClient.Builder()
            .addInterceptor(
                Interceptor { chain ->
                    val req = chain.request()
                    when {
                        req.url.encodedPath.endsWith("/ok.mp4") -> Response.Builder()
                            .request(req)
                            .protocol(Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .header("Content-Type", "video/mp4")
                            .body(payloadBytes.toResponseBody("video/mp4".toMediaType()))
                            .build()

                        req.url.encodedPath.endsWith("/html.mp4") -> Response.Builder()
                            .request(req)
                            .protocol(Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .header("Content-Type", "text/html")
                            .body("<html>error</html>".toResponseBody("text/html".toMediaType()))
                            .build()

                        else -> Response.Builder()
                            .request(req)
                            .protocol(Protocol.HTTP_1_1)
                            .code(404)
                            .message("Not Found")
                            .body("missing".toResponseBody("text/plain".toMediaType()))
                            .build()
                    }
                },
            )
            .build()

        val publisher = object : MediaOutputPublisher {
            override fun availableBytes(stagingDir: File): Long = 200L * 1024L * 1024L

            override fun publishCompletedFile(
                stagingFile: File,
                desiredFileName: String,
                mimeType: String,
            ): Result<String> = runCatching {
                val out = DownloadRepository.resolveUniqueTargetFile(publishedDir, desiredFileName)
                stagingFile.copyTo(out)
                out.absolutePath
            }

            override fun deletePublishedUri(uriString: String?): Boolean {
                if (uriString.isNullOrBlank()) return false
                return File(uriString).delete()
            }

            override fun exportToUri(sourceUriString: String, targetUri: Uri): Boolean = false
        }

        val repo = DownloadRepository(
            downloadDao = dao,
            stagingDir = stagingDir,
            publisher = publisher,
            okHttpClient = okHttp,
            ioDispatcher = Dispatchers.Unconfined,
        )

        val video = Video(id = "vid123", title = "Sample: Video/One?", channelName = "TK")
        val okOption = DownloadOption(
            id = "vid_720p_0",
            label = "720p (MP4)",
            streamUrl = "https://cdn.example.com/ok.mp4",
            mimeType = "video/mp4",
            fileExtension = "mp4",
            isAudioOnly = false,
            qualityLabel = "720p",
        )

        val entity = repo.enqueueDownload(video, okOption)
        repo.performDownloadTransfer(entity.downloadId)

        val completed = dao.getById(entity.downloadId)
        assertNotNull(completed)
        assertEquals(DownloadStatus.COMPLETED.name, completed!!.status)
        assertEquals(payloadBytes.size.toLong(), completed.bytesDownloaded)
        assertEquals(payloadBytes.size.toLong(), completed.totalBytes)
        val savedPath = completed.savedUriString!!
        assertTrue(File(savedPath).exists())
        assertEquals(payloadBytes.size.toLong(), File(savedPath).length())
        assertFalse(File(completed.tempFilePath!!).exists())
        assertFalse(repo.downloadSpeedsBytesPerSec.value.containsKey(entity.downloadId))

        // Delete removes both published file and database entry
        repo.deleteDownload(entity.downloadId)
        assertFalse(File(savedPath).exists())
        assertNull(dao.getById(entity.downloadId))

        // HTML Content-Type is rejected cleanly
        val htmlOption = okOption.copy(id = "html_0", streamUrl = "https://cdn.example.com/html.mp4")
        val htmlEntity = repo.enqueueDownload(video.copy(id = "vidHtml"), htmlOption)
        repo.performDownloadTransfer(htmlEntity.downloadId)
        val failedHtml = dao.getById(htmlEntity.downloadId)!!
        assertEquals(DownloadStatus.FAILED.name, failedHtml.status)
        assertTrue(failedHtml.errorMessage?.contains("text/html") == true)

        // 404 fails cleanly
        val missingOption = okOption.copy(id = "404_0", streamUrl = "https://cdn.example.com/missing.mp4")
        val missingEntity = repo.enqueueDownload(video.copy(id = "vid404"), missingOption)
        repo.performDownloadTransfer(missingEntity.downloadId)
        val failed404 = dao.getById(missingEntity.downloadId)!!
        assertEquals(DownloadStatus.FAILED.name, failed404.status)
        assertEquals("HTTP 404", failed404.errorMessage)

        // Filename sanitization & duplicate collision naming
        assertEquals("Hello World", DownloadRepository.sanitizeFileName("Hello:/World*?"))
        val first = File(publishedDir, "dup.mp4").apply { writeText("a") }
        val second = DownloadRepository.resolveUniqueTargetFile(publishedDir, "dup.mp4")
        assertTrue(first.exists())
        assertEquals("dup (1).mp4", second.name)

        tempRoot.deleteRecursively()
        Unit
    }

    private class FakeDownloadDao : DownloadDao {
        private val items = MutableStateFlow<List<DownloadEntity>>(emptyList())

        override fun observeAll(): Flow<List<DownloadEntity>> = items

        override fun observeForVideo(videoId: String): Flow<List<DownloadEntity>> =
            items.map { list -> list.filter { it.videoId == videoId } }

        override suspend fun getById(downloadId: String): DownloadEntity? =
            items.value.firstOrNull { it.downloadId == downloadId }

        override suspend fun upsert(entity: DownloadEntity) {
            items.value = listOf(entity) + items.value.filterNot { it.downloadId == entity.downloadId }
        }

        override suspend fun updateState(
            downloadId: String,
            status: String,
            bytesDownloaded: Long,
            totalBytes: Long,
            savedUriString: String?,
            errorMessage: String?,
            updatedAtMs: Long,
        ) {
            items.value = items.value.map {
                if (it.downloadId == downloadId) {
                    it.copy(
                        status = status,
                        bytesDownloaded = bytesDownloaded,
                        totalBytes = totalBytes,
                        savedUriString = savedUriString,
                        errorMessage = errorMessage,
                        updatedAtMs = updatedAtMs,
                    )
                } else {
                    it
                }
            }
        }

        override suspend fun deleteById(downloadId: String) {
            items.value = items.value.filterNot { it.downloadId == downloadId }
        }
    }

    @Test
    fun `eligibility and download repository propagate custom User-Agent headers`() = runBlocking {
        val tempRoot = Files.createTempDirectory("youfaa_ua_dl_test").toFile()
        val stagingDir = File(tempRoot, "staging")
        val publishedDir = File(tempRoot, "published").apply { mkdirs() }
        val dao = FakeDownloadDao()
        var capturedUa: String? = null
        val customUa = "com.google.ios.youtube/19.29.1"

        val okHttp = OkHttpClient.Builder()
            .addInterceptor(
                Interceptor { chain ->
                    val req = chain.request()
                    capturedUa = req.header("User-Agent")
                    Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .header("Content-Type", "video/mp4")
                        .body(ByteArray(1024) { 1 }.toResponseBody("video/mp4".toMediaType()))
                        .build()
                },
            )
            .build()

        val publisher = object : MediaOutputPublisher {
            override fun availableBytes(stagingDir: File): Long = 50L * 1024L * 1024L
            override fun publishCompletedFile(stagingFile: File, desiredFileName: String, mimeType: String) =
                runCatching {
                    val out = File(publishedDir, desiredFileName)
                    stagingFile.copyTo(out, overwrite = true)
                    out.absolutePath
                }
            override fun deletePublishedUri(uriString: String?) = uriString?.let { File(it).delete() } == true
            override fun exportToUri(sourceUriString: String, targetUri: Uri) = false
        }

        val checker = DownloadEligibilityChecker()
        val video = Video(
            id = "uaTest123",
            title = "UA Propagated",
            videoStreams = listOf(
                StreamVariant(
                    url = "https://cdn.example.com/ua.mp4",
                    qualityLabel = "360p",
                    height = 360,
                    mimeType = "video/mp4",
                    videoOnly = false,
                    httpHeaders = mapOf("User-Agent" to customUa),
                ),
            ),
        )
        val eligibility = checker.evaluate(video) as DownloadEligibility.Eligible
        assertEquals(customUa, eligibility.options.first().httpHeaders["User-Agent"])

        val repo = DownloadRepository(dao, stagingDir, publisher, okHttp, Dispatchers.Unconfined)
        val entity = repo.enqueueDownload(video, eligibility.options.first())
        assertEquals(customUa, entity.userAgent)
        repo.performDownloadTransfer(entity.downloadId)
        assertEquals(customUa, capturedUa)
        assertEquals(DownloadStatus.COMPLETED.name, dao.getById(entity.downloadId)?.status)

        tempRoot.deleteRecursively()
        Unit
    }
}
