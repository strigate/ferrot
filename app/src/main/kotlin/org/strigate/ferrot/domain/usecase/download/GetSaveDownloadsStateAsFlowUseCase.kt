package org.strigate.ferrot.domain.usecase.download

import kotlinx.coroutines.flow.Flow
import org.strigate.ferrot.domain.model.SaveDownloadsState
import org.strigate.ferrot.domain.work.DownloadWorkScheduler
import javax.inject.Inject

class GetSaveDownloadsStateAsFlowUseCase @Inject constructor(
    private val downloadWorkScheduler: DownloadWorkScheduler,
) {
    operator fun invoke(): Flow<SaveDownloadsState> {
        return downloadWorkScheduler.getSaveDownloadsStateAsFlow()
    }
}
