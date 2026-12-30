package org.strigate.ferrot.work

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.strigate.ferrot.R
import org.strigate.ferrot.app.Constants.LOG_TAG
import org.strigate.ferrot.app.Constants.Work.Name.KEY_MEDIA_TYPE
import org.strigate.ferrot.app.Constants.Work.Name.ONETIME_SAVE_DOWNLOADS
import org.strigate.ferrot.app.Constants.Work.Tag.SAVE_DOWNLOAD_PREFIX
import org.strigate.ferrot.app.ForegroundCoroutineWorker
import org.strigate.ferrot.app.NotificationService
import org.strigate.ferrot.domain.model.SaveDownloadsMediaType
import org.strigate.ferrot.domain.usecase.download.GetCompletedMediaFilePathsUseCase
import org.strigate.ferrot.helper.SaveHelper

class SaveDownloadsWorker(
    appContext: Context,
    workerParameters: WorkerParameters,
    private val ioDispatcher: CoroutineDispatcher,
    private val notificationService: NotificationService,
    private val getCompletedMediaFilePathsUseCase: GetCompletedMediaFilePathsUseCase,
) : ForegroundCoroutineWorker(appContext, workerParameters) {
    override suspend fun doWork(): Result = withContext(ioDispatcher) {
        val mediaTypeName = inputData.getString(KEY_MEDIA_TYPE)
        val mediaType = SaveDownloadsMediaType.entries.firstOrNull { it.name == mediaTypeName }
        if (mediaType == null) {
            Log.w(LOG_TAG, "$TAG Invalid media type")
            return@withContext Result.failure()
        }
        val downloadIds = tags
            .filter { it.startsWith(SAVE_DOWNLOAD_PREFIX) }
            .mapNotNullTo(mutableSetOf()) { it.removePrefix(SAVE_DOWNLOAD_PREFIX).toLongOrNull() }

        if (downloadIds.isEmpty()) {
            Log.w(LOG_TAG, "$TAG No download IDs provided")
            return@withContext Result.failure()
        }

        Log.d(LOG_TAG, "$TAG Starting save: downloads=${downloadIds.size} mediaType=$mediaType")

        val context = applicationContext
        val actions = listOf(
            NotificationCompat.Action.Builder(
                0,
                context.getString(R.string.cancel),
                WorkManager.getInstance(context).createCancelPendingIntent(id),
            ).build(),
        )
        try {
            enableForeground(
                notificationText = context.getString(R.string.notification_title_saving_downloads),
                indeterminate = true,
                actions = actions,
            )
            val paths = getCompletedMediaFilePathsUseCase(downloadIds, mediaType)
            var lastUpdateMillis = 0L
            val counts = SaveHelper.saveAllToDownloads(context, paths) { progress ->
                val now = SystemClock.elapsedRealtime()
                if (progress.completed == 0 || now - lastUpdateMillis >= PROGRESS_INTERVAL_MILLIS) {
                    lastUpdateMillis = now
                    updateForeground(
                        notificationText = context.getString(
                            R.string.notification_title_saved_progress,
                            progress.saved,
                            paths.size,
                        ),
                        contentText = context.getString(
                            R.string.notification_text_save_counts,
                            progress.alreadySaved,
                            progress.failed,
                        ),
                        progress = progress.completed * 100 / paths.size,
                        actions = actions,
                    )
                }
            }
            val title = context.getString(
                if (paths.isEmpty()) {
                    R.string.notification_title_no_files_to_save
                } else {
                    R.string.notification_title_save_complete
                },
            )
            val details = listOf(
                context.getString(
                    R.string.notification_text_saved_count,
                    counts.saved,
                ),
                context.getString(
                    R.string.notification_text_skipped_count,
                    counts.alreadySaved,
                ),
                context.getString(
                    R.string.notification_text_save_failed_count,
                    counts.failed,
                ),
            ).joinToString("\n")

            val message = buildString {
                append("$TAG Finished save: saved=${counts.saved} ")
                append("skipped=${counts.alreadySaved} failed=${counts.failed}")
            }
            Log.d(LOG_TAG, message)
            notifyResult(
                title = title,
                description = details,
            )
            if (paths.isNotEmpty() && counts.failed == 0) Result.success() else Result.failure()
        } catch (exception: CancellationException) {
            Log.d(LOG_TAG, "$TAG Cancelled save")
            throw exception
        } catch (exception: Exception) {
            Log.w(LOG_TAG, "$TAG Failed to save downloads", exception)
            notifyResult(context.getString(R.string.notification_title_save_failed))
            Result.failure()
        }
    }

    private fun notifyResult(title: String, description: String = "") {
        notificationService.notifyDownloaded(
            contentTitle = title,
            contentText = description,
            tag = ONETIME_SAVE_DOWNLOADS,
        )
    }

    companion object {
        private const val TAG = "SaveDownloads:"
        private const val PROGRESS_INTERVAL_MILLIS = 500L
    }
}
