package com.lagradost.cloudstream3.desktop.ui

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

private val Canvas = Color(0xFF000000)
private val Surface = Color(0xFF0A0A0A)
private val SurfaceVariant = Color(0xFF141414)
private val White = Color.White
private val Muted = Color(0xFFB3B3B3)
private val Outline = Color(0xFF333333)

fun enzoneColorScheme() = darkColorScheme(
    primary = White,
    onPrimary = Canvas,
    primaryContainer = Color(0xFF1A1A1A),
    onPrimaryContainer = White,
    secondary = Muted,
    onSecondary = Canvas,
    secondaryContainer = Color(0xFF1A1A1A),
    onSecondaryContainer = White,
    tertiary = White,
    onTertiary = Canvas,
    background = Canvas,
    onBackground = White,
    surface = Surface,
    onSurface = White,
    surfaceVariant = SurfaceVariant,
    onSurfaceVariant = Muted,
    surfaceBright = Color(0xFF1C1C1C),
    surfaceDim = Canvas,
    surfaceContainer = SurfaceVariant,
    surfaceContainerHigh = Color(0xFF1A1A1A),
    surfaceContainerHighest = Color(0xFF222222),
    surfaceContainerLow = Surface,
    surfaceContainerLowest = Canvas,
    inverseSurface = White,
    inverseOnSurface = Canvas,
    inversePrimary = Canvas,
    outline = Outline,
    outlineVariant = Color(0xFF2A2A2A),
    error = White,
    onError = Canvas,
    errorContainer = Color(0xFF1A1A1A),
    onErrorContainer = White,
)

@Composable
fun EnzoneTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = enzoneColorScheme()) {
        CompositionLocalProvider(LocalContentColor provides White) {
            content()
        }
    }
}

@Composable
fun enzoneTextFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedTextColor = White,
    unfocusedTextColor = White,
    disabledTextColor = Muted,
    cursorColor = White,
    focusedBorderColor = White,
    unfocusedBorderColor = Outline,
    focusedLabelColor = Muted,
    unfocusedLabelColor = Muted,
    focusedPlaceholderColor = Color(0xFF808080),
    unfocusedPlaceholderColor = Color(0xFF808080),
    focusedContainerColor = SurfaceVariant,
    unfocusedContainerColor = SurfaceVariant,
    disabledContainerColor = SurfaceVariant,
)
