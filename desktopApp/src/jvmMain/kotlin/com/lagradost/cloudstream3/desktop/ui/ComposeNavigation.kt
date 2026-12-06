package com.lagradost.cloudstream3.desktop.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.WindowScope
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.desktop.debug.DesktopDebugLog
import com.lagradost.cloudstream3.desktop.profile.Profiles
import com.lagradost.cloudstream3.desktop.ui.profile.ParentalGate
import com.lagradost.cloudstream3.desktop.ui.profile.ProfileSelectScreen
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
    /** [initialQuery] pre-fills the box and runs the search, e.g. from a Plan to Watch item. */
    data class Search(val initialQuery: String? = null) : Screen()
    object Library : Screen()
    object Downloads : Screen()
    object Settings : Screen()
    object Extensions : Screen()
    object Profile : Screen()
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

    // Screens we came from. Back returns to the most recent one, so it always goes to the previous screen.
    private val backStack = ArrayDeque<Screen>()

    fun navigate(screen: Screen) {
        if (screen != currentScreen) {
            backStack.addLast(currentScreen)
            if (backStack.size > MAX_BACK_STACK) backStack.removeFirst()
        }
        currentScreen = screen
        DesktopDebugLog.currentScreen = screenLabel(screen)
        DesktopDebugLog.selection("navigate -> ${DesktopDebugLog.currentScreen}")
    }

    fun goBack() {
        currentScreen = backStack.removeLastOrNull() ?: Screen.Home
        DesktopDebugLog.currentScreen = screenLabel(currentScreen)
        DesktopDebugLog.selection("back -> ${DesktopDebugLog.currentScreen}")
    }

    private companion object {
        const val MAX_BACK_STACK = 50
    }

    private fun screenLabel(screen: Screen): String = when (screen) {
        is Screen.Home -> "Home"
        is Screen.Search -> "Search"
        is Screen.Library -> "Library"
        is Screen.Downloads -> "Downloads"
        is Screen.Settings -> "Settings"
        is Screen.Extensions -> "Extensions"
        is Screen.Profile -> "Profile"
        is Screen.Details -> "Details"
        is Screen.Links -> "Links"
        is Screen.Player -> "Player"
    }
}

@Composable
fun WindowScope.CloudstreamApp() {
    val activeProfile by Profiles.manager.active.collectAsState()

    AppWindowFrame {
        val profile = activeProfile
        if (profile == null) {
            ProfileSelectScreen()
        } else {
            // New profile id = fresh navigation and remembered screen state, so nothing from
            // the previous profile (search text, scroll, loaded rows) survives a switch.
            key(profile.id) {
                val navController = remember { NavController() }
                ProfileContent(navController)
            }
        }
    }
}

@Composable
private fun WindowScope.ProfileContent(navController: NavController) {
    when (val screen = navController.currentScreen) {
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
            ComposeSearchScreen(navController, screen.initialQuery)
        }
        is Screen.Library -> DesktopAppShell(navController) {
            ComposeLibraryScreen(navController)
        }
        is Screen.Downloads -> DesktopAppShell(navController) {
            ComposeDownloadsScreen(navController)
        }
        is Screen.Settings -> DesktopAppShell(navController) {
            ParentalGate("Settings") { ComposeSettingsScreen(navController) }
        }
        is Screen.Extensions -> DesktopAppShell(navController) {
            ParentalGate("Extensions") { ComposeExtensionScreen(navController) }
        }
        is Screen.Profile -> DesktopAppShell(navController) {
            ParentalGate("Switching profiles") {
                ProfileSelectScreen(
                    onBack = { navController.navigate(Screen.Home) },
                    onOpenSettings = { navController.navigate(Screen.Settings) },
                )
            }
        }
    }
}
