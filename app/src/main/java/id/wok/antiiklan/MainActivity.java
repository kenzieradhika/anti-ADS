package id.wok.antiiklan;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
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
    private TextView status, stats, updateStatus;
    private UpdateManager.Release latest;
    private long readyVersion = -1;
    private boolean checking, downloading, starting;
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
        label(layout, "Proteksi DNS lokal • v2.0", 15, MUTED, false);
        status = label(layout, "Tidak aktif", 24, WHITE, true);
        stats = label(layout, "0 permintaan DNS dijawab", 15, MUTED, false);
        vpnButton = button(layout, "Aktifkan Anti-ADS", this::toggleVpn);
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
        handler.removeCallbacks(refresh);
        handler.post(refresh);
    }

    @Override protected void onPause() {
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
        if (active || !DnsVpnService.lastError.isEmpty() ||
                (starting && android.os.SystemClock.elapsedRealtime() - startTime > 8000))
            starting = false;
        status.setText(active ? "Proteksi DNS aktif" : starting ? "Mengaktifkan…" : "Tidak aktif");
        status.setTextColor(active ? GREEN : WHITE);
        if (!active && !starting && !DnsVpnService.lastError.isEmpty())
            status.setText("Tidak aktif — " + DnsVpnService.lastError);
        stats.setText(DnsVpnService.answered.get() + " permintaan DNS dijawab (bukan jumlah iklan)");
        vpnButton.setEnabled(!starting);
        vpnButton.setText(active ? "Nonaktifkan Anti-ADS" : "Aktifkan Anti-ADS");
    }

    private void toggleVpn() {
        if (DnsVpnService.running) {
            stopService(new Intent(this, DnsVpnService.class));
            starting = false;
            return;
        }
        Intent permission = VpnService.prepare(this);
        if (permission == null) startVpn();
        else startActivityForResult(permission, VPN_PERMISSION);
    }

    private void startVpn() {
        DnsVpnService.lastError = "";
        starting = true;
        startTime = android.os.SystemClock.elapsedRealtime();
        try {
            startForegroundService(new Intent(this, DnsVpnService.class));
        } catch (RuntimeException e) {
            starting = false;
            status.setText("Tidak dapat memulai VPN.");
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
            if (result == RESULT_OK) startVpn();
            else status.setText("Izin VPN tidak diberikan.");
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
