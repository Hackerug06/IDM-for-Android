package com.example.data

import android.net.Uri
import android.webkit.MimeTypeMap
import java.util.Locale
import kotlin.math.abs

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System")
}

enum class DownloadCategory(val label: String, val folderName: String) {
    GENERAL("General", "General"),
    COMPRESSED("Compressed", "Compressed"),
    DOCUMENTS("Documents", "Documents"),
    MUSIC("Music", "Music"),
    PROGRAMS("Programs", "Programs"),
    VIDEO("Video", "Video");

    companion object {
        private val compressedExt = setOf("zip", "rar", "7z", "tar", "gz", "gzip", "bz2", "xz", "ace", "arj", "lzh", "r0", "r1", "sit", "sitx", "z", "cab")
        private val docExt = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "pps", "txt", "rtf", "csv", "epub", "odt", "ods", "odp", "tif", "tiff")
        private val musicExt = setOf("mp3", "wav", "flac", "m4a", "aac", "ogg", "wma", "aif", "aiff", "mpa", "ra", "opus")
        private val programExt = setOf("apk", "exe", "msi", "msu", "dmg", "deb", "rpm", "iso", "img", "bin", "sh", "appimage", "pkg")
        private val videoExt = setOf("mp4", "mkv", "avi", "mov", "webm", "m4v", "3gp", "asf", "flv", "mpe", "mpeg", "mpg", "ogv", "qt", "rm", "rmvb", "wmv", "ts", "m3u8")

        fun fromFileNameOrMime(fileName: String, mimeType: String?): DownloadCategory {
            val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
            when {
                ext in videoExt -> return VIDEO
                ext in musicExt -> return MUSIC
                ext in compressedExt -> return COMPRESSED
                ext in docExt -> return DOCUMENTS
                ext in programExt -> return PROGRAMS
            }
            val mime = mimeType?.lowercase(Locale.ROOT).orEmpty()
            return when {
                mime.startsWith("video/") -> VIDEO
                mime.startsWith("audio/") -> MUSIC
                mime.contains("zip") || mime.contains("rar") || mime.contains("7z") || mime.contains("tar") || mime.contains("gzip") -> COMPRESSED
                mime.contains("pdf") || mime.contains("document") || mime.contains("msword") || mime.contains("spreadsheet") || mime.contains("presentation") || mime.startsWith("text/") -> DOCUMENTS
                mime.contains("android.package") || mime.contains("x-msdownload") || mime.contains("x-iso9660") -> PROGRAMS
                else -> GENERAL
            }
        }
    }
}

enum class DownloadFilter(val label: String) {
    ALL("All"),
    UNFINISHED("Unfinished"),
    FINISHED("Finished"),
    COMPRESSED("Compressed"),
    DOCUMENTS("Documents"),
    MUSIC("Music"),
    PROGRAMS("Programs"),
    VIDEO("Video"),
    GENERAL("General")
}

enum class DownloadSort(val label: String) {
    NEWEST("Newest"),
    NAME("Name"),
    SIZE("Size"),
    PROGRESS("Progress"),
    SPEED("Speed")
}

enum class DownloadStatus(val label: String) {
    QUEUED("Queued"),
    CONNECTING("Connecting..."),
    DOWNLOADING("Receiving data..."),
    MERGING("Saving file..."),
    PAUSED("Paused"),
    COMPLETED("Complete"),
    ERROR("Error")
}

enum class SegmentStatus(val label: String) {
    IDLE("Waiting"),
    CONNECTING("Connecting..."),
    RECEIVING("Receiving data..."),
    COMPLETE("Complete"),
    PAUSED("Paused"),
    ERROR("Retrying...")
}

data class AppSettings(
    val maxConnections: Int = 8,
    val speedLimitEnabled: Boolean = false,
    val speedLimitKbps: Int = 1024,
    val wifiOnly: Boolean = false,
    val autoRetryCount: Int = 3,
    val timeoutSeconds: Int = 30,
    val showFloatingBubble: Boolean = false,
    val autoCaptureClipboard: Boolean = true,
    val autoResolveDirectLinks: Boolean = true,
    val autoOpenProgressDialog: Boolean = true,
    val bubbleOpacity: Float = 0.94f,
    val snapBubbleToEdge: Boolean = true,
    val monitoredExtensions: Set<String> = DEFAULT_MONITORED_EXTENSIONS,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val completionSound: Boolean = true,
    val showCompleteDialog: Boolean = true,
    val autoOpenOnComplete: Boolean = false
) {
    companion object {
        val DEFAULT_MONITORED_EXTENSIONS = setOf(
            "3GP", "7Z", "AAC", "ACE", "AIF", "APK", "ARJ", "ASF", "AVI",
            "BIN", "BZ2", "DOC", "DOCX", "DMG", "EPUB", "EXE", "FLAC", "FLV",
            "GZ", "GZIP", "IMG", "ISO", "LZH", "M4A", "M4V", "MKV", "MOV",
            "MP3", "MP4", "MPA", "MPE", "MPEG", "MPG", "MSI", "MSU", "OGG",
            "OGV", "OPUS", "PDF", "PPS", "PPT", "PPTX", "QT", "RAR", "RM",
            "RMVB", "SIT", "SITX", "TAR", "TIF", "TIFF", "WAV", "WEBM", "WMA",
            "WMV", "XLS", "XLSX", "XZ", "Z", "ZIP"
        )
    }
}

data class ProbeResult(
    val url: String,
    val finalUrl: String,
    val fileName: String,
    val totalBytes: Long,
    val mimeType: String,
    val category: DownloadCategory,
    val resumeSupported: Boolean,
    val wasResolvedDirect: Boolean = false,
    val error: String? = null
)

data class CaptureCandidate(
    val url: String,
    val suggestedFileName: String,
    val referer: String? = null,
    val userAgent: String? = null,
    val cookie: String? = null,
    val mimeType: String? = null,
    val knownSize: Long = -1L,
    val sourceLabel: String = "Manual",
    val isProbing: Boolean = false,
    val probed: ProbeResult? = null
)

/**
 * Resolves common public share/preview page links into direct download endpoints
 * so publicly shared files can download directly without opening login/preview interstitials.
 */
object DirectLinkResolver {
    fun resolve(rawUrl: String): Pair<String, Boolean> {
        val url = rawUrl.trim()
        val parsed = runCatching { Uri.parse(url) }.getOrNull() ?: return url to false
        val host = parsed.host?.lowercase(Locale.ROOT).orEmpty()

        // Google Drive public share link -> direct download endpoint
        if (host == "drive.google.com") {
            val fileIdMatch = Regex("/file/d/([a-zA-Z0-9_-]+)").find(parsed.path.orEmpty())
            val id = fileIdMatch?.groupValues?.getOrNull(1) ?: parsed.getQueryParameter("id")
            if (!id.isNullOrBlank()) {
                return "https://drive.usercontent.google.com/download?id=$id&export=download&confirm=t" to true
            }
        }

        // Dropbox public share link -> force direct dl=1
        if (host.endsWith("dropbox.com")) {
            val next = if (url.contains("dl=0")) {
                url.replace("dl=0", "dl=1")
            } else if (!url.contains("dl=1")) {
                val sep = if (url.contains('?')) "&" else "?"
                "$url${sep}dl=1"
            } else {
                url
            }
            return next to (next != url)
        }

        // GitHub blob page -> raw direct file URL
        if (host == "github.com" && parsed.path?.contains("/blob/") == true) {
            val rawPath = parsed.path!!.replaceFirst("/blob/", "/")
            return "https://raw.githubusercontent.com$rawPath" to true
        }

        // OneDrive / 1drv.ms public links -> append download=1
        if ((host.endsWith("onedrive.live.com") || host == "1drv.ms") && !url.contains("download=1")) {
            val sep = if (url.contains('?')) "&" else "?"
            return "$url${sep}download=1" to true
        }

        return url to false
    }
}

data class LiveSegmentState(
    val index: Int,
    val startByte: Long,
    val endByte: Long,
    val downloadedBytes: Long,
    val status: SegmentStatus,
    val info: String
) {
    val totalBytes: Long get() = if (endByte >= startByte && endByte > 0) (endByte - startByte + 1) else -1L
    val fraction: Float
        get() = if (totalBytes > 0) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

data class LiveDownloadMetrics(
    val taskId: Long,
    val status: DownloadStatus,
    val totalBytes: Long,
    val downloadedBytes: Long,
    val speedBytesPerSec: Long,
    val etaSeconds: Long,
    val resumeSupported: Boolean,
    val speedHistory: List<Float>,
    val segments: List<LiveSegmentState>,
    val errorMessage: String? = null
)

object Formatters {
    fun formatBytes(bytes: Long): String {
        if (bytes < 0) return "Unknown"
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format(Locale.US, "%.2f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }

    fun formatBytesExact(bytes: Long): String {
        if (bytes < 0) return "Unknown"
        return String.format(Locale.US, "%,d", bytes)
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0) return "0 KB/s"
        val kb = bytesPerSec / 1024.0
        if (kb < 1024) return String.format(Locale.US, "%.1f KB/s", kb)
        val mb = kb / 1024.0
        return String.format(Locale.US, "%.2f MB/s", mb)
    }

    fun formatEta(seconds: Long): String {
        if (seconds < 0 || seconds > 999999) return "--:--"
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return when {
            h > 0 -> String.format(Locale.US, "%d hr %02d min %02d sec", h, m, s)
            m > 0 -> String.format(Locale.US, "%d min %02d sec", m, s)
            else -> String.format(Locale.US, "%d sec", s)
        }
    }

    fun formatEtaShort(seconds: Long): String {
        if (seconds < 0 || seconds > 999999) return "--:--"
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return when {
            h > 0 -> String.format(Locale.US, "%dh %02dm", h, m)
            m > 0 -> String.format(Locale.US, "%dm %02ds", m, s)
            else -> String.format(Locale.US, "%ds", s)
        }
    }

    fun formatTime(hour: Int, minute: Int): String {
        return String.format(Locale.US, "%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))
    }

    fun extractFileName(url: String, contentDisposition: String?, mimeType: String?): String {
        // Check Content-Disposition first
        if (!contentDisposition.isNullOrBlank()) {
            val utf8Match = Regex("filename\\*=(?:UTF-8''|utf-8'')([^;]+)").find(contentDisposition)
            if (utf8Match != null) {
                val decoded = Uri.decode(utf8Match.groupValues[1].trim().trim('"'))
                if (decoded.isNotBlank()) return sanitizeFileName(decoded)
            }
            val stdMatch = Regex("filename=\"?([^\";]+)\"?").find(contentDisposition)
            if (stdMatch != null) {
                val name = Uri.decode(stdMatch.groupValues[1].trim())
                if (name.isNotBlank()) return sanitizeFileName(name)
            }
        }
        // Fallback to URL path segment
        val parsed = runCatching { Uri.parse(url) }.getOrNull()
        val lastSeg = parsed?.lastPathSegment?.let { Uri.decode(it) }.orEmpty()
        var candidate = lastSeg.ifBlank { "download_${abs(url.hashCode() % 100000)}" }
        if (!candidate.contains('.') && !mimeType.isNullOrBlank()) {
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType.substringBefore(';').trim())
            if (!ext.isNullOrBlank()) {
                candidate = "$candidate.$ext"
            }
        }
        return sanitizeFileName(candidate)
    }

    fun sanitizeFileName(name: String): String {
        val cleaned = name
            .replace(Regex("[\\\\/:*?\"<>|\\r\\n]"), "_")
            .trim()
            .trim('.')
        return cleaned.ifBlank { "download_file" }.take(180)
    }

    fun extractFirstHttpUrl(rawText: String?): String? {
        if (rawText.isNullOrBlank()) return null
        val match = Regex("https?://[^\\s\"'<>]+", RegexOption.IGNORE_CASE).find(rawText.trim())
        return match?.value?.trimEnd('.', ',', ';', ')')
    }

    fun isDownloadableExtension(url: String, extensions: Set<String>): Boolean {
        val clean = url.substringBefore('?').substringBefore('#')
        val ext = clean.substringAfterLast('.', "").uppercase(Locale.ROOT)
        return ext.isNotBlank() && ext in extensions
    }
}

object BatchUrlGenerator {
    /**
     * Expands Windows IDM wildcard patterns like https://example.com/file[01-05].zip
     */
    fun expandPattern(input: String, maxUrls: Int = 50): List<String> {
        val trimmed = input.trim()
        val regex = Regex("\\[(\\d+)-(\\d+)]")
        val match = regex.find(trimmed) ?: return if (trimmed.isNotBlank()) listOf(trimmed) else emptyList()
        val startStr = match.groupValues[1]
        val endStr = match.groupValues[2]
        val start = startStr.toIntOrNull() ?: return listOf(trimmed)
        val end = endStr.toIntOrNull() ?: return listOf(trimmed)
        val padWidth = if (startStr.startsWith("0") || endStr.startsWith("0")) maxOf(startStr.length, endStr.length) else 0
        val range = if (start <= end) start..end else start downTo end
        return range.take(maxUrls).map { num ->
            val formatted = if (padWidth > 0) num.toString().padStart(padWidth, '0') else num.toString()
            trimmed.replaceRange(match.range, formatted)
        }
    }
}
