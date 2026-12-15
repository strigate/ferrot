package org.strigate.ferrot

import android.app.Application
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.strigate.ferrot.analytics.AnalyticsLogger
import org.strigate.ferrot.app.Constants.LOG_TAG
import org.strigate.ferrot.app.FirstRunState
import org.strigate.ferrot.app.NotificationService
import org.strigate.ferrot.app.di.WorkerFactory
import org.strigate.ferrot.app.di.module.IoDispatcher
import org.strigate.ferrot.app.receiver.AirplaneModeReceiver
import org.strigate.ferrot.domain.usecase.combined.ConfigureBackgroundWorkCombinedUseCase
import org.strigate.ferrot.domain.usecase.dependencyupdate.RequestInitialDependencyUpdateCheckUseCase
import javax.inject.Inject

@HiltAndroidApp
class Ferrot : Application(), Configuration.Provider {
    @Inject
    @IoDispatcher
    lateinit var ioDispatcher: CoroutineDispatcher

    private val applicationScope by lazy { CoroutineScope(SupervisorJob() + ioDispatcher) }

    @Inject
    lateinit var workerFactory: WorkerFactory

    @Inject
    lateinit var analyticsLogger: AnalyticsLogger

    @Inject
    lateinit var notificationService: NotificationService

    @Inject
    lateinit var configureBackgroundWorkCombinedUseCase: ConfigureBackgroundWorkCombinedUseCase

    @Inject
    lateinit var firstRunState: FirstRunState

    @Inject
    lateinit var requestInitialDependencyUpdateCheckUseCase: RequestInitialDependencyUpdateCheckUseCase

    override val workManagerConfiguration: Configuration
        get() {
            return Configuration.Builder()
                .setMinimumLoggingLevel(Log.INFO)
                .setWorkerFactory(workerFactory)
                .build()
        }

    override fun onCreate() {
        super.onCreate()
        notificationService.initializeNotificationChannels()
        registerReceivers()
        analyticsLogger.setConsent(!BuildConfig.DEBUG)

        applicationScope.launch {
            runCatching {
                if (firstRunState.isFirstRun()) {
                    requestInitialDependencyUpdateCheckUseCase()
                    firstRunState.markInitialized()
                }
            }.onFailure {
                if (it is CancellationException) throw it
                Log.w(LOG_TAG, "Failed to run first-run updates", it)
            }
            runCatching {
                configureWork()
                Log.i(LOG_TAG, "Configured background work")
            }.onFailure {
                if (it is CancellationException) throw it
                Log.w(LOG_TAG, "Failed to configure background work", it)
            }
        }
    }

    private fun registerReceivers() {
        registerReceiver(
            AirplaneModeReceiver(),
            IntentFilter(Intent.ACTION_AIRPLANE_MODE_CHANGED),
        )
    }

    private suspend fun configureWork() {
        configureBackgroundWorkCombinedUseCase()
    }
}
