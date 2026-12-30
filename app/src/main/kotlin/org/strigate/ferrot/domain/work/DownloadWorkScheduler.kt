package org.strigate.ferrot.domain.work

import kotlinx.coroutines.flow.Flow
import org.strigate.ferrot.domain.model.SaveDownloadsMediaType
import org.strigate.ferrot.domain.model.SaveDownloadsState

interface DownloadWorkScheduler {
    fun enqueueOneTimeReplace(downloadId: Long, wifiOnlyDownloadsEnabled: Boolean)
    fun cancelUnique(downloadId: Long)

    fun requestSaveDownloads(
        downloadIds: Collection<Long>,
        mediaType: SaveDownloadsMediaType,
    ): String?

    fun getSaveDownloadsStateAsFlow(): Flow<SaveDownloadsState>

    fun requestRefreshDownloadMetadata(downloadId: Long)

    fun requestDeleteDownloads(downloadIds: Collection<Long>)
    fun requestDeletePendingDownloadDelayed(downloadId: Long)
    fun requestDeletePendingDownloadsDelayed()
    fun requestDeletePendingDownloadsImmediate()
}
