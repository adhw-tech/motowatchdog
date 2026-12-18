package com.adit.motowatchdog.ui

import android.graphics.Bitmap
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.Build
import android.util.Size
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adit.motowatchdog.data.WatchEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

// Komponen bersama hasil penyalinan mockup Space ke Compose (V2-6).

internal fun formatClock(timestamp: Long): String =
    SimpleDateFormat("HH:mm", Locale("id")).format(Date(timestamp))

internal fun formatDateTime(timestamp: Long): String =
    SimpleDateFormat("dd MMM HH:mm", Locale("id")).format(Date(timestamp))

internal fun formatTemp(temp: Float): String =
    String.format(Locale("id"), "%.1f°C", temp)

/** Waktu manusia: "Baru saja", "2 menit lalu", "Tadi malam 21:40". */
internal fun humanTime(timestamp: Long, now: Long = System.currentTimeMillis()): String {
    val diffMs = now - timestamp
    if (diffMs < 60_000) return "Baru saja"
    if (diffMs < 3_600_000) return "${diffMs / 60_000} menit lalu"
    val cal = Calendar.getInstance().apply { timeInMillis = timestamp }
    val today = Calendar.getInstance().apply { timeInMillis = now }
    val sameDay = cal.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
        cal.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR)
    if (sameDay) return "Hari ini ${formatClock(timestamp)}"
    val yesterday = Calendar.getInstance().apply {
        timeInMillis = now
        add(Calendar.DAY_OF_YEAR, -1)
    }
    val isYesterday = cal.get(Calendar.YEAR) == yesterday.get(Calendar.YEAR) &&
        cal.get(Calendar.DAY_OF_YEAR) == yesterday.get(Calendar.DAY_OF_YEAR)
    if (isYesterday) {
        return if (cal.get(Calendar.HOUR_OF_DAY) >= 18) {
            "Tadi malam ${formatClock(timestamp)}"
        } else {
            "Kemarin ${formatClock(timestamp)}"
        }
    }
    return formatDateTime(timestamp)
}

internal fun lastCheckText(lastCheck: Long, now: Long): String {
    if (lastCheck <= 0L) return "Terakhir dicek: belum ada"
    val diffMs = now - lastCheck
    return when {
        diffMs < 45_000 -> "Terakhir dicek: baru saja"
        diffMs < 120_000 -> "Terakhir dicek: 1 menit lalu"
        else -> "Terakhir dicek: ${humanTime(lastCheck, now).lowercase(Locale("id"))}"
    }
}

/** Kepala aplikasi yang sama di semua layar, persis mockup. */
@Composable
internal fun MotoHeader(darkTheme: Boolean, onToggleTheme: () -> Unit) {
    val colors = LocalMotoColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.accent),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Shield,
                contentDescription = null,
                tint = colors.onAccent,
                modifier = Modifier.size(21.dp)
            )
        }
        Text(
            text = "MotoWatchdog",
            color = colors.text,
            fontFamily = OutfitFontFamily,
            fontSize = 16.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier
                .padding(start = 10.dp)
                .weight(1f)
        )
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(colors.panel)
                .border(1.dp, colors.line, CircleShape)
                .clickable(onClick = onToggleTheme),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (darkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                contentDescription = if (darkTheme) "Ganti ke terang" else "Ganti ke gelap",
                tint = colors.highlight,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .border(1.dp, colors.line, RoundedCornerShape(50))
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Text(
                text = "v2 · PRD",
                color = colors.dim,
                fontFamily = RedHatMonoFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
internal fun ScreenHeading(
    title: String,
    subtitle: String,
    onBack: (() -> Unit)? = null
) {
    val colors = LocalMotoColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(colors.panel)
                        .border(1.dp, colors.line, CircleShape)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.ArrowBack,
                        contentDescription = "Kembali",
                        tint = colors.text,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
            }
            Text(
                text = title,
                color = colors.text,
                fontFamily = OutfitFontFamily,
                fontSize = 23.sp,
                lineHeight = 27.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f)
            )
        }
        Text(
            text = subtitle,
            color = colors.secondary,
            fontFamily = OutfitFontFamily,
            fontSize = 14.5.sp,
            lineHeight = 21.sp,
            modifier = Modifier.padding(top = 6.dp)
        )
    }
}

@Composable
internal fun MotoPanel(
    modifier: Modifier = Modifier,
    background: Color = LocalMotoColors.current.panel,
    borderColor: Color = LocalMotoColors.current.line,
    radius: Dp = 20.dp,
    contentPadding: Dp = 16.dp,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(radius)
    Box(
        modifier = modifier
            .clip(shape)
            .background(background)
            .border(1.dp, borderColor, shape)
            .padding(contentPadding)
    ) {
        content()
    }
}

@Composable
internal fun MonoLabel(
    text: String,
    color: Color = LocalMotoColors.current.dim,
    fontSize: Float = 11f,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        color = color,
        fontFamily = RedHatMonoFontFamily,
        fontSize = fontSize.sp,
        lineHeight = (fontSize + 3).sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.6.sp,
        modifier = modifier
    )
}

internal enum class MotoButtonStyle { ACCENT, RED, GHOST, GHOST_RED }

@Composable
internal fun MotoButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: MotoButtonStyle = MotoButtonStyle.ACCENT,
    enabled: Boolean = true,
    height: Dp = 46.dp
) {
    val colors = LocalMotoColors.current
    val shape = RoundedCornerShape(14.dp)
    val background = when (style) {
        MotoButtonStyle.ACCENT -> colors.accent
        MotoButtonStyle.RED -> colors.redButton
        MotoButtonStyle.GHOST, MotoButtonStyle.GHOST_RED -> Color.Transparent
    }
    val borderColor = when (style) {
        MotoButtonStyle.GHOST -> colors.line
        MotoButtonStyle.GHOST_RED -> colors.red.copy(alpha = 0.55f)
        else -> Color.Transparent
    }
    val textColor = when (style) {
        MotoButtonStyle.ACCENT -> colors.onAccent
        MotoButtonStyle.RED -> Color.White
        MotoButtonStyle.GHOST -> colors.text
        MotoButtonStyle.GHOST_RED -> colors.red
    }
    Box(
        modifier = modifier
            .height(height)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(shape)
            .background(background)
            .border(1.dp, borderColor, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = textColor,
            fontFamily = OutfitFontFamily,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Ink Switch ui-moments yang ditiru native: tinta menyebar, knob bergeser. */
@Composable
internal fun InkSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalMotoColors.current
    val progress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = tween(320, easing = FastOutSlowInEasing),
        label = "inkSwitchProgress"
    )
    val knobOffset by animateDpAsState(
        targetValue = if (checked) 28.dp else 4.dp,
        animationSpec = tween(320, easing = FastOutSlowInEasing),
        label = "inkSwitchKnob"
    )
    val knobColor by animateColorAsState(
        targetValue = if (checked) colors.switchOnKnob else colors.switchOffKnob,
        animationSpec = tween(240),
        label = "inkSwitchKnobColor"
    )
    Box(
        modifier = modifier
            .size(width = 56.dp, height = 32.dp)
            .clip(RoundedCornerShape(50))
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRoundRect(
                color = colors.switchOffTrack,
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f)
            )
            if (progress > 0f) {
                val centerX = size.height / 2f +
                    (size.width - size.height) * progress
                drawCircle(
                    color = colors.accent,
                    radius = size.height / 2f + progress * size.width * 0.55f,
                    center = Offset(centerX, size.height / 2f)
                )
            }
        }
        Box(
            modifier = Modifier
                .offset(x = knobOffset, y = 4.dp)
                .size(24.dp)
                .clip(CircleShape)
                .background(knobColor)
        )
    }
}

internal data class SegmentOption<T>(
    val value: T,
    val label: String,
    val icon: ImageVector? = null
)

@Composable
internal fun <T> SegmentedControl(
    options: List<SegmentOption<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalMotoColors.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(colors.panel2)
            .border(1.dp, colors.line, RoundedCornerShape(12.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        options.forEach { option ->
            val active = option.value == selected
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (active) colors.accent else Color.Transparent)
                    .clickable { onSelect(option.value) }
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (option.icon != null) {
                    Icon(
                        imageVector = option.icon,
                        contentDescription = null,
                        tint = if (active) colors.onAccent else colors.secondary,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                }
                Text(
                    text = option.label,
                    color = if (active) colors.onAccent else colors.secondary,
                    fontFamily = OutfitFontFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

/** Titik status berdenyut di kanan atas kartu status. */
@Composable
internal fun PulseDot(color: Color, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "pulseDot")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulseDotValue"
    )
    Box(modifier = modifier.size(18.dp), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size((12 + pulse * 6).dp)
                .alpha(0.28f * (1f - pulse))
                .clip(CircleShape)
                .background(color)
        )
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(color)
        )
    }
}

/** Tide Progress: bar pil dengan garis miring yang terus bergerak. */
@Composable
internal fun TideProgress(
    progress: Float,
    gradient: List<Color>,
    modifier: Modifier = Modifier
) {
    val colors = LocalMotoColors.current
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(500, easing = FastOutSlowInEasing),
        label = "tideProgress"
    )
    val transition = rememberInfiniteTransition(label = "tideStripes")
    val stripeOffset by transition.animateFloat(
        initialValue = 0f,
        targetValue = 24f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "tideStripeOffset"
    )
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(16.dp)
            .clip(RoundedCornerShape(50))
            .background(
                if (colors.dark) Color.Black.copy(alpha = 0.28f) else colors.panel2
            )
    ) {
        val fillWidth = maxWidth * animatedProgress
        if (fillWidth > 0.dp) {
            Canvas(
                modifier = Modifier
                    .width(fillWidth)
                    .height(16.dp)
                    .clip(RoundedCornerShape(50))
            ) {
                drawRect(brush = Brush.horizontalGradient(gradient))
                var x = -size.height + stripeOffset
                while (x < size.width + size.height) {
                    drawLine(
                        color = Color.White.copy(alpha = 0.18f),
                        start = Offset(x, size.height),
                        end = Offset(x + size.height, 0f),
                        strokeWidth = 5f,
                        cap = StrokeCap.Round
                    )
                    x += 24f
                }
            }
        }
    }
}

/** Stroke Checklist: lingkaran dan centang digambar berurutan. */
@Composable
internal fun StrokeChecklist(items: List<String>) {
    val colors = LocalMotoColors.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.forEachIndexed { index, item ->
            val progress = remember(index, item) {
                androidx.compose.animation.core.Animatable(0f)
            }
            LaunchedEffect(index, item) {
                delay(index * 180L)
                progress.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(modifier = Modifier.size(22.dp)) {
                    val stroke = 2.dp.toPx()
                    drawCircle(
                        color = colors.red.copy(alpha = 0.28f),
                        radius = size.minDimension / 2f - stroke / 2f,
                        style = Stroke(width = stroke)
                    )
                    if (progress.value > 0f) {
                        drawArc(
                            color = colors.red,
                            startAngle = -90f,
                            sweepAngle = 360f * progress.value,
                            useCenter = false,
                            topLeft = Offset(stroke / 2f, stroke / 2f),
                            size = androidx.compose.ui.geometry.Size(
                                size.width - stroke,
                                size.height - stroke
                            ),
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                    }
                    val checkProgress = ((progress.value - 0.35f) / 0.65f)
                        .coerceIn(0f, 1f)
                    if (checkProgress > 0f) {
                        val start = Offset(size.width * 0.30f, size.height * 0.52f)
                        val middle = Offset(size.width * 0.45f, size.height * 0.68f)
                        val end = Offset(size.width * 0.72f, size.height * 0.34f)
                        if (checkProgress < 0.45f) {
                            val part = checkProgress / 0.45f
                            drawLine(
                                color = colors.red,
                                start = start,
                                end = Offset(
                                    start.x + (middle.x - start.x) * part,
                                    start.y + (middle.y - start.y) * part
                                ),
                                strokeWidth = stroke,
                                cap = StrokeCap.Round
                            )
                        } else {
                            drawLine(
                                color = colors.red,
                                start = start,
                                end = middle,
                                strokeWidth = stroke,
                                cap = StrokeCap.Round
                            )
                            val part = (checkProgress - 0.45f) / 0.55f
                            drawLine(
                                color = colors.red,
                                start = middle,
                                end = Offset(
                                    middle.x + (end.x - middle.x) * part,
                                    middle.y + (end.y - middle.y) * part
                                ),
                                strokeWidth = stroke,
                                cap = StrokeCap.Round
                            )
                        }
                    }
                }
                Text(
                    text = item,
                    color = colors.text,
                    fontFamily = OutfitFontFamily,
                    fontSize = 14.5.sp,
                    lineHeight = 20.sp,
                    modifier = Modifier
                        .padding(start = 10.dp)
                        .weight(1f)
                )
            }
        }
    }
}

/** Paper Fold loader: tiga kotak hijau melipat bergantian. */
@Composable
internal fun PaperFoldLoader(text: String = "Sebentar, aku cek dulu…") {
    val colors = LocalMotoColors.current
    val transition = rememberInfiniteTransition(label = "paperFold")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "paperFoldPhase"
    )
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            val boxColors = listOf(colors.accent, colors.highlight, colors.panel3)
            boxColors.forEachIndexed { index, color ->
                val localPhase = (phase + index * 0.18f) % 1f
                val fold = sin(localPhase * PI.toFloat())
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer {
                            rotationX = fold * 68f
                            scaleY = 1f - fold * 0.28f
                            cameraDistance = 8f * density
                        }
                        .clip(RoundedCornerShape(5.dp))
                        .background(color)
                        .border(1.dp, colors.line, RoundedCornerShape(5.dp))
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = text,
            color = colors.secondary,
            fontFamily = OutfitFontFamily,
            fontSize = 14.sp
        )
    }
}

internal enum class ChipTone { GREEN, AMBER, RED }

internal data class EventPresentation(
    val title: String,
    val description: String,
    val chip: String,
    val tone: ChipTone
)

internal fun eventPresentation(event: WatchEvent): EventPresentation {
    val evidence = buildString {
        if (event.cpu > 0f || event.temp > 0f) {
            append("CPU ${event.cpu.toInt()}% • suhu ${formatTemp(event.temp)}.")
        }
        if (event.threadName != null && event.threadShare != null) {
            if (isNotEmpty()) append(" ")
            append("Thread dominan ${event.threadName} (${event.threadShare.toInt()}%).")
        }
    }
    fun withEvidence(text: String): String =
        listOf(text.trim(), evidence).filter { it.isNotEmpty() }.joinToString(" ")

    return when (event.type) {
        "LOOP_TERDETEKSI" -> EventPresentation(
            title = "Loop terdeteksi",
            description = withEvidence(event.note.ifEmpty { "Pola loop lengkap." }),
            chip = "LOOP",
            tone = ChipTone.RED
        )
        "WASPADA" -> EventPresentation(
            title = "Ada yang mulai aneh",
            description = withEvidence(
                event.note.ifEmpty { "CPU tinggi, aku mengawasi." }
            ),
            chip = "AKU AWASI",
            tone = ChipTone.AMBER
        )
        "LOOP_BERHENTI" -> EventPresentation(
            title = "Loop berhenti",
            description = withEvidence(
                event.note.ifEmpty { "HP kamu aman lagi." }
            ),
            chip = "SUDAH SELESAI",
            tone = ChipTone.GREEN
        )
        "SHIZUKU_MATI" -> EventPresentation(
            title = "Shizuku mati",
            description = "Aku tidak bisa menjaga sampai Shizuku diaktifkan lagi.",
            chip = "BUTUH BANTUANMU",
            tone = ChipTone.AMBER
        )
        "FORCE_STOP" -> when {
            event.note.contains("gagal", ignoreCase = true) -> EventPresentation(
                title = "Aku gagal menghentikan loop",
                description = withEvidence(event.note),
                chip = "BUTUH BANTUANMU",
                tone = ChipTone.RED
            )
            event.note.contains("manual", ignoreCase = true) -> EventPresentation(
                title = "Loop dihentikan manual",
                description = withEvidence(event.note),
                chip = "SUDAH SELESAI",
                tone = ChipTone.GREEN
            )
            else -> EventPresentation(
                title = "Loop aku hentikan otomatis",
                description = withEvidence(event.note),
                chip = "SUDAH SELESAI",
                tone = ChipTone.GREEN
            )
        }
        "FORCE_STOP_LIMIT" -> EventPresentation(
            title = "Loop kambuh terus",
            description = withEvidence(event.note),
            chip = "BUTUH BANTUANMU",
            tone = ChipTone.AMBER
        )
        "TERMINATE" -> if (event.note.contains("gagal", ignoreCase = true)) {
            EventPresentation(
                title = "Aku gagal menghentikan proses",
                description = withEvidence(event.note),
                chip = "BUTUH BANTUANMU",
                tone = ChipTone.RED
            )
        } else {
            EventPresentation(
                title = "Proses aku hentikan",
                description = withEvidence(event.note),
                chip = "SUDAH SELESAI",
                tone = ChipTone.GREEN
            )
        }
        "FILE_DIISOLASI" -> EventPresentation(
            title = "File aku amankan",
            description = withEvidence(event.note),
            chip = "SUDAH SELESAI",
            tone = ChipTone.GREEN
        )
        "FILE_DIKEMBALIKAN" -> EventPresentation(
            title = "File aku kembalikan",
            description = withEvidence(event.note),
            chip = "SUDAH SELESAI",
            tone = ChipTone.GREEN
        )
        else -> EventPresentation(
            title = event.note.ifEmpty { event.type },
            description = evidence,
            chip = "WAJAR",
            tone = ChipTone.GREEN
        )
    }
}

@Composable
internal fun HistoryEventRow(
    number: Int,
    event: WatchEvent,
    showDivider: Boolean = true
) {
    val colors = LocalMotoColors.current
    val presentation = eventPresentation(event)
    val chipColor = when (presentation.tone) {
        ChipTone.GREEN -> colors.highlight
        ChipTone.AMBER -> colors.amber
        ChipTone.RED -> colors.red
    }
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = "%02d".format(number),
                color = colors.highlight,
                fontFamily = RedHatMonoFontFamily,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .width(32.dp)
                    .padding(top = 2.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = presentation.title,
                    color = colors.text,
                    fontFamily = OutfitFontFamily,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                if (presentation.description.isNotEmpty()) {
                    Text(
                        text = presentation.description,
                        color = colors.secondary,
                        fontFamily = OutfitFontFamily,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(top = 3.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.End) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(chipColor.copy(alpha = 0.13f))
                        .border(1.dp, chipColor.copy(alpha = 0.35f), RoundedCornerShape(50))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = presentation.chip,
                        color = chipColor,
                        fontFamily = RedHatMonoFontFamily,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
                Text(
                    text = humanTime(event.timestamp),
                    color = colors.dim,
                    fontFamily = RedHatMonoFontFamily,
                    fontSize = 11.5.sp,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
        if (showDivider) {
            HorizontalDivider(color = colors.line, thickness = 1.dp)
        }
    }
}

/**
 * Thumbnail media nyata dari MediaStore. Bila Android tidak bisa
 * memberikannya, tampilkan fallback gradien hijau dan matahari kuning
 * seperti mockup, bukan gambar karangan yang mengaku sebagai file asli.
 */
@Composable
internal fun MediaThumbnail(
    fileName: String,
    contentUri: String,
    path: String,
    isVideo: Boolean,
    size: Dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val sizePx = with(density) { size.roundToPx() }.coerceAtLeast(96)
    val bitmap by produceState<Bitmap?>(
        initialValue = null,
        contentUri,
        path,
        isVideo,
        sizePx
    ) {
        value = withContext(Dispatchers.IO) {
            loadMediaThumbnail(context, contentUri, path, isVideo, sizePx)
        }
    }
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(Color(0xFF163A27))
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(Color(0xFF2F6B45), Color(0xFF122E20))
                    )
                )
                drawCircle(
                    color = Color(0xFFFBBF24),
                    radius = this.size.minDimension * 0.16f,
                    center = Offset(this.size.width * 0.72f, this.size.height * 0.28f)
                )
                val canvasWidth = size.width
                val canvasHeight = size.height
                val mountains = Path().apply {
                    moveTo(0f, canvasHeight)
                    lineTo(canvasWidth * 0.34f, canvasHeight * 0.48f)
                    lineTo(canvasWidth * 0.56f, canvasHeight * 0.72f)
                    lineTo(canvasWidth * 0.78f, canvasHeight * 0.42f)
                    lineTo(canvasWidth, canvasHeight)
                    close()
                }
                drawPath(mountains, Color(0xFF0B2115).copy(alpha = 0.72f))
            }
        }
        if (isVideo) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.48f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
        if (fileName.contains("HDR", ignoreCase = true)) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.58f))
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "HDR",
                    color = Color.White,
                    fontFamily = RedHatMonoFontFamily,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

private fun loadMediaThumbnail(
    context: android.content.Context,
    contentUri: String,
    path: String,
    isVideo: Boolean,
    sizePx: Int
): Bitmap? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
    val targetSize = Size(sizePx, sizePx)
    if (contentUri.isNotEmpty()) {
        try {
            return context.contentResolver.loadThumbnail(
                Uri.parse(contentUri),
                targetSize,
                null
            )
        } catch (e: Exception) {
            // Lanjut ke cadangan path berkas di bawah.
        }
    }
    if (path.isEmpty()) return null
    return try {
        val file = File(path)
        if (!file.exists()) {
            null
        } else if (isVideo) {
            ThumbnailUtils.createVideoThumbnail(file, targetSize, null)
        } else {
            ThumbnailUtils.createImageThumbnail(file, targetSize, null)
        }
    } catch (e: Exception) {
        null
    }
}

@Composable
internal fun MotoToast(text: String, modifier: Modifier = Modifier) {
    val colors = LocalMotoColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.toastBackground)
            .border(1.dp, colors.toastBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Text(
            text = text,
            color = colors.toastText,
            fontFamily = OutfitFontFamily,
            fontSize = 13.5.sp,
            lineHeight = 19.sp
        )
    }
}

@Composable
internal fun RestGuardModal(
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    val colors = LocalMotoColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.scrim)
            .clickable(onClick = onCancel)
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(colors.modalBackground)
                .clickable(enabled = false) {}
                .padding(20.dp)
        ) {
            Text(
                text = "Istirahatkan penjaga?",
                color = colors.text,
                fontFamily = OutfitFontFamily,
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "Aku berhenti total dan tidak memantau sampai kamu nyalakan lagi.",
                color = colors.secondary,
                fontFamily = OutfitFontFamily,
                fontSize = 14.5.sp,
                lineHeight = 21.sp,
                modifier = Modifier.padding(top = 8.dp, bottom = 18.dp)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MotoButton(
                    text = "Batal",
                    onClick = onCancel,
                    style = MotoButtonStyle.GHOST,
                    modifier = Modifier.weight(1f)
                )
                MotoButton(
                    text = "Ya, istirahatkan",
                    onClick = onConfirm,
                    style = MotoButtonStyle.RED,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
