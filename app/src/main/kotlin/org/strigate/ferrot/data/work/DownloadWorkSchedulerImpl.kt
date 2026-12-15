package org.strigate.ferrot.data.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import org.strigate.ferrot.app.Constants.Work.Name.KEY_ID
import org.strigate.ferrot.app.Constants.Work.Name.KEY_WIFI_ONLY_DOWNLOADS_ENABLED
import org.strigate.ferrot.domain.work.DownloadWorkScheduler
import org.strigate.ferrot.util.uniqueDownloadWorkName
import org.strigate.ferrot.work.DownloadWorker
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
}
