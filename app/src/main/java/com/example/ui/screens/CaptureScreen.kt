package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.AppSettings
import com.example.engine.DownloadNotificationHelper
import com.example.service.FloatingWindowService
import com.example.ui.theme.LocalVoltColors
import com.example.ui.theme.TelemetryMonoStyle

/**
 * External Browser Integration & Always-On Floating Window Hub.
 * Zero built-in browser — works across Chrome, Firefox, Edge, Brave, Opera,
 * Samsung Internet, Vivaldi, DuckDuckGo, and any other Android browser.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CaptureScreen(
    settings: AppSettings,
    isFloatingServiceRunning: Boolean,
    inAppFloatVisible: Boolean,
    onToggleSystemFloat: () -> Unit,
    onToggleInAppFloat: () -> Unit,
    onGrabClipboard: () -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onAddExtension: (String) -> Unit,
    onRemoveExtension: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var hasOverlayPerm by remember { mutableStateOf(FloatingWindowService.canDrawOverlays(context)) }
    var hasNotifPerm by remember { mutableStateOf(DownloadNotificationHelper.canPostNotifications(context)) }
    var extInput by remember { mutableStateOf("") }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPerm = granted
    }

    val overlayLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        hasOverlayPerm = FloatingWindowService.canDrawOverlays(context)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlayPerm = FloatingWindowService.canDrawOverlays(context)
                hasNotifPerm = DownloadNotificationHelper.canPostNotifications(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Hero Floating Window Controller Card
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                border = BorderStroke(
                    1.2.dp,
                    if (isFloatingServiceRunning || inAppFloatVisible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Layers,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Always-On Floating Window", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = when {
                                    isFloatingServiceRunning -> "Active over every browser & app"
                                    inAppFloatVisible -> "Active in preview mode"
                                    else -> "Floating bubble is stopped"
                                },
                                style = TelemetryMonoStyle.copy(fontSize = 11.sp),
                                color = if (isFloatingServiceRunning || inAppFloatVisible) LocalVoltColors.current.success else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Keep a draggable VoltDM mini window with segmented Windows-style progress bars floating over Chrome, Firefox, Edge, Brave, Opera, and every other browser.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                hasOverlayPerm = FloatingWindowService.canDrawOverlays(context)
                                onToggleSystemFloat()
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.2f)
                                .testTag("capture_toggle_system_float")
                        ) {
                            Icon(Icons.Rounded.ElectricBolt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isFloatingServiceRunning) "Stop Overlay" else "Start Overlay")
                        }
                        OutlinedButton(
                            onClick = onToggleInAppFloat,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("capture_toggle_inapp_float")
                        ) {
                            Text(if (inAppFloatVisible) "Hide Preview" else "Preview Float")
                        }
                    }
                }
            }
        }

        // No Sign-In & Direct Public Link Resolution Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = LocalVoltColors.current.success.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, LocalVoltColors.current.success.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.LockOpen, contentDescription = null, tint = LocalVoltColors.current.success, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("No Sign-In / Direct Guest Downloads", style = MaterialTheme.typography.titleSmall, color = LocalVoltColors.current.success)
                    }
                    Text(
                        text = "VoltDM never requires an account, login, or sign-up. It also automatically unwraps public preview pages (Google Drive, Dropbox, GitHub, OneDrive) straight to direct file download links.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Auto-resolve public share links", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = settings.autoResolveDirectLinks,
                            onCheckedChange = { on -> onUpdateSettings { it.copy(autoResolveDirectLinks = on) } }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Open Windows-style progress window", style = MaterialTheme.typography.bodyMedium)
                            Text("Show segmented connection dialog automatically on start", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = settings.autoOpenProgressDialog,
                            onCheckedChange = { on -> onUpdateSettings { it.copy(autoOpenProgressDialog = on) } }
                        )
                    }
                }
            }
        }

        // System Permissions Section
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Required Permissions", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)

                    PermissionRow(
                        title = "Display over other apps",
                        subtitle = "Required for the floating bubble over every browser",
                        granted = hasOverlayPerm,
                        actionLabel = if (hasOverlayPerm) "Granted" else "Allow",
                        onClick = {
                            val intent = Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:${context.packageName}")
                            )
                            overlayLauncher.launch(intent)
                        }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    PermissionRow(
                        title = "Notifications",
                        subtitle = "Shows live download progress & completion alerts",
                        granted = hasNotifPerm,
                        actionLabel = if (hasNotifPerm) "Granted" else "Allow",
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Open by Default (Link Handler)", style = MaterialTheme.typography.titleSmall)
                            Text("Let VoltDM catch file links directly from all browsers", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = {
                                val intent = Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.parse("package:${context.packageName}")
                                )
                                runCatching { context.startActivity(intent) }
                            },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Open")
                        }
                    }
                }
            }
        }

        // Works in ALL Browsers Section
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Works in Every Android Browser", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("Chrome", "Firefox", "Edge", "Brave", "Opera", "Samsung Internet", "Vivaldi", "DuckDuckGo", "Kiwi").forEach { browser ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Text(
                                    text = browser,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                    CaptureMethodRow(
                        icon = Icons.Rounded.Link,
                        title = "1. Direct File Links (Open With)",
                        desc = "Tap any .zip, .rar, .7z, .pdf, .mp4, .mkv, .mp3, .iso, .exe, or office download link in any browser → choose VoltDM."
                    )
                    CaptureMethodRow(
                        icon = Icons.Rounded.Share,
                        title = "2. Share → VoltDM",
                        desc = "In any browser menu, tap Share → VoltDM to immediately pop the Download File Info window."
                    )
                    CaptureMethodRow(
                        icon = Icons.Rounded.TextFields,
                        title = "3. Select URL Text → VoltDM",
                        desc = "Highlight any download link in any browser or chat app and tap VoltDM in the floating text menu."
                    )
                    CaptureMethodRow(
                        icon = Icons.Rounded.ContentPaste,
                        title = "4. Copy Link + Floating Grab",
                        desc = "Copy any link, then tap the floating VoltDM bubble → Grab Link (or return to VoltDM for auto-capture)."
                    )
                }
            }
        }

        // Floating Bubble & Clipboard Controls
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Floating Bubble & Clipboard", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "Bubble opacity: ${(settings.bubbleOpacity * 100).toInt()}%",
                        style = TelemetryMonoStyle.copy(fontSize = 11.sp)
                    )
                    Slider(
                        value = settings.bubbleOpacity,
                        onValueChange = { op -> onUpdateSettings { it.copy(bubbleOpacity = op) } },
                        valueRange = 0.45f..1f
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-capture copied links", style = MaterialTheme.typography.bodyMedium)
                            Text("Detects copied file URLs automatically", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = settings.autoCaptureClipboard,
                            onCheckedChange = { on -> onUpdateSettings { it.copy(autoCaptureClipboard = on) } }
                        )
                    }
                    OutlinedButton(onClick = onGrabClipboard, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                        Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Grab URL From Clipboard Now")
                    }
                }
            }
        }

        // Monitored File Extensions (Windows IDM Style)
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Automatically Capture File Types (${settings.monitoredExtensions.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = extInput,
                            onValueChange = { extInput = it.uppercase().filter { ch -> ch.isLetterOrDigit() }.take(8) },
                            placeholder = { Text("Add ext (e.g. TORRENT)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                if (extInput.isNotBlank()) {
                                    onAddExtension(extInput)
                                    extInput = ""
                                }
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add extension", modifier = Modifier.size(18.dp))
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        settings.monitoredExtensions.sorted().forEach { ext ->
                            InputChip(
                                selected = false,
                                onClick = { onRemoveExtension(ext) },
                                label = { Text(ext, style = TelemetryMonoStyle.copy(fontSize = 10.sp)) },
                                trailingIcon = {
                                    Icon(Icons.Rounded.Close, contentDescription = "Remove $ext", modifier = Modifier.size(14.dp))
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
            contentDescription = null,
            tint = if (granted) LocalVoltColors.current.success else LocalVoltColors.current.warning,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        if (granted) {
            Text(actionLabel, style = MaterialTheme.typography.labelLarge, color = LocalVoltColors.current.success)
        } else {
            Button(onClick = onClick, shape = RoundedCornerShape(10.dp)) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun CaptureMethodRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    desc: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp).padding(top = 2.dp))
        Spacer(Modifier.width(10.dp))
        Column {
            Text(title, style = MaterialTheme.typography.labelLarge)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
