package com.adit.motowatchdog.shizuku

import android.content.pm.PackageManager
import rikka.shizuku.Shizuku

/**
 * Akses Shizuku (izin tingkat ADB, tanpa root).
 *
 * TAHAP A — HANYA BACA. Perintah yang dipakai:
 *  - pidof com.google.android.providers.media.module (cari PID)
 *  - cat /proc/<pid>/stat (baca CPU time)
 * TIDAK ada force-stop di Tahap A. Itu Tahap B.
 */
object ShizukuManager {

    const val TARGET_PACKAGE = "com.google.android.providers.media.module"

    fun isRunning(): Boolean {
        return try {
            Shizuku.pingBinder()
        } catch (e: Exception) {
            false
        }
    }

    fun hasPermission(): Boolean {
        return try {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (e: Exception) {
            false
        }
    }

    fun requestPermission(requestCode: Int) {
        try {
            Shizuku.requestPermission(requestCode)
        } catch (e: Exception) {
            // Shizuku belum jalan — pemanggil menampilkan kartu SHIZUKU MATI.
        }
    }

    /** Jalankan satu perintah shell lewat Shizuku, kembalikan stdout (atau null kalau gagal). */
    fun runShell(command: String): String? {
        if (!isRunning() || !hasPermission()) return null
        return try {
            val process = Shizuku.newProcess(arrayOf("sh", "-c", command), null, null)
                ?: return null
            val output = process.inputStream.bufferedReader().use { it.readText() }
            process.waitFor()
            output
        } catch (e: Exception) {
            null
        }
    }

    /** PID proses MediaProvider, atau null kalau tidak ditemukan / Shizuku mati. */
    fun findMediaProviderPid(): Int? {
        val out = runShell("pidof $TARGET_PACKAGE") ?: return null
        return out.trim().split("\\s+".toRegex()).firstOrNull()?.toIntOrNull()
    }

    /**
     * Baca CPU time proses dari /proc/<pid>/stat.
     * Kembalikan (utime, stime) dalam satuan tick (100 tick = 1 detik CPU).
     */
    fun readProcStat(pid: Int): Pair<Long, Long>? {
        val out = runShell("cat /proc/$pid/stat") ?: return null
        // Format: pid (comm) state ppid ... utime(14) stime(15) ...
        // comm bisa mengandung spasi, jadi potong setelah kurung tutup terakhir.
        val afterParen = out.substringAfterLast(")").trim()
        val parts = afterParen.split("\\s+".toRegex())
        // parts[0] = state (field 3); utime field 14 -> index 11; stime field 15 -> index 12.
        val utime = parts.getOrNull(11)?.toLongOrNull() ?: return null
        val stime = parts.getOrNull(12)?.toLongOrNull() ?: return null
        return utime to stime
    }
}
