package id.wok.antiiklan;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/** Encrypted DNS on the VPN-excluded app UID, no system DNS lookup or plaintext fallback.
 * Construct only after DnsVpnService successfully establishes its self-exclusion. */
final class DnsUpstream {
    private String HOST = "dns.adguard-dns.com";
    private String[] IPS = {"94.140.14.14", "94.140.15.15",
            "2a10:50c0::ad1:ff", "2a10:50c0::ad2:ff"};
    DnsUpstream() {}
    DnsUpstream(boolean unfiltered){if(unfiltered){HOST="unfiltered.adguard-dns.com"; IPS=new String[]{"94.140.14.140","94.140.14.141"};}}
    private volatile boolean httpsPreferred;
    private volatile int preferredIp;
    private boolean closed;
    private final ArrayDeque<Connection> idle = new ArrayDeque<>();
    private final Set<Socket> sockets = new HashSet<>();
    private static final long IDLE_NS = 12_000_000_000L;

    private final class Connection implements AutoCloseable {
        final String ip;
        final Socket raw;
        final SSLSocket tls;
        final DataInputStream in;
        final DataOutputStream out;
        long idleSince;
        Connection(String ip,Socket raw,SSLSocket tls) throws IOException {
            this.ip=ip; this.raw=raw; this.tls=tls;
            this.in=new DataInputStream(tls.getInputStream());
            this.out=new DataOutputStream(tls.getOutputStream());
        }
        @Override public void close() {
            synchronized (DnsUpstream.this) { sockets.remove(raw); }
            closeSocket(raw);
            closeSocket(tls);
        }
    }

    private static void closeSocket(Socket socket) {
        try { socket.close(); } catch (IOException ignored) {}
    }

    synchronized void trimIdle() {
        long now=System.nanoTime();
        Iterator<Connection> it=idle.iterator();
        while(it.hasNext()) {
            Connection c=it.next();
            if(now-c.idleSince>=IDLE_NS) { it.remove(); c.close(); }
        }
    }

    synchronized void close() {
        closed=true;
        for(Socket s:sockets) closeSocket(s);
        sockets.clear();
        idle.clear();
    }

    private Connection open(String ip,int port) throws IOException {
        Socket raw=new Socket();
        synchronized(this) {
            if(closed) { closeSocket(raw); throw new IOException("Resolver dihentikan"); }
            sockets.add(raw);
        }
        try {
            raw.connect(new InetSocketAddress(ip,port),2200);
            raw.setSoTimeout(3500);
            SSLSocketFactory factory=(SSLSocketFactory)SSLSocketFactory.getDefault();
            SSLSocket tls=(SSLSocket)factory.createSocket(raw, HOST, port, true);
            SSLParameters parameters=tls.getSSLParameters();
            parameters.setEndpointIdentificationAlgorithm("HTTPS");
            tls.setSSLParameters(parameters);
            tls.startHandshake();
            return new Connection(ip,raw,tls);
        } catch (IOException | RuntimeException e) {
            synchronized(this){sockets.remove(raw);}
            closeSocket(raw);
            throw e;
        }
    }

    private synchronized Connection borrow(String ip) {
        trimIdle();
        Iterator<Connection> it=idle.iterator();
        while(it.hasNext()) {
            Connection c=it.next();
            if(c.ip.equals(ip)) { it.remove(); return c; }
        }
        return null;
    }

    private synchronized void release(Connection c) {
        if(closed || idle.size()>=2) c.close();
        else { c.idleSince=System.nanoTime(); idle.addFirst(c); }
    }

    private byte[] exchangeDot(Connection c, byte[] query) throws IOException {
        c.out.writeShort(query.length); c.out.write(query); c.out.flush();
        int length=c.in.readUnsignedShort();
        if(length<12) throw new IOException("Respons DoT terlalu pendek");
        byte[] reply=new byte[length]; c.in.readFully(reply);
        if ((reply[2]&0x80)==0 || reply[0]!=query[0] || reply[1]!=query[1])
            throw new IOException("ID respons DoT tidak cocok");
        return reply;
    }

    String transportName() { return httpsPreferred ? "DoH (HTTPS)" : "DoT (TLS)"; }

    byte[] resolve(DnsPacket packet) throws IOException {
        IOException last = new IOException("Tidak ada respons DNS");
        boolean preferred = httpsPreferred;
        long start=System.nanoTime();
        int first=preferredIp;
        for (int offset=0;offset<IPS.length;offset++) {
            int index=(first+offset)%IPS.length;
            String ip=IPS[index];
            for (boolean https : new boolean[]{preferred, !preferred}) {
                if(System.nanoTime()-start>10_000_000_000L) throw last;
                if (Thread.currentThread().isInterrupted()) throw new IOException("Resolver dibatalkan");
                try {
                    byte[] response = request(ip, packet.query, https);
                    if (!packet.matches(response)) throw new IOException("ID respons DNS tidak cocok");
                    httpsPreferred = https;
                    preferredIp=index;
                    return response;
                } catch (IOException e) {
                    last = new IOException((https ? "DoH" : "DoT") + " via " + ip +
                            ": " + e.getClass().getSimpleName() + ": " + e.getMessage(), e);
                }
            }
        }
        throw last;
    }

    private byte[] request(String ip, byte[] query, boolean https) throws IOException {
        // DoT connections are reused one request at a time, with a maximum of
        // two idle sockets. A stale connection retries once on a fresh socket.
        if (!https) {
            Connection reused=borrow(ip);
            if(reused!=null) {
                try { byte[] response=exchangeDot(reused,query); release(reused); return response; }
                catch (IOException e) { reused.close(); }
            }
            Connection fresh=open(ip,853);
            try {
                byte[] response=exchangeDot(fresh,query);
                release(fresh);
                return response;
            } catch (IOException | RuntimeException e) { fresh.close(); throw e; }
        }
        try (Connection c=open(ip,443)) {
            String headers = "POST /dns-query HTTP/1.1\r\nHost: " + HOST +
                    "\r\nContent-Type: application/dns-message\r\nAccept: application/dns-message" +
                    "\r\nContent-Length: " + query.length + "\r\nConnection: close\r\n\r\n";
            c.out.write(headers.getBytes(StandardCharsets.US_ASCII));
            c.out.write(query); c.out.flush();
            return readHttpDns(c.in);
        }
    }

    static byte[] readHttpDns(InputStream in) throws IOException {
        String status = line(in);
        if (!status.matches("HTTP/1\\.[01] 200(?: .*|)")) throw new IOException("DoH: " + status);
        int length = -1;
        boolean chunked = false, dnsType = false;
        for (int headers=0;;headers++) {
            if (headers > 64) throw new IOException("Terlalu banyak header");
            String header = line(in);
            if (header.isEmpty()) break;
            int colon = header.indexOf(':');
            if (colon < 1) throw new IOException("Header tidak valid");
            String key = header.substring(0,colon).trim().toLowerCase(Locale.ROOT);
            String value = header.substring(colon+1).trim().toLowerCase(Locale.ROOT);
            if (key.equals("content-length")) {
                try { length = Integer.parseInt(value); }
                catch (NumberFormatException e) { throw new IOException("Content-Length tidak valid"); }
                if (length < 0 || length > 65535) throw new IOException("Ukuran DoH tidak valid");
            }
            if (key.equals("transfer-encoding")) {
                if (!value.equals("chunked")) throw new IOException("Transfer-Encoding tidak didukung");
                chunked = true;
            }
            if (key.equals("content-type")) dnsType = value.startsWith("application/dns-message");
            if (key.equals("content-encoding") && !value.equals("identity"))
                throw new IOException("Content-Encoding tidak didukung");
        }
        if (!dnsType) throw new IOException("Bukan respons DNS");
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        if (chunked) {
            while (true) {
                String sizeLine = line(in).split(";",2)[0].trim();
                int size;
                try { size = Integer.parseInt(sizeLine, 16); }
                catch (NumberFormatException e) { throw new IOException("Chunk tidak valid"); }
                if (size < 0 || size > 65535 - body.size()) throw new IOException("Chunk terlalu besar");
                if (size == 0) break;
                copy(in, body, size);
                if (!line(in).isEmpty()) throw new IOException("Pemisah chunk tidak valid");
            }
        } else if (length >= 0) copy(in, body, length);
        else {
            byte[] buffer = new byte[4096];
            int n;
            while ((n = in.read(buffer)) != -1) {
                if (n > 65535 - body.size()) throw new IOException("Respons terlalu besar");
                body.write(buffer,0,n);
            }
        }
        byte[] dns = body.toByteArray();
        if (dns.length < 12) throw new IOException("Respons DNS terlalu pendek");
        return dns;
    }

    private static void copy(InputStream in, ByteArrayOutputStream out, int length) throws IOException {
        byte[] b = new byte[Math.min(4096, Math.max(1,length))];
        int remaining = length;
        while (remaining > 0) {
            int n = in.read(b,0,Math.min(remaining,b.length));
            if (n < 0) throw new IOException("Respons DNS terpotong");
            if (n == 0) continue;
            out.write(b,0,n);
            remaining -= n;
        }
    }

    private static String line(InputStream in) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        for (int i=0;i<8192;i++) {
            int b = in.read();
            if (b < 0) throw new IOException("Header DoH terpotong");
            if (b == '\r') {
                if (in.read() != '\n') throw new IOException("CRLF tidak valid");
                return bytes.toString(StandardCharsets.US_ASCII.name());
            }
            bytes.write(b);
        }
        throw new IOException("Header DoH terlalu panjang");
    }
}
