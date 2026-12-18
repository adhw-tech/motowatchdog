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
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * UI bahasa manusia (V2-5, konsep "Penjaga yang Bicara Manusia"):
 * bahasa manusia dulu, angka kecil sebagai bukti; satu layar satu pesan
 * utama; aplikasi bicara sebagai "Aku"; waktu manusia ("2 menit lalu",
 * "Tadi malam 21:40"). Data selalu nyata dari HP, tidak ada angka simulasi.
 */

private fun formatClock(timestamp: Long): String =
    SimpleDateFormat("HH:mm", Locale("id")).format(Date(timestamp))

private fun formatDateTime(timestamp: Long): String =
    SimpleDateFormat("dd MMM HH:mm", Locale("id")).format(Date(timestamp))

/** Waktu manusia: "Baru saja", "2 menit lalu", "Hari ini 16:14", "Tadi malam 21:40". */
private fun humanTime(timestamp: Long, now: Long = System.currentTimeMillis()): String {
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

/** Satu kejadian riwayat sebagai kalimat manusia. */
private fun eventSentence(event: WatchEvent): String = when (event.type) {
    "LOOP_TERDETEKSI" ->
        if (event.note.isNotEmpty()) "Loop terdeteksi. ${event.note}"
        else "Loop terdeteksi."
    "WASPADA" -> "Ada yang mulai aneh — CPU tinggi, aku mengawasi."
    "LOOP_BERHENTI" -> "Loop berhenti. HP kamu aman lagi."
    "SHIZUKU_MATI" ->
        "Shizuku mati — aku tidak bisa menjaga sampai diaktifkan lagi."
    "FORCE_STOP" -> when {
        event.note.contains("gagal", ignoreCase = true) ->
            "Aku gagal menghentikan MediaProvider."
        event.note.contains("manual") -> "Loop dihentikan manual."
        else -> "Loop aku hentikan otomatis."
    }
    "FORCE_STOP_LIMIT" ->
        "Loop kambuh terus — batas force-stop tercapai, perlu dicek manual."
    // TERMINATE + file: catatan sudah menyebut nama proses/file, pakai apa adanya.
    "TERMINATE", "FILE_DIISOLASI", "FILE_DIKEMBALIKAN" ->
        event.note.ifEmpty { event.type }
    else -> event.note.ifEmpty { event.type }
}

/** Tujuan navigasi dock bawah (Leaf Tabs, UI_DESIGN-v2.md). */
enum class ScreenTab {
    BERANDA,
    TASK_MANAGER,
    RIWAYAT,
    PENGATURAN
}

/** Layar utama — satu pesan utama: HP aman, ada yang aneh, atau baterai terkuras. */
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
    /** Kartu tersangka + file yang diamankan (PRD §4.9–§4.10). */
    lastLoopTime: Long? = null,
    suspects: List<MediaFile> = emptyList(),
    suspectsLoading: Boolean = false,
    suspectsError: String? = null,
    /** Benar hanya bila error kartu tersangka memang soal izin media. */
    suspectsPermissionError: Boolean = false,
    isolatedCount: Int = 0,
    isolating: Boolean = false,
    onIsolateSuspect: (MediaFile) -> Unit = {},
    onDismissSuspect: (MediaFile) -> Unit = {},
    onShowIsolated: () -> Unit = {},
    onRequestMediaPermission: () -> Unit = {},
    onRetrySuspects: () -> Unit = {}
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
            // Pesan utama mengikuti mesin status jujur (PRD §4.2).
            when {
                !status.shizukuRunning || !status.shizukuGranted -> {
                    StatusCard(
                        background = colors.warnBackground,
                        textColor = colors.warnText,
                        icon = Icons.Filled.WarningAmber,
                        title = "Aku butuh bantuanmu.",
                        subtitle = "Shizuku mati, jadi aku tidak bisa membaca CPU " +
                            "MediaProvider dan tidak bisa menghentikan loop. " +
                            "Aktifkan Shizuku dulu secara manual — pairing " +
                            "tersimpan, tanpa kode baru."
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
                    ) { Text("Buka Shizuku") }
                }
                status.state == WatchState.MUTER -> {
                    StatusCard(
                        background = colors.alertBackground,
                        textColor = colors.alertText,
                        icon = Icons.Filled.WarningAmber,
                        title = "Baterai sedang terkuras!",
                        subtitle = "MediaProvider muter terus. Aku sedang " +
                            "menghentikannya — kalau belum berhenti juga, " +
                            "ketuk tombol di bawah.",
                        evidence = "CPU ${status.cpu?.toInt() ?: 0}%" +
                            if (status.dominantThread != null) {
                                " • thread dominan ${status.dominantThread} " +
                                    "(${status.dominantShare?.toInt() ?: 0}%)"
                            } else {
                                ""
                            }
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onForceStopNow,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.alertText),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Hentikan Sekarang") }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onShowHistory,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Lihat riwayat") }
                }
                status.state == WatchState.WASPADA -> {
                    StatusCard(
                        background = colors.warnBackground,
                        textColor = colors.warnText,
                        icon = Icons.Filled.WarningAmber,
                        title = "Ada yang mulai aneh.",
                        subtitle = "CPU MediaProvider tinggi, tapi pola loop " +
                            "belum lengkap. Aku mengawasi — kalau tidak " +
                            "berhenti-berhenti, aku hentikan sendiri.",
                        evidence = "CPU ${status.cpu?.toInt() ?: 0}%" +
                            if (status.dominantThread != null) {
                                " • thread dominan ${status.dominantThread} " +
                                    "(${status.dominantShare?.toInt() ?: 0}%)"
                            } else {
                                ""
                            }
                    )
                }
                else -> {
                    StatusCard(
                        background = colors.calmBackground,
                        textColor = colors.calmText,
                        icon = Icons.Filled.CheckCircle,
                        title = "HP kamu aman.",
                        subtitle = if (status.cpu != null) {
                            "MediaProvider tenang. Aku tetap mengawasi tiap 30 detik."
                        } else {
                            "Aku baru mulai mengawasi. Cek pertama sebentar lagi."
                        },
                        evidence = if (status.cpu != null) {
                            "CPU MediaProvider ${status.cpu.toInt()}%" +
                                if (status.temp != null) {
                                    " • baterai ${status.temp.toInt()}°C"
                                } else {
                                    ""
                                }
                        } else {
                            null
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Tiga kartu kecil sebagai bukti angka: CPU, Suhu, Shizuku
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

            // Kartu file pemicu (PRD §4.9): hanya muncul kalau sudah
            // pernah ada loop (ada waktu loop tercatat).
            if (lastLoopTime != null) {
                SuspectCard(
                    lastLoopTime = lastLoopTime,
                    suspects = suspects,
                    loading = suspectsLoading,
                    error = suspectsError,
                    permissionError = suspectsPermissionError,
                    shizukuActive = status.shizukuRunning && status.shizukuGranted,
                    isolating = isolating,
                    onIsolate = onIsolateSuspect,
                    onDismiss = onDismissSuspect,
                    onRequestMediaPermission = onRequestMediaPermission,
                    onRetry = onRetrySuspects
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Jalan ke layar File yang aku amankan (PRD §4.10).
            TextButton(
                onClick = onShowIsolated,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("File yang aku amankan ($isolatedCount)")
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Yang terakhir terjadi, bernomor 01–03
            Text(
                text = "Yang terakhir terjadi",
                fontFamily = OutfitFontFamily,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            if (history.isEmpty()) {
                Text(
                    text = "Belum ada kejadian. Aku mulai mencatat setelah cek pertama.",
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (guardEnabled) "Penjaga aktif" else "Penjaga mati",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (guardEnabled) {
                            "Aku jalan di latar belakang, cek tiap 30 detik."
                        } else {
                            "Aku mati. MediaProvider tidak dipantau."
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

            // Jalan keluar resmi (PRD §4.7): hentikan service penuh +
            // tutup aplikasi. Warna redup supaya tidak tertekan tidak sengaja.
            TextButton(
                onClick = onStopGuard,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Istirahatkan penjaga", color = colors.mutedText)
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
        "Pastikan WiFi atau hotspot menyala",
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
    subtitle: String,
    evidence: String? = null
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
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(text = subtitle, color = textColor, fontSize = 15.sp)
                if (evidence != null) {
                    Text(
                        text = evidence,
                        color = textColor.copy(alpha = 0.75f),
                        fontFamily = RedHatMonoFontFamily,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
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
            .padding(vertical = 8.dp)
    ) {
        Text(
            text = "%02d".format(number),
            fontFamily = RedHatMonoFontFamily,
            color = colors.mutedText,
            modifier = Modifier.padding(end = 12.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = eventSentence(event), fontSize = 15.sp)
            Text(
                text = humanTime(event.timestamp),
                color = colors.mutedText,
                fontSize = 13.sp
            )
        }
        Text(
            text = "CPU ${event.cpu.toInt()}%",
            fontFamily = RedHatMonoFontFamily,
            color = colors.mutedText,
            fontSize = 13.sp
        )
    }
}

/**
 * Kartu "File yang mungkin jadi pemicu" (PRD §4.9): file media baru di
 * sekitar waktu loop terdeteksi. Hanya info — tidak menghapus apa pun.
 * Tombol Isolasi hanya jalan bila Shizuku aktif (jujur kalau mati).
 * Tombol "Minta Izin Media" hanya muncul untuk error izin yang sebenarnya;
 * error lain dapat pesan jujur + tombol "Coba lagi" (V2-5).
 */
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
    Card(
        colors = CardDefaults.cardColors(containerColor = colors.statCardBackground),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "File yang mungkin jadi pemicu",
                fontFamily = OutfitFontFamily,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "File media baru di sekitar loop ${humanTime(lastLoopTime)}",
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
                    if (permissionError) {
                        Button(
                            onClick = onRequestMediaPermission,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary
                            )
                        ) { Text("Minta Izin Media") }
                    } else {
                        OutlinedButton(onClick = onRetry) { Text("Coba lagi") }
                    }
                }
                suspects.isEmpty() -> {
                    Text(
                        text = "Tidak ada file media baru di sekitar waktu loop itu.",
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
                    text = "Shizuku mati — aku belum bisa memindahkan file " +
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
                humanTime(file.addedAt),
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

/** Layar "Yang sudah terjadi" — semua kejadian, terbaru di atas. */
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
                text = "Yang sudah terjadi",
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
                Text(
                    text = "Belum ada kejadian. Aku mencatat semuanya di sini.",
                    color = colors.mutedText
                )
            } else {
                history.forEachIndexed { index, event ->
                    Row(modifier = Modifier.padding(vertical = 8.dp)) {
                        Text(
                            text = "%02d".format(index + 1),
                            fontFamily = RedHatMonoFontFamily,
                            color = colors.mutedText,
                            modifier = Modifier.padding(end = 12.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = eventSentence(event),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Text(
                                text = "${humanTime(event.timestamp)} — " +
                                    "CPU ${event.cpu.toInt()}%, " +
                                    "suhu ${event.temp.toInt()}°C",
                                color = colors.mutedText,
                                fontSize = 13.sp
                            )
                            if (event.threadName != null && event.threadShare != null) {
                                Text(
                                    text = "Thread dominan: ${event.threadName} " +
                                        "(${event.threadShare.toInt()}%)",
                                    color = colors.mutedText,
                                    fontSize = 13.sp
                                )
                            }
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
 * Layar "File yang aku amankan" (PRD §4.10): file yang dipindah ke folder
 * isolasi. Tiap baris punya tombol "Kembalikan" (pindah kembali ke lokasi
 * asal). Deliberately TIDAK ADA tombol hapus — file tidak pernah dihapus
 * aplikasi ini; hapus hanya lewat file manager.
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
                text = "File yang aku amankan",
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
            Text(
                text = "Tidak ada yang dihapus — bisa dikembalikan kapan saja.",
                color = colors.mutedText,
                fontSize = 14.sp
            )
            Spacer(modifier = Modifier.height(12.dp))
            if (!shizukuActive) {
                Text(
                    text = "Shizuku mati — aku belum bisa mengembalikan file " +
                        "sampai Shizuku aktif.",
                    color = colors.warnText,
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
            if (files.isEmpty()) {
                Text(
                    text = "Belum ada file yang aku amankan.",
                    color = colors.mutedText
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
                                "aku amankan ${humanTime(file.isolatedAt)}",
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
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
                Text("Kembali")
            }
        }
    }
}

/**
 * Layar Pengaturan — penjaga aktif, mode terang, Shizuku, baterai,
 * cara deteksi (tiga aturan), Tentang, istirahatkan penjaga.
 */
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
    onBack: () -> Unit,
    guardEnabled: Boolean = true,
    onToggleGuard: (Boolean) -> Unit = {}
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
            // Penjaga aktif (sinkron dua arah dengan Beranda)
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Penjaga aktif",
                        fontFamily = OutfitFontFamily,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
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
                Text(
                    text = if (guardEnabled) {
                        "Aku jalan di latar belakang, cek tiap 30 detik."
                    } else {
                        "Aku mati. MediaProvider tidak dipantau."
                    },
                    color = colors.mutedText,
                    fontSize = 13.sp
                )
            }

            // Tampilan
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Mode Terang",
                        fontFamily = OutfitFontFamily,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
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
                        "WiFi/hotspot nyala, buka Shizuku, ketuk Start. " +
                        "Pairing tersimpan, tanpa kode baru.",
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

            // Baterai (PRD §4.6): lewati optimasi baterai supaya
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
                            "sudah dilewati — aku tidak dimatikan sistem"
                        } else {
                            "masih aktif — aku bisa dimatikan sistem saat HP tidur"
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

            // Cara deteksi — tiga aturan (V2-5). Info saja, belum bisa diubah.
            Column {
                Text(
                    text = "Cara aku mendeteksi loop",
                    fontFamily = OutfitFontFamily,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "1. Satu thread mendominasi — CPU di atas 80% dan " +
                        "satu thread menyumbang 70% atau lebih, selama 1 menit.",
                    fontSize = 14.sp
                )
                Text(
                    text = "2. CPU sangat tinggi — di atas 150% selama 1 menit, " +
                        "berapa pun pembagian thread-nya.",
                    fontSize = 14.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Text(
                    text = "3. Jaring pengaman — CPU di atas 80% selama " +
                        "5 menit tidak berhenti-berhenti.",
                    fontSize = 14.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Text(
                    text = "Aku cek tiap 30 detik. Suhu hanya kucatat, bukan " +
                        "syarat. Force-stop otomatis maks 3 kali per jam.",
                    color = colors.mutedText,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            // Tentang
            Column {
                Text(text = "Tentang", fontFamily = OutfitFontFamily, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = "MotoWatchdog 2.0-v2-5", fontSize = 14.sp)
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
                Text("Istirahatkan penjaga")
            }
        }
    }
}

/**
 * Dock bawah (Leaf Tabs, UI_DESIGN-v2.md): navigasi Beranda / Task Manager /
 * Riwayat / Pengaturan. Tetap di bawah di semua layar, yang aktif ditandai
 * aksen hijau.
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
