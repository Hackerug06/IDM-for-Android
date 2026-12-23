package com.example.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "download_queues")
data class DownloadQueueEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val maxConcurrent: Int = 3,
    val scheduleEnabled: Boolean = false,
    val startHour: Int = 2,
    val startMinute: Int = 0,
    val stopHour: Int = 6,
    val stopMinute: Int = 0,
    val wifiOnly: Boolean = false,
    val retryCount: Int = 3,
    val isRunning: Boolean = false,
    val isSystemQueue: Boolean = false
)

@Entity(tableName = "downloads")
data class DownloadTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val referer: String? = null,
    val userAgent: String? = null,
    val cookie: String? = null,
    val authHeader: String? = null,
    val fileName: String,
    val category: String = DownloadCategory.GENERAL.name,
    val totalBytes: Long = -1L,
    val downloadedBytes: Long = 0L,
    val resumeSupported: Boolean = false,
    val status: String = DownloadStatus.QUEUED.name,
    val errorMessage: String? = null,
    val speedBytesPerSec: Long = 0L,
    val etaSeconds: Long = -1L,
    val connectionsCount: Int = 8,
    val speedLimitBytesPerSec: Long = 0L, // 0 = unlimited / follow global
    val queueId: Long = 1L,
    val savePath: String = "",
    val contentUri: String? = null,
    val mimeType: String = "application/octet-stream",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
    val openOnComplete: Boolean = false,
    val showCompleteDialog: Boolean = true
) {
    val categoryEnum: DownloadCategory
        get() = runCatching { DownloadCategory.valueOf(category) }.getOrDefault(DownloadCategory.GENERAL)

    val statusEnum: DownloadStatus
        get() = runCatching { DownloadStatus.valueOf(status) }.getOrDefault(DownloadStatus.QUEUED)

    val progressFraction: Float
        get() = if (totalBytes > 0) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else if (statusEnum == DownloadStatus.COMPLETED) 1f else 0f
}

@Entity(
    tableName = "download_segments",
    foreignKeys = [
        ForeignKey(
            entity = DownloadTaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["downloadId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("downloadId")]
)
data class DownloadSegmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val downloadId: Long,
    val segmentIndex: Int,
    val startByte: Long,
    val endByte: Long,
    val downloadedBytes: Long = 0L,
    val status: String = SegmentStatus.IDLE.name,
    val statusMessage: String = "Waiting"
)
