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
import org.strigate.ferrot.app.Constants.Work.Name.KEY_ID
import org.strigate.ferrot.app.Constants.Work.PENDING_DELETE_DELAY_MILLIS
import org.strigate.ferrot.app.ForegroundCoroutineWorker
import org.strigate.ferrot.domain.usecase.DownloadUseCase
import org.strigate.ferrot.domain.usecase.combined.DeleteDownloadAndRelatedCombinedUseCase
import org.strigate.ferrot.domain.usecase.download.StopDownloadUseCase
import kotlin.time.Duration.Companion.milliseconds

class DeletePendingDownloadDelayedWorker(
    appContext: Context,
    workerParameters: WorkerParameters,
    private val ioDispatcher: CoroutineDispatcher,
    private val downloadUseCase: DownloadUseCase,
    private val deleteDownloadAndRelatedCombinedUseCase: DeleteDownloadAndRelatedCombinedUseCase,
    private val stopDownloadUseCase: StopDownloadUseCase,
) : ForegroundCoroutineWorker(appContext, workerParameters) {
    override suspend fun doWork(): Result = withContext(ioDispatcher) {
        val downloadId = inputData.getLong(KEY_ID, -1L)
        val tag = "DeletePendingDownloadDelayed[$downloadId]:"
        if (downloadId <= 0L) {
            Log.w(LOG_TAG, "$tag Invalid download ID")
            return@withContext Result.success()
        }

        val delayMillis = inputData
            .getLong(KEY_DELAY_MILLIS, PENDING_DELETE_DELAY_MILLIS)
            .coerceAtLeast(0L)

        if (delayMillis > 0L) {
            Log.d(LOG_TAG, "$tag Waiting ${delayMillis}ms before delete")
            delay(delayMillis.milliseconds)
        }
        val download = downloadUseCase.getDownloadByIdUseCase(downloadId)
        if (download == null) {
            Log.d(LOG_TAG, "$tag Download already removed before delete")
            return@withContext Result.success()
        }
        if (!download.pendingDelete) {
            Log.d(LOG_TAG, "$tag Pending delete cleared before timeout")
            return@withContext Result.success()
        }

        enableForeground(
            notificationText = applicationContext
                .resources
                .getQuantityString(
                    R.plurals.notification_text_deleting_downloads,
                    1,
                ),
        )
        runCatching {
            stopDownloadUseCase(downloadId)
            deleteDownloadAndRelatedCombinedUseCase(downloadId)
            Log.d(LOG_TAG, "$tag Finished delete")
        }.onFailure {
            if (it is CancellationException) throw it
            Log.w(LOG_TAG, "$tag Failed to delete download", it)
        }
        Result.success()
    }
}
