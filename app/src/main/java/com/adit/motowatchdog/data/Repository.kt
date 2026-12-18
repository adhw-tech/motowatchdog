package com.adit.motowatchdog.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "motowatchdog")

/** Status terbaru hasil pantauan, dibagikan ke UI lewat StateFlow. */
enum class WatchState {
    /** CPU normal. */
    TENANG,
    /** CPU > 80% tapi belum ada aturan loop yang terpenuhi. */
    WASPADA,
    /** Salah satu dari tiga aturan loop terpenuhi (V2-5). */
    MUTER
}

data class WatchStatus(
    val shizukuRunning: Boolean = false,
    val shizukuGranted: Boolean = false,
    val mediaFound: Boolean = false,
    val cpu: Float? = null,
    val temp: Float? = null,
    val looping: Boolean = false,
    val lastCheck: Long = 0L,
    /** Status jujur v2 — suhu TIDAK ikut menentukan. */
    val state: WatchState = WatchState.TENANG,
    /** Thread dengan CPU terbesar saat cek terakhir, mis. "Thread-18". */
    val dominantThread: String? = null,
    /** Pangsa thread dominan dari CPU proses (%), mis. 88. */
    val dominantShare: Float? = null,
    /** Aturan yang memicu status MUTER saat ini, bila ada. */
    val detectionRule: String? = null,
    /**
     * Hasil usaha menghentikan loop saat ini: STOPPED, LIMIT, FAILED,
     * atau DISABLED. Null bila tidak sedang MUTER.
     */
    val autoStopOutcome: String? = null
)

/**
 * Pengaturan penjaga yang bisa diubah dari layar Pengaturan (V2-6).
 * Nilai bawaan mengikuti mockup: ambang aturan A 90%, cek tiap 15 detik.
 * Jaring pengaman aturan C tetap memakai CPU di atas 80% selama 5 menit.
 */
data class WatchSettings(
    val patternRecognition: Boolean = true,
    val autoStop: Boolean = true,
    val cpuThreshold: Int = 90,
    val checkIntervalSec: Int = 15,
    val stickyNotifications: Boolean = true
)

/** Saklar Penjaga Aktif/Mati + pilihan tema, tersimpan di DataStore. */
object SettingsStore {
    private val GUARD_ENABLED = booleanPreferencesKey("guard_enabled")
    private val DARK_THEME = booleanPreferencesKey("dark_theme")
    private val PATTERN_RECOGNITION = booleanPreferencesKey("pattern_recognition")
    private val AUTO_STOP = booleanPreferencesKey("auto_stop")
    private val CPU_THRESHOLD = intPreferencesKey("cpu_threshold")
    private val CHECK_INTERVAL_SEC = intPreferencesKey("check_interval_sec")
    private val STICKY_NOTIFICATIONS = booleanPreferencesKey("sticky_notifications")
    /** Waktu loop terakhir terdeteksi (V2-3) — kartu tersangka mencari file di sekitar jam ini. */
    private val LAST_LOOP_TIME = longPreferencesKey("last_loop_time")

    fun guardEnabledFlow(context: Context): Flow<Boolean> =
        context.dataStore.data.map { it[GUARD_ENABLED] ?: true }

    suspend fun setGuardEnabled(context: Context, enabled: Boolean) {
        context.dataStore.edit { it[GUARD_ENABLED] = enabled }
    }

    /** Tema gelap bawaan (true); false = terang. Keputusan Adit 3 Des 2026. */
    fun darkThemeFlow(context: Context): Flow<Boolean> =
        context.dataStore.data.map { it[DARK_THEME] ?: true }

    suspend fun setDarkTheme(context: Context, dark: Boolean) {
        context.dataStore.edit { it[DARK_THEME] = dark }
    }

    /** Semua pengaturan penjaga V2-6 dalam satu aliran. */
    fun watchSettingsFlow(context: Context): Flow<WatchSettings> =
        context.dataStore.data.map { prefs ->
            WatchSettings(
                patternRecognition = prefs[PATTERN_RECOGNITION] ?: true,
                autoStop = prefs[AUTO_STOP] ?: true,
                cpuThreshold = (prefs[CPU_THRESHOLD] ?: 90).coerceIn(80, 100),
                checkIntervalSec = when (prefs[CHECK_INTERVAL_SEC] ?: 15) {
                    30 -> 30
                    60 -> 60
                    else -> 15
                },
                stickyNotifications = prefs[STICKY_NOTIFICATIONS] ?: true
            )
        }

    suspend fun setPatternRecognition(context: Context, enabled: Boolean) {
        context.dataStore.edit { it[PATTERN_RECOGNITION] = enabled }
    }

    suspend fun setAutoStop(context: Context, enabled: Boolean) {
        context.dataStore.edit { it[AUTO_STOP] = enabled }
    }

    suspend fun setCpuThreshold(context: Context, threshold: Int) {
        context.dataStore.edit { it[CPU_THRESHOLD] = threshold.coerceIn(80, 100) }
    }

    suspend fun setCheckIntervalSec(context: Context, seconds: Int) {
        val safeSeconds = when (seconds) {
            30 -> 30
            60 -> 60
            else -> 15
        }
        context.dataStore.edit { it[CHECK_INTERVAL_SEC] = safeSeconds }
    }

    suspend fun setStickyNotifications(context: Context, enabled: Boolean) {
        context.dataStore.edit { it[STICKY_NOTIFICATIONS] = enabled }
    }

    /** Waktu loop terakhir (null kalau belum pernah ada loop sejak V2-3). */
    fun lastLoopTimeFlow(context: Context): Flow<Long?> =
        context.dataStore.data.map { it[LAST_LOOP_TIME] }

    suspend fun setLastLoopTime(context: Context, time: Long) {
        context.dataStore.edit { it[LAST_LOOP_TIME] = time }
    }
}

/** Satu tempat untuk status pantauan + riwayat Room. */
class WatchRepository private constructor(context: Context) {
    private val db = AppDatabase.get(context)

    private val _status = MutableStateFlow(WatchStatus())
    val status: StateFlow<WatchStatus> = _status.asStateFlow()

    fun updateStatus(update: (WatchStatus) -> WatchStatus) {
        _status.value = update(_status.value)
    }

    fun recentEvents(limit: Int = 10): Flow<List<WatchEvent>> = db.eventDao().recent(limit)

    suspend fun log(
        type: String,
        cpu: Float,
        temp: Float,
        note: String,
        threadName: String? = null,
        threadShare: Float? = null
    ) {
        db.eventDao().insert(
            WatchEvent(
                timestamp = System.currentTimeMillis(),
                type = type,
                cpu = cpu,
                temp = temp,
                note = note,
                threadName = threadName,
                threadShare = threadShare
            )
        )
    }

    suspend fun countSince(type: String, since: Long): Int =
        db.eventDao().countSince(type, since)

    /** Daftar file yang sedang diisolasi, terbaru dulu (V2-3, PRD §4.10). */
    fun isolatedFiles(): Flow<List<IsolatedFile>> = db.isolatedFileDao().all()

    suspend fun addIsolatedFile(file: IsolatedFile) {
        db.isolatedFileDao().insert(file)
    }

    suspend fun removeIsolatedFile(id: Long) {
        db.isolatedFileDao().deleteById(id)
    }

    companion object {
        @Volatile
        private var INSTANCE: WatchRepository? = null

        fun get(context: Context): WatchRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: WatchRepository(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
