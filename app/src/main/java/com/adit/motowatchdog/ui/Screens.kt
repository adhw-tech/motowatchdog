package com.adit.motowatchdog.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adit.motowatchdog.data.FileScanner
import com.adit.motowatchdog.data.IsolatedFile
import com.adit.motowatchdog.data.MediaFile
import com.adit.motowatchdog.data.WatchEvent
import com.adit.motowatchdog.data.WatchSettings
import com.adit.motowatchdog.data.WatchState
import com.adit.motowatchdog.data.WatchStatus
import kotlinx.coroutines.delay
import java.util.Locale

// Layar-layar MotoWatchdog V2-6, disalin dari mockup Space.
// Data selalu nyata dari HP; contoh angka mockup tidak pernah ditampilkan.

enum class ScreenTab {
    BERANDA,
    TASK_MANAGER,
    RIWAYAT,
    PENGATURAN
}

@Composable
fun MainScreen(
    status: WatchStatus,
    history: List<WatchEvent>,
    guardEnabled: Boolean,
    darkTheme: Boolean,
    settings: WatchSettings,
    onToggleGuard: (Boolean) -> Unit,
    onToggleTheme: () -> Unit,
    onActivateShizuku: () -> Unit,
    onForceStopNow: () -> Unit,
    onShowHistory: () -> Unit,
    onRequestStopGuard: () -> Unit,
    lastLoopTime: Long? = null,
    suspects: List<MediaFile> = emptyList(),
    suspectsLoading: Boolean = false,
    suspectsError: String? = null,
    suspectsPermissionError: Boolean = false,
    isolatedCount: Int = 0,
    isolating: Boolean = false,
    onIsolateSuspect: (MediaFile) -> Unit = {},
    onDismissSuspect: (MediaFile) -> Unit = {},
    onShowIsolated: () -> Unit = {},
    onRequestMediaPermission: () -> Unit = {},
    onRetrySuspects: () -> Unit = {}
) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            now = System.currentTimeMillis()
        }
    }

    val shizukuActive = status.shizukuRunning && status.shizukuGranted
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        MotoHeader(darkTheme = darkTheme, onToggleTheme = onToggleTheme)
        Column(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!shizukuActive) {
                ShizukuCard(onActivateShizuku = onActivateShizuku)
            }

            StatusCard(
                status = status,
                guardEnabled = guardEnabled,
                shizukuActive = shizukuActive,
                now = now,
                onForceStopNow = onForceStopNow,
                onShowHistory = onShowHistory
            )

            MiniStats(status = status, guardEnabled = guardEnabled, shizukuActive = shizukuActive)

            if (
                lastLoopTime != null &&
                (suspectsLoading || suspectsError != null || suspects.isNotEmpty())
            ) {
                SuspectCard(
                    lastLoopTime = lastLoopTime,
                    suspects = suspects,
                    loading = suspectsLoading,
                    error = suspectsError,
                    permissionError = suspectsPermissionError,
                    shizukuActive = shizukuActive,
                    isolating = isolating,
                    onIsolate = onIsolateSuspect,
                    onDismiss = onDismissSuspect,
                    onRequestMediaPermission = onRequestMediaPermission,
                    onRetry = onRetrySuspects
                )
            }

            IsolatedEntry(count = isolatedCount, onClick = onShowIsolated)

            GuardCard(
                guardEnabled = guardEnabled,
                checkIntervalSec = settings.checkIntervalSec,
                onToggleGuard = onToggleGuard,
                onRequestStopGuard = onRequestStopGuard
            )

            HistoryPreviewCard(history = history, onShowHistory = onShowHistory)
        }
    }
}

@Composable
private fun ShizukuCard(onActivateShizuku: () -> Unit) {
    val colors = LocalMotoColors.current
    MotoPanel(
        modifier = Modifier.fillMaxWidth(),
        background = colors.alertCard,
        borderColor = colors.alertBorder,
        radius = 20.dp,
        contentPadding = 20.dp
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.WarningAmber,
                    contentDescription = null,
                    tint = colors.red,
                    modifier = Modifier.size(24.dp)
                )
                Text(
                    text = "Aku butuh bantuanmu.",
                    color = colors.red,
                    fontFamily = OutfitFontFamily,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(start = 9.dp)
                )
            }
            Text(
                text = "Penjaga tidak bisa bekerja karena Shizuku mati setelah " +
                    "HP restart. Nyalakan lagi, cuma 3 langkah:",
                color = colors.text,
                fontFamily = OutfitFontFamily,
                fontSize = 14.5.sp,
                lineHeight = 21.sp,
                modifier = Modifier.padding(top = 10.dp, bottom = 14.dp)
            )
            StrokeChecklist(
                items = listOf(
                    "Nyalakan WiFi atau hotspot HP",
                    "Buka aplikasi Shizuku",
                    "Ketuk Start, selesai aku langsung bekerja lagi. " +
                        "Tidak perlu kode baru."
                )
            )
            MonoLabel(
                text = "STROKE CHECKLIST · UI-MOMENTS",
                color = colors.dim,
                fontSize = 10f,
                modifier = Modifier.padding(top = 14.dp, bottom = 12.dp)
            )
            MotoButton(
                text = "Buka Shizuku",
                onClick = onActivateShizuku,
                style = MotoButtonStyle.RED,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

private data class StatusVisual(
    val label: String,
    val labelColor: Color,
    val dotColor: Color,
    val title: String,
    val titleColor: Color,
    val description: String,
    val evidenceNote: String,
    val percentText: String,
    val progress: Float,
    val gradient: List<Color>,
    val lastCheck: String,
    val cardBackground: Color,
    val cardBorder: Color
)

@Composable
private fun StatusCard(
    status: WatchStatus,
    guardEnabled: Boolean,
    shizukuActive: Boolean,
    now: Long,
    onForceStopNow: () -> Unit,
    onShowHistory: () -> Unit
) {
    val colors = LocalMotoColors.current
    val cpu = status.cpu
    val percentText = if (cpu != null) "${cpu.toInt()}%" else "—"
    val visual = when {
        !guardEnabled -> StatusVisual(
            label = "PENJAGA LAGI ISTIRAHAT",
            labelColor = colors.dim,
            dotColor = colors.dim,
            title = "Aku lagi istirahat.",
            titleColor = colors.secondary,
            description = "Aku tidak memantau MediaProvider sekarang. " +
                "Nyalakan lagi kapan pun kamu mau.",
            evidenceNote = "BERHENTI",
            percentText = "—",
            progress = 0f,
            gradient = listOf(colors.dim, colors.secondary),
            lastCheck = "Terakhir dicek: penjaga istirahat",
            cardBackground = colors.panel,
            cardBorder = colors.line
        )
        !shizukuActive -> StatusVisual(
            label = "AKU BELUM BISA MENJAGA",
            labelColor = colors.warnLabel,
            dotColor = colors.amber,
            title = "Aku belum bisa menjaga.",
            titleColor = colors.amber,
            description = "Shizuku mati, jadi aku belum tahu MediaProvider " +
                "bekerja sekeras apa.",
            evidenceNote = "TIDAK TERBACA",
            percentText = "—",
            progress = 0f,
            gradient = listOf(Color(0xFFD97706), colors.amber),
            lastCheck = lastCheckText(status.lastCheck, now),
            cardBackground = colors.warnCard,
            cardBorder = colors.warnBorder
        )
        status.state == WatchState.MUTER -> {
            val label: String
            val description: String
            when (status.autoStopOutcome) {
                "STOPPED" -> {
                    label = "SUDAH AKU HENTIKAN"
                    description = "MediaProvider berputar terus. " +
                        "Aku sudah menghentikannya otomatis."
                }
                "LIMIT" -> {
                    label = "AKU BUTUH BANTUANMU"
                    description = "MediaProvider berputar terus dan batas " +
                        "hentikan otomatis sudah tercapai. Ketuk Hentikan " +
                        "Sekarang untuk menghentikannya manual."
                }
                "FAILED" -> {
                    label = "AKU BUTUH BANTUANMU"
                    description = "MediaProvider berputar terus, tapi perintah " +
                        "hentikan otomatis tidak jalan. Ketuk Hentikan " +
                        "Sekarang untuk mencoba manual."
                }
                "DISABLED" -> {
                    label = "AKU MENUNGGU KAMU"
                    description = "MediaProvider berputar terus. Hentikan " +
                        "otomatis sedang mati, jadi ketuk Hentikan Sekarang " +
                        "kalau mau aku hentikan."
                }
                else -> {
                    label = "SEDANG AKU HENTIKAN"
                    description = "MediaProvider berputar terus. " +
                        "Aku sedang menghentikannya otomatis."
                }
            }
            StatusVisual(
                label = label,
                labelColor = colors.alertLabel,
                dotColor = colors.red,
                title = "Baterai sedang terkuras!",
                titleColor = colors.red,
                description = description,
                evidenceNote = "BERPUTAR TERUS",
                percentText = percentText,
                progress = 1f,
                gradient = listOf(colors.redButton, colors.red),
                lastCheck = lastCheckText(status.lastCheck, now),
                cardBackground = colors.alertCard,
                cardBorder = colors.alertBorder
            )
        }
        status.state == WatchState.WASPADA -> StatusVisual(
            label = "AKU SEDANG MENGAWASI",
            labelColor = colors.warnLabel,
            dotColor = colors.amber,
            title = "Ada yang mulai aneh.",
            titleColor = colors.amber,
            description = "Satu aplikasi sistem mulai bekerja keras. Aku awasi " +
                "dulu — kalau makin keras atau berlanjut, aku hentikan.",
            evidenceNote = "BEKERJA KERAS",
            percentText = percentText,
            progress = ((cpu ?: 0f) / 100f).coerceIn(0f, 1f),
            gradient = listOf(Color(0xFFD97706), colors.amber),
            lastCheck = lastCheckText(status.lastCheck, now) + ", aku awasi terus",
            cardBackground = colors.warnCard,
            cardBorder = colors.warnBorder
        )
        else -> StatusVisual(
            label = "AKU LAGI BERJAGA",
            labelColor = colors.secondary,
            dotColor = colors.accent,
            title = "HP kamu aman.",
            titleColor = colors.highlight,
            description = if (cpu != null) {
                "Aku lagi berjaga. Tidak ada aplikasi yang bekerja berlebihan."
            } else {
                "Aku lagi berjaga. Cek pertama sebentar lagi, lalu aku tahu " +
                    "MediaProvider bekerja sekeras apa."
            },
            evidenceNote = if (cpu != null) "NORMAL" else "MENGECEK",
            percentText = percentText,
            progress = ((cpu ?: 0f) / 100f).coerceIn(0f, 1f),
            gradient = listOf(colors.accent, colors.highlight),
            lastCheck = lastCheckText(status.lastCheck, now),
            cardBackground = colors.calmCard,
            cardBorder = colors.calmBorder
        )
    }

    MotoPanel(
        modifier = Modifier.fillMaxWidth(),
        background = visual.cardBackground,
        borderColor = visual.cardBorder,
        radius = 20.dp,
        contentPadding = 20.dp
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MonoLabel(
                    text = visual.label,
                    color = visual.labelColor,
                    modifier = Modifier.weight(1f)
                )
                PulseDot(color = visual.dotColor)
            }
            Text(
                text = visual.title,
                color = visual.titleColor,
                fontFamily = OutfitFontFamily,
                fontSize = 41.sp,
                lineHeight = 45.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier.padding(top = 12.dp)
            )
            Text(
                text = visual.description,
                color = colors.secondary,
                fontFamily = OutfitFontFamily,
                fontSize = 14.5.sp,
                lineHeight = 21.sp,
                modifier = Modifier.padding(top = 10.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MonoLabel(
                    text = "MEDIAPROVIDER · ${visual.evidenceNote}",
                    color = colors.secondary,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = visual.percentText,
                    color = colors.text,
                    fontFamily = RedHatMonoFontFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            TideProgress(progress = visual.progress, gradient = visual.gradient)
            Text(
                text = visual.lastCheck,
                color = colors.dim,
                fontFamily = OutfitFontFamily,
                fontSize = 12.5.sp,
                modifier = Modifier.padding(top = 10.dp)
            )
            if (guardEnabled && shizukuActive && status.state == WatchState.MUTER) {
                Row(
                    modifier = Modifier.padding(top = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MotoButton(
                        text = "Lihat riwayat",
                        onClick = onShowHistory,
                        style = MotoButtonStyle.GHOST,
                        modifier = Modifier.weight(1f)
                    )
                    MotoButton(
                        text = "Hentikan Sekarang",
                        onClick = onForceStopNow,
                        style = MotoButtonStyle.RED,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniStats(
    status: WatchStatus,
    guardEnabled: Boolean,
    shizukuActive: Boolean
) {
    val colors = LocalMotoColors.current
    val cpuColor = when {
        !guardEnabled || !shizukuActive -> colors.dim
        status.state == WatchState.MUTER -> colors.red
        status.state == WatchState.WASPADA -> colors.amber
        else -> colors.highlight
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        MiniStat(
            label = "CPU\nMediaProvider",
            value = if (guardEnabled && shizukuActive && status.cpu != null) {
                status.cpu.toInt().toString()
            } else {
                "—"
            },
            unit = if (guardEnabled && shizukuActive && status.cpu != null) "%" else "",
            valueColor = cpuColor,
            modifier = Modifier.weight(1f)
        )
        MiniStat(
            label = "Suhu baterai",
            value = if (status.temp != null) {
                String.format(Locale("id"), "%.1f", status.temp)
            } else {
                "—"
            },
            unit = if (status.temp != null) "°C" else "",
            valueColor = colors.text,
            modifier = Modifier.weight(1f)
        )
        MiniStat(
            label = "Shizuku",
            value = if (shizukuActive) "AKTIF" else "MATI",
            unit = "",
            valueColor = if (shizukuActive) colors.highlight else colors.red,
            valueSize = 17f,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun MiniStat(
    label: String,
    value: String,
    unit: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
    valueSize: Float = 21f
) {
    val colors = LocalMotoColors.current
    MotoPanel(
        modifier = modifier,
        background = colors.panel,
        borderColor = colors.line,
        radius = 16.dp,
        contentPadding = 12.dp
    ) {
        Column {
            Text(
                text = label,
                color = colors.secondary,
                fontFamily = OutfitFontFamily,
                fontSize = 11.5.sp,
                lineHeight = 15.sp,
                modifier = Modifier.height(30.dp)
            )
            Row(
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier.padding(top = 8.dp)
            ) {
                Text(
                    text = value,
                    color = valueColor,
                    fontFamily = RedHatMonoFontFamily,
                    fontSize = valueSize.sp,
                    lineHeight = (valueSize + 3).sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                if (unit.isNotEmpty()) {
                    Text(
                        text = unit,
                        color = valueColor,
                        fontFamily = RedHatMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 2.dp, bottom = 2.dp)
                    )
                }
            }
        }
    }
}

private fun mediaKind(file: MediaFile): String {
    if (file.isVideo) return "video"
    val ext = file.name.substringAfterLast('.', "").lowercase(Locale("id"))
    return when (ext) {
        "jpg", "jpeg", "png", "webp", "heic", "heif", "gif" -> "foto"
        "mp4", "mkv", "mov", "webm", "3gp" -> "video"
        else -> "file"
    }
}

private fun countWord(count: Int): String = when (count) {
    2 -> "Dua"
    3 -> "Tiga"
    4 -> "Empat"
    5 -> "Lima"
    else -> count.toString()
}

private fun suspectTitle(suspects: List<MediaFile>): String {
    if (suspects.isEmpty()) return "File yang mungkin jadi pemicu"
    val kinds = suspects.map { mediaKind(it) }.toSet()
    if (kinds.size > 1) return "File-file ini mungkin penyebabnya"
    val kind = kinds.first()
    return if (suspects.size == 1) {
        when (kind) {
            "foto" -> "Foto ini mungkin penyebabnya"
            "video" -> "Video ini mungkin penyebabnya"
            else -> "File ini mungkin penyebabnya"
        }
    } else {
        "${countWord(suspects.size)} $kind ini mungkin penyebabnya"
    }
}

@Composable
private fun SuspectCard(
    lastLoopTime: Long,
    suspects: List<MediaFile>,
    loading: Boolean,
    error: String?,
    permissionError: Boolean,
    shizukuActive: Boolean,
    isolating: Boolean,
    onIsolate: (MediaFile) -> Unit,
    onDismiss: (MediaFile) -> Unit,
    onRequestMediaPermission: () -> Unit,
    onRetry: () -> Unit
) {
    val colors = LocalMotoColors.current
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(colors.suspectTop, colors.suspectBottom)
                )
            )
            .border(1.dp, colors.suspectBorder, shape)
            .padding(16.dp)
    ) {
        Column {
            MonoLabel(text = "YANG AKU CURIGAI", color = colors.amber)
            Text(
                text = when {
                    loading -> "Aku sedang mencari file pemicu"
                    error != null -> "Aku belum bisa memeriksa file pemicu"
                    else -> suspectTitle(suspects)
                },
                color = colors.text,
                fontFamily = OutfitFontFamily,
                fontSize = 18.sp,
                lineHeight = 23.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(top = 8.dp)
            )
            Text(
                text = when {
                    loading -> "Sebentar, aku lihat file media yang masuk " +
                        "di sekitar loop ${humanTime(lastLoopTime)}."
                    error != null -> error
                    else -> "Masuk di sekitar loop ${humanTime(lastLoopTime)}: " +
                        suspects.joinToString(", ") { it.name } +
                        ". Kalau diamankan, file dipindah dan tidak dihapus."
                },
                color = colors.secondary,
                fontFamily = OutfitFontFamily,
                fontSize = 13.5.sp,
                lineHeight = 20.sp,
                modifier = Modifier.padding(top = 6.dp)
            )

            when {
                loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        PaperFoldLoader("Sebentar, aku cek dulu…")
                    }
                }
                error != null -> {
                    Spacer(modifier = Modifier.height(14.dp))
                    if (permissionError) {
                        MotoButton(
                            text = "Minta Izin Media",
                            onClick = onRequestMediaPermission,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        MotoButton(
                            text = "Coba lagi",
                            onClick = onRetry,
                            style = MotoButtonStyle.GHOST,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                else -> {
                    suspects.forEachIndexed { index, file ->
                        if (index > 0) {
                            HorizontalDivider(
                                color = colors.line,
                                modifier = Modifier.padding(vertical = 14.dp)
                            )
                        } else {
                            Spacer(modifier = Modifier.height(14.dp))
                        }
                        SuspectRow(
                            file = file,
                            isolateEnabled = shizukuActive && !isolating,
                            onIsolate = { onIsolate(file) },
                            onDismiss = { onDismiss(file) }
                        )
                    }
                }
            }

            if (!shizukuActive && suspects.isNotEmpty()) {
                Text(
                    text = "Shizuku mati — aku belum bisa memindahkan file " +
                        "sampai Shizuku aktif.",
                    color = colors.amber,
                    fontFamily = OutfitFontFamily,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun SuspectRow(
    file: MediaFile,
    isolateEnabled: Boolean,
    onIsolate: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalMotoColors.current
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MediaThumbnail(
                fileName = file.name,
                contentUri = file.contentUri,
                path = file.path,
                isVideo = file.isVideo,
                size = 74.dp
            )
            Column(
                modifier = Modifier
                    .padding(start = 12.dp)
                    .weight(1f)
            ) {
                Text(
                    text = file.name,
                    color = colors.text,
                    fontFamily = OutfitFontFamily,
                    fontSize = 14.5.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${file.folder} • ${FileScanner.formatSize(file.size)} • " +
                        humanTime(file.addedAt),
                    color = colors.secondary,
                    fontFamily = OutfitFontFamily,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
        Row(
            modifier = Modifier.padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MotoButton(
                text = "Amankan ${mediaKind(file)}",
                onClick = onIsolate,
                enabled = isolateEnabled,
                modifier = Modifier.weight(1f)
            )
            MotoButton(
                text = "Biarkan",
                onClick = onDismiss,
                style = MotoButtonStyle.GHOST,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun IsolatedEntry(count: Int, onClick: () -> Unit) {
    val colors = LocalMotoColors.current
    MotoPanel(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        background = colors.panel,
        borderColor = colors.line,
        radius = 16.dp,
        contentPadding = 14.dp
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(colors.panel3),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Folder,
                    contentDescription = null,
                    tint = colors.highlight,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(
                modifier = Modifier
                    .padding(start = 12.dp)
                    .weight(1f)
            ) {
                Text(
                    text = "File yang aku amankan",
                    color = colors.text,
                    fontFamily = OutfitFontFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (count == 0) {
                        "Belum ada file yang diamankan."
                    } else {
                        "$count file tersimpan aman, tidak ada yang dihapus."
                    },
                    color = colors.secondary,
                    fontFamily = OutfitFontFamily,
                    fontSize = 12.5.sp,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            Icon(
                imageVector = Icons.Filled.ChevronRight,
                contentDescription = "Buka file yang aku amankan",
                tint = colors.dim,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun GuardCard(
    guardEnabled: Boolean,
    checkIntervalSec: Int,
    onToggleGuard: (Boolean) -> Unit,
    onRequestStopGuard: () -> Unit
) {
    val colors = LocalMotoColors.current
    MotoPanel(modifier = Modifier.fillMaxWidth()) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Penjaga aktif",
                        color = colors.text,
                        fontFamily = OutfitFontFamily,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (guardEnabled) {
                            "Aku berjaga terus, dan nyala lagi sendiri kalau " +
                                "ada yang mematikan paksa. Aku cek tiap " +
                                "$checkIntervalSec detik."
                        } else {
                            "Aku lagi berhenti memantau. Nyalakan lagi kapan " +
                                "pun kamu mau."
                        },
                        color = colors.secondary,
                        fontFamily = OutfitFontFamily,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        modifier = Modifier.padding(top = 4.dp, end = 12.dp)
                    )
                }
                InkSwitch(checked = guardEnabled, onCheckedChange = onToggleGuard)
            }
            MonoLabel(
                text = "INK SWITCH · UI-MOMENTS",
                color = colors.dim,
                fontSize = 10f,
                modifier = Modifier.padding(top = 12.dp, bottom = 12.dp)
            )
            MotoButton(
                text = "Istirahatkan penjaga",
                onClick = onRequestStopGuard,
                style = MotoButtonStyle.GHOST,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun HistoryPreviewCard(
    history: List<WatchEvent>,
    onShowHistory: () -> Unit
) {
    val colors = LocalMotoColors.current
    MotoPanel(modifier = Modifier.fillMaxWidth()) {
        Column {
            Text(
                text = "Yang terakhir terjadi",
                color = colors.text,
                fontFamily = OutfitFontFamily,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold
            )
            if (history.isEmpty()) {
                Text(
                    text = "Belum ada kejadian. Aku mulai mencatat setelah cek pertama.",
                    color = colors.secondary,
                    fontFamily = OutfitFontFamily,
                    fontSize = 13.5.sp,
                    lineHeight = 20.sp,
                    modifier = Modifier.padding(top = 10.dp)
                )
            } else {
                history.take(3).forEachIndexed { index, event ->
                    HistoryEventRow(
                        number = index + 1,
                        event = event,
                        showDivider = index < minOf(3, history.size) - 1
                    )
                }
            }
            MotoButton(
                text = "Lihat semua",
                onClick = onShowHistory,
                style = MotoButtonStyle.GHOST,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
            )
        }
    }
}

@Composable
fun HistoryScreen(
    history: List<WatchEvent>,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit
) {
    val colors = LocalMotoColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        MotoHeader(darkTheme = darkTheme, onToggleTheme = onToggleTheme)
        ScreenHeading(
            title = "Yang sudah terjadi",
            subtitle = "Semua yang pernah aku tangani aku tulis seperti cerita, " +
                "bukan log mesin. Yang wajar pun aku catat."
        )
        Column(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MotoPanel(modifier = Modifier.fillMaxWidth()) {
                Column {
                    if (history.isEmpty()) {
                        Text(
                            text = "Belum ada kejadian yang tercatat. Begitu ada " +
                                "yang aku tangani, ceritanya aku tulis di sini.",
                            color = colors.secondary,
                            fontFamily = OutfitFontFamily,
                            fontSize = 14.sp,
                            lineHeight = 21.sp
                        )
                    } else {
                        history.forEachIndexed { index, event ->
                            HistoryEventRow(
                                number = index + 1,
                                event = event,
                                showDivider = index < history.lastIndex
                            )
                        }
                    }
                }
            }
            MotoPanel(modifier = Modifier.fillMaxWidth()) {
                Column {
                    Text(
                        text = "Kenapa riwayat ini penting",
                        color = colors.text,
                        fontFamily = OutfitFontFamily,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Dulu loop MediaProvider bisa berputar lama tanpa " +
                            "catatan sama sekali, jadi penyebabnya sulit dilacak. " +
                            "Sekarang setiap kejadian aku tulis dengan jam, CPU, " +
                            "suhu, dan aturan yang menangkapnya. Dari catatan " +
                            "itulah pola baru bisa dikenali, bukan ditebak.",
                        color = colors.secondary,
                        fontFamily = OutfitFontFamily,
                        fontSize = 13.5.sp,
                        lineHeight = 20.sp,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun IsolatedFilesScreen(
    files: List<IsolatedFile>,
    shizukuActive: Boolean,
    isolating: Boolean,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onRestore: (IsolatedFile) -> Unit,
    onBack: () -> Unit
) {
    val colors = LocalMotoColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        MotoHeader(darkTheme = darkTheme, onToggleTheme = onToggleTheme)
        ScreenHeading(
            title = "File yang aku amankan",
            subtitle = "File-file ini aku pindahkan supaya tidak dibaca terus. " +
                "Tidak ada yang dihapus, bisa dikembalikan kapan saja.",
            onBack = onBack
        )
        Column(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!shizukuActive) {
                MotoPanel(
                    modifier = Modifier.fillMaxWidth(),
                    background = colors.warnCard,
                    borderColor = colors.warnBorder
                ) {
                    Text(
                        text = "Shizuku mati — aku belum bisa mengembalikan file " +
                            "sampai Shizuku aktif.",
                        color = colors.amber,
                        fontFamily = OutfitFontFamily,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                }
            }

            MotoPanel(modifier = Modifier.fillMaxWidth()) {
                Column {
                    if (files.isEmpty()) {
                        Text(
                            text = "Tidak ada file yang diamankan. Semua foto " +
                                "sudah kembali ke galeri.",
                            color = colors.secondary,
                            fontFamily = OutfitFontFamily,
                            fontSize = 14.sp,
                            lineHeight = 21.sp
                        )
                    } else {
                        files.forEachIndexed { index, file ->
                            if (index > 0) {
                                HorizontalDivider(
                                    color = colors.line,
                                    modifier = Modifier.padding(vertical = 14.dp)
                                )
                            }
                            IsolatedFileRow(
                                file = file,
                                restoreEnabled = shizukuActive && !isolating,
                                onRestore = { onRestore(file) }
                            )
                        }
                    }
                }
            }

            MotoPanel(modifier = Modifier.fillMaxWidth()) {
                Column {
                    Text(
                        text = "Ke mana file-nya pergi?",
                        color = colors.text,
                        fontFamily = OutfitFontFamily,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "File dipindah ke /sdcard/Download/.isolated. " +
                            "Isinya utuh, tidak dihapus, dan folder itu disembunyikan " +
                            "dari galeri supaya MediaProvider tidak membacanya terus. " +
                            "Tombol Kembalikan memindahkannya lagi ke lokasi asal.",
                        color = colors.secondary,
                        fontFamily = OutfitFontFamily,
                        fontSize = 13.5.sp,
                        lineHeight = 20.sp,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun IsolatedFileRow(
    file: IsolatedFile,
    restoreEnabled: Boolean,
    onRestore: () -> Unit
) {
    val colors = LocalMotoColors.current
    val isVideo = file.fileName.substringAfterLast('.', "")
        .lowercase(Locale("id")) in setOf("mp4", "mkv", "mov", "webm", "3gp")
    Row(verticalAlignment = Alignment.CenterVertically) {
        MediaThumbnail(
            fileName = file.fileName,
            contentUri = "",
            path = file.isolatedPath,
            isVideo = isVideo,
            size = 52.dp
        )
        Column(
            modifier = Modifier
                .padding(start = 12.dp)
                .weight(1f)
        ) {
            Text(
                text = file.fileName,
                color = colors.text,
                fontFamily = RedHatMonoFontFamily,
                fontSize = 14.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Aku amankan ${humanTime(file.isolatedAt)} • " +
                    "${FileScanner.formatSize(file.size)}\nAsal: ${file.originalPath}",
                color = colors.secondary,
                fontFamily = OutfitFontFamily,
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        MotoButton(
            text = "Kembalikan",
            onClick = onRestore,
            style = MotoButtonStyle.GHOST,
            enabled = restoreEnabled,
            height = 40.dp,
            modifier = Modifier.width(112.dp)
        )
    }
}

@Composable
fun SettingsScreen(
    darkTheme: Boolean,
    guardEnabled: Boolean,
    settings: WatchSettings,
    shizukuRunning: Boolean,
    shizukuGranted: Boolean,
    batteryOptimizationIgnored: Boolean,
    onToggleTheme: (Boolean) -> Unit,
    onToggleGuard: (Boolean) -> Unit,
    onPatternRecognitionChange: (Boolean) -> Unit,
    onAutoStopChange: (Boolean) -> Unit,
    onCpuThresholdChange: (Int) -> Unit,
    onCheckIntervalChange: (Int) -> Unit,
    onStickyNotificationsChange: (Boolean) -> Unit,
    onOpenShizuku: () -> Unit,
    onRequestBatteryOptimization: () -> Unit,
    onRequestStopGuard: () -> Unit
) {
    val colors = LocalMotoColors.current
    val shizukuActive = shizukuRunning && shizukuGranted
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        MotoHeader(
            darkTheme = darkTheme,
            onToggleTheme = { onToggleTheme(!darkTheme) }
        )
        ScreenHeading(
            title = "Pengaturan",
            subtitle = "Atur caraku berjaga. Aku tidak dibuat lebih gampang panik, " +
                "aku cuma lebih pintar mengenali mana loop, mana kerja biasa."
        )
        Column(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MotoPanel(modifier = Modifier.fillMaxWidth()) {
                Column {
                    SettingSwitchRow(
                        title = "Penjaga aktif",
                        description = "Selama ini menyala aku memantau HP-mu terus. " +
                            "Matikan hanya kalau kamu memang mau aku berhenti.",
                        checked = guardEnabled,
                        onCheckedChange = onToggleGuard
                    )
                    if (!shizukuActive) {
                        Text(
                            text = "Shizuku sedang mati, jadi penjaga belum bisa " +
                                "membaca MediaProvider.",
                            color = colors.amber,
                            fontFamily = OutfitFontFamily,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            modifier = Modifier.padding(top = 12.dp)
                        )
                        MotoButton(
                            text = "Buka Shizuku",
                            onClick = onOpenShizuku,
                            style = MotoButtonStyle.RED,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp)
                        )
                    }
                    if (!batteryOptimizationIgnored) {
                        Text(
                            text = "Optimasi baterai masih aktif — aku bisa " +
                                "dimatikan sistem saat HP tidur.",
                            color = colors.amber,
                            fontFamily = OutfitFontFamily,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            modifier = Modifier.padding(top = 12.dp)
                        )
                        MotoButton(
                            text = "Minta Lewati Optimasi Baterai",
                            onClick = onRequestBatteryOptimization,
                            style = MotoButtonStyle.GHOST,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp)
                        )
                    }
                }
            }

            MotoPanel(modifier = Modifier.fillMaxWidth()) {
                Column {
                    Text(
                        text = "Mode Terang",
                        color = colors.text,
                        fontFamily = OutfitFontFamily,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Terang silau di luar ruangan, Gelap nyaman dan " +
                            "hemat baterai. Berlaku di semua layar.",
                        color = colors.secondary,
                        fontFamily = OutfitFontFamily,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
                    )
                    SegmentedControl(
                        options = listOf(
                            SegmentOption(true, "Gelap", Icons.Filled.DarkMode),
                            SegmentOption(false, "Terang", Icons.Filled.LightMode)
                        ),
                        selected = darkTheme,
                        onSelect = onToggleTheme,
                        modifier = Modifier.fillMaxWidth()
                    )
                    MonoLabel(
                        text = "GANTI CEPAT · IKON MATAHARI/BULAN KANAN ATAS",
                        color = colors.dim,
                        fontSize = 10f,
                        modifier = Modifier.padding(top = 12.dp)
                    )
                }
            }

            MotoPanel(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = 0.dp
            ) {
                Column {
                    SettingSwitchRow(
                        title = "Kenali pola loop",
                        description = "Satu thread sendirian terlalu lama, bukan " +
                            "sekadar CPU tinggi.",
                        checked = settings.patternRecognition,
                        onCheckedChange = onPatternRecognitionChange,
                        modifier = Modifier.padding(14.dp)
                    )
                    HorizontalDivider(color = colors.line)
                    SettingSwitchRow(
                        title = "Hentikan otomatis lewat Shizuku",
                        description = "Loop langsung kuhentikan, tidak menunggu kamu.",
                        checked = settings.autoStop,
                        onCheckedChange = onAutoStopChange,
                        modifier = Modifier.padding(14.dp)
                    )
                    HorizontalDivider(color = colors.line)
                    SettingSegmentRow(
                        title = "Seberapa keras itu terlalu keras",
                        description = "CPU di atas angka ini, plus polanya cocok.",
                        options = listOf(
                            SegmentOption(80, "80"),
                            SegmentOption(90, "90"),
                            SegmentOption(100, "100")
                        ),
                        selected = settings.cpuThreshold,
                        onSelect = onCpuThresholdChange
                    )
                    HorizontalDivider(color = colors.line)
                    SettingSegmentRow(
                        title = "Seberapa sering aku cek",
                        description = "Jeda pemeriksaan MediaProvider.",
                        options = listOf(
                            SegmentOption(15, "15"),
                            SegmentOption(30, "30"),
                            SegmentOption(60, "60")
                        ),
                        selected = settings.checkIntervalSec,
                        onSelect = onCheckIntervalChange,
                        suffix = "dtk"
                    )
                    HorizontalDivider(color = colors.line)
                    SettingSwitchRow(
                        title = "Notifikasi yang tidak hilang",
                        description = "Notifikasiku tetap nempel sampai kamu buka.",
                        checked = settings.stickyNotifications,
                        onCheckedChange = onStickyNotificationsChange,
                        modifier = Modifier.padding(14.dp)
                    )
                    HorizontalDivider(color = colors.line)
                    Text(
                        text = detectionInfoText(settings),
                        color = colors.secondary,
                        fontFamily = OutfitFontFamily,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }

            Text(
                text = "Begini caraku memberi kabar",
                color = colors.text,
                fontFamily = OutfitFontFamily,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(top = 4.dp)
            )
            NotificationExample(
                title = "Sudah aku hentikan",
                body = "MediaProvider aku force-stop. Aku awasi apakah kambuh lagi.",
                time = "baru saja",
                warning = false
            )
            NotificationExample(
                title = "Aku butuh bantuanmu",
                body = "Shizuku mati setelah HP restart. Buka MotoWatchdog, " +
                    "cuma 3 langkah untuk menyalakannya lagi.",
                time = "baru saja",
                warning = true
            )

            MotoPanel(
                modifier = Modifier.fillMaxWidth(),
                background = colors.panel,
                borderColor = colors.red.copy(alpha = 0.35f)
            ) {
                Column {
                    Text(
                        text = "Istirahatkan penjaga",
                        color = colors.red,
                        fontFamily = OutfitFontFamily,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Kadang kamu memang butuh aku berhenti sebentar. " +
                            "Ini tombol resminya: aku berhenti total sampai kamu " +
                            "nyalakan lagi. Dari luar, aku sulit dimatikan.",
                        color = colors.secondary,
                        fontFamily = OutfitFontFamily,
                        fontSize = 13.5.sp,
                        lineHeight = 20.sp,
                        modifier = Modifier.padding(top = 8.dp, bottom = 14.dp)
                    )
                    MotoButton(
                        text = "Istirahatkan penjaga",
                        onClick = onRequestStopGuard,
                        style = MotoButtonStyle.RED,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            MotoPanel(modifier = Modifier.fillMaxWidth()) {
                Column {
                    Text(
                        text = "Tentang",
                        color = colors.text,
                        fontFamily = OutfitFontFamily,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "MotoWatchdog v2 — penjaga HP yang bicara manusia. " +
                            "Aku memantau aplikasi yang bekerja berlebihan dan " +
                            "menghentikan yang menguras baterai.",
                        color = colors.secondary,
                        fontFamily = OutfitFontFamily,
                        fontSize = 13.5.sp,
                        lineHeight = 20.sp,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    Text(
                        text = "MotoWatchdog 2.0-v2-6.1",
                        color = colors.dim,
                        fontFamily = RedHatMonoFontFamily,
                        fontSize = 11.5.sp,
                        modifier = Modifier.padding(top = 12.dp)
                    )
                    Text(
                        text = "Dibuat oleh adhw",
                        color = colors.text,
                        fontFamily = OutfitFontFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
    }
}

private fun detectionInfoText(settings: WatchSettings): String {
    val patternText = if (settings.patternRecognition) {
        "A. Satu thread mendominasi: CPU di atas ${settings.cpuThreshold}% " +
            "dan satu thread minimal 70% selama 1 menit. " +
            "B. CPU di atas 150% selama 1 menit."
    } else {
        "Pengenalan pola sedang mati, jadi aturan A dan B tidak jalan."
    }
    val autoText = if (settings.autoStop) {
        "Force-stop otomatis maks 3 kali per jam."
    } else {
        "Hentikan otomatis sedang mati; tombol manual tetap ada."
    }
    return "$patternText C. Jaring pengaman: CPU di atas 80% selama 5 menit. " +
        "Aku cek tiap ${settings.checkIntervalSec} detik; suhu hanya kucatat, " +
        "bukan syarat. $autoText"
}

@Composable
private fun SettingSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalMotoColors.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 14.dp)
        ) {
            Text(
                text = title,
                color = colors.text,
                fontFamily = OutfitFontFamily,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = description,
                color = colors.secondary,
                fontFamily = OutfitFontFamily,
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                modifier = Modifier.padding(top = 3.dp)
            )
        }
        InkSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingSegmentRow(
    title: String,
    description: String,
    options: List<SegmentOption<Int>>,
    selected: Int,
    onSelect: (Int) -> Unit,
    suffix: String? = null
) {
    val colors = LocalMotoColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(
                text = title,
                color = colors.text,
                fontFamily = OutfitFontFamily,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = description,
                color = colors.secondary,
                fontFamily = OutfitFontFamily,
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                modifier = Modifier.padding(top = 3.dp)
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            SegmentedControl(
                options = options,
                selected = selected,
                onSelect = onSelect,
                modifier = Modifier.width(150.dp)
            )
            if (suffix != null) {
                Text(
                    text = suffix,
                    color = colors.dim,
                    fontFamily = RedHatMonoFontFamily,
                    fontSize = 10.5.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun NotificationExample(
    title: String,
    body: String,
    time: String,
    warning: Boolean
) {
    val colors = LocalMotoColors.current
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color(0xFFF4F6F4))
            .border(1.dp, colors.line, shape)
            .padding(14.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(if (warning) Color(0xFFF59E0B) else colors.accent),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (warning) {
                    Icons.Filled.WarningAmber
                } else {
                    Icons.Filled.Shield
                },
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(
            modifier = Modifier
                .padding(start = 12.dp)
                .weight(1f)
        ) {
            Text(
                text = title,
                color = Color(0xFF12241A),
                fontFamily = OutfitFontFamily,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = body,
                color = Color(0xFF43544A),
                fontFamily = OutfitFontFamily,
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                modifier = Modifier.padding(top = 3.dp)
            )
        }
        Text(
            text = time,
            color = Color(0xFF7A8A7F),
            fontFamily = RedHatMonoFontFamily,
            fontSize = 11.sp,
            modifier = Modifier.padding(start = 10.dp)
        )
    }
}

/** Dock mengambang Leaf Tabs: tab aktif berbentuk daun hijau. */
@Composable
fun BottomDock(current: ScreenTab, onSelect: (ScreenTab) -> Unit) {
    val colors = LocalMotoColors.current
    val items = listOf(
        Triple(ScreenTab.BERANDA, "Beranda", Icons.Filled.Shield),
        Triple(ScreenTab.TASK_MANAGER, "Task Manager", Icons.Filled.List),
        Triple(ScreenTab.RIWAYAT, "Riwayat", Icons.Filled.History),
        Triple(ScreenTab.PENGATURAN, "Pengaturan", Icons.Filled.Settings)
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(colors.dock)
                .border(1.dp, colors.accent.copy(alpha = 0.28f), RoundedCornerShape(26.dp))
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items.forEach { (tab, label, icon) ->
                val active = current == tab
                val shape = if (active) {
                    RoundedCornerShape(
                        topStart = 22.dp,
                        topEnd = 7.dp,
                        bottomEnd = 22.dp,
                        bottomStart = 7.dp
                    )
                } else {
                    RoundedCornerShape(14.dp)
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .clip(shape)
                        .background(if (active) colors.accent else Color.Transparent)
                        .clickable { onSelect(tab) }
                        .padding(horizontal = 2.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = if (active) colors.onAccent else colors.secondary,
                        modifier = Modifier.size(21.dp)
                    )
                    Text(
                        text = label,
                        color = if (active) colors.onAccent else colors.secondary,
                        fontFamily = OutfitFontFamily,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
        }
    }
}
