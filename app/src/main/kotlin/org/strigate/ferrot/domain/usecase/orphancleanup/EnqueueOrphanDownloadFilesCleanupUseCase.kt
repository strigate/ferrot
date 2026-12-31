package org.strigate.ferrot.domain.usecase.orphancleanup

import org.strigate.ferrot.domain.work.BackgroundWorkScheduler
import javax.inject.Inject

class EnqueueOrphanDownloadFilesCleanupUseCase @Inject constructor(
    private val backgroundWorkScheduler: BackgroundWorkScheduler,
) {
    operator fun invoke() {
        backgroundWorkScheduler.enqueuePeriodicOrphanDownloadFilesCleanup()
    }
}
