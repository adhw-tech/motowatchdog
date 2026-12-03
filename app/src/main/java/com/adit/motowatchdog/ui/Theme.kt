package com.adit.motowatchdog.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.adit.motowatchdog.R

/**
 * Palet MotoWatchdog v2 (UI_DESIGN-v2.md) — dua mode, gelap bawaan.
 * Gelap: latar #0A1F14, panel #122E20, aksen #22C55E, sorot #4ADE80,
 *   teks putih, sekunder #A7B8AC.
 * Terang: latar #F2F7F3, panel putih, aksen #15803D, sorot #22C55E,
 *   teks #0A1F14, sekunder #5B6B60.
 * Warna status (TENANG hijau / WASPADA kuning / MUTER! merah) sama maknanya
 * di kedua mode, hanya latar dan teksnya yang menyesuaikan tema.
 */

val GreenBgDark = Color(0xFF0A1F14)
val GreenPanelDark = Color(0xFF122E20)
val GreenAccent = Color(0xFF22C55E)
val GreenHighlight = Color(0xFF4ADE80)
val GreenMutedDark = Color(0xFFA7B8AC)

val GreenBgLight = Color(0xFFF2F7F3)
val GreenAccentLight = Color(0xFF15803D)

/**
 * Huruf v2 (UI_DESIGN-v2.md, V2-2): Outfit untuk judul dan angka besar,
 * Red Hat Mono untuk angka CPU/suhu supaya rata dan gampang dibaca sekilas.
 * File TTF ada di res/font (diunduh dari Google Fonts, subset latin).
 * Isi aplikasi tetap huruf sistem.
 */
val OutfitFontFamily = FontFamily(
    Font(R.font.outfit_regular, FontWeight.Normal),
    Font(R.font.outfit_bold, FontWeight.Bold)
)

val RedHatMonoFontFamily = FontFamily(
    Font(R.font.redhatmono_regular, FontWeight.Normal),
    Font(R.font.redhatmono_bold, FontWeight.Bold)
)

private val AppTypography = Typography(
    displayLarge = TextStyle(fontFamily = OutfitFontFamily, fontWeight = FontWeight.Bold),
    displayMedium = TextStyle(fontFamily = OutfitFontFamily, fontWeight = FontWeight.Bold),
    headlineLarge = TextStyle(fontFamily = OutfitFontFamily, fontWeight = FontWeight.Bold),
    headlineMedium = TextStyle(fontFamily = OutfitFontFamily, fontWeight = FontWeight.Bold),
    headlineSmall = TextStyle(fontFamily = OutfitFontFamily, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(
        fontFamily = OutfitFontFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp
    ),
    titleMedium = TextStyle(
        fontFamily = OutfitFontFamily, fontWeight = FontWeight.Bold, fontSize = 16.sp
    )
)

/** Warna kartu status + kartu kecil + header, mengikuti tema aktif. */
data class MotoStatusColors(
    val calmBackground: Color,
    val calmText: Color,
    val alertBackground: Color,
    val alertText: Color,
    val warnBackground: Color,
    val warnText: Color,
    val mutedText: Color,
    val statCardBackground: Color,
    /** Header tetap hijau gelap di kedua mode (identitas aplikasi). */
    val headerBackground: Color
)

private val LightMotoColors = MotoStatusColors(
    calmBackground = Color(0xFFE8F5E9),
    calmText = Color(0xFF1B5E20),
    alertBackground = Color(0xFFFDECEA),
    alertText = Color(0xFFB3261E),
    warnBackground = Color(0xFFFFF8E1),
    warnText = Color(0xFF7A4A00),
    mutedText = Color(0xFF616161),
    statCardBackground = Color(0xFFF5F5F5),
    headerBackground = GreenPanelDark
)

private val DarkMotoColors = MotoStatusColors(
    calmBackground = GreenPanelDark,
    calmText = GreenHighlight,
    alertBackground = Color(0xFF3D0F0F),
    alertText = Color(0xFFFF8A80),
    warnBackground = Color(0xFF33270A),
    warnText = Color(0xFFFFD54F),
    mutedText = GreenMutedDark,
    statCardBackground = GreenPanelDark,
    headerBackground = GreenPanelDark
)

val LocalMotoColors = staticCompositionLocalOf { LightMotoColors }

private val LightColors = lightColorScheme(
    primary = GreenAccentLight,
    secondary = GreenAccent,
    background = GreenBgLight,
    surface = Color.White,
    onPrimary = Color.White,
    onBackground = GreenBgDark,
    onSurface = GreenBgDark
)

private val DarkColors = darkColorScheme(
    primary = GreenAccent,
    secondary = GreenHighlight,
    background = GreenBgDark,
    surface = GreenPanelDark,
    onPrimary = GreenBgDark,
    onBackground = Color.White,
    onSurface = Color.White
)

@Composable
fun MotoWatchdogTheme(darkTheme: Boolean = true, content: @Composable () -> Unit) {
    val colors = if (darkTheme) DarkColors else LightColors
    val statusColors = if (darkTheme) DarkMotoColors else LightMotoColors
    androidx.compose.runtime.CompositionLocalProvider(
        LocalMotoColors provides statusColors
    ) {
        MaterialTheme(colorScheme = colors, typography = AppTypography, content = content)
    }
}
