package com.tkofficial.youfaa.core.download

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import com.tkofficial.youfaa.core.database.DownloadDao
import com.tkofficial.youfaa.core.database.DownloadEntity
import com.tkofficial.youfaa.core.model.DownloadOption
import com.tkofficial.youfaa.core.model.DownloadStatus
import com.tkofficial.youfaa.core.model.Video
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request

interface MediaOutputPublisher {
    fun availableBytes(stagingDir: File): Long
    fun publishCompletedFile(stagingFile: File, desiredFileName: String, mimeType: String): Result<String>
    fun deletePublishedUri(uriString: String?): Boolean
    fun exportToUri(sourceUriString: String, targetUri: Uri): Boolean
}

class AndroidMediaOutputPublisher(
    private val context: Context,
) : MediaOutputPublisher {

    override fun availableBytes(stagingDir: File): Long {
        return runCatching {
            val stat = StatFs(stagingDir.absolutePath)
            stat.availableBytes
        }.getOrDefault(Long.MAX_VALUE)
    }

    override fun publishCompletedFile(
        stagingFile: File,
        desiredFileName: String,
        mimeType: String,
    ): Result<String> = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, desiredFileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/YouFaa")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val itemUri = resolver.insert(collection, values)
                ?: throw IOException("Unable to create MediaStore download entry")
            try {
                resolver.openOutputStream(itemUri)?.use { out ->
                    stagingFile.inputStream().use { input ->
                        input.copyTo(out, bufferSize = 16 * 1024)
                    }
                } ?: throw IOException("Unable to open MediaStore output stream")

                val doneValues = ContentValues().apply {
                    put(MediaStore.Downloads.IS_PENDING, 0)
                }
                resolver.update(itemUri, doneValues, null, null)
                itemUri.toString()
            } catch (t: Throwable) {
                runCatching { resolver.delete(itemUri, null, null) }
                throw t
            }
        } else {
            val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
            val targetDir = File(baseDir, "YouFaa").apply { mkdirs() }
            val uniqueTarget = DownloadRepository.resolveUniqueTargetFile(targetDir, desiredFileName)
            stagingFile.copyTo(uniqueTarget, overwrite = false)
            Uri.fromFile(uniqueTarget).toString()
        }
    }

    override fun deletePublishedUri(uriString: String?): Boolean {
        if (uriString.isNullOrBlank()) return false
        return runCatching {
            val parsed = Uri.parse(uriString)
            when (parsed.scheme) {
                "content" -> context.contentResolver.delete(parsed, null, null) > 0
                "file" -> parsed.path?.let { File(it).delete() } ?: false
                else -> false
            }
        }.getOrDefault(false)
    }

    override fun exportToUri(sourceUriString: String, targetUri: Uri): Boolean {
        return runCatching {
            val sourceUri = Uri.parse(sourceUriString)
            val resolver = context.contentResolver
            resolver.openInputStream(sourceUri)?.use { input ->
                resolver.openOutputStream(targetUri)?.use { output ->
                    input.copyTo(output, bufferSize = 16 * 1024)
                } ?: return false
            } ?: return false
            true
        }.getOrDefault(false)
    }
}

class DownloadRepository(
    private val downloadDao: DownloadDao,
    private val stagingDir: File,
    private val publisher: MediaOutputPublisher,
    private val okHttpClient: OkHttpClient = defaultDownloadOkHttpClient(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val minRequiredFreeBytes: Long = 32L * 1024L * 1024L,
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val pausedIds = ConcurrentHashMap.newKeySet<String>()
    private val cancelledIds = ConcurrentHashMap.newKeySet<String>()
    private val _downloadSpeedsBytesPerSec = MutableStateFlow<Map<String, Long>>(emptyMap())

    val downloads: Flow<List<DownloadEntity>> = downloadDao.observeAll()
    val downloadSpeedsBytesPerSec: StateFlow<Map<String, Long>> = _downloadSpeedsBytesPerSec.asStateFlow()

    fun observeForVideo(videoId: String): Flow<List<DownloadEntity>> =
        downloadDao.observeForVideo(videoId)

    private fun updateSpeed(downloadId: String, bytesPerSec: Long?) {
        _downloadSpeedsBytesPerSec.update { current ->
            if (bytesPerSec == null || bytesPerSec <= 0L) {
                current - downloadId
            } else {
                current + (downloadId to bytesPerSec)
            }
        }
    }

    suspend fun enqueueDownload(video: Video, option: DownloadOption): DownloadEntity {
        stagingDir.mkdirs()
        val downloadId = "${video.id}_${option.id}"
        val cleanName = buildUniqueStagingFileName(video.title, option.fileExtension)
        val tempFile = File(stagingDir, "$downloadId.part")

        pausedIds.remove(downloadId)
        cancelledIds.remove(downloadId)

        val resolvedUa = option.httpHeaders.entries
            .firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }
            ?.value
            ?.takeIf { it.isNotBlank() }

        val now = System.currentTimeMillis()
        val entity = DownloadEntity(
            downloadId = downloadId,
            videoId = video.id,
            title = video.title,
            channelId = video.channelId,
            channelName = video.channelName,
            thumbnailUrl = video.thumbnailUrl,
            durationSeconds = video.durationSeconds,
            streamUrl = option.streamUrl,
            qualityLabel = option.qualityLabel,
            mimeType = option.mimeType,
            fileExtension = option.fileExtension,
            fileName = cleanName,
            isAudioOnly = option.isAudioOnly,
            status = DownloadStatus.QUEUED.name,
            bytesDownloaded = 0L,
            totalBytes = -1L,
            savedUriString = null,
            tempFilePath = tempFile.absolutePath,
            errorMessage = null,
            createdAtMs = now,
            updatedAtMs = now,
            userAgent = resolvedUa,
        )
        downloadDao.upsert(entity)
        launchDownloadJob(downloadId)
        return entity
    }

    fun pauseDownload(downloadId: String) {
        pausedIds.add(downloadId)
        activeJobs[downloadId]?.cancel()
    }

    fun resumeDownload(downloadId: String) {
        pausedIds.remove(downloadId)
        cancelledIds.remove(downloadId)
        launchDownloadJob(downloadId)
    }

    fun retryDownload(downloadId: String) {
        pausedIds.remove(downloadId)
        cancelledIds.remove(downloadId)
        launchDownloadJob(downloadId)
    }

    fun cancelDownload(downloadId: String) {
        cancelledIds.add(downloadId)
        pausedIds.remove(downloadId)
        updateSpeed(downloadId, null)
        val running = activeJobs.remove(downloadId)
        running?.cancel()
        scope.launch {
            val entity = downloadDao.getById(downloadId) ?: return@launch
            entity.tempFilePath?.let { path -> runCatching { File(path).delete() } }
            downloadDao.updateState(
                downloadId = downloadId,
                status = DownloadStatus.CANCELLED.name,
                bytesDownloaded = 0L,
                totalBytes = entity.totalBytes,
                savedUriString = null,
                errorMessage = null,
                updatedAtMs = System.currentTimeMillis(),
            )
        }
    }

    suspend fun deleteDownload(downloadId: String) {
        cancelledIds.add(downloadId)
        pausedIds.remove(downloadId)
        updateSpeed(downloadId, null)
        activeJobs.remove(downloadId)?.cancel()
        val entity = downloadDao.getById(downloadId)
        if (entity != null) {
            entity.tempFilePath?.let { path -> runCatching { File(path).delete() } }
            publisher.deletePublishedUri(entity.savedUriString)
        }
        downloadDao.deleteById(downloadId)
    }

    suspend fun exportDownloadToUri(downloadId: String, destinationUri: Uri): Boolean {
        val entity = downloadDao.getById(downloadId) ?: return false
        val savedUri = entity.savedUriString ?: return false
        return kotlinx.coroutines.withContext(ioDispatcher) {
            publisher.exportToUri(savedUri, destinationUri)
        }
    }

    private fun launchDownloadJob(downloadId: String) {
        activeJobs[downloadId]?.cancel()
        val job = scope.launch {
            try {
                performDownloadTransfer(downloadId)
            } finally {
                activeJobs.remove(downloadId)
            }
        }
        activeJobs[downloadId] = job
    }

    internal suspend fun performDownloadTransfer(downloadId: String) {
        val entity = downloadDao.getById(downloadId) ?: return
        stagingDir.mkdirs()

        val tempFile = entity.tempFilePath?.let(::File) ?: File(stagingDir, "$downloadId.part")
        val existingBytes = if (tempFile.exists()) tempFile.length().coerceAtLeast(0L) else 0L

        val available = publisher.availableBytes(stagingDir)
        if (available < minRequiredFreeBytes) {
            downloadDao.updateState(
                downloadId = downloadId,
                status = DownloadStatus.FAILED.name,
                bytesDownloaded = existingBytes,
                totalBytes = entity.totalBytes,
                savedUriString = null,
                errorMessage = "Insufficient device storage space",
                updatedAtMs = System.currentTimeMillis(),
            )
            return
        }

        downloadDao.updateState(
            downloadId = downloadId,
            status = DownloadStatus.DOWNLOADING.name,
            bytesDownloaded = existingBytes,
            totalBytes = entity.totalBytes,
            savedUriString = null,
            errorMessage = null,
            updatedAtMs = System.currentTimeMillis(),
        )

        val effectiveUserAgent = entity.userAgent?.takeIf { it.isNotBlank() }
            ?: com.tkofficial.youfaa.core.network.YouFaaHttpClient.MOBILE_CHROME_USER_AGENT
        val reqBuilder = Request.Builder()
            .url(entity.streamUrl)
            .header("User-Agent", effectiveUserAgent)
            .get()
        if (existingBytes > 0L) {
            reqBuilder.header("Range", "bytes=$existingBytes-")
        }

        val call = okHttpClient.newCall(reqBuilder.build())
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    if (response.code == 416 && tempFile.exists()) {
                        tempFile.delete()
                    }
                    downloadDao.updateState(
                        downloadId = downloadId,
                        status = DownloadStatus.FAILED.name,
                        bytesDownloaded = existingBytes,
                        totalBytes = entity.totalBytes,
                        savedUriString = null,
                        errorMessage = "HTTP ${response.code}",
                        updatedAtMs = System.currentTimeMillis(),
                    )
                    return
                }

                val contentType = response.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase()
                if (!isAllowedMediaContentType(contentType)) {
                    downloadDao.updateState(
                        downloadId = downloadId,
                        status = DownloadStatus.FAILED.name,
                        bytesDownloaded = existingBytes,
                        totalBytes = entity.totalBytes,
                        savedUriString = null,
                        errorMessage = "Unsupported response type (${contentType ?: "unknown"})",
                        updatedAtMs = System.currentTimeMillis(),
                    )
                    return
                }

                val body = response.body ?: run {
                    downloadDao.updateState(
                        downloadId = downloadId,
                        status = DownloadStatus.FAILED.name,
                        bytesDownloaded = existingBytes,
                        totalBytes = entity.totalBytes,
                        savedUriString = null,
                        errorMessage = "Empty stream response",
                        updatedAtMs = System.currentTimeMillis(),
                    )
                    return
                }

                val isRangePartial = response.code == 206 && existingBytes > 0L
                val startOffset = if (isRangePartial) existingBytes else 0L
                val bodyLength = body.contentLength()
                val totalBytes = when {
                    isRangePartial -> parseContentRangeTotal(response.header("Content-Range"))
                        ?: if (bodyLength > 0L) startOffset + bodyLength else entity.totalBytes
                    bodyLength > 0L -> bodyLength
                    else -> -1L
                }

                if (totalBytes > 0L && (totalBytes - startOffset) > available) {
                    downloadDao.updateState(
                        downloadId = downloadId,
                        status = DownloadStatus.FAILED.name,
                        bytesDownloaded = startOffset,
                        totalBytes = totalBytes,
                        savedUriString = null,
                        errorMessage = "Not enough free storage for media size",
                        updatedAtMs = System.currentTimeMillis(),
                    )
                    return
                }

                var writtenBytes = startOffset
                var lastReportedBytes = startOffset
                var lastReportTimeMs = System.currentTimeMillis()

                downloadDao.updateState(
                    downloadId = downloadId,
                    status = DownloadStatus.DOWNLOADING.name,
                    bytesDownloaded = writtenBytes,
                    totalBytes = totalBytes,
                    savedUriString = null,
                    errorMessage = null,
                    updatedAtMs = lastReportTimeMs,
                )

                val buffer = ByteArray(16 * 1024)
                body.byteStream().use { input ->
                    FileOutputStream(tempFile, isRangePartial).use { output ->
                        while (true) {
                            if (cancelledIds.contains(downloadId)) {
                                tempFile.delete()
                                downloadDao.updateState(
                                    downloadId = downloadId,
                                    status = DownloadStatus.CANCELLED.name,
                                    bytesDownloaded = 0L,
                                    totalBytes = totalBytes,
                                    savedUriString = null,
                                    errorMessage = null,
                                    updatedAtMs = System.currentTimeMillis(),
                                )
                                return
                            }
                            if (pausedIds.contains(downloadId)) {
                                output.flush()
                                downloadDao.updateState(
                                    downloadId = downloadId,
                                    status = DownloadStatus.PAUSED.name,
                                    bytesDownloaded = writtenBytes,
                                    totalBytes = totalBytes,
                                    savedUriString = null,
                                    errorMessage = null,
                                    updatedAtMs = System.currentTimeMillis(),
                                )
                                return
                            }

                            val read = input.read(buffer)
                            if (read < 0) break
                            if (read > 0) {
                                output.write(buffer, 0, read)
                                writtenBytes += read
                                val now = System.currentTimeMillis()
                                val deltaBytes = writtenBytes - lastReportedBytes
                                val deltaTimeMs = (now - lastReportTimeMs).coerceAtLeast(1L)
                                if (deltaBytes >= 64 * 1024 || deltaTimeMs >= 200L) {
                                    val speedBps = (deltaBytes * 1000L) / deltaTimeMs
                                    updateSpeed(downloadId, speedBps)
                                    lastReportedBytes = writtenBytes
                                    lastReportTimeMs = now
                                    downloadDao.updateState(
                                        downloadId = downloadId,
                                        status = DownloadStatus.DOWNLOADING.name,
                                        bytesDownloaded = writtenBytes,
                                        totalBytes = totalBytes,
                                        savedUriString = null,
                                        errorMessage = null,
                                        updatedAtMs = now,
                                    )
                                }
                            }
                        }
                        output.flush()
                    }
                }

                if (writtenBytes <= 0L) {
                    tempFile.delete()
                    downloadDao.updateState(
                        downloadId = downloadId,
                        status = DownloadStatus.FAILED.name,
                        bytesDownloaded = 0L,
                        totalBytes = totalBytes,
                        savedUriString = null,
                        errorMessage = "Downloaded file was empty",
                        updatedAtMs = System.currentTimeMillis(),
                    )
                    return
                }

                val effectiveMime = if (contentType != null &&
                    (contentType.startsWith("video/") || contentType.startsWith("audio/"))
                ) {
                    contentType
                } else {
                    entity.mimeType
                }
                val publishResult = publisher.publishCompletedFile(
                    stagingFile = tempFile,
                    desiredFileName = entity.fileName,
                    mimeType = effectiveMime,
                )
                if (publishResult.isSuccess) {
                    tempFile.delete()
                    val finalTotal = if (totalBytes > 0L) totalBytes else writtenBytes
                    downloadDao.updateState(
                        downloadId = downloadId,
                        status = DownloadStatus.COMPLETED.name,
                        bytesDownloaded = writtenBytes,
                        totalBytes = finalTotal,
                        savedUriString = publishResult.getOrNull(),
                        errorMessage = null,
                        updatedAtMs = System.currentTimeMillis(),
                    )
                } else {
                    downloadDao.updateState(
                        downloadId = downloadId,
                        status = DownloadStatus.FAILED.name,
                        bytesDownloaded = writtenBytes,
                        totalBytes = totalBytes,
                        savedUriString = null,
                        errorMessage = publishResult.exceptionOrNull()?.message ?: "Save failed",
                        updatedAtMs = System.currentTimeMillis(),
                    )
                }
            }
        } catch (ce: CancellationException) {
            if (cancelledIds.contains(downloadId)) {
                tempFile.delete()
                downloadDao.updateState(
                    downloadId = downloadId,
                    status = DownloadStatus.CANCELLED.name,
                    bytesDownloaded = 0L,
                    totalBytes = entity.totalBytes,
                    savedUriString = null,
                    errorMessage = null,
                    updatedAtMs = System.currentTimeMillis(),
                )
            } else if (pausedIds.contains(downloadId)) {
                val len = if (tempFile.exists()) tempFile.length() else existingBytes
                downloadDao.updateState(
                    downloadId = downloadId,
                    status = DownloadStatus.PAUSED.name,
                    bytesDownloaded = len,
                    totalBytes = entity.totalBytes,
                    savedUriString = null,
                    errorMessage = null,
                    updatedAtMs = System.currentTimeMillis(),
                )
            }
            throw ce
        } catch (t: Throwable) {
            val len = if (tempFile.exists()) tempFile.length() else existingBytes
            downloadDao.updateState(
                downloadId = downloadId,
                status = DownloadStatus.FAILED.name,
                bytesDownloaded = len,
                totalBytes = entity.totalBytes,
                savedUriString = null,
                errorMessage = t.message ?: "Download error",
                updatedAtMs = System.currentTimeMillis(),
            )
        } finally {
            updateSpeed(downloadId, null)
        }
    }

    private fun buildUniqueStagingFileName(title: String, ext: String): String {
        val cleanBase = sanitizeFileName(title)
        val cleanExt = ext.lowercase().replace(Regex("[^a-z0-9]"), "").ifBlank { "mp4" }
        return "$cleanBase.$cleanExt"
    }

    companion object {
        fun sanitizeFileName(rawTitle: String): String {
            val stripped = rawTitle
                .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(72)
            return stripped.ifBlank { "youfaa_media" }
        }

        fun resolveUniqueTargetFile(directory: File, desiredName: String): File {
            val base = desiredName.substringBeforeLast('.', desiredName)
            val ext = desiredName.substringAfterLast('.', "")
            var candidate = File(directory, desiredName)
            var suffix = 1
            while (candidate.exists()) {
                val suffixedName = if (ext.isNotEmpty()) "$base ($suffix).$ext" else "$base ($suffix)"
                candidate = File(directory, suffixedName)
                suffix++
            }
            return candidate
        }

        internal fun isAllowedMediaContentType(contentType: String?): Boolean {
            if (contentType.isNullOrBlank()) return true
            return contentType.startsWith("video/") ||
                contentType.startsWith("audio/") ||
                contentType == "application/octet-stream"
        }

        internal fun parseContentRangeTotal(header: String?): Long? {
            if (header.isNullOrBlank()) return null
            val totalPart = header.substringAfter('/', missingDelimiterValue = "").trim()
            return totalPart.toLongOrNull()?.takeIf { it > 0L }
        }

        fun defaultDownloadOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }
}
