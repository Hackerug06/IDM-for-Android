package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AppSettings
import com.example.data.DownloadFilter
import com.example.data.DownloadSort
import com.example.data.DownloadStatus
import com.example.data.DownloadTaskEntity
import com.example.data.Formatters
import com.example.data.LiveDownloadMetrics
import com.example.ui.components.FileCategoryBadge
import com.example.ui.components.SegmentedProgressBar
import com.example.ui.theme.LocalVoltColors
import com.example.ui.theme.TelemetryMonoStyle

@Composable
fun DownloadsScreen(
    allTasks: List<DownloadTaskEntity>,
    filteredTasks: List<DownloadTaskEntity>,
    liveMetrics: Map<Long, LiveDownloadMetrics>,
    settings: AppSettings,
    activeFilter: DownloadFilter,
    sortMode: DownloadSort,
    searchQuery: String,
    selectedTaskId: Long?,
    onSelectFilter: (DownloadFilter) -> Unit,
    onSelectSort: (DownloadSort) -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectTask: (Long) -> Unit,
    onOpenDetails: (Long) -> Unit,
    onPauseOrResume: (DownloadTaskEntity) -> Unit,
    onDeleteTask: (DownloadTaskEntity) -> Unit,
    onOpenAddUrl: () -> Unit,
    onOpenCaptureSetup: () -> Unit,
    onGrabClipboard: () -> Unit,
    onToggleFloat: () -> Unit,
    onClearCompleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showSortMenu by remember { mutableStateOf(false) }

    val activeCount = allTasks.count {
        val s = liveMetrics[it.id]?.status ?: it.statusEnum
        s == DownloadStatus.DOWNLOADING || s == DownloadStatus.CONNECTING || s == DownloadStatus.MERGING
    }
    val completedCount = allTasks.count {
        (liveMetrics[it.id]?.status ?: it.statusEnum) == DownloadStatus.COMPLETED
    }
    val totalSpeed = allTasks.sumOf {
        val m = liveMetrics[it.id]
        val s = m?.status ?: it.statusEnum
        if (s == DownloadStatus.DOWNLOADING) (m?.speedBytesPerSec ?: it.speedBytesPerSec) else 0L
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Live Telemetry Strip
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TelemetryPill(
                    label = "Active",
                    value = "$activeCount",
                    color = if (activeCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                TelemetryPill(
                    label = "Speed",
                    value = Formatters.formatSpeed(totalSpeed),
                    color = if (totalSpeed > 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                TelemetryPill(
                    label = "Done",
                    value = "$completedCount",
                    color = LocalVoltColors.current.success
                )
                TelemetryPill(
                    label = "Threads",
                    value = if (settings.speedLimitEnabled) "CAP" else "${settings.maxConnections}x",
                    color = if (settings.speedLimitEnabled) LocalVoltColors.current.warning else MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // Category Filter Chips (matching Windows IDM left sidebar tree)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DownloadFilter.entries.forEach { filter ->
                val count = allTasks.count { task ->
                    val s = liveMetrics[task.id]?.status ?: task.statusEnum
                    when (filter) {
                        DownloadFilter.ALL -> true
                        DownloadFilter.UNFINISHED -> s != DownloadStatus.COMPLETED
                        DownloadFilter.FINISHED -> s == DownloadStatus.COMPLETED
                        DownloadFilter.COMPRESSED -> task.categoryEnum.name == "COMPRESSED"
                        DownloadFilter.DOCUMENTS -> task.categoryEnum.name == "DOCUMENTS"
                        DownloadFilter.MUSIC -> task.categoryEnum.name == "MUSIC"
                        DownloadFilter.PROGRAMS -> task.categoryEnum.name == "PROGRAMS"
                        DownloadFilter.VIDEO -> task.categoryEnum.name == "VIDEO"
                        DownloadFilter.GENERAL -> task.categoryEnum.name == "GENERAL"
                    }
                }
                FilterChip(
                    selected = activeFilter == filter,
                    onClick = { onSelectFilter(filter) },
                    label = {
                        Text(
                            text = if (count > 0 && filter != DownloadFilter.ALL) "${filter.label} ($count)" else filter.label,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                )
            }
        }

        // Search + Sort row
        AnimatedVisibility(visible = allTasks.isNotEmpty() || searchQuery.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Search files or URLs...", style = MaterialTheme.typography.bodySmall) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                Box {
                    Surface(
                        onClick = { showSortMenu = true },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Sort, contentDescription = "Sort", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(sortMode.label, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                        DownloadSort.entries.forEach { mode ->
                            DropdownMenuItem(
                                text = { Text(mode.label) },
                                onClick = {
                                    onSelectSort(mode)
                                    showSortMenu = false
                                }
                            )
                        }
                    }
                }
            }
        }

        if (filteredTasks.isEmpty()) {
            EmptyDownloadsState(
                hasAnyTasks = allTasks.isNotEmpty(),
                onOpenAddUrl = onOpenAddUrl,
                onOpenCaptureSetup = onOpenCaptureSetup,
                onGrabClipboard = onGrabClipboard,
                onToggleFloat = onToggleFloat,
                modifier = Modifier.weight(1f)
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (activeFilter == DownloadFilter.FINISHED && completedCount > 0) {
                    item(key = "clear_completed_bar") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = onClearCompleted) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Clear completed list")
                            }
                        }
                    }
                }

                items(filteredTasks, key = { it.id }) { task ->
                    DownloadItemCard(
                        task = task,
                        liveMetric = liveMetrics[task.id],
                        isSelected = selectedTaskId == task.id,
                        onSelect = { onSelectTask(task.id) },
                        onOpenDetails = { onOpenDetails(task.id) },
                        onPauseOrResume = { onPauseOrResume(task) },
                        onDelete = { onDeleteTask(task) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TelemetryPill(
    label: String,
    value: String,
    color: Color
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = TelemetryMonoStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
            color = color
        )
    }
}

@Composable
private fun DownloadItemCard(
    task: DownloadTaskEntity,
    liveMetric: LiveDownloadMetrics?,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onOpenDetails: () -> Unit,
    onPauseOrResume: () -> Unit,
    onDelete: () -> Unit
) {
    val status = liveMetric?.status ?: task.statusEnum
    val total = liveMetric?.totalBytes?.takeIf { it > 0 } ?: task.totalBytes
    val down = liveMetric?.downloadedBytes ?: task.downloadedBytes
    val speed = liveMetric?.speedBytesPerSec ?: task.speedBytesPerSec
    val eta = liveMetric?.etaSeconds ?: task.etaSeconds
    val resumeSupported = liveMetric?.resumeSupported ?: task.resumeSupported
    val frac = if (total > 0) (down.toFloat() / total.toFloat()).coerceIn(0f, 1f) else if (status == DownloadStatus.COMPLETED) 1f else 0f
    val pct = (frac * 100f).toInt()
    val isActive = status == DownloadStatus.DOWNLOADING || status == DownloadStatus.CONNECTING || status == DownloadStatus.MERGING
    val isComplete = status == DownloadStatus.COMPLETED
    val isError = status == DownloadStatus.ERROR

    val borderColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    val bgColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surface

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bgColor,
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("download_item_card_${task.id}")
            .clickable {
                onSelect()
                onOpenDetails()
            }
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FileCategoryBadge(category = task.categoryEnum, size = 40.dp)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.fileName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.MiddleEllipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusChip(status = status)
                        Text(
                            text = if (resumeSupported) "Resume: Yes" else "Single stream",
                            style = TelemetryMonoStyle.copy(fontSize = 9.sp),
                            color = if (resumeSupported) LocalVoltColors.current.success else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Action Button
                IconButton(
                    onClick = onPauseOrResume,
                    modifier = Modifier.testTag("download_action_${task.id}")
                ) {
                    val icon = when {
                        isActive -> Icons.Rounded.Pause
                        isComplete -> Icons.Rounded.OpenInNew
                        else -> Icons.Rounded.PlayArrow
                    }
                    val tint = when {
                        isActive -> LocalVoltColors.current.warning
                        isComplete -> LocalVoltColors.current.success
                        else -> MaterialTheme.colorScheme.primary
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = if (isActive) "Pause" else if (isComplete) "Open" else "Resume",
                        tint = tint,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // Iconic segmented bar
            SegmentedProgressBar(
                segments = liveMetric?.segments.orEmpty(),
                fallbackFraction = frac,
                status = status,
                height = 7.dp
            )

            Spacer(Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (total > 0) {
                        "${Formatters.formatBytes(down)} / ${Formatters.formatBytes(total)} ($pct%)"
                    } else {
                        Formatters.formatBytes(down)
                    },
                    style = TelemetryMonoStyle.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = when {
                        isActive -> "${Formatters.formatSpeed(speed)} • ${Formatters.formatEtaShort(eta)}"
                        isComplete -> "${task.connectionsCount}x completed"
                        isError -> task.errorMessage?.take(24) ?: "Tap to retry"
                        else -> "${task.categoryEnum.label} • ${task.connectionsCount}x"
                    },
                    style = TelemetryMonoStyle.copy(fontSize = 10.sp),
                    color = when {
                        isActive -> MaterialTheme.colorScheme.secondary
                        isError -> MaterialTheme.colorScheme.error
                        isComplete -> LocalVoltColors.current.success
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}

@Composable
private fun StatusChip(status: DownloadStatus) {
    val (bg, fg, icon) = when (status) {
        DownloadStatus.DOWNLOADING, DownloadStatus.CONNECTING, DownloadStatus.MERGING -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.primary,
            null
        )
        DownloadStatus.COMPLETED -> Triple(
            LocalVoltColors.current.success.copy(alpha = 0.16f),
            LocalVoltColors.current.success,
            Icons.Rounded.CheckCircle
        )
        DownloadStatus.ERROR -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.error,
            Icons.Rounded.ErrorOutline
        )
        DownloadStatus.PAUSED -> Triple(
            LocalVoltColors.current.warning.copy(alpha = 0.16f),
            LocalVoltColors.current.warning,
            null
        )
        DownloadStatus.QUEUED -> Triple(
            MaterialTheme.colorScheme.surfaceContainerHigh,
            MaterialTheme.colorScheme.onSurfaceVariant,
            null
        )
    }
    Surface(shape = RoundedCornerShape(6.dp), color = bg) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(11.dp))
                Spacer(Modifier.width(3.dp))
            }
            Text(
                text = status.label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = fg
            )
        }
    }
}

@Composable
private fun EmptyDownloadsState(
    hasAnyTasks: Boolean,
    onOpenAddUrl: () -> Unit,
    onOpenCaptureSetup: () -> Unit,
    onGrabClipboard: () -> Unit,
    onToggleFloat: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.widthIn(max = 420.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!hasAnyTasks) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(172.dp)
                        .clip(RoundedCornerShape(20.dp))
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_empty_downloads_1797971695147),
                        contentDescription = "Segmented high-speed download pipes illustration",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, MaterialTheme.colorScheme.background.copy(alpha = 0.7f))
                                )
                            )
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "Desktop-grade acceleration, zero sign-in",
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Works with Chrome, Firefox, Edge, Brave, Opera, and Samsung Internet. Splits files into up to 32 parallel HTTP segments with live pause & resume.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onOpenAddUrl,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("empty_add_url_btn")
                    ) {
                        Icon(Icons.Rounded.AddLink, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add URL")
                    }
                    OutlinedButton(
                        onClick = onOpenCaptureSetup,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("empty_capture_btn")
                    ) {
                        Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Browsers")
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        onClick = onGrabClipboard,
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(6.dp))
                            Text("Grab Clipboard", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    Surface(
                        onClick = onToggleFloat,
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Layers, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.secondary)
                            Spacer(Modifier.width(6.dp))
                            Text("Floating Window", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            } else {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(40.dp)
                )
                Spacer(Modifier.height(8.dp))
                Text("No matching downloads", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Try switching categories or clearing your search query.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
