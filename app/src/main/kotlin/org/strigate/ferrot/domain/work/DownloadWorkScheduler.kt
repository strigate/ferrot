package org.strigate.ferrot.domain.work

interface DownloadWorkScheduler {
    fun enqueueOneTimeReplace(downloadId: Long, wifiOnlyDownloadsEnabled: Boolean)
    fun cancelUnique(downloadId: Long)
}
