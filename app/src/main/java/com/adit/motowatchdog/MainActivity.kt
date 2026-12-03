package com.adit.motowatchdog

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.adit.motowatchdog.service.WatchdogService
import com.adit.motowatchdog.ui.HistoryScreen
import com.adit.motowatchdog.ui.MainScreen
import com.adit.motowatchdog.ui.MotoWatchdogTheme
import com.adit.motowatchdog.ui.SettingsScreen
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
                var showHistory by remember { mutableStateOf(false) }
                var showSettings by remember { mutableStateOf(false) }

                if (showHistory) {
                    HistoryScreen(
                        history = history,
                        onBack = { showHistory = false }
                    )
                } else if (showSettings) {
                    SettingsScreen(
                        darkTheme = darkTheme,
                        shizukuRunning = status.shizukuRunning,
                        shizukuGranted = status.shizukuGranted,
                        onToggleTheme = { viewModel.setDarkTheme(it) },
                        onOpenShizuku = { viewModel.openShizukuApp() },
                        onStopGuard = { viewModel.setGuard(false) },
                        onBack = { showSettings = false }
                    )
                } else {
                    MainScreen(
                        status = status,
                        history = history,
                        guardEnabled = guardEnabled,
                        darkTheme = darkTheme,
                        onToggleGuard = { viewModel.setGuard(it) },
                        onToggleTheme = { viewModel.setDarkTheme(!darkTheme) },
                        onActivateShizuku = { viewModel.requestShizukuPermission() },
                        onOpenMediaSettings = { viewModel.openMediaStorageSettings() },
                        onShowHistory = { showHistory = true },
                        onShowSettings = { showSettings = true },
                        onStopGuard = { viewModel.setGuard(false) }
                    )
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
