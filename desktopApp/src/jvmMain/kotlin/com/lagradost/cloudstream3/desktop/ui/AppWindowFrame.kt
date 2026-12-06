package com.lagradost.cloudstream3.desktop.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowScope
import androidx.compose.ui.zIndex

/**
 * Root chrome. Native macOS traffic lights come from the decorated NSWindow title bar
 * (`standardWindowButton`); we do not draw custom close/minimize/zoom controls here.
 */
@Composable
fun WindowScope.AppWindowFrame(content: @Composable () -> Unit) {
    EnzoneTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Black,
            contentColor = Color.White,
            shape = RectangleShape,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            border = null
        ) {
            WindowBackgroundDragHost(enabled = true) {
                content()

                // Drag strip beside / under the transparent title bar (native lights stay on top).
                WindowDraggableArea(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .zIndex(10f)
                        .fillMaxWidth()
                        .height(WindowChrome.titleBarDragHeight)
                ) {}
            }
        }
    }
}
