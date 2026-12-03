package com.adit.motowatchdog.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/** Satu file media: nama, folder, ukuran, jam dibuat, path lengkap. */
data class MediaFile(
    val name: String,
    val folder: String,
    val size: Long,
    val addedAt: Long,
    val path: String
)

/**
 * Pembaca file media baru (V2-3, PRD §4.9 — kartu "Tersangka Terakhir").
 *
 * Mencari foto/video di MediaStore yang masuk di sekitar waktu loop
 * terdeteksi (6 jam sebelum sampai 1 jam sesudah). File pemicu loop
 * biasanya masuk tidak lama sebelum MediaProvider mulai muter.
 * Butuh izin READ_MEDIA_IMAGES / READ_MEDIA_VIDEO (Android 13+);
 * tanpa izin, lempar SecurityException supaya UI berkata jujur.
 */
object FileScanner {

    suspend fun querySuspects(context: Context, loopTimeMs: Long): List<MediaFile> =
        withContext(Dispatchers.IO) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context, Manifest.permission.READ_MEDIA_IMAGES
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                throw SecurityException("Izin akses media belum diberikan")
            }
            val startSec = (loopTimeMs - 6 * 3_600_000L) / 1000
            val endSec = (loopTimeMs + 3_600_000L) / 1000
            val found = ArrayList<MediaFile>()
            val uris = listOf(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            )
            val projection = arrayOf(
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
            for (uri in uris) {
                context.contentResolver.query(
                    uri, projection, selection, args,
                    "${MediaStore.MediaColumns.DATE_ADDED} DESC LIMIT 5"
                )?.use { cursor ->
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
                    while (cursor.moveToNext()) {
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
                                path = path
                            )
                        )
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
