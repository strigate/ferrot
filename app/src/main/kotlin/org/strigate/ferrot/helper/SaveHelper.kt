package org.strigate.ferrot.helper

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.strigate.ferrot.R
import org.strigate.ferrot.app.Constants
import org.strigate.ferrot.app.Constants.LOG_TAG
import org.strigate.ferrot.extensions.guessMimeType
import org.strigate.ferrot.extensions.toast
import java.io.File

object SaveHelper {
    val relativePath = Environment.DIRECTORY_DOWNLOADS + "/${Constants.NAME}"

    fun saveToDownloads(context: Context, filePath: String?): Boolean {
        val result = copyToDownloads(context, filePath)
        val message = when (result) {
            SaveResult.SAVED -> R.string.toast_saved_to
            SaveResult.ALREADY_SAVED -> R.string.toast_already_saved
            SaveResult.FAILED -> return false
        }
        context.toast(context.getString(message, relativePath))
        return result == SaveResult.SAVED
    }

    internal suspend fun saveAllToDownloads(
        context: Context,
        paths: List<String>,
        onProgress: suspend (SaveCounts) -> Unit,
    ): SaveCounts {
        val coroutineContext = currentCoroutineContext()
        var counts = SaveCounts()
        for (path in paths) {
            coroutineContext.ensureActive()
            onProgress(counts)
            val result = try {
                copyToDownloads(context, path) {
                    coroutineContext.ensureActive()
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Log.w(LOG_TAG, "Failed to save file", exception)
                SaveResult.FAILED
            }
            counts = when (result) {
                SaveResult.SAVED -> counts.copy(saved = counts.saved + 1)
                SaveResult.ALREADY_SAVED -> counts.copy(alreadySaved = counts.alreadySaved + 1)
                SaveResult.FAILED -> counts.copy(failed = counts.failed + 1)
            }
        }
        coroutineContext.ensureActive()
        return counts
    }

    internal fun copyToDownloads(
        context: Context,
        filePath: String?,
        ensureActive: () -> Unit = {},
    ): SaveResult {
        if (filePath.isNullOrBlank()) {
            return SaveResult.FAILED
        }
        val file = File(filePath)
        if (!file.isFile || file.length() <= 0L) {
            Log.w(LOG_TAG, "File does not exist: ${file.absolutePath}")
            return SaveResult.FAILED
        }
        val relativePathWithSlash = ensureTrailingSlash(relativePath)
        val relativePathWithNoSlash = relativePathWithSlash.removeSuffix("/")
        val outputMimeType = filePath.guessMimeType()
        val displayName = file.name

        val existsInDownloads = existsInDownloads(
            context = context,
            relativePathWithSlash = relativePathWithSlash,
            relativePathWithNoSlash = relativePathWithNoSlash,
            displayName = displayName,
        )
        if (existsInDownloads) {
            return SaveResult.ALREADY_SAVED
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, outputMimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePathWithSlash)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val contentResolver = context.contentResolver
        val uri = contentResolver.insert(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            values,
        ) ?: return SaveResult.FAILED

        return try {
            contentResolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { input ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        out.write(buffer, 0, count)
                    }
                }
            } ?: error("openOutputStream null")

            ensureActive()
            ContentValues().apply {
                put(MediaStore.Downloads.IS_PENDING, 0)
            }.also {
                check(contentResolver.update(uri, it, null, null) == 1)
            }
            SaveResult.SAVED
        } catch (exception: Exception) {
            runCatching {
                contentResolver.delete(uri, null, null)
            }
            if (exception is CancellationException) throw exception
            Log.w(LOG_TAG, "Failed to save: ${exception.message}", exception)
            SaveResult.FAILED
        }
    }

    private fun existsInDownloads(
        context: Context,
        relativePathWithSlash: String,
        relativePathWithNoSlash: String,
        displayName: String,
    ): Boolean {
        val contentResolver = context.contentResolver
        val relativePathColumn = MediaStore.MediaColumns.RELATIVE_PATH
        val displayNameColumn = MediaStore.MediaColumns.DISPLAY_NAME
        val selection = buildString {
            append("(")
            append("$relativePathColumn = ? OR $relativePathColumn = ?")
            append(") AND ")
            append("$displayNameColumn = ? AND ${MediaStore.Downloads.IS_PENDING} = 0")
        }
        val selectionArgs = arrayOf(relativePathWithSlash, relativePathWithNoSlash, displayName)
        return contentResolver.query(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.MediaColumns._ID),
            selection,
            selectionArgs,
            null,
        ).use { cursor ->
            cursor != null && cursor.moveToFirst()
        }
    }

    private fun ensureTrailingSlash(path: String): String {
        return if (path.endsWith("/")) path else "$path/"
    }

    internal enum class SaveResult {
        SAVED,
        ALREADY_SAVED,
        FAILED,
    }

    internal data class SaveCounts(
        val saved: Int = 0,
        val alreadySaved: Int = 0,
        val failed: Int = 0,
    ) {
        val completed: Int get() = saved + alreadySaved + failed
    }
}
