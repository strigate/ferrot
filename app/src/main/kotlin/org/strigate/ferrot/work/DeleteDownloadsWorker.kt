package org.strigate.ferrot.work

import android.content.Context
import android.util.Log
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.strigate.ferrot.R
import org.strigate.ferrot.app.Constants.LOG_TAG
import org.strigate.ferrot.app.Constants.Work.Name.KEY_DOWNLOAD_IDS
import org.strigate.ferrot.app.ForegroundCoroutineWorker
import org.strigate.ferrot.domain.usecase.combined.DeleteDownloadAndRelatedCombinedUseCase
import org.strigate.ferrot.domain.usecase.download.StopDownloadUseCase

class DeleteDownloadsWorker(
    appContext: Context,
    workerParameters: WorkerParameters,
    private val ioDispatcher: CoroutineDispatcher,
    private val deleteDownloadAndRelatedCombinedUseCase: DeleteDownloadAndRelatedCombinedUseCase,
    private val stopDownloadUseCase: StopDownloadUseCase,
) : ForegroundCoroutineWorker(appContext, workerParameters) {
    override suspend fun doWork(): Result = withContext(ioDispatcher) {
        val downloadIds = inputData
            .getLongArray(KEY_DOWNLOAD_IDS)
            ?.toList()
            ?: emptyList()

        if (downloadIds.isEmpty()) {
            Log.w(LOG_TAG, "$TAG No download IDs provided")
            return@withContext Result.success()
        }
        enableForeground(
            notificationText = applicationContext
                .resources
                .getQuantityString(
                    R.plurals.notification_text_deleting_downloads,
                    downloadIds.size,
                ),
        )
        Log.d(LOG_TAG, "$TAG Starting delete: requested=${downloadIds.size}")
        var deletedCount = 0
        downloadIds.forEach { downloadId ->
            runCatching {
                stopDownloadUseCase(downloadId)
                deleteDownloadAndRelatedCombinedUseCase(downloadId)
                deletedCount++
            }.onFailure {
                if (it is CancellationException) throw it
                Log.w(LOG_TAG, "$TAG Failed to delete downloadId=$downloadId", it)
            }
        }
        val message = buildString {
            append("$TAG Finished delete: ")
            append("deleted=$deletedCount requested=${downloadIds.size}")
        }
        Log.d(LOG_TAG, message)
        Result.success()
    }

    companion object {
        private const val TAG = "DeleteDownloads:"
    }
}
