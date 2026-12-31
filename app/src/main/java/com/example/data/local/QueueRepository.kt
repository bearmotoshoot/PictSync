package com.example.data.local

import com.example.engine.ManifestEntry
import com.example.engine.ManifestExporter
import com.example.model.QueueFailedEntry
import com.example.model.QueueStatus
import com.example.model.QueueSummaryState
import com.example.model.SessionHistoryEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File

class QueueRepository(private val queueDao: QueueDao) {

    fun observeLatestSessionId(): Flow<String?> = queueDao.observeLatestSessionId()

    fun observeSessionHistory(): Flow<List<SessionHistoryEntry>> =
        queueDao.observeSessionHistory().map { rows ->
            rows.map { row ->
                SessionHistoryEntry(
                    sessionId = row.sessionId,
                    totalCount = row.totalCount,
                    doneCount = row.doneCount,
                    failedCount = row.failedCount,
                    totalOriginalBytes = row.totalOriginalBytes,
                    totalCompressedBytes = row.totalCompressedBytes,
                    lastUpdatedMs = row.lastUpdatedMs,
                    driveFolderId = row.driveFolderId
                )
            }
        }

    fun observeSessionItems(sessionId: String): Flow<List<QueueItemEntity>> =
        queueDao.observeSessionItems(sessionId)

    fun observeSessionSummary(
        sessionId: String,
        cacheRootDir: File
    ): Flow<QueueSummaryState> = queueDao.observeSessionItems(sessionId).map { items ->
        val counts = items.groupingBy { QueueStatus.fromWire(it.status) }.eachCount()
        val failedEntries = items
            .filter { QueueStatus.fromWire(it.status) == QueueStatus.FAILED }
            .map {
                QueueFailedEntry(
                    hash12 = it.hash12,
                    fileName = it.outputFileName.ifBlank { it.origName },
                    errorMessage = it.errorMessage ?: "Gagal memproses/mengunggah",
                    retryCount = it.retryCount
                )
            }
        val sessionDir = File(cacheRootDir, sessionId)
        val jsonFile = File(sessionDir, "manifest.json")
        val csvFile = File(sessionDir, "manifest.csv")
        QueueSummaryState(
            sessionId = sessionId,
            totalCount = items.size,
            pendingCount = counts[QueueStatus.PENDING] ?: 0,
            compressingCount = counts[QueueStatus.COMPRESSING] ?: 0,
            readyCount = counts[QueueStatus.READY] ?: 0,
            uploadingCount = counts[QueueStatus.UPLOADING] ?: 0,
            doneCount = counts[QueueStatus.DONE] ?: 0,
            failedCount = counts[QueueStatus.FAILED] ?: 0,
            failedEntries = failedEntries,
            manifestJsonPath = jsonFile.takeIf { it.exists() }?.absolutePath,
            manifestCsvPath = csvFile.takeIf { it.exists() }?.absolutePath
        )
    }

    suspend fun enqueueItems(items: List<QueueItemEntity>): List<Long> = queueDao.insertAll(items)

    suspend fun getSessionItems(sessionId: String): List<QueueItemEntity> = queueDao.getSessionItems(sessionId)

    suspend fun getPendingOrReady(sessionId: String): List<QueueItemEntity> = queueDao.getPendingOrReady(sessionId)

    suspend fun getFailedItems(sessionId: String): List<QueueItemEntity> = queueDao.getFailedItems(sessionId)

    suspend fun findByKey(sessionId: String, hash12: String): QueueItemEntity? =
        queueDao.findByKey(sessionId, hash12)

    suspend fun findDoneDuplicate(sessionId: String, hash12: String, driveFileId: String? = null): QueueItemEntity? =
        queueDao.findDoneDuplicate(sessionId, hash12, driveFileId)

    suspend fun updateStatus(sessionId: String, hash12: String, status: QueueStatus) =
        queueDao.updateStatus(sessionId, hash12, status.wireName)

    suspend fun markReady(
        sessionId: String,
        hash12: String,
        outputFileName: String,
        localCachePath: String,
        mimeType: String,
        width: Int,
        height: Int,
        sizeKB: Double,
        compressedBytes: Long,
        dateTimeOriginal: String?,
        subSecTimeOriginal: String?,
        burstContextText: String?
    ) = queueDao.markReady(
        sessionId = sessionId,
        hash12 = hash12,
        outputFileName = outputFileName,
        localCachePath = localCachePath,
        mimeType = mimeType,
        width = width,
        height = height,
        sizeKB = sizeKB,
        compressedBytes = compressedBytes,
        dateTimeOriginal = dateTimeOriginal,
        subSecTimeOriginal = subSecTimeOriginal,
        burstContextText = burstContextText
    )

    suspend fun markDone(
        sessionId: String,
        hash12: String,
        driveFileId: String?,
        driveFolderId: String?,
        clearCachePath: Boolean
    ) = queueDao.markDone(sessionId, hash12, driveFileId, driveFolderId, clearCachePath)

    suspend fun markSkippedDuplicate(sessionId: String, hash12: String) =
        queueDao.markSkippedDuplicate(sessionId, hash12)

    suspend fun markFailed(sessionId: String, hash12: String, retryCount: Int, errorMessage: String) =
        queueDao.markFailed(sessionId, hash12, retryCount, errorMessage)

    suspend fun resetFailedForRetry(sessionId: String) = queueDao.resetFailedForRetry(sessionId)

    suspend fun clearSession(sessionId: String) = queueDao.clearSession(sessionId)

    suspend fun exportManifestFiles(sessionId: String, cacheRootDir: File): Pair<File, File> {
        val items = queueDao.getSessionItems(sessionId)
        val entries = items.map { item ->
            ManifestEntry(
                origFileName = item.outputFileName.ifBlank { item.origName },
                driveFileId = item.driveFileId,
                hash12 = item.hash12,
                dateTimeOriginal = item.dateTimeOriginal,
                subSecTimeOriginal = item.subSecTimeOriginal,
                status = item.status
            )
        }
        return ManifestExporter.writeSessionManifestFiles(
            sessionDir = File(cacheRootDir, sessionId),
            entries = entries,
            sessionId = sessionId
        )
    }
}
