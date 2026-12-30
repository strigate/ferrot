package org.strigate.ferrot.domain.work

interface BackgroundWorkScheduler {
    fun configureAutomaticAppUpdates(enabled: Boolean)
    fun requestAppUpdateCheck()
    fun configureAutomaticDependencyUpdates(enabled: Boolean)
    fun requestDependencyUpdateCheck()
    suspend fun requestInitialDependencyUpdateCheck()
    fun configureAutomaticDuplicateDownloadDeletion(enabled: Boolean)
    fun enqueueDuplicateDownloadDeletion()
    fun enqueuePeriodicOrphanDownloadFilesCleanup()
    fun enqueueDebouncedOrphanDownloadFilesCleanup()
}
