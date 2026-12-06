package com.lagradost.cloudstream3.desktop.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream3.desktop.ui.DesktopFullscreen
import com.lagradost.cloudstream3.desktop.ui.DesktopWindowController
import com.lagradost.cloudstream3.desktop.ui.MacNativeFullscreen
import com.lagradost.cloudstream3.desktop.ui.WindowCloseHandler
import java.awt.Frame
import java.awt.Window
import java.awt.event.WindowEvent

/**
 * macOS-style traffic lights for undecorated windows.
 * Colors only — no × / − / + glyphs.
 *
 * Green fills the display in point coordinates (Retina-safe). Yellow minimizes, then
 * restores the window centered at the same size.
 */
@Composable
fun MacTrafficLights(
    window: Window,
    isFilled: Boolean,
    onFilledChange: (Boolean) -> Unit
) {
    val closeHover = remember { MutableInteractionSource() }
    val minHover = remember { MutableInteractionSource() }
    val zoomHover = remember { MutableInteractionSource() }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TrafficLight(
            color = Color(0xFFFF5F57),
            interaction = closeHover,
            onClick = {
                if (WindowCloseHandler.tryIntercept()) return@TrafficLight
                window.dispatchEvent(WindowEvent(window, WindowEvent.WINDOW_CLOSING))
            }
        )
        TrafficLight(
            color = Color(0xFFFEBC2E),
            interaction = minHover,
            onClick = {
                (window as? Frame)?.let { frame ->
                    frame.isAlwaysOnTop = false
                    MacNativeFullscreen.minimize(frame)
                    onFilledChange(false)
                }
            }
        )
        TrafficLight(
            color = Color(0xFF28C840),
            interaction = zoomHover,
            onClick = {
                val frame = window as? Frame
                frame?.isAlwaysOnTop = false
                val nowFull = if (frame != null) {
                    DesktopFullscreen.toggle(frame)
                } else {
                    DesktopWindowController.toggleNativeFullscreen()
                }
                onFilledChange(nowFull)
            }
        )
    }
}

@Composable
private fun TrafficLight(
    color: Color,
    interaction: MutableInteractionSource,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(12.dp)
            .clip(CircleShape)
            .background(color)
            .hoverable(interaction)
            .clickable(indication = null, interactionSource = interaction, onClick = onClick)
    )
}
