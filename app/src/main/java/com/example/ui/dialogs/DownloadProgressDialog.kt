package com.example.ui.dialogs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.DownloadSegmentEntity
import com.example.data.DownloadStatus
import com.example.data.DownloadTaskEntity
import com.example.data.Formatters
import com.example.data.LiveDownloadMetrics
import com.example.data.LiveSegmentState
import com.example.data.SegmentStatus
import com.example.ui.components.FileCategoryBadge
import com.example.ui.components.SegmentedProgressBar
import com.example.ui.components.SpeedSparkline
import com.example.ui.theme.LocalVoltColors
import com.example.ui.theme.TelemetryMonoStyle

/**
 * Iconic Windows IDM 3-Tab Download Progress Dialog.
 * Shows live segmented bar, transfer rate sparkline, resume capability,
 * and per-connection table (N | Downloaded | Info).
 */
@Composable
fun DownloadProgressDialog(
    task: DownloadTaskEntity,
    liveMetric: LiveDownloadMetrics?,
    persistedSegments: List<DownloadSegmentEntity>,
    onDismiss: () -> Unit,
    onPauseOrResume: () -> Unit,
    onCancel: () -> Unit,
    onFloat: () -> Unit,
    onOpenFile: () -> Unit,
    onShareFile: () -> Unit,
    onRefreshUrl: () -> Unit,
    onUpdateSpeedLimit: (Int) -> Unit,
    onUpdateCompletionOptions: (Boolean, Boolean) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showDetails by remember { mutableStateOf(true) }

    val status = liveMetric?.status ?: task.statusEnum
    val totalBytes = liveMetric?.totalBytes?.takeIf { it > 0 } ?: task.totalBytes
    val downloadedBytes = liveMetric?.downloadedBytes ?: task.downloadedBytes
    val speed = liveMetric?.speedBytesPerSec ?: task.speedBytesPerSec
    val eta = liveMetric?.etaSeconds ?: task.etaSeconds
    val resumeSupported = liveMetric?.resumeSupported ?: task.resumeSupported
    val errorMsg = liveMetric?.errorMessage ?: task.errorMessage
    val pct = if (totalBytes > 0) ((downloadedBytes * 100f) / totalBytes).coerceIn(0f, 100f) else if (status == DownloadStatus.COMPLETED) 100f else 0f
    val isActive = status == DownloadStatus.DOWNLOADING || status == DownloadStatus.CONNECTING || status == DownloadStatus.MERGING
    val isComplete = status == DownloadStatus.COMPLETED

    val segments: List<LiveSegmentState> = if (!liveMetric?.segments.isNullOrEmpty()) {
        liveMetric!!.segments
    } else {
        persistedSegments.map {
            LiveSegmentState(
                index = it.segmentIndex,
                startByte = it.startByte,
                endByte = it.endByte,
                downloadedBytes = it.downloadedBytes,
                status = runCatching { SegmentStatus.valueOf(it.status) }.getOrDefault(SegmentStatus.IDLE),
                info = it.statusMessage
            )
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 20.dp)
                .widthIn(max = 540.dp)
                .testTag("idm_progress_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FileCategoryBadge(category = task.categoryEnum, size = 38.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isComplete) "Download complete" else String.format("%.1f%%  %s", pct, task.fileName),
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.MiddleEllipsis
                        )
                        Text(
                            text = if (isActive) {
                                "${Formatters.formatSpeed(speed)} • ${segments.size.coerceAtLeast(1)} connections"
                            } else {
                                status.label
                            },
                            style = TelemetryMonoStyle.copy(fontSize = 11.sp),
                            color = when {
                                isComplete -> LocalVoltColors.current.success
                                status == DownloadStatus.ERROR -> MaterialTheme.colorScheme.error
                                isActive -> MaterialTheme.colorScheme.primary
                                else -> LocalVoltColors.current.warning
                            }
                        )
                    }
                    IconButton(onClick = onFloat, modifier = Modifier.testTag("progress_dialog_float")) {
                        Icon(Icons.Rounded.Layers, contentDescription = "Move to floating window", modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("progress_dialog_close")) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close dialog", modifier = Modifier.size(20.dp))
                    }
                }

                // Classic 3-tab IDM bar
                val tabs = listOf("Download status", "Speed Limiter", "On completion")
                PrimaryTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    tabs.forEachIndexed { idx, label ->
                        Tab(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            text = {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 520.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    when (selectedTab) {
                        0 -> {
                            // URL readout
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = task.url,
                                    style = TelemetryMonoStyle.copy(fontSize = 10.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                )
                            }

                            Spacer(Modifier.height(12.dp))

                            // Key-Value telemetry grid (classic Windows IDM rows)
                            TelemetryRow("Status", errorMsg ?: status.label, valueColor = when {
                                status == DownloadStatus.ERROR -> MaterialTheme.colorScheme.error
                                isComplete -> LocalVoltColors.current.success
                                isActive -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurface
                            })
                            TelemetryRow("File size", if (totalBytes > 0) "${Formatters.formatBytes(totalBytes)} (${Formatters.formatBytesExact(totalBytes)} B)" else "Unknown")
                            TelemetryRow(
                                "Downloaded",
                                "${Formatters.formatBytes(downloadedBytes)} (${String.format("%.2f%%", pct)})"
                            )
                            TelemetryRow("Transfer rate", if (isActive) Formatters.formatSpeed(speed) else "—", valueColor = MaterialTheme.colorScheme.secondary)
                            TelemetryRow("Time left", if (isActive) Formatters.formatEta(eta) else if (isComplete) "Done" else "—")
                            TelemetryRow(
                                "Resume capability",
                                if (resumeSupported) "Yes" else "No",
                                valueColor = if (resumeSupported) LocalVoltColors.current.success else LocalVoltColors.current.warning
                            )

                            Spacer(Modifier.height(12.dp))

                            // Overall + Segmented Bar
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Start positions & download progress by connections",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${segments.size.coerceAtLeast(1)}x",
                                    style = TelemetryMonoStyle.copy(fontSize = 11.sp),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            SegmentedProgressBar(
                                segments = segments,
                                fallbackFraction = pct / 100f,
                                status = status,
                                height = 14.dp
                            )

                            if (!liveMetric?.speedHistory.isNullOrEmpty() && isActive) {
                                Spacer(Modifier.height(10.dp))
                                SpeedSparkline(samplesKbps = liveMetric!!.speedHistory)
                            }

                            Spacer(Modifier.height(12.dp))

                            // Hide / Show Details Toggle
                            OutlinedButton(
                                onClick = { showDetails = !showDetails },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = if (showDetails) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(if (showDetails) "Hide Details" else "Show Details")
                            }

                            AnimatedVisibility(visible = showDetails) {
                                Column(modifier = Modifier.padding(top = 10.dp)) {
                                    // Table header: N | Downloaded | Info
                                    Surface(
                                        shape = RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Text("N", style = TelemetryMonoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold), modifier = Modifier.width(28.dp))
                                            Text("Downloaded", style = TelemetryMonoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold), modifier = Modifier.width(102.dp))
                                            Text("Info", style = TelemetryMonoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f))
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(bottomStart = 10.dp, bottomEnd = 10.dp),
                                        color = LocalVoltColors.current.telemetryBg,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column {
                                            if (segments.isEmpty()) {
                                                Text(
                                                    text = "Connection table initializes when transfer begins.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(10.dp)
                                                )
                                            } else {
                                                segments.forEachIndexed { i, seg ->
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(horizontal = 10.dp, vertical = 5.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(
                                                            text = "${seg.index + 1}",
                                                            style = TelemetryMonoStyle.copy(fontSize = 11.sp),
                                                            color = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.width(28.dp)
                                                        )
                                                        Text(
                                                            text = Formatters.formatBytes(seg.downloadedBytes),
                                                            style = TelemetryMonoStyle.copy(fontSize = 11.sp),
                                                            modifier = Modifier.width(102.dp)
                                                        )
                                                        Text(
                                                            text = seg.info,
                                                            style = TelemetryMonoStyle.copy(fontSize = 11.sp),
                                                            color = when (seg.status) {
                                                                SegmentStatus.COMPLETE -> LocalVoltColors.current.success
                                                                SegmentStatus.ERROR -> MaterialTheme.colorScheme.error
                                                                SegmentStatus.RECEIVING -> MaterialTheme.colorScheme.secondary
                                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                            },
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                    }
                                                    if (i < segments.lastIndex) {
                                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (status == DownloadStatus.ERROR || status == DownloadStatus.PAUSED) {
                                Spacer(Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = onRefreshUrl,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Refresh download address")
                                }
                            }
                        }

                        1 -> {
                            // Speed Limiter Tab
                            var enabled by remember(task.speedLimitBytesPerSec) { mutableStateOf(task.speedLimitBytesPerSec > 0) }
                            var kbpsText by remember(task.speedLimitBytesPerSec) {
                                mutableStateOf(if (task.speedLimitBytesPerSec > 0) (task.speedLimitBytesPerSec / 1024L).toString() else "512")
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text("Per-file Speed Limiter", style = MaterialTheme.typography.titleMedium)
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = enabled,
                                    onCheckedChange = {
                                        enabled = it
                                        val kbps = kbpsText.toIntOrNull()?.coerceAtLeast(16) ?: 512
                                        onUpdateSpeedLimit(if (it) kbps else 0)
                                    }
                                )
                                Text("Use Speed Limiter for this file", style = MaterialTheme.typography.bodyMedium)
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = kbpsText,
                                onValueChange = { kbpsText = it.filter { ch -> ch.isDigit() } },
                                label = { Text("Maximum download speed (KB/s)") },
                                enabled = enabled,
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                listOf(128, 256, 512, 1024, 2048).forEach { preset ->
                                    Surface(
                                        onClick = {
                                            enabled = true
                                            kbpsText = preset.toString()
                                            onUpdateSpeedLimit(preset)
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (enabled && kbpsText == preset.toString()) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(vertical = 10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = if (preset >= 1024) "${preset / 1024}M" else "${preset}K",
                                                style = TelemetryMonoStyle.copy(fontSize = 11.sp)
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    val kbps = kbpsText.toIntOrNull()?.coerceAtLeast(16) ?: 512
                                    onUpdateSpeedLimit(if (enabled) kbps else 0)
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Apply Speed Limit")
                            }
                        }

                        2 -> {
                            // Completion Options Tab
                            var showComplete by remember(task.showCompleteDialog) { mutableStateOf(task.showCompleteDialog) }
                            var autoOpen by remember(task.openOnComplete) { mutableStateOf(task.openOnComplete) }
                            Text("Options on completion", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = showComplete,
                                    onCheckedChange = {
                                        showComplete = it
                                        onUpdateCompletionOptions(autoOpen, it)
                                    }
                                )
                                Text("Show download complete dialog", style = MaterialTheme.typography.bodyMedium)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = autoOpen,
                                    onCheckedChange = {
                                        autoOpen = it
                                        onUpdateCompletionOptions(it, showComplete)
                                    }
                                )
                                Text("Automatically open file when finished", style = MaterialTheme.typography.bodyMedium)
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "Saved to: ${task.savePath.ifBlank { "Downloads/VoltDM/${task.categoryEnum.folderName}/${task.fileName}" }}",
                                style = TelemetryMonoStyle.copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Footer Buttons
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isComplete) {
                        OutlinedButton(
                            onClick = onShareFile,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share")
                        }
                        Button(
                            onClick = onOpenFile,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Open File")
                        }
                    } else {
                        OutlinedButton(
                            onClick = onCancel,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.weight(0.85f)
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = onPauseOrResume,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.15f)
                                .testTag("progress_dialog_pause_resume")
                        ) {
                            Icon(
                                imageVector = if (isActive) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (isActive) "Pause" else "Resume")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryRow(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(118.dp)
        )
        Text(
            text = value,
            style = TelemetryMonoStyle.copy(fontSize = 11.sp),
            color = valueColor,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
