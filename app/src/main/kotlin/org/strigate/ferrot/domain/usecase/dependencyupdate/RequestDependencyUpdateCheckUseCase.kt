package org.strigate.ferrot.domain.usecase.dependencyupdate

import org.strigate.ferrot.domain.work.BackgroundWorkScheduler
import javax.inject.Inject

class RequestDependencyUpdateCheckUseCase @Inject constructor(
    private val backgroundWorkScheduler: BackgroundWorkScheduler,
) {
    operator fun invoke() {
        backgroundWorkScheduler.requestDependencyUpdateCheck()
    }
}
