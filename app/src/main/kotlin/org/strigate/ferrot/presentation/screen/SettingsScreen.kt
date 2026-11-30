package org.strigate.ferrot.presentation.screen

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import org.strigate.ferrot.R
import org.strigate.ferrot.presentation.Screen
import org.strigate.ferrot.presentation.component.BackTopAppBar
import org.strigate.ferrot.presentation.component.state.ErrorState
import org.strigate.ferrot.presentation.component.state.LoadingState
import org.strigate.ferrot.presentation.model.DownloadSwipeActionUiData
import org.strigate.ferrot.presentation.model.SettingsUiData
import org.strigate.ferrot.presentation.state.SettingsUiState
import org.strigate.ferrot.presentation.viewmodel.SettingsViewModel
import org.strigate.refinery.component.settings.DropdownSetting
import org.strigate.refinery.component.settings.IconAlignedSettingsSectionDivider
import org.strigate.refinery.component.settings.SettingsSection
import org.strigate.refinery.component.settings.SettingsSectionDivider
import org.strigate.refinery.component.settings.SwitchSetting
import org.strigate.refinery.component.settings.TextNavigateSetting
import org.strigate.refinery.theme.LocalRefineryDimens

@Composable
fun SettingsScreen(
    navController: NavController,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.logShown()
    }

    SettingsScreenContent(
        uiState = uiState,
        onBackClick = { backDispatcher?.onBackPressed() },
        onSetWifiOnlyDownloadsEnabled = viewModel::setWifiOnlyDownloadsEnabled,
        onSetAutomaticDuplicateDownloadDeletionEnabled = viewModel::setAutomaticDuplicateDownloadDeletionEnabled,
        onSetKeepScreenAwakeEnabled = viewModel::setKeepScreenAwakeEnabled,
        onSetCookiesEnabled = viewModel::setCookiesEnabled,
        onSetLeftSwipeAction = viewModel::setLeftSwipeAction,
        onSetRightSwipeAction = viewModel::setRightSwipeAction,
        onNavigateToCookies = { navController.navigate(Screen.Cookies.route) },
        onNavigateToUpdates = { navController.navigate(Screen.Updates.route) },
        onNavigateToAdvanced = { navController.navigate(Screen.Advanced.route) },
        onNavigateToAbout = { navController.navigate(Screen.About.route) },
        modifier = modifier,
    )
}

@Composable
internal fun SettingsScreenContent(
    uiState: SettingsUiState,
    onBackClick: () -> Unit,
    onSetWifiOnlyDownloadsEnabled: (Boolean) -> Unit,
    onSetAutomaticDuplicateDownloadDeletionEnabled: (Boolean) -> Unit,
    onSetKeepScreenAwakeEnabled: (Boolean) -> Unit,
    onSetCookiesEnabled: (Boolean) -> Unit,
    onSetLeftSwipeAction: (DownloadSwipeActionUiData) -> Unit,
    onSetRightSwipeAction: (DownloadSwipeActionUiData) -> Unit,
    onNavigateToCookies: () -> Unit,
    onNavigateToUpdates: () -> Unit,
    onNavigateToAdvanced: () -> Unit,
    onNavigateToAbout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            BackTopAppBar(
                title = stringResource(R.string.screen_title_settings),
                onBackClick = onBackClick,
            )
        },
        content = { contentPadding ->
            Surface(
                modifier = Modifier.padding(contentPadding),
                color = MaterialTheme.colorScheme.background,
            ) {
                when (val state = uiState) {
                    is SettingsUiState.Loading -> {
                        LoadingState(
                            modifier = Modifier.fillMaxSize(),
                            alignment = Alignment.Center,
                        )
                    }

                    is SettingsUiState.Data -> {
                        SettingsContent(
                            data = state.data,
                            onSetWifiOnlyDownloadsEnabled = onSetWifiOnlyDownloadsEnabled,
                            onSetAutomaticDuplicateDownloadDeletionEnabled = onSetAutomaticDuplicateDownloadDeletionEnabled,
                            onSetKeepScreenAwakeEnabled = onSetKeepScreenAwakeEnabled,
                            onSetCookiesEnabled = onSetCookiesEnabled,
                            onSetLeftSwipeAction = onSetLeftSwipeAction,
                            onSetRightSwipeAction = onSetRightSwipeAction,
                            onNavigateToCookies = onNavigateToCookies,
                            onNavigateToUpdates = onNavigateToUpdates,
                            onNavigateToAdvanced = onNavigateToAdvanced,
                            onNavigateToAbout = onNavigateToAbout,
                        )
                    }

                    is SettingsUiState.Error -> SettingsError()
                }
            }
        },
    )
}

@Composable
private fun SettingsError(
    modifier: Modifier = Modifier,
) {
    ErrorState(
        modifier = modifier.fillMaxSize(),
        alignment = Alignment.Center,
        text = stringResource(R.string.error_failed_to_load_settings),
    )
}

@Composable
private fun SettingsContent(
    data: SettingsUiData,
    onSetWifiOnlyDownloadsEnabled: (Boolean) -> Unit,
    onSetAutomaticDuplicateDownloadDeletionEnabled: (Boolean) -> Unit,
    onSetKeepScreenAwakeEnabled: (Boolean) -> Unit,
    onSetCookiesEnabled: (Boolean) -> Unit,
    onSetLeftSwipeAction: (DownloadSwipeActionUiData) -> Unit,
    onSetRightSwipeAction: (DownloadSwipeActionUiData) -> Unit,
    onNavigateToCookies: () -> Unit,
    onNavigateToUpdates: () -> Unit,
    onNavigateToAdvanced: () -> Unit,
    onNavigateToAbout: () -> Unit,
) {
    val refineryDimens = LocalRefineryDimens.current

    Column(
        modifier = Modifier
            .padding(horizontal = refineryDimens.spacingMediumAlt)
            .verticalScroll(rememberScrollState()),
    ) {
        SettingsSection(
            icon = Icons.Outlined.Download,
            title = stringResource(id = R.string.settings_section_downloads),
        ) {
            SwitchSetting(
                text = stringResource(id = R.string.settings_title_download_wifi_only),
                description = stringResource(id = R.string.settings_description_download_wifi_only),
                checked = data.wifiOnlyDownloadsEnabled,
                onCheckedChange = onSetWifiOnlyDownloadsEnabled,
            )
            SettingsSectionDivider()
            SwitchSetting(
                text = stringResource(id = R.string.settings_title_automatic_duplicate_deletion),
                description = stringResource(id = R.string.settings_description_automatic_duplicate_deletion),
                checked = data.automaticDuplicateDownloadDeletionEnabled,
                onCheckedChange = onSetAutomaticDuplicateDownloadDeletionEnabled,
            )
            SettingsSectionDivider()
            SwitchSetting(
                text = stringResource(R.string.settings_title_keep_screen_awake),
                extraBottomPadding = refineryDimens.spacingXSmall,
                description = stringResource(R.string.settings_description_keep_screen_awake),
                checked = data.keepScreenAwakeEnabled,
                onCheckedChange = onSetKeepScreenAwakeEnabled,
            )
        }
        Spacer(modifier = Modifier.height(refineryDimens.spacingSmall))
        SettingsSection(
            icon = Icons.Outlined.Cookie,
            title = stringResource(id = R.string.settings_section_cookies),
        ) {
            SwitchSetting(
                text = stringResource(id = R.string.settings_title_use_cookies),
                description = stringResource(id = R.string.settings_description_use_cookies),
                checked = data.cookiesEnabled,
                onCheckedChange = onSetCookiesEnabled,
            )
            SettingsSectionDivider()
            TextNavigateSetting(
                text = stringResource(R.string.settings_navigate_title_manage_cookies),
                extraBottomPadding = refineryDimens.spacingXSmall,
                description = stringResource(R.string.settings_description_manage_cookies),
            ) {
                onNavigateToCookies()
            }
        }
        Spacer(modifier = Modifier.height(refineryDimens.spacingSmall))
        SwipeActionSettings(
            leftSwipeAction = data.leftSwipeAction,
            rightSwipeAction = data.rightSwipeAction,
            onSetLeftSwipeAction = onSetLeftSwipeAction,
            onSetRightSwipeAction = onSetRightSwipeAction,
        )
        Spacer(modifier = Modifier.height(refineryDimens.spacingSmall))
        SettingsSection {
            TextNavigateSetting(
                icon = Icons.Outlined.SystemUpdate,
                extraTopPadding = refineryDimens.spacingXSmall,
                text = stringResource(R.string.settings_navigate_title_updates),
                onClick = onNavigateToUpdates,
            )
            IconAlignedSettingsSectionDivider()
            TextNavigateSetting(
                icon = Icons.Outlined.Tune,
                text = stringResource(R.string.settings_navigate_title_advanced),
                onClick = onNavigateToAdvanced,
            )
            IconAlignedSettingsSectionDivider()
            TextNavigateSetting(
                icon = Icons.Outlined.Info,
                extraBottomPadding = refineryDimens.spacingXSmall,
                text = stringResource(R.string.settings_navigate_title_about),
                onClick = onNavigateToAbout,
            )
        }
        Spacer(modifier = Modifier.height(refineryDimens.spacingMedium))
    }
}

@Composable
private fun SwipeActionSettings(
    leftSwipeAction: DownloadSwipeActionUiData,
    rightSwipeAction: DownloadSwipeActionUiData,
    onSetLeftSwipeAction: (DownloadSwipeActionUiData) -> Unit,
    onSetRightSwipeAction: (DownloadSwipeActionUiData) -> Unit,
) {
    val refineryDimens = LocalRefineryDimens.current
    SettingsSection(
        icon = Icons.Outlined.SwapHoriz,
        title = stringResource(id = R.string.settings_section_swipe_actions),
    ) {
        DropdownSetting(
            text = stringResource(R.string.settings_title_swipe_left),
            description = stringResource(R.string.settings_description_swipe_left),
            selectedOption = leftSwipeAction,
            options = DownloadSwipeActionUiData.entries,
            optionText = { option -> swipeActionLabel(option) },
            onOptionSelected = onSetLeftSwipeAction,
        )
        SettingsSectionDivider()
        DropdownSetting(
            text = stringResource(R.string.settings_title_swipe_right),
            extraBottomPadding = refineryDimens.spacingXSmall,
            description = stringResource(R.string.settings_description_swipe_right),
            selectedOption = rightSwipeAction,
            options = DownloadSwipeActionUiData.entries,
            optionText = { option -> swipeActionLabel(option) },
            onOptionSelected = onSetRightSwipeAction,
        )
    }
}

@Composable
private fun swipeActionLabel(action: DownloadSwipeActionUiData): String {
    return stringResource(
        when (action) {
            DownloadSwipeActionUiData.NONE -> R.string.settings_value_swipe_action_none
            DownloadSwipeActionUiData.ARCHIVE -> R.string.settings_value_swipe_action_archive
            DownloadSwipeActionUiData.SEEN -> R.string.settings_value_swipe_action_seen
            DownloadSwipeActionUiData.DELETE -> R.string.settings_value_swipe_action_delete
        },
    )
}
