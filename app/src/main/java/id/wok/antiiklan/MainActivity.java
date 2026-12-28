package id.wok.antiiklan;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Debug;
import android.os.SystemClock;
import android.os.Looper;
import android.provider.Settings;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Switch;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final int BG = 0xFF0B1420, GREEN = 0xFF52E1A8;
    private static final int WHITE = 0xFFF1F6FB, MUTED = 0xFF91A6BA, PANEL = 0xFF162333;
    private static final int VPN_PERMISSION = 11, INSTALL_PERMISSION = 12;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private Button vpnButton, updateButton, checkButton, blocklistButton;
    private TextView status, stats, vpnDetails, updateStatus, blockedMetric,
            cachedMetric, upstreamMetric, memoryStatus, modeStatus, whitelistStatus, blocklistStatus;
    private boolean listDownloading, settingsDirty;
    private long memoryUpdated;
    private UpdateManager.Release latest;
    private long readyVersion = -1;
    private boolean checking, downloading, starting, resumed, pendingStart;
    private long startTime;
    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            refreshVpn();
            handler.postDelayed(this, Preferences.gaming(MainActivity.this) ? 2000 : 1000);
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
        label(layout, "Proteksi DNS lokal  /  V3.0", 14, MUTED, false);
        LinearLayout protection = card(layout);
        status = label(protection, "Tidak aktif", 25, WHITE, true);
        vpnDetails = label(protection, "Menunggu aktivasi", 14, MUTED, false);
        vpnButton = button(protection, "Aktifkan Anti-ADS", this::toggleVpn);

        LinearLayout dashboard = card(layout);
        label(dashboard,"Statistik sesi",18,WHITE,true);
        LinearLayout topPair = horizontal(dashboard);
        blockedMetric = metric(topPair,"Diblokir lokal", GREEN);
        cachedMetric = metric(topPair,"Cache hit", WHITE);
        LinearLayout bottomPair = horizontal(dashboard);
        stats = metric(bottomPair,"DNS dijawab / masuk", WHITE);
        upstreamMetric = metric(bottomPair,"Ke resolver", WHITE);
        label(dashboard,"Blokir lokal = DNS yang ditolak oleh daftar domain. Tidak sama dengan jumlah video iklan.",12,MUTED,false);

        LinearLayout gaming = card(layout);
        label(gaming,"Mode gaming",19,WHITE,true);
        Switch mode = new Switch(this);
        mode.setText("Mode ringan");
        mode.setTextColor(WHITE);
        mode.setChecked(Preferences.gaming(this));
        mode.setPadding(0,dp(10),0,dp(10));
        gaming.addView(mode);
        mode.setOnCheckedChangeListener((v,enabled) -> {
            Preferences.gaming(this,enabled);
            settingsDirty = DnsVpnService.running;
            refreshVpn();
        });
        modeStatus = label(gaming,"",14,MUTED,false);
        label(gaming,"RAM perangkat",16,WHITE,true);
        memoryStatus = label(gaming,"Memeriksa RAM…",14,MUTED,false);
        label(gaming,"Cache kecil, koneksi digunakan ulang dan update latar belakang ditunda ketika bermain.",13,MUTED,false);

        LinearLayout filtering = card(layout);
        label(filtering,"Filter aplikasi",19,WHITE,true);
        whitelistStatus = label(filtering,"",14,MUTED,false);
        button(filtering,"Pilih aplikasi whitelist",this::chooseWhitelist);
        label(filtering,"Whitelist melewati filter DNS. Biarkan game di luar whitelist jika ingin memblokir iklannya.",12,MUTED,false);
        label(filtering,"Daftar pemblokiran",17,WHITE,true);
        blocklistStatus = label(filtering,"",14,MUTED,false);
        blocklistButton = button(filtering,"Perbarui daftar blokir",() -> refreshBlocklist(true));

        LinearLayout updates=card(layout);
        label(updates,"Update & bantuan",19,WHITE,true);
        updateStatus = label(updates,"Cek rilis otomatis tersedia di luar sesi gaming.",14,MUTED,false);
        checkButton = button(updates,"Cek update aplikasi",this::checkUpdate);
        updateButton = button(updates,"Unduh dan instal update",this::downloadUpdate);
        updateButton.setEnabled(false);
        button(updates,"Salin diagnostik VPN",this::copyDiagnostics);
        button(updates,"Izin notifikasi",this::requestNotifications);
        label(layout,"Tanpa root. VPN hanya menyaring DNS; tidak menghapus RAM game atau menjamin semua iklan hilang. Jika game gagal terhubung, nonaktifkan filter atau whitelist aplikasinya.",12,MUTED,false);
        UpdateJobService.schedule(this);
        updateBlocklistLabel();
        refreshVpn();
        if (!Preferences.deferBackgroundUpdates(this)) {
            refreshBlocklist(false);
            checkUpdate();
        }
    }

    private LinearLayout card(LinearLayout parent) {
        LinearLayout c=new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(PANEL); bg.setCornerRadius(dp(16));
        c.setBackground(bg);
        c.setPadding(dp(16),dp(12),dp(16),dp(12));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=dp(12); parent.addView(c,lp);
        return c;
    }

    private LinearLayout horizontal(LinearLayout parent) {
        LinearLayout row=new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        parent.addView(row,new LinearLayout.LayoutParams(-1,-2));
        return row;
    }

    private TextView metric(LinearLayout row,String caption,int color) {
        LinearLayout tile=new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setPadding(dp(5),dp(4),dp(5),dp(4));
        row.addView(tile,new LinearLayout.LayoutParams(0,-2,1));
        label(tile,caption,12,MUTED,false);
        return label(tile,"0",23,color,true);
    }

    private void chooseWhitelist() {
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        Map<String,String> unique = new HashMap<>();
        for(ResolveInfo info:getPackageManager().queryIntentActivities(launcher,0)) {
            String pkg=info.activityInfo.packageName;
            if(!pkg.equals(getPackageName())) unique.put(pkg,info.loadLabel(getPackageManager()).toString());
        }
        List<Map.Entry<String,String>> apps=new ArrayList<>(unique.entrySet());
        apps.sort(Comparator.comparing(Map.Entry::getValue,String.CASE_INSENSITIVE_ORDER));
        Set<String> selected=Preferences.whitelist(this);
        CharSequence[] labels=new CharSequence[apps.size()];
        boolean[] checked=new boolean[apps.size()];
        for(int i=0;i<apps.size();i++) {
            labels[i]=apps.get(i).getValue() + "\n" + apps.get(i).getKey();
            checked[i]=selected.contains(apps.get(i).getKey());
        }
        new AlertDialog.Builder(this).setTitle("Aplikasi yang melewati VPN")
                .setMultiChoiceItems(labels,checked,(d,i,on)->checked[i]=on)
                .setNegativeButton("Batal",null)
                .setPositiveButton("Simpan",(d,w)->{
                    Set<String> chosen=new HashSet<>();
                    for(int i=0;i<apps.size();i++) if(checked[i]) chosen.add(apps.get(i).getKey());
                    Preferences.whitelist(this,chosen);
                    settingsDirty=DnsVpnService.running;
                    refreshVpn();
                }).show();
    }

    private void updateBlocklistLabel() {
        if (blocklistStatus==null) return;
        String updated=BlocklistStore.lastRefresh(this)>0 ? " • Sinkron pernah berhasil" : " • Bawaan aplikasi";
        blocklistStatus.setText(BlocklistStore.get(this).size()+" domain lokal"+updated+"; AdGuard menangani filter tambahan.");
    }

    private void refreshBlocklist(boolean force) {
        if(listDownloading) return;
        if(!force && Preferences.deferBackgroundUpdates(this)) return;
        listDownloading=true; blocklistButton.setEnabled(false);
        if(force) blocklistStatus.setText("Memeriksa daftar baru…");
        executor.execute(()->{
            try {
                boolean changed=BlocklistStore.refresh(this,force);
                handler.post(()->{
                    if(isDestroyed()) return;
                    listDownloading=false; blocklistButton.setEnabled(true);
                    updateBlocklistLabel();
                    if(force) Toast.makeText(this,changed?"Daftar blokir diperbarui":"Daftar masih terbaru",Toast.LENGTH_SHORT).show();
                });
            } catch(Exception e) {
                handler.post(()->{
                    if(isDestroyed()) return;
                    listDownloading=false; blocklistButton.setEnabled(true);
                    updateBlocklistLabel();
                    if(force) Toast.makeText(this,"Gagal memperbarui; daftar lama dipertahankan.",Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void refreshMemory() {
        long now=SystemClock.elapsedRealtime();
        if(now-memoryUpdated<10000 && memoryUpdated!=0) return;
        memoryUpdated=now;
        ActivityManager manager=getSystemService(ActivityManager.class);
        if(manager==null) return;
        ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();
        manager.getMemoryInfo(info);
        long mb=1024L*1024L;
        memoryStatus.setText("Tersedia: "+(info.availMem/mb)+" MB / "+(info.totalMem/mb)+
                " MB  •  Anti ADS PSS: "+(Debug.getPss()/1024)+" MB");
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
        stats.setText(DnsVpnService.answered.get() + " / " + DnsVpnService.received.get());
        blockedMetric.setText(String.valueOf(DnsVpnService.blocked.get()));
        cachedMetric.setText(String.valueOf(DnsVpnService.cacheHits.get()));
        upstreamMetric.setText(String.valueOf(DnsVpnService.upstreamQueries.get()));
        if(!active) settingsDirty=false;
        boolean mode=Preferences.gaming(this);
        modeStatus.setText((mode?"2 worker • 96 cache • hemat baterai":"3 worker • 192 cache • standar")+
                (active && (DnsVpnService.gamingMode!=mode || settingsDirty)?" • Aktifkan ulang VPN untuk menerapkan":""));
        whitelistStatus.setText(Preferences.whitelist(this).size()+" aplikasi dipilih"+
                (active?" • "+DnsVpnService.appliedWhitelist+" diterapkan":"")+
                (active && settingsDirty?" • Aktifkan ulang VPN":""));
        refreshMemory();
        if(!listDownloading) updateBlocklistLabel();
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
        String report = "Anti-ADS v3.0 | Android " + Build.VERSION.RELEASE +
                " (API " + Build.VERSION.SDK_INT + ") | " + Build.MANUFACTURER + " " +
                Build.MODEL + " | VPN: " + (DnsVpnService.running ? "aktif" : "nonaktif") +
                " | Fase: " + DnsVpnService.phase + " | Rute resolver: " +
                DnsVpnService.resolverRoute + " | DNS masuk: " +
                DnsVpnService.received.get() + " | DNS dijawab: " + DnsVpnService.answered.get() +
                " | Blokir lokal: " + DnsVpnService.blocked.get() + " | Cache hit: " + DnsVpnService.cacheHits.get() +
                " | Gaming: " + DnsVpnService.gamingMode + " | Whitelist: " + DnsVpnService.appliedWhitelist +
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
        settingsDirty=false;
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
