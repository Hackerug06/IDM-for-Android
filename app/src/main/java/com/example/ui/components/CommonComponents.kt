package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Minimize
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DownloadCategory
import com.example.data.DownloadStatus
import com.example.data.DownloadTaskEntity
import com.example.data.Formatters
import com.example.data.LiveDownloadMetrics
import com.example.data.LiveSegmentState
import com.example.data.SegmentStatus
import com.example.ui.theme.CatCompressed
import com.example.ui.theme.CatDocuments
import com.example.ui.theme.CatGeneral
import com.example.ui.theme.CatMusic
import com.example.ui.theme.CatPrograms
import com.example.ui.theme.CatVideo
import com.example.ui.theme.LocalVoltColors
import com.example.ui.theme.TelemetryMonoStyle
import com.example.ui.theme.VoltCobalt
import com.example.ui.theme.VoltCyan
import com.example.ui.theme.VoltEmerald
import kotlin.math.roundToInt

fun categoryColor(category: DownloadCategory): Color = when (category) {
    DownloadCategory.COMPRESSED -> CatCompressed
    DownloadCategory.DOCUMENTS -> CatDocuments
    DownloadCategory.MUSIC -> CatMusic
    DownloadCategory.PROGRAMS -> CatPrograms
    DownloadCategory.VIDEO -> CatVideo
    DownloadCategory.GENERAL -> CatGeneral
}

fun categoryIcon(category: DownloadCategory): ImageVector = when (category) {
    DownloadCategory.COMPRESSED -> Icons.Rounded.FolderZip
    DownloadCategory.DOCUMENTS -> Icons.Rounded.Description
    DownloadCategory.MUSIC -> Icons.Rounded.MusicNote
    DownloadCategory.PROGRAMS -> Icons.Rounded.Terminal
    DownloadCategory.VIDEO -> Icons.Rounded.Movie
    DownloadCategory.GENERAL -> Icons.AutoMirrored.Rounded.InsertDriveFile
}

@Composable
fun FileCategoryBadge(
    category: DownloadCategory,
    size: Dp = 42.dp,
    modifier: Modifier = Modifier
) {
    val accent = categoryColor(category)
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = categoryIcon(category),
            contentDescription = category.label,
            tint = accent,
            modifier = Modifier.size(size * 0.54f)
        )
    }
}

/**
 * Iconic Windows IDM Segmented Progress Bar!
 * Renders each individual HTTP connection's slice progressing left-to-right in real time.
 */
@Composable
fun SegmentedProgressBar(
    segments: List<LiveSegmentState>,
    fallbackFraction: Float,
    status: DownloadStatus,
    height: Dp = 10.dp,
    showDividers: Boolean = true,
    modifier: Modifier = Modifier
) {
    val extras = LocalVoltColors.current
    val primary = MaterialTheme.colorScheme.primary
    val completedColor = extras.success
    val errorColor = MaterialTheme.colorScheme.error
    val warningColor = extras.warning
    val trackColor = extras.segmentBg
    val dividerColor = extras.segmentDivider

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height / 2))
    ) {
        drawRoundRect(
            color = trackColor,
            size = size,
            cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
        )

        if (segments.isEmpty()) {
            val fillWidth = size.width * fallbackFraction.coerceIn(0f, 1f)
            if (fillWidth > 0f) {
                val fillBrush = when (status) {
                    DownloadStatus.COMPLETED -> Brush.horizontalGradient(listOf(completedColor, VoltEmerald))
                    DownloadStatus.PAUSED -> Brush.horizontalGradient(listOf(warningColor.copy(alpha = 0.85f), warningColor))
                    DownloadStatus.ERROR -> Brush.horizontalGradient(listOf(errorColor, errorColor))
                    else -> Brush.horizontalGradient(listOf(primary, VoltCyan))
                }
                drawRoundRect(
                    brush = fillBrush,
                    size = Size(fillWidth, size.height),
                    cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                )
            }
            return@Canvas
        }

        val count = segments.size.coerceAtLeast(1)
        val slotWidth = size.width / count.toFloat()
        val gap = if (showDividers && count > 1) 2.dp.toPx() else 0f

        segments.forEachIndexed { idx, seg ->
            val left = idx * slotWidth + (if (idx > 0) gap / 2f else 0f)
            val usableWidth = (slotWidth - gap).coerceAtLeast(1f)
            val fillW = usableWidth * seg.fraction.coerceIn(0f, 1f)

            val segColor = when {
                status == DownloadStatus.COMPLETED || seg.status == SegmentStatus.COMPLETE -> completedColor
                seg.status == SegmentStatus.ERROR -> errorColor
                status == DownloadStatus.PAUSED || seg.status == SegmentStatus.PAUSED -> warningColor
                else -> VoltCobalt
            }

            if (fillW > 0f) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(segColor, if (segColor == VoltCobalt) VoltCyan else segColor),
                        startX = left,
                        endX = left + fillW
                    ),
                    topLeft = Offset(left, 0f),
                    size = Size(fillW, size.height)
                )
            }

            if (showDividers && idx < count - 1) {
                drawRect(
                    color = dividerColor,
                    topLeft = Offset((idx + 1) * slotWidth - gap / 2f, 0f),
                    size = Size(gap, size.height)
                )
            }
        }
    }
}

@Composable
fun SpeedSparkline(
    samplesKbps: List<Float>,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val accent = MaterialTheme.colorScheme.secondary
    val bg = LocalVoltColors.current.telemetryBg
    val grid = MaterialTheme.colorScheme.outlineVariant

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
    ) {
        // Horizontal reference lines
        val rows = 3
        for (i in 1..rows) {
            val y = size.height * (i / (rows + 1f))
            drawLine(
                color = grid.copy(alpha = 0.55f),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1.dp.toPx()
            )
        }
        if (samplesKbps.size < 2) return@Canvas
        val maxVal = (samplesKbps.maxOrNull() ?: 1f).coerceAtLeast(10f) * 1.15f
        val stepX = size.width / (samplesKbps.size - 1).toFloat()

        val linePath = Path()
        val fillPath = Path()
        samplesKbps.forEachIndexed { idx, value ->
            val x = idx * stepX
            val y = size.height - ((value / maxVal).coerceIn(0f, 1f) * (size.height - 6.dp.toPx())) - 3.dp.toPx()
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(size.width, size.height)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                listOf(primary.copy(alpha = 0.32f), accent.copy(alpha = 0.02f))
            )
        )
        drawPath(
            path = linePath,
            brush = Brush.horizontalGradient(listOf(primary, accent)),
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

/**
 * Iconic Windows IDM horizontal command toolbar adapted for touch.
 */
@Composable
fun IdmActionToolbar(
    hasSelection: Boolean,
    selectionIsActive: Boolean,
    selectionIsComplete: Boolean,
    anyActive: Boolean,
    floatingActive: Boolean,
    onAddUrl: () -> Unit,
    onResume: () -> Unit,
    onPause: () -> Unit,
    onStopAll: () -> Unit,
    onDelete: () -> Unit,
    onToggleFloat: () -> Unit,
    onOptions: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ToolbarActionButton(
            icon = Icons.Rounded.AddLink,
            label = "Add URL",
            enabled = true,
            highlight = true,
            tint = MaterialTheme.colorScheme.primary,
            testTag = "toolbar_add_url",
            onClick = onAddUrl
        )
        ToolbarActionButton(
            icon = Icons.Rounded.PlayArrow,
            label = "Resume",
            enabled = hasSelection && !selectionIsActive && !selectionIsComplete,
            tint = LocalVoltColors.current.success,
            testTag = "toolbar_resume",
            onClick = onResume
        )
        ToolbarActionButton(
            icon = Icons.Rounded.Pause,
            label = "Pause",
            enabled = hasSelection && selectionIsActive,
            tint = LocalVoltColors.current.warning,
            testTag = "toolbar_pause",
            onClick = onPause
        )
        ToolbarActionButton(
            icon = Icons.Rounded.StopCircle,
            label = "Stop All",
            enabled = anyActive,
            tint = MaterialTheme.colorScheme.error,
            testTag = "toolbar_stop_all",
            onClick = onStopAll
        )
        ToolbarActionButton(
            icon = Icons.Rounded.DeleteOutline,
            label = "Delete",
            enabled = hasSelection,
            tint = MaterialTheme.colorScheme.error,
            testTag = "toolbar_delete",
            onClick = onDelete
        )
        ToolbarActionButton(
            icon = Icons.Rounded.Layers,
            label = if (floatingActive) "Floating" else "Float",
            enabled = true,
            highlight = floatingActive,
            tint = MaterialTheme.colorScheme.secondary,
            testTag = "toolbar_float",
            onClick = onToggleFloat
        )
        ToolbarActionButton(
            icon = Icons.Rounded.Settings,
            label = "Options",
            enabled = true,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            testTag = "toolbar_options",
            onClick = onOptions
        )
    }
}

@Composable
private fun ToolbarActionButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    tint: Color,
    highlight: Boolean = false,
    testTag: String,
    onClick: () -> Unit
) {
    val containerColor = when {
        highlight -> tint.copy(alpha = 0.16f)
        enabled -> MaterialTheme.colorScheme.surfaceContainer
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val borderColor = when {
        highlight -> tint.copy(alpha = 0.55f)
        enabled -> MaterialTheme.colorScheme.outlineVariant
        else -> Color.Transparent
    }
    val effectiveTint = if (enabled) tint else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .testTag(testTag)
            .alpha(if (enabled) 1f else 0.72f)
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 12.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = effectiveTint,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else effectiveTint,
                maxLines = 1
            )
        }
    }
}

/**
 * Draggable in-app Floating Window / Bubble preview so users can use and drag
 * the VoltDM floating monitor immediately inside the app or over any screen.
 */
@Composable
fun InAppFloatingWindowOverlay(
    visible: Boolean,
    expanded: Boolean,
    opacity: Float,
    tasks: List<DownloadTaskEntity>,
    metrics: Map<Long, LiveDownloadMetrics>,
    onExpand: (Boolean) -> Unit,
    onClose: () -> Unit,
    onGrabClipboard: () -> Unit,
    onPauseOrResume: (DownloadTaskEntity) -> Unit,
    onOpenTask: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!visible) return

    var offsetX by remember { mutableStateOf(16f) }
    var offsetY by remember { mutableStateOf(220f) }

    val activeTasks = tasks.filter {
        val st = metrics[it.id]?.status ?: it.statusEnum
        st == DownloadStatus.DOWNLOADING || st == DownloadStatus.CONNECTING || st == DownloadStatus.MERGING
    }
    val totalSpeed = activeTasks.sumOf { metrics[it.id]?.speedBytesPerSec ?: it.speedBytesPerSec }

    Box(
        modifier = modifier
            .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
            .alpha(opacity.coerceIn(0.45f, 1f))
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    offsetX = (offsetX + dragAmount.x).coerceIn(0f, 700f)
                    offsetY = (offsetY + dragAmount.y).coerceIn(40f, 1500f)
                }
            }
            .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))
    ) {
        if (!expanded) {
            Surface(
                onClick = { onExpand(true) },
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                shadowElevation = 10.dp,
                modifier = Modifier.testTag("inapp_floating_bubble")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        if (activeTasks.isNotEmpty()) {
                            Text(
                                text = activeTasks.size.toString(),
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.ElectricBolt,
                                contentDescription = "VoltDM floating bubble",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (activeTasks.isNotEmpty()) Formatters.formatSpeed(totalSpeed) else "VoltDM",
                        style = TelemetryMonoStyle.copy(fontSize = 12.sp),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        } else {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
                border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)),
                shadowElevation = 14.dp,
                modifier = Modifier
                    .width(292.dp)
                    .testTag("inapp_floating_panel")
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ElectricBolt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Floating Monitor",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (activeTasks.isNotEmpty()) {
                                    "${activeTasks.size} active • ${Formatters.formatSpeed(totalSpeed)}"
                                } else {
                                    "Ready • Drag anywhere"
                                },
                                style = TelemetryMonoStyle.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        IconButton(onClick = { onExpand(false) }) {
                            Icon(
                                imageVector = Icons.Rounded.Minimize,
                                contentDescription = "Minimize floating window",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = onClose) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close floating window",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    AnimatedVisibility(visible = tasks.isEmpty()) {
                        Text(
                            text = "No downloads yet. Tap Grab Link to capture a URL from your clipboard.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }

                    tasks.take(3).forEach { task ->
                        val m = metrics[task.id]
                        val status = m?.status ?: task.statusEnum
                        val total = m?.totalBytes ?: task.totalBytes
                        val down = m?.downloadedBytes ?: task.downloadedBytes
                        val frac = if (total > 0) (down.toFloat() / total).coerceIn(0f, 1f) else if (status == DownloadStatus.COMPLETED) 1f else 0f
                        val speed = m?.speedBytesPerSec ?: task.speedBytesPerSec
                        val isActive = status == DownloadStatus.DOWNLOADING || status == DownloadStatus.CONNECTING

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp)
                                .clickable { onOpenTask(task.id) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = task.fileName,
                                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
                                        maxLines = 1,
                                        overflow = TextOverflow.MiddleEllipsis
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    SegmentedProgressBar(
                                        segments = m?.segments.orEmpty(),
                                        fallbackFraction = frac,
                                        status = status,
                                        height = 6.dp
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    val eta = m?.etaSeconds ?: task.etaSeconds
                                    Text(
                                        text = if (isActive) {
                                            "${(frac * 100).toInt()}% • ${Formatters.formatSpeed(speed)} • ${Formatters.formatEtaShort(eta)}"
                                        } else {
                                            "${(frac * 100).toInt()}% • ${status.label} • ${if (m?.resumeSupported ?: task.resumeSupported) "Resume:Yes" else "1x"}"
                                        },
                                        style = TelemetryMonoStyle.copy(fontSize = 9.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (status != DownloadStatus.COMPLETED) {
                                    IconButton(onClick = { onPauseOrResume(task) }) {
                                        Icon(
                                            imageVector = if (isActive) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = if (isActive) "Pause" else "Resume",
                                            modifier = Modifier.size(18.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = onGrabClipboard,
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentPaste,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Grab Link",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White
                                )
                            }
                        }
                        Surface(
                            onClick = { onExpand(false) },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.weight(0.6f)
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.OpenInFull,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Bubble",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
