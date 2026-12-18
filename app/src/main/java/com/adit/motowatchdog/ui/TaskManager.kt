package com.adit.motowatchdog.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adit.motowatchdog.shizuku.ShizukuManager
import com.adit.motowatchdog.shizuku.ShizukuManager.ProcessInfo
import kotlinx.coroutines.delay

// Task Manager V2-6: rupa mockup, angka CPU sesaat dari logika V2-5.

private fun workLabel(cpu: Float): String = when {
    cpu >= 60f -> "Bekerja sangat keras"
    cpu >= 20f -> "Bekerja keras"
    else -> "Bekerja normal"
}

@Composable
fun TaskManagerScreen(
    processes: List<ProcessInfo>,
    loading: Boolean,
    error: String?,
    selected: ProcessInfo?,
    shizukuRunning: Boolean,
    shizukuGranted: Boolean,
    isLooping: Boolean,
    darkTheme: Boolean,
    checkIntervalSec: Int,
    onToggleTheme: () -> Unit,
    onActivateShizuku: () -> Unit,
    onRefresh: () -> Unit,
    onSelect: (ProcessInfo?) -> Unit,
    onTerminate: () -> Unit
) {
    val colors = LocalMotoColors.current
    val shizukuActive = shizukuRunning && shizukuGranted
    Column(modifier = Modifier.fillMaxSize()) {
        MotoHeader(darkTheme = darkTheme, onToggleTheme = onToggleTheme)
        ScreenHeading(
            title = "Siapa yang sedang bekerja keras?",
            subtitle = "Ini semua yang sedang jalan di HP kamu. Yang bekerja " +
                "terlalu keras ada di paling atas, ketuk namanya lalu tahan " +
                "tombol merah untuk menghentikannya."
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MonoLabel(
                text = "YANG PALING KERAS DI ATAS · AKU CEK TIAP " +
                    "$checkIntervalSec DETIK",
                color = colors.dim,
                fontSize = 11.5f,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(colors.panel)
                    .border(1.dp, colors.line, CircleShape)
                    .clickable(enabled = shizukuActive && !loading, onClick = onRefresh),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = "Ukur lagi",
                    tint = colors.highlight,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when {
                !shizukuActive -> {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MotoPanel(
                            modifier = Modifier.fillMaxWidth(),
                            background = colors.alertCard,
                            borderColor = colors.alertBorder,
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
                                    text = "Shizuku mati, jadi aku tidak bisa " +
                                        "membaca proses dan tidak bisa menghentikan " +
                                        "apa pun sampai Shizuku aktif lagi.",
                                    color = colors.text,
                                    fontFamily = OutfitFontFamily,
                                    fontSize = 14.5.sp,
                                    lineHeight = 21.sp,
                                    modifier = Modifier.padding(top = 10.dp, bottom = 14.dp)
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
                }
                loading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        PaperFoldLoader()
                    }
                }
                error != null -> {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MotoPanel(modifier = Modifier.fillMaxWidth()) {
                            Column {
                                Text(
                                    text = error,
                                    color = colors.red,
                                    fontFamily = OutfitFontFamily,
                                    fontSize = 14.5.sp,
                                    lineHeight = 21.sp
                                )
                                MotoButton(
                                    text = "Coba lagi",
                                    onClick = onRefresh,
                                    style = MotoButtonStyle.GHOST,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 14.dp)
                                )
                            }
                        }
                    }
                }
                processes.isEmpty() -> {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MotoPanel(modifier = Modifier.fillMaxWidth()) {
                            Column {
                                Text(
                                    text = "Tidak ada proses yang terbaca.",
                                    color = colors.secondary,
                                    fontFamily = OutfitFontFamily,
                                    fontSize = 14.5.sp
                                )
                                MotoButton(
                                    text = "Ukur lagi",
                                    onClick = onRefresh,
                                    style = MotoButtonStyle.GHOST,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 14.dp)
                                )
                            }
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            bottom = 12.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(processes, key = { it.pid }) { info ->
                            ProcessRow(
                                info = info,
                                selected = selected?.pid == info.pid,
                                isLooping = isLooping,
                                onClick = { onSelect(info) }
                            )
                        }
                    }
                }
            }
        }

        val selectedProtected = selected?.let {
            ShizukuManager.isProtected(it.name)
        } == true
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp)
        ) {
            key(selected?.pid) {
                HoldToConfirmButton(
                    text = when {
                        selected == null -> "Pilih proses dulu"
                        selectedProtected -> "Terkunci, tidak bisa dihentikan"
                        else -> "Tahan untuk menghentikan"
                    },
                    enabled = shizukuActive && selected != null && !selectedProtected,
                    onConfirm = onTerminate
                )
            }
            Text(
                text = "Hold to Confirm · ui-moments — tahan 1,2 detik sampai " +
                    "penuh, lepas untuk batal. Yang terkunci tidak bisa " +
                    "dihentikan supaya HP tidak error.",
                color = colors.dim,
                fontFamily = OutfitFontFamily,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 9.dp)
            )
        }
    }
}

@Composable
private fun ProcessRow(
    info: ProcessInfo,
    selected: Boolean,
    isLooping: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalMotoColors.current
    val protected = ShizukuManager.isProtected(info.name)
    val isTarget = info.name == ShizukuManager.TARGET_PACKAGE
    val danger = info.cpu >= 60f || (isTarget && isLooping)
    val cpuColor = when {
        info.cpu >= 60f -> colors.red
        info.cpu >= 20f -> colors.amber
        else -> colors.text
    }
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(68.dp)
            .clip(shape)
            .background(if (selected) colors.panel3 else colors.panel)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) colors.accent else colors.line,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(
                    if (danger) colors.red.copy(alpha = 0.16f) else colors.panel3
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = when {
                    protected -> Icons.Filled.Lock
                    isTarget -> Icons.Filled.Shield
                    danger -> Icons.Filled.WarningAmber
                    else -> Icons.Filled.List
                },
                contentDescription = if (protected) "Terkunci" else null,
                tint = if (danger) colors.red else colors.highlight,
                modifier = Modifier.size(19.dp)
            )
        }
        Column(
            modifier = Modifier
                .padding(start = 12.dp)
                .weight(1f)
        ) {
            Text(
                text = info.name,
                color = colors.text,
                fontFamily = OutfitFontFamily,
                fontSize = 14.5.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (protected) {
                    "Terkunci, ini penting buat HP"
                } else {
                    workLabel(info.cpu)
                },
                color = if (protected) colors.dim else colors.secondary,
                fontFamily = OutfitFontFamily,
                fontSize = 12.5.sp,
                lineHeight = 17.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = "${info.cpu.toInt()}%",
                color = cpuColor,
                fontFamily = RedHatMonoFontFamily,
                fontSize = 17.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "CPU",
                color = colors.dim,
                fontFamily = RedHatMonoFontFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/**
 * Hold to Confirm ui-moments: tahan 1,2 detik sampai isian putih penuh;
 * lepas sebelum penuh membatalkan.
 */
@Composable
fun HoldToConfirmButton(
    text: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val colors = LocalMotoColors.current
    var holding by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }

    LaunchedEffect(holding, enabled) {
        if (!holding || !enabled) {
            progress = 0f
            return@LaunchedEffect
        }
        val start = System.currentTimeMillis()
        while (true) {
            val elapsed = System.currentTimeMillis() - start
            progress = (elapsed / 1200f).coerceIn(0f, 1f)
            if (elapsed >= 1200) {
                holding = false
                progress = 0f
                onConfirm()
                break
            }
            delay(16)
        }
    }

    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(shape)
            .background(colors.redButton)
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
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth(progress)
                .height(46.dp)
                .background(Color.White.copy(alpha = 0.32f))
        )
        Text(
            text = text,
            color = Color.White,
            fontFamily = OutfitFontFamily,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 14.dp)
        )
    }
}
