package org.strigate.ferrot.domain.usecase.download

import org.strigate.ferrot.domain.work.DownloadWorkScheduler
import javax.inject.Inject

class RequestDeletePendingDownloadsImmediateUseCase @Inject constructor(
    private val downloadWorkScheduler: DownloadWorkScheduler,
) {
    operator fun invoke() {
        downloadWorkScheduler.requestDeletePendingDownloadsImmediate()
    }
}
