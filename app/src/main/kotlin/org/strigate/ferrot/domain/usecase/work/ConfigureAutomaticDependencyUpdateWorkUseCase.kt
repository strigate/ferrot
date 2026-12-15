package org.strigate.ferrot.domain.usecase.work

import org.strigate.ferrot.domain.work.BackgroundWorkScheduler
import javax.inject.Inject

class ConfigureAutomaticDependencyUpdateWorkUseCase @Inject constructor(
    private val backgroundWorkScheduler: BackgroundWorkScheduler,
) {
    operator fun invoke(automaticDependencyUpdatesEnabled: Boolean) {
        backgroundWorkScheduler.configureAutomaticDependencyUpdates(
            enabled = automaticDependencyUpdatesEnabled,
        )
    }
}
