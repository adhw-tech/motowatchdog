package com.adit.motowatchdog.shizuku

import android.content.pm.PackageManager
import rikka.shizuku.Shizuku

/**
 * Akses Shizuku (izin tingkat ADB, tanpa root).
 *
 * V2-1 — HANYA BACA. Perintah yang dipakai:
 *  - pidof com.google.android.providers.media.module (cari PID)
 *  - cat /proc/<pid>/stat (baca CPU time proses)
 *  - cat /proc/<pid>/task/<tid>/stat (baca CPU time tiap thread — deteksi pola loop)
 * TIDAK ada force-stop di V2-1. Itu V2-2.
 */
object ShizukuManager {

    const val TARGET_PACKAGE = "com.google.android.providers.media.module"

    /** Satu thread: TID, nama (comm), dan total CPU time dalam tick. */
    data class ThreadCpu(val tid: Int, val name: String, val ticks: Long)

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
        return parseStatLine(out.trim())?.third
    }

    /**
     * Baca CPU time SEMUA thread proses dari /proc/<pid>/task/<tid>/stat.
     * Satu baris per thread. Kembalikan null kalau gagal dibaca.
     */
    fun readThreadStats(pid: Int): List<ThreadCpu>? {
        val out = runShell("cat /proc/$pid/task/*/stat") ?: return null
        val result = ArrayList<ThreadCpu>()
        for (line in out.lines()) {
            val parsed = parseStatLine(line.trim()) ?: continue
            val (tid, name, ticks) = parsed
            result.add(ThreadCpu(tid, name, ticks.first + ticks.second))
        }
        return if (result.isEmpty()) null else result
    }

    /**
     * Parse satu baris /proc stat.
     * Format: tid (comm) state ppid ... utime(14) stime(15) ...
     * comm bisa mengandung spasi, jadi potong setelah kurung tutup terakhir.
     * Kembalikan (tid, comm, (utime, stime)).
     */
    private fun parseStatLine(line: String): Triple<Int, String, Pair<Long, Long>>? {
        val tid = line.substringBefore(" ").toIntOrNull() ?: return null
        val comm = line.substringAfter("(", "").substringBeforeLast(")", "")
        if (comm.isEmpty()) return null
        val afterParen = line.substringAfterLast(")").trim()
        val parts = afterParen.split("\\s+".toRegex())
        // parts[0] = state (field 3); utime field 14 -> index 11; stime field 15 -> index 12.
        val utime = parts.getOrNull(11)?.toLongOrNull() ?: return null
        val stime = parts.getOrNull(12)?.toLongOrNull() ?: return null
        return Triple(tid, comm, utime to stime)
    }
}
