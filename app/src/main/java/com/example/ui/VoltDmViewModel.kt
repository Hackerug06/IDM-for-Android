package com.example.ui

import android.app.Application
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.VoltDmApp
import com.example.data.AppSettings
import com.example.data.BatchUrlGenerator
import com.example.data.CaptureCandidate
import com.example.data.DirectLinkResolver
import com.example.data.DownloadCategory
import com.example.data.DownloadFilter
import com.example.data.DownloadQueueEntity
import com.example.data.DownloadSegmentEntity
import com.example.data.DownloadSort
import com.example.data.DownloadStatus
import com.example.data.DownloadTaskEntity
import com.example.data.Formatters
import com.example.data.LiveDownloadMetrics
import com.example.data.ThemeMode
import com.example.engine.FileStorageHelper
import com.example.service.FloatingWindowService
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppTab(val label: String) {
    DOWNLOADS("Downloads"),
    QUEUES("Queues"),
    CAPTURE("Capture")
}

class VoltDmViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as VoltDmApp
    private val downloadDao = app.database.downloadDao()
    private val segmentDao = app.database.segmentDao()
    private val queueDao = app.database.queueDao()
    private val settingsRepo = app.settingsRepository
    private val engine = app.downloadEngine

    val settings: StateFlow<AppSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val allDownloads: StateFlow<List<DownloadTaskEntity>> = downloadDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val queues: StateFlow<List<DownloadQueueEntity>> = queueDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val liveMetrics: StateFlow<Map<Long, LiveDownloadMetrics>> = engine.liveMetrics
    val isFloatingServiceRunning: StateFlow<Boolean> = FloatingWindowService.isRunning

    private val _currentTab = MutableStateFlow(AppTab.DOWNLOADS)
    val currentTab: StateFlow<AppTab> = _currentTab.asStateFlow()

    private val _activeFilter = MutableStateFlow(DownloadFilter.ALL)
    val activeFilter: StateFlow<DownloadFilter> = _activeFilter.asStateFlow()

    private val _sortMode = MutableStateFlow(DownloadSort.NEWEST)
    val sortMode: StateFlow<DownloadSort> = _sortMode.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedTaskId = MutableStateFlow<Long?>(null)
    val selectedTaskId: StateFlow<Long?> = _selectedTaskId.asStateFlow()

    // Modals & IDM Popups
    private val _progressDialogTaskId = MutableStateFlow<Long?>(null)
    val progressDialogTaskId: StateFlow<Long?> = _progressDialogTaskId.asStateFlow()

    private val _showAddUrlDialog = MutableStateFlow(false)
    val showAddUrlDialog: StateFlow<Boolean> = _showAddUrlDialog.asStateFlow()

    private val _showOptionsDialog = MutableStateFlow(false)
    val showOptionsDialog: StateFlow<Boolean> = _showOptionsDialog.asStateFlow()

    private val _captureCandidate = MutableStateFlow<CaptureCandidate?>(null)
    val captureCandidate: StateFlow<CaptureCandidate?> = _captureCandidate.asStateFlow()

    private val _completedDialogTask = MutableStateFlow<DownloadTaskEntity?>(null)
    val completedDialogTask: StateFlow<DownloadTaskEntity?> = _completedDialogTask.asStateFlow()

    private val _refreshUrlTask = MutableStateFlow<DownloadTaskEntity?>(null)
    val refreshUrlTask: StateFlow<DownloadTaskEntity?> = _refreshUrlTask.asStateFlow()

    private val _deleteConfirmTask = MutableStateFlow<DownloadTaskEntity?>(null)
    val deleteConfirmTask: StateFlow<DownloadTaskEntity?> = _deleteConfirmTask.asStateFlow()

    // In-app interactive floating window preview (always accessible inside app!)
    private val _inAppFloatVisible = MutableStateFlow(false)
    val inAppFloatVisible: StateFlow<Boolean> = _inAppFloatVisible.asStateFlow()

    private val _inAppFloatExpanded = MutableStateFlow(false)
    val inAppFloatExpanded: StateFlow<Boolean> = _inAppFloatExpanded.asStateFlow()

    private var lastClipboardUrl: String? = null

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    val filteredDownloads: StateFlow<List<DownloadTaskEntity>> = combine(
        allDownloads,
        activeFilter,
        sortMode,
        searchQuery,
        liveMetrics
    ) { tasks, filter, sort, query, metrics ->
        val filtered = tasks.filter { task ->
            val effectiveStatus = metrics[task.id]?.status ?: task.statusEnum
            val matchesFilter = when (filter) {
                DownloadFilter.ALL -> true
                DownloadFilter.UNFINISHED -> effectiveStatus != DownloadStatus.COMPLETED
                DownloadFilter.FINISHED -> effectiveStatus == DownloadStatus.COMPLETED
                DownloadFilter.COMPRESSED -> task.categoryEnum == DownloadCategory.COMPRESSED
                DownloadFilter.DOCUMENTS -> task.categoryEnum == DownloadCategory.DOCUMENTS
                DownloadFilter.MUSIC -> task.categoryEnum == DownloadCategory.MUSIC
                DownloadFilter.PROGRAMS -> task.categoryEnum == DownloadCategory.PROGRAMS
                DownloadFilter.VIDEO -> task.categoryEnum == DownloadCategory.VIDEO
                DownloadFilter.GENERAL -> task.categoryEnum == DownloadCategory.GENERAL
            }
            val matchesQuery = query.isBlank() ||
                task.fileName.contains(query, ignoreCase = true) ||
                task.url.contains(query, ignoreCase = true)
            matchesFilter && matchesQuery
        }
        when (sort) {
            DownloadSort.NEWEST -> filtered.sortedByDescending { it.createdAt }
            DownloadSort.NAME -> filtered.sortedBy { it.fileName.lowercase() }
            DownloadSort.SIZE -> filtered.sortedByDescending { metrics[it.id]?.totalBytes ?: it.totalBytes }
            DownloadSort.PROGRESS -> filtered.sortedByDescending {
                val m = metrics[it.id]
                val t = m?.totalBytes ?: it.totalBytes
                val d = m?.downloadedBytes ?: it.downloadedBytes
                if (t > 0) d.toFloat() / t.toFloat() else if (it.statusEnum == DownloadStatus.COMPLETED) 1f else 0f
            }
            DownloadSort.SPEED -> filtered.sortedByDescending { metrics[it.id]?.speedBytesPerSec ?: it.speedBytesPerSec }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            engine.completedEvents.collect { task ->
                if (task.showCompleteDialog && settings.value.showCompleteDialog) {
                    _completedDialogTask.value = task
                }
            }
        }
        viewModelScope.launch {
            engine.toastEvents.collect { msg ->
                _messages.tryEmit(msg)
            }
        }
    }

    fun observeSegments(taskId: Long): Flow<List<DownloadSegmentEntity>> =
        segmentDao.observeSegments(taskId)

    fun selectTab(tab: AppTab) {
        _currentTab.value = tab
    }

    fun setFilter(filter: DownloadFilter) {
        _activeFilter.value = filter
    }

    fun setSortMode(sort: DownloadSort) {
        _sortMode.value = sort
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectTask(taskId: Long?) {
        _selectedTaskId.value = taskId
    }

    fun openProgressDialog(taskId: Long) {
        _selectedTaskId.value = taskId
        _progressDialogTaskId.value = taskId
    }

    fun closeProgressDialog() {
        _progressDialogTaskId.value = null
    }

    fun openAddUrlDialog() {
        _showAddUrlDialog.value = true
    }

    fun closeAddUrlDialog() {
        _showAddUrlDialog.value = false
    }

    fun openOptionsDialog() {
        _showOptionsDialog.value = true
    }

    fun closeOptionsDialog() {
        _showOptionsDialog.value = false
    }

    fun dismissCompleteDialog() {
        _completedDialogTask.value = null
    }

    fun openRefreshUrlDialog(task: DownloadTaskEntity) {
        _refreshUrlTask.value = task
    }

    fun dismissRefreshUrlDialog() {
        _refreshUrlTask.value = null
    }

    fun requestDeleteTask(task: DownloadTaskEntity) {
        _deleteConfirmTask.value = task
    }

    fun dismissDeleteConfirm() {
        _deleteConfirmTask.value = null
    }

    fun dismissCaptureDialog() {
        _captureCandidate.value = null
    }

    fun toggleInAppFloat(show: Boolean? = null) {
        val next = show ?: !_inAppFloatVisible.value
        _inAppFloatVisible.value = next
        if (!next) _inAppFloatExpanded.value = false
    }

    fun setInAppFloatExpanded(expanded: Boolean) {
        _inAppFloatExpanded.value = expanded
    }

    fun toggleSystemFloatingService(context: Context) {
        if (FloatingWindowService.isRunning.value) {
            FloatingWindowService.stop(context)
            _inAppFloatVisible.value = false
            updateSettings { it.copy(showFloatingBubble = false) }
            _messages.tryEmit("Floating capture window stopped")
        } else {
            if (FloatingWindowService.canDrawOverlays(context)) {
                FloatingWindowService.start(context)
                _inAppFloatVisible.value = false
                updateSettings { it.copy(showFloatingBubble = true) }
                _messages.tryEmit("Floating capture window is now active over all apps")
            } else {
                // Turn on in-app preview while guiding user to grant system overlay permission
                _inAppFloatVisible.value = true
                _inAppFloatExpanded.value = true
                _messages.tryEmit("In-app float enabled. Grant 'Display over other apps' in Capture tab to float over browsers.")
            }
        }
    }

    fun presentCapturedUrl(
        url: String,
        sourceLabel: String = "Browser Capture",
        referer: String? = null,
        userAgent: String? = null,
        cookie: String? = null,
        mimeType: String? = null,
        knownSize: Long = -1L,
        suggestedName: String? = null
    ) {
        val rawUrl = Formatters.extractFirstHttpUrl(url) ?: url.trim()
        val (cleanedUrl, resolvedDirect) = if (settings.value.autoResolveDirectLinks) {
            DirectLinkResolver.resolve(rawUrl)
        } else {
            rawUrl to false
        }
        if (!cleanedUrl.startsWith("http://", true) && !cleanedUrl.startsWith("https://", true)) {
            _messages.tryEmit("Invalid URL. Must begin with http:// or https://")
            return
        }
        val name = suggestedName?.takeIf { it.isNotBlank() }
            ?: Formatters.extractFileName(cleanedUrl, null, mimeType)

        _captureCandidate.value = CaptureCandidate(
            url = cleanedUrl,
            suggestedFileName = name,
            referer = referer,
            userAgent = userAgent,
            cookie = cookie,
            mimeType = mimeType,
            knownSize = knownSize,
            sourceLabel = if (resolvedDirect) "$sourceLabel • Direct Link" else sourceLabel,
            isProbing = true
        )

        viewModelScope.launch {
            val probed = engine.probeUrl(
                url = cleanedUrl,
                referer = referer,
                userAgent = userAgent,
                cookie = cookie
            )
            _captureCandidate.update { current ->
                if (current?.url == cleanedUrl) {
                    current.copy(
                        isProbing = false,
                        probed = probed,
                        suggestedFileName = if (suggestedName.isNullOrBlank()) probed.fileName else current.suggestedFileName,
                        mimeType = probed.mimeType,
                        knownSize = if (probed.totalBytes > 0) probed.totalBytes else current.knownSize
                    )
                } else {
                    current
                }
            }
        }
    }

    fun checkClipboardForDownloadUrl(context: Context, forcePrompt: Boolean = false) {
        if (!forcePrompt && !settings.value.autoCaptureClipboard) return
        val cm = context.getSystemService(ClipboardManager::class.java) ?: return
        val text = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString() ?: return
        val url = Formatters.extractFirstHttpUrl(text) ?: return
        if (!forcePrompt && url == lastClipboardUrl) return
        val shouldCapture = forcePrompt || Formatters.isDownloadableExtension(url, settings.value.monitoredExtensions)
        if (shouldCapture) {
            lastClipboardUrl = url
            presentCapturedUrl(url, sourceLabel = "Clipboard")
        }
    }

    fun addDownloadAndStart(
        url: String,
        fileName: String,
        category: DownloadCategory,
        queueId: Long,
        startImmediately: Boolean,
        referer: String? = null,
        userAgent: String? = null,
        cookie: String? = null,
        authHeader: String? = null,
        knownSize: Long = -1L,
        mimeType: String = "application/octet-stream",
        resumeSupported: Boolean = false,
        connections: Int? = null
    ) {
        val cleanedUrl = url.trim()
        val safeName = Formatters.sanitizeFileName(fileName.ifBlank { Formatters.extractFileName(cleanedUrl, null, mimeType) })
        val cfg = settings.value
        val task = DownloadTaskEntity(
            url = cleanedUrl,
            referer = referer?.takeIf { it.isNotBlank() },
            userAgent = userAgent?.takeIf { it.isNotBlank() },
            cookie = cookie?.takeIf { it.isNotBlank() },
            authHeader = authHeader?.takeIf { it.isNotBlank() },
            fileName = safeName,
            category = category.name,
            totalBytes = knownSize,
            resumeSupported = resumeSupported,
            status = if (startImmediately) DownloadStatus.CONNECTING.name else DownloadStatus.QUEUED.name,
            connectionsCount = (connections ?: cfg.maxConnections).coerceIn(1, 32),
            queueId = queueId,
            mimeType = mimeType,
            openOnComplete = cfg.autoOpenOnComplete,
            showCompleteDialog = cfg.showCompleteDialog
        )
        viewModelScope.launch {
            val existing = downloadDao.findByUrl(cleanedUrl)
            if (existing != null && existing.statusEnum != DownloadStatus.COMPLETED) {
                _messages.tryEmit("Link already in list — resuming existing task")
                if (startImmediately) {
                    engine.startOrResume(existing.id)
                    if (cfg.autoOpenProgressDialog) {
                        _progressDialogTaskId.value = existing.id
                    }
                }
                return@launch
            }
            val id = downloadDao.insert(task)
            _selectedTaskId.value = id
            if (startImmediately) {
                engine.startOrResume(id)
                if (cfg.autoOpenProgressDialog) {
                    _progressDialogTaskId.value = id
                }
            } else {
                _messages.tryEmit("Added \"$safeName\" to queue")
            }
        }
    }

    fun addBatchDownloads(
        pattern: String,
        queueId: Long,
        startImmediately: Boolean,
        referer: String? = null,
        userAgent: String? = null,
        cookie: String? = null,
        authHeader: String? = null
    ) {
        val urls = BatchUrlGenerator.expandPattern(pattern, maxUrls = 40)
        if (urls.isEmpty()) {
            _messages.tryEmit("Enter a valid URL or wildcard pattern like file[01-05].zip")
            return
        }
        val cfg = settings.value
        viewModelScope.launch {
            var firstId = -1L
            urls.forEachIndexed { idx, u ->
                val name = Formatters.extractFileName(u, null, null)
                val cat = DownloadCategory.fromFileNameOrMime(name, null)
                val id = downloadDao.insert(
                    DownloadTaskEntity(
                        url = u,
                        referer = referer?.takeIf { it.isNotBlank() },
                        userAgent = userAgent?.takeIf { it.isNotBlank() },
                        cookie = cookie?.takeIf { it.isNotBlank() },
                        authHeader = authHeader?.takeIf { it.isNotBlank() },
                        fileName = name,
                        category = cat.name,
                        status = if (startImmediately && idx < 2) DownloadStatus.CONNECTING.name else DownloadStatus.QUEUED.name,
                        connectionsCount = cfg.maxConnections,
                        queueId = queueId,
                        openOnComplete = cfg.autoOpenOnComplete,
                        showCompleteDialog = cfg.showCompleteDialog
                    )
                )
                if (firstId < 0) firstId = id
                if (startImmediately && idx < 2) {
                    engine.startOrResume(id)
                }
            }
            if (urls.size > 1) {
                _messages.tryEmit("Queued ${urls.size} batch downloads")
            } else if (startImmediately && firstId > 0) {
                _progressDialogTaskId.value = firstId
            }
        }
    }

    fun pauseOrResume(task: DownloadTaskEntity) {
        val eff = liveMetrics.value[task.id]?.status ?: task.statusEnum
        when (eff) {
            DownloadStatus.DOWNLOADING, DownloadStatus.CONNECTING, DownloadStatus.MERGING -> engine.pause(task.id)
            DownloadStatus.COMPLETED -> FileStorageHelper.openFile(app, task)
            else -> engine.startOrResume(task.id)
        }
    }

    fun pauseAll() {
        engine.pauseAll()
        _messages.tryEmit("Paused all active downloads")
    }

    fun confirmDelete(task: DownloadTaskEntity, deleteFile: Boolean) {
        if (_selectedTaskId.value == task.id) _selectedTaskId.value = null
        if (_progressDialogTaskId.value == task.id) _progressDialogTaskId.value = null
        engine.deleteTask(task.id, deleteFile)
        _deleteConfirmTask.value = null
        _messages.tryEmit("Removed ${task.fileName}")
    }

    fun clearCompleted() {
        viewModelScope.launch {
            downloadDao.clearCompleted()
            _messages.tryEmit("Cleared completed downloads from list")
        }
    }

    fun updateTaskSpeedLimit(taskId: Long, limitKbps: Int) {
        viewModelScope.launch {
            downloadDao.updateSpeedLimit(taskId, (limitKbps.coerceAtLeast(0)) * 1024L)
        }
    }

    fun updateTaskCompletionOptions(taskId: Long, openOnComplete: Boolean, showCompleteDialog: Boolean) {
        viewModelScope.launch {
            downloadDao.updateCompletionOptions(taskId, openOnComplete, showCompleteDialog)
        }
    }

    fun refreshDownloadUrl(taskId: Long, newUrl: String) {
        val cleaned = newUrl.trim()
        if (!cleaned.startsWith("http://", true) && !cleaned.startsWith("https://", true)) {
            _messages.tryEmit("Enter a valid http:// or https:// URL")
            return
        }
        viewModelScope.launch {
            downloadDao.refreshUrl(taskId, cleaned)
            _refreshUrlTask.value = null
            _messages.tryEmit("Download address refreshed — tap Resume to continue")
        }
    }

    fun moveTaskToQueue(taskId: Long, queueId: Long) {
        viewModelScope.launch {
            downloadDao.moveToQueue(taskId, queueId)
            _messages.tryEmit("Moved task to queue")
        }
    }

    fun startQueue(queueId: Long) {
        engine.startQueue(queueId)
        _messages.tryEmit("Queue started")
    }

    fun stopQueue(queueId: Long) {
        engine.stopQueue(queueId)
        _messages.tryEmit("Queue stopped")
    }

    fun createQueue(name: String, maxConcurrent: Int, wifiOnly: Boolean) {
        if (name.isBlank()) return
        viewModelScope.launch {
            queueDao.insert(
                DownloadQueueEntity(
                    name = name.trim(),
                    maxConcurrent = maxConcurrent.coerceIn(1, 8),
                    wifiOnly = wifiOnly,
                    isSystemQueue = false
                )
            )
            _messages.tryEmit("Created queue \"${name.trim()}\"")
        }
    }

    fun updateQueue(queue: DownloadQueueEntity) {
        viewModelScope.launch {
            queueDao.update(queue)
        }
    }

    fun deleteQueue(queueId: Long) {
        viewModelScope.launch {
            queueDao.deleteById(queueId)
            _messages.tryEmit("Queue deleted")
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            settingsRepo.update(transform)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        updateSettings { it.copy(themeMode = mode) }
    }

    fun addMonitoredExtension(ext: String) {
        val clean = ext.trim().trimStart('.').uppercase()
        if (clean.isBlank() || clean.length > 8) return
        updateSettings { it.copy(monitoredExtensions = it.monitoredExtensions + clean) }
    }

    fun removeMonitoredExtension(ext: String) {
        updateSettings { it.copy(monitoredExtensions = it.monitoredExtensions - ext) }
    }

    fun openFile(context: Context, task: DownloadTaskEntity) {
        if (!FileStorageHelper.openFile(context, task)) {
            _messages.tryEmit("No app found to open ${task.fileName}")
        }
    }

    fun shareFile(context: Context, task: DownloadTaskEntity) {
        if (!FileStorageHelper.shareFile(context, task)) {
            _messages.tryEmit("Unable to share ${task.fileName}")
        }
    }

    fun openDownloadsFolder(context: Context) {
        if (!FileStorageHelper.openDownloadsFolder(context)) {
            _messages.tryEmit("Open your Files app → Downloads/VoltDM")
        }
    }

    fun handleIncomingIntentUrl(raw: String?, source: String) {
        val url = Formatters.extractFirstHttpUrl(raw) ?: return
        presentCapturedUrl(url, sourceLabel = source)
    }

    fun showMessage(text: String) {
        _messages.tryEmit(text)
    }

    fun safeDomain(url: String): String {
        return runCatching { Uri.parse(url).host.orEmpty() }.getOrDefault("")
    }
}
