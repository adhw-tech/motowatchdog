package com.adit.motowatchdog.shizuku

import android.content.pm.PackageManager
import rikka.shizuku.Shizuku

/**
 * Akses Shizuku (izin tingkat ADB, tanpa root).
 *
 * V2-2 — BACA + AKSI. Perintah yang dipakai:
 *  - pidof com.google.android.providers.media.module (cari PID)
 *  - cat /proc/<pid>/stat (baca CPU time proses)
 *  - cat /proc/<pid>/task/<tid>/stat (baca CPU time tiap thread — deteksi pola loop)
 *  - am force-stop <package> (hentikan loop / terminate aplikasi — HANYA target
 *    atau paket yang dipilih Adit di Task Manager, tidak pernah proses lain)
 *  - kill <pid> (terminate proses tanpa package, dari Task Manager)
 *  - ps -A -o PID,PCPU,VSZ,NAME (daftar proses untuk Task Manager)
 * TIDAK ada perintah hapus, tidak ada perintah ubah sistem.
 */
object ShizukuManager {

    const val TARGET_PACKAGE = "com.google.android.providers.media.module"

    /** Folder isolasi (V2-3, PRD §4.9): file mencurigakan dipindah ke sini, tidak pernah dihapus. */
    const val ISOLATED_DIR = "/sdcard/Download/.isolated"

    /** Bungkus path dengan kutip satu supaya aman dari spasi / karakter shell. */
    private fun shellQuote(s: String): String = "'" + s.replace("'", "'\\''") + "'"

    /** Satu thread: TID, nama (comm), dan total CPU time dalam tick. */
    data class ThreadCpu(val tid: Int, val name: String, val ticks: Long)

    /** Satu baris daftar proses Task Manager. */
    data class ProcessInfo(
        val pid: Int,
        val name: String,
        val cpu: Float,
        /** Memori virtual (VSZ) dalam KB. */
        val memKb: Long
    )

    /**
     * Proses yang DIKUNCI — tidak boleh di-terminate dari Task Manager.
     * Kalau proses ini ikut mati, HP bisa error / restart sendiri.
     * Nama yang sama persis, atau awalan nama (mis. semua zygote).
     */
    private val PROTECTED_NAMES = setOf(
        "init", "zygote", "zygote64", "system_server", "surfaceflinger",
        "servicemanager", "hwservicemanager", "audioserver", "cameraserver",
        "netd", "vold", "installd", "keystore", "logd", "lmkd", "storaged",
        "tombstoned", "ueventd", "watchdogd", "healthd", "adbd",
        "shizuku_server", "moe.shizuku.privileged.api"
    )

    /** Benar kalau proses ini dilindungi (juga melindungi aplikasi ini sendiri). */
    fun isProtected(name: String): Boolean {
        if (name == "com.adit.motowatchdog") return true
        if (name in PROTECTED_NAMES) return true
        return PROTECTED_NAMES.any { protected ->
            name.startsWith("$protected.") || name.startsWith("$protected:")
        }
    }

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
     * Hentikan satu package dengan force-stop (V2-2, PRD §4.4).
     * Dipakai untuk MediaProvider saat MUTER!, dan untuk aplikasi yang
     * dipilih Adit di Task Manager. Kembalikan true kalau perintah jalan.
     */
    fun forceStop(packageName: String): Boolean {
        return runShell("am force-stop $packageName") != null
    }

    /** Terminate satu proses lewat PID (proses tanpa package, dari Task Manager). */
    fun killProcess(pid: Int): Boolean {
        return runShell("kill $pid") != null
    }

    /**
     * Siapkan folder isolasi (+ file .nomedia supaya galeri tidak ikut
     * menampilkan isinya). Kembalikan true kalau folder siap dipakai.
     */
    fun ensureIsolatedDir(): Boolean {
        val out = runShell(
            "mkdir -p ${shellQuote(ISOLATED_DIR)} && " +
                "touch ${shellQuote("$ISOLATED_DIR/.nomedia")} && echo OK"
        )
        return out?.contains("OK") == true
    }

    /**
     * Pindahkan satu file ke folder isolasi (V2-3, PRD §4.9).
     * BUKAN hapus — file utuh di folder isolasi, bisa dikembalikan.
     * Kalau nama sudah ada di sana, tambah " (1)", " (2)", ...
     * Kembalikan path tujuan kalau berhasil, null kalau gagal.
     */
    fun isolateFile(sourcePath: String, fileName: String): String? {
        if (!ensureIsolatedDir()) return null
        val base = fileName.substringBeforeLast(".", fileName)
        val ext = fileName.substringAfterLast(".", "")
            .let { if (it.isEmpty()) "" else ".$it" }
        var dest = "$ISOLATED_DIR/$fileName"
        var n = 1
        while (n <= 9 &&
            runShell("test -e ${shellQuote(dest)} && echo ADA")?.contains("ADA") == true
        ) {
            dest = "$ISOLATED_DIR/$base ($n)$ext"
            n++
        }
        val out = runShell(
            "mv -- ${shellQuote(sourcePath)} ${shellQuote(dest)} && " +
                "test -f ${shellQuote(dest)} && echo OK"
        )
        return if (out?.contains("OK") == true) dest else null
    }

    /**
     * Kembalikan file dari isolasi ke lokasi asal (V2-3, PRD §4.10).
     * Folder asal dibuat lagi dulu kalau sudah tidak ada.
     */
    fun restoreFile(isolatedPath: String, originalPath: String): Boolean {
        val parent = originalPath.substringBeforeLast("/", "")
        if (parent.isNotEmpty()) {
            runShell("mkdir -p ${shellQuote(parent)}")
        }
        val out = runShell(
            "mv -- ${shellQuote(isolatedPath)} ${shellQuote(originalPath)} && " +
                "test -f ${shellQuote(originalPath)} && echo OK"
        )
        return out?.contains("OK") == true
    }

    /**
     * Daftar semua proses untuk Task Manager (PRD §4.5), urut CPU terbesar.
     * Coba kolom PCPU dulu; kalau perangkat tidak kenal, coba %CPU.
     * Kembalikan null kalau Shizuku mati atau daftar tidak bisa dibaca.
     */
    fun listProcesses(): List<ProcessInfo>? {
        // Coba kolom PCPU dulu; kalau kosong (perangkat tidak kenal), coba %CPU.
        val first = parsePsOutput(runShell("ps -A -o PID,PCPU,VSZ,NAME"))
        if (!first.isNullOrEmpty()) return first
        val second = parsePsOutput(runShell("ps -A -o PID,%CPU,VSZ,NAME"))
        if (!second.isNullOrEmpty()) return second
        return null
    }

    /** Parse keluaran ps: 4 kolom PID, CPU%, VSZ, NAME. Null kalau kosong. */
    private fun parsePsOutput(out: String?): List<ProcessInfo>? {
        if (out.isNullOrBlank()) return null
        val result = ArrayList<ProcessInfo>()
        for (line in out.lines()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("PID")) continue
            // 4 kolom: PID, CPU%, VSZ, NAME (nama bisa mengandung spasi).
            val parts = trimmed.split("\\s+".toRegex(), 4)
            if (parts.size < 4) continue
            val pid = parts[0].toIntOrNull() ?: continue
            val cpu = parts[1].toFloatOrNull() ?: 0f
            val memKb = parts[2].toLongOrNull() ?: 0L
            result.add(ProcessInfo(pid, parts[3], cpu, memKb))
        }
        if (result.isEmpty()) return null
        result.sortByDescending { it.cpu }
        return result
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
