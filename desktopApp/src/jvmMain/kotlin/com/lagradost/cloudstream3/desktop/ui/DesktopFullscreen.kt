package com.lagradost.cloudstream3.desktop.ui

import com.lagradost.cloudstream3.desktop.debug.DesktopDebugLog
import com.lagradost.cloudstream3.desktop.platform.PlatformPaths
import java.awt.Frame
import java.awt.GraphicsEnvironment
import java.awt.Rectangle

/**
 * Fullscreen entry for traffic lights + player.
 *
 * macOS decorated: [WindowPlacement.Fullscreen] via [MacNativeFullscreen] (real Spaces FS).
 * macOS undecorated fallback: point-bounds fill.
 * Exclusive [java.awt.GraphicsDevice.setFullScreenWindow] clips the video to the top half on Retina.
 */
object DesktopFullscreen {
    private var savedBounds: Rectangle? = null
    private var savedAlwaysOnTop: Boolean = false
    @Volatile
    private var maximizeActive: Boolean = false

    fun isActive(): Boolean =
        DesktopWindowController.isNativeFullscreen() || maximizeActive

    fun isActive(window: Frame): Boolean = isActive()

    fun enter(window: Frame) {
        if (isActive()) return
        DesktopDebugLog.info("fullscreen", "enter requested bounds=${window.bounds}")
        try {
            // Do not touch GraphicsDevice.fullScreenWindow — that path aborts on macOS.
            MacNativeFullscreen.forceClearAll()
            window.isAlwaysOnTop = false

            if (PlatformPaths.currentOS == PlatformPaths.OS.MACOS) {
                DesktopWindowController.enterNativeFullscreen()
                if (DesktopWindowController.isNativeFullscreen()) {
                    DesktopDebugLog.info("fullscreen", "enter ok mode=point_bounds")
                    return
                }
                DesktopDebugLog.warn("fullscreen", "point-bounds enter missed — falling back")
            }

            savedBounds = Rectangle(window.bounds)
            savedAlwaysOnTop = window.isAlwaysOnTop
            window.extendedState = Frame.NORMAL
            val full = MacNativeFullscreen.displayPointBounds(window)
            window.bounds = Rectangle(full)
            window.toFront()
            maximizeActive = true
            DesktopDebugLog.info("fullscreen", "enter ok mode=display_bounds bounds=${window.bounds}")
        } catch (t: Throwable) {
            DesktopDebugLog.error("fullscreen", "enter failed: ${t.message}", t)
            maximizeActive = false
        }
    }

    fun exit(window: Frame) {
        DesktopDebugLog.info("fullscreen", "exit requested")
        try {
            if (DesktopWindowController.isNativeFullscreen()) {
                DesktopWindowController.exitNativeFullscreen()
            }
            MacNativeFullscreen.forceClearAll()
            if (maximizeActive || savedBounds != null) {
                val restore = savedBounds
                if (restore != null) {
                    window.extendedState = Frame.NORMAL
                    window.bounds = restore
                }
                window.isAlwaysOnTop = savedAlwaysOnTop
            }
            DesktopDebugLog.info("fullscreen", "exit ok")
        } catch (t: Throwable) {
            DesktopDebugLog.error("fullscreen", "exit failed: ${t.message}", t)
        } finally {
            savedBounds = null
            maximizeActive = false
        }
    }

    fun toggle(window: Frame): Boolean {
        return if (isActive(window)) {
            exit(window)
            false
        } else {
            enter(window)
            true
        }
    }

    fun forceUnlock(window: Frame?) {
        MacNativeFullscreen.forceClearAll()
        runCatching { DesktopWindowController.exitNativeFullscreen() }
        runCatching {
            DesktopWindowController.windowState?.placement =
                androidx.compose.ui.window.WindowPlacement.Floating
        }
        if (window != null) {
            runCatching {
                window.isAlwaysOnTop = false
                window.extendedState = Frame.NORMAL
                if (savedBounds != null) {
                    window.bounds = savedBounds!!
                } else if (maximizeActive) {
                    val usable = GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
                    window.setSize((usable.width * 0.7).toInt(), (usable.height * 0.7).toInt())
                    window.setLocationRelativeTo(null)
                }
            }
        }
        savedBounds = null
        maximizeActive = false
    }
}
