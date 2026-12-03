package com.adit.motowatchdog

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.adit.motowatchdog.data.FileScanner
import com.adit.motowatchdog.data.IsolatedFile
import com.adit.motowatchdog.data.MediaFile
import com.adit.motowatchdog.data.SettingsStore
import com.adit.motowatchdog.data.WatchRepository
import com.adit.motowatchdog.data.WatchStatus
import com.adit.motowatchdog.service.WatchdogService
import com.adit.motowatchdog.shizuku.ShizukuManager
import com.adit.motowatchdog.shizuku.ShizukuManager.ProcessInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** ID notifikasi "File diisolasi" (V2-3). */
private const val NOTIF_ISOLATED_ID = 1001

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

    // ---- Task Manager (V2-2, PRD §4.5) ----
    private val _processes = MutableStateFlow<List<ProcessInfo>>(emptyList())
    val processes: StateFlow<List<ProcessInfo>> = _processes.asStateFlow()

    private val _processesLoading = MutableStateFlow(false)
    val processesLoading: StateFlow<Boolean> = _processesLoading.asStateFlow()

    private val _processesError = MutableStateFlow<String?>(null)
    val processesError: StateFlow<String?> = _processesError.asStateFlow()

    private val _selectedProcess = MutableStateFlow<ProcessInfo?>(null)
    val selectedProcess: StateFlow<ProcessInfo?> = _selectedProcess.asStateFlow()

    /** Thread dengan CPU total terbesar dari proses yang dipilih (untuk detail). */
    private val _hottestThread = MutableStateFlow<String?>(null)
    val hottestThread: StateFlow<String?> = _hottestThread.asStateFlow()

    /** Muat ulang daftar proses lewat Shizuku. */
    fun loadProcesses() {
        viewModelScope.launch {
            _processesLoading.value = true
            _processesError.value = null
            val list = withContext(Dispatchers.IO) { ShizukuManager.listProcesses() }
            if (list == null) {
                _processesError.value = "Tidak bisa membaca daftar proses — " +
                    "periksa Shizuku masih aktif."
                _processes.value = emptyList()
            } else {
                _processes.value = list
            }
            _processesLoading.value = false
        }
    }

    /** Pilih satu proses untuk dilihat detailnya (dan di-terminate). */
    fun selectProcess(info: ProcessInfo?) {
        _selectedProcess.value = info
        _hottestThread.value = null
        if (info != null) {
            viewModelScope.launch {
                val threads = withContext(Dispatchers.IO) {
                    ShizukuManager.readThreadStats(info.pid)
                }
                val hottest = threads?.maxByOrNull { it.ticks }
                _hottestThread.value = if (hottest != null) {
                    val seconds = hottest.ticks / 100
                    "${hottest.name} — total $seconds dtk CPU"
                } else {
                    "—"
                }
            }
        }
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
                if (ok) "Dimatikan manual dari Task Manager: ${info.name} (PID ${info.pid})"
                else "Gagal mematikan: ${info.name} (PID ${info.pid})"
            )
            _selectedProcess.value = null
            loadProcesses()
        }
    }

    /** Force-stop manual MediaProvider dari kartu MUTER! (saat batas otomatis habis). */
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
                if (ok) "Force-stop manual dari kartu MUTER!"
                else "Force-stop manual GAGAL — perintah tidak jalan"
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
            try {
                val found = withContext(Dispatchers.IO) {
                    FileScanner.querySuspects(getApplication(), loopTime)
                }
                _suspects.value = found.filter { it.path !in _dismissedSuspects.value }
            } catch (e: SecurityException) {
                _suspectsError.value = "Izin akses media belum diberikan — " +
                    "kartu tersangka belum bisa tampil."
                _suspects.value = emptyList()
            } catch (e: Exception) {
                _suspectsError.value = "Tidak bisa membaca daftar file media."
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
                    toast("Shizuku mati — isolasi belum bisa jalan. Aktifkan Shizuku dulu.")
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
                        "File ${file.name} dipindah ke folder isolasi " +
                            "(kemungkinan pemicu loop)"
                    )
                    notifyIsolated(file.name)
                    _dismissedSuspects.value = _dismissedSuspects.value + file.path
                    _suspects.value = _suspects.value.filter { it.path != file.path }
                    toast("File ${file.name} diisolasi.")
                } else {
                    toast("Gagal memindahkan file — coba lagi.")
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
                    toast("Shizuku mati — kembalikan belum bisa jalan. Aktifkan Shizuku dulu.")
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
                        "File ${file.fileName} dikembalikan ke ${file.originalPath}"
                    )
                    toast("File ${file.fileName} dikembalikan.")
                } else {
                    toast("Gagal mengembalikan file — coba lagi.")
                }
            } finally {
                _isolating.value = false
            }
        }
    }

    private fun toast(message: String) {
        Toast.makeText(getApplication(), message, Toast.LENGTH_LONG).show()
    }

    /** Notifikasi setelah file diisolasi (teks dari UI_DESIGN-v2.md). */
    private fun notifyIsolated(fileName: String) {
        val context = getApplication<Application>()
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            "watchdog_alert", "Peringatan loop", NotificationManager.IMPORTANCE_HIGH
        )
        manager.createNotificationChannel(channel)
        val notification = NotificationCompat.Builder(context, "watchdog_alert")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("File diisolasi")
            .setContentText("File $fileName diisolasi, kemungkinan pemicu loop.")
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

    /** "Matikan Penjaga" (PRD §4.7): matikan service + cabut notifikasi. */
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
