package org.strigate.ferrot.work

import android.content.Context
import android.util.Log
import androidx.work.Data
import androidx.work.ListenableWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.ArgumentMatchers.anyLong
import org.mockito.Mock
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockStatic
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations
import org.strigate.ferrot.domain.usecase.combined.GetResumableDownloadsCombinedUseCase
import org.strigate.ferrot.domain.usecase.combined.StartDownloadCombinedUseCase
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class RequeueResumableDownloadsWorkerTest {
    private lateinit var autoCloseable: AutoCloseable

    @Mock
    private lateinit var context: Context

    @Mock
    private lateinit var getResumableDownloads: GetResumableDownloadsCombinedUseCase

    @Mock
    private lateinit var startDownload: StartDownloadCombinedUseCase

    @Before
    fun setUp() {
        autoCloseable = MockitoAnnotations.openMocks(this)
    }

    @Test
    fun doWork_succeedsWithoutStartingWhenNothingIsResumable() = runTest {
        `when`(getResumableDownloads())
            .thenReturn(emptyList())
        val parameters = mock(WorkerParameters::class.java)
        `when`(parameters.id)
            .thenReturn(UUID.randomUUID())
        `when`(parameters.inputData)
            .thenReturn(Data.EMPTY)

        val worker = RequeueResumableDownloadsWorker(
            appContext = context,
            workerParameters = parameters,
            ioDispatcher = UnconfinedTestDispatcher(),
            getResumableDownloadsCombinedUseCase = getResumableDownloads,
            startDownloadCombinedUseCase = startDownload,
        )

        assertTrue(doWork(worker) is ListenableWorker.Result.Success)
        verify(startDownload, never())
            .invoke(anyLong())
    }

    @After
    fun tearDown() {
        autoCloseable.close()
    }

    private suspend fun doWork(worker: RequeueResumableDownloadsWorker) =
        mockStatic(Log::class.java).use { worker.doWork() }
}
