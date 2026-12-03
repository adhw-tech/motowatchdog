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

/**
 * Satu file yang dipindah ke folder isolasi (V2-3, PRD §4.10).
 * File tidak pernah dihapus — lokasi asal disimpan supaya bisa dikembalikan.
 */
@Entity(tableName = "isolated_files")
data class IsolatedFile(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileName: String,
    val originalPath: String,
    val isolatedPath: String,
    val size: Long,
    val isolatedAt: Long
)

@Dao
interface IsolatedFileDao {
    @Insert
    suspend fun insert(file: IsolatedFile)

    @Query("SELECT * FROM isolated_files ORDER BY isolatedAt DESC")
    fun all(): Flow<List<IsolatedFile>>

    @Query("DELETE FROM isolated_files WHERE id = :id")
    suspend fun deleteById(id: Long)
}

/** Migrasi aman v1 -> v2: tambah kolom thread (nullable, data lama tetap utuh). */
val MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE events ADD COLUMN threadName TEXT")
        db.execSQL("ALTER TABLE events ADD COLUMN threadShare REAL")
    }
}

/** Migrasi aman v2 -> v3 (V2-3): tambah tabel file yang diisolasi. */
val MIGRATION_2_3: Migration = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `isolated_files` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`fileName` TEXT NOT NULL, " +
                "`originalPath` TEXT NOT NULL, " +
                "`isolatedPath` TEXT NOT NULL, " +
                "`size` INTEGER NOT NULL, " +
                "`isolatedAt` INTEGER NOT NULL)"
        )
    }
}

@Database(entities = [WatchEvent::class, IsolatedFile::class], version = 3, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun eventDao(): EventDao
    abstract fun isolatedFileDao(): IsolatedFileDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun get(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "motowatchdog.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .fallbackToDestructiveMigration().build().also { INSTANCE = it }
            }
        }
    }
}
