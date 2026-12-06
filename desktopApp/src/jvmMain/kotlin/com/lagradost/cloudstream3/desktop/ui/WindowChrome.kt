package com.lagradost.cloudstream3.desktop.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream3.desktop.debug.DesktopDebugLog
import com.lagradost.cloudstream3.desktop.platform.PlatformPaths
import java.awt.Color as AwtColor

/**
 * Window chrome for Enzone Desktop.
 *
 * On macOS we keep a **decorated** NSWindow so AppKit draws the real traffic lights
 * via `standardWindowButton(.closeButton / .miniaturizeButton / .zoomButton)`.
 * Full-window content + transparent title bar lets the app canvas extend under them.
 */
object WindowChrome {
    val isMacOs: Boolean
        get() = PlatformPaths.currentOS == PlatformPaths.OS.MACOS

    /** Floating left dock width (icon column + glass padding). */
    val dockWidth: Dp = 60.dp

    /** Horizontal padding around the dock inside its reserved column. */
    val dockOuterPadding: Dp = 14.dp

    /** Full left gutter reserved for the dock — content never draws here. */
    val dockClearance: Dp = dockWidth + dockOuterPadding * 2

    /** Keep for screens that still clear the left dock overlay. */
    val sidebarWidth: Dp = dockClearance

    /**
     * Top inset so content / drag regions clear the native traffic lights
     * when using full-window content.
     */
    val titleBarSafeTop: Dp = 28.dp

    val titleBarDragHeight: Dp = 52.dp

    fun prepareTransparentWindow(window: ComposeWindow) {
        try {
            if (isMacOs) {
                applyNativeMacTitleBar(window)
                DesktopWindowController.enableMacFullscreenCapability(window)
                MacVibrancy.uninstall(window)
                MacWindowDrag.enable(window)
            } else {
                window.background = AwtColor.BLACK
                window.rootPane.background = AwtColor.BLACK
                window.contentPane.background = AwtColor.BLACK
            }
        } catch (t: Throwable) {
            println("Failed to prepare window chrome: ${t.message}")
        }
    }

    /**
     * Content under a transparent title bar; AppKit still owns the traffic lights.
     * Equivalent to embedding `NSWindow.standardWindowButton` in the top-left.
     */
    fun applyNativeMacTitleBar(window: ComposeWindow) {
        val root = window.rootPane
        root.putClientProperty("apple.awt.fullWindowContent", true)
        root.putClientProperty("apple.awt.transparentTitleBar", true)
        root.putClientProperty("apple.awt.windowTitleVisible", false)
        root.putClientProperty("apple.awt.fullscreenable", true)
        try {
            root.putClientProperty("apple.awt.windowAppearance", "NSAppearanceNameDarkAqua")
        } catch (_: Throwable) {
        }
        // Solid black under the title bar so the lights sit on a dark surface.
        window.background = AwtColor.BLACK
        root.background = AwtColor.BLACK
        window.contentPane.background = AwtColor.BLACK
        DesktopDebugLog.info("window", "native macOS title bar + traffic lights enabled")
    }
}

@Composable
fun ApplySeamlessWindowChrome(window: ComposeWindow) {
    LaunchedEffect(window) {
        WindowChrome.prepareTransparentWindow(window)
        WindowAppearance.applyTo(window)
        if (WindowChrome.isMacOs) {
            MacVibrancy.uninstall(window)
            MacWindowDrag.enable(window)
        }
    }
}
