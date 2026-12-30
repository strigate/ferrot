package org.strigate.ferrot.domain.usecase.download

import org.strigate.ferrot.domain.work.DownloadWorkScheduler
import javax.inject.Inject

class RequestDeletePendingDownloadsDelayedUseCase @Inject constructor(
    private val downloadWorkScheduler: DownloadWorkScheduler,
) {
    operator fun invoke() {
        downloadWorkScheduler.requestDeletePendingDownloadsDelayed()
    }
}
