package org.strigate.ferrot.data.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.Operation
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.await
import dagger.hilt.android.qualifiers.ApplicationContext
import org.strigate.ferrot.app.Constants
import org.strigate.ferrot.app.Constants.Work.Name.ONETIME_DELETE_DUPLICATE_DOWNLOADS
import org.strigate.ferrot.app.Constants.Work.Name.ONETIME_DELETE_ORPHAN_DOWNLOAD_FILES
import org.strigate.ferrot.app.Constants.Work.Name.ONETIME_DOWNLOAD_AVAILABLE_UPDATE
import org.strigate.ferrot.app.Constants.Work.Name.ONETIME_UPDATE_DEPENDENCIES
import org.strigate.ferrot.app.Constants.Work.Name.PERIODIC_DELETE_DUPLICATE_DOWNLOADS
import org.strigate.ferrot.app.Constants.Work.Name.PERIODIC_DELETE_ORPHAN_DOWNLOADS
import org.strigate.ferrot.app.Constants.Work.Name.PERIODIC_DOWNLOAD_AVAILABLE_UPDATE
import org.strigate.ferrot.app.Constants.Work.Name.PERIODIC_UPDATE_DEPENDENCIES
import org.strigate.ferrot.domain.work.BackgroundWorkScheduler
import org.strigate.ferrot.util.calculateDailyInitialDelayMillis
import org.strigate.ferrot.util.setExpeditedIfAllowed
import org.strigate.ferrot.work.DeleteAllDuplicateDownloadsWorker
import org.strigate.ferrot.work.DeleteAllOrphanDownloadFilesWorker
import org.strigate.ferrot.work.DownloadAvailableUpdateWorker
import org.strigate.ferrot.work.UpdateDependenciesWorker
import java.util.concurrent.TimeUnit
import javax.inject.Inject

class BackgroundWorkSchedulerImpl @Inject constructor(
    @param:ApplicationContext private val appContext: Context,
) : BackgroundWorkScheduler {
    override fun configureAutomaticAppUpdates(enabled: Boolean) {
        if (enabled) {
            enqueuePeriodicAppUpdate()
        } else {
            cancelPeriodicAppUpdate()
        }
    }

    override fun requestAppUpdateCheck() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val oneTimeWorkRequest = OneTimeWorkRequestBuilder<DownloadAvailableUpdateWorker>()
            .setConstraints(constraints)
            .addTag(Constants.Work.Tag.DOWNLOAD_AVAILABLE_UPDATE)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .setExpeditedIfAllowed()
            .build()

        WorkManager.getInstance(appContext).enqueueUniqueWork(
            ONETIME_DOWNLOAD_AVAILABLE_UPDATE,
            ExistingWorkPolicy.REPLACE,
            oneTimeWorkRequest,
        )
    }

    override fun configureAutomaticDependencyUpdates(enabled: Boolean) {
        if (enabled) {
            enqueuePeriodicDependencyUpdate()
        } else {
            cancelPeriodicDependencyUpdate()
        }
    }

    override fun requestDependencyUpdateCheck() {
        enqueueDependencyUpdate(existingWorkPolicy = ExistingWorkPolicy.REPLACE)
    }

    override suspend fun requestInitialDependencyUpdateCheck() {
        enqueueDependencyUpdate(existingWorkPolicy = ExistingWorkPolicy.KEEP).await()
    }

    override fun configureAutomaticDuplicateDownloadDeletion(enabled: Boolean) {
        if (enabled) {
            enqueuePeriodicDuplicateDeletion()
        } else {
            cancelPeriodicDuplicateDeletion()
        }
    }

    override fun enqueueDuplicateDownloadDeletion() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
            .setRequiresCharging(false)
            .setRequiresBatteryNotLow(false)
            .setRequiresStorageNotLow(false)
            .build()

        val oneTimeWorkRequest = OneTimeWorkRequestBuilder<DeleteAllDuplicateDownloadsWorker>()
            .setConstraints(constraints)
            .setInitialDelay(5, TimeUnit.MINUTES)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()

        WorkManager.getInstance(appContext).enqueueUniqueWork(
            ONETIME_DELETE_DUPLICATE_DOWNLOADS,
            ExistingWorkPolicy.REPLACE,
            oneTimeWorkRequest,
        )
    }

    override fun enqueuePeriodicOrphanDownloadFilesCleanup() {
        val initialDelayMillis = calculateDailyInitialDelayMillis(targetHour = 4)
        val periodicWorkRequest = PeriodicWorkRequestBuilder<DeleteAllOrphanDownloadFilesWorker>(
            repeatInterval = 1,
            repeatIntervalTimeUnit = TimeUnit.DAYS,
            flexTimeInterval = 1,
            flexTimeIntervalUnit = TimeUnit.HOURS,
        )
            .setInitialDelay(initialDelayMillis, TimeUnit.MILLISECONDS)
            .build()

        WorkManager.getInstance(appContext).enqueueUniquePeriodicWork(
            PERIODIC_DELETE_ORPHAN_DOWNLOADS,
            ExistingPeriodicWorkPolicy.KEEP,
            periodicWorkRequest,
        )
    }

    override fun enqueueDebouncedOrphanDownloadFilesCleanup() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
            .setRequiresCharging(false)
            .setRequiresBatteryNotLow(false)
            .setRequiresStorageNotLow(false)
            .build()

        val oneTimeWorkRequest = OneTimeWorkRequestBuilder<DeleteAllOrphanDownloadFilesWorker>()
            .setConstraints(constraints)
            .setInitialDelay(10, TimeUnit.MINUTES)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()

        WorkManager.getInstance(appContext).enqueueUniqueWork(
            ONETIME_DELETE_ORPHAN_DOWNLOAD_FILES,
            ExistingWorkPolicy.REPLACE,
            oneTimeWorkRequest,
        )
    }

    private fun enqueuePeriodicAppUpdate(
        flexHours: Long = 1,
        targetHour: Int = 3,
    ) {
        cancelLegacyPeriodic()
        val initialDelayMillis = calculateDailyInitialDelayMillis(targetHour)
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val periodicWorkRequest = PeriodicWorkRequestBuilder<DownloadAvailableUpdateWorker>(
            repeatInterval = 1,
            repeatIntervalTimeUnit = TimeUnit.DAYS,
            flexTimeInterval = flexHours,
            flexTimeIntervalUnit = TimeUnit.HOURS,
        )
            .setInitialDelay(initialDelayMillis, TimeUnit.MILLISECONDS)
            .setConstraints(constraints)
            .addTag(Constants.Work.Tag.DOWNLOAD_AVAILABLE_UPDATE)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()

        WorkManager.getInstance(appContext).enqueueUniquePeriodicWork(
            PERIODIC_DOWNLOAD_AVAILABLE_UPDATE,
            ExistingPeriodicWorkPolicy.UPDATE,
            periodicWorkRequest,
        )
    }

    private fun cancelPeriodicAppUpdate() {
        cancelLegacyPeriodic()
        WorkManager.getInstance(appContext)
            .cancelUniqueWork(PERIODIC_DOWNLOAD_AVAILABLE_UPDATE)
    }

    private fun cancelLegacyPeriodic() {
        WorkManager.getInstance(appContext)
            .cancelUniqueWork(LEGACY_PERIODIC_DOWNLOAD_AVAILABLE_UPDATE_FIRST)
        WorkManager.getInstance(appContext)
            .cancelUniqueWork(LEGACY_PERIODIC_DOWNLOAD_AVAILABLE_UPDATE_SECOND)
    }

    private fun enqueuePeriodicDependencyUpdate(
        targetHour: Int = 4,
        repeatIntervalDays: Long = 1,
        flexHours: Long = 2,
    ) {
        val initialDelayMillis = calculateDailyInitialDelayMillis(targetHour)
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val periodicWorkRequest = PeriodicWorkRequestBuilder<UpdateDependenciesWorker>(
            repeatInterval = repeatIntervalDays,
            repeatIntervalTimeUnit = TimeUnit.DAYS,
            flexTimeInterval = flexHours,
            flexTimeIntervalUnit = TimeUnit.HOURS,
        )
            .setInitialDelay(initialDelayMillis, TimeUnit.MILLISECONDS)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()

        WorkManager.getInstance(appContext).enqueueUniquePeriodicWork(
            PERIODIC_UPDATE_DEPENDENCIES,
            ExistingPeriodicWorkPolicy.UPDATE,
            periodicWorkRequest,
        )
    }

    private fun enqueueDependencyUpdate(
        existingWorkPolicy: ExistingWorkPolicy,
    ): Operation {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val oneTimeWorkRequest = OneTimeWorkRequestBuilder<UpdateDependenciesWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .setExpeditedIfAllowed()
            .build()

        return WorkManager.getInstance(appContext).enqueueUniqueWork(
            ONETIME_UPDATE_DEPENDENCIES,
            existingWorkPolicy,
            oneTimeWorkRequest,
        )
    }

    private fun cancelPeriodicDependencyUpdate() {
        WorkManager.getInstance(appContext)
            .cancelUniqueWork(PERIODIC_UPDATE_DEPENDENCIES)
    }

    private fun enqueuePeriodicDuplicateDeletion(
        targetHour: Int = 3,
        flexHours: Long = 1,
    ) {
        val initialDelayMillis = calculateDailyInitialDelayMillis(targetHour)
        val periodicWorkRequest = PeriodicWorkRequestBuilder<DeleteAllDuplicateDownloadsWorker>(
            repeatInterval = 1,
            repeatIntervalTimeUnit = TimeUnit.DAYS,
            flexTimeInterval = flexHours,
            flexTimeIntervalUnit = TimeUnit.HOURS,
        )
            .setInitialDelay(initialDelayMillis, TimeUnit.MILLISECONDS)
            .build()

        WorkManager.getInstance(appContext).enqueueUniquePeriodicWork(
            PERIODIC_DELETE_DUPLICATE_DOWNLOADS,
            ExistingPeriodicWorkPolicy.KEEP,
            periodicWorkRequest,
        )
    }

    private fun cancelPeriodicDuplicateDeletion() {
        WorkManager.getInstance(appContext).cancelUniqueWork(PERIODIC_DELETE_DUPLICATE_DOWNLOADS)
    }

    companion object {
        private const val LEGACY_PERIODIC_DOWNLOAD_AVAILABLE_UPDATE_FIRST =
            "${Constants.APP_ID}.work.periodic.DOWNLOAD_AVAILABLE_UPDATE_FIRST"
        private const val LEGACY_PERIODIC_DOWNLOAD_AVAILABLE_UPDATE_SECOND =
            "${Constants.APP_ID}.work.periodic.DOWNLOAD_AVAILABLE_UPDATE_SECOND"
    }
}
