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
 * Penjaga latar belakang (foreground service).
 *
 * Cek setiap 30 detik: suhu baterai + CPU MediaProvider lewat Shizuku (baca saja).
 * Pemicu loop: CPU > 80% selama 3 cek berturut-turut (> 1 menit) DAN suhu > 38°C.
 * TAHAP A: kalau pemicu terpenuhi, kirim notifikasi saja — TIDAK force-stop.
 */
class WatchdogService : Service() {

    companion object {
        const val ACTION_STOP = "com.adit.motowatchdog.STOP"
        private const val NOTIF_ID = 1
        private const val ALERT_NOTIF_ID = 2
        private const val CHANNEL_STATUS = "watchdog_status"
        private const val CHANNEL_ALERT = "watchdog_alert"
        private const val CHECK_INTERVAL_MS = 30_000L
        private const val CPU_THRESHOLD = 80f
        private const val TEMP_THRESHOLD = 38f
        /** 3 cek berturut-turut di atas ambang = lebih dari 1 menit. */
        private const val HIGH_SAMPLES_NEEDED = 3
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var repo: WatchRepository

    private var prevTicks: Long? = null
    private var prevTimeMs: Long = 0L
    private var highCount = 0
    private var loopActive = false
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
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        scope.cancel()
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

    private suspend fun checkOnce() {
        val now = System.currentTimeMillis()
        val temp = batteryTempCelsius()

        if (!ShizukuManager.isRunning() || !ShizukuManager.hasPermission()) {
            repo.updateStatus {
                it.copy(
                    shizukuRunning = ShizukuManager.isRunning(),
                    shizukuGranted = false,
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
            repo.updateStatus {
                it.copy(
                    shizukuRunning = true, shizukuGranted = true,
                    mediaFound = false, cpu = null, temp = temp, lastCheck = now
                )
            }
            return
        }
        val stat = ShizukuManager.readProcStat(pid)
        if (stat == null) {
            repo.updateStatus {
                it.copy(
                    shizukuRunning = true, shizukuGranted = true,
                    mediaFound = true, cpu = null, temp = temp, lastCheck = now
                )
            }
            return
        }

        val ticks = stat.first + stat.second
        var cpu: Float? = null
        val prevTicksValue = prevTicks
        if (prevTicksValue != null && prevTimeMs > 0) {
            val deltaSeconds = (now - prevTimeMs) / 1000f
            if (deltaSeconds > 0) {
                // 100 tick = 1 detik CPU; persen terhadap 1 core.
                cpu = (ticks - prevTicksValue) / 100f / deltaSeconds * 100f
                if (cpu < 0f) cpu = 0f
            }
        }
        prevTicks = ticks
        prevTimeMs = now

        if (cpu != null) {
            if (cpu > CPU_THRESHOLD) highCount++ else highCount = 0

            if (!loopActive && highCount >= HIGH_SAMPLES_NEEDED && temp > TEMP_THRESHOLD) {
                loopActive = true
                repo.log(
                    "LOOP_TERDETEKSI", cpu, temp,
                    "CPU di atas 80% lebih dari 1 menit, suhu ${temp}°C"
                )
                sendAlert(cpu, temp)
            } else if (loopActive && cpu < 20f) {
                loopActive = false
                highCount = 0
                repo.log("LOOP_BERHENTI", cpu, temp, "CPU kembali normal")
                sendLoopStopped(cpu, temp)
            }
        }

        repo.updateStatus {
            it.copy(
                shizukuRunning = true, shizukuGranted = true,
                mediaFound = true, cpu = cpu, temp = temp,
                looping = loopActive, lastCheck = now
            )
        }
    }

    private fun sendAlert(cpu: Float, temp: Float) {
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val notification = NotificationCompat.Builder(this, CHANNEL_ALERT)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("MediaProvider lagi muter")
            .setContentText(
                "CPU ${cpu.toInt()}%, suhu ${temp}°C. Buka MotoWatchdog untuk force-stop manual."
            )
            .setContentIntent(openAppIntent())
            .setAutoCancel(true)
            .build()
        manager.notify(ALERT_NOTIF_ID, notification)
    }

    private fun sendLoopStopped(cpu: Float, temp: Float) {
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val notification = NotificationCompat.Builder(this, CHANNEL_ALERT)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Loop berhenti")
            .setContentText("CPU MediaProvider kembali ${cpu.toInt()}%, suhu ${temp}°C.")
            .setContentIntent(openAppIntent())
            .setAutoCancel(true)
            .build()
        manager.notify(ALERT_NOTIF_ID, notification)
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
