package com.adit.motowatchdog.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adit.motowatchdog.shizuku.ShizukuManager
import com.adit.motowatchdog.shizuku.ShizukuManager.ProcessInfo
import kotlinx.coroutines.delay

private fun formatMem(memKb: Long): String {
    val mb = memKb / 1024f
    return if (mb >= 1024f) "%.1f GB".format(mb / 1024f) else "%.0f MB".format(mb)
}

/**
 * Label manusia dari CPU sesaat (V2-5): di bawah 20% normal,
 * 20% sampai di bawah 60% keras, 60% ke atas sangat keras.
 * Angka CPU yang ditampilkan adalah CPU sesaat hasil pengukuran dua
 * snapshot, bukan rata-rata seumur proses.
 */
private fun workLabel(cpu: Float): String = when {
    cpu >= 60f -> "Bekerja sangat keras — ${cpu.toInt()}%"
    cpu >= 20f -> "Bekerja keras"
    else -> "Bekerja normal"
}

/**
 * Tombol Hold to Confirm (ui-moments, UI_DESIGN-v2.md): tahan 1,2 detik
 * untuk konfirmasi, lepas sebelum selesai = batal. Bar terisi selama menahan.
 */
@Composable
fun HoldToConfirmButton(
    text: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    var holding by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }

    LaunchedEffect(holding) {
        if (!holding) {
            progress = 0f
            return@LaunchedEffect
        }
        val start = System.currentTimeMillis()
        while (true) {
            val elapsed = System.currentTimeMillis() - start
            progress = (elapsed / 1200f).coerceIn(0f, 1f)
            if (elapsed >= 1200) {
                holding = false
                onConfirm()
                break
            }
            delay(16)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .background(
                if (enabled) Color(0xFFB3261E) else Color.Gray,
                shape = MaterialTheme.shapes.medium
            )
            .pointerInput(enabled) {
                detectTapGestures(
                    onPress = {
                        if (!enabled) return@detectTapGestures
                        holding = true
                        tryAwaitRelease()
                        holding = false
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        // Bar pengisi selama tombol ditahan.
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth(progress)
                .height(48.dp)
                .background(
                    Color.White.copy(alpha = 0.25f),
                    shape = MaterialTheme.shapes.medium
                )
        )
        Text(
            text = if (enabled) text else "Terkunci — tidak bisa dihentikan",
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp
        )
    }
}

/** Layar Task Manager bahasa manusia (PRD v2 §4.5, V2-5). */
@Composable
fun TaskManagerScreen(
    processes: List<ProcessInfo>,
    loading: Boolean,
    error: String?,
    selected: ProcessInfo?,
    hottestThread: String?,
    shizukuRunning: Boolean,
    shizukuGranted: Boolean,
    isLooping: Boolean,
    onRefresh: () -> Unit,
    onSelect: (ProcessInfo?) -> Unit,
    onTerminate: () -> Unit
) {
    val colors = LocalMotoColors.current
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.headerBackground)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Siapa yang sedang bekerja keras?",
                color = Color.White,
                fontFamily = OutfitFontFamily,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${processes.size} proses",
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 13.sp
            )
            IconButton(onClick = onRefresh) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = "Ukur lagi",
                    tint = Color.White
                )
            }
        }

        if (!shizukuRunning || !shizukuGranted) {
            Column(modifier = Modifier.padding(16.dp)) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.warnBackground),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = null,
                            tint = colors.warnText,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = "Aku butuh bantuanmu. Shizuku mati, jadi aku " +
                                "tidak bisa membaca proses dan tidak bisa " +
                                "menghentikan apa pun sampai Shizuku aktif lagi.",
                            color = colors.warnText,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(start = 12.dp)
                        )
                    }
                }
            }
            return
        }

        if (loading) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator(color = GreenAccent)
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Mengukur siapa yang bekerja keras…",
                    color = colors.mutedText
                )
            }
            return
        }

        if (error != null) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(text = error, color = colors.alertText, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(12.dp))
                Button(onClick = onRefresh) { Text("Coba lagi") }
            }
            return
        }

        if (processes.isEmpty()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(text = "Tidak ada proses yang terbaca.", color = colors.mutedText)
                Spacer(modifier = Modifier.height(12.dp))
                Button(onClick = onRefresh) { Text("Ukur lagi") }
            }
            return
        }

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(processes, key = { it.pid }) { info ->
                ProcessRow(
                    info = info,
                    isLooping = isLooping,
                    onClick = { onSelect(info) }
                )
            }
        }
    }

    // Detail proses + hentikan (selalu konfirmasi dulu, tahan 1,2 detik).
    if (selected != null) {
        val protected = ShizukuManager.isProtected(selected.name)
        val isTarget = selected.name == ShizukuManager.TARGET_PACKAGE
        AlertDialog(
            onDismissRequest = { onSelect(null) },
            title = {
                Text(
                    text = selected.name,
                    fontFamily = OutfitFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = workLabel(selected.cpu),
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = "CPU sekarang: ${selected.cpu.toInt()}%",
                        fontFamily = RedHatMonoFontFamily
                    )
                    Text(text = "PID: ${selected.pid}", fontFamily = RedHatMonoFontFamily)
                    Text(text = "Memori: ${formatMem(selected.memKb)}")
                    Text(text = "Thread terpanas: ${hottestThread ?: "Memuat…"}")
                    if (isTarget) {
                        Text(
                            text = "Ini MediaProvider — yang aku jaga.",
                            color = colors.alertText
                        )
                    }
                    if (protected) {
                        Text(
                            text = "Terkunci — tidak bisa dihentikan. Proses " +
                                "sistem ini kalau mati, HP bisa error.",
                            color = colors.warnText
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    HoldToConfirmButton(
                        text = "Tahan untuk menghentikan",
                        onConfirm = onTerminate,
                        enabled = !protected
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { onSelect(null) }) { Text("Tutup") }
            },
            dismissButton = null
        )
    }
}

@Composable
private fun ProcessRow(
    info: ProcessInfo,
    isLooping: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalMotoColors.current
    val protected = ShizukuManager.isProtected(info.name)
    val isTarget = info.name == ShizukuManager.TARGET_PACKAGE
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (protected) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "Terkunci",
                    tint = colors.warnText,
                    modifier = Modifier
                        .size(18.dp)
                        .padding(end = 4.dp)
                )
            }
            if (isTarget) {
                Icon(
                    imageVector = Icons.Filled.Shield,
                    contentDescription = "MediaProvider",
                    tint = if (isLooping) Color(0xFFFF8A80) else GreenAccent,
                    modifier = Modifier
                        .size(18.dp)
                        .padding(end = 4.dp)
                )
            }
            Text(
                text = info.name,
                fontWeight = if (isTarget) FontWeight.Bold else FontWeight.Normal,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${info.cpu.toInt()}%",
                fontFamily = RedHatMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (protected) {
                    "Terkunci — tidak bisa dihentikan"
                } else {
                    workLabel(info.cpu)
                },
                color = if (protected) colors.warnText else colors.mutedText,
                fontSize = 12.sp,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "PID ${info.pid} • ${formatMem(info.memKb)}",
                color = colors.mutedText,
                fontSize = 12.sp
            )
            if (isTarget && isLooping) {
                Text(
                    text = "  MUTER!",
                    color = Color(0xFFFF8A80),
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = (info.cpu / 100f).coerceIn(0f, 1f),
            modifier = Modifier.fillMaxWidth(),
            color = if (isTarget && isLooping) Color(0xFFFF8A80) else GreenAccent,
            trackColor = colors.mutedText.copy(alpha = 0.3f)
        )
    }
}
