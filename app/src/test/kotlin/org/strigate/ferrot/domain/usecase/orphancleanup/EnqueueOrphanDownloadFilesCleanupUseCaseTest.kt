package org.strigate.ferrot.domain.usecase.orphancleanup

import org.junit.After
import org.junit.Before
import org.junit.Test
import org.mockito.Mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoMoreInteractions
import org.mockito.MockitoAnnotations
import org.strigate.ferrot.domain.work.BackgroundWorkScheduler

class EnqueueOrphanDownloadFilesCleanupUseCaseTest {
    private lateinit var autoCloseable: AutoCloseable

    @Mock
    private lateinit var scheduler: BackgroundWorkScheduler

    @Before
    fun setUp() {
        autoCloseable = MockitoAnnotations.openMocks(this)
    }

    @Test
    fun invoke_schedulesOnlyPeriodicOrphanCleanup() {
        EnqueueOrphanDownloadFilesCleanupUseCase(scheduler)()

        verify(scheduler)
            .enqueuePeriodicOrphanDownloadFilesCleanup()
        verifyNoMoreInteractions(scheduler)
    }

    @After
    fun tearDown() {
        autoCloseable.close()
    }
}
