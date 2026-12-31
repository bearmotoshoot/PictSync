package com.example.data.local

import androidx.room.Entity
import androidx.room.Index

@Entity(
    tableName = "upload_queue",
    primaryKeys = ["sessionId", "hash12"],
    indices = [
        Index(value = ["sessionId", "status"]),
        Index(value = ["sessionId", "driveFileId"])
    ]
)
data class QueueItemEntity(
    val sessionId: String,
    val hash12: String,
    val sequenceIndex: Int,
    val sourceUri: String,
    val origName: String,
    val outputFileName: String = "",
    val localCachePath: String? = null,
    val mimeType: String = "image/jpeg",
    val width: Int = 0,
    val height: Int = 0,
    val sizeKB: Double = 0.0,
    val originalBytes: Long = 0L,
    val compressedBytes: Long = 0L,
    val dateTimeOriginal: String? = null,
    val subSecTimeOriginal: String? = null,
    val lastModifiedMs: Long? = null,
    /** One of: pending, compressing, ready, uploading, done, failed */
    val status: String = "pending",
    val retryCount: Int = 0,
    val errorMessage: String? = null,
    val driveFileId: String? = null,
    val driveFolderId: String? = null,
    val burstContextText: String? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
)
