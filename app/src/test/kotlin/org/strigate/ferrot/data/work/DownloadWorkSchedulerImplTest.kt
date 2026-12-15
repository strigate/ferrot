package org.strigate.ferrot.data.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.impl.WorkManagerImpl
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.eq
import org.mockito.Mock
import org.mockito.MockedStatic
import org.mockito.Mockito.mockStatic
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoMoreInteractions
import org.mockito.MockitoAnnotations
import org.strigate.ferrot.app.Constants.Work.Name.KEY_ID
import org.strigate.ferrot.app.Constants.Work.Name.KEY_WIFI_ONLY_DOWNLOADS_ENABLED
import org.strigate.ferrot.app.Constants.Work.Name.ONETIME_DOWNLOAD
import org.strigate.ferrot.work.DownloadWorker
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
        }.thenReturn(workManager)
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

        verify(workManager).cancelUniqueWork("$ONETIME_DOWNLOAD-42")
        verifyNoMoreInteractions(workManager)
    }

    @After
    fun tearDown() {
        workManagerStatic.close()
        autoCloseable.close()
    }

    private fun assertDownloadRequest(wifiOnly: Boolean, networkType: NetworkType) {
        scheduler.enqueueOneTimeReplace(downloadId = 42L, wifiOnlyDownloadsEnabled = wifiOnly)

        val captor = ArgumentCaptor.forClass(OneTimeWorkRequest::class.java)
        verify(workManager).enqueueUniqueWork(
            eq("$ONETIME_DOWNLOAD-42") ?: "$ONETIME_DOWNLOAD-42",
            eq(ExistingWorkPolicy.REPLACE) ?: ExistingWorkPolicy.REPLACE,
            captor.capture() ?: oneTimeRequestPlaceholder,
        )
        val request = captor.value
        assertEquals(DownloadWorker::class.java.name, request.workSpec.workerClassName)
        assertEquals(networkType, request.workSpec.constraints.requiredNetworkType)
        assertEquals(BackoffPolicy.EXPONENTIAL, request.workSpec.backoffPolicy)
        assertEquals(TimeUnit.SECONDS.toMillis(10), request.workSpec.backoffDelayDuration)
        assertEquals(42L, request.workSpec.input.getLong(KEY_ID, -1L))
        assertEquals(
            wifiOnly,
            request.workSpec.input.getBoolean(KEY_WIFI_ONLY_DOWNLOADS_ENABLED, !wifiOnly)
        )
        verifyNoMoreInteractions(workManager)
    }
}
