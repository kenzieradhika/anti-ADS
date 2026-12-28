package id.wok.antiiklan;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.net.Uri;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final int BG = 0xFF0B1420, GREEN = 0xFF52E1A8;
    private static final int WHITE = 0xFFF1F6FB, MUTED = 0xFF91A6BA;
    private static final int VPN_PERMISSION = 11, INSTALL_PERMISSION = 12;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private Button vpnButton, updateButton, checkButton;
    private TextView status, stats, vpnDetails, updateStatus;
    private UpdateManager.Release latest;
    private long readyVersion = -1;
    private boolean checking, downloading, starting, resumed, pendingStart;
    private long startTime;
    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            refreshVpn();
            handler.postDelayed(this, 1000);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout layout = new LinearLayout(this);
        layout.setBackgroundColor(BG);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(24), dp(24), dp(24), dp(30));
        scroll.addView(layout);
        setContentView(scroll);

        label(layout, "ANTI ADS", 32, GREEN, true);
        label(layout, "Proteksi DNS lokal • v2.2", 15, MUTED, false);
        status = label(layout, "Tidak aktif", 24, WHITE, true);
        stats = label(layout, "DNS: 0 masuk / 0 dijawab", 15, MUTED, false);
        vpnDetails = label(layout, "Menunggu aktivasi", 14, MUTED, false);
        vpnButton = button(layout, "Aktifkan Anti-ADS", this::toggleVpn);
        button(layout, "Salin diagnostik VPN", this::copyDiagnostics);
        label(layout, "Satu tombol, tanpa root. Android meminta persetujuan VPN saat pertama kali digunakan. DNS dikirim ke AdGuard menggunakan TLS; koneksi lainnya tetap langsung.", 15, MUTED, false);
        label(layout, "Update aplikasi", 22, WHITE, true);
        updateStatus = label(layout, "Mengecek rilis GitHub…", 15, MUTED, false);
        checkButton = button(layout, "Cek update", this::checkUpdate);
        updateButton = button(layout, "Unduh dan instal update", this::downloadUpdate);
        updateButton.setEnabled(false);
        label(layout, "Aplikasi memeriksa versi baru saat dibuka dan secara berkala (sekitar 12 jam, tergantung Android). Instalasi harus disetujui.", 14, MUTED, false);
        label(layout, "VPN ini tidak memblokir semua jenis iklan, tidak mengubah game, dan tidak memberikan hadiah iklan. DNS Pribadi yang disetel secara ketat, VPN lain, atau DNS milik game dapat mengganggu fungsi. Jika muncul masalah koneksi, nonaktifkan VPN.", 14, MUTED, false);
        button(layout, "Izin notifikasi", this::requestNotifications);
        UpdateJobService.schedule(this);
        checkUpdate();
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        if (pendingStart) handler.postDelayed(this::maybeStartVpn, 200);
        handler.removeCallbacks(refresh);
        handler.post(refresh);
    }

    @Override protected void onPause() {
        resumed = false;
        handler.removeCallbacks(refresh);
        super.onPause();
    }

    @Override protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        executor.shutdownNow();
        super.onDestroy();
    }

    private int dp(float f) { return Math.round(f * getResources().getDisplayMetrics().density); }

    private TextView label(LinearLayout parent, String text, float size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(text); view.setTextSize(size); view.setTextColor(color);
        view.setPadding(0, dp(8), 0, dp(8));
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        parent.addView(view, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return view;
    }

    private Button button(LinearLayout parent, String text, Runnable action) {
        Button button = new Button(this);
        button.setText(text); button.setAllCaps(false);
        button.setTextColor(0xFF06251C);
        button.setBackgroundTintList(ColorStateList.valueOf(GREEN));
        button.setMinHeight(dp(50)); button.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(8); parent.addView(button, params);
        return button;
    }

    private void refreshVpn() {
        boolean active = DnsVpnService.running;
        if (active || !DnsVpnService.lastError.isEmpty()) starting = false;
        if (starting && android.os.SystemClock.elapsedRealtime() - startTime > 15000) {
            starting = false;
            DnsVpnService.recordError(this, "Layanan VPN belum merespons setelah 15 detik. Fase: " +
                    DnsVpnService.phase + ". Coba aktifkan kembali.");
        }
        status.setText(active ? "Proteksi DNS aktif" : starting || pendingStart ?
                "Mengaktifkan…" : "Tidak aktif");
        status.setTextColor(active ? GREEN : WHITE);
        stats.setText("DNS: " + DnsVpnService.received.get() + " masuk / " +
                DnsVpnService.answered.get() + " dijawab (bukan jumlah iklan)");
        String error = DnsVpnService.lastError;
        if (error.isEmpty() && !active && !starting && !pendingStart)
            error = DnsVpnService.savedError(this);
        vpnDetails.setText(error.isEmpty() ? DnsVpnService.phase : error);
        vpnButton.setEnabled(!starting && !pendingStart);
        vpnButton.setText(active ? "Nonaktifkan Anti-ADS" : "Aktifkan Anti-ADS");
    }

    private void copyDiagnostics() {
        String error = DnsVpnService.lastError;
        if (error.isEmpty()) error = DnsVpnService.savedError(this);
        String report = "Anti-ADS v2.2 | Android " + Build.VERSION.RELEASE +
                " (API " + Build.VERSION.SDK_INT + ") | " + Build.MANUFACTURER + " " +
                Build.MODEL + " | VPN: " + (DnsVpnService.running ? "aktif" : "nonaktif") +
                " | Fase: " + DnsVpnService.phase + " | Rute resolver: " +
                DnsVpnService.resolverRoute + " | DNS masuk: " +
                DnsVpnService.received.get() + " | DNS dijawab: " + DnsVpnService.answered.get() +
                " | Error: " + (error.isEmpty() ? "(tidak ada)" : error);
        ClipboardManager manager = getSystemService(ClipboardManager.class);
        if (manager != null) {
            manager.setPrimaryClip(ClipData.newPlainText("Diagnostik VPN", report));
            Toast.makeText(this, "Diagnostik disalin.", Toast.LENGTH_SHORT).show();
        }
    }

    private void toggleVpn() {
        if (DnsVpnService.running) {
            stopService(new Intent(this, DnsVpnService.class));
            starting = false;
            pendingStart = false;
            return;
        }
        DnsVpnService.clearError(this);
        DnsVpnService.phase = "Memeriksa persetujuan VPN";
        try {
            Intent permission = VpnService.prepare(this);
            if (permission == null) queueVpnStart();
            else startActivityForResult(permission, VPN_PERMISSION);
        } catch (RuntimeException e) {
            DnsVpnService.recordError(this, "Dialog VPN — " + DnsVpnService.detail(e));
            refreshVpn();
        }
    }

    private void queueVpnStart() {
        pendingStart = true;
        DnsVpnService.phase = "Izin diberikan — menunggu aplikasi aktif";
        if (resumed) handler.postDelayed(this::maybeStartVpn, 200);
        refreshVpn();
    }

    private void maybeStartVpn() {
        // On Android 9–11 / OEM variants, start after the permission activity
        // has returned and this activity is in the foreground again.
        if (!pendingStart || !resumed || isDestroyed()) return;
        pendingStart = false;
        if (DnsVpnService.running) return;
        starting = true;
        startTime = android.os.SystemClock.elapsedRealtime();
        DnsVpnService.phase = "Mengirim permintaan start VPN";
        try {
            startForegroundService(new Intent(this, DnsVpnService.class));
        } catch (RuntimeException e) {
            starting = false;
            DnsVpnService.recordError(this, "Memulai layanan — " + DnsVpnService.detail(e));
        }
        refreshVpn();
    }

    private void requestNotifications() {
        if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 13);
        else Toast.makeText(this, "Notifikasi tersedia.", Toast.LENGTH_SHORT).show();
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == VPN_PERMISSION) {
            if (result == RESULT_OK) queueVpnStart();
            else {
                pendingStart = false;
                DnsVpnService.recordError(this, "Persetujuan VPN dibatalkan.");
                refreshVpn();
            }
        } else if (request == INSTALL_PERMISSION && getPackageManager().canRequestPackageInstalls()) {
            installReady();
        }
    }

    private void checkUpdate() {
        if (checking || downloading) return;
        checking = true; latest = null;
        checkButton.setEnabled(false); updateButton.setEnabled(false);
        updateStatus.setText("Mengecek rilis GitHub…");
        executor.execute(() -> {
            try {
                UpdateManager.Release release = UpdateManager.check(this);
                handler.post(() -> {
                    if (isDestroyed()) return;
                    checking = false; latest = release;
                    checkButton.setEnabled(true);
                    updateStatus.setText(release == null ? "Belum ada rilis baru yang diterbitkan."
                            : "Versi " + release.version + " tersedia.");
                    updateButton.setEnabled(release != null);
                });
            } catch (Exception e) {
                handler.post(() -> {
                    if (isDestroyed()) return;
                    checking = false; checkButton.setEnabled(true);
                    updateStatus.setText("Gagal mengecek update. Coba lagi saat internet tersedia.");
                });
            }
        });
    }

    private void downloadUpdate() {
        if (latest == null || downloading || checking) return;
        if (readyVersion == latest.versionCode && UpdateManager.updateFile(this).isFile()) {
            installReady();
            return;
        }
        UpdateManager.Release release = latest;
        downloading = true; updateButton.setEnabled(false); checkButton.setEnabled(false);
        updateStatus.setText("Mengunduh dan memverifikasi APK…");
        executor.execute(() -> {
            try {
                UpdateManager.download(this, release);
                handler.post(() -> {
                    if (isDestroyed()) return;
                    downloading = false; readyVersion = release.versionCode;
                    checkButton.setEnabled(true); updateButton.setEnabled(true);
                    updateStatus.setText("APK terverifikasi. Siap diinstal.");
                    installReady();
                });
            } catch (Exception e) {
                handler.post(() -> {
                    if (isDestroyed()) return;
                    downloading = false; checkButton.setEnabled(true); updateButton.setEnabled(true);
                    updateStatus.setText("Update ditolak atau unduhan gagal: " + e.getMessage());
                });
            }
        });
    }

    private void installReady() {
        File apk = UpdateManager.updateFile(this);
        if (readyVersion < 0 || !apk.isFile()) return;
        // No installation without user approval; Android remains the final signature verifier.
        if (!getPackageManager().canRequestPackageInstalls()) {
            try {
                startActivityForResult(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + getPackageName())), INSTALL_PERMISSION);
            } catch (ActivityNotFoundException e) {
                updateStatus.setText("Buka izin instal aplikasi tidak dikenal di pengaturan.");
            }
            return;
        }
        Uri uri = Uri.parse("content://" + getPackageName() + ".updates/Anti-ADS.apk");
        Intent install = new Intent(Intent.ACTION_VIEW);
        install.setDataAndType(uri, "application/vnd.android.package-archive");
        install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { startActivity(install); }
        catch (ActivityNotFoundException e) { updateStatus.setText("Pemasang APK tidak tersedia."); }
    }
}
