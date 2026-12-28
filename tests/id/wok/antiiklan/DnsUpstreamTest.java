package id.wok.antiiklan;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public final class DnsUpstreamTest {
    public static void main(String[] args) throws Exception {
        byte[] dns = {0,1,(byte)0x80,0,0,0,0,0,0,0,0,0};
        String header = "HTTP/1.1 200 OK\r\nContent-Type: application/dns-message\r\n";
        ByteArrayOutputStream fixed = new ByteArrayOutputStream();
        fixed.write((header+"Content-Length: 12\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        fixed.write(dns);
        require(Arrays.equals(dns, DnsUpstream.readHttpDns(new ByteArrayInputStream(fixed.toByteArray()))), "fixed body");
        ByteArrayOutputStream chunked = new ByteArrayOutputStream();
        chunked.write((header+"Transfer-Encoding: chunked\r\n\r\nC\r\n").getBytes(StandardCharsets.US_ASCII));
        chunked.write(dns);
        chunked.write("\r\n0\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
        require(Arrays.equals(dns, DnsUpstream.readHttpDns(new ByteArrayInputStream(chunked.toByteArray()))), "chunked body");
        try {
            DnsUpstream.readHttpDns(new ByteArrayInputStream(
               (header+"Content-Length: 12\r\n\r\n").getBytes(StandardCharsets.US_ASCII)));
            throw new AssertionError("truncated reply not rejected");
        } catch (IOException expected) {}
        System.out.println("DoH response parser tests passed");
    }
    static void require(boolean pass, String label) {
        if (!pass) throw new AssertionError(label);
    }
}
