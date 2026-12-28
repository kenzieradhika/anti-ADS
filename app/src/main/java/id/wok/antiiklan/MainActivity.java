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
    private int BG,GOLD,WHITE,MUTED,ink,theme;
    private final String[] themes={"Biru Awan","Lavender","Lime Pop","Grafit"};
    private TextView logCount;
    private static final int EXPORT_LOG=14;
    private static final int VPN_PERMISSION = 11, INSTALL_PERMISSION = 12;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private android.widget.ImageView mascot;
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
        theme=getSharedPreferences("visual",0).getInt("theme",0);
        boolean dark=theme==3;
        BG=new int[]{0xffeef4ff,0xfff6f1ff,0xfffffced,0xff171614}[theme];
        GOLD=new int[]{0xff2054d6,0xff5942ba,0xff151512,0xffebc994}[theme];
        WHITE=dark?0xfffaf7ef:theme==2?0xff10100e:0xff141931;
        MUTED=dark?0xffc9c6bc:theme==2?0xff35352d:0xff48506b;
        ink=theme<2?0xffffffff:0xff191912;
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(dark?0:
                android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[][]{
            {0xffd8e7ff,BG,0xfffbfdff},{0xffb9b1ff,BG,0xffffd9cd},
            {0xffdafa35,BG,0xffffecf4},{0xff37332c,BG,0xff242422}}[theme]));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(16), dp(20), dp(16), dp(30));
        scroll.addView(layout);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);

        LinearLayout header=horizontal(layout);
        header.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView brand=label(header,"Anti-ADS",27,WHITE,true);
        brand.setTypeface(Typeface.create("sans-serif",Typeface.BOLD),Typeface.BOLD);
        brand.setLetterSpacing(-0.03f);
        brand.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        TextView version=label(header,"v3.3",13,GOLD,true);
        version.setLayoutParams(new LinearLayout.LayoutParams(-2,-2));
        version.setBackground(glass(false,20));
        version.setPadding(dp(14),dp(7),dp(14),dp(7));
        LinearLayout protection = card(layout);
        mascot=new android.widget.ImageView(this);
        mascot.setImageResource(R.drawable.sunny);
        mascot.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        protection.addView(mascot,new LinearLayout.LayoutParams(-1,dp(116)));
        if(theme==0) {
            GradientDrawable blue=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff416df2,0xff133fb8});
            blue.setCornerRadius(dp(28)); blue.setStroke(dp(1),0x88ffffff);
            protection.setBackground(blue);
        }
        status = label(protection, "Proteksi nonaktif", 23, WHITE, true);
        status.setGravity(android.view.Gravity.CENTER);
        vpnDetails = label(protection, "", 14, MUTED, false);
        if(theme==0) vpnDetails.setTextColor(0xffedf4ff);
        vpnDetails.setGravity(android.view.Gravity.CENTER);
        gameNotice=label(protection,"",14,theme==0||dark?0xffffda90:0xff952713,true);
        gameNotice.setGravity(android.view.Gravity.CENTER);
        vpnButton = button(protection, "Aktifkan Anti-ADS", this::toggleVpn);
        vpnButton.setBackground(new android.graphics.drawable.RippleDrawable(
                ColorStateList.valueOf(0x55463726),glass(true,28),null));

        if(theme==0) {
            vpnButton.setTextColor(GOLD);
            vpnButton.setBackground(new android.graphics.drawable.RippleDrawable(
                ColorStateList.valueOf(0x252054d6),glass(false,28),null));
        }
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
        LinearLayout appearance=card(settings);
        label(appearance,"Tema",19,WHITE,true);
        for(int row=0;row<2;row++) {
            LinearLayout choices=horizontal(appearance);
            for(int col=0;col<2;col++) {
                final int choice=row*2+col;
                Button swatch=button(choices,(theme==choice?"✓ ":"")+themes[choice],()->{
                    if(theme==choice) return;
                    if(starting||pendingStart||downloading){
                        Toast.makeText(this,"Tunggu proses selesai",Toast.LENGTH_SHORT).show();return;
                    }
                    getSharedPreferences("visual",0).edit().putInt("theme",choice).apply();
                    recreate();
                });
                swatch.setTextSize(13);
                swatch.setTextColor(choice==2?0xff141412:0xffffffff);
                GradientDrawable chip=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[][]{
                    {0xff3165e8,0xff163bac},{0xff8463d1,0xff49329b},{0xffe6ff57,0xffcdef20},{0xff51483d,0xff171613}}[choice]);
                chip.setCornerRadius(dp(choice==2?12:22));
                chip.setStroke(dp(theme==choice?2:1),choice==2?0xff141412:0x66ffffff);
                swatch.setBackground(chip);
                LinearLayout.LayoutParams cell=new LinearLayout.LayoutParams(0,-2,1);
                cell.setMargins(dp(3),dp(4),dp(3),dp(4));
                swatch.setLayoutParams(cell);
            }
        }
        LinearLayout logs=card(settings);
        label(logs,"Log iklan",19,WHITE,true);
        logCount=label(logs,"",14,MUTED,false);
        button(logs,"Lihat log",this::showLog);
        button(logs,"Ekspor CSV",this::exportLog);
        LinearLayout gaming = card(settings);
        
        Switch mode = new Switch(this);
        mode.setText("Mode Gaming"); mode.setTextSize(19); mode.setTypeface(Typeface.DEFAULT_BOLD);
        mode.setTextColor(WHITE);
        int[][] states={{android.R.attr.state_checked},{}};
        mode.setThumbTintList(new ColorStateList(states,new int[]{GOLD,0xff93949c}));
        mode.setTrackTintList(new ColorStateList(states,new int[]{(GOLD&0xffffff)|0x66000000,0x44888888}));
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
        bar.setMargins(dp(16),dp(4),dp(16),dp(12));
        root.addView(tabs,bar);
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
                tab.setBackground(selected?glass(true,22):null);
                tab.setTextColor(selected?ink:MUTED);
                android.graphics.drawable.Drawable icon=getDrawable(i==0?R.drawable.nav_home:R.drawable.nav_settings).mutate();
                icon.setTint(selected?ink:MUTED);
                tab.setCompoundDrawablesWithIntrinsicBounds(null,icon,null,null);
            }
            protection.setVisibility(home?0:8);
            dashboard.setVisibility(home?0:8);
            settings.setVisibility(home?8:0);
            scroll.scrollTo(0,0);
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
        int[][] accents={{0xff356bf4,0xff1741c3},{0xff7758cd,0xff4933a9},{0xffebff59,0xffcefa19},{0xfffff4df,0xffcda979}};
        int[][] panes={{0xfaffffff,0xdbe9f2ff},{0xf8ffffff,0xd4fff7ff},{0xfffffff6,0xfffffdf1},{0x30fffaf0,0x18f8f2e5}};
        GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,primary?accents[theme]:panes[theme]);
        g.setStroke(dp(theme==2?2:1),theme==2?0xff191918:theme==3?0x35fff9ee:primary?0x55ffffff:0x256878af);
        g.setCornerRadius(dp(theme==2?14:radius));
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
                new int[]{MUTED,vpnButton==null?ink:WHITE}));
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
        mascot.setAlpha(active?1f:0.76f);
        boolean excluded=active?DnsVpnService.hcrExcluded:Preferences.whitelist(this).contains(DnsVpnService.HCR);
        gameNotice.setVisibility(excluded?android.view.View.VISIBLE:android.view.View.GONE);
        if(excluded) gameNotice.setText("Hill Climb Racing 2 dikecualikan. Hapus centangnya lalu aktifkan ulang VPN.");
        status.setText(active ? "Proteksi DNS aktif" : starting || pendingStart ?
                "Mengaktifkan…" : "Proteksi nonaktif");
        status.setTextColor(theme==0?0xffffffff:active ? GOLD : WHITE);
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
        if(settingsPanel.getVisibility()==0) {
            refreshMemory();
            logCount.setText(BlockLog.size()+" / 100 blokir lokal terbaru · Hanya di memori sampai proses berakhir.");
        }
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
        String report = "Anti-ADS v3.3 | Android " + Build.VERSION.RELEASE +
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
            DnsVpnService.stopByUser(this);
            refreshVpn();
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
        if(request==EXPORT_LOG) {
            if(result==RESULT_OK && data!=null && data.getData()!=null) saveLog(data.getData());
            return;
        }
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

    private void showLog() {
        String snapshot=BlockLog.render(false);
        new AlertDialog.Builder(this).setTitle("Log blokir lokal")
            .setMessage(snapshot.isEmpty()?"Belum ada permintaan yang diblokir lokal.":snapshot)
            .setPositiveButton("Tutup",null)
            .setNeutralButton("Ekspor CSV",(d,w)->exportLog())
            .setNegativeButton("Hapus",(d,w)->new AlertDialog.Builder(this)
                .setMessage("Hapus semua entri log dari memori?")
                .setNegativeButton("Batal",null)
                .setPositiveButton("Hapus",(dialog,which)->{BlockLog.clear();refreshVpn();}).show()).show();
    }

    private void exportLog() {
        if(BlockLog.size()==0){Toast.makeText(this,"Log masih kosong",Toast.LENGTH_SHORT).show();return;}
        try {
            startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("text/csv")
                .putExtra(Intent.EXTRA_TITLE,"Anti-ADS-"+System.currentTimeMillis()+".csv"),EXPORT_LOG);
        } catch(ActivityNotFoundException e) {
            Toast.makeText(this,"Pemilih file tidak tersedia",Toast.LENGTH_LONG).show();
        }
    }

    private void saveLog(Uri uri) {
        String csv=BlockLog.render(true);
        android.content.Context app=getApplicationContext();
        new Thread(()->{
            try(java.io.OutputStream os=app.getContentResolver().openOutputStream(uri,"wt")) {
                if(os==null) throw new java.io.IOException();
                os.write(csv.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            } catch(Exception e) {
                handler.post(()->Toast.makeText(app,"Gagal menyimpan log",Toast.LENGTH_LONG).show());
                return;
            }
            handler.post(()->Toast.makeText(app,"Log CSV disimpan",Toast.LENGTH_SHORT).show());
        },"csv-export").start();
    }
}
