package org.strigate.ferrot.domain.usecase.dependencyupdate

import org.strigate.ferrot.domain.work.BackgroundWorkScheduler
import javax.inject.Inject

class RequestInitialDependencyUpdateCheckUseCase @Inject constructor(
    private val backgroundWorkScheduler: BackgroundWorkScheduler,
) {
    suspend operator fun invoke() {
        backgroundWorkScheduler.requestInitialDependencyUpdateCheck()
    }
}
