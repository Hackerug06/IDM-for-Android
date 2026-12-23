package com.example.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Queue
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Queue
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.DownloadStatus
import com.example.data.ThemeMode
import com.example.engine.DownloadNotificationHelper
import com.example.service.FloatingWindowService
import com.example.ui.components.IdmActionToolbar
import com.example.ui.components.InAppFloatingWindowOverlay
import com.example.ui.dialogs.AddUrlDialog
import com.example.ui.dialogs.DeleteConfirmDialog
import com.example.ui.dialogs.DownloadCompleteDialog
import com.example.ui.dialogs.DownloadFileInfoDialog
import com.example.ui.dialogs.DownloadProgressDialog
import com.example.ui.dialogs.OptionsDialog
import com.example.ui.dialogs.PermissionSetupDialog
import com.example.ui.dialogs.RefreshUrlDialog
import com.example.ui.screens.CaptureScreen
import com.example.ui.screens.DownloadsScreen
import com.example.ui.screens.QueuesScreen
import com.example.ui.theme.TelemetryMonoStyle
import com.example.ui.theme.VoltCobalt
import com.example.ui.theme.VoltCyan

@Composable
fun VoltDmAppShell(
    viewModel: VoltDmViewModel
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val allDownloads by viewModel.allDownloads.collectAsStateWithLifecycle()
    val filteredDownloads by viewModel.filteredDownloads.collectAsStateWithLifecycle()
    val queues by viewModel.queues.collectAsStateWithLifecycle()
    val liveMetrics by viewModel.liveMetrics.collectAsStateWithLifecycle()
    val currentTab by viewModel.currentTab.collectAsStateWithLifecycle()
    val activeFilter by viewModel.activeFilter.collectAsStateWithLifecycle()
    val sortMode by viewModel.sortMode.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedTaskId by viewModel.selectedTaskId.collectAsStateWithLifecycle()
    val isFloatingRunning by viewModel.isFloatingServiceRunning.collectAsStateWithLifecycle()
    val inAppFloatVisible by viewModel.inAppFloatVisible.collectAsStateWithLifecycle()
    val inAppFloatExpanded by viewModel.inAppFloatExpanded.collectAsStateWithLifecycle()

    val progressDialogTaskId by viewModel.progressDialogTaskId.collectAsStateWithLifecycle()
    val showAddUrlDialog by viewModel.showAddUrlDialog.collectAsStateWithLifecycle()
    val showOptionsDialog by viewModel.showOptionsDialog.collectAsStateWithLifecycle()
    val captureCandidate by viewModel.captureCandidate.collectAsStateWithLifecycle()
    val completedDialogTask by viewModel.completedDialogTask.collectAsStateWithLifecycle()
    val refreshUrlTask by viewModel.refreshUrlTask.collectAsStateWithLifecycle()
    val deleteConfirmTask by viewModel.deleteConfirmTask.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    val needsNotifRuntime = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    var hasNotifPerm by remember { mutableStateOf(DownloadNotificationHelper.canPostNotifications(context)) }
    var hasOverlayPerm by remember { mutableStateOf(FloatingWindowService.canDrawOverlays(context)) }
    var hasAutoPrompted by rememberSaveable { mutableStateOf(false) }
    var showPermissionDialog by remember { mutableStateOf(false) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPerm = granted
        hasOverlayPerm = FloatingWindowService.canDrawOverlays(context)
        if (!hasOverlayPerm) {
            showPermissionDialog = true
        } else if (!FloatingWindowService.isRunning.value) {
            FloatingWindowService.start(context)
            viewModel.updateSettings { it.copy(showFloatingBubble = true) }
            viewModel.showMessage("Floating capture window is now active")
        }
    }

    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        hasOverlayPerm = FloatingWindowService.canDrawOverlays(context)
        if (hasOverlayPerm) {
            showPermissionDialog = false
            if (!FloatingWindowService.isRunning.value) {
                FloatingWindowService.start(context)
                viewModel.updateSettings { it.copy(showFloatingBubble = true) }
                viewModel.showMessage("Floating capture window enabled over all browsers")
            }
        }
    }

    // Automatically re-check permissions whenever returning from system Settings
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotifPerm = DownloadNotificationHelper.canPostNotifications(context)
                val nowOverlay = FloatingWindowService.canDrawOverlays(context)
                val wasMissingOverlay = !hasOverlayPerm
                hasOverlayPerm = nowOverlay
                if (nowOverlay) {
                    showPermissionDialog = false
                    if (wasMissingOverlay && !FloatingWindowService.isRunning.value) {
                        FloatingWindowService.start(context)
                        viewModel.updateSettings { it.copy(showFloatingBubble = true) }
                        viewModel.showMessage("Floating capture window enabled over all browsers")
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Automatically ask for required permissions right when the app is installed & opened
    LaunchedEffect(Unit) {
        if (!hasAutoPrompted) {
            hasAutoPrompted = true
            hasNotifPerm = DownloadNotificationHelper.canPostNotifications(context)
            hasOverlayPerm = FloatingWindowService.canDrawOverlays(context)
            if (needsNotifRuntime && !hasNotifPerm) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else if (!hasOverlayPerm) {
                showPermissionDialog = true
            } else if (!FloatingWindowService.isRunning.value) {
                FloatingWindowService.start(context)
                viewModel.updateSettings { it.copy(showFloatingBubble = true) }
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Back from secondary tabs returns to Downloads home
    BackHandler(enabled = currentTab != AppTab.DOWNLOADS) {
        viewModel.selectTab(AppTab.DOWNLOADS)
    }

    val selectedTask = allDownloads.find { it.id == selectedTaskId }
    val selectedEffectiveStatus = selectedTask?.let { liveMetrics[it.id]?.status ?: it.statusEnum }
    val selectionIsActive = selectedEffectiveStatus == DownloadStatus.DOWNLOADING ||
        selectedEffectiveStatus == DownloadStatus.CONNECTING ||
        selectedEffectiveStatus == DownloadStatus.MERGING
    val selectionIsComplete = selectedEffectiveStatus == DownloadStatus.COMPLETED
    val anyActive = allDownloads.any {
        val st = liveMetrics[it.id]?.status ?: it.statusEnum
        st == DownloadStatus.DOWNLOADING || st == DownloadStatus.CONNECTING || st == DownloadStatus.MERGING
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                floatingActionButton = {
                    if (currentTab == AppTab.DOWNLOADS) {
                        FloatingActionButton(
                            onClick = viewModel::openAddUrlDialog,
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.testTag("fab_add_url")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add URL")
                        }
                    }
                },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            AppTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(tab) },
                                    icon = {
                                        Icon(
                                            imageVector = tabIcon(tab, selected),
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label, maxLines = 1) },
                                    modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Spacer(Modifier.weight(0.3f))
                            AppTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(tab) },
                                    icon = {
                                        Icon(
                                            imageVector = tabIcon(tab, selected),
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag("rail_${tab.name.lowercase()}")
                                )
                            }
                            Spacer(Modifier.weight(1f))
                        }
                    }

                    Column(modifier = Modifier.weight(1f).fillMaxSize()) {
                        // Top Brand Header
                        VoltDmTopHeader(
                            isDark = settings.themeMode != ThemeMode.LIGHT,
                            floatingActive = isFloatingRunning || inAppFloatVisible,
                            onToggleTheme = {
                                val next = if (settings.themeMode == ThemeMode.DARK) ThemeMode.LIGHT else ThemeMode.DARK
                                viewModel.setThemeMode(next)
                            },
                            onToggleFloat = { viewModel.toggleSystemFloatingService(context) }
                        )

                        // Classic Windows IDM Toolbar on Downloads tab
                        if (currentTab == AppTab.DOWNLOADS) {
                            IdmActionToolbar(
                                hasSelection = selectedTask != null,
                                selectionIsActive = selectionIsActive,
                                selectionIsComplete = selectionIsComplete,
                                anyActive = anyActive,
                                floatingActive = isFloatingRunning || inAppFloatVisible,
                                onAddUrl = viewModel::openAddUrlDialog,
                                onResume = { selectedTask?.let { viewModel.pauseOrResume(it) } },
                                onPause = { selectedTask?.let { viewModel.pauseOrResume(it) } },
                                onStopAll = viewModel::pauseAll,
                                onDelete = { selectedTask?.let { viewModel.requestDeleteTask(it) } },
                                onToggleFloat = { viewModel.toggleSystemFloatingService(context) },
                                onOptions = viewModel::openOptionsDialog
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        // Main Content Area
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            when (currentTab) {
                                AppTab.DOWNLOADS -> DownloadsScreen(
                                    allTasks = allDownloads,
                                    filteredTasks = filteredDownloads,
                                    liveMetrics = liveMetrics,
                                    settings = settings,
                                    activeFilter = activeFilter,
                                    sortMode = sortMode,
                                    searchQuery = searchQuery,
                                    selectedTaskId = selectedTaskId,
                                    onSelectFilter = viewModel::setFilter,
                                    onSelectSort = viewModel::setSortMode,
                                    onSearchChange = viewModel::setSearchQuery,
                                    onSelectTask = viewModel::selectTask,
                                    onOpenDetails = viewModel::openProgressDialog,
                                    onPauseOrResume = viewModel::pauseOrResume,
                                    onDeleteTask = viewModel::requestDeleteTask,
                                    onOpenAddUrl = viewModel::openAddUrlDialog,
                                    onOpenCaptureSetup = { viewModel.selectTab(AppTab.CAPTURE) },
                                    onGrabClipboard = { viewModel.checkClipboardForDownloadUrl(context, forcePrompt = true) },
                                    onToggleFloat = { viewModel.toggleInAppFloat(true) },
                                    onClearCompleted = viewModel::clearCompleted
                                )

                                AppTab.QUEUES -> QueuesScreen(
                                    queues = queues,
                                    tasks = allDownloads,
                                    onStartQueue = viewModel::startQueue,
                                    onStopQueue = viewModel::stopQueue,
                                    onCreateQueue = viewModel::createQueue,
                                    onUpdateQueue = viewModel::updateQueue,
                                    onDeleteQueue = viewModel::deleteQueue
                                )

                                AppTab.CAPTURE -> CaptureScreen(
                                    settings = settings,
                                    isFloatingServiceRunning = isFloatingRunning,
                                    inAppFloatVisible = inAppFloatVisible,
                                    onToggleSystemFloat = { viewModel.toggleSystemFloatingService(context) },
                                    onToggleInAppFloat = {
                                        val next = !inAppFloatVisible
                                        viewModel.toggleInAppFloat(next)
                                        if (next) viewModel.setInAppFloatExpanded(true)
                                    },
                                    onGrabClipboard = { viewModel.checkClipboardForDownloadUrl(context, forcePrompt = true) },
                                    onUpdateSettings = viewModel::updateSettings,
                                    onAddExtension = viewModel::addMonitoredExtension,
                                    onRemoveExtension = viewModel::removeMonitoredExtension
                                )
                            }
                        }
                    }
                }
            }

            // Draggable In-App Floating Window Preview Overlay
            InAppFloatingWindowOverlay(
                visible = inAppFloatVisible,
                expanded = inAppFloatExpanded,
                opacity = settings.bubbleOpacity,
                tasks = allDownloads,
                metrics = liveMetrics,
                onExpand = viewModel::setInAppFloatExpanded,
                onClose = { viewModel.toggleInAppFloat(false) },
                onGrabClipboard = { viewModel.checkClipboardForDownloadUrl(context, forcePrompt = true) },
                onPauseOrResume = viewModel::pauseOrResume,
                onOpenTask = { id ->
                    viewModel.setInAppFloatExpanded(false)
                    viewModel.openProgressDialog(id)
                }
            )
        }
    }

    // Active IDM Progress Dialog
    val progressTask = progressDialogTaskId?.let { id -> allDownloads.find { it.id == id } }
    if (progressTask != null) {
        val persistedSegs by viewModel.observeSegments(progressTask.id)
            .collectAsStateWithLifecycle(initialValue = emptyList())
        DownloadProgressDialog(
            task = progressTask,
            liveMetric = liveMetrics[progressTask.id],
            persistedSegments = persistedSegs,
            onDismiss = viewModel::closeProgressDialog,
            onPauseOrResume = { viewModel.pauseOrResume(progressTask) },
            onCancel = {
                viewModel.closeProgressDialog()
                viewModel.requestDeleteTask(progressTask)
            },
            onFloat = {
                viewModel.closeProgressDialog()
                viewModel.toggleInAppFloat(true)
                viewModel.setInAppFloatExpanded(true)
            },
            onOpenFile = { viewModel.openFile(context, progressTask) },
            onShareFile = { viewModel.shareFile(context, progressTask) },
            onRefreshUrl = { viewModel.openRefreshUrlDialog(progressTask) },
            onUpdateSpeedLimit = { kbps -> viewModel.updateTaskSpeedLimit(progressTask.id, kbps) },
            onUpdateCompletionOptions = { open, show ->
                viewModel.updateTaskCompletionOptions(progressTask.id, open, show)
            }
        )
    }

    // Browser / Clipboard Capture Popup ("Download File Info")
    captureCandidate?.let { candidate ->
        DownloadFileInfoDialog(
            candidate = candidate,
            queues = queues,
            defaultConnections = settings.maxConnections,
            onDismiss = viewModel::dismissCaptureDialog,
            onStartDownload = { url, fileName, cat, qId, connections, startNow ->
                viewModel.addDownloadAndStart(
                    url = url,
                    fileName = fileName,
                    category = cat,
                    queueId = qId,
                    startImmediately = startNow,
                    referer = candidate.referer,
                    userAgent = candidate.userAgent,
                    cookie = candidate.cookie,
                    knownSize = candidate.probed?.totalBytes?.takeIf { it > 0 } ?: candidate.knownSize,
                    mimeType = candidate.probed?.mimeType ?: candidate.mimeType ?: "application/octet-stream",
                    resumeSupported = candidate.probed?.resumeSupported == true,
                    connections = connections
                )
            }
        )
    }

    // Add URL / Batch Download Dialog
    if (showAddUrlDialog) {
        AddUrlDialog(
            queues = queues,
            onDismiss = viewModel::closeAddUrlDialog,
            onProbeSingle = { url, ref, ua, cookie ->
                viewModel.presentCapturedUrl(
                    url = url,
                    sourceLabel = "Add URL",
                    referer = ref,
                    userAgent = ua,
                    cookie = cookie
                )
            },
            onAddBatch = { pattern, qId, startNow, ref, ua, cookie, auth ->
                viewModel.addBatchDownloads(
                    pattern = pattern,
                    queueId = qId,
                    startImmediately = startNow,
                    referer = ref,
                    userAgent = ua,
                    cookie = cookie,
                    authHeader = auth
                )
            }
        )
    }

    // Options Dialog
    if (showOptionsDialog) {
        OptionsDialog(
            settings = settings,
            onDismiss = viewModel::closeOptionsDialog,
            onUpdateSettings = viewModel::updateSettings
        )
    }

    // Download Complete Dialog
    completedDialogTask?.let { doneTask ->
        DownloadCompleteDialog(
            task = doneTask,
            onDismiss = viewModel::dismissCompleteDialog,
            onOpen = { viewModel.openFile(context, doneTask) },
            onShare = { viewModel.shareFile(context, doneTask) },
            onOpenFolder = { viewModel.openDownloadsFolder(context) }
        )
    }

    // Refresh Expired URL Dialog
    refreshUrlTask?.let { task ->
        RefreshUrlDialog(
            task = task,
            onDismiss = viewModel::dismissRefreshUrlDialog,
            onConfirm = { newUrl -> viewModel.refreshDownloadUrl(task.id, newUrl) }
        )
    }

    // Delete Confirmation Dialog
    deleteConfirmTask?.let { task ->
        DeleteConfirmDialog(
            task = task,
            onDismiss = viewModel::dismissDeleteConfirm,
            onConfirm = { deleteFile -> viewModel.confirmDelete(task, deleteFile) }
        )
    }

    // Automatic First-Launch Permission Setup Dialog
    if (showPermissionDialog && (!hasOverlayPerm || (needsNotifRuntime && !hasNotifPerm))) {
        PermissionSetupDialog(
            hasNotificationPermission = hasNotifPerm,
            hasOverlayPermission = hasOverlayPerm,
            needsNotificationRequest = needsNotifRuntime,
            onRequestNotifications = {
                if (needsNotifRuntime) {
                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onRequestOverlay = {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                )
                overlayPermissionLauncher.launch(intent)
            },
            onDismiss = { showPermissionDialog = false }
        )
    }
}

@Composable
private fun VoltDmTopHeader(
    isDark: Boolean,
    floatingActive: Boolean,
    onToggleTheme: () -> Unit,
    onToggleFloat: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Brush.linearGradient(listOf(VoltCobalt, VoltCyan))),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.ElectricBolt,
                    contentDescription = "VoltDM logo",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    text = "VoltDM",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (floatingActive) "FLOAT ACTIVE • NO SIGN-IN" else "IDM ENGINE • NO SIGN-IN",
                    style = TelemetryMonoStyle.copy(fontSize = 9.sp),
                    color = if (floatingActive) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onToggleFloat, modifier = Modifier.testTag("header_float_btn")) {
                Icon(
                    imageVector = Icons.Rounded.Layers,
                    contentDescription = "Toggle floating window",
                    tint = if (floatingActive) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }
            IconButton(onClick = onToggleTheme, modifier = Modifier.testTag("header_theme_btn")) {
                Icon(
                    imageVector = if (isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                    contentDescription = "Switch theme",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

private fun tabIcon(tab: AppTab, selected: Boolean) = when (tab) {
    AppTab.DOWNLOADS -> if (selected) Icons.Rounded.Download else Icons.Outlined.Download
    AppTab.QUEUES -> if (selected) Icons.Rounded.Queue else Icons.Outlined.Queue
    AppTab.CAPTURE -> if (selected) Icons.Rounded.Layers else Icons.Outlined.Layers
}
