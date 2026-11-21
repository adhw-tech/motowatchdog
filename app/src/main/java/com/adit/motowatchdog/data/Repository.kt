package com.adit.motowatchdog.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "motowatchdog")

/** Status terbaru hasil pantauan, dibagikan ke UI lewat StateFlow. */
data class WatchStatus(
    val shizukuRunning: Boolean = false,
    val shizukuGranted: Boolean = false,
    val mediaFound: Boolean = false,
    val cpu: Float? = null,
    val temp: Float? = null,
    val looping: Boolean = false,
    val lastCheck: Long = 0L
)

/** Saklar Penjaga Aktif/Mati, tersimpan di DataStore. */
object SettingsStore {
    private val GUARD_ENABLED = booleanPreferencesKey("guard_enabled")

    fun guardEnabledFlow(context: Context): Flow<Boolean> =
        context.dataStore.data.map { it[GUARD_ENABLED] ?: true }

    suspend fun setGuardEnabled(context: Context, enabled: Boolean) {
        context.dataStore.edit { it[GUARD_ENABLED] = enabled }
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

    suspend fun log(type: String, cpu: Float, temp: Float, note: String) {
        db.eventDao().insert(
            WatchEvent(
                timestamp = System.currentTimeMillis(),
                type = type,
                cpu = cpu,
                temp = temp,
                note = note
            )
        )
    }

    suspend fun countSince(type: String, since: Long): Int =
        db.eventDao().countSince(type, since)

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
