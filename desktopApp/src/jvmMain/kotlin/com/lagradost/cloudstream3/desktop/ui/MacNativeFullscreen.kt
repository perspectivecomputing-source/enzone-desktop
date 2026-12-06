package com.lagradost.cloudstream3.desktop.ui

import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import com.lagradost.cloudstream3.desktop.debug.DesktopDebugLog
import java.awt.EventQueue
import java.awt.Frame
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.awt.Toolkit
import java.awt.Window
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import javax.swing.SwingUtilities

/**
 * Fullscreen for Compose windows on macOS.
 *
 * Decorated windows (`undecorated = false`): use [WindowPlacement.Fullscreen] so AppKit
 * enters a real Spaces fullscreen (menu bar hidden) — not a near-max floating resize.
 *
 * Undecorated fallback: stretch to the display’s point bounds. Do **not**:
 * - call [java.awt.GraphicsDevice.setFullScreenWindow] (Retina top-half clip + JVM abort)
 * - call NSWindow style/collection/movable APIs via JNA from AWT (SIGABRT in
 *   `_postWindowNeedsToResetDragMargins`)
 * - call `NSApplication.setPresentationOptions` via JNA (SIGABRT in menu-bar
 *   presentation when not on AppKit main; `dispatch_get_main_queue` is not dlsym-able)
 */
object MacNativeFullscreen {
    @Volatile
    private var filled: Boolean = false

    private var savedBounds: Rectangle? = null
    private var boundsBeforeMinimize: Rectangle? = null

    fun prepare(window: ComposeWindow) {
        runOnAwt {
            runCatching {
                window.isResizable = true
                if (window.windowListeners.none { it is RestoreOnDeiconify }) {
                    window.addWindowListener(RestoreOnDeiconify(window))
                }
                DesktopDebugLog.info("mac-fs", "prepared (placement + point-bounds)")
            }.onFailure {
                DesktopDebugLog.warn("mac-fs", "prepare failed: ${it.message}")
            }
        }
    }

    fun isFullscreen(window: ComposeWindow): Boolean {
        val placement = DesktopWindowController.windowState?.placement
        if (placement == WindowPlacement.Fullscreen) return true
        return filled
    }

    fun toggle(window: ComposeWindow): Boolean {
        return if (isFullscreen(window)) {
            exit(window)
            false
        } else {
            enter(window)
        }
    }

    fun enter(window: ComposeWindow): Boolean {
        if (isFullscreen(window)) return true
        val previous = Rectangle(window.bounds)
        savedBounds = previous
        filled = true
        runOnAwt {
            val state = DesktopWindowController.windowState
            if (state != null && !window.isUndecorated) {
                state.placement = WindowPlacement.Fullscreen
                window.toFront()
                DesktopDebugLog.info(
                    "mac-fs",
                    "enter WindowPlacement.Fullscreen (was $previous)"
                )
            } else {
                val full = displayPointBounds(window)
                applyFrame(window, full)
                window.toFront()
                DesktopDebugLog.info("mac-fs", "enter point-bounds $full (was $previous)")
            }
        }
        return true
    }

    fun exit(window: ComposeWindow): Boolean {
        if (!isFullscreen(window) && savedBounds == null) return false
        val restore = savedBounds
        filled = false
        savedBounds = null
        runOnAwt {
            val state = DesktopWindowController.windowState
            if (state != null) {
                state.placement = WindowPlacement.Floating
            }
            if (restore != null) {
                applyFrame(window, restore)
                DesktopDebugLog.info("mac-fs", "exit restored $restore")
            } else {
                center(window, window.width, window.height)
            }
            runCatching {
                WindowChrome.prepareTransparentWindow(window)
                WindowAppearance.applyTo(window)
            }
        }
        return true
    }

    /**
     * Iconify the window (AWT [Frame.ICONIFIED] — equivalent intent to
     * `NSWindow.performMiniaturize`). Works in both normal and full-screen:
     * full-screen is exited first so the restored floating size is preserved.
     */
    fun minimize(window: Frame) {
        runOnAwt {
            if (filled) {
                val compose = window as? ComposeWindow
                if (compose != null) {
                    exit(compose)
                } else {
                    filled = false
                }
            }
            val snapshot = boundsBeforeMinimize ?: savedBounds ?: Rectangle(window.bounds)
            boundsBeforeMinimize = Rectangle(snapshot)
            window.extendedState = window.extendedState or Frame.ICONIFIED
            DesktopDebugLog.info("mac-fs", "minimize saved=$boundsBeforeMinimize")
        }
    }

    fun forceClearAll() {
        filled = false
        savedBounds = null
        DesktopDebugLog.info("mac-fs", "forceClearAll (point-bounds only)")
    }

    /**
     * Display bounds in AWT/Compose points.
     * [java.awt.GraphicsConfiguration.getBounds] is sometimes pixels on Retina;
     * assigning those directly makes the window (and the video) twice as tall.
     */
    fun displayPointBounds(window: Window): Rectangle {
        val gc = window.graphicsConfiguration
            ?: GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.defaultConfiguration
        val raw = gc.bounds
        val screen = Toolkit.getDefaultToolkit().screenSize
        val scaleX = gc.defaultTransform?.scaleX?.takeIf { it > 0.0 } ?: 1.0
        val scaleY = gc.defaultTransform?.scaleY?.takeIf { it > 0.0 } ?: 1.0
        val looksLikePixels = raw.width > (screen.width * 1.4).toInt() || raw.height > (screen.height * 1.4).toInt()
        return if (looksLikePixels && scaleX > 1.01) {
            Rectangle(
                (raw.x / scaleX).toInt(),
                (raw.y / scaleY).toInt(),
                (raw.width / scaleX).toInt().coerceAtLeast(1),
                (raw.height / scaleY).toInt().coerceAtLeast(1),
            )
        } else {
            Rectangle(raw)
        }
    }

    private fun center(window: Window, width: Int, height: Int) {
        val screen = displayPointBounds(window)
        val w = width.coerceAtMost(screen.width)
        val h = height.coerceAtMost(screen.height)
        val rect = Rectangle(
            screen.x + (screen.width - w) / 2,
            screen.y + (screen.height - h) / 2,
            w,
            h,
        )
        applyFrame(window, rect)
    }

    private fun applyFrame(window: Window, rect: Rectangle) {
        val state = (window as? ComposeWindow)?.let { DesktopWindowController.windowState }
        if (state != null) {
            state.placement = WindowPlacement.Floating
            state.position = WindowPosition(rect.x.dp, rect.y.dp)
            state.size = DpSize(rect.width.dp, rect.height.dp)
        }
        runOnAwt {
            (window as? Frame)?.extendedState = Frame.NORMAL
            window.bounds = rect
        }
    }

    private fun runOnAwt(block: () -> Unit) {
        if (EventQueue.isDispatchThread() || SwingUtilities.isEventDispatchThread()) {
            block()
        } else {
            // Never invokeAndWait — that deadlocks when Back is clicked off the AWT queue.
            SwingUtilities.invokeLater(block)
        }
    }

    private class RestoreOnDeiconify(
        private val window: Window,
    ) : WindowAdapter() {
        override fun windowDeiconified(e: WindowEvent?) {
            val saved = boundsBeforeMinimize ?: return
            boundsBeforeMinimize = null
            val screen = displayPointBounds(window)
            val rect = Rectangle(
                screen.x + (screen.width - saved.width) / 2,
                screen.y + (screen.height - saved.height) / 2,
                saved.width.coerceAtMost(screen.width),
                saved.height.coerceAtMost(screen.height),
            )
            DesktopDebugLog.info("mac-fs", "deiconify center $rect")
            applyFrame(window, rect)
        }
    }
}
