package org.strigate.ferrot.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.strigate.ferrot.R
import org.strigate.ferrot.app.Constants.Extras.EXTRA_DOWNLOAD_ID
import org.strigate.ferrot.app.Constants.Extras.EXTRA_NOTIFICATION_ACTION
import org.strigate.ferrot.app.Constants.LOG_TAG
import org.strigate.ferrot.app.NotificationService
import org.strigate.ferrot.app.actions.DownloadNotificationActionType
import org.strigate.ferrot.app.actions.DownloadNotificationActionType.DELETE
import org.strigate.ferrot.app.actions.DownloadNotificationActionType.MARK_SEEN
import org.strigate.ferrot.app.actions.DownloadNotificationActionType.RETRY
import org.strigate.ferrot.app.actions.DownloadNotificationActionType.SHARE
import org.strigate.ferrot.app.actions.DownloadNotificationActionType.STOP
import org.strigate.ferrot.app.actions.DownloadNotificationActionType.UNDO_DELETE
import org.strigate.ferrot.app.actions.buildDownloadNotificationAction
import org.strigate.ferrot.app.actions.buildShareDownloadNotificationAction
import org.strigate.ferrot.app.actions.downloadNotificationExtras
import org.strigate.ferrot.app.actions.downloadNotificationTag
import org.strigate.ferrot.app.di.module.IoDispatcher
import org.strigate.ferrot.domain.model.Download
import org.strigate.ferrot.domain.model.DownloadStatus
import org.strigate.ferrot.domain.model.DownloadVideo
import org.strigate.ferrot.domain.usecase.DownloadMetadataUseCase
import org.strigate.ferrot.domain.usecase.DownloadProgressUseCase
import org.strigate.ferrot.domain.usecase.DownloadUseCase
import org.strigate.ferrot.domain.usecase.DownloadVideoUseCase
import org.strigate.ferrot.domain.usecase.combined.StartDownloadCombinedUseCase
import org.strigate.ferrot.domain.usecase.download.StopDownloadUseCase
import org.strigate.ferrot.domain.usecase.notifications.ClearNotificationsByDownloadIdUseCase
import java.io.File
import javax.inject.Inject

@AndroidEntryPoint
class DownloadNotificationActionReceiver : BroadcastReceiver() {
    @Inject
    @ApplicationContext
    lateinit var appContext: Context

    @Inject
    @IoDispatcher
    lateinit var ioDispatcher: CoroutineDispatcher

    private val ioScope by lazy { CoroutineScope(SupervisorJob() + ioDispatcher) }

    @Inject
    lateinit var notificationService: NotificationService

    @Inject
    lateinit var downloadUseCase: DownloadUseCase

    @Inject
    lateinit var downloadMetadataUseCase: DownloadMetadataUseCase

    @Inject
    lateinit var downloadProgressUseCase: DownloadProgressUseCase

    @Inject
    lateinit var downloadVideoUseCase: DownloadVideoUseCase

    @Inject
    lateinit var startDownloadCombinedUseCase: StartDownloadCombinedUseCase

    @Inject
    lateinit var stopDownloadUseCase: StopDownloadUseCase

    @Inject
    lateinit var clearNotificationsByDownloadIdUseCase: ClearNotificationsByDownloadIdUseCase

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        ioScope.launch {
            try {
                val action = intent.getStringExtra(EXTRA_NOTIFICATION_ACTION)
                    ?.let { runCatching { DownloadNotificationActionType.valueOf(it) }.getOrNull() }

                if (action == null) {
                    return@launch
                }
                val downloadId = intent.getStringExtra(EXTRA_DOWNLOAD_ID)?.toLongOrNull()
                if (downloadId == null || downloadId <= 0L) {
                    return@launch
                }
                when (action) {
                    SHARE -> Unit
                    MARK_SEEN -> handleMarkSeen(downloadId)
                    DELETE -> handleDelete(downloadId)
                    UNDO_DELETE -> handleUndoDelete(downloadId)
                    RETRY -> handleRetry(downloadId)
                    STOP -> handleStop(downloadId)
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Log.w(LOG_TAG, "Failed to handle notification action", exception)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun handleMarkSeen(downloadId: Long) {
        downloadUseCase.updateDownloadsSeenUseCase(setOf(downloadId), seen = true)
        clearNotificationsByDownloadIdUseCase(downloadId)
    }

    private suspend fun handleDelete(downloadId: Long) {
        val download = downloadUseCase.getDownloadByIdUseCase(downloadId) ?: return
        downloadUseCase.updateDownloadsPendingDeleteUseCase(setOf(downloadId), pendingDelete = true)
        downloadUseCase.requestDeletePendingDownloadDelayedUseCase(downloadId)
        showDeletePendingNotification(download)
    }

    private suspend fun handleUndoDelete(downloadId: Long) {
        downloadUseCase.updateDownloadsPendingDeleteUseCase(
            setOf(downloadId),
            pendingDelete = false
        )
        showNotificationForDownload(downloadId)
    }

    private suspend fun handleRetry(downloadId: Long) {
        startDownloadCombinedUseCase(downloadId)
    }

    private suspend fun handleStop(downloadId: Long) {
        stopActiveDownload(downloadId)
    }

    private suspend fun stopActiveDownload(downloadId: Long) {
        runCatching {
            downloadUseCase.updateDownloadStatusUseCase(downloadId, DownloadStatus.STOPPED)
            downloadProgressUseCase.updateDownloadProgressUseCase(
                id = downloadId,
                progressPercent = 0F,
                bytesDownloaded = 0L,
                etaSeconds = null,
            )
        }.onFailure { if (it is CancellationException) throw it }
        stopDownloadUseCase(downloadId)
    }

    private suspend fun showNotificationForDownload(downloadId: Long) {
        val download = downloadUseCase.getDownloadByIdUseCase(downloadId) ?: return
        when (download.status) {
            DownloadStatus.COMPLETED -> showCompletedNotification(download)
            DownloadStatus.FAILED -> showFailedNotification(download)
            DownloadStatus.METADATA,
            DownloadStatus.DOWNLOADING -> Unit

            else -> clearNotificationsByDownloadIdUseCase(downloadId)
        }
    }

    private suspend fun showCompletedNotification(download: Download) {
        val metadata = downloadMetadataUseCase
            .getDownloadMetadataByIdAsFlowUseCase(download.id).first()
        notificationService.notifyDownloaded(
            contentTitle = appContext.getString(R.string.download_complete),
            contentText = metadata?.title?.takeIf { it.isNotBlank() } ?: download.url,
            thumbnailFilePath = metadata?.thumbnailFilePath,
            extras = downloadNotificationExtras(download.id),
            tag = downloadNotificationTag(download.id),
            actions = buildCompletedActions(download),
            autoCancel = false,
        )
    }

    private suspend fun showFailedNotification(download: Download) {
        notificationService.notifyDownloaded(
            contentTitle = appContext.getString(R.string.download_failed),
            contentText = notificationText(download),
            extras = downloadNotificationExtras(download.id),
            tag = downloadNotificationTag(download.id),
            actions = buildFailedActions(download),
        )
    }

    private fun showDeletePendingNotification(download: Download) {
        if (download.status == DownloadStatus.METADATA || download.status == DownloadStatus.DOWNLOADING) {
            return
        }
        val actions = listOf(
            buildDownloadNotificationAction(
                context = appContext,
                downloadId = download.id,
                actionType = UNDO_DELETE,
            ),
        )
        notificationService.notifyDownloaded(
            contentTitle = appContext.getString(R.string.notification_title_deleted),
            contentText = "",
            extras = downloadNotificationExtras(download.id),
            tag = downloadNotificationTag(download.id),
            actions = actions,
        )
    }

    private suspend fun buildCompletedActions(download: Download): List<NotificationCompat.Action> {
        if (download.pendingDelete) {
            return listOf(
                buildDownloadNotificationAction(
                    context = appContext,
                    downloadId = download.id,
                    actionType = UNDO_DELETE,
                ),
            )
        }
        val actions = mutableListOf<NotificationCompat.Action>()
        resolveSharePathIfPresent(download.id)?.let { sharePath ->
            actions += buildShareDownloadNotificationAction(
                context = appContext,
                downloadId = download.id,
                filePath = sharePath,
            )
        }
        if (!download.seen) {
            actions += buildDownloadNotificationAction(
                context = appContext,
                downloadId = download.id,
                actionType = MARK_SEEN,
            )
        }
        actions += buildDownloadNotificationAction(
            context = appContext,
            downloadId = download.id,
            actionType = DELETE,
        )
        return actions
    }

    private fun buildFailedActions(download: Download): List<NotificationCompat.Action> {
        if (download.pendingDelete) {
            return listOf(
                buildDownloadNotificationAction(
                    context = appContext,
                    downloadId = download.id,
                    actionType = UNDO_DELETE,
                ),
            )
        }
        return listOf(
            buildDownloadNotificationAction(
                context = appContext,
                downloadId = download.id,
                actionType = RETRY,
            ),
            buildDownloadNotificationAction(
                context = appContext,
                downloadId = download.id,
                actionType = DELETE,
            ),
        )
    }

    private suspend fun notificationText(download: Download): String {
        val metadata = downloadMetadataUseCase
            .getDownloadMetadataByIdAsFlowUseCase(download.id).first()
        return metadata?.title?.takeIf { it.isNotBlank() } ?: download.url
    }

    private suspend fun resolveSharePath(downloadId: Long): String? {
        return downloadVideoUseCase
            .getDownloadVideoByDownloadIdAsFlowUseCase(downloadId)
            .first()
            .pathOrNull()
    }

    private suspend fun resolveSharePathIfPresent(downloadId: Long): String? {
        val filePath = resolveSharePath(downloadId) ?: return null
        val file = File(filePath)
        return filePath.takeIf { file.exists() && file.length() > 0L }
    }

    private fun DownloadVideo?.pathOrNull(): String? = this?.filePath?.takeIf { it.isNotBlank() }
}
