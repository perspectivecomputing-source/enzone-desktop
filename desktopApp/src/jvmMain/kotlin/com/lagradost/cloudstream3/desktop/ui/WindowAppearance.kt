package com.lagradost.cloudstream3.desktop.ui

import androidx.compose.ui.awt.ComposeWindow
import java.awt.Color as AwtColor
import javax.swing.SwingUtilities

/**
 * Keeps the decorated window fully opaque with a black chrome surface so
 * native traffic lights remain readable over dark content.
 */
object WindowAppearance {
    const val DEFAULT_OPACITY = 1.0f

    fun applyTo(window: ComposeWindow) {
        val apply = Runnable {
            try {
                window.background = AwtColor.BLACK
                window.rootPane.background = AwtColor.BLACK
                window.contentPane.background = AwtColor.BLACK
                if (WindowChrome.isMacOs) {
                    WindowChrome.applyNativeMacTitleBar(window)
                }
                runCatching { window.opacity = DEFAULT_OPACITY }
            } catch (t: Throwable) {
                println("Failed to set window appearance: ${t.message}")
            }
        }
        if (SwingUtilities.isEventDispatchThread()) apply.run() else SwingUtilities.invokeLater(apply)
    }
}
