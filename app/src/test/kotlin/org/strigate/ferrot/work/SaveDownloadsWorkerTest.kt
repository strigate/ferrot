package org.strigate.ferrot.work

import android.app.Application
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.ForegroundUpdater
import androidx.work.ListenableWorker
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkerParameters
import androidx.work.impl.WorkManagerImpl
import androidx.work.impl.utils.futures.SettableFuture
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.Mock
import org.mockito.MockedStatic
import org.mockito.Mockito.any
import org.mockito.Mockito.eq
import org.mockito.Mockito.mockStatic
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.strigate.ferrot.app.Constants.Work.Name.ONETIME_SAVE_DOWNLOADS
import org.strigate.ferrot.app.NotificationService
import org.strigate.ferrot.data.work.DownloadWorkSchedulerImpl
import org.strigate.ferrot.domain.model.SaveDownloadsMediaType
import org.strigate.ferrot.domain.usecase.download.GetCompletedMediaFilePathsUseCase
import org.strigate.ferrot.test.MainDispatcherRule
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SaveDownloadsWorkerTest {
    private lateinit var autoCloseable: AutoCloseable

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val context: Context = RuntimeEnvironment.getApplication()

    private lateinit var workManagerStatic: MockedStatic<WorkManagerImpl>

    @Mock
    private lateinit var workManager: WorkManagerImpl

    @Mock
    private lateinit var parameters: WorkerParameters

    @Mock
    private lateinit var foregroundUpdater: ForegroundUpdater

    @Mock
    private lateinit var notificationService: NotificationService

    @Mock
    private lateinit var getCompletedMediaFilePathsUseCase: GetCompletedMediaFilePathsUseCase

    @Mock
    private lateinit var requestPlaceholder: OneTimeWorkRequest

    @Before
    fun setUp() {
        autoCloseable = MockitoAnnotations.openMocks(this)
        workManagerStatic = mockStatic(WorkManagerImpl::class.java)
        workManagerStatic.`when`<WorkManagerImpl> {
            WorkManagerImpl.getInstance(context)
        }
            .thenReturn(workManager)
        `when`(parameters.foregroundUpdater)
            .thenReturn(foregroundUpdater)
    }

    @Test
    fun doWork_restoresLargeBatchAndReportsFailedFiles() = runTest {
        val ids = (1L..2000L).toSet()
        DownloadWorkSchedulerImpl(appContext = context)
            .requestSaveDownloads(ids, SaveDownloadsMediaType.BOTH)
        val captor = ArgumentCaptor.forClass(OneTimeWorkRequest::class.java)
        verify(workManager)
            .enqueueUniqueWork(
                eq(ONETIME_SAVE_DOWNLOADS) ?: ONETIME_SAVE_DOWNLOADS,
                eq(ExistingWorkPolicy.KEEP) ?: ExistingWorkPolicy.KEEP,
                captor.capture() ?: requestPlaceholder,
            )
        val request = captor.value
        `when`(parameters.id)
            .thenReturn(request.id)
        `when`(parameters.tags)
            .thenReturn(request.tags)
        `when`(parameters.inputData)
            .thenReturn(request.workSpec.input)
        val cancel =
            PendingIntent.getBroadcast(context, 0, Intent("cancel"), PendingIntent.FLAG_IMMUTABLE)
        `when`(workManager.createCancelPendingIntent(request.id))
            .thenReturn(cancel)
        val notifications = mutableListOf<Notification>()
        `when`(
            foregroundUpdater.setForegroundAsync(
                any(Context::class.java),
                any(UUID::class.java),
                any(ForegroundInfo::class.java),
            ),
        ).thenAnswer {
            notifications += it.getArgument<ForegroundInfo>(2).notification
            SettableFuture.create<Void>().apply { set(null) }
        }
        `when`(getCompletedMediaFilePathsUseCase.invoke(ids, SaveDownloadsMediaType.BOTH))
            .thenReturn(listOf("/missing.mp4", "/missing.m4a"))
        val worker = SaveDownloadsWorker(
            appContext = context,
            workerParameters = parameters,
            ioDispatcher = mainDispatcherRule.testDispatcher,
            notificationService = notificationService,
            getCompletedMediaFilePathsUseCase = getCompletedMediaFilePathsUseCase,
        )

        val result = worker.doWork()

        assertTrue(result is ListenableWorker.Result.Failure)
        assertEquals(
            "Saved 0 of 2",
            notifications.last().extras.getString(Notification.EXTRA_TITLE),
        )
        assertEquals(cancel, notifications.last().actions.single().actionIntent)
        verify(notificationService)
            .notifyDownloaded(
                contentTitle = "Save complete",
                contentText = "Saved: 0\nSkipped: 0\nFailed: 2",
                tag = ONETIME_SAVE_DOWNLOADS,
            )
    }

    @After
    fun tearDown() {
        workManagerStatic.close()
        autoCloseable.close()
    }
}
