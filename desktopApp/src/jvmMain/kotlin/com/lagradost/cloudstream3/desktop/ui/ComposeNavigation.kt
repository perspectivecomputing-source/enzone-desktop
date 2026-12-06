package com.lagradost.cloudstream3.desktop.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.WindowScope
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.desktop.debug.DesktopDebugLog
import com.lagradost.cloudstream3.desktop.storage.WatchHistory
import com.lagradost.cloudstream3.desktop.ui.screens.ComposeDetailsScreen
import com.lagradost.cloudstream3.desktop.ui.screens.ComposeDownloadsScreen
import com.lagradost.cloudstream3.desktop.ui.screens.ComposeExtensionScreen
import com.lagradost.cloudstream3.desktop.ui.screens.ComposeHomeScreen
import com.lagradost.cloudstream3.desktop.ui.screens.ComposeLibraryScreen
import com.lagradost.cloudstream3.desktop.ui.screens.ComposeLinksScreen
import com.lagradost.cloudstream3.desktop.ui.screens.ComposePlayerScreen
import com.lagradost.cloudstream3.desktop.ui.screens.ComposeSearchScreen
import com.lagradost.cloudstream3.desktop.ui.screens.ComposeSettingsScreen

sealed class Screen {
    object Home : Screen()
    object Search : Screen()
    object Library : Screen()
    object Downloads : Screen()
    object Settings : Screen()
    object Extensions : Screen()
    data class Details(val provider: MainAPI, val url: String) : Screen()
    data class Links(val provider: MainAPI, val dataUrl: String, val history: WatchHistory) : Screen()
    /** Resolves streams then auto-plays the first available link; Source pill switches. */
    data class Player(
        val provider: MainAPI,
        val dataUrl: String,
        val history: WatchHistory,
    ) : Screen()
}

class NavController {
    var currentScreen: Screen by mutableStateOf(Screen.Home)

    fun navigate(screen: Screen) {
        currentScreen = screen
        DesktopDebugLog.currentScreen = screenLabel(screen)
        DesktopDebugLog.selection("navigate -> ${DesktopDebugLog.currentScreen}")
    }

    fun goBack() {
        currentScreen = when (val current = currentScreen) {
            is Screen.Details -> Screen.Home
            is Screen.Links -> Screen.Details(current.provider, current.history.showUrl)
            is Screen.Player -> Screen.Details(current.provider, current.history.showUrl)
            is Screen.Extensions -> Screen.Settings
            else -> Screen.Home
        }
        DesktopDebugLog.currentScreen = screenLabel(currentScreen)
        DesktopDebugLog.selection("back -> ${DesktopDebugLog.currentScreen}")
    }

    private fun screenLabel(screen: Screen): String = when (screen) {
        is Screen.Home -> "Home"
        is Screen.Search -> "Search"
        is Screen.Library -> "Library"
        is Screen.Downloads -> "Downloads"
        is Screen.Settings -> "Settings"
        is Screen.Extensions -> "Extensions"
        is Screen.Details -> "Details"
        is Screen.Links -> "Links"
        is Screen.Player -> "Player"
    }
}

@Composable
fun WindowScope.CloudstreamApp() {
    val navController = remember { NavController() }
    val screen = navController.currentScreen

    AppWindowFrame {
        when (screen) {
            is Screen.Details -> ComposeDetailsScreen(navController, screen.provider, screen.url)
            is Screen.Links -> ComposeLinksScreen(navController, screen.provider, screen.dataUrl, screen.history)
            is Screen.Player -> ComposePlayerScreen(
                navController = navController,
                provider = screen.provider,
                dataUrl = screen.dataUrl,
                history = screen.history,
            )
            is Screen.Home -> DesktopAppShell(navController, edgeToEdge = true) {
                ComposeHomeScreen(navController)
            }
            is Screen.Search -> DesktopAppShell(navController) {
                ComposeSearchScreen(navController)
            }
            is Screen.Library -> DesktopAppShell(navController) {
                ComposeLibraryScreen(navController)
            }
            is Screen.Downloads -> DesktopAppShell(navController) {
                ComposeDownloadsScreen(navController)
            }
            is Screen.Settings -> DesktopAppShell(navController) {
                ComposeSettingsScreen(navController)
            }
            is Screen.Extensions -> DesktopAppShell(navController) {
                ComposeExtensionScreen(navController)
            }
        }
    }
}
