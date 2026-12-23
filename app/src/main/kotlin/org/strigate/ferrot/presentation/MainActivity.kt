package org.strigate.ferrot.presentation

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.rememberNavController
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import org.strigate.ferrot.R
import org.strigate.ferrot.app.Constants.Action.ACTION_INSTALL_AVAILABLE_UPDATE
import org.strigate.ferrot.app.Constants.Action.ACTION_NAVIGATE_DOWNLOAD
import org.strigate.ferrot.app.Constants.Action.ACTION_NAVIGATE_DOWNLOADS
import org.strigate.ferrot.app.Constants.Action.ACTION_START_DOWNLOAD_FROM_SHARE
import org.strigate.ferrot.app.Constants.Extras.EXTRA_ACTION
import org.strigate.ferrot.app.Constants.Extras.EXTRA_AVAILABLE_UPDATE_APK_FILE_PATH
import org.strigate.ferrot.app.Constants.Extras.EXTRA_DOWNLOAD_ID
import org.strigate.ferrot.app.Constants.Extras.EXTRA_SHARED_URL
import org.strigate.ferrot.app.Constants.Extras.EXTRA_SHARED_URL_UID
import org.strigate.ferrot.app.Constants.LOG_TAG
import org.strigate.ferrot.app.ShareIntentParser
import org.strigate.ferrot.app.di.module.IoDispatcher
import org.strigate.ferrot.extensions.toast
import org.strigate.ferrot.helper.InstallHelper
import org.strigate.ferrot.presentation.local.LocalIoDispatcher
import org.strigate.ferrot.presentation.theme.Dimens
import org.strigate.ferrot.presentation.theme.LocalDimens
import org.strigate.ferrot.util.isAtLeastTiramisu
import org.strigate.refinery.theme.RefineryTheme
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    @IoDispatcher
    lateinit var ioDispatcher: CoroutineDispatcher

    private val viewModel: MainViewModel by viewModels()

    private val notificationsPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { _ -> }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) {
            return
        }
        if (Intent.ACTION_APPLICATION_PREFERENCES == intent.action) {
            viewModel.navigateTo(
                route = Screen.Settings.route,
                popUpToRoute = Screen.Downloads.route,
            )
            return
        }
        when (intent.getStringExtra(EXTRA_ACTION)) {
            ACTION_START_DOWNLOAD_FROM_SHARE -> {
                val sharedUrlUid = intent.getStringExtra(EXTRA_SHARED_URL_UID)
                val sharedUrl = intent.getStringExtra(EXTRA_SHARED_URL)
                    ?.let(ShareIntentParser::normalizeHttpUrl)

                if (sharedUrl == null || sharedUrlUid.isNullOrBlank()) {
                    toast(R.string.toast_share_no_url, true)
                    return
                }
                if (!markShareHandled(sharedUrlUid)) {
                    return
                }
                viewModel.startDownload(sharedUrl)
                viewModel.navigateTo(
                    route = Screen.Downloads.route,
                    popUpToRoute = Screen.Downloads.route,
                )
                return
            }

            ACTION_NAVIGATE_DOWNLOAD -> {
                val downloadIdAsString = intent.getStringExtra(EXTRA_DOWNLOAD_ID)
                val downloadId = downloadIdAsString?.toLongOrNull()
                if (downloadId != null && downloadId > 0) {
                    viewModel.navigateToDownload(downloadId)
                    return
                }
            }

            ACTION_NAVIGATE_DOWNLOADS -> {
                viewModel.navigateTo(
                    route = Screen.Downloads.route,
                    popUpToRoute = Screen.Downloads.route,
                )
                return
            }

            ACTION_INSTALL_AVAILABLE_UPDATE -> {
                val apkFilePath = intent.getStringExtra(EXTRA_AVAILABLE_UPDATE_APK_FILE_PATH)
                InstallHelper.requestInstallApkIfExists(this, apkFilePath)
                viewModel.navigateTo(
                    route = Screen.Downloads.route,
                    popUpToRoute = Screen.Downloads.route,
                )
                return
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            handleIntent(intent)
        }
        enableEdgeToEdge()
        setContent {
            RefineryTheme {
                CompositionLocalProvider(
                    LocalDimens provides Dimens(),
                    LocalIoDispatcher provides ioDispatcher,
                ) {
                    val navController = rememberNavController()
                    var permissionsRequested by rememberSaveable { mutableStateOf(false) }
                    val navigateRoute by viewModel
                        .navigateRoute
                        .collectAsStateWithLifecycle(initialValue = null)

                    LaunchedEffect(navigateRoute) {
                        val routeEvent =
                            navigateRoute as? NavigationEvent.Route ?: return@LaunchedEffect

                        val targetRoute = routeEvent.route
                        val popUpToRoute = routeEvent.popUpToRoute
                        val currentRoute = navController.currentDestination?.route
                        if (targetRoute == currentRoute) {
                            viewModel.resetNavigate()
                            return@LaunchedEffect
                        }
                        try {
                            navController.currentBackStackEntryFlow.first()
                            val resolvedPopUpToRoute = when {
                                popUpToRoute == null -> null
                                runCatching { navController.getBackStackEntry(popUpToRoute) }
                                    .isSuccess -> popUpToRoute

                                runCatching { navController.getBackStackEntry(Screen.Downloads.route) }
                                    .isSuccess -> Screen.Downloads.route

                                else -> null
                            }
                            navController.navigate(targetRoute) {
                                resolvedPopUpToRoute?.let { route ->
                                    popUpTo(route) {
                                        inclusive = targetRoute == route
                                        saveState = false
                                    }
                                }
                                launchSingleTop = true
                                restoreState = false
                            }
                        } catch (exception: CancellationException) {
                            throw exception
                        } catch (throwable: Throwable) {
                            Log.w(LOG_TAG, "Navigation failed: ${throwable.message}", throwable)
                        } finally {
                            viewModel.resetNavigate()
                        }
                    }
                    LaunchedEffect(Unit) {
                        if (!permissionsRequested) {
                            requestNotificationsPermissionsIfNeeded()
                            permissionsRequested = true
                        }
                    }
                    val sharedDownloadId by viewModel.sharedDownloadId.collectAsStateWithLifecycle()
                    MainNavHost(
                        navController = navController,
                        sharedDownloadId = sharedDownloadId,
                        onSharedDownloadShown = viewModel::consumeSharedDownload,
                    )
                }
            }
        }
    }

    fun requestNotificationsPermissionsIfNeeded() {
        if (!isAtLeastTiramisu()) {
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            notificationsPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun markShareHandled(uid: String): Boolean {
        if (handledShareUids.contains(uid)) {
            return false
        }
        if (handledShareUids.size >= MAX_HANDLED_SHARE_UIDS) {
            handledShareUids.iterator().next().let(handledShareUids::remove)
        }
        handledShareUids.add(uid)
        return true
    }

    companion object {
        private const val MAX_HANDLED_SHARE_UIDS = 64
        private val handledShareUids = LinkedHashSet<String>()
    }
}
