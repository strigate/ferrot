package org.strigate.ferrot.data.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkInfo
import androidx.work.impl.WorkManagerImpl
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.eq
import org.mockito.Mock
import org.mockito.MockedStatic
import org.mockito.Mockito.mockStatic
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.verifyNoMoreInteractions
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations
import org.strigate.ferrot.app.Constants.Work.Name.KEY_ID
import org.strigate.ferrot.app.Constants.Work.Name.KEY_WIFI_ONLY_DOWNLOADS_ENABLED
import org.strigate.ferrot.app.Constants.Work.Name.ONETIME_DELETE_DOWNLOADS
import org.strigate.ferrot.app.Constants.Work.Name.ONETIME_DELETE_PENDING_DOWNLOADS_DELAYED
import org.strigate.ferrot.app.Constants.Work.Name.ONETIME_DELETE_PENDING_DOWNLOADS_IMMEDIATE
import org.strigate.ferrot.app.Constants.Work.Name.ONETIME_DELETE_PENDING_DOWNLOAD_DELAYED
import org.strigate.ferrot.app.Constants.Work.Name.ONETIME_DOWNLOAD
import org.strigate.ferrot.app.Constants.Work.Name.ONETIME_REFRESH_DOWNLOAD_METADATA
import org.strigate.ferrot.app.Constants.Work.Name.ONETIME_SAVE_DOWNLOADS
import org.strigate.ferrot.domain.model.SaveDownloadsMediaType
import org.strigate.ferrot.domain.model.SaveDownloadsState
import org.strigate.ferrot.work.DeleteDownloadsWorker
import org.strigate.ferrot.work.DeletePendingDownloadDelayedWorker
import org.strigate.ferrot.work.DeletePendingDownloadsDelayedWorker
import org.strigate.ferrot.work.DeletePendingDownloadsImmediateWorker
import org.strigate.ferrot.work.DownloadWorker
import org.strigate.ferrot.work.RefreshDownloadMetadataWorker
import org.strigate.ferrot.work.SaveDownloadsWorker
import java.util.UUID
import java.util.concurrent.TimeUnit

class DownloadWorkSchedulerImplTest {
    private lateinit var autoCloseable: AutoCloseable

    private lateinit var workManagerStatic: MockedStatic<WorkManagerImpl>

    private lateinit var scheduler: DownloadWorkSchedulerImpl

    @Mock
    private lateinit var appContext: Context

    @Mock
    private lateinit var workManager: WorkManagerImpl

    @Mock
    private lateinit var oneTimeRequestPlaceholder: OneTimeWorkRequest

    @Before
    fun setUp() {
        autoCloseable = MockitoAnnotations.openMocks(this)
        workManagerStatic = mockStatic(WorkManagerImpl::class.java)
        workManagerStatic.`when`<WorkManagerImpl> {
            WorkManagerImpl.getInstance(appContext)
        }
            .thenReturn(workManager)
        scheduler = DownloadWorkSchedulerImpl(appContext = appContext)
    }

    @Test
    fun enqueue_allowsConnectedNetworkWhenWifiOnlyIsDisabled() {
        assertDownloadRequest(wifiOnly = false, networkType = NetworkType.CONNECTED)
    }

    @Test
    fun enqueue_requiresUnmeteredNetworkWhenWifiOnlyIsEnabled() {
        assertDownloadRequest(wifiOnly = true, networkType = NetworkType.UNMETERED)
    }

    @Test
    fun cancel_targetsOnlyRequestedDownload() {
        scheduler.cancelUnique(42L)

        verify(workManager)
            .cancelUniqueWork("$ONETIME_DOWNLOAD-42")
        verifyNoMoreInteractions(workManager)
    }

    @Test
    fun save_keepsExistingWorkAndReturnsRequestId() {
        val id = scheduler.requestSaveDownloads(listOf(42L, 43L), SaveDownloadsMediaType.BOTH)

        val request = oneTimeRequest(
            name = ONETIME_SAVE_DOWNLOADS,
            policy = ExistingWorkPolicy.KEEP,
        )
        assertEquals(request.id.toString(), id)
        assertEquals(SaveDownloadsWorker::class.java.name, request.workSpec.workerClassName)
        assertEquals("BOTH", request.workSpec.input.getString("key_media_type"))
        assertTrue(request.tags.containsAll(listOf("save_download_42", "save_download_43")))
        verifyNoMoreInteractions(workManager)
    }

    @Test
    fun saveState_reportsActiveWorkAndFirstSuccessWithoutDuplicateStates() = runTest {
        val active = workInfo(WorkInfo.State.RUNNING)
        val saved = workInfo(WorkInfo.State.SUCCEEDED)
        val other = workInfo(WorkInfo.State.SUCCEEDED)
        val failed = workInfo(WorkInfo.State.FAILED)
        `when`(workManager.getWorkInfosForUniqueWorkFlow(ONETIME_SAVE_DOWNLOADS))
            .thenReturn(
                flowOf(
                    emptyList(),
                    listOf(failed),
                    listOf(active),
                    listOf(saved, other, active),
                    listOf(saved),
                ),
            )

        val states = scheduler.getSaveDownloadsStateAsFlow().toList()

        assertEquals(
            listOf(
                SaveDownloadsState(),
                SaveDownloadsState(saving = true),
                SaveDownloadsState(saving = true, successfulWorkId = saved.id.toString()),
                SaveDownloadsState(successfulWorkId = saved.id.toString()),
            ),
            states,
        )
    }

    @Test
    fun refreshMetadata_keepsConnectedWorkForRequestedDownload() {
        scheduler.requestRefreshDownloadMetadata(42L)

        val request = oneTimeRequest(
            name = "$ONETIME_REFRESH_DOWNLOAD_METADATA-42",
            policy = ExistingWorkPolicy.KEEP,
        )
        val spec = request.workSpec
        assertEquals(RefreshDownloadMetadataWorker::class.java.name, spec.workerClassName)
        assertEquals(NetworkType.CONNECTED, spec.constraints.requiredNetworkType)
        assertEquals(42L, spec.input.getLong(KEY_ID, -1L))
        verifyNoMoreInteractions(workManager)
    }

    @Test
    fun delete_appendsBatchWithRequestedIds() {
        scheduler.requestDeleteDownloads(listOf(42L, 43L))

        val request = oneTimeRequest(
            name = ONETIME_DELETE_DOWNLOADS,
            policy = ExistingWorkPolicy.APPEND_OR_REPLACE,
        )
        assertDeletionRequest(request, DeleteDownloadsWorker::class.java.name)
        assertArrayEquals(
            longArrayOf(42L, 43L),
            request.workSpec.input.getLongArray("key_download_ids"),
        )
    }

    @Test
    fun deletePendingDownload_replacesOnlyRequestedDownloadWithUndoDelay() {
        scheduler.requestDeletePendingDownloadDelayed(42L)

        val request = oneTimeRequest(
            name = "$ONETIME_DELETE_PENDING_DOWNLOAD_DELAYED-42",
            policy = ExistingWorkPolicy.REPLACE,
        )
        assertDeletionRequest(request, DeletePendingDownloadDelayedWorker::class.java.name)
        assertEquals(42L, request.workSpec.input.getLong(KEY_ID, -1L))
        assertEquals(5_000L, request.workSpec.input.getLong("key_delay_millis", -1L))
    }

    @Test
    fun deletePendingDownloads_replacesBatchWithUndoDelay() {
        scheduler.requestDeletePendingDownloadsDelayed()

        val request = oneTimeRequest(
            name = ONETIME_DELETE_PENDING_DOWNLOADS_DELAYED,
            policy = ExistingWorkPolicy.REPLACE,
        )
        assertDeletionRequest(request, DeletePendingDownloadsDelayedWorker::class.java.name)
        assertEquals(5_000L, request.workSpec.input.getLong("key_delay_millis", -1L))
    }

    @Test
    fun deletePendingDownloadsImmediately_replacesBatchWithoutUndoDelay() {
        scheduler.requestDeletePendingDownloadsImmediate()

        val request = oneTimeRequest(
            name = ONETIME_DELETE_PENDING_DOWNLOADS_IMMEDIATE,
            policy = ExistingWorkPolicy.REPLACE,
        )
        assertDeletionRequest(request, DeletePendingDownloadsImmediateWorker::class.java.name)
        assertTrue(request.workSpec.input.keyValueMap.isEmpty())
    }

    @Test
    fun emptyBatchesAndInvalidPendingIds_doNotScheduleWork() {
        assertNull(scheduler.requestSaveDownloads(emptyList(), SaveDownloadsMediaType.BOTH))
        scheduler.requestDeleteDownloads(emptyList())
        scheduler.requestDeletePendingDownloadDelayed(0L)
        scheduler.requestDeletePendingDownloadDelayed(-1L)

        verifyNoInteractions(workManager)
    }

    @After
    fun tearDown() {
        workManagerStatic.close()
        autoCloseable.close()
    }

    private fun assertDownloadRequest(wifiOnly: Boolean, networkType: NetworkType) {
        scheduler.enqueueOneTimeReplace(downloadId = 42L, wifiOnlyDownloadsEnabled = wifiOnly)

        val request = oneTimeRequest(
            name = "$ONETIME_DOWNLOAD-42",
            policy = ExistingWorkPolicy.REPLACE,
        )
        assertEquals(DownloadWorker::class.java.name, request.workSpec.workerClassName)
        assertEquals(networkType, request.workSpec.constraints.requiredNetworkType)
        assertEquals(BackoffPolicy.EXPONENTIAL, request.workSpec.backoffPolicy)
        assertEquals(TimeUnit.SECONDS.toMillis(10), request.workSpec.backoffDelayDuration)
        assertEquals(42L, request.workSpec.input.getLong(KEY_ID, -1L))
        assertEquals(
            wifiOnly,
            request.workSpec.input.getBoolean(KEY_WIFI_ONLY_DOWNLOADS_ENABLED, !wifiOnly),
        )
        verifyNoMoreInteractions(workManager)
    }

    private fun workInfo(state: WorkInfo.State) = WorkInfo(
        id = UUID.randomUUID(),
        state = state,
        tags = emptySet(),
    )

    private fun assertDeletionRequest(request: OneTimeWorkRequest, workerName: String) {
        val spec = request.workSpec
        assertEquals(workerName, spec.workerClassName)
        assertEquals(0L, spec.initialDelay)
        assertEquals(NetworkType.NOT_REQUIRED, spec.constraints.requiredNetworkType)
        assertFalse(spec.constraints.requiresCharging())
        assertFalse(spec.constraints.requiresBatteryNotLow())
        assertFalse(spec.constraints.requiresStorageNotLow())
        assertEquals(BackoffPolicy.EXPONENTIAL, spec.backoffPolicy)
        assertEquals(TimeUnit.SECONDS.toMillis(30), spec.backoffDelayDuration)
        verifyNoMoreInteractions(workManager)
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
}
