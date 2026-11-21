package com.adit.motowatchdog.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/** Satu baris riwayat: apa yang terjadi, kapan, CPU dan suhu saat itu. */
@Entity(tableName = "events")
data class WatchEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    /** LOOP_TERDETEKSI, LOOP_BERHENTI, SHIZUKU_MATI */
    val type: String,
    val cpu: Float,
    val temp: Float,
    val note: String
)

@Dao
interface EventDao {
    @Insert
    suspend fun insert(event: WatchEvent)

    @Query("SELECT * FROM events ORDER BY timestamp DESC LIMIT :limit")
    fun recent(limit: Int): Flow<List<WatchEvent>>

    @Query("SELECT COUNT(*) FROM events WHERE type = :type AND timestamp > :since")
    suspend fun countSince(type: String, since: Long): Int
}

@Database(entities = [WatchEvent::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun eventDao(): EventDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun get(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "motowatchdog.db"
                ).fallbackToDestructiveMigration().build().also { INSTANCE = it }
            }
        }
    }
}
