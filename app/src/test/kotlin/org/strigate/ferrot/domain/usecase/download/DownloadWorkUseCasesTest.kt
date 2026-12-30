package org.strigate.ferrot.domain.usecase.download

import kotlinx.coroutines.flow.flowOf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import org.mockito.Mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations
import org.strigate.ferrot.domain.model.SaveDownloadsMediaType
import org.strigate.ferrot.domain.model.SaveDownloadsState
import org.strigate.ferrot.domain.work.DownloadWorkScheduler

class DownloadWorkUseCasesTest {
    private lateinit var autoCloseable: AutoCloseable

    @Mock
    private lateinit var scheduler: DownloadWorkScheduler

    @Before
    fun setUp() {
        autoCloseable = MockitoAnnotations.openMocks(this)
    }

    @Test
    fun requestSaveDownloads_returnsWorkIdForRequestedIdsAndMediaType() {
        val ids = listOf(42L, 43L)
        `when`(scheduler.requestSaveDownloads(ids, SaveDownloadsMediaType.AUDIO))
            .thenReturn("save-id")

        val id = RequestSaveDownloadsUseCase(scheduler)(ids, SaveDownloadsMediaType.AUDIO)

        assertEquals("save-id", id)
    }

    @Test
    fun getSaveDownloadsStateAsFlow_returnsSchedulerFlow() {
        val states = flowOf(SaveDownloadsState(saving = true))
        `when`(scheduler.getSaveDownloadsStateAsFlow())
            .thenReturn(states)

        assertSame(states, GetSaveDownloadsStateAsFlowUseCase(scheduler)())
    }

    @Test
    fun requestRefreshDownloadMetadata_delegatesDownloadId() {
        RequestRefreshDownloadMetadataUseCase(scheduler)(42L)

        verify(scheduler)
            .requestRefreshDownloadMetadata(42L)
    }

    @Test
    fun requestDeleteDownloads_delegatesSelectedIds() {
        val ids = listOf(42L, 43L)

        RequestDeleteDownloadsUseCase(scheduler)(ids)

        verify(scheduler)
            .requestDeleteDownloads(ids)
    }

    @Test
    fun requestDeleteDownloads_ignoresEmptySelection() {
        RequestDeleteDownloadsUseCase(scheduler)(emptyList())

        verifyNoInteractions(scheduler)
    }

    @Test
    fun requestDeletePendingDownloadDelayed_delegatesDownloadId() {
        RequestDeletePendingDownloadDelayedUseCase(scheduler)(42L)

        verify(scheduler)
            .requestDeletePendingDownloadDelayed(42L)
    }

    @Test
    fun requestDeletePendingDownloadsDelayed_requestsDelayedBatch() {
        RequestDeletePendingDownloadsDelayedUseCase(scheduler)()

        verify(scheduler)
            .requestDeletePendingDownloadsDelayed()
    }

    @Test
    fun requestDeletePendingDownloadsImmediate_requestsImmediateBatch() {
        RequestDeletePendingDownloadsImmediateUseCase(scheduler)()

        verify(scheduler)
            .requestDeletePendingDownloadsImmediate()
    }

    @After
    fun tearDown() {
        autoCloseable.close()
    }
}
