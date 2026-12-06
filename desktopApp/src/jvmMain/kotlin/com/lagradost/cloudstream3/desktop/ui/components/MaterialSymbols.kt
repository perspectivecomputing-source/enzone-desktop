package com.lagradost.cloudstream3.desktop.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Material Symbols (Outlined, 24px, weight 400) glyphs. The paths are the official
 * `materialsymbolsoutlined/<name>_24px.svg` data from google/material-design-icons, whose
 * viewBox is `0 -960 960 960`. The group translation maps that onto a 0..960 viewport.
 */
object MaterialSymbols {
    val ArrowDownwardAlt: ImageVector by lazy {
        symbol(
            "ArrowDownwardAlt",
            "M480-240 240-480l56-56 144 144v-368h80v368l144-144 56 56-240 240Z",
        )
    }

    private fun symbol(name: String, pathData: String): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 960f,
            viewportHeight = 960f,
        )
            .addGroup(translationY = 960f)
            .addPath(pathData = addPathNodes(pathData), fill = SolidColor(Color.Black))
            .clearGroup()
            .build()
}
