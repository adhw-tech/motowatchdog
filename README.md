# MotoWatchdog

Penjaga MediaProvider untuk Motorola Moto G86 Power — mendeteksi loop
MediaProvider yang bikin baterai boros, lalu menghentikannya otomatis.

Dibuat oleh **adhw**.

## Masalah yang diselesaikan

`com.google.android.providers.media.module` (MediaProvider / "Media Storage")
kadang masuk ke loop diam-diam: satu thread (mis. `Thread-18`) memakan CPU
~100% terus-menerus tanpa log apa pun, sampai baterai habis dalam hitungan
jam. Restart dan hapus data Media Storage tidak memperbaiki secara permanen.
Satu-satunya yang terbukti menghentikan loop yang sedang berjalan adalah
**force-stop** prosesnya — dan itu yang dilakukan aplikasi ini, otomatis.

## Fitur (v2)

- **Deteksi ketat** — loop dikenali dari polanya, bukan sekadar CPU tinggi:
  CPU proses MediaProvider > 80% **dan** satu thread memakai ≥ 70% CPU proses,
  menetap ≥ 1 menit. Tidak ada alarm palsu saat main game atau render video.
- **Force-stop otomatis** — begitu loop terkonfirmasi, MediaProvider
  di-force-stop lewat Shizuku (maks. 3×/jam), lalu dicatat di riwayat.
- **Status jujur** — TENANG / WASPADA / MUTER! / SHIZUKU MATI berdasarkan
  CPU, bukan suhu. Suhu hanya info.
- **Task Manager ala Windows** — daftar proses urut CPU tertinggi; ketuk
  proses untuk menghentikannya (konfirmasi tahan 1,2 detik). Proses sistem
  kritis dikunci dan tidak bisa dihentikan.
- **Riwayat loop** — semua kejadian tercatat lengkap dengan nama dan pangsa
  thread dominannya.
- **Kartu tersangka + isolasi file** — file foto/video baru di sekitar waktu
  loop ditampilkan sebagai tersangka; file bisa **dipindahkan** ke folder
  `.isolated/` (tidak pernah dihapus) dan dikembalikan kapan saja.
- **Tema Gelap + Terang**, font Outfit + Red Hat Mono, ikon batwing Motorola.
- **Tombol "Hentikan Sekarang"** dan **"Matikan Penjaga"** (mematikan service
  sepenuhnya).

## Syarat

- HP Android (diuji di Motorola Moto G86 Power, Android 16).
- Aplikasi **Shizuku** terpasang dan sudah di-Start lewat wireless debugging.
- **Penting:** Shizuku mati setiap HP restart dan harus diaktifkan ulang
  secara manual (buka aplikasi Shizuku → ketuk Start; pairing tersimpan,
  tidak perlu kode baru). Selama Shizuku mati, aplikasi jujur bilang tidak
  bisa membaca CPU, tidak bisa force-stop, dan Task Manager tidak bisa
  menghentikan proses.

## Pasang

1. Unduh APK dari halaman [Releases](../../releases) (file
   `motowatchdog-v2.0-v2-3.apk`).
2. Izinkan install dari browser, lalu buka MotoWatchdog.
3. Izinkan notifikasi dan akses foto/video (untuk kartu tersangka).
4. Ketuk **"Aktifkan Shizuku"** kalau diminta, lalu pastikan saklar
   **"Penjaga Aktif"** menyala.

Tidak ada root, tidak ada internet, tidak ada akun, tidak ada pengumpulan
data — semua proses dan riwayat hanya tersimpan lokal di HP.

## Build sendiri

Build berjalan di GitHub Actions (`.github/workflows/build-apk.yml`):
JDK 17 + Android SDK manual (platform android-34, build-tools 34.0.0) +
Gradle 8.7, lalu `assembleDebug`. Artifact: `motowatchdog-apk` berisi
`app-debug.apk`.

Toolchain: Kotlin 1.9.24 + Compose compiler 1.5.14, AGP 8.5.2,
compileSdk 34, Shizuku API 13.1.0.

## Privasi

Aplikasi ini tidak mengirim data apa pun ke mana pun. Tidak ada pelacakan,
iklan, atau akun.

## Lisensi

MIT — lihat [LICENSE](LICENSE).

## Penafian

Proyek pribadi, tidak berafiliasi dengan Motorola/Lenovo, Google, atau
Rikka (Shizuku). Gunakan dengan risiko sendiri; force-stop MediaProvider
adalah tindakan sistem yang aman (proses akan dimulai lagi oleh sistem),
tetapi penulis tidak bertanggung jawab atas kehilangan data.
