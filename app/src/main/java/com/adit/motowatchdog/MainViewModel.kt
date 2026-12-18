package com.adit.motowatchdog

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.adit.motowatchdog.data.FileScanner
import com.adit.motowatchdog.data.IsolatedFile
import com.adit.motowatchdog.data.MediaFile
import com.adit.motowatchdog.data.SettingsStore
import com.adit.motowatchdog.data.WatchRepository
import com.adit.motowatchdog.data.WatchSettings
import com.adit.motowatchdog.data.WatchStatus
import com.adit.motowatchdog.service.WatchdogService
import com.adit.motowatchdog.shizuku.ShizukuManager
import com.adit.motowatchdog.shizuku.ShizukuManager.ProcessInfo
import com.adit.motowatchdog.shizuku.ShizukuManager.ProcessSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** ID notifikasi "File diisolasi" (V2-3). */
private const val NOTIF_ISOLATED_ID = 1001

/** Kabar singkat dalam aplikasi; id membedakan pesan yang teksnya sama. */
data class ToastMessage(val id: Long, val text: String)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = WatchRepository.get(application)

    val status: StateFlow<WatchStatus> = repo.status

    /** Riwayat lengkap (V2-3): semua kejadian di Room, terbaru dulu. */
    val history = repo.recentEvents(100)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val guardEnabled: StateFlow<Boolean> = SettingsStore.guardEnabledFlow(application)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    /** Tema gelap bawaan (true); false = terang. Tersimpan di DataStore. */
    val darkTheme: StateFlow<Boolean> = SettingsStore.darkThemeFlow(application)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    /** Pengaturan penjaga V2-6; service membaca nilai yang sama tiap siklus. */
    val watchSettings: StateFlow<WatchSettings> =
        SettingsStore.watchSettingsFlow(application)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WatchSettings())

    private val _toast = MutableStateFlow<ToastMessage?>(null)
    val toast: StateFlow<ToastMessage?> = _toast.asStateFlow()

    fun clearToast(id: Long) {
        if (_toast.value?.id == id) {
            _toast.value = null
        }
    }

    // ---- Task Manager (V2-2, PRD §4.5) ----
    private val _processes = MutableStateFlow<List<ProcessInfo>>(emptyList())
    val processes: StateFlow<List<ProcessInfo>> = _processes.asStateFlow()

    private val _processesLoading = MutableStateFlow(false)
    val processesLoading: StateFlow<Boolean> = _processesLoading.asStateFlow()

    private val _processesError = MutableStateFlow<String?>(null)
    val processesError: StateFlow<String?> = _processesError.asStateFlow()

    private val _selectedProcess = MutableStateFlow<ProcessInfo?>(null)
    val selectedProcess: StateFlow<ProcessInfo?> = _selectedProcess.asStateFlow()

    /**
     * Snapshot proses terakhir (V2-5): CPU sesaat dihitung dari selisih
     * ticks dua snapshot, bukan rata-rata seumur proses dari ps.
     */
    private var prevSnapshot: ProcessSnapshot? = null

    /** Ukur ulang daftar proses lewat Shizuku (CPU sesaat, urut terbesar). */
    fun loadProcesses() {
        viewModelScope.launch {
            _processesLoading.value = true
            _processesError.value = null
            val list = measureProcesses()
            if (list == null) {
                _processesError.value = "Aku tidak bisa membaca daftar proses — " +
                    "periksa Shizuku masih aktif."
                _processes.value = emptyList()
            } else {
                _processes.value = list
            }
            _processesLoading.value = false
        }
    }

    /**
     * Ambil snapshot sekarang, lalu hitung CPU sesaat terhadap snapshot
     * sebelumnya bila masih segar (1 detik sampai 2 menit). Kalau belum
     * ada snapshot sebelumnya (pertama dibuka), ambil dua snapshot
     * berjeda 1,5 detik supaya angka langsung nyata.
     */
    private suspend fun measureProcesses(): List<ProcessInfo>? =
        withContext(Dispatchers.IO) {
            val nowSnap = ShizukuManager.readProcessSnapshot()
                ?: return@withContext null
            val prev = prevSnapshot
            val elapsedMs = if (prev != null) nowSnap.timeMs - prev.timeMs else 0L
            val pair = if (prev != null && elapsedMs in 1_000..120_000) {
                prev to nowSnap
            } else {
                delay(1_500)
                val second = ShizukuManager.readProcessSnapshot()
                    ?: return@withContext null
                nowSnap to second
            }
            prevSnapshot = pair.second
            computeProcessCpu(pair.first, pair.second)
        }

    /**
     * CPU sesaat per proses dari selisih dua snapshot.
     * 100 tick = 1 detik CPU, jadi cpu% = selisih ticks / detik berlalu.
     * Proses yang baru muncul di snapshot kedua tampil 0% untuk sekali
     * ukur ini (selisihnya belum diketahui), ukuran berikutnya nyata.
     */
    private fun computeProcessCpu(
        first: ProcessSnapshot,
        second: ProcessSnapshot
    ): List<ProcessInfo> {
        val elapsedSec = (second.timeMs - first.timeMs) / 1000f
        if (elapsedSec <= 0f) return emptyList()
        val result = ArrayList<ProcessInfo>()
        for ((pid, ticks) in second.ticksByPid) {
            val prevTicks = first.ticksByPid[pid]
            var cpu = if (prevTicks != null) {
                (ticks - prevTicks) / elapsedSec
            } else {
                0f
            }
            if (cpu < 0f) cpu = 0f
            result.add(
                ProcessInfo(
                    pid = pid,
                    name = second.nameByPid[pid] ?: "PID $pid",
                    cpu = cpu,
                    memKb = second.memKbByPid[pid] ?: 0L
                )
            )
        }
        result.sortByDescending { it.cpu }
        return result
    }

    /** Pilih satu proses untuk tombol tahan-hentikan di Task Manager. */
    fun selectProcess(info: ProcessInfo?) {
        _selectedProcess.value = info
    }

    /**
     * Terminate proses yang dipilih (PRD §4.5).
     * Aplikasi (nama ber-titik) -> am force-stop; proses native -> kill PID.
     * Proses yang dilindungi tidak bisa sampai ke sini (tombol nonaktif di UI).
     */
    fun terminateSelectedProcess() {
        val info = _selectedProcess.value ?: return
        if (ShizukuManager.isProtected(info.name)) return
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                if (info.name.contains('.')) {
                    ShizukuManager.forceStop(info.name)
                } else {
                    ShizukuManager.killProcess(info.pid)
                }
            }
            val statusNow = status.value
            repo.log(
                "TERMINATE",
                statusNow.cpu ?: 0f,
                statusNow.temp ?: 0f,
                if (ok) "Aku matikan manual dari Task Manager: ${info.name} (PID ${info.pid})"
                else "Gagal mematikan: ${info.name} (PID ${info.pid})"
            )
            toast(
                if (ok) {
                    "Proses ${info.name} sudah aku hentikan."
                } else {
                    "Aku gagal menghentikan ${info.name} — coba lagi."
                }
            )
            _selectedProcess.value = null
            loadProcesses()
        }
    }

    /** Hentikan MediaProvider manual (tombol "Hentikan Sekarang" di Beranda). */
    fun forceStopMediaProvider() {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                ShizukuManager.forceStop(ShizukuManager.TARGET_PACKAGE)
            }
            val statusNow = status.value
            repo.log(
                "FORCE_STOP",
                statusNow.cpu ?: 0f,
                statusNow.temp ?: 0f,
                if (ok) "Dihentikan manual (tombol Hentikan Sekarang)"
                else "Gagal menghentikan manual — perintah tidak jalan"
            )
            toast(
                if (ok) {
                    "MediaProvider sudah aku hentikan."
                } else {
                    "Aku gagal menghentikan MediaProvider — coba lagi."
                }
            )
        }
    }

    // ---- Kartu tersangka + isolasi file (V2-3, PRD §4.9–§4.10) ----
    /** Waktu loop terakhir terdeteksi (null kalau belum pernah ada loop sejak V2-3). */
    val lastLoopTime: StateFlow<Long?> = SettingsStore.lastLoopTimeFlow(application)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _suspects = MutableStateFlow<List<MediaFile>>(emptyList())
    val suspects: StateFlow<List<MediaFile>> = _suspects.asStateFlow()

    private val _suspectsLoading = MutableStateFlow(false)
    val suspectsLoading: StateFlow<Boolean> = _suspectsLoading.asStateFlow()

    private val _suspectsError = MutableStateFlow<String?>(null)
    val suspectsError: StateFlow<String?> = _suspectsError.asStateFlow()

    /**
     * Benar hanya bila error kartu tersangka memang soal izin media.
     * UI menampilkan tombol "Minta Izin Media" hanya untuk error ini;
     * error lain dapat pesan jujur + tombol "Coba lagi" (V2-5).
     */
    private val _suspectsPermissionError = MutableStateFlow(false)
    val suspectsPermissionError: StateFlow<Boolean> =
        _suspectsPermissionError.asStateFlow()

    /** Path tersangka yang sudah diputuskan (diisolasi / dibiarkan) — sesi ini saja. */
    private val _dismissedSuspects = MutableStateFlow<Set<String>>(emptySet())

    /** Satu pekerjaan isolasi/kembalikan sedang jalan (tombol dikunci selama itu). */
    private val _isolating = MutableStateFlow(false)
    val isolating: StateFlow<Boolean> = _isolating.asStateFlow()

    /** File yang sedang diisolasi, terbaru dulu. */
    val isolatedFiles = repo.isolatedFiles()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Cari file media baru di sekitar waktu loop terakhir. */
    fun loadSuspects() {
        val loopTime = lastLoopTime.value ?: return
        viewModelScope.launch {
            _suspectsLoading.value = true
            _suspectsError.value = null
            _suspectsPermissionError.value = false
            try {
                val found = withContext(Dispatchers.IO) {
                    FileScanner.querySuspects(getApplication(), loopTime)
                }
                _suspects.value = found.filter { it.path !in _dismissedSuspects.value }
            } catch (e: SecurityException) {
                _suspectsPermissionError.value = true
                _suspectsError.value = "Aku belum punya izin membaca foto dan " +
                    "video, jadi belum bisa mencari file pemicunya."
                _suspects.value = emptyList()
            } catch (e: Exception) {
                // Catat exception aslinya supaya diagnosis berikutnya
                // tidak menebak-nebak (pelajaran bug LIMIT V2-3).
                Log.e("MotoWatchdog", "Gagal membaca file media tersangka", e)
                _suspectsError.value = "Aku tidak bisa membaca daftar file " +
                    "media. Coba lagi sebentar lagi."
                _suspects.value = emptyList()
            }
            _suspectsLoading.value = false
        }
    }

    /** "Biarkan": file tidak diisolasi, hilang dari kartu untuk sesi ini. */
    fun dismissSuspect(file: MediaFile) {
        _dismissedSuspects.value = _dismissedSuspects.value + file.path
        _suspects.value = _suspects.value.filter { it.path != file.path }
    }

    /**
     * Pindahkan satu tersangka ke folder isolasi (PRD §4.9).
     * PINDAH, bukan hapus — file utuh dan bisa dikembalikan.
     * Hanya jalan bila Shizuku aktif; kalau mati, beri tahu dengan jujur.
     */
    fun isolateSuspect(file: MediaFile) {
        viewModelScope.launch {
            if (_isolating.value) return@launch
            _isolating.value = true
            try {
                if (!ShizukuManager.isRunning() || !ShizukuManager.hasPermission()) {
                    toast("Shizuku mati — aku belum bisa memindahkan file. Aktifkan Shizuku dulu.")
                    return@launch
                }
                val dest = withContext(Dispatchers.IO) {
                    ShizukuManager.isolateFile(file.path, file.name)
                }
                if (dest != null) {
                    repo.addIsolatedFile(
                        IsolatedFile(
                            fileName = file.name,
                            originalPath = file.path,
                            isolatedPath = dest,
                            size = file.size,
                            isolatedAt = System.currentTimeMillis()
                        )
                    )
                    val statusNow = status.value
                    repo.log(
                        "FILE_DIISOLASI",
                        statusNow.cpu ?: 0f,
                        statusNow.temp ?: 0f,
                        "File ${file.name} aku pindah ke folder isolasi " +
                            "(kemungkinan pemicu loop)"
                    )
                    notifyIsolated(file.name)
                    _dismissedSuspects.value = _dismissedSuspects.value + file.path
                    _suspects.value = _suspects.value.filter { it.path != file.path }
                    toast("File ${file.name} sudah aku amankan.")
                } else {
                    toast("Aku gagal memindahkan file — coba lagi.")
                }
            } finally {
                _isolating.value = false
            }
        }
    }

    /** Kembalikan file dari isolasi ke lokasi asal (PRD §4.10). */
    fun restoreIsolated(file: IsolatedFile) {
        viewModelScope.launch {
            if (_isolating.value) return@launch
            _isolating.value = true
            try {
                if (!ShizukuManager.isRunning() || !ShizukuManager.hasPermission()) {
                    toast("Shizuku mati — aku belum bisa mengembalikan file. Aktifkan Shizuku dulu.")
                    return@launch
                }
                val ok = withContext(Dispatchers.IO) {
                    ShizukuManager.restoreFile(file.isolatedPath, file.originalPath)
                }
                if (ok) {
                    repo.removeIsolatedFile(file.id)
                    val statusNow = status.value
                    repo.log(
                        "FILE_DIKEMBALIKAN",
                        statusNow.cpu ?: 0f,
                        statusNow.temp ?: 0f,
                        "File ${file.fileName} aku kembalikan ke ${file.originalPath}"
                    )
                    toast("File ${file.fileName} sudah aku kembalikan.")
                } else {
                    toast("Aku gagal mengembalikan file — coba lagi.")
                }
            } finally {
                _isolating.value = false
            }
        }
    }

    private fun toast(message: String) {
        _toast.value = ToastMessage(System.nanoTime(), message)
    }

    /** Notifikasi setelah file diamankan. */
    private fun notifyIsolated(fileName: String) {
        val context = getApplication<Application>()
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            "watchdog_alert", "Peringatan loop", NotificationManager.IMPORTANCE_HIGH
        )
        manager.createNotificationChannel(channel)
        val notification = NotificationCompat.Builder(context, "watchdog_alert")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("File sudah aku amankan")
            .setContentText("File $fileName aku pindah ke folder isolasi, kemungkinan pemicu loop.")
            .setAutoCancel(true)
            .build()
        manager.notify(NOTIF_ISOLATED_ID, notification)
    }

    // ---- Baterai (V2-2, PRD §4.6): lewati optimasi baterai ----
    fun isIgnoringBatteryOptimizations(): Boolean {
        val pm = getApplication<Application>()
            .getSystemService(Application.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(getApplication<Application>().packageName)
    }

    /** Buka halaman izin sistem untuk lewati optimasi baterai (sekali saja). */
    fun requestIgnoreBatteryOptimizations() {
        val context = getApplication<Application>()
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    /** "Istirahatkan penjaga" (PRD §4.7): matikan service + cabut notifikasi. */
    fun stopGuardCompletely() {
        viewModelScope.launch {
            SettingsStore.setGuardEnabled(getApplication(), false)
            val intent = Intent(getApplication(), WatchdogService::class.java).apply {
                action = WatchdogService.ACTION_STOP
            }
            getApplication<Application>().startService(intent)
        }
    }

    fun setDarkTheme(dark: Boolean) {
        viewModelScope.launch {
            SettingsStore.setDarkTheme(getApplication(), dark)
        }
    }

    fun setPatternRecognition(enabled: Boolean) {
        viewModelScope.launch {
            SettingsStore.setPatternRecognition(getApplication(), enabled)
        }
    }

    fun setAutoStop(enabled: Boolean) {
        viewModelScope.launch {
            SettingsStore.setAutoStop(getApplication(), enabled)
        }
    }

    fun setCpuThreshold(threshold: Int) {
        viewModelScope.launch {
            SettingsStore.setCpuThreshold(getApplication(), threshold)
        }
    }

    fun setCheckIntervalSec(seconds: Int) {
        viewModelScope.launch {
            SettingsStore.setCheckIntervalSec(getApplication(), seconds)
        }
    }

    fun setStickyNotifications(enabled: Boolean) {
        viewModelScope.launch {
            SettingsStore.setStickyNotifications(getApplication(), enabled)
        }
    }

    /** Baca ulang status Shizuku (misalnya setelah kembali dari aplikasi Shizuku). */
    fun refreshShizuku() {
        repo.updateStatus {
            it.copy(
                shizukuRunning = ShizukuManager.isRunning(),
                shizukuGranted = ShizukuManager.hasPermission()
            )
        }
    }

    /** Saklar Penjaga Aktif/Mati — benar-benar menjalankan / menghentikan service. */
    fun setGuard(enabled: Boolean) {
        viewModelScope.launch {
            SettingsStore.setGuardEnabled(getApplication(), enabled)
            val intent = Intent(getApplication(), WatchdogService::class.java)
            if (enabled) {
                ContextCompat.startForegroundService(getApplication(), intent)
            } else {
                getApplication<Application>().stopService(intent)
            }
        }
    }

    /** Minta izin Shizuku (dipanggil dari tombol "Aktifkan Shizuku"). */
    fun requestShizukuPermission() {
        if (ShizukuManager.isRunning()) {
            ShizukuManager.requestPermission(0)
        } else {
            openShizukuApp()
        }
    }

    /** Buka aplikasi Shizuku; kalau tidak ada, buka Play Store. */
    fun openShizukuApp() {
        val context = getApplication<Application>()
        val pm = context.packageManager
        val launch = pm.getLaunchIntentForPackage("moe.shizuku.privileged.api")
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launch)
        } else {
            val play = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("market://details?id=moe.shizuku.privileged.api")
            ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            context.startActivity(play)
        }
    }

}
