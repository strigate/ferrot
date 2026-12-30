package org.strigate.ferrot.domain.usecase.download

import org.strigate.ferrot.domain.work.DownloadWorkScheduler
import javax.inject.Inject

class RequestDeleteDownloadsUseCase @Inject constructor(
    private val downloadWorkScheduler: DownloadWorkScheduler,
) {
    operator fun invoke(downloadIds: Collection<Long>) {
        if (downloadIds.isEmpty()) {
            return
        }
        downloadWorkScheduler.requestDeleteDownloads(downloadIds)
    }
}
