package org.strigate.ferrot.domain.usecase.availableupdate

import org.strigate.ferrot.domain.work.BackgroundWorkScheduler
import javax.inject.Inject

class RequestAppUpdateCheckUseCase @Inject constructor(
    private val backgroundWorkScheduler: BackgroundWorkScheduler,
) {
    operator fun invoke() {
        backgroundWorkScheduler.requestAppUpdateCheck()
    }
}
