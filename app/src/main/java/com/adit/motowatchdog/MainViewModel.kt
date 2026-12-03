package com.adit.motowatchdog

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.adit.motowatchdog.data.SettingsStore
import com.adit.motowatchdog.data.WatchRepository
import com.adit.motowatchdog.data.WatchStatus
import com.adit.motowatchdog.service.WatchdogService
import com.adit.motowatchdog.shizuku.ShizukuManager
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = WatchRepository.get(application)

    val status: StateFlow<WatchStatus> = repo.status

    val history = repo.recentEvents(10)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val guardEnabled: StateFlow<Boolean> = SettingsStore.guardEnabledFlow(application)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    /** Tema gelap bawaan (true); false = terang. Tersimpan di DataStore. */
    val darkTheme: StateFlow<Boolean> = SettingsStore.darkThemeFlow(application)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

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

    /** Buka halaman info aplikasi Media Storage (untuk force-stop manual, Tahap A). */
    fun openMediaStorageSettings() {
        val context = getApplication<Application>()
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${ShizukuManager.TARGET_PACKAGE}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
