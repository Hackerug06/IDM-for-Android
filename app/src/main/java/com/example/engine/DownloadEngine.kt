package com.example.engine

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.data.AppSettings
import com.example.data.DirectLinkResolver
import com.example.data.DownloadCategory
import com.example.data.DownloadDao
import com.example.data.DownloadSegmentEntity
import com.example.data.DownloadStatus
import com.example.data.DownloadTaskEntity
import com.example.data.Formatters
import com.example.data.LiveDownloadMetrics
import com.example.data.LiveSegmentState
import com.example.data.ProbeResult
import com.example.data.QueueDao
import com.example.data.SegmentDao
import com.example.data.SegmentStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

class DownloadEngine(
    private val context: Context,
    private val downloadDao: DownloadDao,
    private val segmentDao: SegmentDao,
    private val queueDao: QueueDao,
    private val settingsProvider: () -> AppSettings
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<Long, Job>()
    private val pausedIds = ConcurrentHashMap.newKeySet<Long>()

    private val client: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val _liveMetrics = MutableStateFlow<Map<Long, LiveDownloadMetrics>>(emptyMap())
    val liveMetrics: StateFlow<Map<Long, LiveDownloadMetrics>> = _liveMetrics.asStateFlow()

    private val _completedEvents = MutableSharedFlow<DownloadTaskEntity>(extraBufferCapacity = 16)
    val completedEvents: SharedFlow<DownloadTaskEntity> = _completedEvents.asSharedFlow()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    // Simple shared rate limiter window across threads
    private val limiterLock = Any()
    private var windowStartNs = System.nanoTime()
    private var windowBytes = 0L

    init {
        scope.launch {
            // Mark any interrupted tasks from previous session as PAUSED so they can resume cleanly
            val staleActive = downloadDao.getActiveTasks()
            for (task in staleActive) {
                downloadDao.updateStatus(task.id, DownloadStatus.PAUSED.name)
            }
        }
    }

    private fun buildRequestBuilder(
        url: String,
        referer: String? = null,
        userAgent: String? = null,
        cookie: String? = null,
        authHeader: String? = null
    ): Request.Builder {
        val builder = Request.Builder().url(url)
        val ua = userAgent?.takeIf { it.isNotBlank() }
            ?: "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36 VoltDM/1.0"
        builder.header("User-Agent", ua)
        builder.header("Accept", "*/*")
        if (!referer.isNullOrBlank()) builder.header("Referer", referer)
        if (!cookie.isNullOrBlank()) builder.header("Cookie", cookie)
        if (!authHeader.isNullOrBlank()) builder.header("Authorization", authHeader)
        return builder
    }

    suspend fun probeUrl(
        url: String,
        referer: String? = null,
        userAgent: String? = null,
        cookie: String? = null,
        authHeader: String? = null
    ): ProbeResult = withContext(Dispatchers.IO) {
        val rawNormalized = url.trim()
        val (normalized, wasResolved) = if (settingsProvider().autoResolveDirectLinks) {
            DirectLinkResolver.resolve(rawNormalized)
        } else {
            rawNormalized to false
        }
        if (!normalized.startsWith("http://", true) && !normalized.startsWith("https://", true)) {
            return@withContext ProbeResult(
                url = normalized,
                finalUrl = normalized,
                fileName = Formatters.extractFileName(normalized, null, null),
                totalBytes = -1L,
                mimeType = "application/octet-stream",
                category = DownloadCategory.GENERAL,
                resumeSupported = false,
                wasResolvedDirect = wasResolved,
                error = "URL must start with http:// or https://"
            )
        }
        try {
            // First try HEAD request
            val headReq = buildRequestBuilder(normalized, referer, userAgent, cookie, authHeader)
                .head()
                .build()
            client.newCall(headReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    val length = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                    val acceptRanges = resp.header("Accept-Ranges")?.contains("bytes", ignoreCase = true) == true
                    val mime = resp.header("Content-Type")?.substringBefore(';')?.trim() ?: "application/octet-stream"
                    val disp = resp.header("Content-Disposition")
                    val finalUrl = resp.request.url.toString()
                    val fileName = Formatters.extractFileName(finalUrl, disp, mime)
                    val category = DownloadCategory.fromFileNameOrMime(fileName, mime)
                    if (length > 0 && acceptRanges) {
                        return@withContext ProbeResult(
                            url = normalized,
                            finalUrl = finalUrl,
                            fileName = fileName,
                            totalBytes = length,
                            mimeType = mime,
                            category = category,
                            resumeSupported = true,
                            wasResolvedDirect = wasResolved
                        )
                    }
                    // If HEAD didn't give Accept-Ranges or size, verify with GET Range: bytes=0-0
                    val rangeCheck = probeWithRangeGet(normalized, referer, userAgent, cookie, authHeader)
                    if (rangeCheck != null) return@withContext rangeCheck.copy(wasResolvedDirect = wasResolved)
                    return@withContext ProbeResult(
                        url = normalized,
                        finalUrl = finalUrl,
                        fileName = fileName,
                        totalBytes = length,
                        mimeType = mime,
                        category = category,
                        resumeSupported = acceptRanges,
                        wasResolvedDirect = wasResolved
                    )
                }
            }
            // Fallback to GET with Range: bytes=0-0
            probeWithRangeGet(normalized, referer, userAgent, cookie, authHeader)?.copy(wasResolvedDirect = wasResolved)
                ?: ProbeResult(
                    url = normalized,
                    finalUrl = normalized,
                    fileName = Formatters.extractFileName(normalized, null, null),
                    totalBytes = -1L,
                    mimeType = "application/octet-stream",
                    category = DownloadCategory.fromFileNameOrMime(Formatters.extractFileName(normalized, null, null), null),
                    resumeSupported = false,
                    wasResolvedDirect = wasResolved,
                    error = "Could not retrieve file details"
                )
        } catch (e: Exception) {
            ProbeResult(
                url = normalized,
                finalUrl = normalized,
                fileName = Formatters.extractFileName(normalized, null, null),
                totalBytes = -1L,
                mimeType = "application/octet-stream",
                category = DownloadCategory.fromFileNameOrMime(Formatters.extractFileName(normalized, null, null), null),
                resumeSupported = false,
                error = e.localizedMessage ?: "Network probe failed"
            )
        }
    }

    private fun probeWithRangeGet(
        url: String,
        referer: String?,
        userAgent: String?,
        cookie: String?,
        authHeader: String?
    ): ProbeResult? {
        return try {
            val req = buildRequestBuilder(url, referer, userAgent, cookie, authHeader)
                .header("Range", "bytes=0-0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 206) return null
                val contentRange = resp.header("Content-Range")
                val totalFromRange = contentRange?.substringAfterLast('/')?.toLongOrNull() ?: -1L
                val length = if (totalFromRange > 0) totalFromRange else (resp.header("Content-Length")?.toLongOrNull() ?: -1L)
                val resumeSupported = resp.code == 206 || resp.header("Accept-Ranges")?.contains("bytes", ignoreCase = true) == true
                val mime = resp.header("Content-Type")?.substringBefore(';')?.trim() ?: "application/octet-stream"
                val disp = resp.header("Content-Disposition")
                val finalUrl = resp.request.url.toString()
                val fileName = Formatters.extractFileName(finalUrl, disp, mime)
                val category = DownloadCategory.fromFileNameOrMime(fileName, mime)
                ProbeResult(
                    url = url,
                    finalUrl = finalUrl,
                    fileName = fileName,
                    totalBytes = length,
                    mimeType = mime,
                    category = category,
                    resumeSupported = resumeSupported
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    fun isOnWifi(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    fun startOrResume(taskId: Long) {
        if (activeJobs.containsKey(taskId)) return
        pausedIds.remove(taskId)
        val job = scope.launch {
            try {
                executeDownload(taskId)
            } catch (_: CancellationException) {
                if (pausedIds.contains(taskId)) {
                    downloadDao.updateStatus(taskId, DownloadStatus.PAUSED.name)
                }
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Download failed"
                downloadDao.updateStatus(taskId, DownloadStatus.ERROR.name, msg)
                _liveMetrics.update { map ->
                    val prev = map[taskId]
                    if (prev != null) map + (taskId to prev.copy(status = DownloadStatus.ERROR, speedBytesPerSec = 0, errorMessage = msg))
                    else map
                }
                _toastEvents.tryEmit("Error: $msg")
            } finally {
                activeJobs.remove(taskId)
                advanceRunningQueues()
            }
        }
        activeJobs[taskId] = job
    }

    fun pause(taskId: Long) {
        pausedIds.add(taskId)
        activeJobs[taskId]?.cancel()
        activeJobs.remove(taskId)
        scope.launch {
            downloadDao.updateStatus(taskId, DownloadStatus.PAUSED.name)
            _liveMetrics.update { map ->
                val prev = map[taskId]
                if (prev != null) {
                    val pausedSegs = prev.segments.map {
                        if (it.status == SegmentStatus.COMPLETE) it
                        else it.copy(status = SegmentStatus.PAUSED, info = "Paused")
                    }
                    map + (taskId to prev.copy(status = DownloadStatus.PAUSED, speedBytesPerSec = 0, etaSeconds = -1, segments = pausedSegs))
                } else map
            }
            DownloadNotificationHelper.cancelNotification(context, taskId)
        }
    }

    fun pauseAll() {
        val ids = activeJobs.keys.toList()
        ids.forEach { pause(it) }
    }

    fun deleteTask(taskId: Long, deleteFileFromDisk: Boolean) {
        pause(taskId)
        scope.launch {
            val task = downloadDao.getById(taskId)
            if (task != null && deleteFileFromDisk) {
                FileStorageHelper.deletePublishedFile(context, task)
            } else {
                FileStorageHelper.deleteTempPartFile(context, taskId)
            }
            downloadDao.deleteById(taskId)
            _liveMetrics.update { it - taskId }
            DownloadNotificationHelper.cancelNotification(context, taskId)
        }
    }

    fun startQueue(queueId: Long) {
        scope.launch {
            queueDao.setRunning(queueId, true)
            advanceRunningQueues()
        }
    }

    fun stopQueue(queueId: Long) {
        scope.launch {
            queueDao.setRunning(queueId, false)
            val tasks = downloadDao.getByQueue(queueId)
            tasks.filter { activeJobs.containsKey(it.id) }.forEach { pause(it.id) }
        }
    }

    private suspend fun advanceRunningQueues() {
        val queues = queueDao.getAll().filter { it.isRunning }
        val settings = settingsProvider()
        for (queue in queues) {
            if ((queue.wifiOnly || settings.wifiOnly) && !isOnWifi()) continue
            val tasks = downloadDao.getByQueue(queue.id)
            val activeCount = tasks.count { activeJobs.containsKey(it.id) }
            val slots = (queue.maxConcurrent - activeCount).coerceAtLeast(0)
            if (slots > 0) {
                val candidates = tasks.filter {
                    val s = it.statusEnum
                    (s == DownloadStatus.QUEUED || s == DownloadStatus.PAUSED) && !activeJobs.containsKey(it.id)
                }.take(slots)
                candidates.forEach { startOrResume(it.id) }
            }
        }
    }

    private suspend fun executeDownload(taskId: Long) {
        val task = downloadDao.getById(taskId) ?: return
        val settings = settingsProvider()

        if (settings.wifiOnly && !isOnWifi()) {
            downloadDao.updateStatus(taskId, DownloadStatus.PAUSED.name, "Waiting for Wi-Fi connection")
            _toastEvents.tryEmit("Wi-Fi only mode is enabled")
            return
        }

        downloadDao.updateStatus(taskId, DownloadStatus.CONNECTING.name)
        updateLiveMetric(
            LiveDownloadMetrics(
                taskId = taskId,
                status = DownloadStatus.CONNECTING,
                totalBytes = task.totalBytes,
                downloadedBytes = task.downloadedBytes,
                speedBytesPerSec = 0,
                etaSeconds = -1,
                resumeSupported = task.resumeSupported,
                speedHistory = emptyList(),
                segments = emptyList()
            )
        )

        // Probe server if totalBytes unknown or first start
        val probed = if (task.totalBytes <= 0 || task.downloadedBytes == 0L) {
            probeUrl(task.url, task.referer, task.userAgent, task.cookie, task.authHeader)
        } else null

        val downloadUrl = probed?.finalUrl?.takeIf { it.isNotBlank() } ?: task.url
        val totalBytes = if (probed != null && probed.totalBytes > 0) probed.totalBytes else task.totalBytes
        val resumeSupported = probed?.resumeSupported ?: task.resumeSupported
        val mimeType = probed?.mimeType?.takeIf { it.isNotBlank() } ?: task.mimeType
        val fileName = task.fileName.ifBlank { probed?.fileName ?: "download_file" }
        val category = DownloadCategory.fromFileNameOrMime(fileName, mimeType)

        if (probed?.error != null && totalBytes <= 0 && !resumeSupported) {
            // Still try a direct GET before failing
        }

        val updatedTask = task.copy(
            url = downloadUrl,
            totalBytes = totalBytes,
            resumeSupported = resumeSupported,
            mimeType = mimeType,
            fileName = fileName,
            category = category.name,
            status = DownloadStatus.DOWNLOADING.name
        )
        downloadDao.update(updatedTask)

        val tempFile = FileStorageHelper.getTempPartFile(context, taskId)
        val existingSegments = segmentDao.getSegments(taskId)
        val targetConnections = if (resumeSupported && totalBytes > 128 * 1024L) {
            task.connectionsCount.coerceIn(1, 32)
        } else {
            1
        }

        val segments: List<DownloadSegmentEntity> = when {
            existingSegments.isNotEmpty() && resumeSupported && totalBytes > 0 && tempFile.exists() -> existingSegments
            resumeSupported && totalBytes > 0 -> {
                if (!tempFile.exists()) {
                    tempFile.createNewFile()
                }
                RandomAccessFile(tempFile, "rw").use { raf ->
                    raf.setLength(totalBytes)
                }
                segmentDao.deleteForDownload(taskId)
                val partSize = totalBytes / targetConnections
                val created = (0 until targetConnections).map { idx ->
                    val start = idx * partSize
                    val end = if (idx == targetConnections - 1) totalBytes - 1 else (start + partSize - 1)
                    DownloadSegmentEntity(
                        downloadId = taskId,
                        segmentIndex = idx,
                        startByte = start,
                        endByte = end,
                        downloadedBytes = 0L,
                        status = SegmentStatus.CONNECTING.name,
                        statusMessage = "Send GET..."
                    )
                }
                segmentDao.insertAll(created)
                segmentDao.getSegments(taskId)
            }
            else -> {
                if (tempFile.exists()) tempFile.delete()
                tempFile.createNewFile()
                segmentDao.deleteForDownload(taskId)
                val single = listOf(
                    DownloadSegmentEntity(
                        downloadId = taskId,
                        segmentIndex = 0,
                        startByte = 0L,
                        endByte = if (totalBytes > 0) totalBytes - 1 else -1L,
                        downloadedBytes = 0L,
                        status = SegmentStatus.CONNECTING.name,
                        statusMessage = "Send GET..."
                    )
                )
                segmentDao.insertAll(single)
                segmentDao.getSegments(taskId)
            }
        }

        // Thread-safe live segment state array
        val segStates = ConcurrentHashMap<Int, LiveSegmentState>()
        val segBytes = ConcurrentHashMap<Int, AtomicLong>()
        segments.forEach { seg ->
            segBytes[seg.segmentIndex] = AtomicLong(seg.downloadedBytes)
            segStates[seg.segmentIndex] = LiveSegmentState(
                index = seg.segmentIndex,
                startByte = seg.startByte,
                endByte = seg.endByte,
                downloadedBytes = seg.downloadedBytes,
                status = if (seg.endByte > 0 && seg.downloadedBytes >= (seg.endByte - seg.startByte + 1)) SegmentStatus.COMPLETE else SegmentStatus.CONNECTING,
                info = if (seg.endByte > 0 && seg.downloadedBytes >= (seg.endByte - seg.startByte + 1)) "Complete" else "Connecting..."
            )
        }

        val speedHistory = mutableListOf<Float>()
        val startDownloaded = segBytes.values.sumOf { it.get() }
        var lastDownloaded = startDownloaded
        var lastTickNs = System.nanoTime()
        var currentSpeed = 0L
        var lastDbFlushMs = 0L

        val tickerJob = scope.launch {
            while (isActive) {
                delay(250)
                val nowNs = System.nanoTime()
                val elapsedSec = ((nowNs - lastTickNs).coerceAtLeast(1L)) / 1_000_000_000.0
                val totalDown = segBytes.values.sumOf { it.get() }
                val delta = (totalDown - lastDownloaded).coerceAtLeast(0L)
                val instantSpeed = (delta / elapsedSec).toLong()
                currentSpeed = if (currentSpeed == 0L) instantSpeed else ((currentSpeed * 0.45) + (instantSpeed * 0.55)).toLong()
                lastDownloaded = totalDown
                lastTickNs = nowNs

                val eta = if (totalBytes > 0 && currentSpeed > 0) ((totalBytes - totalDown).coerceAtLeast(0L) / currentSpeed) else -1L
                speedHistory.add(currentSpeed / 1024f) // KB/s
                if (speedHistory.size > 36) speedHistory.removeAt(0)

                val sortedSegs = segStates.values.sortedBy { it.index }.map { st ->
                    val b = segBytes[st.index]?.get() ?: st.downloadedBytes
                    st.copy(downloadedBytes = b)
                }

                updateLiveMetric(
                    LiveDownloadMetrics(
                        taskId = taskId,
                        status = DownloadStatus.DOWNLOADING,
                        totalBytes = totalBytes,
                        downloadedBytes = totalDown,
                        speedBytesPerSec = currentSpeed,
                        etaSeconds = eta,
                        resumeSupported = resumeSupported,
                        speedHistory = speedHistory.toList(),
                        segments = sortedSegs
                    )
                )

                val nowMs = System.currentTimeMillis()
                if (nowMs - lastDbFlushMs >= 900) {
                    lastDbFlushMs = nowMs
                    downloadDao.updateProgress(
                        id = taskId,
                        status = DownloadStatus.DOWNLOADING.name,
                        downloadedBytes = totalDown,
                        totalBytes = totalBytes,
                        speed = currentSpeed,
                        eta = eta,
                        resumeSupported = resumeSupported,
                        error = null
                    )
                    sortedSegs.forEach { s ->
                        segmentDao.updateSegment(
                            downloadId = taskId,
                            index = s.index,
                            downloadedBytes = s.downloadedBytes,
                            status = s.status.name,
                            message = s.info
                        )
                    }
                    DownloadNotificationHelper.notifyProgress(
                        context = context,
                        taskId = taskId,
                        fileName = fileName,
                        downloaded = totalDown,
                        total = totalBytes,
                        speed = currentSpeed
                    )
                }
            }
        }

        try {
            coroutineScope {
                val jobs = segments.map { seg ->
                    async(Dispatchers.IO) {
                        val expectedLen = if (seg.endByte >= seg.startByte && seg.endByte >= 0) seg.endByte - seg.startByte + 1 else -1L
                        val already = segBytes[seg.segmentIndex]?.get() ?: 0L
                        if (expectedLen > 0 && already >= expectedLen) {
                            segStates[seg.segmentIndex] = segStates[seg.segmentIndex]!!.copy(
                                status = SegmentStatus.COMPLETE,
                                info = "Complete"
                            )
                            return@async
                        }

                        var attempt = 0
                        val maxRetries = settingsProvider().autoRetryCount.coerceAtLeast(1)
                        var done = false
                        var lastError: Exception? = null

                        while (!done && attempt <= maxRetries && isActive) {
                            try {
                                val currentAlready = segBytes[seg.segmentIndex]?.get() ?: 0L
                                val reqBuilder = buildRequestBuilder(
                                    url = downloadUrl,
                                    referer = task.referer,
                                    userAgent = task.userAgent,
                                    cookie = task.cookie,
                                    authHeader = task.authHeader
                                )
                                if (resumeSupported && seg.endByte >= seg.startByte && seg.endByte >= 0) {
                                    val rangeStart = seg.startByte + currentAlready
                                    reqBuilder.header("Range", "bytes=$rangeStart-${seg.endByte}")
                                }

                                segStates[seg.segmentIndex] = segStates[seg.segmentIndex]!!.copy(
                                    status = SegmentStatus.CONNECTING,
                                    info = if (attempt == 0) "Send GET..." else "Retry #$attempt..."
                                )

                                client.newCall(reqBuilder.build()).execute().use { resp ->
                                    if (!resp.isSuccessful && resp.code != 206) {
                                        throw IOException("HTTP ${resp.code}: ${resp.message}")
                                    }
                                    val body = resp.body ?: throw IOException("Empty response body")
                                    val statusLabel = if (resp.code == 206) "HTTP 206 • Receiving data..." else "HTTP 200 • Receiving data..."
                                    segStates[seg.segmentIndex] = segStates[seg.segmentIndex]!!.copy(
                                        status = SegmentStatus.RECEIVING,
                                        info = statusLabel
                                    )

                                    RandomAccessFile(tempFile, "rw").use { raf ->
                                        val seekPos = if (resumeSupported && seg.startByte >= 0) {
                                            seg.startByte + currentAlready
                                        } else {
                                            0L
                                        }
                                        if (!resumeSupported && seg.segmentIndex == 0) {
                                            segBytes[0]?.set(0L)
                                        }
                                        raf.seek(seekPos)
                                        val input = body.byteStream()
                                        val buffer = ByteArray(16 * 1024)
                                        while (isActive) {
                                            val read = input.read(buffer)
                                            if (read == -1) break
                                            raf.write(buffer, 0, read)
                                            val newSegTotal = segBytes[seg.segmentIndex]?.addAndGet(read.toLong()) ?: read.toLong()
                                            applySpeedLimit(task.id, read)
                                            if (expectedLen > 0 && newSegTotal >= expectedLen) break
                                        }
                                    }
                                }

                                segStates[seg.segmentIndex] = segStates[seg.segmentIndex]!!.copy(
                                    status = SegmentStatus.COMPLETE,
                                    info = "Complete"
                                )
                                segmentDao.updateSegment(
                                    downloadId = taskId,
                                    index = seg.segmentIndex,
                                    downloadedBytes = segBytes[seg.segmentIndex]?.get() ?: 0L,
                                    status = SegmentStatus.COMPLETE.name,
                                    message = "Complete"
                                )
                                done = true
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (e: Exception) {
                                lastError = e
                                attempt++
                                segStates[seg.segmentIndex] = segStates[seg.segmentIndex]!!.copy(
                                    status = SegmentStatus.ERROR,
                                    info = "Retrying ($attempt/$maxRetries)..."
                                )
                                if (attempt <= maxRetries) {
                                    delay(900L * attempt)
                                }
                            }
                        }

                        if (!done && lastError != null) {
                            throw lastError
                        }
                    }
                }
                jobs.awaitAll()
            }
        } finally {
            tickerJob.cancel()
        }

        // Persist final segment counts and publish to Downloads/VoltDM
        val finalSize = tempFile.length()
        updateLiveMetric(
            LiveDownloadMetrics(
                taskId = taskId,
                status = DownloadStatus.MERGING,
                totalBytes = finalSize,
                downloadedBytes = finalSize,
                speedBytesPerSec = 0,
                etaSeconds = 0,
                resumeSupported = resumeSupported,
                speedHistory = speedHistory.toList(),
                segments = segStates.values.sortedBy { it.index }
            )
        )
        downloadDao.updateStatus(taskId, DownloadStatus.MERGING.name)

        val saved = FileStorageHelper.publishCompletedFile(
            context = context,
            tempFile = tempFile,
            fileName = fileName,
            mimeType = mimeType,
            category = category
        )

        downloadDao.markCompleted(
            id = taskId,
            finalBytes = finalSize,
            savePath = saved.savePath,
            contentUri = saved.contentUri
        )

        val completedTask = downloadDao.getById(taskId)
        if (completedTask != null) {
            updateLiveMetric(
                LiveDownloadMetrics(
                    taskId = taskId,
                    status = DownloadStatus.COMPLETED,
                    totalBytes = finalSize,
                    downloadedBytes = finalSize,
                    speedBytesPerSec = 0,
                    etaSeconds = 0,
                    resumeSupported = resumeSupported,
                    speedHistory = speedHistory.toList(),
                    segments = segStates.values.sortedBy { it.index }.map {
                        it.copy(status = SegmentStatus.COMPLETE, info = "Complete")
                    }
                )
            )
            DownloadNotificationHelper.notifyComplete(
                context = context,
                taskId = taskId,
                fileName = completedTask.fileName,
                totalBytes = finalSize,
                vibrate = settingsProvider().completionSound
            )
            _completedEvents.tryEmit(completedTask)
            if (completedTask.openOnComplete || settingsProvider().autoOpenOnComplete) {
                FileStorageHelper.openFile(context, completedTask)
            }
        }
    }

    private suspend fun applySpeedLimit(taskId: Long, bytesRead: Int) {
        val globalSettings = settingsProvider()
        val taskLimit = downloadDao.getById(taskId)?.speedLimitBytesPerSec ?: 0L
        val globalLimit = if (globalSettings.speedLimitEnabled) globalSettings.speedLimitKbps * 1024L else 0L
        val effectiveLimit = when {
            taskLimit > 0 && globalLimit > 0 -> minOf(taskLimit, globalLimit)
            taskLimit > 0 -> taskLimit
            globalLimit > 0 -> globalLimit
            else -> 0L
        }
        if (effectiveLimit <= 0L) return

        var sleepMs = 0L
        synchronized(limiterLock) {
            val now = System.nanoTime()
            val elapsedMs = (now - windowStartNs) / 1_000_000L
            if (elapsedMs >= 500L) {
                windowStartNs = now
                windowBytes = 0L
            }
            windowBytes += bytesRead
            val allowedInElapsed = (effectiveLimit * elapsedMs.coerceAtLeast(1L)) / 1000L
            if (windowBytes > allowedInElapsed) {
                val excess = windowBytes - allowedInElapsed
                sleepMs = ((excess * 1000L) / effectiveLimit).coerceIn(1L, 400L)
            }
        }
        if (sleepMs > 0) {
            delay(sleepMs)
        }
    }

    private fun updateLiveMetric(metric: LiveDownloadMetrics) {
        _liveMetrics.update { it + (metric.taskId to metric) }
    }
}
