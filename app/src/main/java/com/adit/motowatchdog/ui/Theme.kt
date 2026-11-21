package com.adit.motowatchdog.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Satu warna aksen: hijau teal gelap. Latar putih, teks hitam/abu-abu. */
val TealDark = Color(0xFF00695C)
val Teal = Color(0xFF00897B)
val CalmBackground = Color(0xFFE8F5E9)
val CalmText = Color(0xFF1B5E20)
val AlertBackground = Color(0xFFFDECEA)
val AlertText = Color(0xFFB3261E)
val WarnBackground = Color(0xFFFFF8E1)
val WarnText = Color(0xFF7A4A00)
val MutedText = Color(0xFF616161)

private val LightColors = lightColorScheme(
    primary = TealDark,
    secondary = Teal,
    background = Color.White,
    surface = Color.White,
    onPrimary = Color.White,
    onBackground = Color.Black,
    onSurface = Color.Black
)

@Composable
fun MotoWatchdogTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = LightColors, content = content)
}
