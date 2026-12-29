# Panduan Konfigurasi Konvoi (100% dari HP Android)

Semua komponen kode, skema database Firestore, security rules, dan workflow build GitHub Actions sudah disiapkan di proyek ini.

## 1. Identitas Proyek yang Sudah Terkonfigurasi
- **Package Name (`applicationId`)**: `com.aistudio.konvoi.qvrtxp`
- **Firebase Project ID**: `gen-lang-client-0147565930`
- **Firestore Database ID**: `ai-studio-android-konvoi-1719ffad-0af0-426a-b809-98805486aa7a`
- **Debug SHA-1**: `8B:25:4A:F6:14:E7:24:93:A1:F6:68:8D:8B:D2:23:74:FF:F7:4B:76`
- **Debug SHA-256**: `7E:0F:9E:AA:1E:33:22:6A:FC:74:3F:18:3F:19:C1:39:AE:C4:E4:6B:03:1A:75:ED:53:2E:B5:4D:B9:EB:40:A4`

## 2. Langkah Manual di Firebase Console (dari Browser HP Mode Desktop)
Hanya pemilik akun yang dapat mengaktifkan opsi berikut:

1. **Aktifkan Phone Auth (OTP)**:
   - Buka: `https://console.firebase.google.com/project/gen-lang-client-0147565930/authentication/providers`
   - Klik **Phone** → aktifkan **Enable** → **Save**.
   - Untuk uji coba tanpa kuota SMS: buka bagian **Phone numbers for testing**, tambahkan contoh `+6281234567890` dengan OTP `123456`.
2. **Aktifkan Play Integrity API** (agar OTP Android tidak terus membuka reCAPTCHA browser):
   - Buka Google Cloud Console proyek `gen-lang-client-0147565930` → **APIs & Services** → **Library** → cari **Play Integrity API** → **Enable**.
3. **Pastikan Fingerprint Release Terdaftar**:
   - Setelah membuat keystore release di Termux (`keytool -genkey ...`), tambahkan SHA-1 & SHA-256 release ke **Project Settings → Your apps → Android**.
4. **Opsional — FCM Push Alarm saat Aplikasi Tertutup**:
   - Deploy Cloud Function `broadcastConvoyAlarm` (membutuhkan Firebase Blaze plan untuk Cloud Functions).
5. **Opsional — Google Maps SDK API Key**:
   - Aktifkan **Maps SDK for Android** & **Directions API** di Google Cloud Console, lalu batasi key ke package `com.aistudio.konvoi.qvrtxp` + SHA-1 aplikasi.

## 3. Build APK Otomatis dari HP (Tanpa Laptop/PC)
1. Push proyek ini ke repositori GitHub.
2. Buka **Settings → Secrets and variables → Actions** di GitHub mobile/browser, tambahkan secret berikut bila ingin build release:
   - `GOOGLE_SERVICES_JSON`: isi lengkap file `app/google-services.json`
   - `KEYSTORE_BASE64`: hasil `base64 -w 0 my-upload-key.jks`
   - `STORE_PASSWORD`: password keystore
   - `KEY_PASSWORD`: password key alias `upload`
3. Buka tab **Actions → Build Konvoi Android APK → Run workflow**.
4. Unduh APK dari bagian **Artifacts** dan instal langsung di HP Android.

## 4. Uji Lapangan Sebelum Touring
- Berikan izin **Lokasi GPS Presisi** & **Notifikasi**.
- Di aplikasi Konvoi, buka tab **Darurat** → ketuk **Buka Pengaturan Optimasi Baterai** → pilih **Unrestricted / Tidak dibatasi** untuk Konvoi.
- Uji **Tombol Uji Sirine** dengan volume alarm HP penuh.
- Uji kunci layar 10 menit dan pantau pergerakan marker dari HP anggota lain.
