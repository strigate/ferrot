package org.strigate.ferrot.work

import android.app.Application
import android.content.Context
import androidx.work.ForegroundInfo
import androidx.work.ForegroundUpdater
import androidx.work.ListenableWorker
import androidx.work.WorkerParameters
import androidx.work.impl.utils.futures.SettableFuture
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.Mock
import org.mockito.MockedStatic
import org.mockito.Mockito.any
import org.mockito.Mockito.anyLong
import org.mockito.Mockito.doAnswer
import org.mockito.Mockito.inOrder
import org.mockito.Mockito.mockStatic
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.strigate.ferrot.app.YoutubeDlRuntimeInitializer
import org.strigate.ferrot.domain.usecase.StateUseCase
import org.strigate.ferrot.domain.usecase.state.SaveLastDependencyUpdateCheckMillisUseCase
import org.strigate.ferrot.test.MainDispatcherRule
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class UpdateDependenciesWorkerTest {
    private lateinit var autoCloseable: AutoCloseable

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val context: Context = RuntimeEnvironment.getApplication()

    private lateinit var youtubeStatic: MockedStatic<YoutubeDL>

    @Mock
    private lateinit var parameters: WorkerParameters

    @Mock
    private lateinit var foregroundUpdater: ForegroundUpdater

    @Mock
    private lateinit var initializer: YoutubeDlRuntimeInitializer

    @Mock
    private lateinit var youtube: YoutubeDL

    @Mock
    private lateinit var stateUseCase: StateUseCase

    @Mock
    private lateinit var saveLastCheck: SaveLastDependencyUpdateCheckMillisUseCase

    @Before
    fun setUp() {
        autoCloseable = MockitoAnnotations.openMocks(this)
        youtubeStatic = mockStatic(YoutubeDL::class.java)
        youtubeStatic.`when`<YoutubeDL> { YoutubeDL.getInstance() }
            .thenReturn(youtube)
        `when`(parameters.id)
            .thenReturn(UUID(0L, 42L))
        `when`(parameters.foregroundUpdater)
            .thenReturn(foregroundUpdater)
        `when`(
            foregroundUpdater.setForegroundAsync(
                any(Context::class.java),
                any(UUID::class.java),
                any(ForegroundInfo::class.java),
            ),
        )
            .thenAnswer { SettableFuture.create<Void>().apply { set(null) } }
        `when`(stateUseCase.saveLastDependencyUpdateCheckMillisUseCase)
            .thenReturn(saveLastCheck)
        `when`(youtube.updateYoutubeDL(context, YoutubeDL.UpdateChannel.STABLE))
            .thenReturn(YoutubeDL.UpdateStatus.DONE)
    }

    @Test
    fun successfulUpdateInitializesRuntimeAndRecordsCheckTime() = runTest {
        val before = System.currentTimeMillis()

        val result = createWorker().doWork()

        assertTrue(result is ListenableWorker.Result.Success)
        val order = inOrder(initializer, youtube, saveLastCheck)
        order.verify(initializer)
            .initializeIfNeeded()
        order.verify(youtube)
            .updateYoutubeDL(context, YoutubeDL.UpdateChannel.STABLE)
        val timestamp = ArgumentCaptor.forClass(Long::class.javaObjectType)
        order.verify(saveLastCheck)
            .invoke(timestamp.capture())

        assertTrue(timestamp.value in before..System.currentTimeMillis())
    }

    @Test
    fun alreadyUpToDateIsSuccessfulAndRecordsCheck() = runTest {
        `when`(youtube.updateYoutubeDL(context, YoutubeDL.UpdateChannel.STABLE))
            .thenReturn(YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE)

        assertTrue(createWorker().doWork() is ListenableWorker.Result.Success)

        verify(saveLastCheck)
            .invoke(anyLong())
    }

    @Test
    fun updateFailureReturnsFailureAndRecordsCheck() = runTest {
        `when`(youtube.updateYoutubeDL(context, YoutubeDL.UpdateChannel.STABLE))
            .thenThrow(IllegalStateException("update failed"))

        assertTrue(createWorker().doWork() is ListenableWorker.Result.Failure)

        verify(saveLastCheck)
            .invoke(anyLong())
    }

    @Test
    fun initializationFailureDoesNotAttemptUpdate() = runTest {
        doAnswer { throw IllegalStateException("initialization failed") }
            .`when`(initializer)
            .initializeIfNeeded()

        assertTrue(createWorker().doWork() is ListenableWorker.Result.Failure)

        verifyNoInteractions(youtube)
        verify(saveLastCheck)
            .invoke(anyLong())
    }

    @Test
    fun timestampFailureDoesNotChangeSuccessfulResult() = runTest {
        doAnswer { throw IllegalStateException("storage unavailable") }
            .`when`(saveLastCheck)
            .invoke(anyLong())

        assertTrue(createWorker().doWork() is ListenableWorker.Result.Success)
    }

    @Test
    fun timestampFailureDoesNotChangeFailedResult() = runTest {
        `when`(youtube.updateYoutubeDL(context, YoutubeDL.UpdateChannel.STABLE))
            .thenThrow(IllegalStateException("update failed"))
        doAnswer { throw IllegalStateException("storage unavailable") }
            .`when`(saveLastCheck)
            .invoke(anyLong())

        assertTrue(createWorker().doWork() is ListenableWorker.Result.Failure)
    }

    @Test
    fun initializationCancellationPropagatesWithoutUpdatingOrRecordingCheck() = runTest {
        val cancellation = CancellationException("stopped")
        doAnswer { throw cancellation }
            .`when`(initializer)
            .initializeIfNeeded()

        assertSame(cancellation, runCatching { createWorker().doWork() }.exceptionOrNull())

        verifyNoInteractions(youtube, saveLastCheck)
    }

    @Test
    fun updateCancellationPropagatesWithoutRecordingCheck() = runTest {
        val cancellation = CancellationException("stopped")
        `when`(youtube.updateYoutubeDL(context, YoutubeDL.UpdateChannel.STABLE))
            .thenThrow(cancellation)

        val failure = runCatching { createWorker().doWork() }.exceptionOrNull()

        assertTrue(failure is CancellationException)
        assertEquals(cancellation.message, failure?.message)

        verify(saveLastCheck, never())
            .invoke(anyLong())
    }

    @Test
    fun timestampCancellationPropagates() = runTest {
        val cancellation = CancellationException("stopped")
        doAnswer { throw cancellation }
            .`when`(saveLastCheck)
            .invoke(anyLong())

        assertSame(cancellation, runCatching { createWorker().doWork() }.exceptionOrNull())
    }

    @After
    fun tearDown() {
        youtubeStatic.close()
        autoCloseable.close()
    }

    private fun createWorker() = UpdateDependenciesWorker(
        appContext = context,
        workerParameters = parameters,
        ioDispatcher = mainDispatcherRule.testDispatcher,
        stateUseCase = stateUseCase,
        youtubeDlRuntimeInitializer = initializer,
    )
}
