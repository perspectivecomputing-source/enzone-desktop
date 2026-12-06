package com.lagradost.cloudstream3.desktop.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Outline of the Library cube (concept C4 in `concepts/cube-library`), traced from the 500px
 * reference. Pairs of x, y in reference pixels.
 */
private val CubeOutline = floatArrayOf(
    246.86f, 124.5f, 248.5f, 123.53f, 250.5f, 123.94f, 346.5f, 179.19f, 347.84f, 180.5f, 346.5f, 181.7f,
    257.5f, 232.32f, 250.5f, 236.89f, 245.77f, 240.5f, 241.5f, 244.84f, 238.81f, 248.5f, 236.18f, 254.5f,
    235.12f, 260.5f, 234.9f, 264.5f, 234.88f, 353.5f, 235.0f, 356.5f, 235.92f, 359.5f, 238.96f, 363.5f,
    242.5f, 365.68f, 244.5f, 366.19f, 248.5f, 366.46f, 253.5f, 366.03f, 256.5f, 364.88f, 259.39f, 362.5f,
    261.38f, 359.5f, 262.29f, 356.5f, 262.17f, 291.5f, 260.77f, 285.5f, 257.87f, 279.5f, 255.5f, 276.15f,
    249.8f, 270.5f, 249.31f, 269.5f, 254.5f, 266.2f, 339.5f, 217.86f, 340.5f, 217.4f, 341.5f, 217.59f,
    348.5f, 221.81f, 353.12f, 225.5f, 357.5f, 230.72f, 359.66f, 234.5f, 361.13f, 240.5f, 361.28f, 303.5f,
    360.71f, 308.5f, 359.01f, 313.5f, 356.83f, 317.5f, 353.79f, 321.5f, 350.77f, 324.5f, 346.5f, 327.72f,
    276.5f, 367.65f, 271.5f, 369.98f, 266.5f, 371.75f, 257.5f, 373.82f, 246.5f, 374.22f, 240.5f, 373.73f,
    232.5f, 371.93f, 222.5f, 367.91f, 151.63f, 327.5f, 147.34f, 324.5f, 143.36f, 320.5f, 141.21f, 317.5f,
    139.09f, 313.5f, 137.37f, 308.5f, 136.33f, 301.5f, 136.3f, 207.5f, 137.2f, 198.5f, 139.47f, 191.5f,
    143.5f, 185.26f, 146.31f, 182.5f, 149.5f, 180.28f,
)

/** Square frame around the traced mark, in reference pixels: origin and side. */
private const val FRAME_X = 111.5f
private const val FRAME_Y = 112f
private const val FRAME_SIDE = 274f

/** C4 lighting: white at the top left to grey at the bottom right, across the mark's bounds. */
private val CubeLit = Brush.linearGradient(
    colors = listOf(Color.White, Color(0xFFB9B9C0)),
    start = Offset(136f, 124f),
    end = Offset(361f, 374f),
)

/** Idle dock icons are grey; the cube keeps its gradient and dims instead. */
private const val IDLE_ALPHA = 0.6f

private val cubePath: Path by lazy {
    Path().apply {
        moveTo(CubeOutline[0], CubeOutline[1])
        var i = 2
        while (i < CubeOutline.size) {
            lineTo(CubeOutline[i], CubeOutline[i + 1])
            i += 2
        }
        close()
    }
}

/** Library tab icon: the C4 cube with its lit gradient. Dimmed when the tab is not [selected]. */
@Composable
fun LibraryCubeIcon(selected: Boolean, contentDescription: String?, size: Dp = 22.dp) {
    Canvas(Modifier.size(size).semantics { this.contentDescription = contentDescription ?: "" }) {
        val k = this.size.minDimension / FRAME_SIDE
        scale(k, pivot = Offset.Zero) {
            translate(-FRAME_X, -FRAME_Y) {
                drawPath(cubePath, CubeLit, alpha = if (selected) 1f else IDLE_ALPHA)
            }
        }
    }
}
