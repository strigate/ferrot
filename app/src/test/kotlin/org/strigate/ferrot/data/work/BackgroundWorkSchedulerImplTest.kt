package org.strigate.ferrot.data.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.Operation
import androidx.work.PeriodicWorkRequest
import androidx.work.impl.WorkManagerImpl
import androidx.work.impl.model.WorkSpec
import androidx.work.impl.utils.futures.SettableFuture
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyString
import org.mockito.ArgumentMatchers.eq
import org.mockito.Mock
import org.mockito.MockedStatic
import org.mockito.Mockito.mockStatic
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoMoreInteractions
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations
import org.strigate.ferrot.app.Constants
import org.strigate.ferrot.app.Constants.Work.Name.ONETIME_DELETE_DUPLICATE_DOWNLOADS
import org.strigate.ferrot.app.Constants.Work.Name.ONETIME_DELETE_ORPHAN_DOWNLOAD_FILES
import org.strigate.ferrot.app.Constants.Work.Name.ONETIME_DOWNLOAD_AVAILABLE_UPDATE
import org.strigate.ferrot.app.Constants.Work.Name.ONETIME_UPDATE_DEPENDENCIES
import org.strigate.ferrot.app.Constants.Work.Name.PERIODIC_DELETE_DUPLICATE_DOWNLOADS
import org.strigate.ferrot.app.Constants.Work.Name.PERIODIC_DELETE_ORPHAN_DOWNLOADS
import org.strigate.ferrot.app.Constants.Work.Name.PERIODIC_DOWNLOAD_AVAILABLE_UPDATE
import org.strigate.ferrot.app.Constants.Work.Name.PERIODIC_UPDATE_DEPENDENCIES
import org.strigate.ferrot.work.DeleteAllDuplicateDownloadsWorker
import org.strigate.ferrot.work.DeleteAllOrphanDownloadFilesWorker
import org.strigate.ferrot.work.DownloadAvailableUpdateWorker
import org.strigate.ferrot.work.UpdateDependenciesWorker
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalCoroutinesApi::class)
class BackgroundWorkSchedulerImplTest {
    private lateinit var autoCloseable: AutoCloseable

    private lateinit var workManagerStatic: MockedStatic<WorkManagerImpl>

    private lateinit var scheduler: BackgroundWorkSchedulerImpl

    @Mock
    private lateinit var appContext: Context

    @Mock
    private lateinit var workManager: WorkManagerImpl

    @Mock
    private lateinit var operation: Operation

    @Mock
    private lateinit var oneTimeRequestPlaceholder: OneTimeWorkRequest

    @Mock
    private lateinit var periodicRequestPlaceholder: PeriodicWorkRequest

    @Before
    fun setUp() {
        autoCloseable = MockitoAnnotations.openMocks(this)
        workManagerStatic = mockStatic(WorkManagerImpl::class.java)
        workManagerStatic.`when`<WorkManagerImpl> {
            WorkManagerImpl.getInstance(appContext)
        }
            .thenReturn(workManager)
        `when`(
            workManager.enqueueUniqueWork(
                anyString(),
                any(ExistingWorkPolicy::class.java) ?: ExistingWorkPolicy.REPLACE,
                any(OneTimeWorkRequest::class.java) ?: oneTimeRequestPlaceholder,
            ),
        )
            .thenReturn(operation)
        scheduler = BackgroundWorkSchedulerImpl(appContext = appContext)
    }

    @Test
    fun automaticAppUpdates_preserveDailyRequestAndRemoveLegacySchedules() {
        scheduler.configureAutomaticAppUpdates(enabled = true)

        verifyLegacyCancellation()
        val request = periodicRequest(
            name = PERIODIC_DOWNLOAD_AVAILABLE_UPDATE,
            policy = ExistingPeriodicWorkPolicy.UPDATE,
        )
        assertPeriodicRequest(
            request = request,
            workerName = DownloadAvailableUpdateWorker::class.java.name,
            flexHours = 1,
        )
        assertConnectedWithBackoff(request.workSpec)
        assertTrue(Constants.Work.Tag.DOWNLOAD_AVAILABLE_UPDATE in request.tags)
        verifyNoMoreInteractions(workManager)
    }

    @Test
    fun automaticDependencyUpdates_preserveUpdatePolicyAndTwoHourFlex() {
        scheduler.configureAutomaticDependencyUpdates(enabled = true)

        val request = periodicRequest(
            name = PERIODIC_UPDATE_DEPENDENCIES,
            policy = ExistingPeriodicWorkPolicy.UPDATE,
        )
        assertPeriodicRequest(
            request = request,
            workerName = UpdateDependenciesWorker::class.java.name,
            flexHours = 2,
        )
        assertConnectedWithBackoff(request.workSpec)
        verifyNoMoreInteractions(workManager)
    }

    @Test
    fun automaticDuplicateDeletion_preservesKeepPolicyAndNoNetworkRequirement() {
        scheduler.configureAutomaticDuplicateDownloadDeletion(enabled = true)

        val request = periodicRequest(
            name = PERIODIC_DELETE_DUPLICATE_DOWNLOADS,
            policy = ExistingPeriodicWorkPolicy.KEEP,
        )
        assertPeriodicRequest(
            request = request,
            workerName = DeleteAllDuplicateDownloadsWorker::class.java.name,
            flexHours = 1,
        )
        assertEquals(NetworkType.NOT_REQUIRED, request.workSpec.constraints.requiredNetworkType)
        verifyNoMoreInteractions(workManager)
    }

    @Test
    fun disablingAutomaticWork_cancelsCurrentAndLegacySchedules() {
        scheduler.configureAutomaticAppUpdates(enabled = false)
        scheduler.configureAutomaticDependencyUpdates(enabled = false)
        scheduler.configureAutomaticDuplicateDownloadDeletion(enabled = false)

        verifyLegacyCancellation()
        verify(workManager)
            .cancelUniqueWork(PERIODIC_DOWNLOAD_AVAILABLE_UPDATE)
        verify(workManager)
            .cancelUniqueWork(PERIODIC_UPDATE_DEPENDENCIES)
        verify(workManager)
            .cancelUniqueWork(PERIODIC_DELETE_DUPLICATE_DOWNLOADS)
        verifyNoMoreInteractions(workManager)
    }

    @Test
    fun manualAppCheck_replacesWorkAndPreservesUpdateTag() {
        scheduler.requestAppUpdateCheck()

        val request = oneTimeRequest(
            name = ONETIME_DOWNLOAD_AVAILABLE_UPDATE,
            policy = ExistingWorkPolicy.REPLACE,
        )
        assertEquals(
            DownloadAvailableUpdateWorker::class.java.name,
            request.workSpec.workerClassName,
        )
        assertConnectedWithBackoff(request.workSpec)
        assertTrue(Constants.Work.Tag.DOWNLOAD_AVAILABLE_UPDATE in request.tags)
        verifyNoMoreInteractions(workManager)
    }

    @Test
    fun manualDependencyCheck_replacesWork() {
        scheduler.requestDependencyUpdateCheck()

        val request =
            oneTimeRequest(name = ONETIME_UPDATE_DEPENDENCIES, policy = ExistingWorkPolicy.REPLACE)
        assertEquals(UpdateDependenciesWorker::class.java.name, request.workSpec.workerClassName)
        assertConnectedWithBackoff(request.workSpec)
        verifyNoMoreInteractions(workManager)
    }

    @Test
    fun initialDependencyCheck_keepsWorkAndWaitsForEnqueueCompletion() = runTest {
        val result = SettableFuture.create<Operation.State.SUCCESS>()
        `when`(operation.result).thenReturn(result)

        val enqueue = async { scheduler.requestInitialDependencyUpdateCheck() }
        runCurrent()

        assertFalse(enqueue.isCompleted)
        val request =
            oneTimeRequest(name = ONETIME_UPDATE_DEPENDENCIES, policy = ExistingWorkPolicy.KEEP)
        assertEquals(UpdateDependenciesWorker::class.java.name, request.workSpec.workerClassName)
        result.set(Operation.SUCCESS)
        enqueue.await()
        verifyNoMoreInteractions(workManager)
    }

    @Test
    fun duplicateDeletion_preservesFiveMinuteDebounceAndReplacementPolicy() {
        scheduler.enqueueDuplicateDownloadDeletion()

        val request = oneTimeRequest(
            name = ONETIME_DELETE_DUPLICATE_DOWNLOADS,
            policy = ExistingWorkPolicy.REPLACE,
        )
        assertEquals(
            DeleteAllDuplicateDownloadsWorker::class.java.name,
            request.workSpec.workerClassName,
        )
        assertEquals(TimeUnit.MINUTES.toMillis(5), request.workSpec.initialDelay)
        assertEquals(NetworkType.NOT_REQUIRED, request.workSpec.constraints.requiredNetworkType)
        assertFalse(request.workSpec.constraints.requiresCharging())
        assertFalse(request.workSpec.constraints.requiresBatteryNotLow())
        assertFalse(request.workSpec.constraints.requiresStorageNotLow())
        assertEquals(BackoffPolicy.EXPONENTIAL, request.workSpec.backoffPolicy)
        assertEquals(TimeUnit.SECONDS.toMillis(30), request.workSpec.backoffDelayDuration)
        verifyNoMoreInteractions(workManager)
    }

    @Test
    fun periodicOrphanCleanup_keepsDailyWorkWithOneHourFlex() {
        scheduler.enqueuePeriodicOrphanDownloadFilesCleanup()

        val request = periodicRequest(
            name = PERIODIC_DELETE_ORPHAN_DOWNLOADS,
            policy = ExistingPeriodicWorkPolicy.KEEP,
        )
        assertPeriodicRequest(
            request = request,
            workerName = DeleteAllOrphanDownloadFilesWorker::class.java.name,
            flexHours = 1,
        )
        verifyNoMoreInteractions(workManager)
    }

    @Test
    fun debouncedOrphanCleanup_replacesWorkWithTenMinuteDelay() {
        scheduler.enqueueDebouncedOrphanDownloadFilesCleanup()

        val request = oneTimeRequest(
            name = ONETIME_DELETE_ORPHAN_DOWNLOAD_FILES,
            policy = ExistingWorkPolicy.REPLACE,
        )
        val spec = request.workSpec
        assertEquals(DeleteAllOrphanDownloadFilesWorker::class.java.name, spec.workerClassName)
        assertEquals(TimeUnit.MINUTES.toMillis(10), spec.initialDelay)
        assertEquals(NetworkType.NOT_REQUIRED, spec.constraints.requiredNetworkType)
        assertFalse(spec.constraints.requiresCharging())
        assertFalse(spec.constraints.requiresBatteryNotLow())
        assertFalse(spec.constraints.requiresStorageNotLow())
        assertEquals(BackoffPolicy.EXPONENTIAL, spec.backoffPolicy)
        assertEquals(TimeUnit.SECONDS.toMillis(30), spec.backoffDelayDuration)
        verifyNoMoreInteractions(workManager)
    }

    @After
    fun tearDown() {
        workManagerStatic.close()
        autoCloseable.close()
    }

    private fun periodicRequest(
        name: String,
        policy: ExistingPeriodicWorkPolicy,
    ): PeriodicWorkRequest {
        val captor = ArgumentCaptor.forClass(PeriodicWorkRequest::class.java)
        verify(workManager)
            .enqueueUniquePeriodicWork(
                eq(name) ?: name,
                eq(policy) ?: policy,
                captor.capture() ?: periodicRequestPlaceholder,
            )
        return captor.value
    }

    private fun oneTimeRequest(name: String, policy: ExistingWorkPolicy): OneTimeWorkRequest {
        val captor = ArgumentCaptor.forClass(OneTimeWorkRequest::class.java)
        verify(workManager)
            .enqueueUniqueWork(
                eq(name) ?: name,
                eq(policy) ?: policy,
                captor.capture() ?: oneTimeRequestPlaceholder,
            )
        return captor.value
    }

    private fun assertPeriodicRequest(
        request: PeriodicWorkRequest,
        workerName: String,
        flexHours: Long,
    ) {
        assertEquals(workerName, request.workSpec.workerClassName)
        assertEquals(TimeUnit.DAYS.toMillis(1), request.workSpec.intervalDuration)
        assertEquals(TimeUnit.HOURS.toMillis(flexHours), request.workSpec.flexDuration)
        assertTrue(request.workSpec.initialDelay in 0..TimeUnit.DAYS.toMillis(1))
    }

    private fun assertConnectedWithBackoff(workSpec: WorkSpec) {
        assertEquals(NetworkType.CONNECTED, workSpec.constraints.requiredNetworkType)
        assertEquals(BackoffPolicy.EXPONENTIAL, workSpec.backoffPolicy)
        assertEquals(TimeUnit.SECONDS.toMillis(30), workSpec.backoffDelayDuration)
    }

    private fun verifyLegacyCancellation() {
        verify(workManager)
            .cancelUniqueWork("${Constants.APP_ID}.work.periodic.DOWNLOAD_AVAILABLE_UPDATE_FIRST")
        verify(workManager)
            .cancelUniqueWork("${Constants.APP_ID}.work.periodic.DOWNLOAD_AVAILABLE_UPDATE_SECOND")
    }
}
