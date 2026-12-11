package com.pocketclaw.sampler.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val StudioBg = Color(0xFF0E0E12)
val StudioSurface = Color(0xFF1A1A22)
val StudioAccent = Color(0xFF00E5A0)      // mint
val StudioAccent2 = Color(0xFFFF4D6D)     // record red
val StudioText = Color(0xFFE6E6EC)
val PadIdle = Color(0xFF262632)
val PadActive = Color(0xFF00E5A0)

private val DarkColors = darkColorScheme(
    primary = StudioAccent,
    secondary = StudioAccent2,
    background = StudioBg,
    surface = StudioSurface,
    onPrimary = Color.Black,
    onBackground = StudioText,
    onSurface = StudioText
)

@Composable
fun PocketClawTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = DarkColors, content = content)
}
