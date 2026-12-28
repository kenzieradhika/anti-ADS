package id.wok.antiiklan;

import java.util.Arrays;

/** Minimal IPv4/UDP packet codec for the split DNS tunnel. No raw traffic logging. */
final class DnsPacket {
    static final int DNS_IP = 0x0A4D0001; // 10.77.0.1
    final int sourceIp, sourcePort;
    final byte[] query;

    private DnsPacket(int ip, int port, byte[] dns) {
        sourceIp = ip; sourcePort = port; query = dns;
    }

    static int u16(byte[] b, int p) {
        return ((b[p] & 255) << 8) | (b[p + 1] & 255);
    }

    static int u32(byte[] b, int p) {
        return (u16(b, p) << 16) | u16(b, p + 2);
    }

    private static void put16(byte[] b, int p, int n) {
        b[p] = (byte)(n >> 8); b[p + 1] = (byte)n;
    }

    private static void put32(byte[] b, int p, int n) {
        put16(b, p, n >>> 16); put16(b, p + 2, n);
    }

    static DnsPacket parse(byte[] b, int len) {
        if (len < 40 || (b[0] & 0xf0) != 0x40) return null;
        int ihl = (b[0] & 15) * 4;
        int total = u16(b, 2);
        if (ihl < 20 || total < ihl + 20 || total > len ||
                (u16(b, 6) & 0x3fff) != 0 || b[9] != 17 ||
                u32(b, 16) != DNS_IP || u16(b, ihl + 2) != 53) return null;
        int udpLength = u16(b, ihl + 4);
        if (udpLength < 20 || ihl + udpLength > total) return null;
        byte[] query = Arrays.copyOfRange(b, ihl + 8, ihl + udpLength);
        if ((query[2] & 0x80) != 0 || questionEnd(query) < 0) return null;
        return new DnsPacket(u32(b, 12), u16(b, ihl), query);
    }

    boolean matches(byte[] response) {
        return response != null && response.length >= 12 &&
                (response[2] & 0x80) != 0 &&
                response[0] == query[0] && response[1] == query[1];
    }

    /** Produce a valid SERVFAIL or truncated response using the original question. */
    byte[] replyError(boolean truncated) {
        int end = questionEnd(query);
        byte[] reply = Arrays.copyOf(query, end < 0 ? 12 : end);
        put16(reply, 2, (u16(query, 2) & 0x7900) | 0x8080 |
                (truncated ? 0x0200 : 2));
        put16(reply, 6, 0); put16(reply, 8, 0); put16(reply, 10, 0);
        return reply;
    }

    /** Returns a plain uncompressed, single DNS question name when available. */
    String domain() {
        if (u16(query,4)!=1) return null;
        StringBuilder name = new StringBuilder();
        int p=12;
        while (p<query.length) {
            int n=query[p++]&255;
            if (n==0) return name.length()==0 || p+4>query.length ? null : name.toString();
            if(n>63 || p+n>query.length || name.length()+n+1>253) return null;
            if(name.length()>0) name.append('.');
            for(int i=0;i<n;i++) {
                int c=query[p++]&255;
                if(c>='A' && c<='Z') c+=32;
                if (!(c>='a'&&c<='z' || c>='0'&&c<='9' || c=='-' || c=='_')) return null;
                name.append((char)c);
            }
        }
        return null;
    }

    /** A local explicit deny is NXDOMAIN, not a guessed upstream block. */
    byte[] blockedReply() {
        int end = questionEnd(query);
        byte[] reply=Arrays.copyOf(query,end < 0 ? 12 : end);
        put16(reply,2,(u16(query,2)&0x7900)|0x8083);
        put16(reply,6,0);put16(reply,8,0);put16(reply,10,0);
        return reply;
    }

    private static int questionEnd(byte[] q) {
        if (q.length < 12) return -1;
        int count = u16(q, 4), p = 12;
        if (count < 1 || count > 4) return -1;
        for (int n = 0; n < count; n++) {
            int labels = 0;
            for (;;) {
                if (p >= q.length || ++labels > 128) return -1;
                int l = q[p++] & 255;
                if (l == 0) break;
                if ((l & 0xc0) == 0xc0) {
                    if (p >= q.length) return -1;
                    p++;
                    break;
                }
                if (l > 63 || p + l > q.length) return -1;
                p += l;
            }
            if (p + 4 > q.length) return -1;
            p += 4;
        }
        return p;
    }

    byte[] toIpReply(byte[] dns) {
        if (dns.length > 1472) dns = replyError(true);
        int udpLen = dns.length + 8;
        byte[] out = new byte[20 + udpLen];
        out[0] = 0x45; out[8] = 64; out[9] = 17;
        put16(out, 2, out.length);
        put32(out, 12, DNS_IP);
        put32(out, 16, sourceIp);
        put16(out, 10, checksum(out, 0, 20, 0));
        put16(out, 20, 53);
        put16(out, 22, sourcePort);
        put16(out, 24, udpLen);
        System.arraycopy(dns, 0, out, 28, dns.length);
        int pseudo = u16(out, 12) + u16(out, 14) + u16(out, 16) +
                u16(out, 18) + 17 + udpLen;
        int c = checksum(out, 20, udpLen, pseudo);
        put16(out, 26, c == 0 ? 0xffff : c);
        return out;
    }

    static int checksum(byte[] b, int start, int length, int sum) {
        int end = start + length;
        for (int p = start; p < end; p += 2)
            sum += ((b[p] & 255) << 8) | (p + 1 < end ? b[p + 1] & 255 : 0);
        while ((sum >>> 16) != 0) sum = (sum & 0xffff) + (sum >>> 16);
        return (~sum) & 0xffff;
    }
    // Only inspect IN CNAME answers. Never retain names or follow unbounded pointers.
    static boolean blockedAlias(byte[] r, DomainRules rules) {
        return aliasRule(r,rules)!=null;
    }
    static String aliasRule(byte[] r, DomainRules rules) {
        if (r.length<12 || u16(r,4)!=1 || (r[3]&15)!=0) return null;
        int p=questionEnd(r);
        if (p<0) return null;
        for (int i=0;i<Math.min(64,u16(r,6));i++) {
            while (true) {
                if(p>=r.length) return null;
                int n=r[p++]&255;
                if(n==0) break;
                if((n&192)==192) { p++; break; }
                if(n>63) return null;
                p+=n;
            }
            if(p+10>r.length) return null;
            int end=p+10+u16(r,p+8);
            if(end>r.length) return null;
            if(u16(r,p)==5 && u16(r,p+2)==1 ) {
                String match=rules.match(aliasName(r,p+10,end));
                if(match!=null) return match;
            }
            p=end;
        }
        return null;
    }

    private static String aliasName(byte[] r,int p,int limit) {
        StringBuilder out=new StringBuilder();
        boolean jumped=false;
        for(int step=0;step<144 && p<limit;step++) {
            int n=r[p++]&255;
            if(n==0) return jumped || p==limit ? out.toString() : null;
            if((n&192)==192) {
                if(p>=limit || (!jumped && p+1!=limit)) return null;
                int pos=((n&63)<<8)|(r[p]&255);
                if(pos<12 || pos>=p-1) return null;
                limit=p-1; p=pos; jumped=true; continue;
            }
            if(n>63 || p+n>limit) return null;
            if(out.length()>0) out.append('.');
            if(out.length()+n>253) return null;
            for(int j=0;j<n;j++) {
                int c=r[p++]&255;
                if(!(c>='a'&&c<='z'||c>='A'&&c<='Z'||c>='0'&&c<='9'||c=='-'||c=='_')) return null;
                out.append((char)c);
            }
        }
        return null;
    }
}
