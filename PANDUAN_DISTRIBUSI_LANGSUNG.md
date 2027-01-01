# Panduan Distribusi Langsung APK PictSync (Tanpa Terminal)

Panduan ini berisi langkah lengkap untuk membagikan **PictSync** sebagai file APK langsung (di luar Google Play Store), seluruhnya lewat tampilan web **AI Studio**, **GitHub**, **Google Cloud Console**, dan **HP Android** — tanpa menggunakan terminal sama sekali.

> **Info Proyek Saat Ini**
> - **Nama Aplikasi:** `PictSync`
> - **Package Name (`applicationId`):** `com.aistudio.fotopress.xkmqpw`
> - **Versi Saat Ini:** `versionName = "1.0.2"` (`versionCode = 3`)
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

## Tahap 2 — Pastikan Release Keystore & GitHub Secrets Tersedia

Jika APK ditandatangani dengan *release keystore* yang sama setiap kali update, pengguna bisa langsung menimpa APK lama tanpa harus *uninstall* dulu.

> **Info Keamanan Repositori:** Workflow pembuat keystore sementara (`generate-keystore.yml`) sudah dibersihkan dari repositori dan riwayat run-nya telah dihapus agar kredensial penandatanganan tidak tertinggal di repo.

Pastikan hal berikut sudah tersimpan aman:

- [ ] File `release.jks` cadangan sudah kamu simpan di tempat pribadi yang aman (mis. Google Drive pribadi) dan **jangan pernah diunggah ke repositori**.
- [ ] Kamu masih menyimpan nilai **SHA-1** dari keystore tersebut (untuk OAuth Google Cloud Console di Tahap 4).
- [ ] Di repositori GitHub, buka **Settings → Secrets and variables → Actions** dan pastikan **3 secret** ini sudah terisi:
  1. **`KEYSTORE_BASE64`**
  2. **`STORE_PASSWORD`**
  3. **`KEY_PASSWORD`**

> **Catatan:** Jangan ubah atau hapus 3 *secret* tersebut di kemudian hari agar semua APK update tetap kompatibel dengan versi yang sudah terinstal di HP pengguna.

---

## Tahap 3 — Verifikasi Ulang GitHub Secrets (Jika Baru Menyiapkan Repo)

- [ ] Buka tab **Settings → Secrets and variables → Actions** di repositori GitHub.
- [ ] Pastikan **`KEYSTORE_BASE64`**, **`STORE_PASSWORD`**, dan **`KEY_PASSWORD`** tidak ada spasi berlebih atau baris kosong.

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

- [ ] APK berhasil terinstal, ikon aplikasi **PictSync** tampil normal, dan kartu **Tentang Aplikasi** di tab **Pengaturan** menampilkan **`v1.0.2 (3)`**.
- [ ] Mode rilis sudah memakai pengecilan ukuran R8 (`isMinifyEnabled = true`), pastikan semua tombol & dialog berjalan mulus tanpa crash.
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

- [ ] **Halaman Kebijakan Privasi & README:** File **`PRIVACY_POLICY.md`** dan **`README.md`** sudah tersedia di repositori ini. Jika ingin dipakai untuk verifikasi OAuth Google Drive atau Play Store, kamu bisa menautkan URL halaman `PRIVACY_POLICY.md` tersebut.
- [ ] **Saat ingin merilis update baru (mis. `v1.0.3`):**
  1. Naikkan `versionCode` (+1) dan `versionName` di `app/build.gradle.kts`.
  2. Simpan perubahan ke branch `main`.
  3. Tunggu workflow **`Android CI/CD Build Release APK`** selesai (ikon ✓ hijau).
  4. Unduh artifact **`FotoPress-Release-APK`**, beri nama `PictSync-v1.0.3.apk`, lalu unggah sebagai **Release baru** di GitHub.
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
