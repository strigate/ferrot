package org.strigate.ferrot.presentation.model

data class DownloadUiData(
    val downloadIds: List<Long>,
    val id: Long?,
    val keepScreenAwakeEnabled: Boolean,
)
