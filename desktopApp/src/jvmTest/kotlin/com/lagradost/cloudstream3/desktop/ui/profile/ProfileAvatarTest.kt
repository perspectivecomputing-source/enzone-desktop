package com.lagradost.cloudstream3.desktop.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream3.desktop.profile.DEFAULT_AVATAR_PRESET_ID
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ProfileAvatarTest {
    @Test
    fun presetsMatchTheSpec() {
        assertEquals(
            listOf("sunset", "periwinkle", "lagoon", "rose", "gold", "ocean", "orchid", "mint"),
            AvatarPresets.map { it.id },
        )
        assertEquals(AvatarPresets.size, AvatarPresets.map { it.name }.toSet().size)
        AvatarPresets.forEach { p ->
            assertTrue(p.blobs.size in 4..5, "${p.id} has ${p.blobs.size} blobs")
            p.blobs.forEach { b ->
                assertTrue(b.x in 0f..100f && b.y in 0f..100f, "${p.id} blob is inside the orb")
                assertTrue(b.size in 1f..100f, "${p.id} blob size")
                assertEquals(1f, b.color.alpha)
            }
        }
        val sunset = avatarPresetFor("sunset")
        assertEquals(Color(0xFFD2381F), sunset.base)
        assertEquals(5, sunset.blobs.size)
        assertEquals(Color(0xFFFFAB40), sunset.blobs.first().color)
        assertEquals(Color(0xFF7FE0B0), avatarPresetFor("mint").base)
    }

    @Test
    fun defaultPresetExistsAndUnknownIdsFallBackToIt() {
        assertTrue(AvatarPresets.any { it.id == DEFAULT_AVATAR_PRESET_ID })
        assertEquals(DEFAULT_AVATAR_PRESET_ID, avatarPresetFor("no-such-orb").id)
        assertEquals(DEFAULT_AVATAR_PRESET_ID, avatarPresetFor("").id)
    }

    @OptIn(ExperimentalComposeUiApi::class)
    private fun render(width: Int, height: Int, content: @androidx.compose.runtime.Composable () -> Unit): Image {
        val scene = ImageComposeScene(width, height, Density(1f), content = content)
        try {
            return scene.render()
        } finally {
            scene.close()
        }
    }

    private fun Image.pixels(): Bitmap = Bitmap.makeFromImage(this)

    @Test
    fun orbIsAPerfectCircleWithNoImages() {
        // Footprint is orb + 6dp ring/gap on each side, so a 100dp orb sits in 112dp.
        val bg = Color(0xFF0E0E10)
        val image = render(112, 112) {
            androidx.compose.foundation.layout.Box(Modifier.background(bg)) {
                ProfileAvatar("sunset", 100.dp)
            }
        }
        val bmp = image.pixels()
        fun at(x: Int, y: Int) = Color(bmp.getColor(x, y))
        val center = at(56, 56)
        assertTrue(center != bg, "orb is painted")
        // The orb's corners fall outside the circle and show only background plus glow, never the orb.
        val corner = at(7, 7)
        assertTrue(corner.red < 0.5f && corner.green < 0.5f, "corner is not orb colored: $corner")
        // Just inside the left edge at mid height is the orb; just outside is dark glow.
        val inside = at(8, 56)
        val outside = at(2, 56)
        assertTrue(inside != outside, "circle edge is visible")
    }

    @Test
    fun selectedAvatarDrawsAWhiteRingWithAGap() {
        val bg = Color(0xFF0E0E10)
        val image = render(112, 112) {
            androidx.compose.foundation.layout.Box(Modifier.background(bg)) {
                ProfileAvatar("ocean", 100.dp, selected = true)
            }
        }
        val bmp = image.pixels()
        fun at(x: Int, y: Int) = Color(bmp.getColor(x, y))
        // Ring is the outer 3px at mid height, then a 3px gap, then the orb.
        val ring = at(1, 56)
        assertTrue(ring.red > 0.9f && ring.green > 0.9f && ring.blue > 0.9f, "ring is white: $ring")
        val gap = at(4, 56)
        assertTrue(gap.red < 0.5f && gap.green < 0.5f, "gap is dark, not white: $gap")
        val orbEdge = at(8, 56)
        assertTrue(!(orbEdge.red > 0.9f && orbEdge.green > 0.9f && orbEdge.blue > 0.9f), "orb is not white: $orbEdge")
    }

    /** Writes a contact sheet to build/avatar-preview.png for eyeballing; also proves every preset renders. */
    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun rendersContactSheet() {
        val image = render(1000, 460) {
            Column(Modifier.background(Color(0xFF0E0E10)).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    AvatarPresets.forEach { ProfileAvatar(it.id, 100.dp, selected = it.id == "periwinkle") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    AvatarPresets.forEach { ProfileAvatar(it.id, 40.dp, selected = it.id == "gold") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    AvatarPresets.forEach { ProfileAvatar(it.id, 24.dp, selected = it.id == "mint") }
                }
            }
        }
        val out = File("build/avatar-preview.png")
        out.parentFile.mkdirs()
        out.writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
        assertTrue(out.length() > 1000)
    }
}
