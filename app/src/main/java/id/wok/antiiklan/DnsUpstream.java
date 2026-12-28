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
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/** Encrypted DNS on the VPN-excluded app UID, no system DNS lookup or plaintext fallback.
 * Construct only after DnsVpnService successfully establishes its self-exclusion. */
final class DnsUpstream {
    private static final String HOST = "dns.adguard-dns.com";
    private static final String[] IPS = {"94.140.14.14", "94.140.15.15",
            "2a10:50c0::ad1:ff", "2a10:50c0::ad2:ff"};
    private volatile boolean httpsPreferred;

    String transportName() { return httpsPreferred ? "DoH (HTTPS)" : "DoT (TLS)"; }

    byte[] resolve(DnsPacket packet) throws IOException {
        IOException last = new IOException("Tidak ada respons DNS");
        boolean preferred = httpsPreferred;
        for (String ip : IPS) {
            for (boolean https : new boolean[]{preferred, !preferred}) {
                if (Thread.currentThread().isInterrupted()) throw new IOException("Resolver dibatalkan");
                try {
                    byte[] response = request(ip, packet.query, https);
                    if (!packet.matches(response)) throw new IOException("ID respons DNS tidak cocok");
                    httpsPreferred = https;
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
        int port = https ? 443 : 853;
        try (Socket raw = new Socket()) {
            // Android routes this app UID outside the local VPN.
            // Do not require OEM protect(Socket), which can return false on Android 10.
            raw.connect(new InetSocketAddress(ip, port), 2200);
            raw.setSoTimeout(3500);
            SSLSocketFactory factory = (SSLSocketFactory)SSLSocketFactory.getDefault();
            try (SSLSocket tls = (SSLSocket)factory.createSocket(raw, HOST, port, true)) {
                SSLParameters parameters = tls.getSSLParameters();
                parameters.setEndpointIdentificationAlgorithm("HTTPS");
                tls.setSSLParameters(parameters);
                tls.startHandshake();
                DataOutputStream out = new DataOutputStream(tls.getOutputStream());
                InputStream in = tls.getInputStream();
                if (!https) {
                    out.writeShort(query.length);
                    out.write(query);
                    out.flush();
                    DataInputStream din = new DataInputStream(in);
                    int size = din.readUnsignedShort();
                    if (size < 12) throw new IOException("Respons DoT terlalu pendek");
                    byte[] reply = new byte[size];
                    din.readFully(reply);
                    return reply;
                }
                String headers = "POST /dns-query HTTP/1.1\r\nHost: " + HOST +
                        "\r\nContent-Type: application/dns-message\r\nAccept: application/dns-message" +
                        "\r\nContent-Length: " + query.length + "\r\nConnection: close\r\n\r\n";
                out.write(headers.getBytes(StandardCharsets.US_ASCII));
                out.write(query);
                out.flush();
                return readHttpDns(in);
            }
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
