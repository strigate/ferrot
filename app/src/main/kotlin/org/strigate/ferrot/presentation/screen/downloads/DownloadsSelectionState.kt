package org.strigate.ferrot.presentation.screen.downloads

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue

internal class DownloadsSelectionState(
    selectedIds: Set<Long> = emptySet(),
    dismissingIds: Set<Long> = emptySet(),
    archivingIds: Set<Long> = emptySet(),
) {
    private var currentIds by mutableStateOf(selectedIds)
    var pendingSaveId by mutableStateOf<String?>(null)

    var selectedIds: Set<Long>
        get() = currentIds
        set(value) {
            if (value != currentIds) pendingSaveId = null
            currentIds = value
        }

    var dismissingIds by mutableStateOf(dismissingIds)
        private set
    var archivingIds by mutableStateOf(archivingIds)
        private set

    fun finishSave(successfulWorkId: String?) {
        if (successfulWorkId != null && successfulWorkId == pendingSaveId) {
            selectedIds = emptySet()
        }
    }

    fun prune(availableIds: Set<Long>?) {
        selectedIds = pruneSelectedItemIds(selectedIds, availableIds)
    }

    fun archiveSelected(visibleItemKeys: List<Any>, onArchive: (Set<Long>) -> Unit) {
        val selection = splitSelectedItemIds(selectedIds, visibleItemKeys)
        archivingIds += selection.visible
        if (selection.offscreen.isNotEmpty()) {
            onArchive(selection.offscreen)
        }
        selectedIds = emptySet()
    }

    fun deleteSelected(visibleItemKeys: List<Any>, onDelete: (Set<Long>) -> Unit) {
        val selection = splitSelectedItemIds(selectedIds, visibleItemKeys)
        dismissingIds += selection.visible
        if (selection.offscreen.isNotEmpty()) {
            onDelete(selection.offscreen)
        }
        selectedIds = emptySet()
    }

    fun finishDismiss(itemId: Long) {
        dismissingIds -= itemId
    }

    fun finishArchive(itemId: Long) {
        archivingIds -= itemId
    }

    companion object {
        val Saver = listSaver<DownloadsSelectionState, Any>(
            save = {
                listOf(
                    it.selectedIds.toLongArray(),
                    it.dismissingIds.toLongArray(),
                    it.archivingIds.toLongArray(),
                    it.pendingSaveId.orEmpty(),
                )
            },
            restore = { saved ->
                DownloadsSelectionState(
                    selectedIds = (saved[0] as LongArray).toSet(),
                    dismissingIds = (saved[1] as LongArray).toSet(),
                    archivingIds = (saved[2] as LongArray).toSet(),
                ).apply {
                    pendingSaveId = (saved.getOrNull(3) as? String)?.takeIf { it.isNotEmpty() }
                }
            },
        )
    }
}

internal fun splitSelectedItemIds(
    selectedIds: Set<Long>,
    visibleItemKeys: List<Any>,
): SelectedItemIds {
    if (selectedIds.isEmpty() || visibleItemKeys.isEmpty()) {
        return SelectedItemIds(
            visible = emptySet(),
            offscreen = selectedIds,
        )
    }
    val visibleIds = visibleItemKeys
        .filterIsInstance<Long>()
        .toSet()
    val visibleSelectedIds = selectedIds.intersect(visibleIds)

    return SelectedItemIds(
        visible = visibleSelectedIds,
        offscreen = selectedIds - visibleSelectedIds,
    )
}

internal fun areAllItemsSelected(
    selectedIds: Set<Long>,
    availableIds: Set<Long>,
): Boolean {
    return availableIds.isNotEmpty() && availableIds.all(selectedIds::contains)
}

internal fun pruneSelectedItemIds(
    selectedIds: Set<Long>,
    availableIds: Set<Long>?,
): Set<Long> {
    return availableIds?.let(selectedIds::intersect) ?: selectedIds
}

internal data class SelectedItemIds(
    val visible: Set<Long>,
    val offscreen: Set<Long>,
)
