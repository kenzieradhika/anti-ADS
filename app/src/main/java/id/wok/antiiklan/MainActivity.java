package id.wok.antiiklan;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityManager;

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
        routes=new android.widget.FrameLayout(this);
        mainRoot=root;routes.addView(root,new android.widget.FrameLayout.LayoutParams(-1,-1));
        setContentView(routes);
        if(locked())conceal();

        LinearLayout header=horizontal(layout);
        header.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView brand=label(header,"Anti-ADS",27,WHITE,true);
        brand.setTypeface(Typeface.create("sans-serif",Typeface.BOLD),Typeface.BOLD);
        brand.setLetterSpacing(-0.03f);
        brand.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        TextView version=label(header,"v4.1",13,GOLD,true);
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
        label(settings,"Pengaturan",23,WHITE,true);
        LinearLayout appearance=card(screen(settings,"Tampilan","Tema dan warna aplikasi",R.drawable.ic_paint));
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
        LinearLayout logs=card(screen(settings,"Log & statistik","Riwayat blokir, grafik, CSV dan JSON",R.drawable.ic_graph));
        label(logs,"Log iklan",19,WHITE,true);
        logCount=label(logs,"",14,MUTED,false);
        button(logs,"Lihat log",this::showLog);
        button(logs,"Ekspor CSV",this::exportLog);
        button(logs,"Ekspor JSON",()->pick(65,true,"application/json","Anti-ADS.json"));
        button(logs,"Statistik 7 hari",()->message("Blokir DNS",Monitor.chart(this)));
        button(logs,"Kelola domain dari log",this::logActions);
        LinearLayout gaming = card(screen(settings,"Mode & memori","Profil DNS dan pemakaian RAM",R.drawable.ic_speed));
        
        label(gaming,"Profil koneksi",19,WHITE,true);
        button(gaming,"Pilih mode",this::selectMode);
        modeStatus = label(gaming,"",14,MUTED,false);
        label(gaming,"RAM perangkat",16,WHITE,true);
        memoryStatus = label(gaming,"Memeriksa RAM…",14,MUTED,false);
        label(gaming,"Mode Gaming menunda pembaruan otomatis selama VPN aktif.",13,MUTED,false);

        LinearLayout filtering = card(screen(settings,"Filter aplikasi","Pengecualian dan daftar blokir",R.drawable.ic_filter));
        label(filtering,"Filter aplikasi",19,WHITE,true);
        whitelistStatus = label(filtering,"",14,MUTED,false);
        button(filtering,"Kelola pengecualian",this::chooseWhitelist);
        label(filtering,"Aplikasi yang dicentang melewati filter. Biarkan game tanpa centang.",12,MUTED,false);
        label(filtering,"Daftar pemblokiran",17,WHITE,true);
        blocklistStatus = label(filtering,"",14,MUTED,false);
        blocklistButton = button(filtering,"Perbarui daftar blokir",() -> refreshBlocklist(true));

        LinearLayout updates=card(screen(settings,"Pembaruan","Versi aplikasi dan rilis resmi",R.drawable.ic_update));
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
        LinearLayout support=card(screen(settings,"Diagnostik","Laporan VPN dan izin notifikasi",R.drawable.ic_report));
        button(support,"Salin diagnostik VPN",this::copyDiagnostics);
        Switch history=new Switch(this);
        history.setText("Simpan 10 diagnostik yang disalin");history.setTextColor(WHITE);history.setMinHeight(dp(48));
        history.setChecked(opts().getBoolean("history",false));history.setOnCheckedChangeListener((v,on)->{
            opts().edit().putBoolean("history",on).apply();
            if(!on)opts().edit().remove("reports").apply();
        });
        styleControl(history);support.addView(history);
        button(support,"Riwayat diagnostik",()->message("Diagnostik tersimpan",opts().getString("reports","Kosong. Menonaktifkan riwayat menghapus salinan lokal.")));
        if (Build.VERSION.SDK_INT>=33) button(support,"Izin notifikasi",this::requestNotifications);
        label(support,"VPN tetap berjalan saat aplikasi diminimalkan. Untuk berhenti, gunakan tombol Nonaktifkan di notifikasi.",13,MUTED,false);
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
            if(security.getVisibility()==0){refreshSecurity();updateSmart();}
            scroll.scrollTo(0,0);
        });
        tabs.check(tabs.getChildAt(state==null?0:state.getInt("page",0)).getId());
        settingsPanel=settings;
        if(state!=null)navigate(state.getString("route"));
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
        c.setBackground(glass(false,18));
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
        new Prompt().setTitle("Aplikasi yang melewati VPN")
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
        out.putString("route",currentPage);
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
                ColorStateList.valueOf(0x227783a4),glass(false,12),null));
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
        if(securityPanel.getVisibility()==0||SMART.equals(currentPage))updateSmart();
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
        String report = "Anti-ADS v4.1 | Mesin: "+(RustIndex.loaded?"Rust":"Java")+" | Smart Redirect: "+Policy.live.redirect+" | Android " + Build.VERSION.RELEASE +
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
        new Prompt().setTitle("Log blokir lokal")
            .setMessage(snapshot.isEmpty()?"Belum ada permintaan yang diblokir lokal.":snapshot)
            .setPositiveButton("Tutup",null)
            .setNeutralButton("Ekspor CSV",(d,w)->exportLog())
            .setNegativeButton("Hapus",(d,w)->new Prompt()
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
        android.app.Dialog dialog=new Prompt().setTitle(title).setMessage(body).setPositiveButton("Tutup",null).create();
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
        label(panel,"Keamanan",23,WHITE,true);
        smartPage(panel);
        LinearLayout summary=card(screen(panel,"Keamanan perangkat","Skor, izin dan patch Android",R.drawable.nav_safe));
        label(summary,"Keamanan perangkat",20,WHITE,true);
        score=label(summary,"",14,MUTED,false);
        button(summary,"Audit izin & sumber aplikasi",()->task("Audit aplikasi",()->Security.audit(this)));
        LinearLayout scanner=card(screen(panel,"Pemindai APK","Izin dan sidik jari SHA-256",R.drawable.ic_scan));
        button(scanner,"Periksa APK lokal",()->pick(61,false,"*/*",""));
        button(scanner,"Impor SHA-256 malware",()->pick(62,false,"text/*",""));
        label(scanner,"Pilih daftar tepercaya, satu SHA-256 per baris. APK diperiksa lokal dan tidak dipasang.",13,MUTED,false);
        button(summary,"Periksa update sistem",()->open(new Intent("android.settings.SYSTEM_UPDATE_SETTINGS")));
        button(summary,"Buka keamanan Android",()->open(new Intent(Settings.ACTION_SECURITY_SETTINGS)));
        LinearLayout net=card(screen(panel,"Filter & aturan","Anti-phishing dan aturan pribadi",R.drawable.ic_filter));
        label(net,"Filter & jaringan",19,WHITE,true);
        profile=label(net,"",14,MUTED,false);
        button(net,"Daftar anti-phishing",()->new Prompt().setTitle("Phishing Army")
            .setMessage(Policy.threats.length+" domain aktif. Unduh langsung dari phishing.army dan segarkan berkala. Penyedia melihat IP unduhan, tanpa riwayat DNS. Maksimal 250.000 domain. AdGuard tetap aktif di luar jeda dan pengecualian.")
            .setPositiveButton("Aktifkan & sinkron",(d,w)->{opts().edit().putBoolean("phishing",true).apply();task("Anti-phishing",()->ThreatFeed.refresh(this,true));})
            .setNegativeButton("Nonaktifkan",(d,w)->{opts().edit().putBoolean("phishing",false).apply();task("Anti-phishing",()->{ThreatFeed.disable(this);return "Daftar tambahan dihapus";});})
            .setNeutralButton("Tutup",null).show());
        LinearLayout network=card(screen(panel,"Koneksi VPN","Uji DNS, monitor dan pemulihan",R.drawable.ic_wifi));
        button(network,"Pulihkan koneksi",()->new Prompt().setTitle("Matikan VPN untuk pemulihan?")
                .setMessage("Semua trafik kembali ke jaringan biasa. Aktifkan VPN lagi melalui Ringkasan.")
                .setPositiveButton("Matikan",(d,w)->{DnsVpnService.stopByUser(this);refreshVpn();})
                .setNegativeButton("Batal",null).show());
        button(net,"Pilih mode",this::selectMode);
        button(net,"Blokir & izinkan domain",()->rulesEditor(null,false));
        button(network,"Monitor DNS langsung",this::liveLog);
        button(network,"Uji proteksi & rute DNS",this::protectionTest);
        button(network,"Uji DNS lewat browser",()->new Prompt().setTitle("Buka dnsleaktest.com?")
            .setMessage("Situs eksternal melihat IP publik dan resolver browser. Pilih Standard test lalu periksa penyedia DNS. Hasil ini hanya berlaku untuk browser tersebut.")
            .setNegativeButton("Batal",null).setPositiveButton("Buka",(d,w)->open(new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.dnsleaktest.com/")))).show());
        button(net,"Riwayat aturan",()->message("Perubahan",opts().getString("changes","Belum ada perubahan.")));
        button(net,"Kembalikan daftar sebelumnya",()->task("Filter",()->BlocklistStore.rollback(this)));
        button(net,"Pulihkan filter bawaan",()->task("Filter",()->{BlocklistStore.reset(this);return "Daftar bawaan dipakai selama 24 jam. Aturan pribadi tetap ada.";}));
        Switch recover=new Switch(this);recover.setTextColor(WHITE);recover.setMinHeight(dp(52));
        recover.setText("Pulihkan VPN setelah restart");recover.setChecked(opts().getBoolean("recover",false));
        recover.setOnCheckedChangeListener((v,on)->opts().edit().putBoolean("recover",on).apply());styleControl(recover);network.addView(recover);
        label(network,"Hanya jika sebelumnya aktif. Android dapat membatasi pemulihan. Untuk akses cepat tambahkan ubin Anti-ADS di panel cepat.",13,MUTED,false);
        enginePage(panel);
        LinearLayout vault=card(screen(panel,"Privasi & backup","Kunci aplikasi, cadangan dan HP hilang",R.drawable.ic_lock));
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
        button(vault,"Panduan HP hilang",()->new Prompt().setTitle("Temukan perangkat")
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
        new Prompt().setTitle(code==63?"Kunci backup":"Pulihkan backup")
          .setMessage(code==63?"Simpan sandi ini terpisah. Tanpa sandi, backup tidak bisa dibuka.":"Profil, aturan, tema, dan pengecualian akan diganti.")
          .setView(password).setNegativeButton("Batal",null).setPositiveButton("Lanjut",(d,w)->{
              char[] secret=password.getText().toString().toCharArray();password.setText("");
              if(secret.length<12){message("Sandi","Gunakan minimal 12 karakter.");return;}
              task("Konfigurasi",()->Security.backup(this,uri,code==64,secret));
          }).show();
    }
    private void selectMode(){
        new Prompt().setTitle("Mode proteksi")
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
        if(custom){redirects.setText("Redirect saat otomatis");box.addView(redirects);box.addView(tracking);}
        for(android.widget.EditText e:new android.widget.EditText[]{deny,allow}){e.setMaxLines(4);box.addView(e);}
        if(domain!=null){
            Button b=new Button(this);b.setText("Blokir "+domain);b.setOnClickListener(v->deny.append("\n"+domain));box.addView(b);
            Button a=new Button(this);a.setText("Izinkan "+domain);a.setOnClickListener(v->allow.append("\n"+domain));box.addView(a);
        }
        ScrollView sv=new ScrollView(this);sv.addView(box);
        new Prompt().setTitle(custom?"Filter kustom":"Aturan pribadi")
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
        new Prompt().setTitle("Jeda semua filter")
            .setItems(new String[]{"Lanjutkan sekarang","5 menit · tanpa filter","15 menit · tanpa filter","30 menit · tanpa filter"},(d,i)->{
                Policy.pauseEnd=i==0?0:System.nanoTime()+new int[]{0,5,15,30}[i]*60000000000L;
                QuickTile.changed(this);scoreAt=0;refreshVpn();
            }).show();
    }
    private void logActions(){
        String[] rules=BlockLog.rules();
        if(rules.length==0){message("Log","Belum ada blokir lokal.");return;}
        new Prompt().setTitle("Pilih aturan").setItems(rules,(d,i)->rulesEditor(rules[i],false)).show();
    }
    private void liveLog(){
        if(!DnsVpnService.running){message("Monitor","Aktifkan VPN terlebih dahulu.");return;}
        new Prompt().setTitle("Mulai monitor DNS?")
            .setMessage("Menampilkan hingga 50 nama domain dan UID jika tersedia, hanya saat dialog terbuka. Data ini tidak disimpan atau diekspor.")
            .setNegativeButton("Batal",null).setPositiveButton("Mulai",(d,w)->{
                android.widget.ListView list=new android.widget.ListView(this);
                android.app.Dialog live=new Prompt().setTitle("DNS langsung").setView(list).setPositiveButton("Tutup",null).create();
                live.show();Monitor.enabled=true;
                Runnable tick=new Runnable(){public void run(){
                    if(!Monitor.enabled||!live.isShowing()){live.dismiss();return;}
                    String[] rows=Monitor.rows();
                    list.setAdapter(new android.widget.ArrayAdapter<String>(new android.view.ContextThemeWrapper(MainActivity.this,theme==3?android.R.style.Theme_Material:android.R.style.Theme_Material_Light),android.R.layout.simple_list_item_1,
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
    private final java.util.Map<String,LinearLayout> pages=new java.util.LinkedHashMap<>();
    private android.widget.FrameLayout routes;
    private LinearLayout mainRoot;
    private String currentPage;
    private TextView redirectInfo,redirectSummary,engineSummary;
    private Switch redirectToggle;
    private boolean updatingToggle;
    private static final String SMART="Smart Redirect";
    private static final String ENGINE="Mesin DNS";
    private LinearLayout screen(LinearLayout menu,String name,String hint,int icon){
        LinearLayout row=new LinearLayout(this);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14),dp(13),dp(12),dp(13));
        row.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x236a86d0),glass(false,14),null));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=dp(10); menu.addView(row,lp);
        android.widget.ImageView image=new android.widget.ImageView(this);
        image.setImageResource(icon); image.setColorFilter(GOLD);
        image.setBackground(solid((GOLD&0xffffff)|0x16000000,11));
        image.setPadding(dp(9),dp(9),dp(9),dp(9));
        row.addView(image,new LinearLayout.LayoutParams(dp(40),dp(40)));
        LinearLayout body=new LinearLayout(this);
        body.setPadding(dp(12),0,dp(6),0); body.setOrientation(LinearLayout.VERTICAL);
        row.addView(body,new LinearLayout.LayoutParams(0,-2,1));
        label(body,name,16,WHITE,true).setPadding(0,0,0,dp(3));
        TextView caption=label(body,hint,13,MUTED,false);caption.setPadding(0,0,0,0);
        if(name.equals(SMART))redirectSummary=caption;
        if(name.equals(ENGINE))engineSummary=caption;
        TextView arrow=new TextView(this);arrow.setText("›");arrow.setTextSize(26);arrow.setTextColor(MUTED);
        row.addView(arrow);row.setFocusable(true);row.setOnClickListener(v->navigate(name));
        LinearLayout page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);
        pages.put(name,page);
        return page;
    }
    private GradientDrawable solid(int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
    }
    private void navigate(String name){
        LinearLayout page=pages.get(name);
        if(page==null||currentPage!=null)return;
        currentPage=name;
        LinearLayout frame=new LinearLayout(this);frame.setOrientation(LinearLayout.VERTICAL);
        frame.setBackground(mainRoot.getBackground().getConstantState().newDrawable());
        LinearLayout top=horizontal(frame);
        top.setGravity(android.view.Gravity.CENTER_VERTICAL);top.setPadding(dp(12),dp(12),dp(16),dp(8));
        TextView back=new TextView(this);back.setText("‹");back.setGravity(android.view.Gravity.CENTER);
        back.setTextSize(29);back.setTextColor(GOLD);back.setContentDescription("Kembali");
        back.setFocusable(true);back.setBackground(glass(false,14));back.setOnClickListener(v->closePage());
        top.addView(back,new LinearLayout.LayoutParams(dp(48),dp(48)));
        TextView title=label(top,name,21,WHITE,true);
        title.setPadding(dp(14),0,0,0);title.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        title.setAccessibilityHeading(true);
        ScrollView sc=new ScrollView(this);
        sc.setPadding(dp(16),0,dp(16),dp(28));sc.setClipToPadding(false);
        sc.addView(page);frame.addView(sc,new LinearLayout.LayoutParams(-1,0,1));
        mainRoot.setVisibility(8);routes.addView(frame,new android.widget.FrameLayout.LayoutParams(-1,-1));
        frame.setAccessibilityPaneTitle(name);
        scoreAt=0;refreshVpn();
    }
    private void closePage(){
        if(currentPage==null)return;
        LinearLayout p=pages.get(currentPage);
        ((ViewGroup)p.getParent()).removeView(p);
        routes.removeViewAt(1);mainRoot.setVisibility(0);currentPage=null;
    }
    @Override public void onBackPressed(){
        if(currentPage!=null)closePage();else super.onBackPressed();
    }
    private void smartPage(LinearLayout menu){
        LinearLayout page=screen(menu,SMART,"",R.drawable.ic_route);
        LinearLayout box=card(page);
        redirectToggle=new Switch(this);
        redirectToggle.setText("Filter pengalihan iklan");
        styleControl(redirectToggle);
        box.addView(redirectToggle,new LinearLayout.LayoutParams(-1,-2));
        redirectInfo=label(box,"",14,MUTED,false);
        redirectToggle.setOnCheckedChangeListener((v,on)->{
            if(updatingToggle)return;
            opts().edit().putInt("smart",on?1:0).apply();
            recordChange("Smart Redirect · "+(on?"aktif":"nonaktif"));
            Preferences.load(this);refreshVpn();
        });
        button(box,"Ikuti mode proteksi",()->{
            opts().edit().remove("smart").apply();recordChange("Smart Redirect · otomatis");
            Preferences.load(this);refreshVpn();
        });
        LinearLayout check=card(page);
        label(check,"Periksa domain",17,WHITE,true);
        label(check,"Hanya memeriksa aturan lokal. Tidak membuka situs atau mengirim alamat.",13,MUTED,false);
        android.widget.EditText domain=new android.widget.EditText(this);
        domain.setHint("Contoh: popads.net");domain.setSingleLine(true);styleControl(domain);
        check.addView(domain,new LinearLayout.LayoutParams(-1,-2));
        TextView verdict=label(check,"",14,WHITE,true);
        button(check,"Periksa",()->{
            String d=domain.getText().toString().trim().toLowerCase(java.util.Locale.ROOT);
            if(!DomainRules.valid(d)){verdict.setText("Masukkan nama domain tanpa https:// atau path.");return;}
            String match=BlocklistStore.get(this).match(d);
            verdict.setText(Policy.live.permitted(d)?"Dikecualikan dari filter":match==null?"Tidak cocok dengan aturan lokal":"Cocok · "+match+" · "+Policy.category(match));
        });
        button(check,"Daftar domain redirect",()->message(SMART,Policy.POP.replace(" ","\n")));
        button(check,"Edit aturan pribadi",()->rulesEditor(null,false));
        label(page,"Pemblokiran bekerja pada domain tujuan DNS. Tombol palsu, tab baru atau pengalihan di domain yang sama masih bisa muncul. Daftar izin dan pengecualian aplikasi tetap berlaku.",14,MUTED,false);
    }
    private void updateSmart(){
        boolean on=Policy.live.redirect;
        String state=!on?"Nonaktif":!DnsVpnService.running?"Siap · VPN mati":Policy.paused()?"Dijeda":"Aktif";
        String how=opts().contains("smart")?"Manual":"Otomatis";
        updatingToggle=true;redirectToggle.setChecked(on);updatingToggle=false;
        redirectSummary.setText(state+"  ·  "+Policy.pops.size()+" domain");
        redirectInfo.setText(how+" · "+Policy.MODES[Policy.live.mode]+"\n"+state+" · "+Monitor.redirects.get()+" kecocokan sesi ini\n\nManual berlaku untuk semua mode. Otomatis mengikuti Browsing, Agresif, atau pilihan Kustom.");
        engineSummary.setText(RustIndex.loaded?"Rust aktif · pencocokan domain":"Java aktif · mode cadangan");
    }
    private void enginePage(LinearLayout menu){
        LinearLayout box=card(screen(menu,ENGINE,"",R.drawable.ic_chip));
        label(box,RustIndex.loaded?"Rust aktif":"Java aktif",22,GOLD,true);
        label(box,(RustIndex.loaded?"Pemeriksaan JNI berhasil. Rust mencocokkan domain dan subdomain dasar serta aturan tambahan.":"Pustaka native tidak tersedia atau gagal diperiksa. Filter berjalan dengan Java.")+
                "\n\nJava menangani layanan VPN, izin, daftar izin dan koneksi DNS.\n\nABI perangkat · "+Build.SUPPORTED_ABIS[0],15,MUTED,false);
        button(box,"Uji pencocokan Rust",()->{
            if(!RustIndex.loaded){message(ENGINE,"Java sedang digunakan.");return;}
            RustIndex test=new RustIndex(Policy.pops);
            boolean ok=test.find("cdn.popads.net")==4&&test.find("notpopads.net")==-1;
            if(!ok)RustIndex.loaded=false;
            updateSmart();message(ENGINE,ok?"Lulus · subdomain diblokir dan batas nama dikenali.":"Uji gagal. Beralih ke Java.");
        });
    }
    private void styleControl(android.view.View v){
        if(v instanceof ViewGroup){
            ViewGroup group=(ViewGroup)v;
            for(int i=0;i<group.getChildCount();i++)styleControl(group.getChildAt(i));
        }
        if(v instanceof TextView){
            TextView t=(TextView)v;t.setTextColor(WHITE);t.setHintTextColor(MUTED);
            t.setMinHeight(dp(48));t.setTextSize(15);
            if(v instanceof Switch){
                int[][] states={{android.R.attr.state_checked},{}};
                ((Switch)t).setThumbTintList(new ColorStateList(states,new int[]{GOLD,0xff91939c}));
                ((Switch)t).setTrackTintList(new ColorStateList(states,new int[]{(GOLD&0xffffff)|0x55000000,0x44888888}));
                ((Switch)t).setSwitchPadding(dp(12));
            }else if(v instanceof android.widget.EditText||v instanceof Button){
                t.setBackgroundTintList(null);t.setBackground(glass(false,12));t.setAllCaps(false);
                t.setPadding(dp(12),dp(10),dp(12),dp(10));
            }
        }
    }
    private final class Prompt {
        String title,body; android.view.View custom;
        CharSequence[] items;
        boolean[] checks;
        int selected=-1;
        android.content.DialogInterface.OnClickListener choose;
        android.content.DialogInterface.OnMultiChoiceClickListener multi;
        String[] names=new String[3];
        android.content.DialogInterface.OnClickListener[] events=new android.content.DialogInterface.OnClickListener[3];
        Prompt setTitle(String s){title=s;return this;}
        Prompt setMessage(String s){body=s;return this;}
        Prompt setView(android.view.View v){custom=v;return this;}
        Prompt setItems(CharSequence[] a,android.content.DialogInterface.OnClickListener e){items=a;choose=e;return this;}
        Prompt setSingleChoiceItems(CharSequence[] a,int i,android.content.DialogInterface.OnClickListener e){selected=i;return setItems(a,e);}
        Prompt setMultiChoiceItems(CharSequence[] a,boolean[] flags,android.content.DialogInterface.OnMultiChoiceClickListener e){
            items=a;checks=flags;multi=e;return this;
        }
        Prompt setPositiveButton(String s,android.content.DialogInterface.OnClickListener e){names[0]=s;events[0]=e;return this;}
        Prompt setNegativeButton(String s,android.content.DialogInterface.OnClickListener e){names[1]=s;events[1]=e;return this;}
        Prompt setNeutralButton(String s,android.content.DialogInterface.OnClickListener e){names[2]=s;events[2]=e;return this;}
        void show(){create().show();}
        android.app.Dialog create(){
            android.app.Dialog dialog=new android.app.Dialog(MainActivity.this);
            dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
            android.view.Window win=dialog.getWindow();
            win.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
            win.setDimAmount(0.52f);
            if(locked())win.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
            int width=Math.min(dp(440),getResources().getDisplayMetrics().widthPixels-dp(32));
            int maxH=(int)(getResources().getDisplayMetrics().heightPixels*0.82);
            LinearLayout pane=new LinearLayout(MainActivity.this){
                @Override protected void onMeasure(int w,int h){
                    super.onMeasure(w,MeasureSpec.makeMeasureSpec(Math.min(maxH,MeasureSpec.getSize(h)),MeasureSpec.AT_MOST));
                }
            };
            pane.setOrientation(LinearLayout.VERTICAL);
            GradientDrawable surface=solid(theme==3?0xff262520:theme==2?0xfffffdf1:theme==1?0xfffaf6ff:0xfff7faff,22);
            surface.setStroke(dp(theme==2?2:1),theme==2?WHITE:0x55ffffff);
            pane.setBackground(surface);pane.setPadding(dp(18),dp(16),dp(18),dp(14));
            TextView heading=label(pane,title==null?"Konfirmasi":title,20,WHITE,true);
            heading.setAccessibilityHeading(true);
            ScrollView scroll=new ScrollView(MainActivity.this);
            LinearLayout content=new LinearLayout(MainActivity.this);content.setOrientation(LinearLayout.VERTICAL);
            scroll.addView(content);pane.addView(scroll,new LinearLayout.LayoutParams(-1,-2,1));
            if(body!=null){
                TextView text=label(content,body,15,MUTED,false);
                text.setLineSpacing(dp(3),1);text.setTextIsSelectable(true);
            }
            if(items!=null){
                android.widget.ListView list=new android.widget.ListView(MainActivity.this);
                list.setDivider(new android.graphics.drawable.ColorDrawable(0x20888888));list.setDividerHeight(dp(1));
                list.setAdapter(new android.widget.BaseAdapter(){
                    public int getCount(){return items.length;}
                    public Object getItem(int i){return items[i];}
                    public long getItemId(int i){return i;}
                    public android.view.View getView(int i,android.view.View old,ViewGroup parent){
                        TextView t=old==null?new TextView(MainActivity.this):(TextView)old;
                        boolean on=checks!=null?checks[i]:selected==i;
                        t.setText((on?"✓   ":checks!=null?"○   ":"")+items[i]);t.setTextSize(15);
                        t.setTextColor(on?GOLD:WHITE);t.setPadding(dp(10),dp(14),dp(10),dp(14));
                        t.setMinHeight(dp(50));t.setBackground(on?solid((GOLD&0xffffff)|0x18000000,10):null);
                        return t;
                    }
                });
                list.setOnItemClickListener((p,v,i,id)->{
                    if(checks!=null){checks[i]=!checks[i];multi.onClick(dialog,i,checks[i]);list.invalidateViews();}
                    else{dialog.dismiss();choose.onClick(dialog,i);}
                });
                pane.removeView(scroll);pane.addView(list,new LinearLayout.LayoutParams(-1,-2,1));
            }
            if(custom instanceof android.widget.ListView){
                pane.removeView(scroll);
                pane.addView(custom,new LinearLayout.LayoutParams(-1,dp(350),1));
            }else if(custom!=null){
                if(custom instanceof ScrollView){
                    ScrollView container=(ScrollView)custom;
                    custom=container.getChildAt(0);container.removeView(custom);custom.setPadding(0,0,0,0);
                }
                styleControl(custom);content.addView(custom,new LinearLayout.LayoutParams(-1,-2));
            }
            for(int i:new int[]{0,2,1}){
                if(names[i]==null)continue;
                final int k=i;
                Button action=button(pane,names[i],()->{dialog.dismiss();if(events[k]!=null)events[k].onClick(dialog,-1-k);});
                action.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x336f8090),glass(k==0,14),null));
                action.setTextColor(k==0?ink:WHITE);
                action.setMinHeight(dp(46));
            }
            dialog.setContentView(pane);win.setLayout(width,-2);
            win.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            return dialog;
        }
    }
}
