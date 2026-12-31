package org.strigate.ferrot.domain.usecase.download

import org.strigate.ferrot.domain.model.SaveDownloadsMediaType
import org.strigate.ferrot.domain.work.DownloadWorkScheduler
import javax.inject.Inject

class RequestSaveDownloadsUseCase @Inject constructor(
    private val downloadWorkScheduler: DownloadWorkScheduler,
) {
    operator fun invoke(downloadIds: Collection<Long>, mediaType: SaveDownloadsMediaType): String? {
        return downloadWorkScheduler.requestSaveDownloads(downloadIds, mediaType)
    }
}
