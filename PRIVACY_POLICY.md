# Kebijakan Privasi — PictSync

**Terakhir diperbarui:** 1 Januari 2027  
**Nama Aplikasi:** PictSync (`com.aistudio.fotopress.xkmqpw`)  
**Kontak Pengembang:** `tgustiyadi@gmail.com`

Kebijakan Privasi ini menjelaskan bagaimana aplikasi **PictSync** menangani foto, metadata, dan akses akun Google Anda.

---

## 1. Pemrosesan Foto Sepenuhnya di Perangkat (*On-Device*)

Seluruh proses kompresi gambar, penyesuaian dimensi, pengubahan format, pembacaan/penulisan metadata EXIF, dan pemasangan watermark pada **PictSync** dijalankan **secara lokal langsung di perangkat Android Anda**.

- Kami **tidak** mengunggah foto Anda ke server milik pengembang.
- Kami **tidak** mengumpulkan, menjual, atau membagikan foto maupun data pribadi Anda kepada pihak ketiga untuk iklan atau analitik.

---

## 2. Akses Berkas, Foto, & Metadata Lokasi (GPS)

- **Pemilih Foto & Folder (Photo Picker / Storage Access Framework):** Aplikasi hanya membaca foto atau folder yang Anda pilih secara eksplisit.
- **Penyimpanan Hasil:** Hasil kompresi hanya disimpan ke album Galeri atau folder penyimpanan yang Anda pilih sendiri.
- **Privasi GPS:** Secara *default*, **PictSync** menghapus koordinat lokasi GPS dari metadata EXIF pada foto hasil kompresi agar lokasi pribadi Anda tidak ikut tersebar saat foto dibagikan.

---

## 3. Penggunaan Akun Google & Google Drive API

Fitur sinkronisasi Google Drive bersifat **opsional** dan hanya berjalan jika Anda memilih untuk menghubungkan akun Google Anda.

- **Scope Akses Minimal (`https://www.googleapis.com/auth/drive.file`):** PictSync hanya meminta izin untuk melihat, membuat, mencari, dan mengelola file/folder di Google Drive yang dibuat atau dipilih melalui aplikasi ini—bukan seluruh isi Google Drive Anda.
- **Data yang Digunakan:** Email akun Google yang Anda pilih, nama/ID folder tujuan, serta sisa kuota penyimpanan Google Drive ditampilkan hanya di dalam aplikasi untuk keperluan unggah dan pencarian file hasil kompresi Anda.
- **Kendali Pengguna:** Anda dapat memutus akun Google Drive kapan saja melalui tab **Pengaturan → Putuskan Akun Google Drive**, atau mencabut akses melalui pengaturan keamanan akun Google Anda.

---

## 4. Penyimpanan Lokal & Cache Sementara

- Pengaturan aplikasi, preset buatan Anda, serta riwayat antrean lokal disimpan di perangkat menggunakan Android **DataStore** dan **Room Database**.
- Berkas sementara hasil pemrosesan dapat dihapus otomatis setelah unggah Drive berhasil (atau dibersihkan manual lewat tab **Pengaturan**).

---

## 5. Perubahan Kebijakan Privasi

Jika terdapat pembaruan fitur yang memengaruhi cara data ditangani, halaman **Kebijakan Privasi** ini akan diperbarui bersamaan dengan rilis versi aplikasi terbaru di repositori ini.

---

## 6. Hubungi Kami

Jika ada pertanyaan terkait privasi atau permintaan bantuan terkait **PictSync**, silakan hubungi pengembang melalui email: **`tgustiyadi@gmail.com`**.
