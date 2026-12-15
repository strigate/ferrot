package org.strigate.ferrot.work

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.strigate.ferrot.app.Constants.LOG_TAG
import org.strigate.ferrot.domain.usecase.combined.GetResumableDownloadsCombinedUseCase
import org.strigate.ferrot.domain.usecase.combined.StartDownloadCombinedUseCase
import org.strigate.ferrot.util.setExpeditedIfAllowed
import org.strigate.ferrot.util.uniqueDownloadWorkName

class RequeueResumableDownloadsWorker(
    appContext: Context,
    workerParameters: WorkerParameters,
    private val ioDispatcher: CoroutineDispatcher,
    private val getResumableDownloadsCombinedUseCase: GetResumableDownloadsCombinedUseCase,
    private val startDownloadCombinedUseCase: StartDownloadCombinedUseCase,
) : CoroutineWorker(appContext, workerParameters) {
    override suspend fun doWork(): Result = withContext(ioDispatcher) {
        val resumableDownloads = getResumableDownloadsCombinedUseCase()
        val tag = "RequeueResumableDownloads:"
        if (resumableDownloads.isEmpty()) {
            Log.d(LOG_TAG, "$tag No resumable downloads to requeue")
            return@withContext Result.success()
        }

        Log.d(LOG_TAG, "$tag Found ${resumableDownloads.size} resumable download(s)")
        var restartedCount = 0
        var skippedTrackedCount = 0
        resumableDownloads.forEach { download ->
            if (hasTrackedDownloadWork(download.id)) {
                Log.d(LOG_TAG, "$tag Skipping downloadId=${download.id}; work already tracked")
                skippedTrackedCount++
                return@forEach
            }
            startDownloadCombinedUseCase(download.id)
            restartedCount++
            Log.d(LOG_TAG, "$tag Requeued downloadId=${download.id}")
        }
        val message = buildString {
            append(tag)
            append(" Finished requeue: ")
            append("restarted=$restartedCount ")
            append("skippedTracked=$skippedTrackedCount")
        }
        Log.d(LOG_TAG, message)
        Result.success()
    }

    private fun hasTrackedDownloadWork(downloadId: Long): Boolean {
        val workInfos = WorkManager.getInstance(applicationContext)
            .getWorkInfosForUniqueWork(uniqueDownloadWorkName(downloadId))
            .get()

        return workInfos.any { workInfo ->
            workInfo.state == WorkInfo.State.ENQUEUED || workInfo.state == WorkInfo.State.RUNNING
        }
    }

    companion object {
        fun enqueueOneTime(context: Context) {
            val oneTimeWorkRequestBuilder =
                OneTimeWorkRequestBuilder<RequeueResumableDownloadsWorker>()
            val oneTimeWorkRequest = oneTimeWorkRequestBuilder
                .setExpeditedIfAllowed()
                .build()

            WorkManager.getInstance(context)
                .enqueue(oneTimeWorkRequest)
        }
    }
}
