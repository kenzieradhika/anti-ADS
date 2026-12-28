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
        Preferences.load(this);
        if(getSharedPreferences("visual",0).getBoolean("system",false))
            theme=(getResources().getConfiguration().uiMode&48)==32?3:0;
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
        if(locked())conceal();

        LinearLayout header=horizontal(layout);
        header.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView brand=label(header,"Anti-ADS",27,WHITE,true);
        brand.setTypeface(Typeface.create("sans-serif",Typeface.BOLD),Typeface.BOLD);
        brand.setLetterSpacing(-0.03f);
        brand.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        TextView version=label(header,"v4.0",13,GOLD,true);
        version.setLayoutParams(new LinearLayout.LayoutParams(-2,-2));
        version.setBackground(glass(false,20));
        version.setPadding(dp(14),dp(7),dp(14),dp(7));
        LinearLayout protection = card(layout);
        mascot=new android.widget.ImageView(this);
        mascot.setImageResource(R.drawable.robot_off);
        mascot.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        protection.addView(mascot,new LinearLayout.LayoutParams(-1,dp(148)));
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
        button(dashboard,"Jeda atau lanjutkan",this::pauseMenu);
        button(dashboard,"Uji proteksi",this::protectionTest);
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
                    if(theme==choice && !getSharedPreferences("visual",0).getBoolean("system",false)) return;
                    if(starting||pendingStart||downloading){
                        Toast.makeText(this,"Tunggu proses selesai",Toast.LENGTH_SHORT).show();return;
                    }
                    getSharedPreferences("visual",0).edit().putInt("theme",choice).putBoolean("system",false).apply();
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
        button(appearance,"Ikuti tema sistem",()->{
            getSharedPreferences("visual",0).edit().putBoolean("system",true).apply();recreate();
        });
        LinearLayout logs=card(settings);
        label(logs,"Log iklan",19,WHITE,true);
        logCount=label(logs,"",14,MUTED,false);
        button(logs,"Lihat log",this::showLog);
        button(logs,"Ekspor CSV",this::exportLog);
        button(logs,"Ekspor JSON",()->pick(65,true,"application/json","Anti-ADS.json"));
        button(logs,"Statistik 7 hari",()->message("Blokir DNS",Monitor.chart(this)));
        button(logs,"Kelola domain dari log",this::logActions);
        LinearLayout gaming = card(settings);
        
        label(gaming,"Profil koneksi",19,WHITE,true);
        button(gaming,"Pilih mode",this::selectMode);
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
        Switch history=new Switch(this);
        history.setText("Simpan 10 diagnostik yang disalin");history.setTextColor(WHITE);history.setMinHeight(dp(48));
        history.setChecked(opts().getBoolean("history",false));history.setOnCheckedChangeListener((v,on)->{
            opts().edit().putBoolean("history",on).apply();
            if(!on)opts().edit().remove("reports").apply();
        });
        updates.addView(history);
        button(updates,"Riwayat diagnostik",()->message("Diagnostik tersimpan",opts().getString("reports","Kosong. Menonaktifkan riwayat menghapus salinan lokal.")));
        if (Build.VERSION.SDK_INT>=33) button(updates,"Izin notifikasi",this::requestNotifications);
        label(settings,"VPN tetap berjalan saat aplikasi diminimalkan. Untuk berhenti, gunakan tombol Nonaktifkan di notifikasi.",13,MUTED,false);
        LinearLayout security=new LinearLayout(this);
        security.setOrientation(LinearLayout.VERTICAL);
        layout.addView(security,new LinearLayout.LayoutParams(-1,-2));
        securityPanel=security;
        setupSecurity(security);
        executor.execute(()->ThreatFeed.load(this));
        android.widget.RadioGroup tabs=new android.widget.RadioGroup(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setBackground(glass(false,24));
        tabs.setPadding(dp(4),dp(4),dp(4),dp(4));
        LinearLayout.LayoutParams bar=new LinearLayout.LayoutParams(-1,-2);
        bar.setMargins(dp(16),dp(4),dp(16),dp(12));
        root.addView(tabs,bar);
        for (String title:new String[]{"Ringkasan","Keamanan","Pengaturan"}) {
            android.widget.RadioButton tab=new android.widget.RadioButton(this);
            tab.setId(android.view.View.generateViewId());
            tab.setButtonDrawable((android.graphics.drawable.Drawable)null);
            tab.setText(title);
            tab.setGravity(android.view.Gravity.CENTER);
            tab.setMinHeight(dp(48));
            tab.setTypeface(Typeface.create("sans-serif-medium",0));
            tab.setTextSize(12);
            tabs.addView(tab,new android.widget.RadioGroup.LayoutParams(0,-2,1));
        }
        tabs.setOnCheckedChangeListener((group,id)->{
            boolean home=group.getChildAt(0).getId()==id;
            for(int i=0;i<3;i++) {
                TextView tab=(TextView)group.getChildAt(i);
                boolean selected=tab.getId()==id;
                tab.setBackground(selected?glass(true,22):null);
                tab.setTextColor(selected?ink:MUTED);
                android.graphics.drawable.Drawable icon=getDrawable(i==0?R.drawable.nav_home:i==1?R.drawable.nav_safe:R.drawable.nav_settings).mutate();
                icon.setTint(selected?ink:MUTED);
                tab.setCompoundDrawablesWithIntrinsicBounds(null,icon,null,null);
            }
            protection.setVisibility(home?0:8);
            dashboard.setVisibility(home?0:8);
            settings.setVisibility(group.getChildAt(2).getId()==id?0:8);
            security.setVisibility(group.getChildAt(1).getId()==id?0:8);
            if(security.getVisibility()==0)refreshSecurity();
            scroll.scrollTo(0,0);
        });
        tabs.check(tabs.getChildAt(state==null?0:state.getInt("page",0)).getId());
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
                    recordChange("Pengecualian aplikasi · "+chosen.size());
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
        out.putInt("page",settingsPanel.getVisibility()==0?2:securityPanel.getVisibility()==0?1:0);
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
        if(locked()&&!unlocked)authenticate();
        if (pendingStart) handler.postDelayed(this::maybeStartVpn, 200);
        handler.removeCallbacks(refresh);
        handler.post(refresh);
    }

    @Override protected void onPause() {
        resumed = false;
        Monitor.clear();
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
        boolean sleeping=Policy.paused()||!(active||pendingStart||starting);
        int art=sleeping?R.drawable.robot_off:R.drawable.robot_on;
        if(!Integer.valueOf(art).equals(mascot.getTag())){
            mascot.setTag(art);mascot.setImageResource(art);
            vpnButton.setAlpha(0.7f);vpnButton.animate().alpha(1f).setDuration(160).start();
            mascot.setAlpha(0.55f);mascot.animate().alpha(1f).setDuration(180).start();
        }
        if(securityPanel.getVisibility()==0)refreshSecurity();
        boolean excluded=active?DnsVpnService.hcrExcluded:Preferences.whitelist(this).contains(DnsVpnService.HCR);
        gameNotice.setVisibility(excluded?android.view.View.VISIBLE:android.view.View.GONE);
        if(excluded) gameNotice.setText("Hill Climb Racing 2 dikecualikan. Hapus centangnya lalu aktifkan ulang VPN.");
        status.setText(active && Policy.paused()?"Jeda · "+(1+(Policy.pauseEnd-System.nanoTime())/60000000000L)+" menit":active ? "Proteksi DNS aktif" : starting || pendingStart ?
                "Mengaktifkan…" : "Proteksi nonaktif");
        status.setTextColor(theme==0?0xffffffff:active ? GOLD : WHITE);
        stats.setText(DnsVpnService.answered.get() + " / " + DnsVpnService.received.get());
        blockedMetric.setText(String.valueOf(DnsVpnService.blocked.get()));
        cachedMetric.setText(String.valueOf(DnsVpnService.cacheHits.get()));
        upstreamMetric.setText(String.valueOf(DnsVpnService.upstreamQueries.get()));
        if(!active) settingsDirty=false;
        boolean mode=Preferences.gaming(this);
        modeStatus.setText(Policy.MODES[Policy.live.mode]+" · "+(mode?"Ringan · 2 pekerja DNS · maks. 96 cache":"Standar · 3 pekerja DNS · maks. 192 cache")+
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
        String report = "Anti-ADS v4.0 | Android " + Build.VERSION.RELEASE +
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
        if(opts().getBoolean("history",false)){
            String[] lines=(java.time.LocalDateTime.now().withNano(0)+" · "+report+"\n\n"+opts().getString("reports","")).split("\n\n");
            opts().edit().putString("reports",String.join("\n\n",java.util.Arrays.copyOf(lines,Math.min(10,lines.length)))).apply();
        }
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
        awaitingExternal=false;
        if(request!=77&&locked()&&!unlocked){
            afterUnlock=()->handleResult(request,result,data);
            return;
        }
        handleResult(request,result,data);
    }
    private void handleResult(int request,int result,Intent data){
        if(request==77){authPending=false;if(result==RESULT_OK)unlock();else finish();return;}
        if(request>=61&&request<=65){
            if(result==RESULT_OK&&data!=null&&data.getData()!=null)document(request,data.getData());
            return;
        }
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
    private LinearLayout securityPanel;
    private TextView score,profile,lockLabel;
    private boolean unlocked,authPending,awaitingExternal;
    private Runnable afterUnlock;
    @Override public void startActivityForResult(Intent i,int request,Bundle options){
        if(request>=0)awaitingExternal=true;
        super.startActivityForResult(i,request,options);
    }
    private long scoreAt;
    private android.content.SharedPreferences opts(){return Preferences.store(this);}
    private boolean locked(){return opts().getBoolean("lock",false)&&Security.secure(this);}
    private void conceal(){
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        findViewById(android.R.id.content).setVisibility(4);
    }
    private void unlock(){unlocked=true;authPending=false;findViewById(android.R.id.content).setVisibility(0);if(afterUnlock!=null){Runnable r=afterUnlock;afterUnlock=null;r.run();}}
    @Override protected void onStop(){
        super.onStop();
        if(locked()&&!authPending){
            unlocked=false;conceal();
            if(!awaitingExternal && !isChangingConfigurations())finish();
        }
    }
    @SuppressWarnings("deprecation")
    private void authenticate(){
        if(authPending)return;
        authPending=true;conceal();
        if(Build.VERSION.SDK_INT>=29){
            new android.hardware.biometrics.BiometricPrompt.Builder(this).setTitle("Buka Anti-ADS")
                .setDeviceCredentialAllowed(true).build().authenticate(new android.os.CancellationSignal(),getMainExecutor(),
                    new android.hardware.biometrics.BiometricPrompt.AuthenticationCallback(){
                        @Override public void onAuthenticationSucceeded(android.hardware.biometrics.BiometricPrompt.AuthenticationResult r){unlock();}
                        @Override public void onAuthenticationError(int n,CharSequence t){authPending=false;finish();}
                    });
        }else{
            Intent i=getSystemService(android.app.KeyguardManager.class).createConfirmDeviceCredentialIntent("Buka Anti-ADS",null);
            if(i==null)finish();else startActivityForResult(i,77);
        }
    }
    private void message(String title,String body){
        if(isDestroyed()||isFinishing()||locked()&&!unlocked)return;
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(title).setMessage(body).setPositiveButton("Tutup",null).create();
        dialog.show();
    }
    private void task(String title,java.util.concurrent.Callable<String> job){
        Toast.makeText(this,"Memproses…",0).show();
        executor.execute(()->{
            try{
                String result=job.call();
                handler.post(()->{if(!isDestroyed()){scoreAt=0;message(title,result);}});
            }catch(Exception e){
                handler.post(()->message(title,"Proses gagal. "+(e instanceof java.io.IOException&&e.getMessage()!=null?e.getMessage():"Periksa file, izin, atau kata sandi.")));
            }
        });
    }
    private void setupSecurity(LinearLayout panel){
        LinearLayout summary=card(panel);
        label(summary,"Keamanan perangkat",20,WHITE,true);
        score=label(summary,"",14,MUTED,false);
        button(summary,"Audit izin & sumber aplikasi",()->task("Audit aplikasi",()->Security.audit(this)));
        button(summary,"Periksa APK lokal",()->pick(61,false,"*/*",""));
        button(summary,"Impor SHA-256 malware",()->pick(62,false,"text/*",""));
        label(summary,"Pilih daftar tepercaya, satu SHA-256 per baris. APK diperiksa lokal dan tidak dipasang.",13,MUTED,false);
        button(summary,"Periksa update sistem",()->open(new Intent("android.settings.SYSTEM_UPDATE_SETTINGS")));
        button(summary,"Buka keamanan Android",()->open(new Intent(Settings.ACTION_SECURITY_SETTINGS)));
        LinearLayout net=card(panel);
        label(net,"Filter & jaringan",19,WHITE,true);
        profile=label(net,"",14,MUTED,false);
        button(net,"Daftar anti-phishing",()->new AlertDialog.Builder(this).setTitle("Phishing Army")
            .setMessage(Policy.threats.length+" domain aktif. Unduh langsung dari phishing.army dan segarkan berkala. Penyedia melihat IP unduhan, tanpa riwayat DNS. Maksimal 250.000 domain. AdGuard tetap aktif di luar jeda dan pengecualian.")
            .setPositiveButton("Aktifkan & sinkron",(d,w)->{opts().edit().putBoolean("phishing",true).apply();task("Anti-phishing",()->ThreatFeed.refresh(this,true));})
            .setNegativeButton("Nonaktifkan",(d,w)->{opts().edit().putBoolean("phishing",false).apply();task("Anti-phishing",()->{ThreatFeed.disable(this);return "Daftar tambahan dihapus";});})
            .setNeutralButton("Tutup",null).show());
        button(net,"Pulihkan koneksi",()->new AlertDialog.Builder(this).setTitle("Matikan VPN untuk pemulihan?")
                .setMessage("Semua trafik kembali ke jaringan biasa. Aktifkan VPN lagi melalui Ringkasan.")
                .setPositiveButton("Matikan",(d,w)->{DnsVpnService.stopByUser(this);refreshVpn();})
                .setNegativeButton("Batal",null).show());
        button(net,"Pilih mode",this::selectMode);
        button(net,"Blokir & izinkan domain",()->rulesEditor(null,false));
        button(net,"Monitor DNS langsung",this::liveLog);
        button(net,"Uji proteksi & rute DNS",this::protectionTest);
        button(net,"Uji DNS lewat browser",()->new AlertDialog.Builder(this).setTitle("Buka dnsleaktest.com?")
            .setMessage("Situs eksternal melihat IP publik dan resolver browser. Pilih Standard test lalu periksa penyedia DNS. Hasil ini hanya berlaku untuk browser tersebut.")
            .setNegativeButton("Batal",null).setPositiveButton("Buka",(d,w)->open(new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.dnsleaktest.com/")))).show());
        button(net,"Riwayat aturan",()->message("Perubahan",opts().getString("changes","Belum ada perubahan.")));
        button(net,"Kembalikan daftar sebelumnya",()->task("Filter",()->BlocklistStore.rollback(this)));
        button(net,"Pulihkan filter bawaan",()->task("Filter",()->{BlocklistStore.reset(this);return "Daftar bawaan dipakai selama 24 jam. Aturan pribadi tetap ada.";}));
        Switch recover=new Switch(this);recover.setTextColor(WHITE);recover.setMinHeight(dp(52));
        recover.setText("Pulihkan VPN setelah restart");recover.setChecked(opts().getBoolean("recover",false));
        recover.setOnCheckedChangeListener((v,on)->opts().edit().putBoolean("recover",on).apply());net.addView(recover);
        label(net,"Hanya jika sebelumnya aktif. Android dapat membatasi pemulihan. Untuk akses cepat tambahkan ubin Anti-ADS di panel cepat.",13,MUTED,false);
        LinearLayout vault=card(panel);
        label(vault,"Privasi & pemulihan",19,WHITE,true);
        lockLabel=label(vault,"",14,MUTED,false);
        button(vault,"Ubah kunci aplikasi",()->{
            if(!Security.secure(this)){message("Kunci layar","Aktifkan PIN atau sandi perangkat terlebih dahulu.");return;}
            boolean on=!locked();
            opts().edit().putBoolean("lock",on).apply();scoreAt=0;
            if(on){unlocked=false;authenticate();}else getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        });
        button(vault,"Backup terenkripsi",()->pick(63,true,"application/octet-stream","Anti-ADS.backup"));
        button(vault,"Pulihkan konfigurasi",()->pick(64,false,"*/*",""));
        button(vault,"Panduan HP hilang",()->new AlertDialog.Builder(this).setTitle("Temukan perangkat")
            .setMessage("Kunci layar "+(Security.secure(this)?"aktif":"belum aktif")+". Di Setelan Google, aktifkan layanan pencarian perangkat. Coba akses dari perangkat tepercaya. Jika hilang, tandai sebagai hilang, hubungi operator untuk memblokir SIM dan periksa sesi akun.")
            .setPositiveButton("Cari perangkat",(d,w)->open(new Intent(Intent.ACTION_VIEW,Uri.parse("https://android.com/find"))))
            .setNeutralButton("Cek akun",(d,w)->open(new Intent(Intent.ACTION_VIEW,Uri.parse("https://myaccount.google.com/security-checkup"))))
            .setNegativeButton("Tutup",null).show());
    }
    private void open(Intent i){try{startActivity(i);}catch(Exception e){message("Tidak tersedia","Buka melalui setelan perangkat.");}}
    private void refreshSecurity(){
        long now=SystemClock.elapsedRealtime();
        if(scoreAt!=0&&now-scoreAt<5000)return;
        scoreAt=now;
        score.setText(Security.report(this));
        profile.setText(Policy.MODES[Policy.live.mode]+" · "+BlocklistStore.get(this).size()+" aturan dasar · "+opts().getStringSet("hashes",java.util.Collections.emptySet()).size()+" hash lokal");
        lockLabel.setText(locked()?"Terkunci saat ditinggalkan · PIN atau biometrik perangkat":"Kunci aplikasi nonaktif");
    }
    private void pick(int code,boolean create,String mime,String name){
        Intent i=new Intent(create?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(mime);
        if(create)i.putExtra(Intent.EXTRA_TITLE,name);
        try{startActivityForResult(i,code);}catch(Exception e){message("File","Pemilih file tidak tersedia.");}
    }
    private void document(int code,Uri uri){
        if(code==61)task("Hasil APK",()->Security.scan(this,uri));
        if(code==62)task("Daftar risiko",()->Security.hashes(this,uri));
        if(code==65)task("Log JSON",()->{Security.write(this,uri,BlockLog.json().getBytes("UTF-8"));return "Log disimpan.";});
        if(code!=63&&code!=64)return;
        android.widget.EditText password=new android.widget.EditText(this);
        password.setInputType(129);password.setHint("Minimal 12 karakter");
        new AlertDialog.Builder(this).setTitle(code==63?"Kunci backup":"Pulihkan backup")
          .setMessage(code==63?"Simpan sandi ini terpisah. Tanpa sandi, backup tidak bisa dibuka.":"Profil, aturan, tema, dan pengecualian akan diganti.")
          .setView(password).setNegativeButton("Batal",null).setPositiveButton("Lanjut",(d,w)->{
              char[] secret=password.getText().toString().toCharArray();password.setText("");
              if(secret.length<12){message("Sandi","Gunakan minimal 12 karakter.");return;}
              task("Konfigurasi",()->Security.backup(this,uri,code==64,secret));
          }).show();
    }
    private void selectMode(){
        new AlertDialog.Builder(this).setTitle("Mode proteksi")
            .setSingleChoiceItems(new String[]{"Normal · filter dasar","Gaming · cache ringan","Browsing · tambah anti-redirect","Agresif · redirect & tracker ekstra","Kustom · atur sendiri"},Policy.live.mode,(d,i)->{
                d.dismiss();
                if(i==4){rulesEditor(null,true);return;}
                opts().edit().putInt("mode",i).putBoolean("gaming",i==1).apply();
                recordChange("Mode "+Policy.MODES[i]);applyRules();
            }).setNegativeButton("Tutup",null).show();
    }
    private void recordChange(String detail){
        String s=java.time.LocalDateTime.now().withNano(0)+"  "+detail+"\n"+opts().getString("changes","");
        opts().edit().putString("changes",s.substring(0,Math.min(1600,s.length()))).apply();
    }
    private void applyRules(){
        Preferences.load(this);settingsDirty=DnsVpnService.running;scoreAt=0;refreshVpn();
        Toast.makeText(this,"Aturan diterapkan. Aktifkan ulang VPN untuk mengganti batas cache.",1).show();
    }
    private void rulesEditor(String domain,boolean custom){
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(20),0,dp(20),0);
        android.widget.EditText deny=new android.widget.EditText(this),allow=new android.widget.EditText(this);
        deny.setHint("Blokir · satu domain per baris");allow.setHint("Izinkan · satu domain per baris");
        deny.setText(opts().getString("deny",""));allow.setText(opts().getString("allow",""));
        Switch redirects=new Switch(this),tracking=new Switch(this);
        redirects.setText("Redirect & popunder");tracking.setText("Tracker tambahan");
        redirects.setChecked(opts().getBoolean("redirect",true));tracking.setChecked(opts().getBoolean("tracker",true));
        if(custom){box.addView(redirects);box.addView(tracking);}
        for(android.widget.EditText e:new android.widget.EditText[]{deny,allow}){e.setMaxLines(4);box.addView(e);}
        if(domain!=null){
            Button b=new Button(this);b.setText("Blokir "+domain);b.setOnClickListener(v->deny.append("\n"+domain));box.addView(b);
            Button a=new Button(this);a.setText("Izinkan "+domain);a.setOnClickListener(v->allow.append("\n"+domain));box.addView(a);
        }
        ScrollView sv=new ScrollView(this);sv.addView(box);
        new AlertDialog.Builder(this).setTitle(custom?"Filter kustom":"Aturan pribadi")
            .setMessage("Daftar izin melewati filter lokal dan memakai DNS AdGuard tanpa filter, termasuk subdomain. Hapus baris untuk membatalkan.")
            .setView(sv).setNegativeButton("Batal",null).setPositiveButton("Simpan",(d,w)->{
                int m=custom?4:Policy.live.mode;
                String b=deny.getText().toString().trim(),a=allow.getText().toString().trim();
                try{
                    new Policy(m,b,a,redirects.isChecked(),tracking.isChecked());
                    opts().edit().putInt("mode",m).putBoolean("gaming",m==1).putString("deny",b).putString("allow",a)
                        .putBoolean("redirect",redirects.isChecked()).putBoolean("tracker",tracking.isChecked()).apply();
                    recordChange("Aturan · "+Policy.set(b).size()+" blokir · "+Policy.set(a).size()+" izin");applyRules();
                }catch(IllegalArgumentException e){message("Aturan tidak valid",e.getMessage());}
            }).show();
    }
    private void pauseMenu(){
        if(!DnsVpnService.running){message("Jeda","Aktifkan VPN terlebih dahulu.");return;}
        new AlertDialog.Builder(this).setTitle("Jeda semua filter")
            .setItems(new String[]{"Lanjutkan sekarang","5 menit · tanpa filter","15 menit · tanpa filter","30 menit · tanpa filter"},(d,i)->{
                Policy.pauseEnd=i==0?0:System.nanoTime()+new int[]{0,5,15,30}[i]*60000000000L;
                QuickTile.changed(this);scoreAt=0;refreshVpn();
            }).show();
    }
    private void logActions(){
        String[] rules=BlockLog.rules();
        if(rules.length==0){message("Log","Belum ada blokir lokal.");return;}
        new AlertDialog.Builder(this).setTitle("Pilih aturan").setItems(rules,(d,i)->rulesEditor(rules[i],false)).show();
    }
    private void liveLog(){
        if(!DnsVpnService.running){message("Monitor","Aktifkan VPN terlebih dahulu.");return;}
        new AlertDialog.Builder(this).setTitle("Mulai monitor DNS?")
            .setMessage("Menampilkan hingga 50 nama domain dan UID jika tersedia, hanya saat dialog terbuka. Data ini tidak disimpan atau diekspor.")
            .setNegativeButton("Batal",null).setPositiveButton("Mulai",(d,w)->{
                android.widget.ListView list=new android.widget.ListView(this);
                AlertDialog live=new AlertDialog.Builder(this).setTitle("DNS langsung").setView(list).setPositiveButton("Tutup",null).create();
                live.show();Monitor.enabled=true;
                Runnable tick=new Runnable(){public void run(){
                    if(!Monitor.enabled||!live.isShowing()){live.dismiss();return;}
                    String[] rows=Monitor.rows();
                    list.setAdapter(new android.widget.ArrayAdapter<String>(MainActivity.this,android.R.layout.simple_list_item_1,
                        rows.length==0?new String[]{"Menunggu permintaan DNS…"}:rows));
                    handler.postDelayed(this,1500);
                }};
                live.setOnDismissListener(x->{Monitor.clear();handler.removeCallbacks(tick);});
                tick.run();
            }).show();
    }
    private void protectionTest(){
        if(!DnsVpnService.running||Policy.paused()){message("Uji proteksi","Aktifkan proteksi tanpa jeda.");return;}
        task("Uji proteksi",()->{
            DomainRules rules=BlocklistStore.get(this);
            boolean ads=rules.blocks("pagead2.googlesyndication.com"),pop=rules.blocks("popads.net");
            android.net.ConnectivityManager m=getSystemService(android.net.ConnectivityManager.class);
            boolean route=false;
            for(android.net.Network n:m.getAllNetworks()){
                android.net.LinkProperties p=m.getLinkProperties(n);
                if(p!=null)for(java.net.InetAddress ip:p.getDnsServers())if(ip.getHostAddress().equals("10.77.0.1"))route=true;
            }
            return "Uji aturan lokal\nIklan Google · "+(ads?"diblokir":"lolos")+"\nPopunder · "+(pop?"diblokir":"lolos")+
            "\nDNS VPN terdaftar · "+(route?"ya":"tidak terlihat")+"\nJawaban sesi · "+DnsVpnService.answered.get()+
            "\n\nPemeriksaan rute terbatas. DNS pribadi aplikasi dapat melewati filter. Gunakan uji browser untuk memeriksa resolver Chrome.";
        });
    }
}
