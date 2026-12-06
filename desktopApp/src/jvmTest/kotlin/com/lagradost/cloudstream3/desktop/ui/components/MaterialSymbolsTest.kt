package com.lagradost.cloudstream3.desktop.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

class MaterialSymbolsTest {
    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun glyphsRenderInsideTheirViewport() {
        val scene = ImageComposeScene(240, 120, Density(1f)) {
            Row(
                Modifier.background(Color.Black).padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Icon(MaterialSymbols.ArrowDownwardAlt, contentDescription = null, tint = Color.White, modifier = Modifier.size(96.dp))
            }
        }
        val image = scene.render()
        scene.close()
        val out = File("build/symbols-preview.png")
        out.parentFile.mkdirs()
        out.writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)

        // White ink must appear in the glyph's cell; an empty path or a wrong translation would leave it blank.
        val bitmap = Bitmap.makeFromImage(image)
        fun whiteIn(x0: Int, x1: Int): Int = (0 until bitmap.height).sumOf { y ->
            (x0 until x1).count { x -> bitmap.getColor(x, y) and 0xFFFFFF == 0xFFFFFF }
        }
        assertTrue(whiteIn(12, 108) > 500, "arrow glyph draws")
    }
}
