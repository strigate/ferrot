package org.strigate.ferrot.data.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.strigate.ferrot.app.Constants.Work.Name.KEY_DELAY_MILLIS
import org.strigate.ferrot.app.Constants.Work.Name.KEY_DOWNLOAD_IDS
import org.strigate.ferrot.app.Constants.Work.Name.KEY_ID
import org.strigate.ferrot.app.Constants.Work.Name.KEY_MEDIA_TYPE
import org.strigate.ferrot.app.Constants.Work.Name.KEY_WIFI_ONLY_DOWNLOADS_ENABLED
import org.strigate.ferrot.app.Constants.Work.Name.ONETIME_DELETE_DOWNLOADS
import org.strigate.ferrot.app.Constants.Work.Name.ONETIME_DELETE_PENDING_DOWNLOADS_DELAYED
import org.strigate.ferrot.app.Constants.Work.Name.ONETIME_DELETE_PENDING_DOWNLOADS_IMMEDIATE
import org.strigate.ferrot.app.Constants.Work.Name.ONETIME_DELETE_PENDING_DOWNLOAD_DELAYED
import org.strigate.ferrot.app.Constants.Work.Name.ONETIME_REFRESH_DOWNLOAD_METADATA
import org.strigate.ferrot.app.Constants.Work.Name.ONETIME_SAVE_DOWNLOADS
import org.strigate.ferrot.app.Constants.Work.PENDING_DELETE_DELAY_MILLIS
import org.strigate.ferrot.app.Constants.Work.Tag.SAVE_DOWNLOAD_PREFIX
import org.strigate.ferrot.domain.model.SaveDownloadsMediaType
import org.strigate.ferrot.domain.model.SaveDownloadsState
import org.strigate.ferrot.domain.work.DownloadWorkScheduler
import org.strigate.ferrot.util.setExpeditedIfAllowed
import org.strigate.ferrot.util.uniqueDownloadWorkName
import org.strigate.ferrot.work.DeleteDownloadsWorker
import org.strigate.ferrot.work.DeletePendingDownloadDelayedWorker
import org.strigate.ferrot.work.DeletePendingDownloadsDelayedWorker
import org.strigate.ferrot.work.DeletePendingDownloadsImmediateWorker
import org.strigate.ferrot.work.DownloadWorker
import org.strigate.ferrot.work.RefreshDownloadMetadataWorker
import org.strigate.ferrot.work.SaveDownloadsWorker
import java.util.concurrent.TimeUnit
import javax.inject.Inject

class DownloadWorkSchedulerImpl @Inject constructor(
    @param:ApplicationContext private val appContext: Context,
) : DownloadWorkScheduler {
    override fun enqueueOneTimeReplace(
        downloadId: Long,
        wifiOnlyDownloadsEnabled: Boolean,
    ) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(
                if (wifiOnlyDownloadsEnabled) {
                    NetworkType.UNMETERED
                } else {
                    NetworkType.CONNECTED
                },
            )
            .build()

        val inputData = Data.Builder()
            .putLong(KEY_ID, downloadId)
            .putBoolean(KEY_WIFI_ONLY_DOWNLOADS_ENABLED, wifiOnlyDownloadsEnabled)
            .build()

        val oneTimeWorkRequestBuilder = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
            .setInputData(inputData)
            .build()

        WorkManager.getInstance(appContext).enqueueUniqueWork(
            uniqueDownloadWorkName(downloadId),
            ExistingWorkPolicy.REPLACE,
            oneTimeWorkRequestBuilder,
        )
    }

    override fun cancelUnique(downloadId: Long) {
        WorkManager.getInstance(appContext).cancelUniqueWork(uniqueDownloadWorkName(downloadId))
    }

    override fun requestSaveDownloads(
        downloadIds: Collection<Long>,
        mediaType: SaveDownloadsMediaType,
    ): String? {
        if (downloadIds.isEmpty()) return null

        val request = OneTimeWorkRequestBuilder<SaveDownloadsWorker>()
            .setInputData(workDataOf(KEY_MEDIA_TYPE to mediaType.name))
            .apply {
                downloadIds.forEach { addTag("$SAVE_DOWNLOAD_PREFIX$it") }
            }
            .setExpeditedIfAllowed()
            .build()

        WorkManager.getInstance(appContext).enqueueUniqueWork(
            ONETIME_SAVE_DOWNLOADS,
            ExistingWorkPolicy.KEEP,
            request,
        )
        return request.id.toString()
    }

    override fun getSaveDownloadsStateAsFlow(): Flow<SaveDownloadsState> {
        return WorkManager.getInstance(appContext)
            .getWorkInfosForUniqueWorkFlow(ONETIME_SAVE_DOWNLOADS)
            .map { work ->
                SaveDownloadsState(
                    saving = work.any { !it.state.isFinished },
                    successfulWorkId = work.firstOrNull { it.state == WorkInfo.State.SUCCEEDED }
                        ?.id?.toString(),
                )
            }
            .distinctUntilChanged()
    }

    override fun requestRefreshDownloadMetadata(downloadId: Long) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<RefreshDownloadMetadataWorker>()
            .setConstraints(constraints)
            .setInputData(workDataOf(KEY_ID to downloadId))
            .build()

        WorkManager.getInstance(appContext).enqueueUniqueWork(
            "$ONETIME_REFRESH_DOWNLOAD_METADATA-$downloadId",
            ExistingWorkPolicy.KEEP,
            request,
        )
    }

    override fun requestDeleteDownloads(downloadIds: Collection<Long>) {
        if (downloadIds.isEmpty()) return

        enqueueDeletion(
            name = ONETIME_DELETE_DOWNLOADS,
            policy = ExistingWorkPolicy.APPEND_OR_REPLACE,
            builder = OneTimeWorkRequestBuilder<DeleteDownloadsWorker>()
                .setInputData(workDataOf(KEY_DOWNLOAD_IDS to downloadIds.toLongArray())),
        )
    }

    override fun requestDeletePendingDownloadDelayed(downloadId: Long) {
        if (downloadId <= 0L) return

        enqueueDeletion(
            name = "$ONETIME_DELETE_PENDING_DOWNLOAD_DELAYED-$downloadId",
            policy = ExistingWorkPolicy.REPLACE,
            builder = OneTimeWorkRequestBuilder<DeletePendingDownloadDelayedWorker>()
                .setInputData(
                    workDataOf(
                        KEY_ID to downloadId,
                        KEY_DELAY_MILLIS to PENDING_DELETE_DELAY_MILLIS,
                    ),
                ),
        )
    }

    override fun requestDeletePendingDownloadsDelayed() {
        enqueueDeletion(
            name = ONETIME_DELETE_PENDING_DOWNLOADS_DELAYED,
            policy = ExistingWorkPolicy.REPLACE,
            builder = OneTimeWorkRequestBuilder<DeletePendingDownloadsDelayedWorker>()
                .setInputData(workDataOf(KEY_DELAY_MILLIS to PENDING_DELETE_DELAY_MILLIS)),
        )
    }

    override fun requestDeletePendingDownloadsImmediate() {
        enqueueDeletion(
            name = ONETIME_DELETE_PENDING_DOWNLOADS_IMMEDIATE,
            policy = ExistingWorkPolicy.REPLACE,
            builder = OneTimeWorkRequestBuilder<DeletePendingDownloadsImmediateWorker>(),
        )
    }

    private fun enqueueDeletion(
        name: String,
        policy: ExistingWorkPolicy,
        builder: OneTimeWorkRequest.Builder,
    ) {
        val constraints = Constraints.Builder()
            .setRequiresBatteryNotLow(false)
            .setRequiresCharging(false)
            .setRequiresStorageNotLow(false)
            .build()

        val request = builder
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .setExpeditedIfAllowed()
            .build()

        WorkManager.getInstance(appContext).enqueueUniqueWork(name, policy, request)
    }
}
