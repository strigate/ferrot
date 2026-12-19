package org.strigate.ferrot.presentation.screen.downloads

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState

@Composable
internal fun DownloadsScrollEffect(
    lazyGridState: LazyGridState,
    itemIds: List<Long>,
    pendingDeleteIds: Set<Long>,
    searchQuery: String,
) {
    var previousItemIds by remember { mutableStateOf<List<Long>?>(null) }
    var previousPendingDeleteIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val resumed = lifecycleState == Lifecycle.State.RESUMED

    LaunchedEffect(lazyGridState, itemIds, pendingDeleteIds, searchQuery, resumed) {
        if (!resumed) {
            return@LaunchedEffect
        }
        val previousIds = previousItemIds
        val inserted = previousIds != null && hasNewVisibleItem(
            previousItemIds = previousIds,
            currentItemIds = itemIds,
            previousPendingDeleteIds = previousPendingDeleteIds,
            searchQuery = searchQuery,
        )
        if (inserted) {
            lazyGridState.positionGrid(0, 0)
        } else if (itemIds.isNotEmpty()) {
            lazyGridState.recoverStaleLayout(itemIds.size, previousIds == itemIds)
        }
        previousItemIds = itemIds
        previousPendingDeleteIds = pendingDeleteIds
    }
}

private suspend fun LazyGridState.recoverStaleLayout(itemCount: Int, itemsUnchanged: Boolean) {
    val layout = layoutInfo
    val staleCount = itemsUnchanged && layout.totalItemsCount != itemCount
    if (layout.visibleItemsInfo.isEmpty() || staleCount) {
        positionGrid(
            index = firstVisibleItemIndex.coerceAtMost(itemCount - 1),
            offset = firstVisibleItemScrollOffset,
        )
    }
}

private suspend fun LazyGridState.positionGrid(index: Int, offset: Int) {
    if (layoutInfo.viewportSize.height == 0) {
        requestScrollToItem(index, offset)
    } else {
        scrollToItem(index, offset)
    }
}

internal fun hasNewVisibleItem(
    previousItemIds: List<Long>,
    currentItemIds: List<Long>,
    previousPendingDeleteIds: Set<Long>,
    searchQuery: String,
): Boolean {
    if (searchQuery.isNotBlank() || currentItemIds.isEmpty() || previousItemIds == currentItemIds) {
        return false
    }
    val previousIdsSet = previousItemIds.toSet()
    return currentItemIds.any { it !in previousIdsSet && it !in previousPendingDeleteIds }
}
