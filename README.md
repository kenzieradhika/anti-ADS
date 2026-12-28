# Anti ADS — Anti Iklan Wok

Aplikasi Android 9+ yang membantu mengaktifkan DNS Pribadi pemblokir iklan, tanpa root dan tanpa izin akses internet di aplikasi.

## Unduh

[Download Anti-Iklan-Wok.apk](https://github.com/kenzieradhika/anti-ADS/raw/refs/heads/main/Anti-Iklan-Wok.apk)

## Cara menggunakan

1. Instal dan buka APK.
2. Tekan **SALIN ALAMAT DNS**.
3. Tekan **BUKA PENGATURAN JARINGAN**, cari **DNS Pribadi** (Private DNS).
4. Pilih nama host penyedia DNS pribadi, tempel `dns.adguard-dns.com`, lalu simpan.
5. Tutup dan buka kembali game atau aplikasi.

Jika koneksi terganggu, kembalikan DNS Pribadi ke **Otomatis**.

## Build dari sumber

```bash
python3 -m pip install -r requirements.txt
python3 build_apk.py
python3 verify_apk.py Anti-Iklan-Wok.apk
```

APK dibuat dengan Python (DEX dan manifest biner) serta ditandatangani dengan APK Signature Scheme v2. Build pertama membuat kunci penandatanganan lokal; jangan commit atau bagikan kunci itu. APK yang dibangun dengan kunci baru mungkin memerlukan instalasi ulang.

## Batasan

- APK adalah pembantu pengaturan DNS Android, bukan VPN atau pemblokir iklan mandiri.
- DNS disediakan oleh AdGuard, dan pengguna harus mengonfirmasi pengaturan.
- Iklan dari server game itu sendiri, iklan hadiah, atau iklan yang melewati DNS sistem mungkin masih muncul.
- Struktur ZIP, checksum DEX, dan tanda tangan APK v2 telah diperiksa secara lokal. Belum diuji di HP Android atau emulator.
