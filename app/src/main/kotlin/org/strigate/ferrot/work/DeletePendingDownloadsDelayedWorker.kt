package org.strigate.ferrot.work

import android.content.Context
import android.util.Log
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.strigate.ferrot.R
import org.strigate.ferrot.app.Constants.LOG_TAG
import org.strigate.ferrot.app.Constants.Work.Name.KEY_DELAY_MILLIS
import org.strigate.ferrot.app.Constants.Work.PENDING_DELETE_DELAY_MILLIS
import org.strigate.ferrot.app.ForegroundCoroutineWorker
import org.strigate.ferrot.domain.usecase.DownloadUseCase
import org.strigate.ferrot.domain.usecase.combined.DeleteDownloadAndRelatedCombinedUseCase
import org.strigate.ferrot.domain.usecase.download.StopDownloadUseCase
import kotlin.time.Duration.Companion.milliseconds

class DeletePendingDownloadsDelayedWorker(
    appContext: Context,
    workerParameters: WorkerParameters,
    private val ioDispatcher: CoroutineDispatcher,
    private val downloadUseCase: DownloadUseCase,
    private val deleteDownloadAndRelatedCombinedUseCase: DeleteDownloadAndRelatedCombinedUseCase,
    private val stopDownloadUseCase: StopDownloadUseCase,
) : ForegroundCoroutineWorker(appContext, workerParameters) {
    override suspend fun doWork(): Result = withContext(ioDispatcher) {
        val delayMillis = inputData
            .getLong(KEY_DELAY_MILLIS, PENDING_DELETE_DELAY_MILLIS)
            .coerceAtLeast(0L)

        if (delayMillis > 0L) {
            Log.d(LOG_TAG, "$TAG Waiting ${delayMillis}ms before delete")
            delay(delayMillis.milliseconds)
        }

        val pendingDeleteIds = downloadUseCase
            .getAllDownloadsUseCase()
            .asSequence()
            .filter { it.pendingDelete }
            .map { it.id }
            .toList()

        if (pendingDeleteIds.isEmpty()) {
            Log.d(LOG_TAG, "$TAG No pending deletes found after wait")
            return@withContext Result.success()
        }

        enableForeground(
            notificationText = applicationContext
                .resources
                .getQuantityString(
                    R.plurals.notification_text_deleting_downloads,
                    pendingDeleteIds.size,
                ),
            indeterminate = true,
        )
        Log.d(LOG_TAG, "$TAG Starting delete: requested=${pendingDeleteIds.size}")

        var deletedCount = 0
        pendingDeleteIds.forEach { downloadId ->
            runCatching {
                stopDownloadUseCase(downloadId)
                deleteDownloadAndRelatedCombinedUseCase(downloadId)
                deletedCount++
            }.onFailure {
                if (it is CancellationException) throw it
                Log.w(LOG_TAG, "$TAG Failed to delete pending downloadId=$downloadId", it)
            }
        }
        val message = buildString {
            append("$TAG Finished delete: ")
            append("deleted=$deletedCount requested=${pendingDeleteIds.size}")
        }
        Log.d(LOG_TAG, message)
        Result.success()
    }

    companion object {
        private const val TAG = "DeletePendingDownloadsDelayed:"
    }
}
