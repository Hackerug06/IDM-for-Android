package com.example.service

import android.annotation.SuppressLint
import android.app.Service
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.example.MainActivity
import com.example.VoltDmApp
import com.example.data.DownloadStatus
import com.example.data.Formatters
import com.example.engine.DownloadNotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Real Android always-on Floating Window Service (SYSTEM_ALERT_WINDOW).
 * Renders a draggable floating Bolt bubble that expands into a mini live download window
 * over Chrome, Firefox, Edge, Brave, or any other app.
 */
class FloatingWindowService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var windowManager: WindowManager? = null
    private var bubbleView: View? = null
    private var panelView: View? = null
    private var isExpanded = false

    private var bubbleParams: WindowManager.LayoutParams? = null
    private var panelParams: WindowManager.LayoutParams? = null

    private var bubbleSpeedText: TextView? = null
    private var bubbleBadgeText: TextView? = null
    private var panelStatsText: TextView? = null
    private var panelItemsContainer: LinearLayout? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        _isRunning.value = true
        DownloadNotificationHelper.ensureChannels(this)
        val notification = DownloadNotificationHelper.buildFloatingServiceNotification(this, 0, 0L)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                DownloadNotificationHelper.FLOATING_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(DownloadNotificationHelper.FLOATING_NOTIFICATION_ID, notification)
        }

        if (canDrawOverlays(this)) {
            windowManager = getSystemService(WindowManager::class.java)
            setupFloatingBubble()
            setupFloatingPanel()
        }

        observeDownloads()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_EXPAND -> {
                if (canDrawOverlays(this)) showExpandedPanel(true)
            }
            ACTION_MINIMIZE -> {
                if (canDrawOverlays(this)) showExpandedPanel(false)
            }
        }
        return START_STICKY
    }

    private fun observeDownloads() {
        val app = application as VoltDmApp
        scope.launch {
            combine(
                app.database.downloadDao().observeAll(),
                app.downloadEngine.liveMetrics
            ) { tasks, metrics ->
                Pair(tasks, metrics)
            }.collect { (tasks, metrics) ->
                val active = tasks.filter {
                    val s = metrics[it.id]?.status ?: it.statusEnum
                    s == DownloadStatus.DOWNLOADING || s == DownloadStatus.CONNECTING || s == DownloadStatus.MERGING
                }
                val totalSpeed = active.sumOf { metrics[it.id]?.speedBytesPerSec ?: it.speedBytesPerSec }

                // Update foreground notification
                val notif = DownloadNotificationHelper.buildFloatingServiceNotification(this@FloatingWindowService, active.size, totalSpeed)
                val nm = getSystemService(android.app.NotificationManager::class.java)
                nm?.notify(DownloadNotificationHelper.FLOATING_NOTIFICATION_ID, notif)

                // Update bubble badge & speed
                bubbleBadgeText?.text = if (active.isNotEmpty()) active.size.toString() else "⚡"
                bubbleSpeedText?.text = if (active.isNotEmpty()) Formatters.formatSpeed(totalSpeed) else "VoltDM"

                // Update expanded floating panel list
                if (isExpanded) {
                    panelStatsText?.text = if (active.isNotEmpty()) {
                        "${active.size} active • ${Formatters.formatSpeed(totalSpeed)}"
                    } else {
                        "${tasks.size} total • Idle"
                    }
                    rebuildPanelItems(tasks.take(4), metrics)
                }
            }
        }
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupFloatingBubble() {
        val wm = windowManager ?: return
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(8), dp(12), dp(8))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(28).toFloat()
                setColor(Color.parseColor("#EE101A28"))
                setStroke(dp(1), Color.parseColor("#FF2E8BFF"))
            }
            elevation = dp(8).toFloat()
        }

        val badge = TextView(this).apply {
            text = "⚡"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#FF2E8BFF"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(28), dp(28)).apply {
                marginEnd = dp(8)
            }
        }
        bubbleBadgeText = badge

        val speed = TextView(this).apply {
            text = "VoltDM"
            setTextColor(Color.parseColor("#FFEAF0F7"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.MONOSPACE
        }
        bubbleSpeedText = speed

        container.addView(badge)
        container.addView(speed)

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(180)
        }
        bubbleParams = params
        bubbleView = container

        var initX = 0
        var initY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = params.x
                    initY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > dp(4) || abs(dy) > dp(4)) moved = true
                    params.x = initX + dx
                    params.y = initY + dy
                    runCatching { wm.updateViewLayout(container, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        showExpandedPanel(true)
                    } else {
                        val screenW = resources.displayMetrics.widthPixels
                        params.x = if (params.x + container.width / 2 < screenW / 2) dp(8) else screenW - container.width - dp(8)
                        runCatching { wm.updateViewLayout(container, params) }
                    }
                    true
                }
                else -> false
            }
        }

        runCatching { wm.addView(container, params) }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupFloatingPanel() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18).toFloat()
                setColor(Color.parseColor("#F50E1520"))
                setStroke(dp(1), Color.parseColor("#FF2E8BFF"))
            }
            elevation = dp(12).toFloat()
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val title = TextView(this).apply {
            text = "VoltDM Floating Monitor"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
        }
        val stats = TextView(this).apply {
            text = "Ready to capture downloads"
            setTextColor(Color.parseColor("#FF7DD3FC"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.MONOSPACE
        }
        panelStatsText = stats
        titleCol.addView(title)
        titleCol.addView(stats)

        val minBtn = makeActionChip("—", "#FF1E2A3D") { showExpandedPanel(false) }
        val closeBtn = makeActionChip("✕", "#FF3F1D2B") { stopSelf() }
        header.addView(titleCol)
        header.addView(minBtn)
        header.addView(closeBtn)

        val itemsBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(10), 0, dp(10))
        }
        panelItemsContainer = itemsBox

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val grabBtn = makeWideButton("Grab Link", "#FF2E8BFF") { grabClipboardLink() }
        val openBtn = makeWideButton("Open App", "#FF1E2A3D") {
            val intent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            startActivity(intent)
            showExpandedPanel(false)
        }
        actions.addView(grabBtn)
        actions.addView(openBtn)

        root.addView(header)
        root.addView(itemsBox)
        root.addView(actions)

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            dp(300),
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }
        panelParams = params
        panelView = root

        // Allow dragging the expanded floating window via header
        var initX = 0
        var initY = 0
        var touchX = 0f
        var touchY = 0f
        header.setOnTouchListener { _, event ->
            val wm = windowManager ?: return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = params.x
                    initY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initX + (event.rawX - touchX).toInt()
                    params.y = initY + (event.rawY - touchY).toInt()
                    runCatching { wm.updateViewLayout(root, params) }
                    true
                }
                else -> false
            }
        }
    }

    private fun makeActionChip(label: String, hexColor: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor(hexColor))
            }
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply {
                marginStart = dp(6)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun makeWideButton(label: String, hexColor: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10).toFloat()
                setColor(Color.parseColor(hexColor))
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(4)
                marginStart = dp(4)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun rebuildPanelItems(
        tasks: List<com.example.data.DownloadTaskEntity>,
        metrics: Map<Long, com.example.data.LiveDownloadMetrics>
    ) {
        val box = panelItemsContainer ?: return
        box.removeAllViews()
        if (tasks.isEmpty()) {
            val empty = TextView(this).apply {
                text = "No downloads yet. Copy a file link and tap Grab Link, or share from any browser."
                setTextColor(Color.parseColor("#FF91A3BC"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setPadding(dp(4), dp(8), dp(4), dp(8))
            }
            box.addView(empty)
            return
        }
        val app = application as VoltDmApp
        for (task in tasks) {
            val m = metrics[task.id]
            val down = m?.downloadedBytes ?: task.downloadedBytes
            val total = m?.totalBytes ?: task.totalBytes
            val speed = m?.speedBytesPerSec ?: task.speedBytesPerSec
            val eta = m?.etaSeconds ?: task.etaSeconds
            val resumeOk = m?.resumeSupported ?: task.resumeSupported
            val status = m?.status ?: task.statusEnum
            val pct = if (total > 0) ((down * 100L) / total).toInt().coerceIn(0, 100) else if (status == DownloadStatus.COMPLETED) 100 else 0
            val segs = m?.segments.orEmpty()

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), dp(8), dp(10), dp(8))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(10).toFloat()
                    setColor(Color.parseColor("#FF151F2E"))
                    setStroke(dp(1), Color.parseColor("#FF25354D"))
                }
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(6)
                }
                setOnClickListener {
                    if (status == DownloadStatus.DOWNLOADING || status == DownloadStatus.CONNECTING) {
                        app.downloadEngine.pause(task.id)
                    } else if (status != DownloadStatus.COMPLETED) {
                        app.downloadEngine.startOrResume(task.id)
                    }
                }
            }
            val nameTv = TextView(this).apply {
                text = if (status == DownloadStatus.COMPLETED) "✓ ${task.fileName}" else "$pct%  ${task.fileName}"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
            }

            // Iconic Windows IDM Segmented Progress Bar inside floating overlay
            val segBar = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(8)).apply {
                    topMargin = dp(5)
                    bottomMargin = dp(5)
                }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(4).toFloat()
                    setColor(Color.parseColor("#FF0B1420"))
                }
            }
            if (segs.isNotEmpty()) {
                segs.take(16).forEachIndexed { idx, seg ->
                    val slot = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                            if (idx < segs.size - 1) marginEnd = dp(1)
                        }
                    }
                    val fillPct = (seg.fraction * 100f).toInt().coerceIn(0, 100)
                    val fillColor = when (status) {
                        DownloadStatus.COMPLETED -> "#FF10B981"
                        DownloadStatus.PAUSED -> "#FFF59E0B"
                        DownloadStatus.ERROR -> "#FFF43F5E"
                        else -> if (fillPct >= 100) "#FF10B981" else "#FF2E8BFF"
                    }
                    if (fillPct > 0) {
                        val filled = View(this).apply {
                            setBackgroundColor(Color.parseColor(fillColor))
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, fillPct.toFloat())
                        }
                        slot.addView(filled)
                    }
                    if (fillPct < 100) {
                        val rest = View(this).apply {
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, (100 - fillPct).toFloat())
                        }
                        slot.addView(rest)
                    }
                    segBar.addView(slot)
                }
            } else {
                val filled = View(this).apply {
                    setBackgroundColor(
                        Color.parseColor(
                            when (status) {
                                DownloadStatus.COMPLETED -> "#FF10B981"
                                DownloadStatus.PAUSED -> "#FFF59E0B"
                                DownloadStatus.ERROR -> "#FFF43F5E"
                                else -> "#FF2E8BFF"
                            }
                        )
                    )
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, pct.coerceAtLeast(1).toFloat())
                }
                val rest = View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, (100 - pct).coerceAtLeast(0).toFloat())
                }
                if (pct > 0) segBar.addView(filled)
                if (pct < 100) segBar.addView(rest)
            }

            val meta = TextView(this).apply {
                text = when (status) {
                    DownloadStatus.DOWNLOADING ->
                        "${Formatters.formatBytes(down)} / ${Formatters.formatBytes(total)} • ${Formatters.formatSpeed(speed)} • ${Formatters.formatEtaShort(eta)} • ${if (resumeOk) "Resume:Yes" else "1x"}"
                    DownloadStatus.COMPLETED -> "Complete • ${Formatters.formatBytes(total)}"
                    DownloadStatus.PAUSED -> "${Formatters.formatBytes(down)} / ${Formatters.formatBytes(total)} • Paused (Tap to resume)"
                    else -> "${status.label} • ${segs.size.coerceAtLeast(task.connectionsCount)} conn"
                }
                setTextColor(Color.parseColor("#FF91A3BC"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
                typeface = Typeface.MONOSPACE
            }
            row.addView(nameTv)
            row.addView(segBar)
            row.addView(meta)
            box.addView(row)
        }
    }

    private fun grabClipboardLink() {
        val cm = getSystemService(ClipboardManager::class.java)
        val raw = cm?.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()
        val url = Formatters.extractFirstHttpUrl(raw)
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (url != null) {
                putExtra("captured_url", url)
                putExtra("captured_source", "Floating Grab")
            } else {
                putExtra("open_add_url", true)
            }
        }
        startActivity(intent)
        showExpandedPanel(false)
    }

    private fun showExpandedPanel(expand: Boolean) {
        val wm = windowManager ?: return
        val bubble = bubbleView ?: return
        val panel = panelView ?: return
        val bParams = bubbleParams ?: return
        val pParams = panelParams ?: return
        if (expand == isExpanded) return
        isExpanded = expand
        if (expand) {
            runCatching { wm.removeView(bubble) }
            runCatching { wm.addView(panel, pParams) }
        } else {
            runCatching { wm.removeView(panel) }
            runCatching { wm.addView(bubble, bParams) }
        }
    }

    override fun onDestroy() {
        _isRunning.value = false
        val wm = windowManager
        bubbleView?.let { runCatching { wm?.removeView(it) } }
        panelView?.let { runCatching { wm?.removeView(it) } }
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.example.voltdm.STOP_FLOATING"
        const val ACTION_EXPAND = "com.example.voltdm.EXPAND_FLOATING"
        const val ACTION_MINIMIZE = "com.example.voltdm.MINIMIZE_FLOATING"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun canDrawOverlays(context: Context): Boolean {
            return Settings.canDrawOverlays(context)
        }

        fun start(context: Context) {
            val intent = Intent(context, FloatingWindowService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, FloatingWindowService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
