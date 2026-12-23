package org.strigate.ferrot.presentation.screen.downloads

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember

@Composable
internal fun DownloadsScrollEffect(
    lazyGridState: LazyGridState,
    itemIds: List<Long>,
    sharedDownloadId: Long?,
    onSharedDownloadShown: (Long) -> Unit,
) {
    val previousItems = remember(lazyGridState) { PreviousDownloadItems() }

    SideEffect {
        if (previousItems.ids != null && previousItems.ids != itemIds) {
            // Keep the viewport at its position instead of following a reordered item's key.
            lazyGridState.requestScrollToItem(
                index = lazyGridState.firstVisibleItemIndex,
                scrollOffset = lazyGridState.firstVisibleItemScrollOffset,
            )
        }
        previousItems.ids = itemIds
    }
    LaunchedEffect(lazyGridState, sharedDownloadId, itemIds) {
        if (sharedDownloadId != null && sharedDownloadId in itemIds) {
            lazyGridState.scrollToItem(0)
            onSharedDownloadShown(sharedDownloadId)
        }
    }
}

private class PreviousDownloadItems {
    var ids: List<Long>? = null
}
