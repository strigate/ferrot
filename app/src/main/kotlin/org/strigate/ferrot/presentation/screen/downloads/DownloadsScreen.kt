package org.strigate.ferrot.presentation.screen.downloads

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.RecomposeScope
import androidx.compose.runtime.currentRecomposeScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavController
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.strigate.ferrot.R
import org.strigate.ferrot.domain.model.SaveDownloadsMediaType
import org.strigate.ferrot.domain.model.SaveDownloadsState
import org.strigate.ferrot.helper.InstallHelper
import org.strigate.ferrot.presentation.Screen
import org.strigate.ferrot.presentation.component.AvailableUpdateBanner
import org.strigate.ferrot.presentation.component.state.ErrorState
import org.strigate.ferrot.presentation.component.state.LoadingState
import org.strigate.ferrot.presentation.event.DownloadsEvent
import org.strigate.ferrot.presentation.model.DownloadItemUiData
import org.strigate.ferrot.presentation.model.DownloadStatusUiData
import org.strigate.ferrot.presentation.model.isActive
import org.strigate.ferrot.presentation.state.DownloadsUiState
import org.strigate.ferrot.presentation.theme.LocalDimens
import org.strigate.ferrot.presentation.util.UiFormatter
import org.strigate.ferrot.presentation.viewmodel.DownloadsViewModel
import kotlin.time.Duration.Companion.milliseconds

private const val SEARCH_FOCUS_DELAY_MILLIS = 357L
private const val INITIAL_DRAW_TIMEOUT_MILLIS = 357L

@Composable
fun DownloadsScreen(
    navController: NavController,
    modifier: Modifier = Modifier,
    viewModel: DownloadsViewModel = hiltViewModel(),
    sharedDownloadId: Long? = null,
    onSharedDownloadShown: (Long) -> Unit = {},
) {
    val view = LocalView.current
    val context = LocalContext.current

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val saveDownloadsState by viewModel.saveDownloadsState.collectAsStateWithLifecycle()
    val inputSearchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()

    val initialDrawModifier = Modifier.ensureInitialDraw(
        source = viewModel.uiState,
        recomposeScope = currentRecomposeScope,
        loading = uiState is DownloadsUiState.Loading,
    )
    val isArchived = viewModel.isArchived
    val keepScreenAwakeEnabled = (uiState as? DownloadsUiState.Data)
        ?.data
        ?.keepScreenAwakeEnabled == true

    LifecycleResumeEffect(keepScreenAwakeEnabled) {
        view.keepScreenOn = keepScreenAwakeEnabled
        onPauseOrDispose {
            view.keepScreenOn = false
        }
    }

    LaunchedEffect(Unit) {
        viewModel.logShown()
    }
    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is DownloadsEvent.InstallUpdate -> {
                    InstallHelper.requestInstallApkIfExists(context, event.path)
                }
            }
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        viewModel.requestDeletePendingDownloadsImmediate()
    }

    DownloadsScreenContent(
        uiState = uiState,
        sharedDownloadId = sharedDownloadId,
        onSharedDownloadShown = onSharedDownloadShown,
        inputSearchQuery = inputSearchQuery,
        isArchived = isArchived,
        saveDownloadsState = saveDownloadsState,
        onUpdateSearchQuery = viewModel::updateSearchQuery,
        onNavigateBack = navController::navigateUp,
        onNavigateToDownload = { item ->
            navController.navigate(
                Screen.Download.route(
                    id = item.id,
                    archived = isArchived,
                )
            )
        },
        onNavigateToArchived = { navController.navigate(Screen.Archived.route) },
        onNavigateToSettings = { navController.navigate(Screen.Settings.route) },
        onInstallAvailableUpdate = viewModel::installAvailableUpdate,
        onStopDownload = viewModel::stopDownload,
        onRetryDownload = viewModel::retryDownload,
        onMarkDownloadsPendingDelete = viewModel::markDownloadsPendingDelete,
        onRequestDeletePendingDownloadsImmediate = viewModel::requestDeletePendingDownloadsImmediate,
        onUpdateDownloadsArchived = viewModel::updateDownloadsArchived,
        onToggleDownloadsSeen = viewModel::toggleDownloadsSeen,
        onRetryFailedDownloads = viewModel::retryFailedDownloads,
        onSaveSelectedDownloads = viewModel::saveSelectedDownloads,
        onStopAllDownloads = viewModel::stopAllDownloads,
        onToggleGridLayout = viewModel::toggleGridLayoutEnabled,
        initialDrawModifier = initialDrawModifier,
        modifier = modifier,
    )
}

@Composable
internal fun DownloadsScreenContent(
    uiState: DownloadsUiState,
    inputSearchQuery: String,
    isArchived: Boolean,
    saveDownloadsState: SaveDownloadsState,
    onUpdateSearchQuery: (String) -> Unit,
    onNavigateBack: () -> Unit,
    onNavigateToDownload: (DownloadItemUiData) -> Unit,
    onNavigateToArchived: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onInstallAvailableUpdate: () -> Unit,
    onStopDownload: (Long) -> Unit,
    onRetryDownload: (Long) -> Unit,
    onMarkDownloadsPendingDelete: (Set<Long>, Boolean) -> Unit,
    onRequestDeletePendingDownloadsImmediate: () -> Unit,
    onUpdateDownloadsArchived: (Set<Long>, Boolean) -> Unit,
    onToggleDownloadsSeen: (Set<Long>) -> Unit,
    onRetryFailedDownloads: () -> Unit,
    onSaveSelectedDownloads: (Set<Long>, SaveDownloadsMediaType) -> String?,
    onStopAllDownloads: () -> Unit,
    onToggleGridLayout: () -> Unit,
    modifier: Modifier = Modifier,
    initialDrawModifier: Modifier = Modifier,
    lazyGridState: LazyGridState = rememberLazyGridState(),
    sharedDownloadId: Long? = null,
    onSharedDownloadShown: (Long) -> Unit = {},
) {
    val view = LocalView.current
    val dimens = LocalDimens.current
    val density = LocalDensity.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val coroutineScope = rememberCoroutineScope()
    val searchFocusRequester = remember { FocusRequester() }
    val snackbarHostState = remember { SnackbarHostState() }
    var searchActive by rememberSaveable { mutableStateOf(false) }
    var showSaveSelectedDialog by rememberSaveable { mutableStateOf(false) }
    val selection = rememberSaveable(saver = DownloadsSelectionState.Saver) {
        DownloadsSelectionState()
    }

    LaunchedEffect(saveDownloadsState.successfulWorkId, selection.pendingSaveId) {
        selection.finishSave(saveDownloadsState.successfulWorkId)
    }

    val downloadsData = (uiState as? DownloadsUiState.Data)?.data
    val bulkSelectedLabel = stringResource(R.string.bulk_selected)

    BackHandler(enabled = searchActive) {
        searchActive = false
        onUpdateSearchQuery("")
        keyboardController?.hide()
    }
    LaunchedEffect(searchActive) {
        if (searchActive) {
            delay(SEARCH_FOCUS_DELAY_MILLIS.milliseconds)
            searchFocusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    LaunchedEffect(sharedDownloadId) {
        if (sharedDownloadId != null) {
            searchActive = false
            onUpdateSearchQuery("")
            keyboardController?.hide()
        }
    }

    val downloads = downloadsData?.downloads.orEmpty()
    val allIds = downloads.map(DownloadItemUiData::id).toSet()
    val hasDownloads = allIds.isNotEmpty()
    val allSelected = areAllItemsSelected(
        selectedIds = selection.selectedIds,
        availableIds = allIds,
    )
    val selectionMode = selection.selectedIds.isNotEmpty()
    val pendingDeleteIds = downloadsData?.pendingDeleteIds.orEmpty()
    val retryFailedDownloadIds = downloadsData?.retryFailedDownloadIds.orEmpty()
    val hasFailedDownloads = retryFailedDownloadIds.isNotEmpty()
    val hasVisibleActiveDownloads = downloads.any { it.status.isActive }
    val selectedBytes = remember(downloads, selection.selectedIds) {
        downloads
            .asSequence()
            .filter { it.id in selection.selectedIds }
            .sumOf { it.bytesDownloaded }
    }
    val selectionCountTitle = remember(selection.selectedIds, bulkSelectedLabel) {
        buildString {
            append(selection.selectedIds.size)
            append(' ')
            append(bulkSelectedLabel)
        }
    }
    val selectionSizeTitle = remember(selectedBytes) {
        UiFormatter.formatBytes(selectedBytes)
    }
    val shouldMarkSelectionSeen = remember(downloads, selection.selectedIds) {
        downloads.any { it.id in selection.selectedIds && !it.seen }
    }

    val onScrollToTop: () -> Unit = {
        coroutineScope.launch {
            lazyGridState.animateScrollToItem(0)
        }
    }
    val onRetryFailed: () -> Unit = {
        onRetryFailedDownloads()
        if (downloadsData?.hasActiveDownloads == false) {
            lazyGridState.requestScrollToItem(0)
        }
    }

    BackHandler(enabled = selectionMode) {
        selection.selectedIds = emptySet()
    }
    LaunchedEffect(downloadsData != null, allIds) {
        selection.prune(allIds.takeIf { downloadsData != null })
    }
    PendingDeleteSnackbarEffect(
        pendingDeleteIds = pendingDeleteIds,
        snackbarHostState = snackbarHostState,
        onUndoPendingDelete = { ids ->
            onMarkDownloadsPendingDelete(ids, false)
        },
        onConfirmPendingDelete = onRequestDeletePendingDownloadsImmediate,
    )

    val canSaveDownloads = selectionMode
            && !saveDownloadsState.saving
            && downloadsData?.searchQuery == inputSearchQuery
            && downloads.any { it.id in selection.selectedIds && it.status == DownloadStatusUiData.COMPLETED }

    if (showSaveSelectedDialog) {
        SaveSelectedDialog(
            enabled = canSaveDownloads,
            onSave = { mediaType ->
                showSaveSelectedDialog = false
                selection.pendingSaveId = onSaveSelectedDownloads(selection.selectedIds, mediaType)
            },
            onDismissRequest = { showSaveSelectedDialog = false },
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (selectionMode) {
                DownloadsSelectionTopBar(
                    selectionCountTitle = selectionCountTitle,
                    selectionSizeTitle = selectionSizeTitle,
                    shouldMarkSelectionSeen = shouldMarkSelectionSeen,
                    isArchived = isArchived,
                    canSaveDownloads = canSaveDownloads,
                    onClearSelection = { selection.selectedIds = emptySet() },
                    onToggleAll = {
                        selection.selectedIds = if (allSelected) emptySet() else allIds
                    },
                    onToggleSeen = { onToggleDownloadsSeen(selection.selectedIds) },
                    onSaveSelectedDownloads = { showSaveSelectedDialog = true },
                    onArchive = {
                        selection.archiveSelected(lazyGridState.layoutInfo.visibleItemsInfo.map { it.key }) { ids ->
                            onUpdateDownloadsArchived(ids, !isArchived)
                        }
                    },
                    onDelete = {
                        selection.deleteSelected(lazyGridState.layoutInfo.visibleItemsInfo.map { it.key }) { ids ->
                            onMarkDownloadsPendingDelete(ids, true)
                        }
                    },
                )
            } else {
                DownloadsDefaultTopBar(
                    hasDownloads = hasDownloads,
                    hasFailedDownloads = hasFailedDownloads,
                    hasActiveDownloads = hasVisibleActiveDownloads,
                    searchActive = searchActive,
                    searchQuery = inputSearchQuery,
                    isArchived = isArchived,
                    gridLayoutEnabled = downloadsData?.gridLayoutEnabled ?: false,
                    searchFocusRequester = searchFocusRequester,
                    onSearchActiveChange = { searchActive = it },
                    onSearchQueryChange = onUpdateSearchQuery,
                    onNavigateBack = onNavigateBack,
                    onNavigateToArchived = onNavigateToArchived,
                    onNavigateToSettings = onNavigateToSettings,
                    onSelectAll = { selection.selectedIds = allIds },
                    onScrollToTop = onScrollToTop,
                    onRetryFailed = onRetryFailed,
                    onStopAllDownloads = onStopAllDownloads,
                    onToggleGridLayout = onToggleGridLayout,
                )
            }
        },
        snackbarHost = {
            SnackbarHost(snackbarHostState) { snackbarData ->
                Snackbar(
                    snackbarData = snackbarData,
                    containerColor = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                    actionColor = MaterialTheme.colorScheme.inversePrimary,
                    dismissActionContentColor = MaterialTheme.colorScheme.inverseOnSurface,
                )
            }
        },
    ) { contentPadding ->
        Surface(
            modifier = Modifier
                .padding(contentPadding)
                .fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            when (uiState) {
                is DownloadsUiState.Loading -> {
                    LoadingState(
                        modifier = Modifier.fillMaxSize(),
                        alignment = Alignment.Center,
                    )
                }

                is DownloadsUiState.Data -> {
                    with(uiState.data) {
                        val visibleUpdate = availableUpdate?.takeIf {
                            !it.localFilePath.isNullOrBlank()
                        }
                        var bannerHeightPx by remember { mutableIntStateOf(0) }
                        Box(modifier = initialDrawModifier.fillMaxSize()) {
                            DownloadsContent(
                                items = downloads,
                                sharedDownloadId = sharedDownloadId.takeIf {
                                    searchQuery.isBlank() && inputSearchQuery.isBlank()
                                },
                                onSharedDownloadShown = onSharedDownloadShown,
                                selectedIds = selection.selectedIds,
                                dismissingIds = selection.dismissingIds,
                                archivingIds = selection.archivingIds,
                                pendingDeleteIds = pendingDeleteIds,
                                archived = isArchived,
                                leftSwipeAction = leftSwipeAction,
                                rightSwipeAction = rightSwipeAction,
                                topContentPadding = if (visibleUpdate != null) {
                                    with(density) { bannerHeightPx.toDp() } + dimens.spacingSmall
                                } else {
                                    dimens.zero
                                },
                                searchQuery = searchQuery,
                                gridLayoutEnabled = gridLayoutEnabled,
                                lazyGridState = lazyGridState,
                                onItemClick = { item ->
                                    if (pendingDeleteIds.isNotEmpty()) {
                                        onRequestDeletePendingDownloadsImmediate()
                                    }
                                    keyboardController?.hide()
                                    onNavigateToDownload(item)
                                },
                                onPauseResume = { item ->
                                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                    if (item.status.isActive) {
                                        onStopDownload(item.id)
                                    } else {
                                        onRetryDownload(item.id)
                                    }
                                },
                                onSelectionChange = {
                                    selection.selectedIds = it
                                },
                                onBulkDismissAnimationFinished = { itemId ->
                                    selection.finishDismiss(itemId)
                                    onMarkDownloadsPendingDelete(setOf(itemId), true)
                                },
                                onBulkArchiveAnimationFinished = { itemId ->
                                    selection.finishArchive(itemId)
                                    onUpdateDownloadsArchived(setOf(itemId), !isArchived)
                                },
                                onToggleSeen = { itemId ->
                                    onToggleDownloadsSeen(setOf(itemId))
                                },
                                onMarkPendingDelete = { ids ->
                                    onMarkDownloadsPendingDelete(ids, true)
                                },
                            )
                            visibleUpdate?.let { update ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onSizeChanged { bannerHeightPx = it.height },
                                ) {
                                    Spacer(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(dimens.radiusLarge)
                                            .background(MaterialTheme.colorScheme.background),
                                    )
                                    AvailableUpdateBanner(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(
                                                start = dimens.spacingMediumAlt,
                                                end = dimens.spacingMediumAlt,
                                            ),
                                        tag = update.tag,
                                        localFilePath = update.localFilePath,
                                        onClick = { onInstallAvailableUpdate() },
                                    )
                                }
                            }
                        }
                    }
                }

                is DownloadsUiState.Error -> DownloadsError()
            }
        }
    }
}

@Composable
private fun DownloadsError(
    modifier: Modifier = Modifier,
) {
    ErrorState(
        modifier = modifier.fillMaxSize(),
        alignment = Alignment.Center,
        text = stringResource(R.string.error_failed_to_load_downloads),
    )
}

@Composable
internal fun Modifier.ensureInitialDraw(
    source: StateFlow<DownloadsUiState>,
    recomposeScope: RecomposeScope,
    loading: Boolean,
): Modifier {
    val view = LocalView.current
    val stillLoading = rememberUpdatedState(loading)
    val initialDraw = remember(source) { CompletableDeferred<Unit>() }

    LifecycleResumeEffect(source, view) {
        val recovery = lifecycleScope.launch {
            if (initialDraw.isCompleted) return@launch
            source.first { it is DownloadsUiState.Data }
            withTimeoutOrNull(INITIAL_DRAW_TIMEOUT_MILLIS.milliseconds) {
                initialDraw.await()
            }
            if (initialDraw.isCompleted) return@launch
            if (stillLoading.value) {
                recomposeScope.invalidate()
            }
            view.forceLayout()
            view.parent?.requestLayout()
            view.postInvalidateOnAnimation()
        }
        onPauseOrDispose { recovery.cancel() }
    }

    return drawWithContent {
        drawContent()
        if (!initialDraw.isCompleted) initialDraw.complete(Unit)
    }
}
