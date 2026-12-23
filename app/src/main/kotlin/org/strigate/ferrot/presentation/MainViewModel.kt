package org.strigate.ferrot.presentation

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.strigate.ferrot.app.Constants.LOG_TAG
import org.strigate.ferrot.domain.model.Download
import org.strigate.ferrot.domain.model.DownloadStatus
import org.strigate.ferrot.domain.usecase.DownloadUseCase
import org.strigate.ferrot.domain.usecase.combined.StartDownloadCombinedUseCase
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    private val downloadUseCase: DownloadUseCase,
    private val startDownloadCombinedUseCase: StartDownloadCombinedUseCase,
) : ViewModel() {
    private val _navigateRoute = MutableStateFlow<NavigationEvent?>(null)
    val navigateRoute: StateFlow<NavigationEvent?> = _navigateRoute.asStateFlow()

    private val _sharedDownloadId = MutableStateFlow<Long?>(null)
    val sharedDownloadId = _sharedDownloadId.asStateFlow()

    fun navigateTo(route: String, popUpToRoute: String? = null) {
        _navigateRoute.value = NavigationEvent.Route(
            popUpToRoute = popUpToRoute,
            route = route,
        )
    }

    fun navigateToDownload(downloadId: Long) {
        viewModelScope.launch {
            downloadUseCase.getDownloadByIdUseCase(downloadId)?.let { download ->
                if (download.pendingDelete) {
                    downloadUseCase.updateDownloadsPendingDeleteUseCase(
                        downloadIds = setOf(download.id),
                        pendingDelete = false,
                    )
                }
                navigateTo(
                    route = Screen.Download.route(
                        id = download.id,
                        archived = download.archived,
                    ),
                    popUpToRoute = if (download.archived) {
                        Screen.Archived.route
                    } else {
                        Screen.Downloads.route
                    },
                )
            }
        }
    }

    fun startDownload(url: String, uid: String) {
        viewModelScope.launch {
            val downloadId = downloadUseCase.saveDownloadUseCase(
                Download(
                    url = url,
                    uid = uid,
                    status = DownloadStatus.QUEUED,
                    seen = false,
                ),
            )
            if (downloadId == -1L) {
                Log.w(LOG_TAG, "Ignoring duplicate shared download")
                return@launch
            }
            Log.d(LOG_TAG, "Saved download: downloadId=$downloadId")
            navigateTo(
                route = Screen.Downloads.route,
                popUpToRoute = Screen.Downloads.route,
            )
            startDownloadCombinedUseCase(downloadId)
            _sharedDownloadId.value = downloadId
        }
    }

    fun consumeSharedDownload(downloadId: Long) {
        _sharedDownloadId.compareAndSet(downloadId, null)
    }

    fun resetNavigate() {
        _navigateRoute.value = null
    }
}

sealed class NavigationEvent {
    data class Route(
        val route: String,
        val popUpToRoute: String? = null,
    ) : NavigationEvent()
}
