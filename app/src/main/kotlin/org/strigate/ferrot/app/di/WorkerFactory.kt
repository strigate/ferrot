package org.strigate.ferrot.app.di

import android.content.Context
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import kotlinx.coroutines.CoroutineDispatcher
import org.strigate.ferrot.analytics.AnalyticsLogger
import org.strigate.ferrot.app.NotificationService
import org.strigate.ferrot.app.YoutubeDlRuntimeInitializer
import org.strigate.ferrot.app.di.module.IoDispatcher
import org.strigate.ferrot.app.provider.DownloadPathProvider
import org.strigate.ferrot.app.provider.UpdatePathProvider
import org.strigate.ferrot.domain.files.CookieFileStore
import org.strigate.ferrot.domain.usecase.AvailableUpdateUseCase
import org.strigate.ferrot.domain.usecase.CookieSetUseCase
import org.strigate.ferrot.domain.usecase.DownloadAudioUseCase
import org.strigate.ferrot.domain.usecase.DownloadMetadataUseCase
import org.strigate.ferrot.domain.usecase.DownloadProgressUseCase
import org.strigate.ferrot.domain.usecase.DownloadUseCase
import org.strigate.ferrot.domain.usecase.DownloadVideoUseCase
import org.strigate.ferrot.domain.usecase.SettingsUseCase
import org.strigate.ferrot.domain.usecase.StateUseCase
import org.strigate.ferrot.domain.usecase.YoutubeDlAndroidUseCase
import org.strigate.ferrot.domain.usecase.combined.DeleteDownloadAndRelatedCombinedUseCase
import org.strigate.ferrot.domain.usecase.combined.GetResumableDownloadsCombinedUseCase
import org.strigate.ferrot.domain.usecase.combined.RefreshDownloadMetadataCombinedUseCase
import org.strigate.ferrot.domain.usecase.combined.StartDownloadCombinedUseCase
import org.strigate.ferrot.domain.usecase.download.GetCompletedMediaFilePathsUseCase
import org.strigate.ferrot.domain.usecase.download.StopDownloadUseCase
import org.strigate.ferrot.domain.work.BackgroundWorkScheduler
import org.strigate.ferrot.work.DeleteAllDuplicateDownloadsWorker
import org.strigate.ferrot.work.DeleteAllOrphanDownloadFilesWorker
import org.strigate.ferrot.work.DeleteDownloadsWorker
import org.strigate.ferrot.work.DeletePendingDownloadDelayedWorker
import org.strigate.ferrot.work.DeletePendingDownloadsDelayedWorker
import org.strigate.ferrot.work.DeletePendingDownloadsImmediateWorker
import org.strigate.ferrot.work.DownloadAvailableUpdateWorker
import org.strigate.ferrot.work.DownloadWorker
import org.strigate.ferrot.work.RefreshDownloadMetadataWorker
import org.strigate.ferrot.work.RequeueResumableDownloadsWorker
import org.strigate.ferrot.work.SaveDownloadsWorker
import org.strigate.ferrot.work.UpdateDependenciesWorker
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WorkerFactory @Inject constructor(
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val hiltWorkerFactory: HiltWorkerFactory,
    private val analyticsLogger: AnalyticsLogger,
    private val notificationService: NotificationService,
    private val youtubeDlRuntimeInitializer: YoutubeDlRuntimeInitializer,
    private val downloadPathProvider: DownloadPathProvider,
    private val updatePathProvider: UpdatePathProvider,
    private val cookieFileStore: CookieFileStore,
    private val settingsUseCase: SettingsUseCase,
    private val stateUseCase: StateUseCase,
    private val cookieSetUseCase: CookieSetUseCase,
    private val youtubeDlAndroidUseCase: YoutubeDlAndroidUseCase,
    private val availableUpdateUseCase: AvailableUpdateUseCase,
    private val downloadUseCase: DownloadUseCase,
    private val downloadVideoUseCase: DownloadVideoUseCase,
    private val downloadAudioUseCase: DownloadAudioUseCase,
    private val downloadMetadataUseCase: DownloadMetadataUseCase,
    private val downloadProgressUseCase: DownloadProgressUseCase,
    private val getResumableDownloadsCombinedUseCase: GetResumableDownloadsCombinedUseCase,
    private val startDownloadCombinedUseCase: StartDownloadCombinedUseCase,
    private val getCompletedMediaFilePathsUseCase: GetCompletedMediaFilePathsUseCase,
    private val stopDownloadUseCase: StopDownloadUseCase,
    private val deleteDownloadAndRelatedCombinedUseCase: DeleteDownloadAndRelatedCombinedUseCase,
    private val refreshDownloadMetadataCombinedUseCase: RefreshDownloadMetadataCombinedUseCase,
    private val backgroundWorkScheduler: BackgroundWorkScheduler,
) : WorkerFactory() {
    override fun createWorker(
        appContext: Context,
        workerClassName: String,
        workerParameters: WorkerParameters,
    ): ListenableWorker? {
        return when (workerClassName) {
            DownloadAvailableUpdateWorker::class.java.name -> {
                DownloadAvailableUpdateWorker(
                    appContext = appContext,
                    workerParameters = workerParameters,
                    ioDispatcher = ioDispatcher,
                    notificationService = notificationService,
                    stateUseCase = stateUseCase,
                    updatePathProvider = updatePathProvider,
                    availableUpdateUseCase = availableUpdateUseCase,
                )
            }

            UpdateDependenciesWorker::class.java.name -> {
                UpdateDependenciesWorker(
                    appContext = appContext,
                    workerParameters = workerParameters,
                    ioDispatcher = ioDispatcher,
                    stateUseCase = stateUseCase,
                    youtubeDlRuntimeInitializer = youtubeDlRuntimeInitializer,
                )
            }

            DownloadWorker::class.java.name -> {
                DownloadWorker(
                    appContext = appContext,
                    workerParameters = workerParameters,
                    ioDispatcher = ioDispatcher,
                    analyticsLogger = analyticsLogger,
                    notificationService = notificationService,
                    settingsUseCase = settingsUseCase,
                    cookieSetUseCase = cookieSetUseCase,
                    cookieFileStore = cookieFileStore,
                    downloadPathProvider = downloadPathProvider,
                    youtubeDlAndroidUseCase = youtubeDlAndroidUseCase,
                    downloadUseCase = downloadUseCase,
                    downloadVideoUseCase = downloadVideoUseCase,
                    downloadAudioUseCase = downloadAudioUseCase,
                    downloadMetadataUseCase = downloadMetadataUseCase,
                    downloadProgressUseCase = downloadProgressUseCase,
                    deleteDownloadAndRelatedCombinedUseCase = deleteDownloadAndRelatedCombinedUseCase,
                    backgroundWorkScheduler = backgroundWorkScheduler,
                )
            }

            RequeueResumableDownloadsWorker::class.java.name -> {
                RequeueResumableDownloadsWorker(
                    appContext = appContext,
                    workerParameters = workerParameters,
                    ioDispatcher = ioDispatcher,
                    getResumableDownloadsCombinedUseCase = getResumableDownloadsCombinedUseCase,
                    startDownloadCombinedUseCase = startDownloadCombinedUseCase,
                )
            }

            RefreshDownloadMetadataWorker::class.java.name -> {
                RefreshDownloadMetadataWorker(
                    appContext = appContext,
                    workerParameters = workerParameters,
                    refreshDownloadMetadataCombinedUseCase = refreshDownloadMetadataCombinedUseCase,
                )
            }

            SaveDownloadsWorker::class.java.name -> {
                SaveDownloadsWorker(
                    appContext = appContext,
                    workerParameters = workerParameters,
                    ioDispatcher = ioDispatcher,
                    notificationService = notificationService,
                    getCompletedMediaFilePathsUseCase = getCompletedMediaFilePathsUseCase,
                )
            }

            DeleteDownloadsWorker::class.java.name -> {
                DeleteDownloadsWorker(
                    appContext = appContext,
                    workerParameters = workerParameters,
                    ioDispatcher = ioDispatcher,
                    deleteDownloadAndRelatedCombinedUseCase = deleteDownloadAndRelatedCombinedUseCase,
                    stopDownloadUseCase = stopDownloadUseCase,
                )
            }

            DeletePendingDownloadsImmediateWorker::class.java.name -> {
                DeletePendingDownloadsImmediateWorker(
                    appContext = appContext,
                    workerParameters = workerParameters,
                    ioDispatcher = ioDispatcher,
                    downloadUseCase = downloadUseCase,
                    deleteDownloadAndRelatedCombinedUseCase = deleteDownloadAndRelatedCombinedUseCase,
                    stopDownloadUseCase = stopDownloadUseCase,
                )
            }

            DeletePendingDownloadsDelayedWorker::class.java.name -> {
                DeletePendingDownloadsDelayedWorker(
                    appContext = appContext,
                    workerParameters = workerParameters,
                    ioDispatcher = ioDispatcher,
                    downloadUseCase = downloadUseCase,
                    deleteDownloadAndRelatedCombinedUseCase = deleteDownloadAndRelatedCombinedUseCase,
                    stopDownloadUseCase = stopDownloadUseCase,
                )
            }

            DeletePendingDownloadDelayedWorker::class.java.name -> {
                DeletePendingDownloadDelayedWorker(
                    appContext = appContext,
                    workerParameters = workerParameters,
                    ioDispatcher = ioDispatcher,
                    downloadUseCase = downloadUseCase,
                    deleteDownloadAndRelatedCombinedUseCase = deleteDownloadAndRelatedCombinedUseCase,
                    stopDownloadUseCase = stopDownloadUseCase,
                )
            }

            DeleteAllDuplicateDownloadsWorker::class.java.name -> {
                DeleteAllDuplicateDownloadsWorker(
                    appContext = appContext,
                    workerParameters = workerParameters,
                    ioDispatcher = ioDispatcher,
                    downloadUseCase = downloadUseCase,
                    downloadVideoUseCase = downloadVideoUseCase,
                    downloadMetadataUseCase = downloadMetadataUseCase,
                    deleteDownloadAndRelatedCombinedUseCase = deleteDownloadAndRelatedCombinedUseCase,
                )
            }

            DeleteAllOrphanDownloadFilesWorker::class.java.name -> {
                DeleteAllOrphanDownloadFilesWorker(
                    appContext = appContext,
                    workerParameters = workerParameters,
                    ioDispatcher = ioDispatcher,
                    downloadPathProvider = downloadPathProvider,
                    downloadUseCase = downloadUseCase,
                    downloadAudioUseCase = downloadAudioUseCase,
                    downloadVideoUseCase = downloadVideoUseCase,
                    downloadMetadataUseCase = downloadMetadataUseCase,
                )
            }

            else -> hiltWorkerFactory.createWorker(
                appContext = appContext,
                workerClassName = workerClassName,
                workerParameters = workerParameters,
            )
        }
    }
}
