package org.strigate.ferrot.work

import android.content.Context
import android.util.Log
import androidx.work.WorkerParameters
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.strigate.ferrot.R
import org.strigate.ferrot.app.Constants.LOG_TAG
import org.strigate.ferrot.app.ForegroundCoroutineWorker
import org.strigate.ferrot.app.YoutubeDlRuntimeInitializer
import org.strigate.ferrot.domain.usecase.StateUseCase
import org.strigate.ferrot.extensions.toast
import org.strigate.ferrot.util.isAppInForeground

class UpdateDependenciesWorker(
    private val appContext: Context,
    workerParameters: WorkerParameters,
    private val ioDispatcher: CoroutineDispatcher,
    private val stateUseCase: StateUseCase,
    private val youtubeDlRuntimeInitializer: YoutubeDlRuntimeInitializer,
) : ForegroundCoroutineWorker(appContext, workerParameters) {
    override suspend fun doWork(): Result {
        return try {
            enableForeground(
                notificationText = appContext.getString(R.string.notification_text_updating_dependencies),
            )
            youtubeDlRuntimeInitializer.initializeIfNeeded()
            Log.d(LOG_TAG, "$TAG Starting YoutubeDL update")
            val updateStatus = withContext(ioDispatcher) {
                YoutubeDL.getInstance().updateYoutubeDL(
                    updateChannel = YoutubeDL.UpdateChannel.STABLE,
                    appContext = appContext,
                )
            }
            Log.d(LOG_TAG, "$TAG Finished YoutubeDL update: status=$updateStatus")

            if (isAppInForeground()) {
                when (updateStatus) {
                    YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> {
                        appContext.toast(appContext.getString(R.string.toast_no_dependency_updates_available))
                    }

                    YoutubeDL.UpdateStatus.DONE -> {
                        appContext.toast(appContext.getString(R.string.toast_dependencies_updated))
                    }

                    else -> {
                        appContext.toast("$updateStatus")
                    }
                }
            }
            markCheckSuccess()
        } catch (exception: CancellationException) {
            throw exception
        } catch (throwable: Throwable) {
            Log.w(LOG_TAG, "$TAG Failed to update YoutubeDL", throwable)
            markCheckFailure()
        }
    }

    private suspend fun markCheckSuccess(): Result {
        return saveLastCheckAndReturn(Result.success())
    }

    private suspend fun markCheckFailure(): Result {
        return saveLastCheckAndReturn(Result.failure())
    }

    private suspend fun saveLastCheckAndReturn(result: Result): Result {
        runCatching {
            stateUseCase.saveLastDependencyUpdateCheckMillisUseCase(System.currentTimeMillis())
        }.onFailure {
            if (it is CancellationException) throw it
            Log.w(LOG_TAG, "$TAG Failed to save last check timestamp", it)
        }
        return result
    }

    companion object {
        private const val TAG = "UpdateDependencies:"
    }
}
