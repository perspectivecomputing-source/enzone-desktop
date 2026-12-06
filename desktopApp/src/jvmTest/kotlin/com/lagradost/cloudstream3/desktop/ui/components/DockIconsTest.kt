package com.lagradost.cloudstream3.desktop.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

class DockIconsTest {
    @OptIn(ExperimentalComposeUiApi::class)
    private fun render(selected: Boolean): Bitmap {
        val scene = ImageComposeScene(110, 110, Density(1f)) {
            Box(Modifier.background(Color.Black)) {
                LibraryCubeIcon(selected = selected, contentDescription = "Library", size = 110.dp)
            }
        }
        val image = scene.render()
        scene.close()
        if (selected) {
            File("build/library-icon-preview.png").apply { parentFile.mkdirs() }
                .writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
        }
        return Bitmap.makeFromImage(image)
    }

    private fun Bitmap.brightness(x: Int, y: Int): Int {
        val c = getColor(x, y)
        return ((c shr 16 and 0xFF) + (c shr 8 and 0xFF) + (c and 0xFF)) / 3
    }

    @Test
    fun cubeIsLitFromTheTopLeft() {
        val bmp = render(selected = true)
        // Frame maps reference (111.5, 112)..(385.5, 386) onto 110px; points inside the left face.
        fun at(refX: Float, refY: Float) = bmp.brightness(((refX - 111.5f) / 274f * 110).toInt(), ((refY - 112f) / 274f * 110).toInt())
        val topLeft = at(160f, 200f)
        val bottomRight = at(330f, 320f)
        assertTrue(topLeft > 200, "top of the cube is near white ($topLeft)")
        assertTrue(bottomRight in 120 until topLeft, "bottom right is darker ($bottomRight vs $topLeft)")
        assertTrue(bmp.brightness(2, 2) < 10, "outside the cube stays background")
    }

    @Test
    fun idleCubeIsDimmed() {
        val point = ((160f - 111.5f) / 274f * 110).toInt() to ((200f - 112f) / 274f * 110).toInt()
        val selected = render(selected = true).brightness(point.first, point.second)
        val idle = render(selected = false).brightness(point.first, point.second)
        assertTrue(idle < selected - 40, "idle ($idle) is dimmer than selected ($selected)")
    }
}
