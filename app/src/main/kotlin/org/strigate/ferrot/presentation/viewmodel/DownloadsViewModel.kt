package org.strigate.ferrot.presentation.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.strigate.ferrot.analytics.AnalyticsEvents
import org.strigate.ferrot.analytics.AnalyticsLogger
import org.strigate.ferrot.app.Constants.Settings.DEFAULT_VALUE_KEEP_SCREEN_AWAKE_ENABLED
import org.strigate.ferrot.app.Constants.State.DEFAULT_VALUE_ARCHIVED_DOWNLOADS_GRID_LAYOUT_ENABLED
import org.strigate.ferrot.app.Constants.State.DEFAULT_VALUE_DOWNLOADS_GRID_LAYOUT_ENABLED
import org.strigate.ferrot.app.di.module.DefaultDispatcher
import org.strigate.ferrot.domain.model.AvailableUpdate
import org.strigate.ferrot.domain.model.DownloadStatus
import org.strigate.ferrot.domain.model.DownloadSwipeAction
import org.strigate.ferrot.domain.model.SaveDownloadsMediaType
import org.strigate.ferrot.domain.model.SaveDownloadsState
import org.strigate.ferrot.domain.usecase.AvailableUpdateUseCase
import org.strigate.ferrot.domain.usecase.DownloadProgressUseCase
import org.strigate.ferrot.domain.usecase.DownloadUseCase
import org.strigate.ferrot.domain.usecase.DownloadWithMetadataUseCase
import org.strigate.ferrot.domain.usecase.SettingsUseCase
import org.strigate.ferrot.domain.usecase.StateUseCase
import org.strigate.ferrot.domain.usecase.combined.StartDownloadCombinedUseCase
import org.strigate.ferrot.domain.usecase.download.GetSaveDownloadsStateAsFlowUseCase
import org.strigate.ferrot.domain.usecase.download.RequestSaveDownloadsUseCase
import org.strigate.ferrot.domain.usecase.download.StopDownloadUseCase
import org.strigate.ferrot.domain.usecase.notifications.ClearNotificationsByDownloadIdUseCase
import org.strigate.ferrot.presentation.Screen
import org.strigate.ferrot.presentation.event.DownloadsEvent
import org.strigate.ferrot.presentation.mapper.toUiData
import org.strigate.ferrot.presentation.model.DownloadItemUiData
import org.strigate.ferrot.presentation.model.DownloadStatusUiData
import org.strigate.ferrot.presentation.model.DownloadsUiData
import org.strigate.ferrot.presentation.model.isActive
import org.strigate.ferrot.presentation.state.DownloadsUiState
import javax.inject.Inject

@HiltViewModel
class DownloadsViewModel @Inject constructor(
    @param:DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
    savedStateHandle: SavedStateHandle,
    private val analyticsLogger: AnalyticsLogger,
    private val settingsUseCase: SettingsUseCase,
    private val stateUseCase: StateUseCase,
    private val downloadUseCase: DownloadUseCase,
    private val downloadWithMetadataUseCase: DownloadWithMetadataUseCase,
    private val downloadProgressUseCase: DownloadProgressUseCase,
    private val availableUpdateUseCase: AvailableUpdateUseCase,
    private val startDownloadCombinedUseCase: StartDownloadCombinedUseCase,
    private val requestSaveDownloadsUseCase: RequestSaveDownloadsUseCase,
    getSaveDownloadsStateAsFlowUseCase: GetSaveDownloadsStateAsFlowUseCase,
    private val stopDownloadsUseCase: StopDownloadUseCase,
    private val clearNotificationsByDownloadIdUseCase: ClearNotificationsByDownloadIdUseCase,
) : ViewModel() {
    val isArchived: Boolean = savedStateHandle[Screen.ARG_ARCHIVED] ?: false

    val saveDownloadsState = getSaveDownloadsStateAsFlowUseCase().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = SaveDownloadsState(),
    )

    private val _searchQuery = MutableStateFlow("")
    val searchQuery = _searchQuery.asStateFlow()

    private val _events = MutableSharedFlow<DownloadsEvent>()
    val events = _events.asSharedFlow()

    val uiState: StateFlow<DownloadsUiState> = getUiState().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = DownloadsUiState.Loading,
    )

    private fun getUiState(): Flow<DownloadsUiState> {
        val downloadsWithMetadataFlow = downloadWithMetadataUseCase
            .getDownloadsWithMetadataAsFlowUseCase(archived = isArchived)

        val availableUpdateFlow = if (isArchived) {
            flowOf<AvailableUpdate?>(null)
        } else {
            availableUpdateUseCase.getAvailableUpdateAsFlowUseCase()
                .onStart { emit(null) }
        }
        val gridLayoutEnabledFlow = if (isArchived) {
            stateUseCase.getArchivedDownloadsGridLayoutEnabledUseCase()
                .onStart { emit(DEFAULT_VALUE_ARCHIVED_DOWNLOADS_GRID_LAYOUT_ENABLED) }
        } else {
            stateUseCase.getDownloadsGridLayoutEnabledUseCase()
                .onStart { emit(DEFAULT_VALUE_DOWNLOADS_GRID_LAYOUT_ENABLED) }
        }
        val layoutAndSwipeActionsFlow = combine(
            flow = gridLayoutEnabledFlow,
            flow2 = settingsUseCase.getLeftSwipeActionSettingAsFlowUseCase()
                .onStart { emit(DownloadSwipeAction.NONE) },
            flow3 = settingsUseCase.getRightSwipeActionSettingAsFlowUseCase()
                .onStart { emit(DownloadSwipeAction.NONE) },
        ) { gridLayoutEnabled, leftSwipeAction, rightSwipeAction ->
            Triple(
                gridLayoutEnabled,
                leftSwipeAction.toUiData(),
                rightSwipeAction.toUiData(),
            )
        }

        return combine(
            flow = downloadsWithMetadataFlow,
            flow2 = availableUpdateFlow,
            flow3 = searchQuery,
            flow4 = layoutAndSwipeActionsFlow,
            flow5 = settingsUseCase.getKeepScreenAwakeEnabledSettingAsFlowUseCase()
                .onStart { emit(DEFAULT_VALUE_KEEP_SCREEN_AWAKE_ENABLED) },
        ) { downloadsWithMetadata, availableUpdate, query, layoutAndSwipeActions, keepScreenAwakeEnabled ->
            val (gridLayoutEnabled, leftSwipeAction, rightSwipeAction) = layoutAndSwipeActions
            val pendingDeleteIds = downloadsWithMetadata
                .asSequence()
                .filter { it.pendingDelete }
                .map { it.id }
                .toSet()
            val visibleDownloads = downloadsWithMetadata
                .asSequence()
                .filter { !it.pendingDelete }
                .filter {
                    query.isBlank() || it.title.contains(query, ignoreCase = true)
                }
                .toList()
            val retryFailedDownloadIds = visibleDownloads
                .asSequence()
                .filter { it.status == DownloadStatus.FAILED }
                .map { it.id }
                .toSet()
            val filteredDownloads = visibleDownloads
                .asSequence()
                .map { it.toUiData() }
                .toList()
            val availableUpdateUiData = availableUpdate
                ?.toUiData()

            DownloadsUiState.Data(
                data = DownloadsUiData(
                    downloads = filteredDownloads,
                    searchQuery = query,
                    availableUpdate = availableUpdateUiData,
                    pendingDeleteIds = pendingDeleteIds,
                    retryFailedDownloadIds = retryFailedDownloadIds,
                    hasActiveDownloads = downloadsWithMetadata.any {
                        !it.pendingDelete && it.status.toUiData().isActive
                    },
                    gridLayoutEnabled = gridLayoutEnabled,
                    leftSwipeAction = leftSwipeAction,
                    rightSwipeAction = rightSwipeAction,
                    keepScreenAwakeEnabled = keepScreenAwakeEnabled,
                ),
            )
        }.flowOn(defaultDispatcher)
    }

    fun logShown() = analyticsLogger.logScreen(AnalyticsEvents.Screens.DOWNLOADS)

    fun updateSearchQuery(value: String) {
        val query = value.take(MAX_SEARCH_LENGTH)
        if (_searchQuery.value == query) {
            return
        }
        _searchQuery.value = query
    }

    fun toggleGridLayoutEnabled() = viewModelScope.launch {
        if (isArchived) {
            stateUseCase.toggleArchivedDownloadsGridLayoutEnabledUseCase()
        } else {
            stateUseCase.toggleDownloadsGridLayoutEnabledUseCase()
        }
    }

    fun stopDownload(downloadId: Long) = viewModelScope.launch {
        stopDownloadAndResetProgress(downloadId)
    }

    fun saveSelectedDownloads(selectedIds: Set<Long>, mediaType: SaveDownloadsMediaType): String? {
        val data = (uiState.value as? DownloadsUiState.Data)?.data ?: return null
        if (saveDownloadsState.value.saving || data.searchQuery != searchQuery.value) return null

        val downloadIds = data.downloads
            .filter { it.id in selectedIds && it.status == DownloadStatusUiData.COMPLETED }
            .map(DownloadItemUiData::id)

        if (downloadIds.isEmpty()) return null
        return requestSaveDownloadsUseCase(downloadIds, mediaType)
    }

    fun stopAllDownloads() {
        val data = uiState.value as? DownloadsUiState.Data ?: return
        val activeDownloadIds = data.data.downloads
            .asSequence()
            .filter { it.status.isActive }
            .map { it.id }
            .toList()

        if (activeDownloadIds.isEmpty()) {
            return
        }
        viewModelScope.launch {
            activeDownloadIds.forEach { downloadId ->
                stopDownloadAndResetProgress(downloadId)
            }
        }
    }

    fun retryDownload(downloadId: Long) = viewModelScope.launch {
        analyticsLogger.logEvent(AnalyticsEvents.DOWNLOAD_RETRY)
        startDownloadCombinedUseCase(downloadId)
    }

    fun retryFailedDownloads() {
        val data = uiState.value as? DownloadsUiState.Data ?: return
        val failedDownloadIds = data.data.retryFailedDownloadIds.toList()
        if (failedDownloadIds.isEmpty()) {
            return
        }
        viewModelScope.launch {
            analyticsLogger.logEvent(AnalyticsEvents.DOWNLOADS_RETRY)
            failedDownloadIds.forEach { downloadId ->
                startDownloadCombinedUseCase(downloadId)
            }
        }
    }

    fun toggleDownloadsSeen(downloadIds: Set<Long>) {
        val data = uiState.value as? DownloadsUiState.Data ?: return
        val selectedDownloads = data.data.downloads.filter { it.id in downloadIds }
        if (selectedDownloads.isEmpty()) {
            return
        }
        val selectedDownloadIds = selectedDownloads.mapTo(mutableSetOf()) { it.id }
        val shouldMarkSeen = selectedDownloads.any { !it.seen }
        viewModelScope.launch {
            downloadUseCase.updateDownloadsSeenUseCase(selectedDownloadIds, shouldMarkSeen)
            if (shouldMarkSeen) {
                selectedDownloadIds.forEach(clearNotificationsByDownloadIdUseCase::invoke)
            }
        }
    }

    fun markDownloadsPendingDelete(downloadIds: Set<Long>, pendingDelete: Boolean = true) {
        viewModelScope.launch {
            downloadUseCase.updateDownloadsPendingDeleteUseCase(downloadIds, pendingDelete)
            if (pendingDelete && downloadIds.isNotEmpty()) {
                downloadUseCase.requestDeletePendingDownloadsDelayedUseCase()
            }
        }
    }

    fun updateDownloadsArchived(downloadIds: Set<Long>, archived: Boolean = true) {
        viewModelScope.launch {
            downloadUseCase.updateDownloadsArchivedUseCase(downloadIds, archived)
            if (archived) {
                downloadIds.forEach(clearNotificationsByDownloadIdUseCase::invoke)
            }
        }
    }

    fun requestDeletePendingDownloadsImmediate() {
        viewModelScope.launch {
            downloadUseCase.requestDeletePendingDownloadsImmediateUseCase()
        }
    }

    fun installAvailableUpdate() {
        val data = uiState.value as? DownloadsUiState.Data ?: return
        val localFilePath = data.data.availableUpdate?.localFilePath
        if (localFilePath.isNullOrBlank()) {
            return
        }
        viewModelScope.launch {
            _events.emit(DownloadsEvent.InstallUpdate(localFilePath))
        }
    }

    private suspend fun stopDownloadAndResetProgress(downloadId: Long) {
        runCatching {
            downloadUseCase.updateDownloadStatusUseCase(downloadId, DownloadStatus.STOPPED)
            downloadProgressUseCase.updateDownloadProgressUseCase(
                id = downloadId,
                progressPercent = 0F,
                bytesDownloaded = 0L,
                etaSeconds = null,
            )
        }.onFailure { if (it is CancellationException) throw it }
        stopDownloadsUseCase(downloadId)
    }

    companion object {
        private const val MAX_SEARCH_LENGTH = 100
        private const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
