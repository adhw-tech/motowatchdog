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
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/** Satu baris riwayat: apa yang terjadi, kapan, CPU dan suhu saat itu. */
@Entity(tableName = "events")
data class WatchEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    /** LOOP_TERDETEKSI, WASPADA, LOOP_BERHENTI, SHIZUKU_MATI */
    val type: String,
    val cpu: Float,
    val temp: Float,
    val note: String,
    /** v2: thread dominan saat kejadian, mis. "Thread-18" (null untuk kejadian lama). */
    val threadName: String? = null,
    /** v2: pangsa thread dominan dari CPU proses, % (null untuk kejadian lama). */
    val threadShare: Float? = null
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

/** Migrasi aman v1 -> v2: tambah kolom thread (nullable, data lama tetap utuh). */
val MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE events ADD COLUMN threadName TEXT")
        db.execSQL("ALTER TABLE events ADD COLUMN threadShare REAL")
    }
}

@Database(entities = [WatchEvent::class], version = 2, exportSchema = false)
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
                ).addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration().build().also { INSTANCE = it }
            }
        }
    }
}
