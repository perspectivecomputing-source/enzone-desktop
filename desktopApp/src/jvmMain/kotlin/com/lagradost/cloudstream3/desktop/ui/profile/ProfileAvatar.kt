package com.lagradost.cloudstream3.desktop.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RadialGradientShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream3.desktop.profile.DEFAULT_AVATAR_PRESET_ID

/**
 * One soft color blob: a radial gradient from [color] to transparent.
 * [x], [y] and [size] are percentages of the avatar box, like CSS
 * `radial-gradient(ellipse S% S% at X% Y%, color 0%, transparent 100%)`.
 */
class AvatarBlob(val x: Float, val y: Float, val size: Float, val color: Color)

/** A gradient orb: soft [blobs] blended over a [base] color. The first blob is the top layer. */
class AvatarPreset(val id: String, val name: String, val base: Color, val blobs: List<AvatarBlob>)

private fun rgb(hex: Long) = Color(0xFF000000L or hex)

private fun blob(x: Int, y: Int, size: Int, hex: Long) = AvatarBlob(x.toFloat(), y.toFloat(), size.toFloat(), rgb(hex))

private fun preset(id: String, name: String, base: Long, vararg blobs: AvatarBlob) =
    AvatarPreset(id, name, rgb(base), blobs.toList())

val AvatarPresets: List<AvatarPreset> = listOf(
    preset(
        "sunset", "Sunset", 0xD2381F,
        blob(28, 78, 70, 0xFFAB40), blob(78, 72, 55, 0x5B2A8C), blob(82, 22, 45, 0xC060F0),
        blob(8, 50, 30, 0xB058D8), blob(50, 45, 60, 0xE8501C),
    ),
    preset(
        "periwinkle", "Periwinkle", 0x5B6CF0,
        blob(25, 78, 60, 0x4A3FD6), blob(62, 38, 60, 0x86B4FF), blob(88, 62, 60, 0xE0D4FF),
        blob(18, 88, 35, 0xE070F0),
    ),
    preset(
        "lagoon", "Lagoon", 0x12A3A0,
        blob(22, 25, 55, 0x0A3D6B), blob(78, 72, 60, 0xC0FFF2), blob(62, 30, 45, 0x3FE0C0),
        blob(15, 88, 35, 0x6A5CFF),
    ),
    preset(
        "rose", "Rose", 0xE0407A,
        blob(30, 72, 55, 0xFFB4A4), blob(78, 25, 55, 0x7A2BD0), blob(62, 85, 45, 0xFF7A3D),
        blob(12, 18, 30, 0xFFD4EA),
    ),
    preset(
        "gold", "Gold", 0xE89A10,
        blob(24, 24, 50, 0xFFF0A8), blob(76, 78, 60, 0xB02A1A), blob(85, 25, 40, 0xFF6A2A),
        blob(20, 88, 40, 0xFFD24A),
    ),
    preset(
        "ocean", "Ocean", 0x1747D6,
        blob(70, 25, 55, 0x4ACAFF), blob(25, 78, 60, 0x0A1A6B), blob(88, 85, 40, 0xA060FF),
        blob(18, 28, 35, 0x80EAFF),
    ),
    preset(
        "orchid", "Orchid", 0x8A3AD6,
        blob(24, 30, 55, 0xFF7AD4), blob(76, 72, 60, 0x2A1A8A), blob(72, 22, 40, 0x90A4FF),
        blob(30, 90, 40, 0xFFB274),
    ),
    preset(
        "mint", "Mint", 0x7FE0B0,
        blob(28, 28, 55, 0xDCFFEC), blob(76, 72, 60, 0x1F8F8A), blob(84, 24, 40, 0xA4DCFF),
        blob(20, 88, 35, 0xFFF2A4),
    ),
)

/** The preset for [id]. An unknown id (for example from an older file) shows the default orb. */
fun avatarPresetFor(id: String): AvatarPreset =
    AvatarPresets.firstOrNull { it.id == id }
        ?: AvatarPresets.first { it.id == DEFAULT_AVATAR_PRESET_ID }

private val SelectionRingWidth = 3.dp
private val SelectionRingGap = 3.dp

/** Glow: CSS `box-shadow: 0 0 (size * 0.35)px {base}66`. Blur sigma is half the CSS blur radius. */
private const val GLOW_BLUR_SIZE_FRACTION = 0.35f
private const val GLOW_ALPHA = 0x66 / 255f

/** Faint spherical highlight near the top left. */
private const val HIGHLIGHT_X = 0.34f
private const val HIGHLIGHT_Y = 0.28f
private const val HIGHLIGHT_RADIUS = 0.38f
private const val HIGHLIGHT_ALPHA = 0.30f

/** Inner rim: CSS `inset 0 0 (size * 0.12)px rgba(255,255,255,.18)`. */
private const val RIM_BLUR_SIZE_FRACTION = 0.12f
private const val RIM_ALPHA = 0.18f

/**
 * Gradient brush sized to whatever it is drawn on. The end color is the same color at zero alpha,
 * so the fade never passes through gray.
 */
private fun radialBrush(
    centerX: Float,
    centerY: Float,
    radius: Float,
    colors: List<Color>,
    stops: List<Float>? = null,
): Brush = object : ShaderBrush() {
    override fun createShader(size: Size): Shader = RadialGradientShader(
        center = Offset(size.width * centerX, size.height * centerY),
        radius = size.minDimension * radius,
        colors = colors,
        colorStops = stops,
    )
}

private val Clear = Color.White.copy(alpha = 0f)

private val HighlightBrush = radialBrush(
    HIGHLIGHT_X, HIGHLIGHT_Y, HIGHLIGHT_RADIUS,
    listOf(Color.White.copy(alpha = HIGHLIGHT_ALPHA), Clear),
)

private val RimBrush = radialBrush(
    0.5f, 0.5f, 0.5f,
    listOf(Clear, Clear, Color.White.copy(alpha = RIM_ALPHA)),
    // The rim fades in over the outer RIM_BLUR_SIZE_FRACTION of the diameter, i.e. twice that of the radius.
    listOf(0f, 1f - RIM_BLUR_SIZE_FRACTION * 2f, 1f),
)

/** Layers are drawn bottom to top: base, blobs (last listed first), highlight, rim. */
private fun Modifier.orb(preset: AvatarPreset): Modifier {
    var layered = this.background(preset.base)
    preset.blobs.asReversed().forEach { b ->
        layered = layered.background(
            radialBrush(
                b.x / 100f, b.y / 100f, b.size / 100f,
                listOf(b.color, b.color.copy(alpha = 0f)),
            )
        )
    }
    return layered.background(HighlightBrush).background(RimBrush)
}

/**
 * A profile avatar: a circular gradient orb. Pure gradients, no images.
 *
 * [size] is the orb's diameter. The footprint is always [size] plus the selection ring and its gap
 * on every side, so selecting an avatar never moves its neighbours. [selected] draws a 3dp white
 * ring with a 3dp gap around the orb.
 */
@Composable
fun ProfileAvatar(
    presetId: String,
    size: Dp,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    contentDescription: String? = null,
) {
    val preset = remember(presetId) { avatarPresetFor(presetId) }
    val orb = remember(preset) { Modifier.orb(preset) }
    val footprint = size + (SelectionRingWidth + SelectionRingGap) * 2

    Box(
        modifier = modifier
            .size(footprint)
            .then(if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        // Soft outer glow, drawn first so it sits behind both the ring and the orb.
        Box(
            Modifier
                .size(size)
                .blur(size * (GLOW_BLUR_SIZE_FRACTION / 2f), BlurredEdgeTreatment.Unbounded)
                .background(preset.base.copy(alpha = GLOW_ALPHA), CircleShape)
        )
        if (selected) {
            Box(Modifier.matchParentSize().border(SelectionRingWidth, Color.White, CircleShape))
        }
        Box(Modifier.size(size).clip(CircleShape).then(orb))
    }
}
