package com.lagradost.cloudstream3.desktop.ui

import androidx.compose.ui.awt.ComposeWindow

/**
 * Window dragging for the undecorated Compose window.
 *
 * SwiftUI’s `WindowDragGesture()` has no direct Compose API. Enzone uses:
 * - [WindowBackgroundDragHost] for empty / unconsumed background areas app-wide
 * - [androidx.compose.foundation.window.WindowDraggableArea] for chrome strips
 *   (title bar, dock gutter)
 *
 * Both relocate the real AWT/NSWindow via JBR `WindowMove` or AWT `setLocation`
 * — they do **not** offset Compose layout.
 *
 * IMPORTANT: Never call NSWindow `setMovableByWindowBackground:` / `setMovable:`
 * through JNA from the AWT thread — that aborts with
 * `_postWindowNeedsToResetDragMargins`.
 *
 * macOS three-finger drag is Accessibility → synthesizes mouse drag; no per-app API.
 */
object MacWindowDrag {
    /** No-op kept for call sites — AppKit movable flags are intentionally unused. */
    @Suppress("UNUSED_PARAMETER")
    fun enable(window: ComposeWindow, attempt: Int = 0) = Unit

    @Suppress("UNUSED_PARAMETER")
    fun setMovable(window: ComposeWindow, movable: Boolean) = Unit
}
