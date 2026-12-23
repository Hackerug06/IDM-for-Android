package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Queue
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DownloadQueueEntity
import com.example.data.DownloadStatus
import com.example.data.DownloadTaskEntity
import com.example.data.Formatters
import com.example.ui.theme.LocalVoltColors
import com.example.ui.theme.TelemetryMonoStyle

@Composable
fun QueuesScreen(
    queues: List<DownloadQueueEntity>,
    tasks: List<DownloadTaskEntity>,
    onStartQueue: (Long) -> Unit,
    onStopQueue: (Long) -> Unit,
    onCreateQueue: (name: String, maxConcurrent: Int, wifiOnly: Boolean) -> Unit,
    onUpdateQueue: (DownloadQueueEntity) -> Unit,
    onDeleteQueue: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var showCreateDialog by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Scheduler & Queues", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Manage concurrent downloads, Wi-Fi rules & schedules",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(
                onClick = { showCreateDialog = true },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("create_queue_btn")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("New")
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(queues, key = { it.id }) { queue ->
                val queueTasks = tasks.filter { it.queueId == queue.id }
                val activeCount = queueTasks.count {
                    it.statusEnum == DownloadStatus.DOWNLOADING || it.statusEnum == DownloadStatus.CONNECTING
                }
                val queuedCount = queueTasks.count {
                    it.statusEnum == DownloadStatus.QUEUED || it.statusEnum == DownloadStatus.PAUSED
                }
                val doneCount = queueTasks.count { it.statusEnum == DownloadStatus.COMPLETED }

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        if (queue.isRunning) 1.5.dp else 1.dp,
                        if (queue.isRunning) LocalVoltColors.current.success else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Queue,
                                contentDescription = null,
                                tint = if (queue.isRunning) LocalVoltColors.current.success else MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(queue.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "$activeCount active • $queuedCount waiting • $doneCount done",
                                    style = TelemetryMonoStyle.copy(fontSize = 11.sp),
                                    color = if (queue.isRunning) LocalVoltColors.current.success else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!queue.isSystemQueue) {
                                IconButton(onClick = { onDeleteQueue(queue.id) }) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete queue",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        // Max concurrent files selector
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Files at once:", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                            listOf(1, 2, 3, 5).forEach { count ->
                                FilterChip(
                                    selected = queue.maxConcurrent == count,
                                    onClick = { onUpdateQueue(queue.copy(maxConcurrent = count)) },
                                    label = { Text("$count") }
                                )
                            }
                        }

                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.secondary)
                                Spacer(Modifier.width(6.dp))
                                Text("Wi-Fi only", style = MaterialTheme.typography.bodyMedium)
                            }
                            Switch(
                                checked = queue.wifiOnly,
                                onCheckedChange = { onUpdateQueue(queue.copy(wifiOnly = it)) }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(6.dp))
                                Column {
                                    Text("Schedule window", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "${Formatters.formatTime(queue.startHour, queue.startMinute)} → ${Formatters.formatTime(queue.stopHour, queue.stopMinute)}",
                                        style = TelemetryMonoStyle.copy(fontSize = 10.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = queue.scheduleEnabled,
                                onCheckedChange = { onUpdateQueue(queue.copy(scheduleEnabled = it)) }
                            )
                        }

                        Spacer(Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (queue.isRunning) {
                                OutlinedButton(
                                    onClick = { onStopQueue(queue.id) },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Stop Queue")
                                }
                            } else {
                                Button(
                                    onClick = { onStartQueue(queue.id) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Start Queue Now")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var maxConcurrent by remember { mutableIntStateOf(2) }
        var wifiOnly by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Create Download Queue") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Queue name") },
                        placeholder = { Text("e.g. Night Downloads") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Simultaneous downloads: $maxConcurrent", style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1, 2, 3, 4).forEach { c ->
                            FilterChip(
                                selected = maxConcurrent == c,
                                onClick = { maxConcurrent = c },
                                label = { Text("$c") }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Wi-Fi only", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = wifiOnly, onCheckedChange = { wifiOnly = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateQueue(name, maxConcurrent, wifiOnly)
                        showCreateDialog = false
                    },
                    enabled = name.isNotBlank()
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            }
        )
    }
}
