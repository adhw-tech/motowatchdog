package com.adit.motowatchdog

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.adit.motowatchdog.service.WatchdogService
import com.adit.motowatchdog.ui.BottomDock
import com.adit.motowatchdog.ui.HistoryScreen
import com.adit.motowatchdog.ui.MainScreen
import com.adit.motowatchdog.ui.MotoWatchdogTheme
import com.adit.motowatchdog.ui.ScreenTab
import com.adit.motowatchdog.ui.SettingsScreen
import com.adit.motowatchdog.ui.TaskManagerScreen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private val permissionListener =
        Shizuku.OnRequestPermissionResultListener { _, _ ->
            viewModel.refreshShizuku()
        }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { startGuardIfEnabled() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Shizuku.addRequestPermissionResultListener(permissionListener)
        viewModel.refreshShizuku()
        requestNotificationPermissionIfNeeded()
        setContent {
            val darkTheme by viewModel.darkTheme.collectAsState()
            MotoWatchdogTheme(darkTheme = darkTheme) {
                val status by viewModel.status.collectAsState()
                val history by viewModel.history.collectAsState()
                val guardEnabled by viewModel.guardEnabled.collectAsState()
                var tab by remember { mutableStateOf(ScreenTab.BERANDA) }

                // Task Manager: muat daftar proses tiap kali layarnya dibuka.
                val processes by viewModel.processes.collectAsState()
                val processesLoading by viewModel.processesLoading.collectAsState()
                val processesError by viewModel.processesError.collectAsState()
                val selectedProcess by viewModel.selectedProcess.collectAsState()
                val hottestThread by viewModel.hottestThread.collectAsState()
                LaunchedEffect(tab) {
                    if (tab == ScreenTab.TASK_MANAGER) {
                        viewModel.loadProcesses()
                    }
                }

                Scaffold(
                    bottomBar = {
                        BottomDock(current = tab, onSelect = { tab = it })
                    }
                ) { padding ->
                    Box(
                        modifier = Modifier.padding(padding)
                    ) {
                        when (tab) {
                            ScreenTab.BERANDA -> MainScreen(
                                status = status,
                                history = history,
                                guardEnabled = guardEnabled,
                                darkTheme = darkTheme,
                                onToggleGuard = { viewModel.setGuard(it) },
                                onToggleTheme = { viewModel.setDarkTheme(!darkTheme) },
                                onActivateShizuku = { viewModel.requestShizukuPermission() },
                                onForceStopNow = { viewModel.forceStopMediaProvider() },
                                onShowHistory = { tab = ScreenTab.RIWAYAT },
                                onShowSettings = { tab = ScreenTab.PENGATURAN },
                                onStopGuard = {
                                    viewModel.stopGuardCompletely()
                                    finishAndRemoveTask()
                                }
                            )
                            ScreenTab.TASK_MANAGER -> TaskManagerScreen(
                                processes = processes,
                                loading = processesLoading,
                                error = processesError,
                                selected = selectedProcess,
                                hottestThread = hottestThread,
                                shizukuRunning = status.shizukuRunning,
                                shizukuGranted = status.shizukuGranted,
                                isLooping = status.looping,
                                onRefresh = { viewModel.loadProcesses() },
                                onSelect = { viewModel.selectProcess(it) },
                                onTerminate = { viewModel.terminateSelectedProcess() }
                            )
                            ScreenTab.RIWAYAT -> HistoryScreen(
                                history = history,
                                onBack = { tab = ScreenTab.BERANDA }
                            )
                            ScreenTab.PENGATURAN -> SettingsScreen(
                                darkTheme = darkTheme,
                                shizukuRunning = status.shizukuRunning,
                                shizukuGranted = status.shizukuGranted,
                                batteryOptimizationIgnored =
                                    viewModel.isIgnoringBatteryOptimizations(),
                                onToggleTheme = { viewModel.setDarkTheme(it) },
                                onOpenShizuku = { viewModel.openShizukuApp() },
                                onRequestBatteryOptimization = {
                                    viewModel.requestIgnoreBatteryOptimizations()
                                },
                                onStopGuard = {
                                    viewModel.stopGuardCompletely()
                                    finishAndRemoveTask()
                                },
                                onBack = { tab = ScreenTab.BERANDA }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshShizuku()
    }

    override fun onDestroy() {
        Shizuku.removeRequestPermissionResultListener(permissionListener)
        super.onDestroy()
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            startGuardIfEnabled()
        }
    }

    private fun startGuardIfEnabled() {
        viewModel.refreshShizuku()
        // Kalau saklar Penjaga masih aktif, jalankan service saat aplikasi dibuka.
        lifecycleScope.launch {
            if (viewModel.guardEnabled.first()) {
                val intent = android.content.Intent(this@MainActivity, WatchdogService::class.java)
                ContextCompat.startForegroundService(this@MainActivity, intent)
            }
        }
    }
}
