package id.wok.antiiklan;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.VpnService;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.system.OsConstants;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * A local VPN which routes only the synthetic resolver to the TUN interface.
 * DNS is sent to AdGuard over certificate-validated TLS; other IP traffic
 * is not forwarded through this service. UDP DNS is supported.
 */
public final class DnsVpnService extends VpnService {
    static final String STOP = "id.wok.antiiklan.STOP";
    static volatile boolean running = false;
    static volatile String lastError = "";
    static final AtomicLong answered = new AtomicLong();
    private static final int NOTIFICATION = 100;
    private static final String CHANNEL = "dns_vpn";
    private static final String TLS_HOST = "dns.adguard-dns.com";
    private static final String[] UPSTREAM = {
            "94.140.14.14", "94.140.15.15", "2a10:50c0::ad1:ff", "2a10:50c0::ad2:ff"
    };
    private final AtomicInteger consecutiveFailures = new AtomicInteger();
    private final Object outputLock = new Object();
    private volatile boolean stopped;
    private ParcelFileDescriptor tun;
    private FileInputStream reader;
    private FileOutputStream writer;
    private Thread readerThread;
    private ThreadPoolExecutor pool;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (readerThread != null) return START_NOT_STICKY;
        stopped = false;
        lastError = "";
        answered.set(0);
        consecutiveFailures.set(0);
        try {
            Notification notification = notification();
            if (Build.VERSION.SDK_INT >= 34)
                startForeground(NOTIFICATION, notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED);
            else startForeground(NOTIFICATION, notification);
            // No default route: only requests addressed to this virtual DNS are captured.
            tun = new Builder().setSession("Anti ADS DNS")
                    .setMtu(1500)
                    .addAddress("10.77.0.2", 32)
                    .addDnsServer("10.77.0.1")
                    .addRoute("10.77.0.1", 32)
                    .allowFamily(OsConstants.AF_INET6)
                    .setBlocking(true)
                    .establish();
            if (tun == null) throw new IOException("Izin VPN belum tersedia.");
            reader = new FileInputStream(tun.getFileDescriptor());
            writer = new FileOutputStream(tun.getFileDescriptor());
            pool = new ThreadPoolExecutor(4, 4, 20, TimeUnit.SECONDS,
                    new ArrayBlockingQueue<>(64));
            running = true;
            readerThread = new Thread(this::readLoop, "anti-ads-tun");
            readerThread.start();
        } catch (Exception e) {
            failAndStop("VPN gagal dimulai. Periksa izin VPN atau VPN lain.");
        }
        return START_NOT_STICKY;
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
                .setContentTitle("Anti ADS aktif")
                .setContentText("DNS melalui AdGuard • ketuk untuk membuka")
                .setContentIntent(open)
                .addAction(new Notification.Action.Builder(null, "Nonaktifkan", stop).build())
                .setOngoing(true).build();
    }

    private void readLoop() {
        byte[] buffer = new byte[32768];
        try {
            while (!stopped) {
                int n = reader.read(buffer);
                if (n < 0) break;
                if (n == 0) continue;
                DnsPacket packet = DnsPacket.parse(buffer, n);
                if (packet == null) continue;
                try {
                    pool.execute(() -> resolve(packet));
                } catch (RejectedExecutionException full) {
                    write(packet, packet.replyError(false));
                }
            }
        } catch (IOException e) {
            if (!stopped) failAndStop("Tunnel DNS terputus.");
        } finally {
            if (!stopped) failAndStop("Tunnel DNS berhenti.");
        }
    }

    private void resolve(DnsPacket packet) {
        byte[] response = null;
        for (String address : UPSTREAM) {
            if (stopped || Thread.currentThread().isInterrupted()) return;
            try {
                byte[] candidate = queryTls(address, packet.query);
                if (packet.matches(candidate)) { response = candidate; break; }
            } catch (IOException ignored) {
                // Retry only with the same trusted resolver provider.
            }
        }
        if (response == null) {
            write(packet, packet.replyError(false));
            if (consecutiveFailures.incrementAndGet() >= 5)
                failAndStop("DNS AdGuard tidak terjangkau. VPN dinonaktifkan agar koneksi pulih.");
        } else {
            consecutiveFailures.set(0);
            answered.incrementAndGet();
            write(packet, response);
        }
    }

    private byte[] queryTls(String address, byte[] query) throws IOException {
        try (Socket raw = new Socket()) {
            // Protect against a routing loop; TLS still verifies the DNS hostname.
            if (!protect(raw)) throw new IOException("Failed to protect DNS socket");
            raw.connect(new InetSocketAddress(address, 853), 2500);
            raw.setSoTimeout(3500);
            SSLSocketFactory factory = (SSLSocketFactory) SSLSocketFactory.getDefault();
            try (SSLSocket tls = (SSLSocket) factory.createSocket(raw, TLS_HOST, 853, true)) {
                SSLParameters params = tls.getSSLParameters();
                params.setEndpointIdentificationAlgorithm("HTTPS");
                tls.setSSLParameters(params);
                tls.startHandshake();
                DataOutputStream out = new DataOutputStream(tls.getOutputStream());
                out.writeShort(query.length);
                out.write(query);
                out.flush();
                DataInputStream in = new DataInputStream(tls.getInputStream());
                int length = in.readUnsignedShort();
                if (length < 12) throw new IOException("Invalid DNS reply");
                byte[] reply = new byte[length];
                in.readFully(reply);
                return reply;
            }
        }
    }

    private void write(DnsPacket packet, byte[] response) {
        synchronized (outputLock) {
            if (stopped || writer == null) return;
            try {
                writer.write(packet.toIpReply(response));
            } catch (IOException e) {
                if (!stopped) failAndStop("Tidak dapat mengirim balasan DNS.");
            }
        }
    }

    private void failAndStop(String message) {
        lastError = message;
        running = false;
        stopSelf();
    }

    @Override public void onRevoke() {
        lastError = "Izin VPN dicabut.";
        stopSelf();
        super.onRevoke();
    }

    @Override public void onDestroy() {
        stopped = true; running = false;
        if (pool != null) pool.shutdownNow();
        // Closing the descriptor releases a blocked TUN reader.
        try { if (reader != null) reader.close(); } catch (IOException ignored) {}
        synchronized (outputLock) {
            try { if (writer != null) writer.close(); } catch (IOException ignored) {}
            writer = null;
        }
        try { if (tun != null) tun.close(); } catch (IOException ignored) {}
        if (readerThread != null) readerThread.interrupt();
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
}
