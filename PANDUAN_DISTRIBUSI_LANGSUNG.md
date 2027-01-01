# Panduan Distribusi Langsung APK PictSync (Tanpa Terminal)

Panduan ini berisi langkah lengkap untuk membagikan **PictSync** sebagai file APK langsung (di luar Google Play Store), seluruhnya lewat tampilan web **AI Studio**, **GitHub**, **Google Cloud Console**, dan **HP Android** — tanpa menggunakan terminal sama sekali.

> **Info Proyek Saat Ini**
> - **Nama Aplikasi:** `PictSync`
> - **Package Name (`applicationId`):** `com.aistudio.fotopress.xkmqpw`
> - **Versi Saat Ini:** `versionName = "1.1.0"` (`versionCode = 2`)
> - **Target / Min Android:** Android 7.0 (`minSdk 24`) sampai Android 16 (`targetSdk 36`)

---

## Ringkasan Alur Besar

1. Kunci identitas aplikasi & versi rilis.
2. Siapkan kunci penandatanganan (*release keystore*) lewat tab **Actions** GitHub.
3. Simpan kredensial keystore di **GitHub Secrets**.
4. Daftarkan **SHA-1** & atur **OAuth Google Drive** di Google Cloud Console.
5. Jalankan build APK lewat tab **Actions** GitHub.
6. Uji coba mandiri di HP Android.
7. Terbitkan APK lewat **GitHub Releases** & bagikan link ke pengguna.

---

## Tahap 1 — Pastikan Identitas & Versi Aplikasi

Lakukan lewat editor file di **AI Studio** atau langsung di **GitHub Web** (klik file → ikon pensil ✎ → *Commit changes*).

- [ ] **Nama aplikasi** sudah sesuai di `app/src/main/res/values/strings.xml` (`app_name` = `PictSync`).
- [ ] **Package name** di `app/build.gradle.kts` (`applicationId`) sudah final. Jangan ganti lagi setelah dibagikan ke pengguna, karena jika diganti Android akan menganggapnya sebagai aplikasi berbeda.
- [ ] **Nomor versi** di `app/build.gradle.kts` sudah diperbarui untuk setiap rilis baru:
  - `versionCode`: naikkan **+1** setiap kali merilis APK baru (misal `1` → `2` → `3`).
  - `versionName`: ubah agar mudah dibaca pengguna (misal `"1.0"` → `"1.0.1"` → `"1.1.0"`).
- [ ] Pastikan pengaturan repositori GitHub kamu berstatus **Private** selama kamu masih memakai workflow pembuat keystore otomatis (lihat catatan keamanan di Tahap 2).

---

## Tahap 2 — Siapkan Release Keystore (Wajib Agar Update Tidak Menghapus Data)

Jika APK ditandatangani dengan *release keystore* yang sama setiap kali update, pengguna bisa langsung menimpa APK lama tanpa harus *uninstall* dulu.

Repositori ini sudah punya workflow khusus bernama **`Generate Keystore`** (`.github/workflows/generate-keystore.yml`).

> **Catatan Keamanan Penting**
> - Karena workflow ini menampilkan hasil `KEYSTORE_BASE64` di log GitHub Actions dan saat ini masih memakai password bawaan di dalam file workflow, **pastikan repositori GitHub tetap Private**.
> - Sebelum repositori diubah menjadi **Public**, ganti password di file workflow terlebih dahulu atau buat keystore baru lalu hapus hasil log lama (dan jangan pernah menaruh file `.jks` atau password asli di repositori publik).

Langkah-langkahnya:

- [ ] Buka repositori ini di **GitHub Web** → klik tab **Actions**.
- [ ] Di panel kiri, pilih workflow **`Generate Keystore`**.
- [ ] Klik tombol **Run workflow** (di sisi kanan) → klik **Run workflow** hijau untuk memulai.
- [ ] Tunggu hingga proses selesai dan muncul tanda centang hijau (✓).
- [ ] Klik hasil run tersebut untuk membukanya.
- [ ] Di bagian bawah halaman (**Artifacts**), unduh **`backup-release-keystore`**, lalu simpan file `release.jks` tersebut di tempat aman (misal Google Drive pribadi / penyimpanan cadangan) dan **jangan sampai hilang**.
- [ ] Klik job **`make-keystore`** → buka langkah **`Tampilkan SHA-1 & Base64`**.
- [ ] Salin dan simpan sementara dua nilai penting ini di catatan pribadi:
  - **`SHA-1`** (contoh format: `AA:BB:CC:...`) — dipakai di Google Cloud Console (Tahap 4).
  - **`KEYSTORE_BASE64`** (teks panjang satu baris) — dipakai di GitHub Secrets (Tahap 3).

> **Sudah pernah punya keystore sebelumnya?** Lewati Tahap 2 dan gunakan terus keystore yang lama agar semua APK baru tetap kompatibel untuk update di HP pengguna.

---

## Tahap 3 — Simpan Kunci di GitHub Secrets

- [ ] Di repositori GitHub, buka tab **Settings**.
- [ ] Di menu kiri, pilih **Secrets and variables** → **Actions**.
- [ ] Klik **New repository secret** dan buat **3 secret** dengan nama persis seperti di bawah ini:
  1. **`KEYSTORE_BASE64`** → tempel teks panjang Base64 dari Tahap 2.
  2. **`STORE_PASSWORD`** → isi password keystore yang sama dengan di workflow `Generate Keystore`.
  3. **`KEY_PASSWORD`** → isi password key yang sama dengan di workflow `Generate Keystore`.
- [ ] Pastikan tidak ada spasi berlebih atau baris kosong saat menempel nilai *secret*.
- [ ] Setelah disimpan, kamu bisa menghapus riwayat run workflow `Generate Keystore` (klik titik tiga `...` → *Delete workflow run*) agar teks Base64 tidak lagi tersimpan di log Actions.

---

## Tahap 4 — Konfigurasi Google Drive & Login di Google Cloud Console (Web)

Karena **PictSync** menggunakan **Google Sign-In / Google Drive**, tahap ini **paling krusial**. Jika dilewati, fitur login/upload Drive tidak akan berfungsi di HP pengguna setelah APK diinstal.

- [ ] Buka [Google Cloud Console](https://console.cloud.google.com/) dan pilih proyek Google Cloud milik aplikasi PictSync.

### A. Pastikan Google Drive API Aktif
- [ ] Buka menu **APIs & Services** → **Library**.
- [ ] Cari **Google Drive API** → pastikan statusnya **Enabled**.

### B. Daftarkan OAuth Client Android (SHA-1)
- [ ] Buka **APIs & Services** → **Credentials**.
- [ ] Klik **Create Credentials** → **OAuth client ID** (atau edit OAuth client Android yang sudah ada).
- [ ] Pilih **Application type:** `Android`.
- [ ] Isi **Package name** persis sama dengan di proyek: `com.aistudio.fotopress.xkmqpw`.
- [ ] Isi **SHA-1 certificate fingerprint** dengan nilai **SHA-1** dari Tahap 2.
- [ ] Klik **Save** / **Create**.

### C. Atur Layar Persetujuan OAuth (*OAuth Consent Screen*)
- [ ] Buka **Google Auth Platform** / **OAuth consent screen**.
- [ ] Lengkapi informasi dasar: **App name** (`PictSync`), **User support email**, dan **Developer contact email**.
- [ ] Pastikan **Scopes** untuk akses Google Drive yang dibutuhkan aplikasi sudah terdaftar.
- [ ] Pilih mode rilis sesuai kebutuhan distribusi langsungmu:
  - **Opsi 1 — Tes Terbatas (*Testing*):** Tetap di status `Testing`, lalu tambahkan alamat email Gmail teman/penguji di daftar **Test users** (maksimal 100 email). Paling cepat tanpa perlu verifikasi Google.
  - **Opsi 2 — Distribusi Umum (*In Production*):** Klik **Publish App** agar siapa pun bisa mencoba login tanpa harus kamu daftarkan emailnya satu per satu (pengguna mungkin melihat layar peringatan *"Google hasn't verified this app"* dan tetap bisa lanjut via *Advanced → Go to PictSync* sampai proses verifikasi Google dilakukan).

---

## Tahap 5 — Bangun File Release APK Lewat GitHub Actions

Repositori ini sudah punya workflow **`Android CI/CD Build Release APK`** (`.github/workflows/android_build.yml`).

- [ ] Buka repositori GitHub → tab **Actions**.
- [ ] Pilih workflow **`Android CI/CD Build Release APK`**.
- [ ] (Otomatis berjalan setiap kali ada *push* ke branch `main`/`master`, atau bisa dijalankan manual lewat tombol **Run workflow**.)
- [ ] Tunggu hingga muncul tanda centang hijau (✓).
- [ ] Klik hasil run terbaru → gulir ke bagian **Artifacts**.
- [ ] Klik **`FotoPress-Release-APK`** untuk mengunduh file zip-nya.
- [ ] Ekstrak file zip tersebut di HP atau komputer untuk mendapatkan **`app-release.apk`**.
- [ ] *(Opsional)* Ubah nama file agar lebih rapi sebelum dibagikan, misalnya: **`PictSync-v1.0.0.apk`**.

> **Tips Alternatif Cepat (Tes Sementara):** Jika hanya ingin mencoba tampilan cepat tanpa GitHub Actions, kamu juga bisa memakai menu ekspor/build APK dari panel pengaturan **AI Studio**. Namun untuk distribusi ke pengguna dan fitur Google Drive dengan tanda tangan resmi yang konsisten, tetap gunakan **`FotoPress-Release-APK`** dari GitHub Actions di atas.

---

## Tahap 6 — Checklist Uji Coba Mandiri di HP Android

Pasang **`PictSync-v1.0.0.apk`** di minimal 1–2 HP Android (lebih bagus jika salah satunya layar kecil atau bukan HP pengembang) lalu cek semua poin ini:

- [ ] APK berhasil terinstal dan ikon aplikasi **PictSync** tampil normal.
- [ ] Izin **Notifikasi** muncul dengan wajar saat dibutuhkan proses *background* / upload.
- [ ] **Mode Satuan:** Pilih 1 foto → atur target KB/dimensi → tahan foto untuk membandingkan *Asli* vs *Hasil* → simpan berhasil.
- [ ] **Mode Batch Folder:** Pilih folder berisi banyak foto → tombol `Folder`, `Foto`, dan `Subfolder` rapi (tidak terpotong/menumpuk) → ukuran total tampil dalam **GB/MB** dengan jelas.
- [ ] **Watermark:**
  - Aktifkan Watermark → pratinjau langsung muncul dan mudah digeser.
  - Uji pilihan **Rasio** (`ORIGINAL`, `1:1`, `4:5`, `9:16`, `16:9`) dan tombol **Reset**.
  - Uji **Otomatis Terbaca**, **Loop Watermark** (aktif/nonaktif, kerapatan & sudut), **preset gaya**, serta **template proyek & token** (`{Proyek}`, `{Tanggal}`, `{Kamera}`, `{#Urut}`).
- [ ] **Google Drive Sync:** Login akun Google berhasil tanpa error *"Developer Error"* (error 10 menandakan SHA-1 atau `applicationId` belum cocok), dan upload hasil kompresi masuk ke folder Drive.
- [ ] **Layar Kecil & Pengaturan Hemat Baterai:** Tidak ada tombol yang kepotong, proses batch tetap berjalan stabil saat layar mati atau pindah aplikasi.

---

## Tahap 7 — Terbitkan & Bagikan Lewat GitHub Releases (Web)

Daripada mengirim file APK lewat chat yang sering terkompresi/hilang, **GitHub Releases** adalah cara paling rapi untuk distribusi langsung (bisa juga lewat Google Drive jika repositori GitHub masih Private).

- [ ] Buka repositori GitHub → klik menu **Releases** di sisi kanan (atau **Create a new release**).
- [ ] *(Catatan: jika repositori berstatus **Private**, hanya akun yang kamu undang sebagai *Collaborator* yang bisa membuka link Release. Jika ingin link bisa diunduh siapa saja tanpa undangan, unggah APK ke Google Drive dan atur akses link ke **"Siapa saja yang memiliki link"**, atau buat repositori terpisah yang **Public** khusus untuk halaman Release & file APK tanpa kode sensitif.)*
- [ ] Klik **Draft a new release**.
- [ ] Di **Choose a tag**, ketik versi rilis (contoh: `v1.0.0`) lalu klik **Create new tag**.
- [ ] Isi **Release title** (contoh: `PictSync v1.0.0 — Rilis Perdana`).
- [ ] Tulis catatan rilis singkat: fitur baru, perbaikan bug, dan catatan penting untuk pengguna.
- [ ] Seret dan lepas (*drag & drop*) file **`PictSync-v1.0.0.apk`** ke kotak **Attach binaries by dropping them here**.
- [ ] Klik **Publish release**.
- [ ] Salin tautan halaman Release tersebut dan bagikan ke pengguna.

---

## Tahap 8 — Panduan Singkat untuk Pengguna Akhir

Kamu bisa menyalin pesan singkat ini saat membagikan tautan APK ke pengguna:

> **Cara Pasang PictSync (Android 7.0+)**
> 1. Unduh file **`PictSync-v1.0.0.apk`** dari tautan rilis.
> 2. Ketuk file APK yang sudah terunduh untuk mulai memasang.
> 3. Jika muncul permintaan izin *"Install unknown apps"* / *"Pasang aplikasi tidak dikenal"*, aktifkan izin untuk browser/file manager kamu, lalu tekan kembali dan lanjutkan instalasi.
> 4. Jika muncul peringatan **Google Play Protect** karena aplikasi diunduh di luar Play Store, ketuk **Selengkapnya (*More details*)** → **Tetap instal (*Install anyway*)**.
> 5. Saat memperbarui ke versi baru di kemudian hari, cukup instal APK terbaru **tanpa perlu menghapus aplikasi lama** — pengaturan dan proyek tetap aman selama berasal dari rilis resmi ini.

---

## Tahap 9 — Catatan Privasi & Rilis Berikutnya

- [ ] **Halaman Kebijakan Privasi sederhana:** Siapkan file `PRIVACY_POLICY.md` di repositori publik/halaman web ringan (terutama penting untuk kelengkapan OAuth Google dan jika nanti ingin lanjut ke Google Play Store).
- [ ] **Saat ingin merilis update baru (mis. `v1.0.1`):**
  1. Naikkan `versionCode` (+1) dan `versionName` di `app/build.gradle.kts`.
  2. Simpan perubahan ke branch `main`.
  3. Tunggu workflow **`Android CI/CD Build Release APK`** selesai (ikon ✓ hijau).
  4. Unduh artifact **`FotoPress-Release-APK`**, beri nama `PictSync-v1.0.1.apk`, lalu unggah sebagai **Release baru** di GitHub.
  5. **Tidak perlu** membuat keystore baru dan **tidak perlu** mendaftarkan SHA-1 ulang selama `KEYSTORE_BASE64` tetap sama.

---

## Masalah Umum & Solusi Cepat

| Kendala | Penyebab Kemungkinan | Cara Mengatasi |
| --- | --- | --- |
| Login Google gagal (`Error 10` / `Developer Error`) | `SHA-1` atau `package name` di Google Cloud Console tidak cocok dengan keystore build APK | Periksa ulang `SHA-1` dari keystore Tahap 2 dan pastikan package name tertulis `com.aistudio.fotopress.xkmqpw` |
| Muncul *"Access blocked: app has not completed Google verification"* | Status OAuth masih `Testing` dan email pengguna belum masuk daftar *Test users* | Tambahkan email pengguna di **Test users**, atau ubah status ke **In Production** |
| Tidak bisa update / muncul *"App not installed / Package conflicts"* | APK baru ditandatangani dengan keystore berbeda dari APK yang terpasang di HP | Pastikan selalu memakai `KEYSTORE_BASE64` yang sama; untuk sekali ini saja, hapus versi lama lalu pasang versi baru |
| Build di GitHub Actions gagal | Salah satu dari 3 GitHub Secrets kosong atau salah ketik | Cek ulang `KEYSTORE_BASE64`, `STORE_PASSWORD`, dan `KEY_PASSWORD` di **Settings → Secrets and variables → Actions** |
| Pengguna tidak bisa membuka link Release GitHub | Repositori GitHub berstatus **Private** | Bagikan APK lewat Google Drive (*Anyone with the link*), atau buat repo **Public** khusus halaman Release (tanpa secret/keystore) |
