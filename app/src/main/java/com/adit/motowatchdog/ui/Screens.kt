package com.adit.motowatchdog.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adit.motowatchdog.data.FileScanner
import com.adit.motowatchdog.data.IsolatedFile
import com.adit.motowatchdog.data.MediaFile
import com.adit.motowatchdog.data.WatchEvent
import com.adit.motowatchdog.data.WatchState
import com.adit.motowatchdog.data.WatchStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun formatTime(timestamp: Long): String =
    SimpleDateFormat("HH:mm", Locale("id")).format(Date(timestamp))

private fun formatDateTime(timestamp: Long): String =
    SimpleDateFormat("dd MMM HH:mm", Locale("id")).format(Date(timestamp))

private fun eventLabel(type: String): String = when (type) {
    "LOOP_TERDETEKSI" -> "Loop terdeteksi"
    "WASPADA" -> "Waspada — CPU tinggi"
    "LOOP_BERHENTI" -> "Loop berhenti"
    "SHIZUKU_MATI" -> "Shizuku mati"
    "FORCE_STOP" -> "Force-stop MediaProvider"
    "FORCE_STOP_LIMIT" -> "Batas force-stop tercapai"
    "TERMINATE" -> "Proses dimatikan"
    "FILE_DIISOLASI" -> "File diisolasi"
    "FILE_DIKEMBALIKAN" -> "File dikembalikan"
    else -> type
}

/** Tujuan navigasi dock bawah (Leaf Tabs, UI_DESIGN-v2.md). */
enum class ScreenTab {
    BERANDA,
    TASK_MANAGER,
    RIWAYAT,
    PENGATURAN
}

/** Layar utama — satu layar, langsung terlihat tenang atau muter. */
@Composable
fun MainScreen(
    status: WatchStatus,
    history: List<WatchEvent>,
    guardEnabled: Boolean,
    darkTheme: Boolean,
    onToggleGuard: (Boolean) -> Unit,
    onToggleTheme: () -> Unit,
    onActivateShizuku: () -> Unit,
    onForceStopNow: () -> Unit,
    onShowHistory: () -> Unit,
    onShowSettings: () -> Unit,
    onStopGuard: () -> Unit,
    /** Kartu tersangka + file diisolasi (V2-3, PRD §4.9–§4.10). */
    lastLoopTime: Long? = null,
    suspects: List<MediaFile> = emptyList(),
    suspectsLoading: Boolean = false,
    suspectsError: String? = null,
    isolatedCount: Int = 0,
    isolating: Boolean = false,
    onIsolateSuspect: (MediaFile) -> Unit = {},
    onDismissSuspect: (MediaFile) -> Unit = {},
    onShowIsolated: () -> Unit = {},
    onRequestMediaPermission: () -> Unit = {}
) {
    val colors = LocalMotoColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        // Header (tetap hijau gelap di kedua mode) + tombol tema + pengaturan
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.headerBackground)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Shield,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(32.dp)
            )
            Text(
                text = "MotoWatchdog",
                color = Color.White,
                fontFamily = OutfitFontFamily,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .padding(start = 12.dp)
                    .weight(1f)
            )
            IconButton(onClick = onToggleTheme) {
                Icon(
                    imageVector = if (darkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                    contentDescription = if (darkTheme) "Mode terang" else "Mode gelap",
                    tint = Color.White
                )
            }
            IconButton(onClick = onShowSettings) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = "Pengaturan",
                    tint = Color.White
                )
            }
        }

        Column(modifier = Modifier.padding(16.dp)) {
            // Kartu status besar — mengikuti mesin status jujur v2 (PRD §4.2).
            when {
                !status.shizukuRunning || !status.shizukuGranted -> {
                    StatusCard(
                        background = colors.warnBackground,
                        textColor = colors.warnText,
                        icon = Icons.Filled.WarningAmber,
                        title = "SHIZUKU MATI",
                        subtitle = "Penjaga tidak bisa membaca CPU MediaProvider. " +
                            "Aktifkan Shizuku dulu secara manual."
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    // Tiga langkah aktifkan Shizuku (Stroke Checklist).
                    ShizukuSteps()
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onActivateShizuku,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Aktifkan Shizuku") }
                }
                status.state == WatchState.MUTER -> {
                    StatusCard(
                        background = colors.alertBackground,
                        textColor = colors.alertText,
                        icon = Icons.Filled.WarningAmber,
                        title = "MUTER!",
                        subtitle = "MediaProvider CPU ${status.cpu?.toInt() ?: 0}% — " +
                            "${status.dominantThread ?: "?"} mendominasi " +
                            "${status.dominantShare?.toInt() ?: 0}% — " +
                            "sedang di-force-stop."
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onForceStopNow,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.alertText),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Hentikan Sekarang") }
                }
                status.state == WatchState.WASPADA -> {
                    StatusCard(
                        background = colors.warnBackground,
                        textColor = colors.warnText,
                        icon = Icons.Filled.WarningAmber,
                        title = "WASPADA",
                        subtitle = "CPU tinggi (${status.cpu?.toInt() ?: 0}%), pola loop belum lengkap — " +
                            "mengawasi… Thread dominan: " +
                            "${status.dominantThread ?: "—"} " +
                            "(${status.dominantShare?.toInt() ?: 0}%)."
                    )
                }
                else -> {
                    StatusCard(
                        background = colors.calmBackground,
                        textColor = colors.calmText,
                        icon = Icons.Filled.CheckCircle,
                        title = "TENANG",
                        subtitle = "MediaProvider CPU ${status.cpu?.toInt() ?: 0}%, " +
                            "Baterai ${status.temp?.toInt() ?: 0}°C"
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Tiga kartu kecil: CPU, Suhu, Shizuku
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatCard(
                    label = "CPU",
                    value = if (status.cpu != null) "${status.cpu.toInt()}%" else "—",
                    progress = (status.cpu ?: 0f) / 100f,
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    label = "Suhu",
                    value = if (status.temp != null) "${status.temp.toInt()}°C" else "—",
                    progress = null,
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    label = "Shizuku",
                    value = if (status.shizukuRunning && status.shizukuGranted) "Aktif" else "Mati",
                    progress = null,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Kartu "Tersangka Terakhir" (V2-3, PRD §4.9): hanya muncul
            // kalau sudah pernah ada loop sejak V2-3 (ada waktu loop tercatat).
            if (lastLoopTime != null) {
                SuspectCard(
                    lastLoopTime = lastLoopTime,
                    suspects = suspects,
                    loading = suspectsLoading,
                    error = suspectsError,
                    shizukuActive = status.shizukuRunning && status.shizukuGranted,
                    isolating = isolating,
                    onIsolate = onIsolateSuspect,
                    onDismiss = onDismissSuspect,
                    onRequestMediaPermission = onRequestMediaPermission
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Jalan ke layar File Diisolasi (V2-3, PRD §4.10).
            TextButton(
                onClick = onShowIsolated,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("File Diisolasi ($isolatedCount)")
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Riwayat terakhir, bernomor 01–03
            Text(
                text = "Riwayat Terakhir",
                fontFamily = OutfitFontFamily,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            if (history.isEmpty()) {
                Text(
                    text = "Belum ada kejadian. Penjaga mulai mencatat setelah cek pertama.",
                    color = colors.mutedText,
                    modifier = Modifier.padding(top = 8.dp)
                )
            } else {
                history.take(3).forEachIndexed { index, event ->
                    HistoryRow(index + 1, event)
                }
            }
            TextButton(onClick = onShowHistory) { Text("Lihat semua") }

            Spacer(modifier = Modifier.height(8.dp))

            // Saklar penjaga (gaya Ink Switch: switch besar dengan aksen hijau)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = if (guardEnabled) "Penjaga Aktif" else "Penjaga Mati",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (guardEnabled) {
                            "Penjaga jalan di latar belakang, cek tiap 30 detik."
                        } else {
                            "Penjaga mati. MediaProvider tidak dipantau."
                        },
                        color = colors.mutedText,
                        fontSize = 13.sp
                    )
                }
                Switch(
                    checked = guardEnabled,
                    onCheckedChange = onToggleGuard,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = GreenAccent,
                        uncheckedThumbColor = Color.White,
                        uncheckedTrackColor = Color.Gray
                    )
                )
            }

            // Tombol matikan sendiri sementara (V2-2, PRD §4.7): benar-benar
            // mematikan service + menutup aplikasi (bukan cuma stop sementara).
            TextButton(
                onClick = onStopGuard,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Matikan Penjaga", color = colors.mutedText)
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Dibuat oleh adhw",
                color = colors.mutedText,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/** Tiga langkah aktifkan Shizuku secara manual (PRD v2 §4.12). */
@Composable
private fun ShizukuSteps() {
    val colors = LocalMotoColors.current
    val steps = listOf(
        "WiFi atau hotspot menyala",
        "Buka aplikasi Shizuku",
        "Ketuk Start"
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        steps.forEachIndexed { index, step ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.CheckCircleOutline,
                    contentDescription = null,
                    tint = colors.warnText,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "${index + 1}. $step",
                    color = colors.warnText,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun StatusCard(
    background: Color,
    textColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = background),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = textColor,
                modifier = Modifier.size(40.dp)
            )
            Column(modifier = Modifier.padding(start = 12.dp)) {
                Text(
                    text = title,
                    color = textColor,
                    fontFamily = OutfitFontFamily,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(text = subtitle, color = textColor, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun StatCard(
    label: String,
    value: String,
    progress: Float?,
    modifier: Modifier = Modifier
) {
    val colors = LocalMotoColors.current
    Card(
        colors = CardDefaults.cardColors(containerColor = colors.statCardBackground),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = label, color = colors.mutedText, fontSize = 13.sp)
            Text(
                text = value,
                fontFamily = RedHatMonoFontFamily,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            if (progress != null) {
                Spacer(modifier = Modifier.height(6.dp))
                // Tide Progress: bar tipis yang naik mengikuti CPU.
                LinearProgressIndicator(
                    progress = progress.coerceIn(0f, 1f),
                    modifier = Modifier.fillMaxWidth(),
                    color = GreenAccent,
                    trackColor = colors.mutedText.copy(alpha = 0.3f)
                )
            }
        }
    }
}

@Composable
private fun HistoryRow(number: Int, event: WatchEvent) {
    val colors = LocalMotoColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = "%02d  ${formatTime(event.timestamp)} — ${eventLabel(event.type)}".format(number))
        Text(
            text = "CPU ${event.cpu.toInt()}%",
            fontFamily = RedHatMonoFontFamily,
            color = colors.mutedText
        )
    }
}

/**
 * Kartu "Tersangka Terakhir" (V2-3, PRD §4.9): file media baru di sekitar
 * waktu loop terdeteksi. Hanya info — tidak menghapus apa pun.
 * Tombol Isolasi hanya jalan bila Shizuku aktif (jujur kalau mati).
 */
@Composable
private fun SuspectCard(
    lastLoopTime: Long,
    suspects: List<MediaFile>,
    loading: Boolean,
    error: String?,
    shizukuActive: Boolean,
    isolating: Boolean,
    onIsolate: (MediaFile) -> Unit,
    onDismiss: (MediaFile) -> Unit,
    onRequestMediaPermission: () -> Unit
) {
    val colors = LocalMotoColors.current
    Card(
        colors = CardDefaults.cardColors(containerColor = colors.statCardBackground),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Tersangka Terakhir",
                fontFamily = OutfitFontFamily,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "File media baru di sekitar loop ${formatDateTime(lastLoopTime)}",
                color = colors.mutedText,
                fontSize = 13.sp
            )
            Spacer(modifier = Modifier.height(12.dp))
            when {
                loading -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = GreenAccent
                        )
                        Text(
                            text = "Mencari file media…",
                            color = colors.mutedText,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }
                error != null -> {
                    Text(text = error, color = colors.warnText, fontSize = 14.sp)
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = onRequestMediaPermission,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        )
                    ) { Text("Minta Izin Media") }
                }
                suspects.isEmpty() -> {
                    Text(
                        text = "Tidak ada file media baru di sekitar waktu loop.",
                        color = colors.mutedText,
                        fontSize = 14.sp
                    )
                }
                else -> {
                    suspects.forEach { file ->
                        SuspectRow(
                            file = file,
                            isolateEnabled = shizukuActive && !isolating,
                            onIsolate = { onIsolate(file) },
                            onDismiss = { onDismiss(file) }
                        )
                    }
                }
            }
            if (!shizukuActive) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Shizuku mati — tombol Isolasi belum bisa jalan " +
                        "sampai Shizuku aktif.",
                    color = colors.warnText,
                    fontSize = 13.sp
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
    Column(modifier = Modifier.padding(vertical = 6.dp)) {
        Text(text = file.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(
            text = "${file.folder} • ${FileScanner.formatSize(file.size)} • " +
                formatDateTime(file.addedAt),
            color = colors.mutedText,
            fontSize = 13.sp
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onIsolate,
                enabled = isolateEnabled,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                )
            ) { Text("Isolasi") }
            OutlinedButton(onClick = onDismiss) { Text("Biarkan") }
        }
    }
}

/** Layar riwayat — semua kejadian di Room, terbaru di atas (V2-3). */
@Composable
fun HistoryScreen(history: List<WatchEvent>, onBack: () -> Unit) {
    val colors = LocalMotoColors.current
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.headerBackground)
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.Filled.ArrowBack,
                    contentDescription = "Kembali",
                    tint = Color.White
                )
            }
            Text(
                text = "Riwayat",
                color = Color.White,
                fontFamily = OutfitFontFamily,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Column(
            modifier = Modifier
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            if (history.isEmpty()) {
                Text(text = "Belum ada kejadian.", color = colors.mutedText)
            } else {
                history.forEachIndexed { index, event ->
                    Column(modifier = Modifier.padding(vertical = 8.dp)) {
                        Text(
                            text = "%02d  ${eventLabel(event.type)}".format(index + 1),
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        Text(
                            text = "${formatDateTime(event.timestamp)} — CPU ${event.cpu.toInt()}%, " +
                                "suhu ${event.temp.toInt()}°C",
                            color = colors.mutedText
                        )
                        if (event.threadName != null && event.threadShare != null) {
                            Text(
                                text = "Thread dominan: ${event.threadName} " +
                                    "(${event.threadShare.toInt()}%)",
                                color = colors.mutedText
                            )
                        }
                        if (event.note.isNotEmpty()) {
                            Text(text = event.note, color = colors.mutedText)
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
                Text("Kembali")
            }
        }
    }
}

/**
 * Layar File Diisolasi (V2-3, PRD §4.10): file yang dipindah ke
 * /sdcard/Download/.isolated/. Tiap baris punya tombol "Kembalikan"
 * (pindah kembali ke lokasi asal). Deliberately TIDAK ADA tombol hapus —
 * file tidak pernah dihapus aplikasi ini; hapus hanya lewat file manager.
 */
@Composable
fun IsolatedFilesScreen(
    files: List<IsolatedFile>,
    shizukuActive: Boolean,
    onRestore: (IsolatedFile) -> Unit,
    onBack: () -> Unit
) {
    val colors = LocalMotoColors.current
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.headerBackground)
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.Filled.ArrowBack,
                    contentDescription = "Kembali",
                    tint = Color.White
                )
            }
            Text(
                text = "File Diisolasi",
                color = Color.White,
                fontFamily = OutfitFontFamily,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Column(
            modifier = Modifier
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            if (!shizukuActive) {
                Text(
                    text = "Shizuku mati — tombol Kembalikan belum bisa jalan " +
                        "sampai Shizuku aktif.",
                    color = colors.warnText,
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
            if (files.isEmpty()) {
                Text(
                    text = "Belum ada file yang diisolasi.",
                    color = colors.mutedText
                )
                Text(
                    text = "File yang dipindah ke sini tidak pernah dihapus aplikasi ini.",
                    color = colors.mutedText,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            } else {
                files.forEach { file ->
                    Column(modifier = Modifier.padding(vertical = 10.dp)) {
                        Text(
                            text = file.fileName,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        Text(
                            text = "${FileScanner.formatSize(file.size)} — " +
                                "diisolasi ${formatDateTime(file.isolatedAt)}",
                            color = colors.mutedText,
                            fontSize = 13.sp
                        )
                        Text(
                            text = "Asal: ${file.originalPath}",
                            color = colors.mutedText,
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = { onRestore(file) },
                            enabled = shizukuActive
                        ) { Text("Kembalikan") }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Tidak ada tombol hapus di aplikasi ini. " +
                    "Hapus file hanya lewat file manager.",
                color = colors.mutedText,
                fontSize = 13.sp
            )
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
                Text("Kembali")
            }
        }
    }
}

/** Layar Pengaturan — tema, Shizuku, baterai, ambang deteksi (info), Tentang. */
@Composable
fun SettingsScreen(
    darkTheme: Boolean,
    shizukuRunning: Boolean,
    shizukuGranted: Boolean,
    batteryOptimizationIgnored: Boolean,
    onToggleTheme: (Boolean) -> Unit,
    onOpenShizuku: () -> Unit,
    onRequestBatteryOptimization: () -> Unit,
    onStopGuard: () -> Unit,
    onBack: () -> Unit
) {
    val colors = LocalMotoColors.current
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.headerBackground)
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.Filled.ArrowBack,
                    contentDescription = "Kembali",
                    tint = Color.White
                )
            }
            Text(
                text = "Pengaturan",
                color = Color.White,
                fontFamily = OutfitFontFamily,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Column(
            modifier = Modifier
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Tampilan
            Column {
                Text(text = "Tampilan", fontFamily = OutfitFontFamily, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = "Mode Terang")
                    Switch(
                        checked = !darkTheme,
                        onCheckedChange = { light -> onToggleTheme(!light) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = GreenAccent,
                            uncheckedThumbColor = Color.White,
                            uncheckedTrackColor = Color.Gray
                        )
                    )
                }
                Text(
                    text = "Gelap adalah bawaan. Sekali ketuk langsung ganti.",
                    color = colors.mutedText,
                    fontSize = 13.sp
                )
            }

            // Shizuku
            Column {
                Text(text = "Shizuku", fontFamily = OutfitFontFamily, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Status: " +
                        if (shizukuRunning && shizukuGranted) "Aktif" else "Mati",
                    fontSize = 14.sp
                )
                Text(
                    text = "Aktifkan ulang secara manual setiap HP restart: " +
                        "WiFi/hotspot nyala, buka Shizuku, ketuk Start.",
                    color = colors.mutedText,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = onOpenShizuku,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Buka Shizuku") }
            }

            // Baterai (V2-2, PRD §4.6): lewati optimasi baterai supaya
            // service tidak dimatikan sistem saat HP tidur.
            Column {
                Text(
                    text = "Baterai",
                    fontFamily = OutfitFontFamily,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Optimasi baterai: " +
                        if (batteryOptimizationIgnored) {
                            "sudah dilewati — penjaga tidak dimatikan sistem"
                        } else {
                            "masih aktif — penjaga bisa dimatikan sistem saat tidur"
                        },
                    fontSize = 14.sp
                )
                if (!batteryOptimizationIgnored) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = onRequestBatteryOptimization,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Minta Lewati Optimasi Baterai") }
                }
            }

            // Ambang deteksi — V2-1: tampil sebagai info (belum bisa diubah).
            Column {
                Text(text = "Ambang Deteksi", fontFamily = OutfitFontFamily, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = "CPU proses di atas 80%", fontSize = 14.sp)
                Text(text = "Thread dominan ≥ 70% dari CPU proses", fontSize = 14.sp)
                Text(text = "Pola menetap 2 cek berturut-turut", fontSize = 14.sp)
                Text(text = "Cek tiap 30 detik", fontSize = 14.sp)
                Text(
                    text = "Mengubah ambang menyusul di tahap berikutnya.",
                    color = colors.mutedText,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            // Tentang
            Column {
                Text(text = "Tentang", fontFamily = OutfitFontFamily, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = "MotoWatchdog 2.0-v2-3", fontSize = 14.sp)
                Text(text = "Dibuat oleh adhw", fontSize = 14.sp)
                Text(
                    text = "Penjaga MediaProvider untuk Motorola Moto G86 Power. " +
                        "Lokal di HP, tanpa root, tanpa internet.",
                    color = colors.mutedText,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            OutlinedButton(
                onClick = onStopGuard,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Matikan Penjaga")
            }
        }
    }
}

/**
 * Dock bawah (Leaf Tabs, UI_DESIGN-v2.md): navigasi Beranda / Task Manager /
 * Riwayat / Pengaturan. Tetap di bawah di semua layar, yang aktif ditandai
 * aksen hijau. Ini yang bikin V2-2 kelihatan beda dari v1.
 */
@Composable
fun BottomDock(current: ScreenTab, onSelect: (ScreenTab) -> Unit) {
    val colors = LocalMotoColors.current
    val items = listOf(
        Triple(ScreenTab.BERANDA, "Beranda", Icons.Filled.Shield),
        Triple(ScreenTab.TASK_MANAGER, "Task Manager", Icons.Filled.List),
        Triple(ScreenTab.RIWAYAT, "Riwayat", Icons.Filled.History),
        Triple(ScreenTab.PENGATURAN, "Pengaturan", Icons.Filled.Settings)
    )
    NavigationBar(containerColor = colors.headerBackground) {
        items.forEach { (tab, label, icon) ->
            NavigationBarItem(
                selected = current == tab,
                onClick = { onSelect(tab) },
                icon = {
                    Icon(imageVector = icon, contentDescription = label)
                },
                label = { Text(text = label, fontSize = 11.sp) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = GreenHighlight,
                    selectedTextColor = GreenHighlight,
                    unselectedIconColor = Color.White.copy(alpha = 0.6f),
                    unselectedTextColor = Color.White.copy(alpha = 0.6f),
                    indicatorColor = GreenAccent.copy(alpha = 0.25f)
                )
            )
        }
    }
}
