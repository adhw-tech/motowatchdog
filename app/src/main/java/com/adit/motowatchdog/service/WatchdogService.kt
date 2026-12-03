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

/**
 * Penjaga latar belakang (foreground service) — v2.
 *
 * Cek setiap 30 detik: suhu baterai (INFO SAJA, bukan syarat) + CPU MediaProvider
 * + CPU tiap thread-nya lewat Shizuku (baca saja).
 *
 * Deteksi loop dengan target ketat (PRD v2 §4.1): pola lengkap kalau
 * CPU proses > 80% DAN satu thread menyumbang ≥ 70% CPU proses,
 * pada 2 cek berturut-turut. Mesin status jujur (PRD v2 §4.2):
 * TENANG / WASPADA (CPU tinggi, pola belum lengkap) / MUTER! (pola lengkap).
 * Aturan keras: tidak pernah TENANG saat CPU > 80% menetap, apa pun suhunya.
 *
 * V2-2: kalau pola lengkap, force-stop otomatis lewat Shizuku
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
        private const val CHANNEL_STATUS = "watchdog_status"
        private const val CHANNEL_ALERT = "watchdog_alert"
        private const val CHECK_INTERVAL_MS = 30_000L
        private const val CPU_THRESHOLD = 80f
        private const val THREAD_SHARE_THRESHOLD = 70f
        /** Pola lengkap pada 2 cek berturut-turut (PRD v2 §4.1). */
        private const val PATTERN_SAMPLES_NEEDED = 2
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
    private var patternCount = 0
    private var prevState: WatchState = WatchState.TENANG
    private var shizukuDeadLogged = false

    override fun onCreate() {
        super.onCreate()
        repo = WatchRepository.get(this)
        createChannels()
        startForeground(NOTIF_ID, statusNotification("MotoWatchdog menjaga MediaProvider"))
        scope.launch {
            while (isActive) {
                try {
                    checkOnce()
                } catch (e: Exception) {
                    // Satu cek gagal tidak boleh mematikan penjaga.
                }
                delay(CHECK_INTERVAL_MS)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            // "Matikan Penjaga" (PRD §4.7): cabut semua notifikasi, matikan service.
            notificationManager().cancel(ALERT_NOTIF_ID)
            notificationManager().cancel(WASPADA_NOTIF_ID)
            notificationManager().cancel(FORCE_STOP_NOTIF_ID)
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
        patternCount = 0
        prevState = WatchState.TENANG
    }

    private suspend fun checkOnce() {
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
                    looping = false,
                    lastCheck = now,
                    temp = temp
                )
            }
            if (!shizukuDeadLogged) {
                repo.log("SHIZUKU_MATI", 0f, temp, "Shizuku mati atau izin belum diberikan")
                shizukuDeadLogged = true
            }
            return
        }
        shizukuDeadLogged = false

        val pid = ShizukuManager.findMediaProviderPid()
        if (pid == null) {
            if (prevState == WatchState.MUTER) {
                notificationManager().cancel(ALERT_NOTIF_ID)
                repo.log("LOOP_BERHENTI", 0f, temp, "MediaProvider tidak ditemukan — proses berhenti")
            }
            resetDetectionState()
            repo.updateStatus {
                it.copy(
                    shizukuRunning = true, shizukuGranted = true,
                    mediaFound = false, cpu = null, state = WatchState.TENANG,
                    dominantThread = null, dominantShare = null,
                    looping = false, temp = temp, lastCheck = now
                )
            }
            return
        }
        val stat = ShizukuManager.readProcStat(pid)
        if (stat == null) {
            if (prevState == WatchState.MUTER) {
                notificationManager().cancel(ALERT_NOTIF_ID)
                repo.log("LOOP_BERHENTI", 0f, temp, "MediaProvider tidak bisa dibaca — proses berhenti")
            }
            resetDetectionState()
            repo.updateStatus {
                it.copy(
                    shizukuRunning = true, shizukuGranted = true,
                    mediaFound = true, cpu = null, state = WatchState.TENANG,
                    dominantThread = null, dominantShare = null,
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
                repo.log("LOOP_BERHENTI", 0f, temp, "MediaProvider restart — proses lama berhenti")
            }
            prevTicks = null
            prevTimeMs = 0L
            prevThreadTicks = emptyMap()
            patternCount = 0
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
        if (cpu != null) {
            val pattern = cpu > CPU_THRESHOLD &&
                (dominantShare ?: 0f) >= THREAD_SHARE_THRESHOLD
            patternCount = if (pattern) patternCount + 1 else 0
            state = when {
                cpu > CPU_THRESHOLD && patternCount >= PATTERN_SAMPLES_NEEDED -> WatchState.MUTER
                cpu > CPU_THRESHOLD -> WatchState.WASPADA
                else -> WatchState.TENANG
            }

            // Transisi status -> notifikasi + riwayat (suhu hanya dicatat, bukan syarat).
            if (state == WatchState.MUTER && prevState != WatchState.MUTER) {
                repo.log(
                    "LOOP_TERDETEKSI", cpu, temp,
                    "CPU di atas 80% dan ${dominantThread ?: "?"} " +
                        "mendominasi ${dominantShare?.toInt() ?: 0}% — pola loop lengkap",
                    threadName = dominantThread,
                    threadShare = dominantShare
                )
                // V2-3: catat waktu loop — kartu tersangka mencari file media
                // baru di sekitar jam ini (PRD §4.9).
                SettingsStore.setLastLoopTime(this, now)
                sendMuterAlert(cpu, dominantThread, dominantShare)
                // V2-2: langsung force-stop otomatis (PRD §4.4).
                autoForceStop(cpu, temp, dominantThread, dominantShare)
            } else if (state == WatchState.WASPADA && prevState == WatchState.TENANG) {
                repo.log(
                    "WASPADA", cpu, temp,
                    "CPU di atas 80% tapi pola loop belum lengkap — mengawasi",
                    threadName = dominantThread,
                    threadShare = dominantShare
                )
                sendWaspadaAlert(cpu, dominantThread, dominantShare)
            } else if (prevState == WatchState.MUTER && state != WatchState.MUTER) {
                notificationManager().cancel(ALERT_NOTIF_ID)
                if (cpu < LOOP_STOPPED_CPU) {
                    repo.log("LOOP_BERHENTI", cpu, temp, "CPU kembali normal")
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
                looping = state == WatchState.MUTER,
                lastCheck = now
            )
        }
    }

    /** Notifikasi MUTER!: berbunyi dan menetap sampai loop berhenti atau dibuka. */
    private fun sendMuterAlert(cpu: Float, thread: String?, share: Float?) {
        val threadText = if (thread != null && share != null) {
            ", $thread mendominasi ${share.toInt()}%"
        } else {
            ""
        }
        val notification = NotificationCompat.Builder(this, CHANNEL_ALERT)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("MediaProvider lagi muter")
            .setContentText(
                "CPU ${cpu.toInt()}%$threadText. " +
                    "MotoWatchdog akan force-stop."
            )
            .setContentIntent(openAppIntent())
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setOngoing(true)
            .setAutoCancel(false)
            .build()
        notificationManager().notify(ALERT_NOTIF_ID, notification)
    }

    /** Notifikasi WASPADA: sekali, bisa dihapus. */
    private fun sendWaspadaAlert(cpu: Float, thread: String?, share: Float?) {
        val threadText = if (thread != null && share != null) {
            " (thread dominan $thread ${share.toInt()}%)"
        } else {
            ""
        }
        val notification = NotificationCompat.Builder(this, CHANNEL_ALERT)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("MediaProvider CPU tinggi")
            .setContentText("CPU ${cpu.toInt()}%$threadText — mengawasi…")
            .setContentIntent(openAppIntent())
            .setAutoCancel(true)
            .build()
        notificationManager().notify(WASPADA_NOTIF_ID, notification)
    }

    /**
     * Force-stop otomatis saat MUTER! (PRD v2 §4.4).
     * Hanya target MediaProvider, tidak pernah proses lain.
     * Batas 3x per jam: kalau sudah 3x dan loop masih kambuh, berhenti
     * force-stop dan minta Adit cek manual (tombol ada di kartu MUTER!).
     */
    private suspend fun autoForceStop(
        cpu: Float, temp: Float, thread: String?, share: Float?
    ) {
        val now = System.currentTimeMillis()
        val used = repo.countSince("FORCE_STOP", now - FORCE_STOP_WINDOW_MS)
        if (used >= FORCE_STOP_MAX_PER_HOUR) {
            repo.log(
                "FORCE_STOP_LIMIT", cpu, temp,
                "Loop kambuh terus — sudah $FORCE_STOP_MAX_PER_HOUR" +
                    "x force-stop dalam 1 jam, perlu dicek manual",
                threadName = thread,
                threadShare = share
            )
            val notification = NotificationCompat.Builder(this, CHANNEL_ALERT)
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle("Loop kambuh terus")
                .setContentText(
                    "Sudah $FORCE_STOP_MAX_PER_HOUR" +
                        "x force-stop dalam 1 jam. Buka aplikasi untuk hentikan manual."
                )
                .setContentIntent(openAppIntent())
                .setAutoCancel(true)
                .build()
            notificationManager().notify(FORCE_STOP_NOTIF_ID, notification)
            return
        }
        val ok = ShizukuManager.forceStop(ShizukuManager.TARGET_PACKAGE)
        if (ok) {
            repo.log(
                "FORCE_STOP", cpu, temp,
                "Force-stop otomatis MediaProvider (ke-${used + 1} dalam 1 jam)",
                threadName = thread,
                threadShare = share
            )
            val notification = NotificationCompat.Builder(this, CHANNEL_ALERT)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Loop dihentikan otomatis")
                .setContentText("MediaProvider di-force-stop. Mengawasi apakah kambuh lagi.")
                .setContentIntent(openAppIntent())
                .setAutoCancel(true)
                .build()
            notificationManager().notify(FORCE_STOP_NOTIF_ID, notification)
        } else {
            repo.log(
                "FORCE_STOP", cpu, temp,
                "Force-stop otomatis GAGAL — perintah tidak jalan",
                threadName = thread,
                threadShare = share
            )
        }
    }

    private fun sendLoopStopped(cpu: Float, temp: Float) {
        val notification = NotificationCompat.Builder(this, CHANNEL_ALERT)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Loop berhenti")
            .setContentText("CPU MediaProvider kembali ${cpu.toInt()}%, suhu ${temp}°C.")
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
