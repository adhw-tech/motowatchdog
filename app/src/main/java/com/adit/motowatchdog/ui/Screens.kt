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
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adit.motowatchdog.data.WatchEvent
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
    "LOOP_BERHENTI" -> "Loop berhenti"
    "SHIZUKU_MATI" -> "Shizuku mati"
    else -> type
}

/** Layar utama — satu layar, langsung terlihat tenang atau muter. */
@Composable
fun MainScreen(
    status: WatchStatus,
    history: List<WatchEvent>,
    guardEnabled: Boolean,
    onToggleGuard: (Boolean) -> Unit,
    onActivateShizuku: () -> Unit,
    onOpenMediaSettings: () -> Unit,
    onShowHistory: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(TealDark)
                .padding(16.dp),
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
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 12.dp)
            )
        }

        Column(modifier = Modifier.padding(16.dp)) {
            // Kartu status besar
            when {
                !status.shizukuRunning || !status.shizukuGranted -> {
                    StatusCard(
                        background = WarnBackground,
                        textColor = WarnText,
                        icon = Icons.Filled.WarningAmber,
                        title = "SHIZUKU MATI",
                        subtitle = "Penjaga tidak bisa membaca CPU MediaProvider. Aktifkan Shizuku dulu."
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onActivateShizuku,
                        colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Aktifkan Shizuku") }
                }
                status.looping -> {
                    StatusCard(
                        background = AlertBackground,
                        textColor = AlertText,
                        icon = Icons.Filled.WarningAmber,
                        title = "MUTER!",
                        subtitle = "MediaProvider CPU ${status.cpu?.toInt() ?: 0}%, " +
                            "Baterai ${status.temp?.toInt() ?: 0}°C — buka pengaturan untuk force-stop manual."
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onOpenMediaSettings,
                        colors = ButtonDefaults.buttonColors(containerColor = AlertText),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Buka Pengaturan Media Storage") }
                }
                else -> {
                    StatusCard(
                        background = CalmBackground,
                        textColor = CalmText,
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
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    label = "Suhu",
                    value = if (status.temp != null) "${status.temp.toInt()}°C" else "—",
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    label = "Shizuku",
                    value = if (status.shizukuRunning && status.shizukuGranted) "Aktif" else "Mati",
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Riwayat terakhir
            Text(
                text = "Riwayat Terakhir",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            if (history.isEmpty()) {
                Text(
                    text = "Belum ada kejadian. Penjaga mulai mencatat setelah cek pertama.",
                    color = MutedText,
                    modifier = Modifier.padding(top = 8.dp)
                )
            } else {
                history.take(3).forEach { event ->
                    HistoryRow(event)
                }
            }
            TextButton(onClick = onShowHistory) { Text("Lihat semua") }

            Spacer(modifier = Modifier.height(8.dp))

            // Saklar penjaga
            Button(
                onClick = { onToggleGuard(!guardEnabled) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (guardEnabled) TealDark else Color.Gray
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (guardEnabled) "Penjaga Aktif" else "Penjaga Mati")
            }
            Text(
                text = if (guardEnabled) {
                    "Penjaga jalan di latar belakang, cek tiap 30 detik."
                } else {
                    "Penjaga mati. MediaProvider tidak dipantau."
                },
                color = MutedText,
                modifier = Modifier.padding(top = 8.dp)
            )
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
                Text(text = title, color = textColor, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text(text = subtitle, color = textColor, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFFF5F5F5)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = label, color = MutedText, fontSize = 13.sp)
            Text(text = value, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun HistoryRow(event: WatchEvent) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = "${formatTime(event.timestamp)} — ${eventLabel(event.type)}")
        Text(text = "CPU ${event.cpu.toInt()}%", color = MutedText)
    }
}

/** Layar riwayat — 10 kejadian terakhir, terbaru di atas. */
@Composable
fun HistoryScreen(history: List<WatchEvent>, onBack: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(TealDark)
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
                Text(text = "Belum ada kejadian.", color = MutedText)
            } else {
                history.forEach { event ->
                    Column(modifier = Modifier.padding(vertical = 8.dp)) {
                        Text(
                            text = eventLabel(event.type),
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        Text(
                            text = "${formatDateTime(event.timestamp)} — CPU ${event.cpu.toInt()}%, " +
                                "suhu ${event.temp.toInt()}°C",
                            color = MutedText
                        )
                        if (event.note.isNotEmpty()) {
                            Text(text = event.note, color = MutedText)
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
