package com.adit.motowatchdog.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.adit.motowatchdog.R

/**
 * Token rupa mockup Space "Pratinjau UI MotoWatchdog v2" (V2-6).
 * Mode Gelap adalah bawaan dan disalin persis dari inspeksi mockup.
 * Mode Terang memakai susunan yang sama dengan palet terang yang sudah ada.
 */

val GreenAccent = Color(0xFF22C55E)
val GreenHighlight = Color(0xFF4ADE80)
val GreenBgDark = Color(0xFF081A10)
val GreenPanelDark = Color(0xFF122E20)
val GreenMutedDark = Color(0xFFA7B8AC)
val GreenBgLight = Color(0xFFF2F7F3)
val GreenAccentLight = Color(0xFF15803D)

/** Outfit untuk semua teks antarmuka; Red Hat Mono untuk label dan angka. */
val OutfitFontFamily = FontFamily(
    Font(R.font.outfit_regular, FontWeight.Normal),
    Font(R.font.outfit_bold, FontWeight.Bold)
)

val RedHatMonoFontFamily = FontFamily(
    Font(R.font.redhatmono_regular, FontWeight.Normal),
    Font(R.font.redhatmono_bold, FontWeight.Bold)
)

private val AppTypography = Typography(
    displayLarge = TextStyle(fontFamily = OutfitFontFamily, fontWeight = FontWeight.Black),
    displayMedium = TextStyle(fontFamily = OutfitFontFamily, fontWeight = FontWeight.Black),
    headlineLarge = TextStyle(fontFamily = OutfitFontFamily, fontWeight = FontWeight.ExtraBold),
    headlineMedium = TextStyle(fontFamily = OutfitFontFamily, fontWeight = FontWeight.ExtraBold),
    headlineSmall = TextStyle(fontFamily = OutfitFontFamily, fontWeight = FontWeight.ExtraBold),
    titleLarge = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 23.sp
    ),
    titleMedium = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp
    ),
    bodyLarge = TextStyle(fontFamily = OutfitFontFamily, fontSize = 15.sp),
    bodyMedium = TextStyle(fontFamily = OutfitFontFamily, fontSize = 14.sp),
    bodySmall = TextStyle(fontFamily = OutfitFontFamily, fontSize = 12.5.sp),
    labelLarge = TextStyle(fontFamily = OutfitFontFamily, fontWeight = FontWeight.Bold),
    labelMedium = TextStyle(fontFamily = OutfitFontFamily, fontWeight = FontWeight.SemiBold),
    labelSmall = TextStyle(fontFamily = OutfitFontFamily, fontWeight = FontWeight.SemiBold)
)

/** Seluruh token warna yang dipakai komponen mockup. */
data class MotoColors(
    val dark: Boolean,
    val backgroundTop: Color,
    val backgroundBottom: Color,
    val panel: Color,
    val panel2: Color,
    val panel3: Color,
    val accent: Color,
    val highlight: Color,
    val text: Color,
    val secondary: Color,
    val dim: Color,
    val red: Color,
    val redButton: Color,
    val amber: Color,
    val line: Color,
    val dock: Color,
    val onAccent: Color,
    val calmCard: Color,
    val calmBorder: Color,
    val warnCard: Color,
    val warnBorder: Color,
    val warnLabel: Color,
    val alertCard: Color,
    val alertBorder: Color,
    val alertLabel: Color,
    val suspectTop: Color,
    val suspectBottom: Color,
    val suspectBorder: Color,
    val switchOffTrack: Color,
    val switchOffKnob: Color,
    val switchOnKnob: Color,
    val toastBackground: Color,
    val toastBorder: Color,
    val toastText: Color,
    val modalBackground: Color,
    val scrim: Color
)

private val DarkMotoColors = MotoColors(
    dark = true,
    backgroundTop = Color(0xFF0B2115),
    backgroundBottom = Color(0xFF081A10),
    panel = Color(0xFF122E20),
    panel2 = Color(0xFF0E2518),
    panel3 = Color(0xFF163A27),
    accent = Color(0xFF22C55E),
    highlight = Color(0xFF4ADE80),
    text = Color(0xFFF2F7F3),
    secondary = Color(0xFFA7B8AC),
    dim = Color(0xFF6E8577),
    red = Color(0xFFF87171),
    redButton = Color(0xFFDC2626),
    amber = Color(0xFFFBBF24),
    line = Color(0x24A7B8AC),
    dock = Color(0xEB122E20),
    onAccent = Color(0xFF06130B),
    calmCard = Color(0xFF122E20),
    calmBorder = Color(0x6622C55E),
    warnCard = Color(0xFF2E2410),
    warnBorder = Color(0x73FBBF24),
    warnLabel = Color(0xFFD8C9A3),
    alertCard = Color(0xFF33131A),
    alertBorder = Color(0x80F87171),
    alertLabel = Color(0xFFE3B7B7),
    suspectTop = Color(0xFF1B2B16),
    suspectBottom = Color(0xFF122E20),
    suspectBorder = Color(0x66FBBF24),
    switchOffTrack = Color(0xFF2A4636),
    switchOffKnob = Color(0xFFF2F7F3),
    switchOnKnob = Color(0xFF06130B),
    toastBackground = Color(0xFF0B3D1E),
    toastBorder = Color(0xFF22C55E),
    toastText = Color(0xFFDFF7E7),
    modalBackground = Color(0xFF163A27),
    scrim = Color(0xB3000000)
)

private val LightMotoColors = MotoColors(
    dark = false,
    backgroundTop = Color(0xFFF2F7F3),
    backgroundBottom = Color(0xFFE7F1EA),
    panel = Color.White,
    panel2 = Color(0xFFEDF4EF),
    panel3 = Color(0xFFE2EEE5),
    accent = Color(0xFF15803D),
    highlight = Color(0xFF16A34A),
    text = Color(0xFF0A1F14),
    secondary = Color(0xFF5B6B60),
    dim = Color(0xFF7A8A7F),
    red = Color(0xFFDC2626),
    redButton = Color(0xFFDC2626),
    amber = Color(0xFFD97706),
    line = Color(0x24143C28),
    dock = Color(0xEBFFFFFF),
    onAccent = Color.White,
    calmCard = Color.White,
    calmBorder = Color(0x6615803D),
    warnCard = Color(0xFFFFF7DB),
    warnBorder = Color(0x73D97706),
    warnLabel = Color(0xFF7A5A12),
    alertCard = Color(0xFFFFECEC),
    alertBorder = Color(0x80DC2626),
    alertLabel = Color(0xFF8F2D2D),
    suspectTop = Color(0xFFFFF7DB),
    suspectBottom = Color.White,
    suspectBorder = Color(0x66D97706),
    switchOffTrack = Color(0xFFC9D8CE),
    switchOffKnob = Color.White,
    switchOnKnob = Color.White,
    toastBackground = Color(0xFF0B3D1E),
    toastBorder = Color(0xFF22C55E),
    toastText = Color(0xFFDFF7E7),
    modalBackground = Color.White,
    scrim = Color(0x8C102018)
)

val LocalMotoColors = staticCompositionLocalOf { DarkMotoColors }

private val LightColors = lightColorScheme(
    primary = GreenAccentLight,
    secondary = GreenAccent,
    background = GreenBgLight,
    surface = Color.White,
    onPrimary = Color.White,
    onBackground = Color(0xFF0A1F14),
    onSurface = Color(0xFF0A1F14)
)

private val DarkColors = darkColorScheme(
    primary = GreenAccent,
    secondary = GreenHighlight,
    background = GreenBgDark,
    surface = GreenPanelDark,
    onPrimary = Color(0xFF06130B),
    onBackground = Color(0xFFF2F7F3),
    onSurface = Color(0xFFF2F7F3)
)

@Composable
fun MotoWatchdogTheme(darkTheme: Boolean = true, content: @Composable () -> Unit) {
    val colors = if (darkTheme) DarkColors else LightColors
    val motoColors = if (darkTheme) DarkMotoColors else LightMotoColors
    CompositionLocalProvider(LocalMotoColors provides motoColors) {
        MaterialTheme(colorScheme = colors, typography = AppTypography, content = content)
    }
}
