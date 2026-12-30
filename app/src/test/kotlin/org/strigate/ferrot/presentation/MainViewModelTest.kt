package org.strigate.ferrot.presentation

import android.util.Log
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.mockito.Mock
import org.mockito.MockedStatic
import org.mockito.Mockito
import org.mockito.Mockito.doAnswer
import org.mockito.Mockito.mockStatic
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations
import org.strigate.ferrot.domain.model.Download
import org.strigate.ferrot.domain.model.DownloadStatus
import org.strigate.ferrot.domain.repository.DownloadRepository
import org.strigate.ferrot.domain.usecase.DownloadUseCase
import org.strigate.ferrot.domain.usecase.combined.StartDownloadCombinedUseCase
import org.strigate.ferrot.domain.usecase.download.GetDownloadByIdUseCase
import org.strigate.ferrot.domain.usecase.download.SaveDownloadUseCase
import org.strigate.ferrot.domain.usecase.download.UpdateDownloadsPendingDeleteUseCase
import org.strigate.ferrot.test.MainDispatcherRule

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelTest {
    private lateinit var autoCloseable: AutoCloseable

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(StandardTestDispatcher())

    private val testDispatcher: TestDispatcher = mainDispatcherRule.testDispatcher

    private var logMock: MockedStatic<Log>? = null

    @Mock
    private lateinit var downloadUseCase: DownloadUseCase

    @Mock
    private lateinit var startDownloadCombinedUseCase: StartDownloadCombinedUseCase

    @Mock
    private lateinit var downloadRepository: DownloadRepository

    @Before
    fun setUp() {
        autoCloseable = MockitoAnnotations.openMocks(this)
        logMock = mockStatic(Log::class.java)
    }

    @Test
    fun navigateTo_updatesNavigationEvent() {
        val viewModel = createViewModel()

        viewModel.navigateTo(route = Screen.Settings.route, popUpToRoute = Screen.Downloads.route)

        assertEquals(
            NavigationEvent.Route(
                route = Screen.Settings.route,
                popUpToRoute = Screen.Downloads.route,
            ),
            viewModel.navigateRoute.value,
        )
    }

    @Test
    fun navigateTo_defaultsPopUpToDownloadsToFalse() {
        val viewModel = createViewModel()

        viewModel.navigateTo(route = Screen.About.route)

        assertEquals(
            NavigationEvent.Route(route = Screen.About.route),
            viewModel.navigateRoute.value,
        )
    }

    @Test
    fun navigateToDownload_updatesNavigationEvent_whenDownloadExists() = runTest(testDispatcher) {
        val download = Download(
            id = 42L,
            uid = "uid-42",
            url = "https://example.com",
            status = DownloadStatus.QUEUED,
            seen = false,
        )
        val viewModel = createViewModel()
        `when`(downloadRepository.getById(42L))
            .thenReturn(download)

        viewModel.navigateToDownload(42L)
        advanceUntilIdle()

        assertEquals(
            NavigationEvent.Route(
                route = Screen.Download.route(42L),
                popUpToRoute = Screen.Downloads.route,
            ),
            viewModel.navigateRoute.value,
        )
    }

    @Test
    fun navigateToDownload_routesArchivedDownload_whenArchived() = runTest(testDispatcher) {
        val download = Download(
            id = 42L,
            uid = "uid-42",
            url = "https://example.com",
            status = DownloadStatus.COMPLETED,
            seen = false,
            archived = true,
        )
        val viewModel = createViewModel()
        `when`(downloadRepository.getById(42L))
            .thenReturn(download)

        viewModel.navigateToDownload(42L)
        advanceUntilIdle()

        assertEquals(
            NavigationEvent.Route(
                route = Screen.Download.route(42L, archived = true),
                popUpToRoute = Screen.Archived.route,
            ),
            viewModel.navigateRoute.value,
        )
    }

    @Test
    fun navigateToDownload_clearsPendingDelete_whenPendingDelete() = runTest(testDispatcher) {
        val download = Download(
            id = 42L,
            uid = "uid-42",
            url = "https://example.com",
            status = DownloadStatus.COMPLETED,
            seen = false,
            pendingDelete = true,
        )
        val viewModel = createViewModel()
        `when`(downloadRepository.getById(42L))
            .thenReturn(download)

        viewModel.navigateToDownload(42L)
        advanceUntilIdle()

        verify(downloadRepository)
            .updatePendingDeleteByIds(setOf(42L), false)
        assertEquals(
            NavigationEvent.Route(
                route = Screen.Download.route(42L),
                popUpToRoute = Screen.Downloads.route,
            ),
            viewModel.navigateRoute.value,
        )
    }

    @Test
    fun navigateToDownload_keepsNavigationEmpty_whenMissing() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        `when`(downloadRepository.getById(99L))
            .thenReturn(null)

        viewModel.navigateToDownload(99L)
        advanceUntilIdle()

        assertNull(viewModel.navigateRoute.value)
    }

    @Test
    fun startDownload_savesQueuedUnseenAndStarts_whenSaveSucceeds() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        val savedDownloads = mutableListOf<Download>()
        doAnswer { invocation ->
            savedDownloads += invocation.getArgument<Download>(0)
            12L
        }.`when`(downloadRepository)
            .save(anyObject())

        viewModel.startDownload(url = "https://example.com/video", uid = "share-12")
        advanceUntilIdle()

        val savedDownload = savedDownloads.single()
        assertEquals("https://example.com/video", savedDownload.url)
        assertEquals(DownloadStatus.QUEUED, savedDownload.status)
        assertFalse(savedDownload.seen)
        assertEquals("share-12", savedDownload.uid)
        assertEquals(
            NavigationEvent.Route(Screen.Downloads.route, Screen.Downloads.route),
            viewModel.navigateRoute.value,
        )

        verify(startDownloadCombinedUseCase)
            .invoke(12L)
        assertEquals(12L, viewModel.sharedDownloadId.value)

        viewModel.consumeSharedDownload(11L)
        assertEquals(12L, viewModel.sharedDownloadId.value)
        viewModel.consumeSharedDownload(12L)
        assertNull(viewModel.sharedDownloadId.value)
    }

    @Test
    fun startDownload_ignoresDuplicateShare() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        val savedDownloads = mutableListOf<Download>()
        doAnswer { invocation ->
            savedDownloads += invocation.getArgument<Download>(0)
            -1L
        }.`when`(downloadRepository)
            .save(anyObject())

        viewModel.startDownload(url = "https://example.com/video", uid = "share-12")
        advanceUntilIdle()

        assertEquals("https://example.com/video", savedDownloads.single().url)
        verifyNoInteractions(startDownloadCombinedUseCase)
        assertNull(viewModel.navigateRoute.value)
        assertNull(viewModel.sharedDownloadId.value)
    }

    @Test
    fun resetNavigate_clearsNavigationEvent() {
        val viewModel = createViewModel()

        viewModel.navigateTo(Screen.About.route)
        viewModel.resetNavigate()

        assertNull(viewModel.navigateRoute.value)
    }

    @After
    fun tearDown() {
        logMock?.close()
        logMock = null
        autoCloseable.close()
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> anyObject(): T = Mockito.any<T>() ?: null as T

    private fun createViewModel(): MainViewModel {
        val saveDownloadUseCase = SaveDownloadUseCase(downloadRepository)
        val getDownloadByIdUseCase = GetDownloadByIdUseCase(downloadRepository)
        val updateDownloadsPendingDeleteUseCase =
            UpdateDownloadsPendingDeleteUseCase(downloadRepository)

        `when`(downloadUseCase.saveDownloadUseCase)
            .thenReturn(saveDownloadUseCase)
        `when`(downloadUseCase.getDownloadByIdUseCase)
            .thenReturn(getDownloadByIdUseCase)
        `when`(downloadUseCase.updateDownloadsPendingDeleteUseCase)
            .thenReturn(updateDownloadsPendingDeleteUseCase)

        return MainViewModel(
            downloadUseCase = downloadUseCase,
            startDownloadCombinedUseCase = startDownloadCombinedUseCase,
        )
    }
}
