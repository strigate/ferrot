package org.strigate.ferrot.work

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import org.strigate.ferrot.app.Constants.LOG_TAG
import org.strigate.ferrot.app.Constants.Work.Name.KEY_ID
import org.strigate.ferrot.domain.usecase.combined.RefreshDownloadMetadataCombinedUseCase

class RefreshDownloadMetadataWorker(
    appContext: Context,
    workerParameters: WorkerParameters,
    private val refreshDownloadMetadataCombinedUseCase: RefreshDownloadMetadataCombinedUseCase,
) : CoroutineWorker(appContext, workerParameters) {
    override suspend fun doWork(): Result {
        val downloadId = inputData.getLong(KEY_ID, -1L)
        val tag = "RefreshDownloadMetadata[$downloadId]:"

        if (downloadId <= 0L) {
            Log.w(LOG_TAG, "$tag Invalid download ID")
            return Result.failure()
        }
        val refreshed = runCatching {
            refreshDownloadMetadataCombinedUseCase(downloadId)
        }.onFailure {
            if (it is CancellationException) throw it
            Log.w(LOG_TAG, "$tag Failed to refresh metadata", it)
        }.getOrDefault(false)

        return if (refreshed) {
            Log.d(LOG_TAG, "$tag Finished metadata refresh")
            Result.success()
        } else {
            Log.w(LOG_TAG, "$tag No metadata refreshed")
            Result.failure()
        }
    }
}
