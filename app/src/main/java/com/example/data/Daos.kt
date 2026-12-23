package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DownloadTaskEntity>>

    @Query("SELECT * FROM downloads WHERE id = :id")
    fun observeById(id: Long): Flow<DownloadTaskEntity?>

    @Query("SELECT * FROM downloads WHERE id = :id")
    suspend fun getById(id: Long): DownloadTaskEntity?

    @Query("SELECT * FROM downloads WHERE url = :url LIMIT 1")
    suspend fun findByUrl(url: String): DownloadTaskEntity?

    @Query("SELECT * FROM downloads WHERE queueId = :queueId ORDER BY createdAt ASC")
    suspend fun getByQueue(queueId: Long): List<DownloadTaskEntity>

    @Query("SELECT * FROM downloads WHERE status IN ('DOWNLOADING', 'CONNECTING', 'MERGING')")
    suspend fun getActiveTasks(): List<DownloadTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: DownloadTaskEntity): Long

    @Update
    suspend fun update(task: DownloadTaskEntity)

    @Query(
        "UPDATE downloads SET status = :status, downloadedBytes = :downloadedBytes, " +
            "totalBytes = :totalBytes, speedBytesPerSec = :speed, etaSeconds = :eta, " +
            "resumeSupported = :resumeSupported, errorMessage = :error, updatedAt = :updatedAt " +
            "WHERE id = :id"
    )
    suspend fun updateProgress(
        id: Long,
        status: String,
        downloadedBytes: Long,
        totalBytes: Long,
        speed: Long,
        eta: Long,
        resumeSupported: Boolean,
        error: String?,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE downloads SET status = :status, speedBytesPerSec = 0, etaSeconds = -1, errorMessage = :error, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String, error: String? = null, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE downloads SET speedLimitBytesPerSec = :limitBytesPerSec WHERE id = :id")
    suspend fun updateSpeedLimit(id: Long, limitBytesPerSec: Long)

    @Query("UPDATE downloads SET openOnComplete = :openOnComplete, showCompleteDialog = :showCompleteDialog WHERE id = :id")
    suspend fun updateCompletionOptions(id: Long, openOnComplete: Boolean, showCompleteDialog: Boolean)

    @Query("UPDATE downloads SET url = :newUrl, status = 'PAUSED', errorMessage = NULL, updatedAt = :updatedAt WHERE id = :id")
    suspend fun refreshUrl(id: Long, newUrl: String, updatedAt: Long = System.currentTimeMillis())

    @Query(
        "UPDATE downloads SET status = 'COMPLETED', downloadedBytes = :finalBytes, totalBytes = :finalBytes, " +
            "speedBytesPerSec = 0, etaSeconds = 0, savePath = :savePath, contentUri = :contentUri, " +
            "errorMessage = NULL, completedAt = :completedAt, updatedAt = :completedAt WHERE id = :id"
    )
    suspend fun markCompleted(
        id: Long,
        finalBytes: Long,
        savePath: String,
        contentUri: String?,
        completedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE downloads SET queueId = :queueId WHERE id = :id")
    suspend fun moveToQueue(id: Long, queueId: Long)

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM downloads WHERE status = 'COMPLETED'")
    suspend fun clearCompleted()
}

@Dao
interface SegmentDao {
    @Query("SELECT * FROM download_segments WHERE downloadId = :downloadId ORDER BY segmentIndex ASC")
    fun observeSegments(downloadId: Long): Flow<List<DownloadSegmentEntity>>

    @Query("SELECT * FROM download_segments WHERE downloadId = :downloadId ORDER BY segmentIndex ASC")
    suspend fun getSegments(downloadId: Long): List<DownloadSegmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(segments: List<DownloadSegmentEntity>)

    @Query(
        "UPDATE download_segments SET downloadedBytes = :downloadedBytes, status = :status, statusMessage = :message " +
            "WHERE downloadId = :downloadId AND segmentIndex = :index"
    )
    suspend fun updateSegment(
        downloadId: Long,
        index: Int,
        downloadedBytes: Long,
        status: String,
        message: String
    )

    @Query("DELETE FROM download_segments WHERE downloadId = :downloadId")
    suspend fun deleteForDownload(downloadId: Long)
}

@Dao
interface QueueDao {
    @Query("SELECT * FROM download_queues ORDER BY id ASC")
    fun observeAll(): Flow<List<DownloadQueueEntity>>

    @Query("SELECT * FROM download_queues ORDER BY id ASC")
    suspend fun getAll(): List<DownloadQueueEntity>

    @Query("SELECT * FROM download_queues WHERE id = :id")
    suspend fun getById(id: Long): DownloadQueueEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(queue: DownloadQueueEntity): Long

    @Update
    suspend fun update(queue: DownloadQueueEntity)

    @Query("UPDATE download_queues SET isRunning = :running WHERE id = :id")
    suspend fun setRunning(id: Long, running: Boolean)

    @Query("DELETE FROM download_queues WHERE id = :id AND isSystemQueue = 0")
    suspend fun deleteById(id: Long)
}
