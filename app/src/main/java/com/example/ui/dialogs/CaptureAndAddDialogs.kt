package com.example.ui.dialogs

import android.content.ClipboardManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.AppSettings
import com.example.data.BatchUrlGenerator
import com.example.data.CaptureCandidate
import com.example.data.DownloadCategory
import com.example.data.DownloadQueueEntity
import com.example.data.DownloadTaskEntity
import com.example.data.Formatters
import com.example.data.ThemeMode
import com.example.ui.components.FileCategoryBadge
import com.example.ui.theme.LocalVoltColors
import com.example.ui.theme.TelemetryMonoStyle

/**
 * Iconic Windows IDM "Download File Info" popup shown whenever a URL is captured
 * from a browser, Share menu, Clipboard, or the built-in Smart Sniffer.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadFileInfoDialog(
    candidate: CaptureCandidate,
    queues: List<DownloadQueueEntity>,
    defaultConnections: Int,
    onDismiss: () -> Unit,
    onStartDownload: (
        url: String,
        fileName: String,
        category: DownloadCategory,
        queueId: Long,
        connections: Int,
        startNow: Boolean
    ) -> Unit
) {
    var fileName by remember(candidate.suggestedFileName) { mutableStateOf(candidate.suggestedFileName) }
    var selectedCategory by remember(candidate.probed?.category, candidate.suggestedFileName) {
        mutableStateOf(
            candidate.probed?.category
                ?: DownloadCategory.fromFileNameOrMime(candidate.suggestedFileName, candidate.mimeType)
        )
    }
    var selectedQueueId by remember(queues) { mutableLongStateOf(queues.firstOrNull()?.id ?: 1L) }
    var connections by remember { mutableIntStateOf(defaultConnections) }
    var categoryMenuOpen by remember { mutableStateOf(false) }
    var queueMenuOpen by remember { mutableStateOf(false) }

    val probedSize = candidate.probed?.totalBytes?.takeIf { it > 0 } ?: candidate.knownSize
    val resumeYes = candidate.probed?.resumeSupported == true

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .widthIn(max = 500.dp)
                .testTag("download_file_info_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
                        .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FileCategoryBadge(category = selectedCategory, size = 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Download File Info", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Captured via ${candidate.sourceLabel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // URL + Size/Resume bar
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = candidate.url,
                                style = TelemetryMonoStyle.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (candidate.isProbing) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                    Text("Probing file size & resume support...", style = MaterialTheme.typography.labelMedium)
                                } else {
                                    Text(
                                        text = "Size: ${Formatters.formatBytes(probedSize)}",
                                        style = TelemetryMonoStyle.copy(fontSize = 11.sp),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Resume: ${if (resumeYes) "Yes" else "Auto"}",
                                        style = TelemetryMonoStyle.copy(fontSize = 11.sp),
                                        color = if (resumeYes) LocalVoltColors.current.success else LocalVoltColors.current.warning
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = fileName,
                        onValueChange = { fileName = it },
                        label = { Text("Save As (Filename)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("capture_filename_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        ExposedDropdownMenuBox(
                            expanded = categoryMenuOpen,
                            onExpandedChange = { categoryMenuOpen = it },
                            modifier = Modifier.weight(1f)
                        ) {
                            OutlinedTextField(
                                value = selectedCategory.label,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Category") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(categoryMenuOpen) },
                                modifier = Modifier
                                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                            )
                            ExposedDropdownMenu(
                                expanded = categoryMenuOpen,
                                onDismissRequest = { categoryMenuOpen = false }
                            ) {
                                DownloadCategory.entries.forEach { cat ->
                                    DropdownMenuItem(
                                        text = { Text(cat.label) },
                                        onClick = {
                                            selectedCategory = cat
                                            categoryMenuOpen = false
                                        }
                                    )
                                }
                            }
                        }

                        ExposedDropdownMenuBox(
                            expanded = queueMenuOpen,
                            onExpandedChange = { queueMenuOpen = it },
                            modifier = Modifier.weight(1f)
                        ) {
                            val qName = queues.find { it.id == selectedQueueId }?.name ?: "Main Queue"
                            OutlinedTextField(
                                value = qName,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Queue") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(queueMenuOpen) },
                                modifier = Modifier
                                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                            )
                            ExposedDropdownMenu(
                                expanded = queueMenuOpen,
                                onDismissRequest = { queueMenuOpen = false }
                            ) {
                                queues.forEach { q ->
                                    DropdownMenuItem(
                                        text = { Text(q.name) },
                                        onClick = {
                                            selectedQueueId = q.id
                                            queueMenuOpen = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = "Save to: Downloads/VoltDM/${selectedCategory.folderName}/",
                        style = TelemetryMonoStyle.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Threads:", style = MaterialTheme.typography.labelLarge)
                        listOf(1, 4, 8, 16, 24, 32).forEach { count ->
                            FilterChip(
                                selected = connections == count,
                                onClick = { connections = count },
                                label = { Text("${count}x") }
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onStartDownload(candidate.url, fileName, selectedCategory, selectedQueueId, connections, false)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Later", maxLines = 1)
                    }
                    Button(
                        onClick = {
                            onStartDownload(candidate.url, fileName, selectedCategory, selectedQueueId, connections, true)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1.4f)
                            .testTag("capture_start_download_button")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Start Download", maxLines = 1)
                    }
                }
            }
        }
    }
}

/**
 * Add URL / Batch Wildcard Download Dialog with optional Referer, Cookie, User-Agent, and Auth.
 */
@Composable
fun AddUrlDialog(
    queues: List<DownloadQueueEntity>,
    onDismiss: () -> Unit,
    onProbeSingle: (url: String, referer: String?, userAgent: String?, cookie: String?) -> Unit,
    onAddBatch: (pattern: String, queueId: Long, startNow: Boolean, referer: String?, userAgent: String?, cookie: String?, auth: String?) -> Unit
) {
    val context = LocalContext.current
    var urlInput by remember { mutableStateOf("") }
    var showAdvanced by remember { mutableStateOf(false) }
    var referer by remember { mutableStateOf("") }
    var userAgent by remember { mutableStateOf("") }
    var cookie by remember { mutableStateOf("") }
    var authHeader by remember { mutableStateOf("") }
    val defaultQueueId = queues.firstOrNull()?.id ?: 1L
    val batchPreviewCount = remember(urlInput) {
        if (urlInput.contains('[') && urlInput.contains(']')) {
            BatchUrlGenerator.expandPattern(urlInput).size
        } else 1
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .widthIn(max = 500.dp)
                .testTag("add_url_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.AddLink, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Text("Enter new address to download", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("Address (URL or batch pattern)") },
                        placeholder = { Text("https://example.com/file.zip or file[01-10].zip") },
                        maxLines = 3,
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    val cm = context.getSystemService(ClipboardManager::class.java)
                                    val clip = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                                    val found = Formatters.extractFirstHttpUrl(clip) ?: clip?.trim().orEmpty()
                                    if (found.isNotBlank()) urlInput = found
                                }
                            ) {
                                Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste URL")
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_url_input")
                    )

                    if (batchPreviewCount > 1) {
                        Text(
                            text = "Batch pattern detected: $batchPreviewCount files will be added.",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    } else {
                        Text(
                            text = "Tip: Use wildcards like file[01-05].zip to queue batch downloads just like desktop IDM.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAdvanced = !showAdvanced }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Authorization & browser headers",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = if (showAdvanced) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    AnimatedVisibility(visible = showAdvanced) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = referer,
                                onValueChange = { referer = it },
                                label = { Text("Referer (optional)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = userAgent,
                                onValueChange = { userAgent = it },
                                label = { Text("User-Agent (optional)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = cookie,
                                onValueChange = { cookie = it },
                                label = { Text("Cookie (optional)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = authHeader,
                                onValueChange = { authHeader = it },
                                label = { Text("Authorization header (optional)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (urlInput.isNotBlank()) {
                                onAddBatch(
                                    urlInput,
                                    defaultQueueId,
                                    false,
                                    referer.takeIf { it.isNotBlank() },
                                    userAgent.takeIf { it.isNotBlank() },
                                    cookie.takeIf { it.isNotBlank() },
                                    authHeader.takeIf { it.isNotBlank() }
                                )
                                onDismiss()
                            }
                        },
                        enabled = urlInput.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Queue Later")
                    }
                    Button(
                        onClick = {
                            if (batchPreviewCount > 1) {
                                onAddBatch(
                                    urlInput,
                                    defaultQueueId,
                                    true,
                                    referer.takeIf { it.isNotBlank() },
                                    userAgent.takeIf { it.isNotBlank() },
                                    cookie.takeIf { it.isNotBlank() },
                                    authHeader.takeIf { it.isNotBlank() }
                                )
                                onDismiss()
                            } else if (urlInput.isNotBlank()) {
                                onProbeSingle(
                                    urlInput,
                                    referer.takeIf { it.isNotBlank() },
                                    userAgent.takeIf { it.isNotBlank() },
                                    cookie.takeIf { it.isNotBlank() }
                                )
                                onDismiss()
                            }
                        },
                        enabled = urlInput.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("add_url_ok_button")
                    ) {
                        Text("OK")
                    }
                }
            }
        }
    }
}

@Composable
fun DownloadCompleteDialog(
    task: DownloadTaskEntity,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onOpenFolder: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = LocalVoltColors.current.success,
                modifier = Modifier.size(36.dp)
            )
        },
        title = { Text("Download complete") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(task.fileName, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "Downloaded: ${Formatters.formatBytes(task.totalBytes)}",
                    style = TelemetryMonoStyle.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Saved to: ${task.savePath}",
                    style = TelemetryMonoStyle.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onShare, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Share")
                    }
                    OutlinedButton(onClick = onOpenFolder, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Folder")
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onOpen()
                onDismiss()
            }) {
                Text("Open")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun OptionsDialog(
    settings: AppSettings,
    onDismiss: () -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(max = 520.dp)
                .testTag("options_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Text("VoltDM Configuration", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 500.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Connection
                    Text("Connection", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    Column {
                        Text(
                            text = "Default max connections per file: ${settings.maxConnections}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(1, 2, 4, 8, 12, 16, 24, 32).forEach { count ->
                                FilterChip(
                                    selected = settings.maxConnections == count,
                                    onClick = { onUpdateSettings { it.copy(maxConnections = count) } },
                                    label = { Text("$count") }
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Wi-Fi only downloads", style = MaterialTheme.typography.bodyMedium)
                            Text("Pause transfers on cellular data", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = settings.wifiOnly,
                            onCheckedChange = { checked -> onUpdateSettings { it.copy(wifiOnly = checked) } }
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Global Speed Limiter
                    Text("Speed Limiter", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Enable global speed limit", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = settings.speedLimitEnabled,
                            onCheckedChange = { on -> onUpdateSettings { it.copy(speedLimitEnabled = on) } }
                        )
                    }
                    AnimatedVisibility(visible = settings.speedLimitEnabled) {
                        Column {
                            Text(
                                text = "Cap: ${settings.speedLimitKbps} KB/s (${String.format("%.2f", settings.speedLimitKbps / 1024f)} MB/s)",
                                style = TelemetryMonoStyle.copy(fontSize = 11.sp)
                            )
                            Slider(
                                value = settings.speedLimitKbps.toFloat().coerceIn(64f, 8192f),
                                onValueChange = { v -> onUpdateSettings { it.copy(speedLimitKbps = v.toInt()) } },
                                valueRange = 64f..8192f
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Capture & Floating
                    Text("Capture & Completion", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    SettingSwitchRow(
                        title = "Auto-resolve public share links",
                        subtitle = "Unwrap Google Drive, Dropbox, GitHub & OneDrive links directly without login pages",
                        checked = settings.autoResolveDirectLinks,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(autoResolveDirectLinks = v) } }
                    )
                    SettingSwitchRow(
                        title = "Open IDM progress dialog automatically",
                        subtitle = "Launch segmented connection window as soon as a download starts",
                        checked = settings.autoOpenProgressDialog,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(autoOpenProgressDialog = v) } }
                    )
                    SettingSwitchRow(
                        title = "Auto-capture clipboard links",
                        subtitle = "Detect copied file URLs when opening VoltDM",
                        checked = settings.autoCaptureClipboard,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(autoCaptureClipboard = v) } }
                    )
                    SettingSwitchRow(
                        title = "Show download complete dialog",
                        subtitle = "Open IDM summary dialog on finish",
                        checked = settings.showCompleteDialog,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(showCompleteDialog = v) } }
                    )
                    SettingSwitchRow(
                        title = "Vibrate on completion",
                        subtitle = "Haptic confirmation when file finishes",
                        checked = settings.completionSound,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(completionSound = v) } }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Theme
                    Text("Appearance", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { onUpdateSettings { it.copy(themeMode = mode) } },
                                label = { Text(mode.label) }
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(onClick = onDismiss, shape = RoundedCornerShape(10.dp)) {
                        Text("Done")
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun RefreshUrlDialog(
    task: DownloadTaskEntity,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var newUrl by remember(task.url) { mutableStateOf(task.url) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Refresh download address") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Paste the updated link for \"${task.fileName}\" to resume without losing ${Formatters.formatBytes(task.downloadedBytes)} already downloaded.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = newUrl,
                    onValueChange = { newUrl = it },
                    label = { Text("New URL") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(newUrl) }) { Text("Update") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun DeleteConfirmDialog(
    task: DownloadTaskEntity,
    onDismiss: () -> Unit,
    onConfirm: (deleteFile: Boolean) -> Unit
) {
    var deleteFile by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete download?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(task.fileName, style = MaterialTheme.typography.titleSmall)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { deleteFile = !deleteFile }
                ) {
                    Checkbox(checked = deleteFile, onCheckedChange = { deleteFile = it })
                    Text("Also delete downloaded file from device", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(deleteFile) }) { Text("Delete") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
