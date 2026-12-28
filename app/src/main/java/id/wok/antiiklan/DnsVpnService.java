package id.wok.antiiklan;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.VpnService;
import android.os.Build;
import android.os.SystemClock;
import android.content.pm.PackageManager;
import android.os.ParcelFileDescriptor;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructPollfd;
import android.util.Log;

import java.io.FileDescriptor;
import java.io.IOException;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Splits only a synthetic IPv4 UDP DNS route through the VPN.
 * Only this app UID is excluded from the VPN by Android, so its resolver
 * never enters its own tunnel. DNS transport remains TLS-encrypted.
 */
public final class DnsVpnService extends VpnService {
    static final String STOP = "id.wok.antiiklan.STOP";
    static volatile boolean running = false;
    static volatile String lastError = "";
    static volatile String phase = "Menunggu aktivasi";
    static volatile String resolverRoute = "Belum disiapkan";
    static final AtomicLong answered = new AtomicLong();
    static final AtomicLong received = new AtomicLong();
    static final AtomicLong aliases = new AtomicLong();
    static final AtomicLong blocked = new AtomicLong();
    static final AtomicLong cacheHits = new AtomicLong();
    static final AtomicLong upstreamQueries = new AtomicLong();
    static volatile boolean gamingMode = true;
    static final String HCR = "com.fingersoft.hcr2";
    static volatile boolean hcrExcluded;
    static volatile int appliedWhitelist = 0;
    static volatile int cacheEntries = 0;
    private static final int NOTIFICATION = 100;
    private static final String CHANNEL = "dns_vpn";
    private static final String PREFS = "vpn_diagnostics";
    private final AtomicInteger consecutiveFailures = new AtomicInteger();
    private final AtomicBoolean failed = new AtomicBoolean(false);
    private final Object outputLock = new Object();
    private volatile boolean stopped;
    private ParcelFileDescriptor tun, signal;
    private static volatile DnsVpnService activeService;

    static void stopByUser(Context context) {
        context.getSharedPreferences(PREFS,MODE_PRIVATE).edit().putBoolean("userStopped",true).apply();
        DnsVpnService service=activeService;
        if(service!=null) service.stopNow();
        else context.stopService(new Intent(context,DnsVpnService.class));
    }

    private void stopNow() {
        getSharedPreferences(PREFS,MODE_PRIVATE).edit().putBoolean("userStopped",true).apply();
        phase="Dihentikan pengguna";
        releaseResources();
        stopSelf();
    }
    private volatile FileDescriptor tunnelFd;
    private Thread readerThread;
    private ThreadPoolExecutor pool;
    private DnsUpstream upstream;
    private final DnsUpstream plainPolicy=new DnsUpstream(true);
    private long checkedRam;
    private boolean screenOn=true;
    private void trimAdaptive(){
        long now=SystemClock.elapsedRealtime();
        if(checkedRam!=0 && now-checkedRam<30000)return;
        checkedRam=now;
        android.app.ActivityManager.MemoryInfo info=new android.app.ActivityManager.MemoryInfo();
        getSystemService(android.app.ActivityManager.class).getMemoryInfo(info);
        boolean screen=getSystemService(android.os.PowerManager.class).isInteractive();
        screenOn=screen;
        cache.resize(info.lowMemory?8:!screen?24:gamingMode?96:192);
    }
    private DnsCache cache;

    static void recordError(Context context, String message) {
        lastError = message;
        phase = "Gagal";
        context.getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString("last_error", message).apply();
        Log.e("AntiADS", message);
    }

    static String savedError(Context context) {
        return context.getSharedPreferences(PREFS, MODE_PRIVATE).getString("last_error", "");
    }

    static void clearError(Context context) {
        lastError = "";
        context.getSharedPreferences(PREFS, MODE_PRIVATE).edit().remove("last_error").apply();
    }

    static String detail(Throwable error) {
        String message = error.getMessage();
        if (message == null) message = "";
        // Avoid excessive text and never log queried DNS names.
        message = message.replace('\n', ' ').replace('\r', ' ');
        if (message.length() > 220) message = message.substring(0, 220);
        return error.getClass().getSimpleName() + (message.isEmpty() ? "" : ": " + message);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && STOP.equals(intent.getAction())) {
            stopNow();
            return START_NOT_STICKY;
        }
        if(intent==null && getSharedPreferences(PREFS,MODE_PRIVATE).getBoolean("userStopped",false)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (readerThread != null) return running ? START_STICKY : START_NOT_STICKY;
        stopped = false;
        failed.set(false);
        clearError(this);
        phase = "Memulai layanan";
        answered.set(0);
        received.set(0);
        Monitor.redirects.set(0); blocked.set(0); aliases.set(0);
        cacheHits.set(0);
        upstreamQueries.set(0);
        cacheEntries = 0;
        gamingMode = Preferences.gaming(this);
        appliedWhitelist = 0; hcrExcluded = false;
        consecutiveFailures.set(0);
        resolverRoute = "Menyiapkan pengecualian UID sendiri";
        try {
            Notification notification = notification();
            phase = "Memulai foreground service";
            if (Build.VERSION.SDK_INT >= 34)
                startForeground(NOTIFICATION, notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED);
            else if (Build.VERSION.SDK_INT >= 29)
                // On Android 10–13 do not pass the manifest's newer Android 14 type.
                startForeground(NOTIFICATION, notification, 0);
            else startForeground(NOTIFICATION, notification);

            phase = "Memeriksa izin VPN";
            if (VpnService.prepare(this) != null)
                throw new SecurityException("Persetujuan VPN belum diberikan atau dicabut.");

            phase = "Membuat interface VPN";
            // Same-subnet resolver is more compatible on older/OEM Android systems.
            // No 0.0.0.0/0 or ::/0 route: the rest of the connection is untouched.
            // Explicitly exclude only Anti ADS itself. Android routes this UID
            // outside its own VPN, including every DNS and updater socket.
            // This avoids OEM failures from protect(Socket) on a new socket.
            Builder builder = new Builder().setSession("Anti ADS DNS")
                    .setMtu(1500)
                    .addAddress("10.77.0.2", 24)
                    .addDnsServer("10.77.0.1")
                    .addRoute("10.77.0.1", 32)
                    .addDisallowedApplication(getPackageName())
                    .allowFamily(OsConstants.AF_INET6)
                    .setBlocking(false);
            for (String pkg : Preferences.whitelist(this)) {
                if (getPackageName().equals(pkg)) continue;
                try { builder.addDisallowedApplication(pkg); appliedWhitelist++; if(HCR.equals(pkg)) hcrExcluded=true; }
                catch (PackageManager.NameNotFoundException ignored) { /* uninstalled app */ }
            }
            tun = builder.establish();
            if (tun == null) throw new IOException("Android mengembalikan interface VPN null.");

            phase = "Menyiapkan resolver DNS";
            // This is reached only if exclusion and establish() both succeed.
            resolverRoute = "UID Anti ADS di luar VPN (Android app exclusion)";
            tunnelFd = tun.getFileDescriptor();
            Preferences.load(this);
            BlocklistStore.get(this);
            int workers = gamingMode ? 2 : 3;
            cache = new DnsCache(gamingMode ? 96 : 192);
            upstream = new DnsUpstream();
            pool = new ThreadPoolExecutor(workers, workers, 15, TimeUnit.SECONDS,
                    new ArrayBlockingQueue<>(gamingMode ? 32 : 64));
            pool.allowCoreThreadTimeOut(true);
            if(Preferences.store(this).getBoolean("phishing",false))pool.execute(()->ThreatFeed.load(this));
            ParcelFileDescriptor[] wake=ParcelFileDescriptor.createPipe();
            signal=wake[1];
            running = true;
            QuickTile.changed(this);
            activeService=this;
            getSharedPreferences(PREFS,MODE_PRIVATE).edit().putBoolean("userStopped",false).apply();
            phase = "Aktif – menunggu trafik DNS";
            readerThread = new Thread(()->readLoop(wake[0]), "anti-ads-tun");
            readerThread.start();
        } catch (Exception e) {
            failAndStop(phase + " — " + detail(e));
        }
        return running ? START_STICKY : START_NOT_STICKY;
    }

    private Notification notification() {
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL,
                "Proteksi DNS", NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, DnsVpnService.class).setAction(STOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_lock_lock)
                .setContentTitle("Anti ADS")
                .setContentText("DNS lokal melalui AdGuard")
                .setContentIntent(open)
                .addAction(new Notification.Action.Builder(
                        android.R.drawable.ic_menu_close_clear_cancel, "Nonaktifkan", stop).build())
                .setOngoing(true).build();
    }

    private void readLoop(ParcelFileDescriptor wake) {
        byte[] buffer = new byte[32768];
        FileDescriptor fd = tunnelFd;
        StructPollfd poll = new StructPollfd();
        poll.fd = fd;
        poll.events = (short)OsConstants.POLLIN;
        StructPollfd quit=new StructPollfd();
        quit.fd=wake.getFileDescriptor();
        quit.events=(short)OsConstants.POLLIN;
        StructPollfd[] pollFds = {poll,quit};
        try {
            while (!stopped) {
                poll.revents = 0;
                try {
                    if (Os.poll(pollFds, screenOn?(gamingMode?12000:6000):45000) == 0) {
                        if (upstream != null) upstream.trimIdle();
                        plainPolicy.trimIdle();
                        trimAdaptive();
                        continue;
                    }
                    if (stopped || quit.revents!=0) break;
                    if ((poll.revents & (OsConstants.POLLERR | OsConstants.POLLHUP | OsConstants.POLLNVAL)) != 0)
                        throw new IOException("Interface TUN ditutup. revents=" + poll.revents);
                    if ((poll.revents & OsConstants.POLLIN) == 0) continue;
                    int n = Os.read(fd, buffer, 0, buffer.length);
                    if (n <= 0) continue;
                    DnsPacket packet = DnsPacket.parse(buffer, n);
                    if (packet == null) continue;
                    received.incrementAndGet();
                    // Local block decisions and cache hits need no networking worker.
                    trimAdaptive();
                    String name=packet.domain();
                    Monitor.inspect(this,packet,name);
                    boolean bypass=Policy.paused()||Policy.live.permitted(name);
                    String rule=bypass?null:BlocklistStore.get(this).match(name);
                    if (rule!=null) {
                        if (write(packet, packet.blockedReply())) {
                            Monitor.record(this,rule,false);
                            blocked.incrementAndGet();
                            answered.incrementAndGet();
                        }
                        continue;
                    }
                    byte[] cached = bypass?null:cache.get(packet.query,SystemClock.elapsedRealtime());
                    cacheEntries = cache.size();
                    if (cached != null) {
                        if (denyAlias(packet,cached)) continue;
                        if (write(packet,cached)) {
                            cacheHits.incrementAndGet();
                            answered.incrementAndGet();
                        }
                        continue;
                    }
                    try {
                        pool.execute(() -> resolve(packet,bypass));
                    } catch (RejectedExecutionException full) {
                        write(packet, packet.replyError(false));
                    }
                } catch (ErrnoException e) {
                    if (e.errno != OsConstants.EAGAIN && e.errno != OsConstants.EINTR) throw e;
                }
            }
        } catch (Exception e) {
            if (!stopped) failAndStop("Membaca interface VPN — " + detail(e));
        } finally {
            try {wake.close();} catch(IOException ignored) {}
            if (!stopped) failAndStop("Loop VPN berhenti secara tidak terduga.");
        }
    }

    private boolean denyAlias(DnsPacket packet,byte[] response) {
        String rule=DnsPacket.aliasRule(response,BlocklistStore.get(this));
        if (rule==null) return false;
        if (write(packet,packet.blockedReply())) {
            Monitor.record(this,rule,true);
            aliases.incrementAndGet();
            blocked.incrementAndGet();
            answered.incrementAndGet();
        }
        return true;
    }

    private void resolve(DnsPacket packet,boolean bypass) {
        if (stopped) return;
        try {
            upstreamQueries.incrementAndGet();
            DnsUpstream chosen=bypass?plainPolicy:upstream;
            byte[] response = chosen.resolve(packet);
            if (stopped) return;
            consecutiveFailures.set(0);
            if(bypass){
                if(write(packet,response))answered.incrementAndGet();
                return;
            }
            if (denyAlias(packet,response)) return;
            cache.put(packet.query,response,SystemClock.elapsedRealtime());
            cacheEntries = cache.size();
            phase = "Aktif – DNS melalui " + upstream.transportName();
            if (write(packet, response)) answered.incrementAndGet();
        } catch (Exception e) {
            if (stopped) return;
            write(packet, packet.replyError(false));
            phase = "Aktif – mencoba koneksi DNS alternatif";
            if (consecutiveFailures.incrementAndGet() >= 5) {
                Recovery.retry(this);
                failAndStop("Resolver AdGuard tidak terjangkau melalui TLS/HTTPS — " +
                        detail(e) + ". VPN dimatikan agar koneksi pulih.");
            }
        }
    }

    private boolean write(DnsPacket packet, byte[] response) {
        synchronized (outputLock) {
            FileDescriptor fd = tunnelFd;
            if (stopped || fd == null) return false;
            byte[] bytes = packet.toIpReply(response);
            try {
                int n = Os.write(fd, bytes, 0, bytes.length);
                if (n != bytes.length) throw new IOException("Balasan TUN tidak lengkap");
                return true;
            } catch (ErrnoException e) {
                if (!stopped && e.errno != OsConstants.EAGAIN && e.errno != OsConstants.EINTR)
                    failAndStop("Menulis interface VPN — " + detail(e));
            } catch (IOException e) {
                if (!stopped) failAndStop("Menulis interface VPN — " + detail(e));
            }
            return false;
        }
    }

    private void failAndStop(String message) {
        if (stopped) return;
        if (failed.compareAndSet(false, true)) recordError(this, message);
        stopped = true;
        new android.os.Handler(getMainLooper()).post(()->{releaseResources();stopSelf();});
    }

    @Override public void onRevoke() {
        failAndStop("Izin VPN dicabut Android atau VPN lain menggantikannya.");
        super.onRevoke();
    }

    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level == android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
                level == android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
                level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            if (cache != null) cache.clear();
            cacheEntries = 0;
            if (upstream != null) upstream.trimIdle();
                        plainPolicy.trimIdle();
        }
    }

    private boolean released;
    private void releaseResources() {
        if(released) return;
        released=true;
        stopped=true;
        if(activeService==this) {activeService=null; running=false;}
        try { if(signal!=null) signal.close(); } catch(IOException ignored) {}
        synchronized(outputLock) {
            tunnelFd=null;
            try { if(tun!=null) tun.close(); } catch(IOException ignored) {}
        }
        if(readerThread!=null) readerThread.interrupt();
        if(pool!=null) pool.shutdownNow();
        if(cache!=null) cache.clear();
        cacheEntries=0;
        stopForeground(STOP_FOREGROUND_REMOVE);
        Monitor.flush(this);
        Policy.pauseEnd=0;
        QuickTile.changed(this);
        new Thread(()->{plainPolicy.close();if(upstream!=null)upstream.close();},"dns-close").start();
    }

    @Override public void onDestroy() {
        if(!released && !failed.get() && lastError.isEmpty()) phase="Dihentikan";
        releaseResources();
        super.onDestroy();
    }
}
