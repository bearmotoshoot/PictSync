package com.example.worker

import com.example.ui.components.LicenseManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.local.FotoPressDatabase
import com.example.data.local.QueueItemEntity
import com.example.data.local.QueueRepository
import com.example.engine.DriveApiResult
import com.example.engine.ExifBinaryHelper
import com.example.engine.FormatUtils
import com.example.engine.GoogleDriveUploader
import com.example.engine.ImageProcessor
import com.example.engine.SettingsDataStore
import com.example.model.DimensionMode
import com.example.model.OutputFormat
import com.example.model.QueueStatus
import com.example.model.SourcePhotoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

class UploadQueueWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    private val database = FotoPressDatabase.getInstance(appContext)
    private val queueRepository = QueueRepository(database.queueDao())
    private val imageProcessor = ImageProcessor(appContext)
    private val driveUploader = GoogleDriveUploader(appContext)
    private val settingsDataStore = SettingsDataStore(appContext)

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val sessionId = inputData.getString(KEY_SESSION_ID)?.takeIf { it.isNotBlank() }
            ?: return@withContext Result.failure()
        val uploadEnabled = inputData.getBoolean(KEY_UPLOAD_ENABLED, true)
        val wifiOnly = inputData.getBoolean(KEY_WIFI_ONLY, false)
        val autoDeleteCache = inputData.getBoolean(KEY_AUTO_DELETE_CACHE, true)
        val retryFailedOnly = inputData.getBoolean(KEY_RETRY_FAILED_ONLY, false)

        if (retryFailedOnly) {
            queueRepository.resetFailedForRetry(sessionId)
        }

        val prefs = settingsDataStore.loadPrefs()
        val compConfig = prefs.compression.copy(
            wifiOnlyUpload = wifiOnly,
            autoDeleteCacheAfterUpload = autoDeleteCache
        )
        // Lapisan kedua: antrean lama atau retry tidak boleh lolos tanpa lisensi
        LicenseManager.load(applicationContext)
        if (!LicenseManager.isPremium) return@withContext Result.failure()
        val wmConfig = prefs.watermark

        val allItems = queueRepository.getSessionItems(sessionId)
        if (allItems.isEmpty()) return@withContext Result.success()

        val totalCount = allItems.size
        val doneCounter = AtomicInteger(allItems.count { QueueStatus.fromWire(it.status) == QueueStatus.DONE })
        val failedCounter = AtomicInteger(allItems.count { QueueStatus.fromWire(it.status) == QueueStatus.FAILED })
        val processingCounter = AtomicInteger(0)

        ensureNotificationChannel()
        setForegroundSafe(buildForegroundInfo(doneCounter.get(), processingCounter.get(), failedCounter.get(), totalCount))

        val sessionDir = File(applicationContext.cacheDir, sessionId).apply { mkdirs() }
        val logoBitmap = if (wmConfig.enabled && wmConfig.imageUri != null) {
            imageProcessor.decodeLogoBitmap(wmConfig.imageUri)
        } else null

        val targetFolderId = if (uploadEnabled) {
            val account = driveUploader.getConnectedAccount(compConfig.googleDriveAccountEmail)
            if (account == null) {
                allItems.filter { QueueStatus.fromWire(it.status) != QueueStatus.DONE }.forEach { item ->
                    queueRepository.markFailed(sessionId, item.hash12, item.retryCount, "Akun Google Drive belum terhubung.")
                    failedCounter.incrementAndGet()
                }
                queueRepository.exportManifestFiles(sessionId, applicationContext.cacheDir)
                return@withContext Result.failure()
            }
            val mainFolderId = when (
                val res = driveUploader.ensureDedicatedFolder(
                    account = account,
                    folderName = compConfig.googleDriveFolderName,
                    preferredFolderId = compConfig.googleDriveFolderId
                )
            ) {
                is DriveApiResult.Success -> res.data.id
                else -> compConfig.googleDriveFolderId
            }
            if (!mainFolderId.isNullOrBlank()) {
                driveUploader.findOrCreateSubfolder(
                    account = account,
                    folderName = sessionId,
                    parentFolderId = mainFolderId
                )?.id ?: mainFolderId
            } else {
                null
            }
        } else {
            null
        }

        val driveAccount = if (uploadEnabled) driveUploader.getConnectedAccount(compConfig.googleDriveAccountEmail) else null

        try {
            val readyChannel = Channel<QueueItemEntity>(capacity = Channel.UNLIMITED)
            val pendingToCompress = allItems.filter { QueueStatus.fromWire(it.status) == QueueStatus.PENDING }
            val alreadyReady = allItems.filter { QueueStatus.fromWire(it.status) == QueueStatus.READY }

            // Parallel limits per spec:
            // - Compression: max 2-3 threads based on CPU cores
            // - Drive upload: max 3 parallel connections (<= 4) in logical 200-item batches
            val compressParallelism = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 3)
            val uploadParallelism = 3
            val startUploadThreshold = 10

            val compressSem = Semaphore(compressParallelism)
            val uploadSem = Semaphore(uploadParallelism)

            coroutineScope {
                // Feed already-ready items (e.g. failed upload retries where cache file still exists)
                alreadyReady.forEach { readyChannel.send(it) }

                // Producer coroutine: compresses pending items and streams into readyChannel
                val producerJob = launch {
                    try {
                        val deferreds = pendingToCompress.map { item ->
                            async {
                                compressSem.withPermit {
                                    processingCounter.incrementAndGet()
                                    queueRepository.updateStatus(sessionId, item.hash12, QueueStatus.COMPRESSING)
                                    updateProgressNotification(doneCounter.get(), processingCounter.get(), failedCounter.get(), totalCount)

                                    try {
                                        val uri = Uri.parse(item.sourceUri)
                                        val hash12 = item.hash12.ifBlank { imageProcessor.computeSourceHash12(uri) }
                                        val (_, exifMeta) = imageProcessor.readOrientationAndExif(uri, stripGps = compConfig.stripGps)
                                        val epochMs = FormatUtils.resolveExifTimestampMs(
                                            source = compConfig.exifDateSource,
                                            metadata = exifMeta,
                                            fallbackModifiedMs = item.lastModifiedMs,
                                            customEpochMs = compConfig.customExifEpochMs
                                        )
                                        val outputName = FormatUtils.buildOutputFileName(
                                            sourceName = item.origName,
                                            extension = compConfig.format.extension
                                        )

                                        // Deduplication strictly by hash12 and driveFileId (never by filename alone)
                                        val duplicate = queueRepository.findDoneDuplicate(sessionId, hash12, item.driveFileId)
                                        if (duplicate != null) {
                                            queueRepository.markSkippedDuplicate(sessionId, hash12)
                                            doneCounter.incrementAndGet()
                                            return@withPermit
                                        }

                                        val burstComment = ExifBinaryHelper.buildCompactUserComment(
                                            frameIndex = item.sequenceIndex,
                                            frameTotal = totalCount,
                                            captureEpochMs = epochMs,
                                            deltaFromPreviousSec = null
                                        )
                                        val burstContext = ExifBinaryHelper.buildBurstContextText(
                                            frameIndex = item.sequenceIndex,
                                            frameTotal = totalCount,
                                            fileName = outputName,
                                            captureEpochMs = epochMs,
                                            deltaFromPreviousSec = null
                                        )

                                        val sourceItem = SourcePhotoItem(
                                            id = "${sessionId}_$hash12",
                                            uri = uri,
                                            displayName = item.origName,
                                            sizeBytes = item.originalBytes,
                                            width = item.width,
                                            height = item.height,
                                            mimeType = "image/jpeg",
                                            exifMetadata = exifMeta,
                                            lastModifiedMs = item.lastModifiedMs
                                        )

                                        val processed = imageProcessor.processPhoto(
                                            sourceItem = sourceItem,
                                            compression = compConfig,
                                            watermark = wmConfig,
                                            logoBitmap = logoBitmap,
                                            burstUserComment = burstComment,
                                            precomputedHash12 = hash12
                                        )

                                        // Isolated local path: cache/session_{YYYYMMDD_HHmm}/{hash12}/{origBaseName}.jpg
                                        val itemDir = File(sessionDir, hash12).apply { mkdirs() }
                                        val outFile = File(itemDir, outputName)
                                        outFile.writeBytes(processed.bytes)

                                        val sizeKb = processed.bytes.size / 1024.0
                                        queueRepository.markReady(
                                            sessionId = sessionId,
                                            hash12 = hash12,
                                            outputFileName = outputName,
                                            localCachePath = outFile.absolutePath,
                                            mimeType = processed.formatUsed.mimeType,
                                            width = processed.width,
                                            height = processed.height,
                                            sizeKB = sizeKb,
                                            compressedBytes = processed.bytes.size.toLong(),
                                            dateTimeOriginal = processed.dateTimeOriginal,
                                            subSecTimeOriginal = processed.subSecTimeOriginal,
                                            burstContextText = burstContext
                                        )

                                        val readyEntity = item.copy(
                                            hash12 = hash12,
                                            outputFileName = outputName,
                                            localCachePath = outFile.absolutePath,
                                            mimeType = processed.formatUsed.mimeType,
                                            width = processed.width,
                                            height = processed.height,
                                            sizeKB = sizeKb,
                                            compressedBytes = processed.bytes.size.toLong(),
                                            dateTimeOriginal = processed.dateTimeOriginal,
                                            subSecTimeOriginal = processed.subSecTimeOriginal,
                                            burstContextText = burstContext,
                                            status = QueueStatus.READY.wireName
                                        )
                                        readyChannel.send(readyEntity)
                                    } catch (e: Exception) {
                                        queueRepository.markFailed(
                                            sessionId = sessionId,
                                            hash12 = item.hash12,
                                            retryCount = item.retryCount + 1,
                                            errorMessage = e.localizedMessage ?: "Gagal mengompresi foto"
                                        )
                                        failedCounter.incrementAndGet()
                                    } finally {
                                        processingCounter.decrementAndGet()
                                        updateProgressNotification(doneCounter.get(), processingCounter.get(), failedCounter.get(), totalCount)
                                    }
                                }
                            }
                        }
                        deferreds.awaitAll()
                    } finally {
                        readyChannel.close()
                    }
                }

                // Consumer coroutine: begins uploading as soon as 10 photos are ready (or producer closes)
                val consumerJob = launch {
                    if (!uploadEnabled || driveAccount == null) {
                        // Local-only mode: mark ready items as done immediately once produced
                        for (readyItem in readyChannel) {
                            queueRepository.markDone(
                                sessionId = sessionId,
                                hash12 = readyItem.hash12,
                                driveFileId = null,
                                driveFolderId = null,
                                clearCachePath = false
                            )
                            doneCounter.incrementAndGet()
                            updateProgressNotification(doneCounter.get(), processingCounter.get(), failedCounter.get(), totalCount)
                        }
                        return@launch
                    }

                    val buffer = mutableListOf<QueueItemEntity>()
                    var consumerStarted = false

                    suspend fun flushLogicalBatch(itemsToUpload: List<QueueItemEntity>) {
                        itemsToUpload.chunked(200).forEach { logicalBatch ->
                            coroutineScope {
                                logicalBatch.map { item ->
                                    async {
                                        uploadSem.withPermit {
                                            processingCounter.incrementAndGet()
                                            queueRepository.updateStatus(sessionId, item.hash12, QueueStatus.UPLOADING)
                                            updateProgressNotification(doneCounter.get(), processingCounter.get(), failedCounter.get(), totalCount)
                                            try {
                                                val cachePath = item.localCachePath
                                                    ?: throw IllegalStateException("File cache tidak ditemukan")
                                                val cacheFile = File(cachePath)
                                                if (!cacheFile.exists()) {
                                                    throw IllegalStateException("File sementara sudah dihapus")
                                                }
                                                val bytes = cacheFile.readBytes()
                                                val (driveFileId, _) = driveUploader.uploadFileWithRetry(
                                                    account = driveAccount,
                                                    bytes = bytes,
                                                    fileName = item.outputFileName,
                                                    mimeType = item.mimeType,
                                                    targetFolderName = sessionId,
                                                    targetFolderId = targetFolderId,
                                                    description = item.burstContextText,
                                                    wifiOnly = wifiOnly,
                                                    maxRetries = GoogleDriveUploader.MAX_UPLOAD_RETRIES
                                                )
                                                if (autoDeleteCache) {
                                                    cacheFile.delete()
                                                    cacheFile.parentFile?.takeIf { it != sessionDir && it.list().isNullOrEmpty() }?.delete()
                                                }
                                                queueRepository.markDone(
                                                    sessionId = sessionId,
                                                    hash12 = item.hash12,
                                                    driveFileId = driveFileId,
                                                    driveFolderId = targetFolderId,
                                                    clearCachePath = autoDeleteCache
                                                )
                                                doneCounter.incrementAndGet()
                                            } catch (e: Exception) {
                                                queueRepository.markFailed(
                                                    sessionId = sessionId,
                                                    hash12 = item.hash12,
                                                    retryCount = GoogleDriveUploader.MAX_UPLOAD_RETRIES,
                                                    errorMessage = e.localizedMessage ?: "Gagal mengunggah ke Google Drive"
                                                )
                                                failedCounter.incrementAndGet()
                                            } finally {
                                                processingCounter.decrementAndGet()
                                                updateProgressNotification(doneCounter.get(), processingCounter.get(), failedCounter.get(), totalCount)
                                            }
                                        }
                                    }
                                }.awaitAll()
                            }
                        }
                    }

                    for (readyItem in readyChannel) {
                        buffer.add(readyItem)
                        if (!consumerStarted && buffer.size >= startUploadThreshold) {
                            consumerStarted = true
                            val chunk = buffer.toList()
                            buffer.clear()
                            flushLogicalBatch(chunk)
                        } else if (consumerStarted && buffer.size >= 20) {
                            val chunk = buffer.toList()
                            buffer.clear()
                            flushLogicalBatch(chunk)
                        }
                    }

                    if (buffer.isNotEmpty()) {
                        flushLogicalBatch(buffer.toList())
                        buffer.clear()
                    }
                }

                producerJob.join()
                consumerJob.join()
            }

            val (manifestJsonFile, _) = queueRepository.exportManifestFiles(sessionId, applicationContext.cacheDir)
            if (uploadEnabled && driveAccount != null && !targetFolderId.isNullOrBlank()) {
                runCatching {
                    driveUploader.uploadFileWithRetry(
                        account = driveAccount,
                        bytes = manifestJsonFile.readBytes(),
                        fileName = "manifest.json",
                        mimeType = "application/json",
                        targetFolderName = sessionId,
                        targetFolderId = targetFolderId,
                        description = "Manifest sesi $sessionId",
                        wifiOnly = wifiOnly,
                        maxRetries = GoogleDriveUploader.MAX_UPLOAD_RETRIES
                    )
                }
            }
            Result.success()
        } finally {
            if (isStopped) {
                runCatching {
                    sessionDir.listFiles()?.filter { it.isDirectory }?.forEach { it.deleteRecursively() }
                }
            }
            if (logoBitmap != null && !logoBitmap.isRecycled) {
                logoBitmap.recycle()
            }
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Antrean Kompresi & Upload",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Menampilkan progres kompresi dan unggah batch foto ke Google Drive."
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildForegroundInfo(done: Int, active: Int, failed: Int, total: Int): ForegroundInfo {
        val remaining = (total - done - failed).coerceAtLeast(0)
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle("Memproses Batch Foto ($done/$total)")
            .setContentText("Proses: $active • Gagal: $failed • Sisa: $remaining")
            .setProgress(total.coerceAtLeast(1), (done + failed).coerceAtMost(total.coerceAtLeast(1)), false)
            .setOngoing(true)
            .setSilent(true)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    private suspend fun setForegroundSafe(info: ForegroundInfo) {
        try {
            setForeground(info)
        } catch (_: Exception) {
        }
    }

    private fun updateProgressNotification(done: Int, active: Int, failed: Int, total: Int) {
        try {
            val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val remaining = (total - done - failed).coerceAtLeast(0)
            val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_upload)
                .setContentTitle("Memproses Batch Foto ($done/$total)")
                .setContentText("Proses: $active • Gagal: $failed • Sisa: $remaining")
                .setProgress(total.coerceAtLeast(1), (done + failed).coerceAtMost(total.coerceAtLeast(1)), false)
                .setOngoing(done + failed < total)
                .setSilent(true)
                .build()
            nm.notify(NOTIFICATION_ID, notification)
        } catch (_: Exception) {
        }
    }

    companion object {
        const val UNIQUE_WORK_NAME = "pictsync_upload_queue_work"
        const val KEY_SESSION_ID = "session_id"
        const val KEY_UPLOAD_ENABLED = "upload_enabled"
        const val KEY_WIFI_ONLY = "wifi_only"
        const val KEY_AUTO_DELETE_CACHE = "auto_delete_cache"
        const val KEY_RETRY_FAILED_ONLY = "retry_failed_only"

        private const val CHANNEL_ID = "pictsync_queue_channel"
        private const val NOTIFICATION_ID = 4201

        fun enqueueSession(
            context: Context,
            sessionId: String,
            uploadEnabled: Boolean,
            wifiOnly: Boolean,
            autoDeleteCache: Boolean,
            retryFailedOnly: Boolean = false
        ) {
            val networkType = when {
                !uploadEnabled -> NetworkType.NOT_REQUIRED
                wifiOnly -> NetworkType.UNMETERED
                else -> NetworkType.CONNECTED
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(networkType)
                .build()

            val data = Data.Builder()
                .putString(KEY_SESSION_ID, sessionId)
                .putBoolean(KEY_UPLOAD_ENABLED, uploadEnabled)
                .putBoolean(KEY_WIFI_ONLY, wifiOnly)
                .putBoolean(KEY_AUTO_DELETE_CACHE, autoDeleteCache)
                .putBoolean(KEY_RETRY_FAILED_ONLY, retryFailedOnly)
                .build()

            val req = OneTimeWorkRequestBuilder<UploadQueueWorker>()
                .setConstraints(constraints)
                .setInputData(data)
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                req
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }
}
