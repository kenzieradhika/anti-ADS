# Anti-ADS 4.1 · Android 9+

[APK resmi](https://github.com/kenzieradhika/anti-ADS/releases/latest/download/Anti-ADS.apk) · [Rilis](https://github.com/kenzieradhika/anti-ADS/releases/latest)

1. Buka Ringkasan dan aktifkan VPN. Android meminta izin saat pertama kali.
2. Di Keamanan → Filter & aturan → Pilih mode, pilih Gaming untuk cache kecil, Browsing untuk domain popunder dan redirect, Agresif untuk menambah tracker, atau Kustom untuk memilih kelompok. Mode Normal memakai aturan dasar. Ubah batas cache dengan memulai ulang VPN.
3. Di Pengaturan pilih tema, aplikasi pengecualian, log, atau pemeriksaan rilis. Aplikasi yang dicentang tidak melalui VPN. Tambahkan ubin Anti-ADS dari editor panel cepat Android. Saat aplikasi dikunci atau perlu izin, ubin membuka aplikasi.
4. Coba uji proteksi dan buka browser. Tombol palsu, jeda internal game, JavaScript, iklan dari domain konten, IP langsung, dan DNS mandiri tidak selalu tersaring. Uji DNS eksternal hanya mengukur browser yang digunakan. Saat jeda atau pengecualian domain, DNS dikirim ke AdGuard tanpa filter melalui TLS/HTTPS. Situs yang diizinkan beserta subdomainnya melewati pemblokiran.
5. Daftar Phishing Army opsional diunduh langsung dari https://phishing.army/downloads/ dalam format domain, dicocokkan persis menggunakan indeks sidik jari 64-bit (maksimal 250.000 entri). Daftar lama dipertahankan jika pembaruan gagal. Periksa jumlah setelah sinkron. Pembaruan berkala menunggu jadwal Android, koneksi dan kondisi gaming. Penyedia melihat alamat IP. Tidak ada pengunggahan APK, log atau daftar aplikasi.

## Keamanan dan privasi

- Audit aplikasi peluncur yang terlihat, izin dan sumber installer dilakukan atas permintaan. Android dapat membatasi informasi. Izin khusus tetap perlu ditinjau di Android. Pemindai membaca satu APK hingga 256 MiB, menghapus salinan sementara dan membandingkan SHA-256 hanya dengan daftar teks tepercaya yang diimpor (maksimal 10.000 baris). Tidak ada basis hash bawaan, analisis perilaku, atau jaminan antivirus. Skor menyatakan jumlah pemeriksaan terpenuhi, bukan probabilitas aman.
- Kunci opsional menggunakan autentikasi sistem. Lindungi perangkat dengan kunci layar. Proteksi ini untuk UI Anti-ADS, bukan pengunci aplikasi lain. Aksi berhenti dari notifikasi tetap tersedia. Backup portabel memakai kata sandi pengguna, PBKDF2-HMAC-SHA256 dan AES-GCM. Tidak mencakup PIN, log, basis hash, persetujuan, atau kunci penandatanganan.
- Monitor DNS hanya pada dialog aktif (50 nama di RAM). UID bisa milik resolver sistem. Log blokir 100 aturan di RAM. Statistik 7 hari hanya menyimpan angka. Riwayat diagnostik opsional menyimpan maksimal 10 laporan lokal. File CSV dan JSON adalah teks biasa. Hapus secara manual di lokasi ekspor.
- Pemulihan harus diaktifkan pengguna. Setelah restart atau kegagalan resolver berulang, percobaan dimulai hanya jika diizinkan dan tidak dihentikan manual. Android/OEM dapat membatasi layanan. Uji layar mati, restart, pencabutan izin, salah blokir, pemulihan backup, serta penggunaan RAM selama sesi 24 jam di perangkat nyata.
- Keamanan → Smart Redirect mengatur 14 domain dan subdomain pengalihan. Manual berlaku lintas profil, Ikuti mode proteksi memulihkan pilihan profil. Menonaktifkan kelompok ini tidak membatalkan aturan lain atau penyaringan oleh resolver. Hitungan menunjukkan permintaan yang cocok, bukan tab yang dicegah.
- Keamanan → Mesin DNS menampilkan mesin aktual dan uji pencocokan. Rust menjalankan pencarian sufiks untuk daftar dasar dan tambahan melalui JNI. Java memeriksa pengecualian dan ancaman serta menangani VPN. Jika pustaka gagal dimuat atau uji awal gagal, pencocokan beralih ke Java. Tidak ada klaim kinerja Android dari benchmark host.
- Menu Keamanan dan Pengaturan membuka halaman detail dengan tombol kembali. Dialog aplikasi mengikuti tema. Konfirmasi Android tetap menggunakan tema sistem.
- Build CI memakai NDK Linux, Rust stable dan rustup untuk arm64-v8a, armeabi-v7a, x86 serta x86_64. Gunakan gradle -PwithRust :app:assembleDebug pada Linux dengan NDK yang terpasang untuk mengaktifkan build lokal native. Jalankan bash native/build.sh host untuk uji paritas JNI dengan JDK dan cc.

## Build Android Studio

AGP 8.7.3, Gradle 8.9, JDK 17, Android SDK 35.

```bash
gradle wrapper --gradle-version 8.9
./gradlew :app:assembleDebug
```

APK debug: `app/build/outputs/apk/debug/app-debug.apk`. Untuk build dari Actions pilih workflow Android build and signed update lalu artifact `Anti-ADS-debug`.

Pengujian unit codec DNS:

```bash
mkdir -p /tmp/dns-test
javac -d /tmp/dns-test app/src/main/java/id/wok/antiiklan/DnsPacket.java app/src/main/java/id/wok/antiiklan/DnsUpstream.java app/src/main/java/id/wok/antiiklan/DomainRules.java app/src/main/java/id/wok/antiiklan/DnsCache.java tests/id/wok/antiiklan/DnsPacketTest.java tests/id/wok/antiiklan/DnsUpstreamTest.java tests/id/wok/antiiklan/DomainCacheTest.java
java -cp /tmp/dns-test id.wok.antiiklan.DnsPacketTest
java -cp /tmp/dns-test id.wok.antiiklan.DnsUpstreamTest
```

## Mengaktifkan rilis update otomatis

Versi baru **harus dibangun dan diterbitkan**, bukan sekadar mengubah prompt atau kode sumber. Workflow membuat debug APK setiap push. Rilis bertanda tangan otomatis dibuat ketika versionCode/versionName naik dan empat GitHub Actions secrets berikut sudah diatur.

1. Buat keystore milik sendiri (JDK `keytool`):

   ```bash
   keytool -genkeypair -keystore antiads-release.jks -alias antiads -keyalg RSA -keysize 2048 -validity 10000
   base64 -w0 antiads-release.jks
   ```

2. Di GitHub repo → **Settings → Secrets and variables → Actions**, tambahkan:
   - `ANDROID_KEYSTORE_BASE64`: base64 keystore.
   - `ANDROID_KEYSTORE_PASSWORD`: password keystore.
   - `ANDROID_KEY_ALIAS`: alias sertifikat, contohnya antiads.
   - `ANDROID_KEY_PASSWORD`: password private key.

   Simpan backup keystore secara aman; jangan commit kunci atau password. Jangan mengganti keystore untuk versi berikutnya.

3. Jalankan workflow lagi (tab Actions → Run workflow) atau push perubahan dengan versionCode/versionName yang lebih tinggi pada `app/build.gradle`. Jika keystore tersedia dan versi belum dirilis, workflow membangun APK release, memverifikasi tanda tangan, dan menerbitkan `Anti-ADS.apk` beserta `antiads-update.json` dalam GitHub Release.

Update aplikasi akan mendeteksi rilis baru saat dibuka atau melalui JobScheduler. Notifikasi update memerlukan izin notifikasi. Unduh dan instal tetap perlu tindakan pengguna; aplikasi tidak melakukan silent install. Android menolak paket yang ditandatangani dengan kunci berbeda.

**Migrasi 1.0 ke 2.0:** APK 1.0 sebelumnya dibuat dengan signer berbeda dari keystore release baru. Jika Android menolak pemasangan sebagai update, uninstall **Anti Iklan Wok saja (bukan game)** lalu instal APK v2 signed-release. Debug artifact juga menggunakan debug keystore dan tidak cocok dengan signer release. Untuk update selanjutnya, gunakan APK release yang ditandatangani oleh keystore yang sama.

## Riwayat

- v1: pembantu Private DNS manual; `build_apk.py` dan `verify_apk.py` tetap tersedia sebagai kode build lama.
- v2: proyek Java VPN DNS + updater; codec DNS diuji dengan JDK. Pengujian perangkat nyata masih diperlukan.

- v2.1: perbaikan proses start pada Android lama, penanganan error yang persisten, polling TUN, diagnostik, dan fallback DoH.

- v2.2: perbaikan rute socket resolver pada Android 10 OPPO dengan pengecualian UID aplikasi sendiri, serta diagnostik rute dan kegagalan endpoint.

- v3.0: mode gaming, cache DNS TTL/LRU, reuse TLS, metrik blokir lokal, whitelist, sinkronisasi daftar domain dan dashboard RAM.
- v3.1: dashboard kaca, 68 aturan lokal dan peringatan pengecualian HCR2.

- v3.2: filter CNAME, 80 aturan, dashboard grafit dan pengurangan pemeriksaan saat idle.

- v3.2.1: ulangi pembacaan sertifikat melalui GET_SIGNATURES jika informasi penanda tangan tidak tersedia. Ketidakcocokan sertifikat tetap ditolak. Jika pemeriksa lama gagal, instal APK rilis v3.2.1 di atas versi resmi lama melalui pemasang Android tanpa menghapus aplikasi.

### 3.3
Ringkasan dan Pengaturan ada di bawah. Pengaturan → Tema menyediakan Biru Awan, Lavender, Lime Pop dan Grafit. Gunakan Pengaturan → Log iklan untuk melihat, menghapus atau mengekspor CSV ke lokasi yang dipilih. Maksimum 100 blokir lokal di RAM, terbaru dahulu, hilang saat proses berakhir. Kolom waktu, jenis (DNS/CNAME), aturan domain yang cocok. Tidak menghitung video, jawaban yang diblokir resolver, atau trafik di luar VPN. CSV yang sudah diekspor tetap ada sampai dihapus sendiri.
Uji perangkat: aktifkan, tunggu tidak ada trafik, nonaktifkan dari dashboard, pastikan ikon VPN hilang. Aktifkan lagi, ulangi dari notifikasi. Pastikan sakelar tidak kembali aktif ketika membuka aplikasi lagi. Periksa pengaturan VPN selalu aktif jika sistem memulai ulang layanan.
