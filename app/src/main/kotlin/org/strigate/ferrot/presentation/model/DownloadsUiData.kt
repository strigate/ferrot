package org.strigate.ferrot.presentation.model

data class DownloadsUiData(
    val downloads: List<DownloadItemUiData>,
    val searchQuery: String,
    val availableUpdate: AvailableUpdateUiData?,
    val pendingDeleteIds: Set<Long>,
    val retryFailedDownloadIds: Set<Long>,
    val hasActiveDownloads: Boolean,
    val gridLayoutEnabled: Boolean,
    val leftSwipeAction: DownloadSwipeActionUiData,
    val rightSwipeAction: DownloadSwipeActionUiData,
    val keepScreenAwakeEnabled: Boolean,
)
