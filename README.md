<meta name="google-site-verification" content="kKY3M0srbchrDgVpKIk-HcJEq1AHq6J9v5tY80V4Jao" />
# PictSync

**PictSync** adalah aplikasi Android (Kotlin & Jetpack Compose) untuk kompresi foto satuan maupun *batch folder*, pemberian watermark interaktif secara lokal di perangkat, manajemen metadata EXIF, dan sinkronisasi otomatis ke Google Drive.

> **Versi Saat Ini:** `v1.0.2` (`versionCode = 3`) • **Package ID:** `com.aistudio.fotopress.xkmqpw` • **Android:** 7.0+ (`minSdk 24`, `targetSdk 36`)

---

## Fitur Utama

- **Kompresi Satuan & Batch Folder:** Proses satu foto atau seluruh folder beserta subfolder tanpa mengubah struktur maupun nama file asli (`Preserve Original File Name`).
- **Kontrol Ukuran & Dimensi Fleksibel:**
  - **Target Ukuran (KB):** Pencarian kualitas otomatis agar file akhir berada di bawah batas KB (dengan opsi lewati file yang sudah kecil).
  - **Batas Sisi Terpanjang & Skala %:** Diatur bebas lewat slider maupun input angka tepat, plus **Preset Alur Kerja** siap pakai (Marketplace, Dokumen Instansi/CPNS, Dokumentasi Lapangan, Portofolio HD, Hemat Web).
  - **Format Output:** `JPEG`, `WebP`, dan `PNG`.
- **Watermark Studio & Live Canvas:**
  - **Pratinjau Langsung 0ms:** Geser posisi watermark langsung di kanvas dengan *center snap guides*, pilih rasio kanvas (`Asli`, `1:1`, `4:5`, `9:16`, `16:9`), atau pakai grid 9 titik.
  - **Loop Watermark Full Layar:** Tutup seluruh area foto dari ujung ke ujung untuk teks, tanggal EXIF, maupun logo, dengan pengaturan custom sudut (`-90°`–`+90°`), ukuran pola, jarak horizontal/vertikal, serta pola selang-seling.
  - **Otomatis Terbaca & Template Proyek:** Kontras adaptif + bayangan halus di latar terang/gelap, template proyek, dan tag cerdas (`{Proyek}`, `{Tanggal}`, `{Kamera}`, `{#Urut}`).
- **Privasi & Metadata EXIF:** Whitelist EXIF inti kamera, opsi atur ulang stempel tanggal EXIF, dan penghapusan koordinat GPS otomatis (aktif secara *default*).
- **Sinkronisasi Google Drive & Antrean Latar:** Unggah ke folder Google Drive pilihan memakai scope minimal `drive.file`, didukung antrean latar `WorkManager`, opsi khusus Wi-Fi, dan pembersihan cache sementara otomatis.

---

## Dokumentasi & Rilis

- [Panduan Distribusi Langsung APK (Tanpa Terminal)](./PANDUAN_DISTRIBUSI_LANGSUNG.md)
- [Kebijakan Privasi (Privacy Policy)](./PRIVACY_POLICY.md)
