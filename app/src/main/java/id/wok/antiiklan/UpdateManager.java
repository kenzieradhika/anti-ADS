package id.wok.antiiklan;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;

import org.json.JSONObject;
import org.json.JSONArray;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Arrays;
import javax.net.ssl.HttpsURLConnection;

final class UpdateManager {
    private static final String REPO = "kenzieradhika/anti-ADS";
    private static final String API = "https://api.github.com/repos/" + REPO + "/releases/latest";
    private static final int MAX_APK = 50 * 1024 * 1024;
    static final String CHANNEL = "updates";
    static final int NOTIFICATION = 201;

    static final class Release {
        final long versionCode;
        final String version, hash, url;
        Release(long code, String version, String hash, String url) {
            this.versionCode = code; this.version = version; this.hash = hash; this.url = url;
        }
    }

    static long installedVersion(Context context) throws PackageManager.NameNotFoundException {
        return context.getPackageManager().getPackageInfo(context.getPackageName(), 0)
                .getLongVersionCode();
    }

    /** Returns null when no newer signed-release metadata is published. */
    static Release check(Context context) throws Exception {
        byte[] latest = fetch(API, 1024 * 1024, true);
        if (latest == null) return null;
        JSONObject release = new JSONObject(new String(latest, java.nio.charset.StandardCharsets.UTF_8));
        if (release.optBoolean("draft") || release.optBoolean("prerelease")) return null;
        String tag = release.getString("tag_name");
        if (!tag.matches("v[0-9]+(?:\\.[0-9]+){1,2}"))
            throw new IOException("Format tag rilis tidak valid");
        String base = "https://github.com/" + REPO + "/releases/download/" + tag + "/";
        String apkUrl = base + "Anti-ADS.apk";
        String manifestUrl = base + "antiads-update.json";
        JSONArray assets = release.optJSONArray("assets");
        boolean apkPresent = false, manifestPresent = false;
        if (assets != null) for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.getJSONObject(i);
            if (apkUrl.equals(asset.optString("browser_download_url"))) apkPresent = true;
            if (manifestUrl.equals(asset.optString("browser_download_url"))) manifestPresent = true;
        }
        if (!apkPresent || !manifestPresent) return null;
        JSONObject info = new JSONObject(new String(fetch(manifestUrl, 65536, false),
                java.nio.charset.StandardCharsets.UTF_8));
        long versionCode = info.getLong("version_code");
        String version = info.getString("version_name");
        String sha = info.getString("sha256");
        if (!context.getPackageName().equals(info.getString("package_name"))
                || !tag.equals("v" + version) || !sha.matches("[a-fA-F0-9]{64}")
                || versionCode < 1) throw new IOException("Metadata rilis tidak valid");
        long installed=installedVersion(context);
        Preferences.store(context).edit().putLong("current",versionCode==installed?System.currentTimeMillis():0).apply();
        if (versionCode <= installed) return null;
        return new Release(versionCode, version, sha.toLowerCase(java.util.Locale.ROOT), apkUrl);
    }

    private static boolean trusted(URL url) {
        String h = url.getHost();
        return "https".equals(url.getProtocol()) && url.getUserInfo() == null &&
                (url.getPort() == -1 || url.getPort() == 443) &&
                ("github.com".equals(h) || "api.github.com".equals(h)
                        || h.endsWith(".githubusercontent.com"));
    }

    private static HttpsURLConnection open(String address, boolean allow404) throws Exception {
        URL url = new URL(address);
        for (int i = 0; i < 5; i++) {
            if (!trusted(url)) throw new IOException("Host update tidak dipercaya");
            HttpsURLConnection conn = (HttpsURLConnection) url.openConnection();
            conn.setConnectTimeout(12000);
            conn.setReadTimeout(20000);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("User-Agent", "AntiADS-Android");
            conn.setRequestProperty("Accept", "*/*");
            int status;
            try { status = conn.getResponseCode(); }
            catch (IOException e) { conn.disconnect(); throw e; }
            if (status >= 300 && status < 400) {
                String location = conn.getHeaderField("Location");
                conn.disconnect();
                if (location == null) throw new IOException("Redirect invalid");
                url = new URL(url, location);
                continue;
            }
            if (status == 404 && allow404) { conn.disconnect(); return null; }
            if (status != 200) {
                conn.disconnect();
                throw new IOException("Update HTTP " + status);
            }
            return conn;
        }
        throw new IOException("Redirect terlalu banyak");
    }

    private static byte[] fetch(String url, int max, boolean allow404) throws Exception {
        HttpsURLConnection conn = open(url, allow404);
        if (conn == null) return null;
        try (InputStream in = conn.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int total = 0;
            for (int n; (n = in.read(buffer)) != -1;) {
                total += n;
                if (total > max) throw new IOException("Respons terlalu besar");
                out.write(buffer, 0, n);
            }
            return out.toByteArray();
        } finally { conn.disconnect(); }
    }

    static File updateFile(Context context) {
        return new File(new File(context.getCacheDir(), "updates"), "Anti-ADS.apk");
    }

    static synchronized File download(Context context, Release release) throws Exception {
        if (release.versionCode <= installedVersion(context)) throw new IOException("Versi tidak lebih baru");
        File dest = updateFile(context);
        File directory = dest.getParentFile();
        if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Cache tidak tersedia");
        File temp = new File(directory, "download-pending.apk");
        if (temp.exists()) temp.delete();
        if (dest.exists()) dest.delete();
        HttpsURLConnection conn = open(release.url, false);
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream in = conn.getInputStream(); FileOutputStream out = new FileOutputStream(temp)) {
                int total = 0;
                byte[] buffer = new byte[32768];
                for (int n; (n = in.read(buffer)) != -1;) {
                    total += n;
                    if (total > MAX_APK) throw new IOException("APK terlalu besar");
                    digest.update(buffer, 0, n);
                    out.write(buffer, 0, n);
                }
            }
            if (!hex(digest.digest()).equals(release.hash))
                throw new IOException("Checksum APK tidak cocok");
            verifyArchive(context, temp, release.versionCode);
            if (!temp.renameTo(dest)) throw new IOException("Gagal menyimpan APK");
            return dest;
        } finally {
            conn.disconnect();
            if (temp.exists()) temp.delete();
        }
    }

    @SuppressWarnings("deprecation")
    static void verifyArchive(Context context, File apk, long expectedVersion) throws Exception {
        PackageManager pm = context.getPackageManager();
        String path = apk.getAbsolutePath();
        String name = context.getPackageName();
        PackageInfo installed = pm.getPackageInfo(name, PackageManager.GET_SIGNING_CERTIFICATES);
        if (expectedVersion <= installed.getLongVersionCode())
            throw new IOException("Versi terpasang sudah sama atau lebih baru.");
        PackageInfo archive = readArchive(pm, path, PackageManager.GET_SIGNING_CERTIFICATES);
        Signature[] candidate = signers(archive);
        Signature[] current = signers(installed);
        // Some Android builds omit signingInfo for archives. Compare both
        // packages with the same API. Never retry an actual signer mismatch.
        if (missing(candidate) || missing(current)) {
            if (archive != null) checkIdentity(archive,name,expectedVersion);
            archive = readArchive(pm, path, PackageManager.GET_SIGNATURES);
            installed = pm.getPackageInfo(name, PackageManager.GET_SIGNATURES);
            candidate = archive == null ? null : archive.signatures;
            current = installed.signatures;
        }
        checkIdentity(archive,name,expectedVersion);
        if (missing(candidate) || missing(current))
            throw new IOException("Sertifikat tidak terbaca. Gunakan APK resmi dari GitHub Releases melalui File Manager.");
        if (!Arrays.equals(signerHashes(candidate), signerHashes(current)))
            throw new IOException("Sertifikat berbeda. Periksa apakah versi terpasang adalah APK debug.");
    }

    private static PackageInfo readArchive(PackageManager pm, String path, int flags) {
        try { return pm.getPackageArchiveInfo(path,flags); }
        catch (RuntimeException unavailable) { return null; }
    }

    private static Signature[] signers(PackageInfo info) {
        return info == null || info.signingInfo == null ? null : info.signingInfo.getApkContentsSigners();
    }

    private static boolean missing(Signature[] values) {
        return values == null || values.length == 0;
    }

    private static void checkIdentity(PackageInfo info, String name, long code) throws IOException {
        if (info == null) throw new IOException("Android tidak dapat membaca berkas APK.");
        if (!name.equals(info.packageName)) throw new IOException("Nama paket APK berbeda.");
        if (info.getLongVersionCode() != code)
            throw new IOException("Kode versi APK " + info.getLongVersionCode() + " berbeda dari rilis " + code + ".");
    }

    private static String[] signerHashes(Signature[] signatures) throws Exception {
        String[] hashes = new String[signatures.length];
        for (int i = 0; i < signatures.length; i++)
            hashes[i] = hex(MessageDigest.getInstance("SHA-256").digest(signatures[i].toByteArray()));
        Arrays.sort(hashes);
        return hashes;
    }

    private static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) out.append(String.format(java.util.Locale.ROOT, "%02x", b & 255));
        return out.toString();
    }

    static void notifyAvailable(Context context, Release release) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL,
                "Pembaruan Anti ADS", NotificationManager.IMPORTANCE_DEFAULT));
        if (!manager.areNotificationsEnabled()) return;
        PendingIntent open = PendingIntent.getActivity(context, 2,
                new Intent(context, MainActivity.class), PendingIntent.FLAG_IMMUTABLE |
                        PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n = new Notification.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("Anti ADS " + release.version + " tersedia")
                .setContentText("Buka aplikasi untuk mengunduh dan memasang update.")
                .setContentIntent(open).setAutoCancel(true).build();
        try { manager.notify(NOTIFICATION, n); } catch (SecurityException ignored) {}
    }
}
