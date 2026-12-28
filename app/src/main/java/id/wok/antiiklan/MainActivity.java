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
    private static final int BG = 0xFF121210, GOLD = 0xFFE8CAA0;
    private static final int WHITE = 0xFFFCF8F0, MUTED = 0xFFC6C3BD;
    private static final int VPN_PERMISSION = 11, INSTALL_PERMISSION = 12;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private GlassShield shield;
    private TextView gameNotice, aliasStatus;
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
        scroll.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xff37332c, BG, 0xff242422}));
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(16), dp(20), dp(16), dp(30));
        scroll.addView(layout);
        setContentView(scroll);

        LinearLayout header=horizontal(layout);
        header.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView brand=label(header,"Anti-ADS",27,WHITE,true);
        brand.setTypeface(Typeface.SERIF,Typeface.NORMAL);
        brand.setLetterSpacing(-0.03f);
        brand.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        TextView version=label(header,"v3.2.1",13,GOLD,true);
        version.setLayoutParams(new LinearLayout.LayoutParams(-2,-2));
        version.setBackground(glass(false,20));
        version.setPadding(dp(14),dp(7),dp(14),dp(7));
        LinearLayout protection = card(layout);
        shield=new GlassShield(this);
        protection.addView(shield,new LinearLayout.LayoutParams(-1,dp(128)));
        status = label(protection, "Proteksi nonaktif", 23, WHITE, true);
        status.setGravity(android.view.Gravity.CENTER);
        vpnDetails = label(protection, "", 14, MUTED, false);
        vpnDetails.setGravity(android.view.Gravity.CENTER);
        gameNotice=label(protection,"",14,0xffffda90,true);
        gameNotice.setGravity(android.view.Gravity.CENTER);
        vpnButton = button(protection, "Aktifkan Anti-ADS", this::toggleVpn);
        vpnButton.setBackground(new android.graphics.drawable.RippleDrawable(
                ColorStateList.valueOf(0x55463726),glass(true,28),null));

        LinearLayout dashboard = card(layout);
        label(dashboard,"Statistik sesi",18,WHITE,true);
        LinearLayout topPair = horizontal(dashboard);
        blockedMetric = metric(topPair,"Diblokir lokal", GOLD);
        cachedMetric = metric(topPair,"Dari cache", WHITE);
        LinearLayout bottomPair = horizontal(dashboard);
        stats = metric(bottomPair,"Dijawab / masuk", WHITE);
        upstreamMetric = metric(bottomPair,"Ke resolver", WHITE);
        aliasStatus=label(dashboard,"",13,MUTED,false);

        LinearLayout settings=new LinearLayout(this);
        settings.setOrientation(LinearLayout.VERTICAL);
        layout.addView(settings,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout gaming = card(settings);
        
        Switch mode = new Switch(this);
        mode.setText("Mode Gaming"); mode.setTextSize(19); mode.setTypeface(Typeface.DEFAULT_BOLD);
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
        label(gaming,"Mode Gaming menunda pembaruan otomatis selama VPN aktif.",13,MUTED,false);

        LinearLayout filtering = card(settings);
        label(filtering,"Filter aplikasi",19,WHITE,true);
        whitelistStatus = label(filtering,"",14,MUTED,false);
        button(filtering,"Kelola pengecualian",this::chooseWhitelist);
        label(filtering,"Aplikasi yang dicentang melewati filter. Biarkan game tanpa centang.",12,MUTED,false);
        label(filtering,"Daftar pemblokiran",17,WHITE,true);
        blocklistStatus = label(filtering,"",14,MUTED,false);
        blocklistButton = button(filtering,"Perbarui daftar blokir",() -> refreshBlocklist(true));

        LinearLayout updates=card(settings);
        label(updates,"Update & bantuan",19,WHITE,true);
        updateStatus = label(updates,"Cek rilis otomatis tersedia di luar sesi gaming.",14,MUTED,false);
        checkButton = button(updates,"Cek update aplikasi",this::checkUpdate);
        updateButton = button(updates,"Unduh dan instal update",this::downloadUpdate);
        updateButton.setEnabled(false); updateButton.setVisibility(android.view.View.GONE);
        button(updates,"Buka rilis resmi di GitHub",()->{
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://github.com/kenzieradhika/anti-ADS/releases/latest")));
            } catch (ActivityNotFoundException e) {
                updateStatus.setText("Browser tidak tersedia.");
            }
        });
        button(updates,"Salin diagnostik VPN",this::copyDiagnostics);
        if (Build.VERSION.SDK_INT>=33) button(updates,"Izin notifikasi",this::requestNotifications);
        label(settings,"VPN tetap berjalan saat aplikasi diminimalkan. Untuk berhenti, gunakan tombol Nonaktifkan di notifikasi.",13,MUTED,false);
        android.widget.RadioGroup tabs=new android.widget.RadioGroup(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setBackground(glass(false,24));
        tabs.setPadding(dp(4),dp(4),dp(4),dp(4));
        LinearLayout.LayoutParams bar=new LinearLayout.LayoutParams(-1,-2);
        bar.topMargin=dp(12);
        layout.addView(tabs,1,bar);
        for (String title:new String[]{"Ringkasan","Pengaturan"}) {
            android.widget.RadioButton tab=new android.widget.RadioButton(this);
            tab.setId(android.view.View.generateViewId());
            tab.setButtonDrawable((android.graphics.drawable.Drawable)null);
            tab.setText(title);
            tab.setGravity(android.view.Gravity.CENTER);
            tab.setMinHeight(dp(48));
            tab.setTypeface(Typeface.create("sans-serif-medium",0));
            tab.setTextSize(14);
            tabs.addView(tab,new android.widget.RadioGroup.LayoutParams(0,-2,1));
        }
        tabs.setOnCheckedChangeListener((group,id)->{
            boolean home=group.getChildAt(0).getId()==id;
            for(int i=0;i<2;i++) {
                TextView tab=(TextView)group.getChildAt(i);
                boolean selected=tab.getId()==id;
                tab.setBackground(selected?glass(false,22):null);
                tab.setTextColor(selected?GOLD:MUTED);
            }
            protection.setVisibility(home?0:8);
            dashboard.setVisibility(home?0:8);
            settings.setVisibility(home?8:0);
        });
        tabs.check(tabs.getChildAt(state!=null && state.getBoolean("settings")?1:0).getId());
        settingsPanel=settings;
        UpdateJobService.schedule(this);
        updateBlocklistLabel();
        refreshVpn();
        if (!Preferences.deferBackgroundUpdates(this)) {
            refreshBlocklist(false);
            checkUpdate();
        }
    }

    private GradientDrawable glass(boolean primary,int radius) {
        GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                primary ? new int[]{0xfffff4df,GOLD,0xffcda979}
                        : new int[]{0x30fffaf0,0x0afffbee,0x18f8f2e5});
        g.setStroke(dp(1),primary?0x99ffffff:0x35fff9ee);
        g.setCornerRadius(dp(radius));
        return g;
    }

    private LinearLayout card(LinearLayout parent) {
        LinearLayout c=new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(glass(false,26));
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


        tile.setPadding(dp(10),dp(5),dp(8),dp(5));
        LinearLayout.LayoutParams cell=new LinearLayout.LayoutParams(0,-2,1);
        cell.setMargins(dp(3),dp(3),dp(3),dp(3));
        row.addView(tile,cell);
        TextView number=label(tile,"0",25,color,false);
        number.setTypeface(Typeface.create("sans-serif-medium",0));
        number.setFontFeatureSettings("tnum");
        label(tile,caption,13,MUTED,false).setPadding(0,0,0,dp(5));
        return number;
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

    private LinearLayout settingsPanel;
    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("settings",settingsPanel.getVisibility()==0);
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
        view.setPadding(0, dp(5), 0, dp(5));
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        parent.addView(view, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return view;
    }

    private Button button(LinearLayout parent, String text, Runnable action) {
        Button button = new Button(this);
        button.setText(text); button.setAllCaps(false);
        button.setBackgroundTintList(null);
        button.setStateListAnimator(null);
        button.setBackground(new android.graphics.drawable.RippleDrawable(
                ColorStateList.valueOf(0x33ffffff),glass(false,20),null));
        button.setTextColor(new ColorStateList(new int[][]{{-android.R.attr.state_enabled},{}},
                new int[]{0x88ccc7bc,vpnButton==null?0xff211b13:WHITE}));
        button.setPadding(dp(12),dp(10),dp(12),dp(10));
        button.setMinHeight(dp(50)); button.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin=dp(8); params.bottomMargin=dp(4); parent.addView(button, params);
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
        aliasStatus.setText("Termasuk "+DnsVpnService.aliases.get()+" blokir alias DNS. Statistik menghitung permintaan, bukan video.");
        shield.showActive(active);
        boolean excluded=active?DnsVpnService.hcrExcluded:Preferences.whitelist(this).contains(DnsVpnService.HCR);
        gameNotice.setVisibility(excluded?android.view.View.VISIBLE:android.view.View.GONE);
        if(excluded) gameNotice.setText("Hill Climb Racing 2 dikecualikan. Hapus centangnya lalu aktifkan ulang VPN.");
        status.setText(active ? "Proteksi DNS aktif" : starting || pendingStart ?
                "Mengaktifkan…" : "Proteksi nonaktif");
        status.setTextColor(active ? GOLD : WHITE);
        stats.setText(DnsVpnService.answered.get() + " / " + DnsVpnService.received.get());
        blockedMetric.setText(String.valueOf(DnsVpnService.blocked.get()));
        cachedMetric.setText(String.valueOf(DnsVpnService.cacheHits.get()));
        upstreamMetric.setText(String.valueOf(DnsVpnService.upstreamQueries.get()));
        if(!active) settingsDirty=false;
        boolean mode=Preferences.gaming(this);
        modeStatus.setText((mode?"Ringan · 2 pekerja DNS · 96 entri cache":"Standar · 3 pekerja DNS · 192 entri cache")+
                (active && (DnsVpnService.gamingMode!=mode || settingsDirty)?" • Aktifkan ulang VPN untuk menerapkan":""));
        whitelistStatus.setText(Preferences.whitelist(this).size()+" aplikasi dipilih"+
                (active?" • "+DnsVpnService.appliedWhitelist+" diterapkan":"")+
                (active && settingsDirty?" • Aktifkan ulang VPN":""));
        if(settingsPanel.getVisibility()==0) refreshMemory();
        if(!listDownloading) updateBlocklistLabel();
        String error = DnsVpnService.lastError;
        if (error.isEmpty() && !active && !starting && !pendingStart)
            error = DnsVpnService.savedError(this);
        vpnDetails.setText(error.isEmpty() ? (active ? DnsVpnService.phase.replace("Aktif – ","") : DnsVpnService.phase) : error);
        vpnButton.setEnabled(!starting && !pendingStart);
        vpnButton.setText(active ? "Nonaktifkan Anti-ADS" : "Aktifkan Anti-ADS");
    }

    private void copyDiagnostics() {
        String error = DnsVpnService.lastError;
        if (error.isEmpty()) error = DnsVpnService.savedError(this);
        String report = "Anti-ADS v3.2.1 | Android " + Build.VERSION.RELEASE +
                " (API " + Build.VERSION.SDK_INT + ") | " + Build.MANUFACTURER + " " +
                Build.MODEL + " | VPN: " + (DnsVpnService.running ? "aktif" : "nonaktif") +
                " | Fase: " + DnsVpnService.phase + " | Rute resolver: " +
                DnsVpnService.resolverRoute + " | DNS masuk: " +
                DnsVpnService.received.get() + " | DNS dijawab: " + DnsVpnService.answered.get() +
                " | Blokir lokal: " + DnsVpnService.blocked.get() + " | Dari cache: " + DnsVpnService.cacheHits.get() +
                " | Gaming: " + DnsVpnService.gamingMode + " | Whitelist: " + DnsVpnService.appliedWhitelist +
                " | Blokir alias: " + DnsVpnService.aliases.get() +
                " | Domain lokal: " + BlocklistStore.get(this).size() +
                " | HCR2 dikecualikan: " + (DnsVpnService.running ? DnsVpnService.hcrExcluded : "VPN mati") +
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
        } else if (request == INSTALL_PERMISSION) {
            if (getPackageManager().canRequestPackageInstalls()) installReady();
            else updateStatus.setText("Izin pemasangan belum diberikan. Tekan Unduh dan instal untuk mencoba lagi.");
        }
    }

    private void checkUpdate() {
        if (checking || downloading) return;
        checking = true; latest = null; readyVersion = -1;
        checkButton.setEnabled(false); updateButton.setEnabled(false); updateButton.setVisibility(android.view.View.GONE);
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
                    updateButton.setEnabled(release != null); updateButton.setVisibility(release==null?android.view.View.GONE:android.view.View.VISIBLE);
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
        try {
            startActivity(install);
            updateStatus.setText("Konfirmasi pembaruan di pemasang Android.");
        }
        catch (SecurityException e) { updateStatus.setText("Android menolak akses pemasang. Periksa izin instalasi Anti-ADS."); }
        catch (ActivityNotFoundException e) { updateStatus.setText("Pemasang APK tidak tersedia."); }
    }
}
