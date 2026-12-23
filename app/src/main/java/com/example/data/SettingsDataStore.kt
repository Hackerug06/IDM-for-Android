package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.voltSettingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "voltdm_settings")

class SettingsRepository(private val context: Context) {
    private object Keys {
        val MAX_CONNECTIONS = intPreferencesKey("max_connections")
        val SPEED_LIMIT_ENABLED = booleanPreferencesKey("speed_limit_enabled")
        val SPEED_LIMIT_KBPS = intPreferencesKey("speed_limit_kbps")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only")
        val AUTO_RETRY_COUNT = intPreferencesKey("auto_retry_count")
        val TIMEOUT_SECONDS = intPreferencesKey("timeout_seconds")
        val SHOW_FLOATING_BUBBLE = booleanPreferencesKey("show_floating_bubble")
        val AUTO_CAPTURE_CLIPBOARD = booleanPreferencesKey("auto_capture_clipboard")
        val AUTO_RESOLVE_DIRECT_LINKS = booleanPreferencesKey("auto_resolve_direct_links")
        val AUTO_OPEN_PROGRESS_DIALOG = booleanPreferencesKey("auto_open_progress_dialog")
        val BUBBLE_OPACITY = floatPreferencesKey("bubble_opacity")
        val SNAP_BUBBLE_TO_EDGE = booleanPreferencesKey("snap_bubble_to_edge")
        val MONITORED_EXTENSIONS = stringSetPreferencesKey("monitored_extensions")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val COMPLETION_SOUND = booleanPreferencesKey("completion_sound")
        val SHOW_COMPLETE_DIALOG = booleanPreferencesKey("show_complete_dialog")
        val AUTO_OPEN_ON_COMPLETE = booleanPreferencesKey("auto_open_on_complete")
    }

    val settingsFlow: Flow<AppSettings> = context.voltSettingsDataStore.data.map { prefs ->
        AppSettings(
            maxConnections = (prefs[Keys.MAX_CONNECTIONS] ?: 8).coerceIn(1, 32),
            speedLimitEnabled = prefs[Keys.SPEED_LIMIT_ENABLED] ?: false,
            speedLimitKbps = (prefs[Keys.SPEED_LIMIT_KBPS] ?: 1024).coerceAtLeast(16),
            wifiOnly = prefs[Keys.WIFI_ONLY] ?: false,
            autoRetryCount = (prefs[Keys.AUTO_RETRY_COUNT] ?: 3).coerceIn(0, 10),
            timeoutSeconds = (prefs[Keys.TIMEOUT_SECONDS] ?: 30).coerceIn(10, 120),
            showFloatingBubble = prefs[Keys.SHOW_FLOATING_BUBBLE] ?: false,
            autoCaptureClipboard = prefs[Keys.AUTO_CAPTURE_CLIPBOARD] ?: true,
            autoResolveDirectLinks = prefs[Keys.AUTO_RESOLVE_DIRECT_LINKS] ?: true,
            autoOpenProgressDialog = prefs[Keys.AUTO_OPEN_PROGRESS_DIALOG] ?: true,
            bubbleOpacity = (prefs[Keys.BUBBLE_OPACITY] ?: 0.94f).coerceIn(0.4f, 1f),
            snapBubbleToEdge = prefs[Keys.SNAP_BUBBLE_TO_EDGE] ?: true,
            monitoredExtensions = prefs[Keys.MONITORED_EXTENSIONS] ?: AppSettings.DEFAULT_MONITORED_EXTENSIONS,
            themeMode = runCatching { ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name) }
                .getOrDefault(ThemeMode.DARK),
            completionSound = prefs[Keys.COMPLETION_SOUND] ?: true,
            showCompleteDialog = prefs[Keys.SHOW_COMPLETE_DIALOG] ?: true,
            autoOpenOnComplete = prefs[Keys.AUTO_OPEN_ON_COMPLETE] ?: false
        )
    }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.voltSettingsDataStore.edit { prefs ->
            val current = AppSettings(
                maxConnections = (prefs[Keys.MAX_CONNECTIONS] ?: 8).coerceIn(1, 32),
                speedLimitEnabled = prefs[Keys.SPEED_LIMIT_ENABLED] ?: false,
                speedLimitKbps = (prefs[Keys.SPEED_LIMIT_KBPS] ?: 1024).coerceAtLeast(16),
                wifiOnly = prefs[Keys.WIFI_ONLY] ?: false,
                autoRetryCount = (prefs[Keys.AUTO_RETRY_COUNT] ?: 3).coerceIn(0, 10),
                timeoutSeconds = (prefs[Keys.TIMEOUT_SECONDS] ?: 30).coerceIn(10, 120),
                showFloatingBubble = prefs[Keys.SHOW_FLOATING_BUBBLE] ?: false,
                autoCaptureClipboard = prefs[Keys.AUTO_CAPTURE_CLIPBOARD] ?: true,
                autoResolveDirectLinks = prefs[Keys.AUTO_RESOLVE_DIRECT_LINKS] ?: true,
                autoOpenProgressDialog = prefs[Keys.AUTO_OPEN_PROGRESS_DIALOG] ?: true,
                bubbleOpacity = (prefs[Keys.BUBBLE_OPACITY] ?: 0.94f).coerceIn(0.4f, 1f),
                snapBubbleToEdge = prefs[Keys.SNAP_BUBBLE_TO_EDGE] ?: true,
                monitoredExtensions = prefs[Keys.MONITORED_EXTENSIONS] ?: AppSettings.DEFAULT_MONITORED_EXTENSIONS,
                themeMode = runCatching { ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name) }
                    .getOrDefault(ThemeMode.DARK),
                completionSound = prefs[Keys.COMPLETION_SOUND] ?: true,
                showCompleteDialog = prefs[Keys.SHOW_COMPLETE_DIALOG] ?: true,
                autoOpenOnComplete = prefs[Keys.AUTO_OPEN_ON_COMPLETE] ?: false
            )
            val next = transform(current)
            prefs[Keys.MAX_CONNECTIONS] = next.maxConnections.coerceIn(1, 32)
            prefs[Keys.SPEED_LIMIT_ENABLED] = next.speedLimitEnabled
            prefs[Keys.SPEED_LIMIT_KBPS] = next.speedLimitKbps.coerceAtLeast(16)
            prefs[Keys.WIFI_ONLY] = next.wifiOnly
            prefs[Keys.AUTO_RETRY_COUNT] = next.autoRetryCount.coerceIn(0, 10)
            prefs[Keys.TIMEOUT_SECONDS] = next.timeoutSeconds.coerceIn(10, 120)
            prefs[Keys.SHOW_FLOATING_BUBBLE] = next.showFloatingBubble
            prefs[Keys.AUTO_CAPTURE_CLIPBOARD] = next.autoCaptureClipboard
            prefs[Keys.AUTO_RESOLVE_DIRECT_LINKS] = next.autoResolveDirectLinks
            prefs[Keys.AUTO_OPEN_PROGRESS_DIALOG] = next.autoOpenProgressDialog
            prefs[Keys.BUBBLE_OPACITY] = next.bubbleOpacity.coerceIn(0.4f, 1f)
            prefs[Keys.SNAP_BUBBLE_TO_EDGE] = next.snapBubbleToEdge
            prefs[Keys.MONITORED_EXTENSIONS] = next.monitoredExtensions
            prefs[Keys.THEME_MODE] = next.themeMode.name
            prefs[Keys.COMPLETION_SOUND] = next.completionSound
            prefs[Keys.SHOW_COMPLETE_DIALOG] = next.showCompleteDialog
            prefs[Keys.AUTO_OPEN_ON_COMPLETE] = next.autoOpenOnComplete
        }
    }
}
