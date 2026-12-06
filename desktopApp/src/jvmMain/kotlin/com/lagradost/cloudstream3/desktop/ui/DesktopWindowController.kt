package com.lagradost.cloudstream3.desktop.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.window.WindowState
import com.lagradost.cloudstream3.desktop.debug.DesktopDebugLog
import com.lagradost.cloudstream3.desktop.platform.PlatformPaths
import java.awt.Window

/**
 * Holds Compose window references for chrome / player fullscreen.
 *
 * On macOS + undecorated windows, exclusive fullscreen clips video on Retina.
 * [MacNativeFullscreen] resizes to the display’s point bounds instead.
 */
object DesktopWindowController {
    var windowState by mutableStateOf<WindowState?>(null)
        private set

    var composeWindow by mutableStateOf<ComposeWindow?>(null)
        private set

    @Volatile
    private var pointBoundsFullscreen: Boolean = false

    fun attach(state: WindowState) {
        windowState = state
        DesktopDebugLog.info("window", "WindowState attached")
    }

    fun attachWindow(window: ComposeWindow) {
        composeWindow = window
        if (PlatformPaths.currentOS == PlatformPaths.OS.MACOS) {
            MacNativeFullscreen.prepare(window)
        }
        DesktopDebugLog.info("window", "ComposeWindow attached")
    }

    fun isNativeFullscreen(): Boolean {
        val window = composeWindow
        if (window != null && PlatformPaths.currentOS == PlatformPaths.OS.MACOS) {
            val live = MacNativeFullscreen.isFullscreen(window)
            pointBoundsFullscreen = live
            return live
        }
        return pointBoundsFullscreen
    }

    fun enterNativeFullscreen() {
        val window = composeWindow
        if (window != null && PlatformPaths.currentOS == PlatformPaths.OS.MACOS) {
            DesktopDebugLog.info("window", "point-bounds fullscreen enter")
            pointBoundsFullscreen = MacNativeFullscreen.enter(window)
            DesktopDebugLog.info("window", "point-bounds enter result=$pointBoundsFullscreen")
            return
        }
        DesktopDebugLog.warn("window", "enterNativeFullscreen: no ComposeWindow / not macOS")
    }

    fun exitNativeFullscreen() {
        val window = composeWindow
        if (window != null && PlatformPaths.currentOS == PlatformPaths.OS.MACOS) {
            DesktopDebugLog.info("window", "point-bounds fullscreen exit")
            MacNativeFullscreen.exit(window)
            pointBoundsFullscreen = false
            return
        }
        pointBoundsFullscreen = false
    }

    fun toggleNativeFullscreen(): Boolean {
        return if (isNativeFullscreen()) {
            exitNativeFullscreen()
            false
        } else {
            enterNativeFullscreen()
            isNativeFullscreen()
        }
    }

    fun enableMacFullscreenCapability(window: Window) {
        val compose = window as? ComposeWindow ?: composeWindow ?: return
        attachWindow(compose)
        MacNativeFullscreen.prepare(compose)
    }
}
