package com.adit.motowatchdog

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.adit.motowatchdog.service.WatchdogService
import com.adit.motowatchdog.ui.BottomDock
import com.adit.motowatchdog.ui.HistoryScreen
import com.adit.motowatchdog.ui.IsolatedFilesScreen
import com.adit.motowatchdog.ui.LocalMotoColors
import com.adit.motowatchdog.ui.MainScreen
import com.adit.motowatchdog.ui.MotoToast
import com.adit.motowatchdog.ui.MotoWatchdogTheme
import com.adit.motowatchdog.ui.RestGuardModal
import com.adit.motowatchdog.ui.ScreenTab
import com.adit.motowatchdog.ui.SettingsScreen
import com.adit.motowatchdog.ui.TaskManagerScreen
import kotlinx.coroutines.delay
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

    /**
     * Izin baca media (kartu file pemicu): foto + video, Android 13+.
     * Setelah Adit menjawab, muat ulang kartu supaya langsung tampil
     * bila izin baru saja diberikan.
     */
    private val mediaPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { viewModel.loadSuspects() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Shizuku.addRequestPermissionResultListener(permissionListener)
        viewModel.refreshShizuku()
        requestNotificationPermissionIfNeeded()
        setContent {
            val darkTheme by viewModel.darkTheme.collectAsState()
            MotoWatchdogTheme(darkTheme = darkTheme) {
                val colors = LocalMotoColors.current
                val status by viewModel.status.collectAsState()
                val history by viewModel.history.collectAsState()
                val guardEnabled by viewModel.guardEnabled.collectAsState()
                val watchSettings by viewModel.watchSettings.collectAsState()
                val toast by viewModel.toast.collectAsState()
                var tab by remember { mutableStateOf(ScreenTab.BERANDA) }
                var showRestModal by remember { mutableStateOf(false) }

                LaunchedEffect(toast?.id) {
                    val currentToast = toast ?: return@LaunchedEffect
                    delay(3_400)
                    viewModel.clearToast(currentToast.id)
                }

                // Kartu file pemicu + file yang diamankan.
                val lastLoopTime by viewModel.lastLoopTime.collectAsState()
                val suspects by viewModel.suspects.collectAsState()
                val suspectsLoading by viewModel.suspectsLoading.collectAsState()
                val suspectsError by viewModel.suspectsError.collectAsState()
                val suspectsPermissionError by
                    viewModel.suspectsPermissionError.collectAsState()
                val isolatedFiles by viewModel.isolatedFiles.collectAsState()
                val isolating by viewModel.isolating.collectAsState()
                var showIsolated by remember { mutableStateOf(false) }
                LaunchedEffect(tab, lastLoopTime) {
                    if (tab == ScreenTab.BERANDA) {
                        viewModel.loadSuspects()
                    }
                }

                // Task Manager: muat daftar proses tiap kali layarnya dibuka.
                val processes by viewModel.processes.collectAsState()
                val processesLoading by viewModel.processesLoading.collectAsState()
                val processesError by viewModel.processesError.collectAsState()
                val selectedProcess by viewModel.selectedProcess.collectAsState()
                LaunchedEffect(tab) {
                    if (tab == ScreenTab.TASK_MANAGER) {
                        viewModel.loadProcesses()
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(colors.backgroundTop, colors.backgroundBottom)
                            )
                        )
                ) {
                    Scaffold(
                        containerColor = Color.Transparent,
                        bottomBar = {
                            BottomDock(
                                current = tab,
                                onSelect = { tab = it; showIsolated = false }
                            )
                        }
                    ) { padding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(padding)
                        ) {
                            if (showIsolated) {
                                // File yang aku amankan berada di luar 4 tab dock.
                                IsolatedFilesScreen(
                                    files = isolatedFiles,
                                    shizukuActive = status.shizukuRunning &&
                                        status.shizukuGranted,
                                    isolating = isolating,
                                    darkTheme = darkTheme,
                                    onToggleTheme = {
                                        viewModel.setDarkTheme(!darkTheme)
                                    },
                                    onRestore = { viewModel.restoreIsolated(it) },
                                    onBack = { showIsolated = false }
                                )
                            } else when (tab) {
                                ScreenTab.BERANDA -> MainScreen(
                                    status = status,
                                    history = history,
                                    guardEnabled = guardEnabled,
                                    darkTheme = darkTheme,
                                    settings = watchSettings,
                                    onToggleGuard = { viewModel.setGuard(it) },
                                    onToggleTheme = {
                                        viewModel.setDarkTheme(!darkTheme)
                                    },
                                    onActivateShizuku = {
                                        viewModel.requestShizukuPermission()
                                    },
                                    onForceStopNow = {
                                        viewModel.forceStopMediaProvider()
                                    },
                                    onShowHistory = { tab = ScreenTab.RIWAYAT },
                                    onRequestStopGuard = { showRestModal = true },
                                    lastLoopTime = lastLoopTime,
                                    suspects = suspects,
                                    suspectsLoading = suspectsLoading,
                                    suspectsError = suspectsError,
                                    suspectsPermissionError = suspectsPermissionError,
                                    isolatedCount = isolatedFiles.size,
                                    isolating = isolating,
                                    onIsolateSuspect = { viewModel.isolateSuspect(it) },
                                    onDismissSuspect = { viewModel.dismissSuspect(it) },
                                    onShowIsolated = { showIsolated = true },
                                    onRequestMediaPermission = {
                                        requestMediaPermissionIfNeeded()
                                    },
                                    onRetrySuspects = { viewModel.loadSuspects() }
                                )
                                ScreenTab.TASK_MANAGER -> TaskManagerScreen(
                                    processes = processes,
                                    loading = processesLoading,
                                    error = processesError,
                                    selected = selectedProcess,
                                    shizukuRunning = status.shizukuRunning,
                                    shizukuGranted = status.shizukuGranted,
                                    isLooping = status.looping,
                                    darkTheme = darkTheme,
                                    checkIntervalSec = watchSettings.checkIntervalSec,
                                    onToggleTheme = {
                                        viewModel.setDarkTheme(!darkTheme)
                                    },
                                    onActivateShizuku = {
                                        viewModel.requestShizukuPermission()
                                    },
                                    onRefresh = { viewModel.loadProcesses() },
                                    onSelect = { viewModel.selectProcess(it) },
                                    onTerminate = {
                                        viewModel.terminateSelectedProcess()
                                    }
                                )
                                ScreenTab.RIWAYAT -> HistoryScreen(
                                    history = history,
                                    darkTheme = darkTheme,
                                    onToggleTheme = {
                                        viewModel.setDarkTheme(!darkTheme)
                                    }
                                )
                                ScreenTab.PENGATURAN -> SettingsScreen(
                                    darkTheme = darkTheme,
                                    guardEnabled = guardEnabled,
                                    settings = watchSettings,
                                    shizukuRunning = status.shizukuRunning,
                                    shizukuGranted = status.shizukuGranted,
                                    batteryOptimizationIgnored =
                                        viewModel.isIgnoringBatteryOptimizations(),
                                    onToggleTheme = { viewModel.setDarkTheme(it) },
                                    onToggleGuard = { viewModel.setGuard(it) },
                                    onPatternRecognitionChange = {
                                        viewModel.setPatternRecognition(it)
                                    },
                                    onAutoStopChange = { viewModel.setAutoStop(it) },
                                    onCpuThresholdChange = {
                                        viewModel.setCpuThreshold(it)
                                    },
                                    onCheckIntervalChange = {
                                        viewModel.setCheckIntervalSec(it)
                                    },
                                    onStickyNotificationsChange = {
                                        viewModel.setStickyNotifications(it)
                                    },
                                    onOpenShizuku = { viewModel.openShizukuApp() },
                                    onRequestBatteryOptimization = {
                                        viewModel.requestIgnoreBatteryOptimizations()
                                    },
                                    onRequestStopGuard = { showRestModal = true }
                                )
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = toast != null,
                        enter = fadeIn() + slideInVertically { it / 2 },
                        exit = fadeOut() + slideOutVertically { it / 2 },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(start = 16.dp, end = 16.dp, bottom = 96.dp)
                    ) {
                        toast?.let { currentToast ->
                            MotoToast(text = currentToast.text)
                        }
                    }

                    if (showRestModal) {
                        RestGuardModal(
                            onCancel = { showRestModal = false },
                            onConfirm = {
                                showRestModal = false
                                viewModel.stopGuardCompletely()
                                finishAndRemoveTask()
                            }
                        )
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
        requestMediaPermissionIfNeeded()
        // Kalau saklar Penjaga masih aktif, jalankan service saat aplikasi dibuka.
        lifecycleScope.launch {
            if (viewModel.guardEnabled.first()) {
                val intent = android.content.Intent(this@MainActivity, WatchdogService::class.java)
                ContextCompat.startForegroundService(this@MainActivity, intent)
            }
        }
    }

    /**
     * Minta izin baca foto + video (kartu file pemicu) — Android 13+.
     * Sekali saja; kalau ditolak, kartu berkata jujur di layar.
     */
    private fun requestMediaPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_IMAGES)
                != PackageManager.PERMISSION_GRANTED
        ) {
            mediaPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.READ_MEDIA_IMAGES,
                    Manifest.permission.READ_MEDIA_VIDEO
                )
            )
        }
    }
}
