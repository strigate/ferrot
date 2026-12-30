package org.strigate.ferrot.presentation

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import org.strigate.ferrot.presentation.screen.AdvancedSettingsScreen
import org.strigate.ferrot.presentation.screen.CookiesScreen
import org.strigate.ferrot.presentation.screen.SettingsScreen
import org.strigate.ferrot.presentation.screen.UpdatesScreen
import org.strigate.ferrot.presentation.screen.about.AboutScreen
import org.strigate.ferrot.presentation.screen.download.DownloadScreen
import org.strigate.ferrot.presentation.screen.downloads.DownloadsScreen
import org.strigate.ferrot.presentation.screen.getcookies.GetCookiesScreen

@Composable
fun MainNavHost(
    navController: NavHostController,
    sharedDownloadId: Long?,
    onSharedDownloadShown: (Long) -> Unit,
) {
    NavHost(
        navController = navController,
        startDestination = Screen.Downloads.route,
        enterTransition = {
            fadeIn(TweenSpec(easing = LinearEasing))
        },
        exitTransition = {
            fadeOut(TweenSpec(easing = LinearEasing))
        },
        predictivePopEnterTransition = {
            fadeIn(TweenSpec(easing = LinearEasing))
        },
        predictivePopExitTransition = {
            fadeOut(TweenSpec(easing = LinearEasing))
        },
    ) {
        composable(
            route = Screen.Downloads.route,
            arguments = listOf(
                navArgument(Screen.ARG_ARCHIVED) {
                    type = NavType.BoolType
                    defaultValue = false
                },
            ),
        ) {
            DownloadsScreen(
                navController = navController,
                sharedDownloadId = sharedDownloadId,
                onSharedDownloadShown = onSharedDownloadShown,
            )
        }
        composable(
            route = Screen.Archived.route,
            arguments = listOf(
                navArgument(Screen.ARG_ARCHIVED) {
                    type = NavType.BoolType
                    defaultValue = true
                },
            ),
        ) {
            DownloadsScreen(
                navController = navController,
            )
        }
        composable(
            route = Screen.Download.route,
            arguments = listOf(
                navArgument(Screen.Download.ARG_DOWNLOAD_ID) {
                    type = NavType.LongType
                },
                navArgument(Screen.ARG_ARCHIVED) {
                    type = NavType.BoolType
                    defaultValue = false
                },
            ),
        ) {
            DownloadScreen(
                navController = navController,
            )
        }
        composable(Screen.Settings.route) {
            SettingsScreen(
                navController = navController,
            )
        }
        composable(Screen.Cookies.route) {
            CookiesScreen(
                navController = navController,
            )
        }
        composable(Screen.GetCookies.route) {
            GetCookiesScreen(
                navController = navController,
            )
        }
        composable(Screen.Updates.route) {
            UpdatesScreen()
        }
        composable(Screen.Advanced.route) {
            AdvancedSettingsScreen()
        }
        composable(Screen.About.route) {
            AboutScreen()
        }
    }
}

sealed class Screen(val route: String) {
    companion object {
        const val ARG_ARCHIVED = "archived"
    }

    data object Downloads : Screen("downloads")
    data object Archived : Screen("archived")
    data object Download : Screen("download/{downloadId}?archived={archived}") {
        const val ARG_DOWNLOAD_ID = "downloadId"
        fun route(id: Long, archived: Boolean = false) = "download/$id?archived=$archived"
    }

    data object Settings : Screen("settings")
    data object Cookies : Screen("cookies")
    data object GetCookies : Screen("cookies/get")
    data object Updates : Screen("updates")
    data object Advanced : Screen("advanced")
    data object About : Screen("about")
}
