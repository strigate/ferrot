package org.strigate.ferrot.presentation.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.strigate.ferrot.analytics.AnalyticsEvents
import org.strigate.ferrot.analytics.AnalyticsLogger
import org.strigate.ferrot.app.di.module.DefaultDispatcher
import org.strigate.ferrot.domain.model.DownloadMediaType
import org.strigate.ferrot.domain.model.DownloadStatus
import org.strigate.ferrot.domain.usecase.DownloadAudioUseCase
import org.strigate.ferrot.domain.usecase.DownloadMetadataUseCase
import org.strigate.ferrot.domain.usecase.DownloadProgressUseCase
import org.strigate.ferrot.domain.usecase.DownloadUseCase
import org.strigate.ferrot.domain.usecase.DownloadVideoUseCase
import org.strigate.ferrot.domain.usecase.DownloadWithMetadataUseCase
import org.strigate.ferrot.domain.usecase.SettingsUseCase
import org.strigate.ferrot.domain.usecase.combined.StartDownloadCombinedUseCase
import org.strigate.ferrot.domain.usecase.download.RequestRefreshDownloadMetadataUseCase
import org.strigate.ferrot.domain.usecase.downloadmetadata.IsDownloadThumbnailAvailableUseCase
import org.strigate.ferrot.domain.usecase.notifications.ClearNotificationsByDownloadIdUseCase
import org.strigate.ferrot.presentation.Screen
import org.strigate.ferrot.presentation.event.DownloadEvent
import org.strigate.ferrot.presentation.mapper.toPageUiData
import org.strigate.ferrot.presentation.model.DownloadPageUiData
import org.strigate.ferrot.presentation.model.DownloadStatusUiData
import org.strigate.ferrot.presentation.model.DownloadUiData
import org.strigate.ferrot.presentation.state.DownloadUiState
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DownloadViewModel @Inject constructor(
    @param:DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
    savedStateHandle: SavedStateHandle,
    private val analyticsLogger: AnalyticsLogger,
    private val settingsUseCase: SettingsUseCase,
    private val downloadUseCase: DownloadUseCase,
    downloadWithMetadataUseCase: DownloadWithMetadataUseCase,
    private val downloadVideoUseCase: DownloadVideoUseCase,
    private val downloadAudioUseCase: DownloadAudioUseCase,
    private val downloadMetadataUseCase: DownloadMetadataUseCase,
    private val downloadProgressUseCase: DownloadProgressUseCase,
    private val isDownloadThumbnailAvailableUseCase: IsDownloadThumbnailAvailableUseCase,
    private val startDownloadCombinedUseCase: StartDownloadCombinedUseCase,
    private val requestRefreshDownloadMetadataUseCase: RequestRefreshDownloadMetadataUseCase,
    private val clearNotificationsByDownloadIdUseCase: ClearNotificationsByDownloadIdUseCase,
) : ViewModel() {
    private val initialId: Long? = savedStateHandle[Screen.Download.ARG_DOWNLOAD_ID]
    private val archived: Boolean = savedStateHandle[Screen.ARG_ARCHIVED] ?: false

    private val downloadIds = downloadWithMetadataUseCase
        .getDownloadsWithMetadataAsFlowUseCase(archived = archived)
        .map { downloads ->
            downloads
                .asSequence()
                .filter { !it.pendingDelete }
                .map { it.id }
                .toList()
        }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList(),
        )

    private val _selectedId = MutableStateFlow(initialId)
    val selectedId = _selectedId.asStateFlow()

    val uiState = getUiState().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = DownloadUiState.Loading,
    )

    private val _selectedMediaById = MutableStateFlow<Map<Long, DownloadMediaType>>(emptyMap())
    val selectedMedia: StateFlow<DownloadMediaType> = combine(
        flow = selectedId,
        flow2 = _selectedMediaById,
    ) { id, map ->
        id?.let { map[it] } ?: DownloadMediaType.VIDEO
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = DownloadMediaType.VIDEO,
    )

    val selectedPageData: StateFlow<DownloadPageUiData?> = selectedId
        .flatMapLatest { downloadId ->
            if (downloadId == null) {
                flowOf(null)
            } else {
                getDownloadPageUiData(downloadId)
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = null,
        )

    private val _events = MutableSharedFlow<DownloadEvent>(
        replay = 0,
        extraBufferCapacity = 1,
    )
    val events = _events.asSharedFlow()

    init {
        initialId?.let { downloadId ->
            viewModelScope.launch {
                clearNotificationsByDownloadIdUseCase(downloadId)
            }
        }
        viewModelScope.launch {
            var previousIds = emptyList<Long>()
            downloadIds.collect { ids ->
                val currentSelectedId = _selectedId.value
                if (ids.isNotEmpty() && (currentSelectedId == null || currentSelectedId !in ids)) {
                    val previousIndex = currentSelectedId?.let(previousIds::indexOf) ?: -1
                    _selectedId.value = if (previousIndex >= 0 && previousIndex < ids.size) {
                        ids[previousIndex]
                    } else {
                        ids.last()
                    }
                }
                previousIds = ids
            }
        }
    }

    private fun getUiState(): Flow<DownloadUiState> {
        return combine(
            flow = downloadIds,
            flow2 = selectedId,
            flow3 = settingsUseCase.getKeepScreenAwakeEnabledSettingAsFlowUseCase(),
        ) { ids, currentSelectedId, keepScreenAwakeEnabled ->
            val selectedOrDefaultId = when {
                ids.isEmpty() -> null
                currentSelectedId != null && currentSelectedId in ids -> currentSelectedId
                initialId != null && initialId in ids -> initialId
                else -> ids.firstOrNull()
            }
            DownloadUiState.Data(
                DownloadUiData(
                    downloadIds = ids,
                    id = selectedOrDefaultId,
                    keepScreenAwakeEnabled = keepScreenAwakeEnabled,
                )
            )
        }.distinctUntilChanged()
    }

    fun getDownloadPageUiData(downloadId: Long): Flow<DownloadPageUiData?> {
        val downloadFlow = downloadUseCase
            .getDownloadByIdAsFlowUseCase(downloadId)
        val videoFlow = downloadVideoUseCase
            .getDownloadVideoByDownloadIdAsFlowUseCase(downloadId)
        val audioFlow = downloadAudioUseCase
            .getDownloadAudioByDownloadIdAsFlowUseCase(downloadId)
        val metadataFlow = flow {
            var emissionIndex = 0
            downloadMetadataUseCase
                .getDownloadMetadataByIdAsFlowUseCase(downloadId)
                .collect { metadata ->
                    emit(IndexedValue(emissionIndex++, metadata))
                }
        }
        val progressFlow = downloadProgressUseCase
            .getDownloadProgressByDownloadIdAsFlowUseCase(downloadId)

        return flow {
            var previousStatus: DownloadStatus? = null
            var previousMetadataEmissionIndex = -1
            var thumbnailAvailable: Boolean? = null

            combine(
                flow = downloadFlow,
                flow2 = videoFlow,
                flow3 = audioFlow,
                flow4 = metadataFlow,
                flow5 = progressFlow,
            ) { base, video, audio, metadataEmission, progress ->
                Triple(
                    base?.toPageUiData(
                        video = video,
                        audio = audio,
                        metadata = metadataEmission.value,
                        progress = progress,
                    ),
                    base?.status,
                    metadataEmission.index,
                )
            }.collect { (data, status, metadataEmissionIndex) ->
                if (data == null) {
                    previousStatus = null
                    previousMetadataEmissionIndex = -1
                    thumbnailAvailable = null
                    emit(null)
                    return@collect
                }

                val completedNow = status == DownloadStatus.COMPLETED &&
                        previousStatus != DownloadStatus.COMPLETED
                if (
                    thumbnailAvailable == null ||
                    metadataEmissionIndex != previousMetadataEmissionIndex ||
                    completedNow
                ) {
                    thumbnailAvailable = isDownloadThumbnailAvailableUseCase(
                        data.metadata?.thumbnailFilePath,
                    )
                }
                previousStatus = status
                previousMetadataEmissionIndex = metadataEmissionIndex
                emit(data.copy(thumbnailAvailable = thumbnailAvailable == true))
            }
        }.flowOn(defaultDispatcher)
    }

    fun logShown() = analyticsLogger.logScreen(AnalyticsEvents.Screens.DOWNLOAD)

    fun selectDownload(downloadId: Long) {
        _selectedId.value = downloadId
        if (_selectedMediaById.value[downloadId] == null) {
            _selectedMediaById.value += downloadId to DownloadMediaType.VIDEO
        }
    }

    fun markSeenIfCompleted(downloadId: Long) = viewModelScope.launch {
        val download = downloadUseCase.getDownloadByIdUseCase(downloadId) ?: return@launch
        if (download.status == DownloadStatus.COMPLETED && !download.seen) {
            downloadUseCase.updateDownloadsSeenUseCase(setOf(downloadId))
            clearNotificationsByDownloadIdUseCase(downloadId)
        }
    }

    fun markUnseenAndNavigateBack(id: Long? = null) = viewModelScope.launch {
        val downloadId = resolveDownloadId(id) ?: return@launch
        downloadUseCase.updateDownloadsSeenUseCase(setOf(downloadId), seen = false)
        _events.emit(DownloadEvent.NavigateBack)
    }

    fun setSelectedMedia(type: DownloadMediaType, forDownloadId: Long? = null) {
        val downloadId = resolveDownloadId(forDownloadId) ?: return
        _selectedMediaById.value += downloadId to type
    }

    fun setDefaultsForIds(ids: List<Long>) {
        val current = _selectedMediaById.value.toMutableMap()
        var changed = false
        ids.forEach { id ->
            if (current[id] == null) {
                current[id] = DownloadMediaType.VIDEO
                changed = true
            }
        }
        if (changed) {
            _selectedMediaById.value = current
        }
    }

    fun deleteDownload(id: Long? = null) = viewModelScope.launch {
        val downloadId = resolveDownloadId(id) ?: return@launch
        val isLastDownload = downloadIds.value.count { it != downloadId } == 0
        downloadUseCase.requestDeleteDownloadsUseCase(
            downloadIds = listOf(downloadId),
        )
        if (isLastDownload) {
            _events.emit(DownloadEvent.NavigateBack)
        }
    }

    fun updateArchived(archived: Boolean, id: Long? = null) = viewModelScope.launch {
        val downloadId = resolveDownloadId(id) ?: return@launch
        val isLastDownload = downloadIds.value.count { it != downloadId } == 0
        val removesFromCurrentList = this@DownloadViewModel.archived != archived
        downloadUseCase.updateDownloadsArchivedUseCase(setOf(downloadId), archived = archived)
        if (archived) {
            clearNotificationsByDownloadIdUseCase(downloadId)
        }
        if (removesFromCurrentList && isLastDownload) {
            _events.emit(DownloadEvent.NavigateBack)
        }
    }

    fun shareDownload(id: Long? = null) = viewModelScope.launch {
        val downloadId = resolveDownloadId(id) ?: return@launch
        val download = getDownloadPageUiData(downloadId).first() ?: return@launch
        val path = getSelectedMediaFilePath(downloadId, download) ?: return@launch
        _events.emit(DownloadEvent.Share(path))
    }

    fun saveDownload(id: Long? = null) = viewModelScope.launch {
        val downloadId = resolveDownloadId(id) ?: return@launch
        val download = getDownloadPageUiData(downloadId).first() ?: return@launch
        val path = getSelectedMediaFilePath(downloadId, download) ?: return@launch
        _events.emit(DownloadEvent.Save(path))
    }

    fun playDownload(id: Long? = null) = viewModelScope.launch {
        val downloadId = resolveDownloadId(id) ?: return@launch
        val download = getDownloadPageUiData(downloadId).first() ?: return@launch
        val path = getSelectedMediaFilePath(downloadId, download) ?: return@launch
        _events.emit(DownloadEvent.Play(path))
    }

    fun retryDownload(id: Long? = null) = viewModelScope.launch {
        val downloadId = resolveDownloadId(id) ?: return@launch
        analyticsLogger.logEvent(AnalyticsEvents.DOWNLOAD_RETRY)
        startDownloadCombinedUseCase(downloadId)
    }

    fun onPageVisible(downloadId: Long) = viewModelScope.launch {
        val download = getDownloadPageUiData(downloadId).first() ?: return@launch
        if (download.status == DownloadStatusUiData.COMPLETED && !download.thumbnailAvailable) {
            requestRefreshDownloadMetadataUseCase(downloadId)
        }
    }

    private fun getSelectedMediaFilePath(
        downloadId: Long,
        download: DownloadPageUiData,
    ): String? {
        val mediaType = _selectedMediaById.value[downloadId] ?: DownloadMediaType.VIDEO
        return if (mediaType == DownloadMediaType.AUDIO) {
            download.audio?.filePath
        } else {
            download.video?.filePath
        }
    }

    private fun resolveDownloadId(id: Long?): Long? {
        return id ?: _selectedId.value
    }

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
