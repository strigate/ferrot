package org.strigate.ferrot.domain.usecase.download

import android.content.Context
import androidx.work.impl.WorkManagerImpl
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.mockito.Mock
import org.mockito.Mockito.mockStatic
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoMoreInteractions
import org.mockito.MockitoAnnotations
import org.strigate.ferrot.data.work.DownloadWorkSchedulerImpl
import org.strigate.ferrot.util.uniqueDownloadWorkName

class StopDownloadUseCaseTest {
    private lateinit var autoCloseable: AutoCloseable

    @Mock
    private lateinit var appContext: Context

    @Mock
    private lateinit var workManager: WorkManagerImpl

    @Before
    fun setUp() {
        autoCloseable = MockitoAnnotations.openMocks(this)
    }

    @Test
    fun invoke_cancelsOnlyRequestedDownloadWork() {
        val useCase = StopDownloadUseCase(
            downloadWorkScheduler = DownloadWorkSchedulerImpl(appContext = appContext),
        )

        mockStatic(WorkManagerImpl::class.java).use { workManagerStatic ->
            workManagerStatic.`when`<WorkManagerImpl> {
                WorkManagerImpl.getInstance(appContext)
            }.thenReturn(workManager)

            useCase(42L)

            verify(workManager)
                .cancelUniqueWork(uniqueDownloadWorkName(42L))
            verifyNoMoreInteractions(workManager)
        }
    }

    @After
    fun tearDown() {
        autoCloseable.close()
    }
}
