package org.strigate.ferrot.presentation.screen.downloads

import android.app.Application
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.currentRecomposeScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowSystemClock
import org.strigate.ferrot.presentation.local.LocalIoDispatcher
import org.strigate.ferrot.domain.model.SaveDownloadsState
import org.strigate.ferrot.presentation.model.DownloadItemUiData
import org.strigate.ferrot.presentation.model.DownloadStatusUiData
import org.strigate.ferrot.presentation.model.DownloadSwipeActionUiData
import org.strigate.ferrot.presentation.model.DownloadsUiData
import org.strigate.ferrot.presentation.state.DownloadsUiState
import org.strigate.ferrot.presentation.theme.Dimens
import org.strigate.ferrot.presentation.theme.LocalDimens
import org.strigate.refinery.theme.RefineryTheme
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DownloadsLayoutTest {
    private var composeRoot: ViewRootForTest? = null

    private var items by mutableStateOf(emptyList<DownloadItemUiData>())

    private var pendingDeleteIds by mutableStateOf(emptySet<Long>())

    private var dismissingIds by mutableStateOf(emptySet<Long>())

    private var archivingIds by mutableStateOf(emptySet<Long>())

    private var measureGrid by mutableStateOf(true)

    private var sharedDownloadId by mutableStateOf<Long?>(null)

    @Before
    fun setUp() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
    }

    @Test
    fun freshScreenShowsDownloadsAfterLoadingWithoutTouch() {
        for (loadingFrames in 2..6) {
            assertFreshDownloadsDraw(loadingFrames = loadingFrames)
        }
    }

    @Test
    fun missedLoadingUpdateRecoversWithoutAnotherEmission() {
        assertFreshDownloadsDraw(missUpdate = true)
    }

    @Test
    fun firstDrawRecoversWhenParentAlreadyNeedsLayout() {
        assertFreshDownloadsDraw(parentNeedsLayout = true)
    }

    @Test
    fun newDownloadSurvivesAnotherUpdateBeforeFirstMeasure() {
        val grid = LazyGridState(firstVisibleItemIndex = 6)
        items = (1L..30L).map(::download)
        measureGrid = false
        showDownloads(grid).use {
            items = listOf(download(31L)) + items
            sharedDownloadId = 31L
            advanceFrames(3)
            pendingDeleteIds = setOf(99L)
            advanceFrames(3)
            measureGrid = true
            advanceFrames(30)

            assertEquals(31, grid.layoutInfo.totalItemsCount)
            assertEquals(31L, grid.layoutInfo.visibleItemsInfo.first().key)
        }
    }

    @Test
    fun undoWhileStoppedPreservesPositionButNewShareScrollsToTop() {
        val grid = LazyGridState(firstVisibleItemIndex = 6)
        items = (1L..30L).map(::download)
        pendingDeleteIds = setOf(31L)
        showDownloads(grid).use { controller ->
            val firstKey = grid.layoutInfo.visibleItemsInfo.first().key
            assertEquals(7L, firstKey)

            controller.pause().stop()
            items = listOf(download(31L)) + items
            pendingDeleteIds = emptySet()
            controller.restart().start().resume().visible()
            advanceFrames(30)
            assertEquals(6, grid.firstVisibleItemIndex)

            controller.pause().stop()
            items = listOf(download(32L)) + items
            sharedDownloadId = 32L
            controller.restart().start().resume().visible()
            advanceFrames(30)
            assertEquals(32L, grid.layoutInfo.visibleItemsInfo.first().key)
        }
    }

    @Test
    fun rapidSharesRenderNewestDownloadAfterResumeWithoutTouch() {
        val grid = LazyGridState()
        showDownloads(grid).use { controller ->
            repeat(50) { index ->
                controller.pause().stop()
                items = listOf(download(index.toLong())) + items
                sharedDownloadId = index.toLong()
                controller.restart().start().resume().visible()
                advanceFrames(index % 5)
                if (index % 5 == 4) {
                    advanceFrames(30)
                    assertEquals(items.size, grid.layoutInfo.totalItemsCount)
                    assertEquals(items.first().id, grid.layoutInfo.visibleItemsInfo.first().key)
                }
            }
        }
    }

    @Test
    fun statusReorderingPreservesIndexAndOffset() {
        for (status in listOf(
            DownloadStatusUiData.FAILED,
            DownloadStatusUiData.COMPLETED,
            DownloadStatusUiData.STOPPED,
            DownloadStatusUiData.QUEUED,
        )) {
            val grid = LazyGridState(firstVisibleItemIndex = 6, firstVisibleItemScrollOffset = 19)
            items = (1L..30L).map(::download)
            showDownloads(grid).use {
                val index = grid.firstVisibleItemIndex
                val offset = grid.firstVisibleItemScrollOffset
                val movingItem = items[index].copy(status = status)
                items = items.filterNot { it.id == movingItem.id } + movingItem
                advanceFrames(30)

                assertEquals("Index changed for $status", index, grid.firstVisibleItemIndex)
                assertEquals(
                    "Offset changed for $status",
                    offset,
                    grid.firstVisibleItemScrollOffset,
                )
            }
        }
    }

    @Test
    fun deletingFirstItemKeepsNextItemVisible() {
        assertRemovingFirstItemKeepsNextItemVisible(archive = false)
    }

    @Test
    fun archivingFirstItemKeepsNextItemVisible() {
        assertRemovingFirstItemKeepsNextItemVisible(archive = true)
    }

    @Test
    fun removingFirstItemAnimatesRemainingItemsIntoPlace() {
        val grid = LazyGridState()
        items = (1L..30L).map(::download)
        showDownloads(grid).use {
            val initialTop = itemTitleTop(2L)
            items = items.drop(1)
            advanceFrames(3)
            val animatingTop = itemTitleTop(2L)
            advanceFrames(60)
            val finalTop = itemTitleTop(2L)

            assertTrue("The next item did not move up", initialTop > finalTop)
            assertTrue("The next item snapped to its final position", animatingTop > finalTop)
            assertTrue("The next item did not start moving", animatingTop < initialTop)
        }
    }

    @Test
    fun removalAboveViewportDoesNotInterruptPlacementAnimation() {
        val grid = LazyGridState(firstVisibleItemIndex = 1)
        items = (1L..30L).map(::download)
        showDownloads(grid).use {
            val initialTop = itemTitleTop(3L)
            items = listOf(download(2L), download(4L), download(3L)) + items.drop(4)
            advanceFrames(3)
            val animatingTop = itemTitleTop(3L)
            advanceFrames(60)
            val finalTop = itemTitleTop(3L)

            assertEquals(2L, grid.layoutInfo.visibleItemsInfo.first().key)
            assertTrue("The item did not move down", finalTop > initialTop)
            assertTrue("The item snapped to its final position", animatingTop < finalTop)
            assertTrue("The item did not start moving", animatingTop > initialTop)
        }
    }

    @Test
    fun removingItemsAboveViewportPreservesVisibleItemAndOffset() {
        val grid = LazyGridState(firstVisibleItemIndex = 6, firstVisibleItemScrollOffset = 19)
        items = (1L..30L).map(::download)
        showDownloads(grid).use {
            val offset = grid.firstVisibleItemScrollOffset
            items = items.filterNot { it.id in setOf(1L, 3L, 5L) }
            advanceFrames(30)

            assertEquals(3, grid.firstVisibleItemIndex)
            assertEquals(7L, grid.layoutInfo.visibleItemsInfo.first().key)
            assertEquals(offset, grid.firstVisibleItemScrollOffset)
        }
    }

    @Test
    fun removingFirstItemBeforeCollapseKeepsNextItemVisible() {
        val grid = LazyGridState()
        items = (1L..30L).map(::download)
        showDownloads(grid).use {
            items = items.drop(1)
            advanceFrames(30)

            assertEquals(29, grid.layoutInfo.totalItemsCount)
            assertEquals(0, grid.firstVisibleItemIndex)
            assertEquals(2L, grid.layoutInfo.visibleItemsInfo.first().key)
        }
    }

    @Test
    fun insertingExistingDownloadDoesNotScrollToTop() {
        val grid = LazyGridState(firstVisibleItemIndex = 6, firstVisibleItemScrollOffset = 19)
        items = (1L..30L).map(::download)
        showDownloads(grid).use {
            val offset = grid.firstVisibleItemScrollOffset
            items = listOf(download(31L)) + items
            advanceFrames(30)

            assertEquals(6, grid.firstVisibleItemIndex)
            assertEquals(offset, grid.firstVisibleItemScrollOffset)
        }
    }

    @Test
    fun sharedDownloadWaitsForItsItemThenScrollsOnlyOnce() {
        val grid = LazyGridState(firstVisibleItemIndex = 6)
        items = (1L..30L).map(::download)
        showDownloads(grid).use {
            sharedDownloadId = 31L
            advanceFrames(3)
            assertEquals(6, grid.firstVisibleItemIndex)

            items = listOf(download(31L)) + items
            advanceFrames(30)
            assertEquals(0, grid.firstVisibleItemIndex)
            assertEquals(null, sharedDownloadId)

            grid.requestScrollToItem(6, 19)
            advanceFrames(3)
            items = items.drop(1) + items.first().copy(status = DownloadStatusUiData.FAILED)
            advanceFrames(30)
            assertEquals(6, grid.firstVisibleItemIndex)
            assertEquals(19, grid.firstVisibleItemScrollOffset)
        }
    }

    @After
    fun tearDown() {
        advanceFrames(2)
    }

    private fun assertFreshDownloadsDraw(
        loadingFrames: Int = 2,
        missUpdate: Boolean = false,
        parentNeedsLayout: Boolean = false,
    ) {
        val grid = LazyGridState()
        val source = MutableStateFlow<DownloadsUiState>(DownloadsUiState.Loading)
        lateinit var host: View
        Robolectric.buildActivity(ComponentActivity::class.java).create().use { controller ->
            controller.get().setContent {
                RefineryTheme {
                    CompositionLocalProvider(
                        LocalDimens provides Dimens(),
                        LocalIoDispatcher provides Dispatchers.IO,
                    ) {
                        host = LocalView.current
                        val collected = source.collectAsStateWithLifecycle()
                        val state = if (missUpdate) {
                            Snapshot.withoutReadObservation { collected.value }
                        } else {
                            collected.value
                        }
                        DownloadsScreenContent(
                            initialDrawModifier = Modifier.ensureInitialDraw(
                                source = source,
                                recomposeScope = currentRecomposeScope,
                                loading = state is DownloadsUiState.Loading,
                            ),
                            uiState = state,
                            inputSearchQuery = "",
                            isArchived = false,
                            saveDownloadsState = SaveDownloadsState(),
                            onUpdateSearchQuery = {},
                            onNavigateBack = {},
                            onNavigateToDownload = {},
                            onNavigateToArchived = {},
                            onNavigateToSettings = {},
                            onInstallAvailableUpdate = {},
                            onStopDownload = {},
                            onRetryDownload = {},
                            onMarkDownloadsPendingDelete = { _, _ -> },
                            onRequestDeletePendingDownloadsImmediate = {},
                            onUpdateDownloadsArchived = { _, _ -> },
                            onToggleDownloadsSeen = {},
                            onRetryFailedDownloads = {},
                            onSaveSelectedDownloads = { _, _ -> null },
                            onStopAllDownloads = {},
                            onToggleGridLayout = {},
                            lazyGridState = grid,
                        )
                    }
                }
            }
            controller.start().resume().visible()
            advanceFrames(loadingFrames)
            var readyToDraw = false
            controller.get().window.decorView.viewTreeObserver.addOnPreDrawListener {
                if (grid.layoutInfo.totalItemsCount == 10) {
                    readyToDraw = true
                }
                true
            }
            if (parentNeedsLayout) {
                (host.parent as View).forceLayout()
            }
            source.value = DownloadsUiState.Data(
                DownloadsUiData(
                    downloads = (1L..10L).map(::download),
                    searchQuery = "",
                    availableUpdate = null,
                    pendingDeleteIds = emptySet(),
                    retryFailedDownloadIds = emptySet(),
                    hasActiveDownloads = false,
                    gridLayoutEnabled = false,
                    leftSwipeAction = DownloadSwipeActionUiData.NONE,
                    rightSwipeAction = DownloadSwipeActionUiData.NONE,
                    keepScreenAwakeEnabled = false,
                ),
            )
            advanceFrames(30)
            assertEquals(10, grid.layoutInfo.totalItemsCount)
            assertEquals(1L, grid.layoutInfo.visibleItemsInfo.first().key)
            assertTrue("The window never reached pre-draw with the loaded grid", readyToDraw)
        }
    }

    private fun showDownloads(grid: LazyGridState) =
        Robolectric.buildActivity(ComponentActivity::class.java).apply {
            setup()
            get().setContent {
                RefineryTheme {
                    CompositionLocalProvider(
                        LocalDimens provides Dimens(),
                        LocalIoDispatcher provides Dispatchers.IO,
                    ) {
                        composeRoot = LocalView.current as ViewRootForTest
                        Layout(
                            content = {
                                DownloadsContent(
                                    items = items,
                                    sharedDownloadId = sharedDownloadId,
                                    onSharedDownloadShown = { sharedDownloadId = null },
                                    selectedIds = emptySet(),
                                    dismissingIds = dismissingIds,
                                    archivingIds = archivingIds,
                                    pendingDeleteIds = pendingDeleteIds,
                                    archived = false,
                                    leftSwipeAction = DownloadSwipeActionUiData.NONE,
                                    rightSwipeAction = DownloadSwipeActionUiData.NONE,
                                    topContentPadding = 0.dp,
                                    searchQuery = "",
                                    gridLayoutEnabled = false,
                                    lazyGridState = grid,
                                    onItemClick = {},
                                    onPauseResume = {},
                                    onSelectionChange = {},
                                    onBulkDismissAnimationFinished = {},
                                    onBulkArchiveAnimationFinished = {},
                                    onToggleSeen = {},
                                    onMarkPendingDelete = {},
                                )
                            },
                        ) { children, constraints ->
                            val child = if (measureGrid) {
                                children.single().measure(constraints)
                            } else {
                                null
                            }
                            layout(constraints.maxWidth, constraints.maxHeight) {
                                child?.place(0, 0)
                            }
                        }
                    }
                }
            }
            advanceFrames(18)
        }

    private fun assertRemovingFirstItemKeepsNextItemVisible(archive: Boolean) {
        val grid = LazyGridState()
        items = (1L..30L).map(::download)
        showDownloads(grid).use {
            if (archive) {
                archivingIds = setOf(1L)
            } else {
                dismissingIds = setOf(1L)
            }
            advanceFrames(60)

            grid.requestScrollToItem(1)
            advanceFrames(3)

            assertEquals(1, grid.firstVisibleItemIndex)
            assertEquals(2L, grid.layoutInfo.visibleItemsInfo.first().key)

            items = items.drop(1)
            advanceFrames(30)

            assertEquals(0, grid.firstVisibleItemIndex)
            assertEquals(2L, grid.layoutInfo.visibleItemsInfo.first().key)
        }
    }

    private fun advanceFrames(count: Int) {
        val main = shadowOf(Looper.getMainLooper())
        repeat(count) {
            ShadowSystemClock.advanceBy(Duration.ofMillis(17))
            main.idle()
            composeRoot?.takeIf { it.view.isAttachedToWindow }?.measureAndLayoutForTest()
        }
    }

    private fun itemTitleTop(id: Long): Float = requireNotNull(composeRoot)
        .semanticsOwner
        .getAllSemanticsNodes(mergingEnabled = false)
        .first { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Video $id" } == true
        }
        .boundsInRoot
        .top

    private fun download(id: Long) = DownloadItemUiData(
        id = id,
        title = "Video $id",
        thumbnailFilePath = null,
        status = DownloadStatusUiData.QUEUED,
        seen = false,
        progressFraction = null,
        etaSeconds = null,
        bytesDownloaded = 0L,
        completedAtMillis = null,
    )
}
