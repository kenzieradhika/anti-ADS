package id.wok.antiiklan;

import java.io.StringReader;
import java.util.Arrays;

public final class DomainCacheTest {
    public static void main(String[] args) throws Exception {
        java.nio.file.Path remote=java.nio.file.Paths.get("blocklist/domains.txt");
        java.nio.file.Path asset=java.nio.file.Paths.get("app/src/main/assets/domains.txt");
        require(Arrays.equals(java.nio.file.Files.readAllBytes(remote),java.nio.file.Files.readAllBytes(asset)), "asset out of sync");
        try (java.io.Reader reader=java.nio.file.Files.newBufferedReader(remote)) {
            DomainRules live=DomainRules.parse(reader);
            for(String host:new String[]{"ms4.applvn.com","gateway.unityads.unity3d.com","mediation.unity3d.com",
                    "cdn-adn.rayjump.com","googleads.g.doubleclick.net","pagead2.googlesyndication.com","api16-access-wf-sg.pangle.io"})
                require(live.blocks(host),"expected block: "+host);
            for(String host:new String[]{"fingersoft.com","play.googleapis.com","accounts.google.com","unity3d.com",
                    "raw.githubusercontent.com","notapplvn.com","applvn.com.example.org","dns.adguard-dns.com"})
                require(!live.blocks(host),"unexpected block: "+host);
        }
        DomainRules rules=DomainRules.parse(new StringReader("# test\nads.example.com\nexample.net\n"));
        require(rules.size()==2,"list size");
        require(rules.blocks("ADS.EXAMPLE.COM") && rules.blocks("x.ads.example.com"),"exact and suffix");
        require(!rules.blocks("badads.example.com") && !rules.blocks("example.net.other.org"),"domain boundary");
        try { DomainRules.parse(new StringReader("*.example.com")); throw new AssertionError("invalid wildcard"); }
        catch(java.io.IOException expected) {}

        byte[] q={0x12,0x34,1,0,0,1,0,0,0,0,0,0,3,'a','d','s',7,'e','x','a','m','p','l','e',3,'c','o','m',0,0,1,0,1};
        byte[] alias=Arrays.copyOf(q,q.length+18);
        alias[2]=(byte)0x81; alias[3]=(byte)0x80; alias[7]=1;
        // owner points at question; target ads.example.com uses a compressed suffix.
        byte[] cname={(byte)192,12,0,5,0,1,0,0,0,60,0,6,3,97,100,115,(byte)192,16};
        System.arraycopy(cname,0,alias,q.length,cname.length);
        require(DnsPacket.blockedAlias(alias,rules),"compressed alias");
        for(int i=0;i<alias.length;i++)
            require(!DnsPacket.blockedAlias(Arrays.copyOf(alias,i),rules),"truncated answer");
        alias[q.length+13]=98;
        require(!DnsPacket.blockedAlias(alias,rules),"unlisted alias");
        alias[alias.length-1]=(byte)(alias.length-2);
        require(!DnsPacket.blockedAlias(alias,rules),"pointer loop");
        byte[] ip=new byte[q.length+28];
        ip[0]=0x45;ip[3]=(byte)ip.length;ip[8]=64;ip[9]=17;
        ip[12]=10;ip[13]=77;ip[15]=2;ip[16]=10;ip[17]=77;ip[19]=1;
        ip[20]=1;ip[21]=2;ip[23]=53;ip[25]=(byte)(q.length+8);
        System.arraycopy(q,0,ip,28,q.length);
        DnsPacket packet=DnsPacket.parse(ip,ip.length);
        require(packet!=null && "ads.example.com".equals(packet.domain()),"domain parse");
        require((DnsPacket.u16(packet.blockedReply(),2)&15)==3,"local NXDOMAIN");
        byte[] reply=Arrays.copyOf(q,q.length+16);
        reply[2]=(byte)0x81;reply[3]=(byte)0x80;reply[7]=1;
        byte[] rr={(byte)0xc0,12,0,1,0,1,0,0,0,60,0,4,1,2,3,4};
        System.arraycopy(rr,0,reply,q.length,rr.length);
        DnsCache cache=new DnsCache(1);
        cache.put(q,reply,1000);
        require(cache.size()==1,"cached");
        byte[] q2=q.clone();q2[0]=9;q2[1]=8;
        byte[] hit=cache.get(q2,6000);
        require(hit!=null && hit[0]==9 && hit[1]==8,"same query with new ID");
        require(DnsPacket.u32(hit,q.length+6)==55,"TTL aged");
        require(cache.get(q,61000)==null,"TTL expires");
        cache.put(q,reply,1000);
        byte[] different=q.clone();different[13]='b';
        byte[] r2=reply.clone();r2[13]='b';
        cache.put(different,r2,1000);
        require(cache.size()==1 && cache.get(q,2000)==null,"bounded LRU");
        cache.clear(); require(cache.size()==0,"cache cleared");
        byte[] bad=reply.clone();bad[3]=(byte)0x83;
        cache.put(q,bad,1000);require(cache.size()==0,"negative replies not cached");
        System.out.println("Domain rules, local block and DNS cache tests passed");
    }
    static void require(boolean pass,String label) {if(!pass)throw new AssertionError(label);}
}

