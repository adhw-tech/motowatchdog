# MotoWatchdog — Tahap A

Penjaga MediaProvider untuk Motorola Moto G86 Power.

**Tahap A: pantau + notifikasi saja.** Aplikasi mengecek CPU proses
`com.google.android.providers.media.module` dan suhu baterai setiap 30 detik
lewat Shizuku (hanya baca: `pidof` + `/proc/<pid>/stat`). Kalau CPU di atas 80%
selama lebih dari 1 menit DAN suhu baterai di atas 38°C, aplikasi mengirim
notifikasi "MediaProvider lagi muter" dan mencatatnya di riwayat lokal (Room).
**Tahap A TIDAK force-stop** — itu Tahap B.

Tidak ada root, tidak ada internet, tidak ada akun, tidak ada penghapusan file.

## Build
GitHub Actions (`.github/workflows/build-apk.yml`): JDK 17 + Android SDK
manual (platform android-34, build-tools 34.0.0) + Gradle 8.7, lalu
`assembleDebug`. Artifact: `motowatchdog-apk` berisi `app-debug.apk`.

Toolchain terbukti (Jernih, EditorKu, Dokumentasi): Kotlin 1.9.24 +
Compose compiler 1.5.14, AGP 8.5.2, compileSdk 34.

## Pasang di HP
1. Pastikan Shizuku sudah terpasang dan statusnya "Shizuku is running".
2. Unduh `app-debug.apk` dari artifact Actions, izinkan install dari browser.
3. Buka MotoWatchdog, izinkan notifikasi, ketuk "Aktifkan Shizuku" kalau
   diminta, lalu pastikan saklar "Penjaga Aktif" menyala.
