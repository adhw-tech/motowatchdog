package com.adit.motowatchdog.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.adit.motowatchdog.MainActivity
import com.adit.motowatchdog.data.SettingsStore
import com.adit.motowatchdog.data.WatchRepository
import com.adit.motowatchdog.data.WatchSettings
import com.adit.motowatchdog.data.WatchState
import com.adit.motowatchdog.shizuku.ShizukuManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.Locale

/**
 * Penjaga latar belakang (foreground service) — v2.
 *
 * Cek mengikuti pengaturan (15/30/60 detik): suhu baterai (INFO SAJA,
 * bukan syarat) + CPU MediaProvider + CPU tiap thread-nya lewat Shizuku.
 *
 * Deteksi loop tiga aturan (V2-5; aturan B dan C lahir dari kejadian
 * 15 dan 18 Des 2026 — dua thread berputar bersamaan lolos dari aturan lama):
 *  A. CPU di atas ambang pilihan (80/90/100%) DAN satu thread menyumbang
 *     minimal 70% CPU proses, bertahan 60 detik.
 *  B. CPU > 150% bertahan 60 detik, berapa pun pembagian thread-nya.
 *  C. Jaring pengaman: CPU > 80% bertahan 300 detik tanpa A/B terpenuhi.
 * Pengaturan V2-6 dibaca ulang tiap siklus. Bila pengenalan pola dimatikan,
 * aturan A/B nonaktif dan hanya jaring pengaman C yang jalan.
 * Mesin status jujur (PRD v2 §4.2):
 * TENANG / WASPADA (CPU tinggi, aturan belum terpenuhi) / MUTER! (salah satu
 * aturan terpenuhi). Aturan keras: tidak pernah TENANG saat CPU > 80%
 * menetap, apa pun suhunya.
 *
 * Kalau MUTER!, force-stop otomatis lewat Shizuku
 * (PRD v2 §4.4, maks 3x per jam), catat ke riwayat, kirim notifikasi.
 * Tombol di kartu MUTER! tetap ada untuk force-stop manual.
 */
class WatchdogService : Service() {

    companion object {
        const val ACTION_STOP = "com.adit.motowatchdog.STOP"
        private const val NOTIF_ID = 1
        private const val ALERT_NOTIF_ID = 2
        private const val WASPADA_NOTIF_ID = 3
        private const val FORCE_STOP_NOTIF_ID = 4
        private const val SHIZUKU_NOTIF_ID = 5
        private const val CHANNEL_STATUS = "watchdog_status"
        private const val CHANNEL_ALERT = "watchdog_alert"
        /** Ambang tetap jaring pengaman aturan C. */
        private const val CPU_SAFETY_THRESHOLD = 80f
        /** Pangsa thread dominan untuk aturan A. */
        private const val THREAD_SHARE_THRESHOLD = 70f
        /** Ambang CPU sangat tinggi untuk aturan B (dua thread berputar bersamaan). */
        private const val CPU_HARD_THRESHOLD = 150f
        /** Aturan A/B harus bertahan selama ini, berapa pun interval cek. */
        private const val PATTERN_DURATION_MS = 60_000L
        /** Aturan C harus bertahan selama ini, berapa pun interval cek. */
        private const val SAFETY_DURATION_MS = 300_000L
        /** Di bawah ini loop dianggap berhenti. */
        private const val LOOP_STOPPED_CPU = 20f
        /** Batas force-stop otomatis per jam (PRD v2 §4.4). */
        private const val FORCE_STOP_MAX_PER_HOUR = 3
        private const val FORCE_STOP_WINDOW_MS = 3_600_000L
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var repo: WatchRepository

    private var prevPid: Int? = null
    private var prevTicks: Long? = null
    private var prevTimeMs: Long = 0L
    private var prevThreadTicks: Map<Int, Long> = emptyMap()
    /** Kapan syarat aturan A mulai terpenuhi terus-menerus. */
    private var patternSince: Long? = null
    /** Kapan CPU mulai terus-menerus di atas 150% (aturan B). */
    private var hardSince: Long? = null
    /** Kapan CPU mulai terus-menerus di atas 80% (aturan C). */
    private var highSince: Long? = null
    private var prevState: WatchState = WatchState.TENANG
    private var shizukuDeadLogged = false

    override fun onCreate() {
        super.onCreate()
        repo = WatchRepository.get(this)
        createChannels()
        startForeground(NOTIF_ID, statusNotification("Aku menjaga MediaProvider"))
        scope.launch {
            while (isActive) {
                // Pengaturan dibaca ulang tiap siklus supaya perubahan dari
                // layar Pengaturan langsung berlaku pada cek berikutnya.
                val settings = try {
                    SettingsStore.watchSettingsFlow(this@WatchdogService).first()
                } catch (e: Exception) {
                    WatchSettings()
                }
                try {
                    checkOnce(settings)
                } catch (e: Exception) {
                    // Satu cek gagal tidak boleh mematikan penjaga.
                }
                delay(settings.checkIntervalSec * 1_000L)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            // "Istirahatkan penjaga" (PRD §4.7): cabut semua notifikasi, matikan service.
            notificationManager().cancel(ALERT_NOTIF_ID)
            notificationManager().cancel(WASPADA_NOTIF_ID)
            notificationManager().cancel(FORCE_STOP_NOTIF_ID)
            notificationManager().cancel(SHIZUKU_NOTIF_ID)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        scope.cancel()
        notificationManager().cancel(ALERT_NOTIF_ID)
        notificationManager().cancel(WASPADA_NOTIF_ID)
        notificationManager().cancel(SHIZUKU_NOTIF_ID)
        super.onDestroy()
    }

    private fun createChannels() {
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_STATUS, "Status penjaga", NotificationManager.IMPORTANCE_LOW
            ).apply { description = "Notifikasi tetap saat penjaga jalan" }
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ALERT, "Peringatan loop", NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "Peringatan saat MediaProvider terdeteksi muter" }
        )
    }

    private fun openAppIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java)
        return PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun notificationManager(): NotificationManager =
        getSystemService(NOTIFICATION_SERVICE) as NotificationManager

    private fun statusNotification(text: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_STATUS)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("MotoWatchdog")
            .setContentText(text)
            .setContentIntent(openAppIntent())
            .setOngoing(true)
            .build()
    }

    private fun batteryTempCelsius(): Float {
        val intent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val tenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        return tenths / 10f
    }

    /** Reset semua hitungan deteksi (dipakai saat PID berganti / proses hilang / Shizuku mati). */
    private fun resetDetectionState() {
        prevTicks = null
        prevTimeMs = 0L
        prevThreadTicks = emptyMap()
        patternSince = null
        hardSince = null
        highSince = null
        prevState = WatchState.TENANG
    }

    private suspend fun checkOnce(settings: WatchSettings) {
        val now = System.currentTimeMillis()
        val temp = batteryTempCelsius()

        if (!ShizukuManager.isRunning() || !ShizukuManager.hasPermission()) {
            if (prevState == WatchState.MUTER) {
                notificationManager().cancel(ALERT_NOTIF_ID)
            }
            resetDetectionState()
            repo.updateStatus {
                it.copy(
                    shizukuRunning = ShizukuManager.isRunning(),
                    shizukuGranted = false,
                    mediaFound = false,
                    cpu = null,
                    state = WatchState.TENANG,
                    dominantThread = null,
                    dominantShare = null,
                    detectionRule = null,
                    autoStopOutcome = null,
                    looping = false,
                    lastCheck = now,
                    temp = temp
                )
            }
            if (!shizukuDeadLogged) {
                repo.log(
                    "SHIZUKU_MATI", 0f, temp,
                    "Shizuku mati atau izin belum diberikan — aku tidak bisa menjaga"
                )
                sendShizukuDeadAlert(settings.stickyNotifications)
                shizukuDeadLogged = true
            }
            return
        }
        if (shizukuDeadLogged) {
            notificationManager().cancel(SHIZUKU_NOTIF_ID)
        }
        shizukuDeadLogged = false

        val pid = ShizukuManager.findMediaProviderPid()
        if (pid == null) {
            if (prevState == WatchState.MUTER) {
                notificationManager().cancel(ALERT_NOTIF_ID)
                repo.log("LOOP_BERHENTI", 0f, temp, "MediaProvider berhenti — loop selesai")
            }
            resetDetectionState()
            repo.updateStatus {
                it.copy(
                    shizukuRunning = true, shizukuGranted = true,
                    mediaFound = false, cpu = null, state = WatchState.TENANG,
                    dominantThread = null, dominantShare = null,
                    detectionRule = null, autoStopOutcome = null,
                    looping = false, temp = temp, lastCheck = now
                )
            }
            return
        }
        val stat = ShizukuManager.readProcStat(pid)
        if (stat == null) {
            if (prevState == WatchState.MUTER) {
                notificationManager().cancel(ALERT_NOTIF_ID)
                repo.log("LOOP_BERHENTI", 0f, temp, "MediaProvider tidak bisa dibaca — loop selesai")
            }
            resetDetectionState()
            repo.updateStatus {
                it.copy(
                    shizukuRunning = true, shizukuGranted = true,
                    mediaFound = true, cpu = null, state = WatchState.TENANG,
                    dominantThread = null, dominantShare = null,
                    detectionRule = null, autoStopOutcome = null,
                    looping = false, temp = temp, lastCheck = now
                )
            }
            return
        }

        // PID berganti = proses baru (mis. setelah force-stop manual): hitungan lama tidak berlaku.
        // Proses lama sudah tidak ada = loop lama berhenti.
        if (prevPid != null && prevPid != pid) {
            if (prevState == WatchState.MUTER) {
                notificationManager().cancel(ALERT_NOTIF_ID)
                repo.log("LOOP_BERHENTI", 0f, temp, "MediaProvider restart — loop lama selesai")
            }
            prevTicks = null
            prevTimeMs = 0L
            prevThreadTicks = emptyMap()
            patternSince = null
            hardSince = null
            highSince = null
            prevState = WatchState.TENANG
        }
        prevPid = pid

        val ticks = stat.first + stat.second
        var cpu: Float? = null
        var dominantThread: String? = null
        var dominantShare: Float? = null
        val prevTicksValue = prevTicks
        if (prevTicksValue != null && prevTimeMs > 0) {
            val deltaSeconds = (now - prevTimeMs) / 1000f
            if (deltaSeconds > 0) {
                // 100 tick = 1 detik CPU; persen terhadap 1 core.
                var procCpu = (ticks - prevTicksValue) / 100f / deltaSeconds * 100f
                if (procCpu < 0f) procCpu = 0f
                cpu = procCpu

                // Pangsa thread: selisih tick tiap thread terhadap selisih tick proses.
                val threadStats = ShizukuManager.readThreadStats(pid)
                if (threadStats != null && procCpu > 0f) {
                    var bestName: String? = null
                    var bestCpu = 0f
                    for (t in threadStats) {
                        val prev = prevThreadTicks[t.tid]
                        if (prev != null) {
                            var threadCpu = (t.ticks - prev) / 100f / deltaSeconds * 100f
                            if (threadCpu < 0f) threadCpu = 0f
                            if (threadCpu > bestCpu) {
                                bestCpu = threadCpu
                                bestName = t.name
                            }
                        }
                    }
                    if (bestName != null) {
                        dominantThread = bestName
                        dominantShare = (bestCpu / procCpu * 100f).coerceIn(0f, 100f)
                    }
                }
                if (threadStats != null) {
                    prevThreadTicks = threadStats.associate { it.tid to it.ticks }
                }
            }
        }
        prevTicks = ticks
        prevTimeMs = now

        var state = prevState
        var detectionRule: String? = if (state == WatchState.MUTER) {
            repo.status.value.detectionRule
        } else {
            null
        }
        var autoStopOutcome: String? = if (state == WatchState.MUTER) {
            repo.status.value.autoStopOutcome
        } else {
            null
        }
        if (cpu != null) {
            // Tiga aturan loop berbasis durasi (V2-6). Interval cek boleh
            // 15/30/60 detik, tetapi makna 1 menit dan 5 menit tidak berubah.
            val patternCondition = settings.patternRecognition &&
                cpu > settings.cpuThreshold.toFloat() &&
                (dominantShare ?: 0f) >= THREAD_SHARE_THRESHOLD
            val hardCondition = settings.patternRecognition &&
                cpu > CPU_HARD_THRESHOLD
            val highCondition = cpu > CPU_SAFETY_THRESHOLD

            patternSince = when {
                !patternCondition -> null
                patternSince == null -> now
                else -> patternSince
            }
            hardSince = when {
                !hardCondition -> null
                hardSince == null -> now
                else -> hardSince
            }
            highSince = when {
                !highCondition -> null
                highSince == null -> now
                else -> highSince
            }

            val patternReady = patternSince?.let {
                now - it >= PATTERN_DURATION_MS
            } == true
            val hardReady = hardSince?.let {
                now - it >= PATTERN_DURATION_MS
            } == true
            val safetyReady = highSince?.let {
                now - it >= SAFETY_DURATION_MS
            } == true

            // Aturan mana yang memicu MUTER (null = belum ada yang terpenuhi).
            val ruleText: String? = when {
                patternReady ->
                    "Satu thread mendominasi (${dominantThread ?: "?"}, " +
                        "${dominantShare?.toInt() ?: 0}%)"
                hardReady ->
                    "CPU di atas 150% (dua thread berputar bersamaan)"
                safetyReady ->
                    "CPU tinggi 5 menit tidak berhenti-berhenti"
                else -> null
            }
            state = when {
                ruleText != null -> WatchState.MUTER
                highCondition || patternCondition -> WatchState.WASPADA
                else -> WatchState.TENANG
            }
            detectionRule = if (state == WatchState.MUTER) ruleText else null
            if (state != WatchState.MUTER) {
                autoStopOutcome = null
            }

            // Transisi status -> notifikasi + riwayat (suhu hanya dicatat, bukan syarat).
            if (state == WatchState.MUTER && prevState != WatchState.MUTER) {
                repo.log(
                    "LOOP_TERDETEKSI", cpu, temp,
                    ruleText ?: "Pola loop lengkap",
                    threadName = dominantThread,
                    threadShare = dominantShare
                )
                // Catat waktu loop — kartu file pemicu mencari file media
                // baru di sekitar jam ini.
                SettingsStore.setLastLoopTime(this, now)
                autoStopOutcome = if (settings.autoStop) {
                    autoForceStop(cpu, temp, dominantThread, dominantShare)
                } else {
                    "DISABLED"
                }
                sendMuterAlert(
                    cpu = cpu,
                    ruleText = ruleText,
                    sticky = settings.stickyNotifications,
                    outcome = autoStopOutcome
                )
            } else if (
                state == WatchState.MUTER &&
                prevState == WatchState.MUTER &&
                autoStopOutcome == "DISABLED" &&
                settings.autoStop
            ) {
                // Hentikan otomatis baru dinyalakan saat loop masih jalan:
                // langsung kerjakan pada siklus ini, jangan tunggu loop berikutnya.
                autoStopOutcome = autoForceStop(cpu, temp, dominantThread, dominantShare)
                sendMuterAlert(
                    cpu = cpu,
                    ruleText = detectionRule,
                    sticky = settings.stickyNotifications,
                    outcome = autoStopOutcome
                )
            } else if (state == WatchState.WASPADA && prevState == WatchState.TENANG) {
                repo.log(
                    "WASPADA", cpu, temp,
                    "CPU ${cpu.toInt()}% tapi pola loop belum lengkap — aku mengawasi",
                    threadName = dominantThread,
                    threadShare = dominantShare
                )
                sendWaspadaAlert(
                    cpu,
                    dominantThread,
                    dominantShare,
                    settings.stickyNotifications
                )
            } else if (prevState == WatchState.MUTER && state != WatchState.MUTER) {
                notificationManager().cancel(ALERT_NOTIF_ID)
                if (cpu < LOOP_STOPPED_CPU) {
                    repo.log("LOOP_BERHENTI", cpu, temp, "CPU kembali normal — loop selesai")
                    sendLoopStopped(cpu, temp)
                }
            }
            prevState = state
        }

        repo.updateStatus {
            it.copy(
                shizukuRunning = true, shizukuGranted = true,
                mediaFound = true, cpu = cpu, temp = temp,
                state = state,
                dominantThread = dominantThread,
                dominantShare = dominantShare,
                detectionRule = detectionRule,
                autoStopOutcome = autoStopOutcome,
                looping = state == WatchState.MUTER,
                lastCheck = now
            )
        }
    }

    /** Terapkan pilihan "Notifikasi yang tidak hilang" dari Pengaturan. */
    private fun NotificationCompat.Builder.applySticky(
        sticky: Boolean
    ): NotificationCompat.Builder = apply {
        setOngoing(sticky)
        setAutoCancel(!sticky)
    }

    /** Notifikasi MUTER: teksnya jujur mengikuti hasil usaha menghentikan. */
    private fun sendMuterAlert(
        cpu: Float,
        ruleText: String?,
        sticky: Boolean,
        outcome: String?
    ) {
        val rule = if (ruleText != null) " $ruleText." else ""
        val actionText = when (outcome) {
            "STOPPED" -> "Sudah aku hentikan otomatis."
            "LIMIT" -> "Batas hentikan otomatis tercapai, perlu kamu cek manual."
            "FAILED" -> "Aku gagal menghentikannya, perlu kamu cek manual."
            "DISABLED" -> "Hentikan otomatis sedang mati, ketuk Hentikan Sekarang di aplikasi."
            else -> "Aku hentikan sekarang."
        }
        val notification = NotificationCompat.Builder(this, CHANNEL_ALERT)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("Baterai sedang terkuras!")
            .setContentText(
                "MediaProvider muter (CPU ${cpu.toInt()}%).$rule $actionText"
            )
            .setContentIntent(openAppIntent())
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .applySticky(sticky)
            .build()
        notificationManager().notify(ALERT_NOTIF_ID, notification)
    }

    /** Notifikasi WASPADA: sekali per episode, lengket mengikuti pengaturan. */
    private fun sendWaspadaAlert(
        cpu: Float,
        thread: String?,
        share: Float?,
        sticky: Boolean
    ) {
        val threadText = if (thread != null && share != null) {
            " (thread dominan $thread ${share.toInt()}%)"
        } else {
            ""
        }
        val notification = NotificationCompat.Builder(this, CHANNEL_ALERT)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Ada yang mulai aneh")
            .setContentText("CPU MediaProvider ${cpu.toInt()}%$threadText — aku mengawasi…")
            .setContentIntent(openAppIntent())
            .applySticky(sticky)
            .build()
        notificationManager().notify(WASPADA_NOTIF_ID, notification)
    }

    /** Notifikasi Shizuku mati; teks sama dengan contoh di Pengaturan. */
    private fun sendShizukuDeadAlert(sticky: Boolean) {
        val notification = NotificationCompat.Builder(this, CHANNEL_ALERT)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("Aku butuh bantuanmu")
            .setContentText(
                "Shizuku mati setelah HP restart. Buka MotoWatchdog, " +
                    "cuma 3 langkah untuk menyalakannya lagi."
            )
            .setContentIntent(openAppIntent())
            .applySticky(sticky)
            .build()
        notificationManager().notify(SHIZUKU_NOTIF_ID, notification)
    }

    /**
     * Force-stop otomatis saat MUTER! (PRD v2 §4.4).
     * Hanya target MediaProvider, tidak pernah proses lain.
     * Batas 3x per jam: kalau sudah 3x dan loop masih kambuh, berhenti
     * force-stop dan minta Adit cek manual (tombol ada di kartu MUTER!).
     */
    private suspend fun autoForceStop(
        cpu: Float, temp: Float, thread: String?, share: Float?
    ): String {
        val now = System.currentTimeMillis()
        val used = repo.countSince("FORCE_STOP", now - FORCE_STOP_WINDOW_MS)
        if (used >= FORCE_STOP_MAX_PER_HOUR) {
            repo.log(
                "FORCE_STOP_LIMIT", cpu, temp,
                "Loop kambuh terus — sudah $FORCE_STOP_MAX_PER_HOUR" +
                    "x aku hentikan dalam 1 jam, perlu dicek manual",
                threadName = thread,
                threadShare = share
            )
            val notification = NotificationCompat.Builder(this, CHANNEL_ALERT)
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle("Loop kambuh terus")
                .setContentText(
                    "Sudah $FORCE_STOP_MAX_PER_HOUR" +
                        "x aku hentikan dalam 1 jam. Buka aplikasi untuk hentikan manual."
                )
                .setContentIntent(openAppIntent())
                .setAutoCancel(true)
                .build()
            notificationManager().notify(FORCE_STOP_NOTIF_ID, notification)
            return "LIMIT"
        }
        val ok = ShizukuManager.forceStop(ShizukuManager.TARGET_PACKAGE)
        if (ok) {
            repo.log(
                "FORCE_STOP", cpu, temp,
                "Aku hentikan otomatis (ke-${used + 1} dalam 1 jam)",
                threadName = thread,
                threadShare = share
            )
            val notification = NotificationCompat.Builder(this, CHANNEL_ALERT)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Sudah aku hentikan")
                .setContentText(
                    "MediaProvider aku force-stop. Aku awasi apakah kambuh lagi."
                )
                .setContentIntent(openAppIntent())
                .setAutoCancel(true)
                .build()
            notificationManager().notify(FORCE_STOP_NOTIF_ID, notification)
            return "STOPPED"
        } else {
            repo.log(
                "FORCE_STOP", cpu, temp,
                "Aku gagal menghentikan MediaProvider — perintah tidak jalan",
                threadName = thread,
                threadShare = share
            )
            val notification = NotificationCompat.Builder(this, CHANNEL_ALERT)
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle("Aku gagal menghentikannya")
                .setContentText(
                    "Perintah force-stop tidak jalan. Buka aplikasi untuk hentikan manual."
                )
                .setContentIntent(openAppIntent())
                .setAutoCancel(true)
                .build()
            notificationManager().notify(FORCE_STOP_NOTIF_ID, notification)
            return "FAILED"
        }
    }

    private fun sendLoopStopped(cpu: Float, temp: Float) {
        val notification = NotificationCompat.Builder(this, CHANNEL_ALERT)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Loop berhenti")
            .setContentText(
                "CPU MediaProvider kembali ${cpu.toInt()}%, suhu " +
                    "${String.format(Locale("id"), "%.1f", temp)}°C. " +
                    "HP kamu aman lagi."
            )
            .setContentIntent(openAppIntent())
            .setAutoCancel(true)
            .build()
        notificationManager().notify(ALERT_NOTIF_ID, notification)
    }
}

/** Setelah HP restart, jalankan lagi penjaga kalau saklarnya masih aktif. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val enabled = runBlocking {
            SettingsStore.guardEnabledFlow(context).first()
        }
        if (enabled) {
            val serviceIntent = Intent(context, WatchdogService::class.java)
            androidx.core.content.ContextCompat.startForegroundService(context, serviceIntent)
        }
    }
}
