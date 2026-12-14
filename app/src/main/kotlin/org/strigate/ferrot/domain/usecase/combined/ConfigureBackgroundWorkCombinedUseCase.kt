package org.strigate.ferrot.domain.usecase.combined

import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import org.strigate.ferrot.app.integration.CookieFileStore
import org.strigate.ferrot.domain.usecase.SettingsUseCase
import org.strigate.ferrot.domain.usecase.cookieset.DeleteCookieSetsWithMissingFilesUseCase
import org.strigate.ferrot.domain.usecase.orphancleanup.EnqueueOrphanDownloadFilesCleanupUseCase
import org.strigate.ferrot.domain.usecase.work.ConfigureAutomaticAppUpdateWorkUseCase
import org.strigate.ferrot.domain.usecase.work.ConfigureAutomaticDependencyUpdateWorkUseCase
import org.strigate.ferrot.domain.usecase.work.ConfigureAutomaticDuplicateDownloadDeletionWorkUseCase
import javax.inject.Inject

class ConfigureBackgroundWorkCombinedUseCase @Inject constructor(
    private val cookieFileStore: CookieFileStore,
    private val settingsUseCase: SettingsUseCase,
    private val configureAutomaticAppUpdateWorkUseCase: ConfigureAutomaticAppUpdateWorkUseCase,
    private val configureAutomaticDependencyUpdateWorkUseCase: ConfigureAutomaticDependencyUpdateWorkUseCase,
    private val configureAutomaticDuplicateDownloadDeletionWorkUseCase: ConfigureAutomaticDuplicateDownloadDeletionWorkUseCase,
    private val deleteCookieSetsWithMissingFilesUseCase: DeleteCookieSetsWithMissingFilesUseCase,
    private val enqueueOrphanDownloadFilesCleanupUseCase: EnqueueOrphanDownloadFilesCleanupUseCase,
) {
    suspend operator fun invoke() {
        val settings = combine(
            flow = settingsUseCase.getAutomaticAppUpdatesEnabledSettingAsFlowUseCase(),
            flow2 = settingsUseCase.getAutomaticDependencyUpdatesEnabledSettingAsFlowUseCase(),
            flow3 = settingsUseCase.getAutomaticDuplicateDownloadDeletionEnabledSettingAsFlowUseCase(),
        ) { automaticAppUpdatesEnabled, automaticDependencyUpdatesEnabled, automaticDuplicateDownloadDeletionEnabled ->
            BackgroundWorkSettings(
                automaticAppUpdatesEnabled = automaticAppUpdatesEnabled,
                automaticDependencyUpdatesEnabled = automaticDependencyUpdatesEnabled,
                automaticDuplicateDownloadDeletionEnabled = automaticDuplicateDownloadDeletionEnabled,
            )
        }.first()

        configureAutomaticAppUpdateWorkUseCase(
            automaticAppUpdatesEnabled = settings.automaticAppUpdatesEnabled,
        )
        configureAutomaticDependencyUpdateWorkUseCase(
            automaticDependencyUpdatesEnabled = settings.automaticDependencyUpdatesEnabled,
        )
        configureAutomaticDuplicateDownloadDeletionWorkUseCase(
            automaticDuplicateDownloadDeletionEnabled = settings.automaticDuplicateDownloadDeletionEnabled,
        )
        cookieFileStore.deleteStaleTempCookies()
        deleteCookieSetsWithMissingFilesUseCase()
        enqueueOrphanDownloadFilesCleanupUseCase()
    }

    private data class BackgroundWorkSettings(
        val automaticAppUpdatesEnabled: Boolean,
        val automaticDependencyUpdatesEnabled: Boolean,
        val automaticDuplicateDownloadDeletionEnabled: Boolean,
    )
}
