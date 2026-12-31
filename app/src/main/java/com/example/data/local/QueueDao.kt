package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class SessionHistoryRow(
    val sessionId: String,
    val totalCount: Int,
    val doneCount: Int,
    val failedCount: Int,
    val totalOriginalBytes: Long,
    val totalCompressedBytes: Long,
    val lastUpdatedMs: Long,
    val driveFolderId: String?
)

@Dao
interface QueueDao {

    @Query("SELECT * FROM upload_queue WHERE sessionId = :sessionId ORDER BY sequenceIndex ASC, hash12 ASC")
    fun observeSessionItems(sessionId: String): Flow<List<QueueItemEntity>>

    @Query("SELECT sessionId FROM upload_queue ORDER BY updatedAtMs DESC LIMIT 1")
    fun observeLatestSessionId(): Flow<String?>

    @Query(
        "SELECT sessionId, " +
            "COUNT(*) AS totalCount, " +
            "SUM(CASE WHEN status = 'done' THEN 1 ELSE 0 END) AS doneCount, " +
            "SUM(CASE WHEN status = 'failed' THEN 1 ELSE 0 END) AS failedCount, " +
            "COALESCE(SUM(originalBytes), 0) AS totalOriginalBytes, " +
            "COALESCE(SUM(compressedBytes), 0) AS totalCompressedBytes, " +
            "MAX(updatedAtMs) AS lastUpdatedMs, " +
            "MAX(driveFolderId) AS driveFolderId " +
            "FROM upload_queue " +
            "GROUP BY sessionId " +
            "ORDER BY lastUpdatedMs DESC " +
            "LIMIT 20"
    )
    fun observeSessionHistory(): Flow<List<SessionHistoryRow>>

    @Query("SELECT * FROM upload_queue WHERE sessionId = :sessionId ORDER BY sequenceIndex ASC, hash12 ASC")
    suspend fun getSessionItems(sessionId: String): List<QueueItemEntity>

    @Query("SELECT * FROM upload_queue WHERE sessionId = :sessionId AND status IN ('pending', 'ready') ORDER BY sequenceIndex ASC, hash12 ASC")
    suspend fun getPendingOrReady(sessionId: String): List<QueueItemEntity>

    @Query("SELECT * FROM upload_queue WHERE sessionId = :sessionId AND status = 'failed' ORDER BY sequenceIndex ASC, hash12 ASC")
    suspend fun getFailedItems(sessionId: String): List<QueueItemEntity>

    @Query("SELECT * FROM upload_queue WHERE sessionId = :sessionId AND hash12 = :hash12 LIMIT 1")
    suspend fun findByKey(sessionId: String, hash12: String): QueueItemEntity?

    /**
     * Duplicate check strictly by hash12 and driveFileId (never by filename alone).
     */
    @Query(
        "SELECT * FROM upload_queue WHERE sessionId = :sessionId AND status = 'done' " +
            "AND ((:hash12 != '' AND hash12 = :hash12) " +
            "OR (:driveFileId IS NOT NULL AND :driveFileId != '' AND driveFileId = :driveFileId)) " +
            "LIMIT 1"
    )
    suspend fun findDoneDuplicate(
        sessionId: String,
        hash12: String,
        driveFileId: String? = null
    ): QueueItemEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(items: List<QueueItemEntity>): List<Long>

    @Query("UPDATE upload_queue SET status = :status, updatedAtMs = :updatedAtMs WHERE sessionId = :sessionId AND hash12 = :hash12")
    suspend fun updateStatus(
        sessionId: String,
        hash12: String,
        status: String,
        updatedAtMs: Long = System.currentTimeMillis()
    )

    @Query(
        "UPDATE upload_queue SET status = 'ready', outputFileName = :outputFileName, localCachePath = :localCachePath, " +
            "mimeType = :mimeType, width = :width, height = :height, sizeKB = :sizeKB, compressedBytes = :compressedBytes, " +
            "dateTimeOriginal = :dateTimeOriginal, subSecTimeOriginal = :subSecTimeOriginal, " +
            "burstContextText = :burstContextText, errorMessage = NULL, updatedAtMs = :updatedAtMs " +
            "WHERE sessionId = :sessionId AND hash12 = :hash12"
    )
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
        burstContextText: String?,
        updatedAtMs: Long = System.currentTimeMillis()
    )

    @Query(
        "UPDATE upload_queue SET status = 'done', driveFileId = :driveFileId, driveFolderId = :driveFolderId, " +
            "errorMessage = NULL, localCachePath = CASE WHEN :clearCachePath THEN NULL ELSE localCachePath END, " +
            "updatedAtMs = :updatedAtMs WHERE sessionId = :sessionId AND hash12 = :hash12"
    )
    suspend fun markDone(
        sessionId: String,
        hash12: String,
        driveFileId: String?,
        driveFolderId: String?,
        clearCachePath: Boolean,
        updatedAtMs: Long = System.currentTimeMillis()
    )

    @Query(
        "UPDATE upload_queue SET status = 'done', errorMessage = :note, updatedAtMs = :updatedAtMs " +
            "WHERE sessionId = :sessionId AND hash12 = :hash12"
    )
    suspend fun markSkippedDuplicate(
        sessionId: String,
        hash12: String,
        note: String = "Dilewati (duplikat hash12/driveFileId sudah done)",
        updatedAtMs: Long = System.currentTimeMillis()
    )

    @Query(
        "UPDATE upload_queue SET status = 'failed', retryCount = :retryCount, errorMessage = :errorMessage, " +
            "updatedAtMs = :updatedAtMs WHERE sessionId = :sessionId AND hash12 = :hash12"
    )
    suspend fun markFailed(
        sessionId: String,
        hash12: String,
        retryCount: Int,
        errorMessage: String,
        updatedAtMs: Long = System.currentTimeMillis()
    )

    @Query(
        "UPDATE upload_queue SET status = CASE WHEN localCachePath IS NOT NULL AND localCachePath != '' THEN 'ready' ELSE 'pending' END, " +
            "retryCount = 0, errorMessage = NULL, updatedAtMs = :updatedAtMs WHERE sessionId = :sessionId AND status = 'failed'"
    )
    suspend fun resetFailedForRetry(sessionId: String, updatedAtMs: Long = System.currentTimeMillis())

    @Query("DELETE FROM upload_queue WHERE sessionId = :sessionId")
    suspend fun clearSession(sessionId: String)
}
