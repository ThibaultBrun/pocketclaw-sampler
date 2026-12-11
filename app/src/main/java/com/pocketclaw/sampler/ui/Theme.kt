package com.pocketclaw.sampler.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// ----- Pro studio palette -----
val StudioBg = Color(0xFF0A0B10)          // near-black blue
val StudioBg2 = Color(0xFF12131B)
val StudioSurface = Color(0xFF181A24)
val StudioSurfaceHi = Color(0xFF222534)
val StudioStroke = Color(0xFF2E3242)

val StudioAccent = Color(0xFF17E6B0)       // mint (primary)
val StudioAccent2 = Color(0xFFFF3D71)      // record red/pink
val StudioAccent3 = Color(0xFF5B8CFF)      // blue (keys/info)
val StudioAmber = Color(0xFFFFB020)        // warning/CC

val StudioText = Color(0xFFEDEFF5)
val StudioMuted = Color(0xFF8A90A6)

val PadIdle = Color(0xFF1C1F2B)
val PadActive = StudioAccent

// gradient backgrounds for depth
val HeaderGradient = Brush.horizontalGradient(listOf(Color(0xFF151826), Color(0xFF0E1018)))
fun padGlow(active: Boolean) = if (active)
    Brush.verticalGradient(listOf(Color(0xFF2BF5C0), Color(0xFF0F9E7D)))
else
    Brush.verticalGradient(listOf(Color(0xFF232736), Color(0xFF171A25)))

private val DarkColors = darkColorScheme(
    primary = StudioAccent,
    secondary = StudioAccent2,
    tertiary = StudioAccent3,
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
