# Anti ADS 2.2 — VPN DNS lokal + update otomatis

Proyek Android Studio (Java, Gradle), Android 9 ke atas. Anti ADS mengaktifkan DNS pemblokir iklan menggunakan VPN split-tunnel lokal, tanpa root dan tanpa meminta pengguna mengetik Private DNS.

## Cara menggunakan

1. Instal APK v2.2 yang sudah dibangun (lihat [Actions](https://github.com/kenzieradhika/anti-ADS/actions) untuk debug build atau [Releases](https://github.com/kenzieradhika/anti-ADS/releases) untuk APK release).
2. Buka Anti ADS dan tekan **Aktifkan Anti-ADS**. Setujui dialog izin VPN Android saat pertama kali.
3. Buka game. Untuk mematikan filter, tekan **Nonaktifkan Anti-ADS** atau tombol pada notifikasi VPN.
4. Saat versi baru tersedia, aplikasi menampilkan pemberitahuan; pengguna dapat mengunduh dan menginstal APK dari dalam aplikasi. **Android tetap meminta persetujuan instalasi.**

APK `Anti-Iklan-Wok.apk` di root repo tetap merupakan versi 1.0 (pembantu konfigurasi DNS manual), bukan APK v2.2. Jangan tertukar.

## Implementasi

- `MainActivity.java`: antarmuka, izin VPN dan update.
- `DnsVpnService.java`: VPN mencapture hanya alamat resolver virtual 10.77.0.1/32; bukan default route seluruh traffic. DNS UDP/IPv4 diteruskan ke AdGuard dengan DNS-over-TLS, cadangan DNS-over-HTTPS (tanpa plaintext), verifikasi sertifikat hostname, dan hanya UID Anti ADS sendiri dikecualikan dari VPN oleh Android agar socket resolver tidak masuk kembali ke tunnel. Jika koneksi DNS gagal berulang kali, VPN berhenti agar koneksi normal dapat kembali.
- `DnsUpstream.java`: resolver terenkripsi DoT/DoH dengan failover.
- `DnsPacket.java`: parser paket UDP/DNS dan pembentukan balasan dengan checksum IP/UDP.
- `UpdateManager.java`: membaca rilis GitHub, memeriksa SHA-256, versionCode, package name dan tanda tangan APK yang sama dengan aplikasi terpasang.
- `UpdateJobService.java`: cek update terjadwal kira-kira 12 jam (Android bisa menunda dalam mode hemat baterai).
- `UpdateFileProvider.java`: akses read-only satu berkas update ke installer Android melalui URI grant.
- Tanpa root, tanpa relai trafik game, tanpa logging nama domain, tidak memodifikasi game. Penyedia DNS AdGuard menerima permintaan DNS pengguna.

**Batasan:** VPN menggunakan slot VPN Android; VPN lain tidak dapat berjalan bersamaan. Yang didukung adalah DNS UDP melalui resolver virtual IPv4; DNS TCP, DNS-over-HTTPS milik aplikasi, alamat IP langsung, dan DNS pribadi strict dapat melewati atau mengganggu filter. Iklan hadiah tidak memberikan hadiah bila video diblokir, dan iklan dari domain server game yang sama mungkin tidak dapat diblokir. Jika koneksi gagal, nonaktifkan VPN. Statistik hanya menghitung DNS terjawab, bukan jumlah iklan.

## Jika VPN tetap tidak aktif pada Android 9–11

Versi 2.1 menunggu aktivitas kembali ke foreground setelah dialog persetujuan VPN, menggunakan foreground service type yang kompatibel dengan versi Android, serta I/O TUN nonblocking. Status menunjukkan fase start dan error asli. Tekan **Salin diagnostik VPN** dan kirim teksnya bila VPN masih gagal. Angka DNS 0 sebelum aplikasi membuat permintaan adalah normal; status aktif harus muncul segera setelah interface VPN terbentuk. Debug build baru mungkin mempunyai signer berbeda; jika instalasi tidak dapat menggantikan versi lama, hapus Anti ADS saja (jangan hapus game).

## Perbaikan OPPO / Android 10 (v2.2)

Pada v2.1, perangkat OPPO Android 10 berhasil menerima DNS tetapi `VpnService.protect(Socket)` mengembalikan false. v2.2 memakai `addDisallowedApplication(getPackageName())` saat membangun VPN: Android hanya mengecualikan aplikasi Anti ADS sendiri agar koneksi resolvenya tidak memasuki tunnel. Tidak ada keharusan memanggil `protect(Socket)`; game/aplikasi lain tetap memakai resolver virtual. DNS tetap dienkripsi dengan TLS/HTTPS dan verifikasi sertifikat. Jika masih gagal, gunakan **Salin diagnostik VPN**.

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
javac -d /tmp/dns-test app/src/main/java/id/wok/antiiklan/DnsPacket.java app/src/main/java/id/wok/antiiklan/DnsUpstream.java tests/id/wok/antiiklan/DnsPacketTest.java tests/id/wok/antiiklan/DnsUpstreamTest.java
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
