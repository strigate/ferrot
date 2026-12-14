package org.strigate.ferrot.domain.usecase.work

import org.strigate.ferrot.domain.work.BackgroundWorkScheduler
import javax.inject.Inject

class ConfigureAutomaticDuplicateDownloadDeletionWorkUseCase @Inject constructor(
    private val backgroundWorkScheduler: BackgroundWorkScheduler,
) {
    operator fun invoke(automaticDuplicateDownloadDeletionEnabled: Boolean) {
        backgroundWorkScheduler.configureAutomaticDuplicateDownloadDeletion(
            enabled = automaticDuplicateDownloadDeletionEnabled,
        )
    }
}
