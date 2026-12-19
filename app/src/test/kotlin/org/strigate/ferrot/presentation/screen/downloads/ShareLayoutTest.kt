package org.strigate.ferrot.presentation.screen.downloads

import android.app.Application
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowSystemClock
import org.strigate.ferrot.presentation.local.LocalIoDispatcher
import org.strigate.ferrot.presentation.model.DownloadItemUiData
import org.strigate.ferrot.presentation.model.DownloadStatusUiData
import org.strigate.ferrot.presentation.model.DownloadSwipeActionUiData
import org.strigate.ferrot.presentation.theme.Dimens
import org.strigate.ferrot.presentation.theme.LocalDimens
import org.strigate.refinery.theme.RefineryTheme
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ShareLayoutTest {
    private var items by mutableStateOf(emptyList<DownloadItemUiData>())
    private var pendingDeleteIds by mutableStateOf(emptySet<Long>())
    private var measureGrid by mutableStateOf(true)

    @Test
    fun newDownloadSurvivesAnotherUpdateBeforeFirstMeasure() {
        val grid = LazyGridState(firstVisibleItemIndex = 6)
        items = (1L..30L).map(::download)
        measureGrid = false
        showDownloads(grid).use {
            items = listOf(download(31L)) + items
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
            assertEquals(firstKey, grid.layoutInfo.visibleItemsInfo.first().key)

            controller.pause().stop()
            items = listOf(download(32L)) + items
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

    @After
    fun tearDown() {
        // Drain disposal of the window recomposer before Robolectric resets the looper.
        advanceFrames(2)
    }

    private fun showDownloads(grid: LazyGridState) =
        Robolectric.buildActivity(ComponentActivity::class.java).apply {
            // Indeterminate progress bars keep scheduling frames until paused.
            ShadowChoreographer.setPaused(true)
            ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
            setup()
            get().setContent {
                RefineryTheme {
                    CompositionLocalProvider(
                        LocalDimens provides Dimens(),
                        LocalIoDispatcher provides Dispatchers.IO,
                    ) {
                        Layout(
                            content = {
                                DownloadsContent(
                                    items = items,
                                    selectedIds = emptySet(),
                                    dismissingIds = emptySet(),
                                    archivingIds = emptySet(),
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
                            val child =
                                if (measureGrid) children.single().measure(constraints) else null
                            layout(constraints.maxWidth, constraints.maxHeight) {
                                child?.place(0, 0)
                            }
                        }
                    }
                }
            }
            advanceFrames(18)
        }

    private fun advanceFrames(count: Int) {
        val main = shadowOf(Looper.getMainLooper())
        repeat(count) {
            ShadowSystemClock.advanceBy(Duration.ofMillis(17))
            main.idle()
        }
    }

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
