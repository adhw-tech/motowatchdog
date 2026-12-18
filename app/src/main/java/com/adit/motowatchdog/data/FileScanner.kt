package com.adit.motowatchdog.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/** Satu file media: nama, folder, ukuran, jam dibuat, path, dan URI MediaStore. */
data class MediaFile(
    val name: String,
    val folder: String,
    val size: Long,
    val addedAt: Long,
    val path: String,
    /** URI konten untuk thumbnail nyata; kosong bila tidak terbaca. */
    val contentUri: String = "",
    /** Benar bila baris ini berasal dari koleksi video MediaStore. */
    val isVideo: Boolean = false
)

/**
 * Pembaca file media baru (PRD §4.9 — kartu "File yang mungkin jadi pemicu").
 *
 * Mencari foto/video di MediaStore yang masuk di sekitar waktu loop
 * terdeteksi (6 jam sebelum sampai 1 jam sesudah). File pemicu loop
 * biasanya masuk tidak lama sebelum MediaProvider mulai muter.
 *
 * Izin dicek per jenis media (V2-5): foto hanya dibaca bila
 * READ_MEDIA_IMAGES diberikan, video hanya bila READ_MEDIA_VIDEO
 * diberikan. SecurityException hanya dilempar bila keduanya tidak ada,
 * supaya UI bisa membedakan error izin dari error lain.
 */
object FileScanner {

    suspend fun querySuspects(context: Context, loopTimeMs: Long): List<MediaFile> =
        withContext(Dispatchers.IO) {
            // Izin per jenis media: baca yang diizinkan saja.
            // Di bawah Android 13 tidak ada izin media terpisah.
            val canImages = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context, Manifest.permission.READ_MEDIA_IMAGES
                ) == PackageManager.PERMISSION_GRANTED
            val canVideo = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context, Manifest.permission.READ_MEDIA_VIDEO
                ) == PackageManager.PERMISSION_GRANTED
            if (!canImages && !canVideo) {
                throw SecurityException("Izin akses media belum diberikan")
            }
            val startSec = (loopTimeMs - 6 * 3_600_000L) / 1000
            val endSec = (loopTimeMs + 3_600_000L) / 1000
            val found = ArrayList<MediaFile>()
            val collections = ArrayList<Pair<android.net.Uri, Boolean>>()
            if (canImages) {
                collections.add(MediaStore.Images.Media.EXTERNAL_CONTENT_URI to false)
            }
            if (canVideo) {
                collections.add(MediaStore.Video.Media.EXTERNAL_CONTENT_URI to true)
            }
            val projection = arrayOf(
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.RELATIVE_PATH,
                MediaStore.MediaColumns.SIZE,
                MediaStore.MediaColumns.DATE_ADDED,
                MediaStore.MediaColumns.DATA
            )
            val selection =
                "${MediaStore.MediaColumns.DATE_ADDED} >= ? AND " +
                    "${MediaStore.MediaColumns.DATE_ADDED} <= ?"
            val args = arrayOf(startSec.toString(), endSec.toString())
            for ((uri, isVideo) in collections) {
                // JANGAN taruh LIMIT di sortOrder: MediaStore Android 16
                // menolaknya dengan exception (bug kartu tersangka V2-3).
                // Urut terbaru dulu; batas 5 diambil di kode di bawah.
                context.contentResolver.query(
                    uri, projection, selection, args,
                    "${MediaStore.MediaColumns.DATE_ADDED} DESC"
                )?.use { cursor ->
                    val idIdx =
                        cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                    val nameIdx =
                        cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                    val relIdx =
                        cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.RELATIVE_PATH)
                    val sizeIdx =
                        cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                    val addedIdx =
                        cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
                    val dataIdx =
                        cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATA)
                    // Sudah urut terbaru dulu: cukup 5 teratas per jenis media.
                    var collected = 0
                    while (collected < 5 && cursor.moveToNext()) {
                        val name = cursor.getString(nameIdx) ?: continue
                        val rel = cursor.getString(relIdx) ?: ""
                        val data = cursor.getString(dataIdx)
                        // Jalur dari folder relatif (paling bisa diandalkan);
                        // kalau kosong, pakai kolom DATA sebagai cadangan.
                        val path = if (rel.isNotEmpty()) "/sdcard/$rel$name" else data ?: ""
                        if (path.isEmpty()) continue
                        found.add(
                            MediaFile(
                                name = name,
                                folder = if (rel.isNotEmpty()) {
                                    rel.trimEnd('/')
                                } else {
                                    "Luar folder media"
                                },
                                size = cursor.getLong(sizeIdx),
                                addedAt = cursor.getLong(addedIdx) * 1000,
                                path = path,
                                contentUri = ContentUris.withAppendedId(
                                    uri,
                                    cursor.getLong(idIdx)
                                ).toString(),
                                isVideo = isVideo
                            )
                        )
                        collected++
                    }
                }
            }
            found.sortedByDescending { it.addedAt }.take(5)
        }

    /** "3,9 MB" / "512 KB" / "900 B" (angka Indonesia). */
    fun formatSize(bytes: Long): String {
        return when {
            bytes >= 1_000_000 ->
                "%.1f MB".format(Locale("id"), bytes / 1_000_000f)
            bytes >= 1_000 -> "%d KB".format(bytes / 1_000)
            else -> "$bytes B"
        }
    }
}
