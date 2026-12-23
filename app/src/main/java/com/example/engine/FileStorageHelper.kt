package com.example.engine

import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.data.DownloadCategory
import com.example.data.DownloadTaskEntity
import java.io.File
import java.io.FileInputStream

data class SavedFileResult(
    val savePath: String,
    val contentUri: String?
)

object FileStorageHelper {

    fun getTempPartFile(context: Context, taskId: Long): File {
        val dir = File(context.filesDir, "parts").apply { mkdirs() }
        return File(dir, "task_$taskId.part")
    }

    fun deleteTempPartFile(context: Context, taskId: Long) {
        val file = getTempPartFile(context, taskId)
        if (file.exists()) {
            file.delete()
        }
    }

    /**
     * Moves a completed temporary download file into the user's Downloads/VoltDM/<Category> folder
     * without requiring broad storage permissions (uses MediaStore on API 29+).
     */
    fun publishCompletedFile(
        context: Context,
        tempFile: File,
        fileName: String,
        mimeType: String,
        category: DownloadCategory
    ): SavedFileResult {
        val safeMime = mimeType.substringBefore(';').trim().ifBlank { "application/octet-stream" }
        val uniqueName = fileName

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/VoltDM/${category.folderName}"
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, uniqueName)
                put(MediaStore.Downloads.MIME_TYPE, safeMime)
                put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(tempFile).use { input ->
                        input.copyTo(out, bufferSize = 64 * 1024)
                    }
                }
                val doneValues = ContentValues().apply {
                    put(MediaStore.Downloads.IS_PENDING, 0)
                }
                resolver.update(uri, doneValues, null, null)
                tempFile.delete()
                SavedFileResult(
                    savePath = "$relativePath/$uniqueName",
                    contentUri = uri.toString()
                )
            } else {
                fallbackSave(context, tempFile, uniqueName, category)
            }
        } else {
            fallbackSave(context, tempFile, uniqueName, category)
        }
    }

    private fun fallbackSave(
        context: Context,
        tempFile: File,
        fileName: String,
        category: DownloadCategory
    ): SavedFileResult {
        val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        val folder = File(baseDir, "VoltDM/${category.folderName}").apply { mkdirs() }
        var dest = File(folder, fileName)
        var counter = 1
        val dotIdx = fileName.lastIndexOf('.')
        val stem = if (dotIdx > 0) fileName.substring(0, dotIdx) else fileName
        val ext = if (dotIdx > 0) fileName.substring(dotIdx) else ""
        while (dest.exists()) {
            dest = File(folder, "$stem ($counter)$ext")
            counter++
        }
        tempFile.copyTo(dest, overwrite = true, bufferSize = 64 * 1024)
        tempFile.delete()
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", dest)
        return SavedFileResult(
            savePath = dest.absolutePath,
            contentUri = uri.toString()
        )
    }

    fun deletePublishedFile(context: Context, task: DownloadTaskEntity) {
        deleteTempPartFile(context, task.id)
        val uriStr = task.contentUri
        if (!uriStr.isNullOrBlank()) {
            runCatching {
                val uri = Uri.parse(uriStr)
                if (uri.scheme == "content") {
                    context.contentResolver.delete(uri, null, null)
                } else {
                    File(task.savePath).takeIf { it.exists() }?.delete()
                }
            }
        } else if (task.savePath.isNotBlank()) {
            runCatching {
                File(task.savePath).takeIf { it.exists() }?.delete()
            }
        }
    }

    fun openFile(context: Context, task: DownloadTaskEntity): Boolean {
        val uri = resolveShareableUri(context, task) ?: return false
        val mime = task.mimeType.substringBefore(';').trim().ifBlank { "*/*" }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            val fallback = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "*/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(fallback) }.isSuccess
        } catch (_: Exception) {
            false
        }
    }

    fun shareFile(context: Context, task: DownloadTaskEntity): Boolean {
        val uri = resolveShareableUri(context, task) ?: return false
        val mime = task.mimeType.substringBefore(';').trim().ifBlank { "*/*" }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, task.fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return runCatching {
            val chooser = Intent.createChooser(intent, "Share ${task.fileName}").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    fun openDownloadsFolder(context: Context): Boolean {
        return runCatching {
            val intent = Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun resolveShareableUri(context: Context, task: DownloadTaskEntity): Uri? {
        val uriStr = task.contentUri
        if (!uriStr.isNullOrBlank()) {
            return Uri.parse(uriStr)
        }
        val file = File(task.savePath)
        if (file.exists()) {
            return runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }.getOrNull()
        }
        return null
    }
}
