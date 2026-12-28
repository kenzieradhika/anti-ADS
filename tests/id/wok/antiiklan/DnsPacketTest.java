package id.wok.antiiklan;

import java.util.Arrays;

public final class DnsPacketTest {
    public static void main(String[] args) {
        byte[] q = {0x12,0x34,1,0,0,1,0,0,0,0,0,0,3,'w','o','k',4,'t','e','s','t',0,0,1,0,1};
        byte[] ip = new byte[28 + q.length];
        ip[0] = 0x45; ip[2] = 0; ip[3] = (byte)ip.length;
        ip[8] = 64; ip[9] = 17;
        ip[12] = 10; ip[13] = 77; ip[15] = 2;
        ip[16] = 10; ip[17] = 77; ip[19] = 1;
        ip[20] = (byte)0xab; ip[21] = (byte)0xcd;
        ip[23] = 53; ip[25] = (byte)(8 + q.length);
        System.arraycopy(q, 0, ip, 28, q.length);
        DnsPacket p = DnsPacket.parse(ip, ip.length);
        require(p != null, "query parsed");
        require(Arrays.equals(q, p.query), "DNS payload");
        require(p.sourcePort == 0xabcd, "source port");
        byte[] failure = p.replyError(false);
        require(p.matches(failure), "failure DNS ID/QR match");
        require((DnsPacket.u16(failure, 2) & 15) == 2, "SERVFAIL");
        byte[] reply = p.toIpReply(failure);
        require(DnsPacket.u32(reply, 12) == DnsPacket.DNS_IP, "source resolver");
        require(DnsPacket.u32(reply, 16) == p.sourceIp, "destination client");
        require(DnsPacket.u16(reply, 20) == 53 && DnsPacket.u16(reply, 22) == p.sourcePort, "UDP ports reversed");
        require(DnsPacket.checksum(reply, 0, 20, 0) == 0, "IP checksum");
        int pseudo = DnsPacket.u16(reply,12)+DnsPacket.u16(reply,14)+DnsPacket.u16(reply,16)+
                DnsPacket.u16(reply,18)+17+DnsPacket.u16(reply,24);
        require(DnsPacket.checksum(reply,20,DnsPacket.u16(reply,24),pseudo)==0, "UDP checksum");
        require((DnsPacket.u16(p.toIpReply(new byte[1500]), 30) & 0x0200) != 0, "large reply truncated");
        require(DnsPacket.parse(ip, 10) == null, "short packet dropped");
        ip[6] = 0x20;
        require(DnsPacket.parse(ip, ip.length) == null, "fragment dropped");
        System.out.println("DNS packet tests passed");
    }
    static void require(boolean passed, String name) {
        if (!passed) throw new AssertionError(name);
    }
}
