package com.lagradost.cloudstream3.desktop.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.WindowScope
import java.awt.MouseInfo
import java.awt.Window
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.event.MouseMotionAdapter
import kotlin.math.hypot

/**
 * Compose Desktop equivalent of SwiftUI [WindowDragGesture]:
 * dragging empty / unconsumed background areas relocates the real [java.awt.Window]
 * (NSWindow on macOS) through the OS window manager — not by offsetting Compose views.
 *
 * Interactive children (buttons, text fields, sliders, menus, scrollables) keep working
 * because this gesture only claims the pointer after touch-slop **and** only when no
 * child consumed the event in [PointerEventPass.Final].
 *
 * Never call NSWindow `setMovableByWindowBackground:` / `setMovable:` through JNA from
 * the AWT thread instead — that aborts with `_postWindowNeedsToResetDragMargins`.
 */
@Composable
fun WindowScope.WindowBackgroundDragHost(
    enabled: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val awtWindow = window
    val controller = remember(awtWindow) { NativeWindowDragController(awtWindow) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(
                if (enabled) {
                    Modifier.pointerInput(controller) {
                        awaitEachGesture {
                            // Skip presses already taken by buttons / fields / etc.
                            val down = awaitFirstDown(
                                requireUnconsumed = true,
                                pass = PointerEventPass.Final
                            )
                            val pointerId = down.id
                            val slop = viewConfiguration.touchSlop
                            var windowDragStarted = false
                            var travelled = 0f

                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Final)
                                val change = event.changes.firstOrNull { it.id == pointerId }
                                    ?: break

                                if (!change.pressed) break

                                // Scroll / slider / nested drag claimed the gesture.
                                if (!windowDragStarted && change.isConsumed) break

                                travelled += hypot(
                                    change.positionChange().x.toDouble(),
                                    change.positionChange().y.toDouble()
                                ).toFloat()

                                if (!windowDragStarted && travelled >= slop) {
                                    if (change.isConsumed) break
                                    windowDragStarted = true
                                    change.consume()
                                    // Moves the real NSWindow / AWT Window with the cursor.
                                    controller.startMovingTogetherWithMouse()
                                } else if (windowDragStarted) {
                                    change.consume()
                                }
                            }
                        }
                    }
                } else {
                    Modifier
                }
            ),
        content = content
    )
}

/**
 * Moves the real AWT/AppKit window with the mouse — same contract as Compose's
 * internal WindowDraggableArea handlers (JBR native move when available).
 */
internal class NativeWindowDragController(private val window: Window) {
    fun startMovingTogetherWithMouse() {
        if (tryJbrMove()) return
        startAwtMove()
    }

    private fun tryJbrMove(): Boolean {
        return runCatching {
            val jbr = Class.forName("com.jetbrains.JBR")
            val windowMove = jbr.getMethod("getWindowMove").invoke(null) ?: return false
            windowMove.javaClass
                .getMethod("startMovingTogetherWithMouse", Window::class.java, Int::class.javaPrimitiveType)
                .invoke(windowMove, window, /* mouseButton */ 1)
            true
        }.getOrDefault(false)
    }

    private fun startAwtMove() {
        val pointer = MouseInfo.getPointerInfo()?.location ?: return
        val dragStart = IntOffset(pointer.x, pointer.y)
        val windowStart = IntOffset(window.x, window.y)

        lateinit var motion: MouseMotionAdapter
        lateinit var clicks: MouseAdapter

        motion = object : MouseMotionAdapter() {
            override fun mouseDragged(e: MouseEvent) {
                val now = MouseInfo.getPointerInfo()?.location ?: return
                window.setLocation(
                    windowStart.x + (now.x - dragStart.x),
                    windowStart.y + (now.y - dragStart.y)
                )
            }
        }
        clicks = object : MouseAdapter() {
            override fun mouseReleased(e: MouseEvent) {
                window.removeMouseMotionListener(motion)
                window.removeMouseListener(clicks)
            }
        }
        window.addMouseMotionListener(motion)
        window.addMouseListener(clicks)
    }
}
