package id.wok.antiiklan;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/** Small LRU DNS cache. Only identical, positive, unsigned queries are cached.
 * TTLs are reduced on replay; no persisted query history. */
final class DnsCache {
    private int limit;
    synchronized void resize(int n){limit=Math.max(1,n);while(entries.size()>limit)entries.remove(entries.keySet().iterator().next());}
    private final LinkedHashMap<Key, Entry> entries = new LinkedHashMap<>(16, .75f, true);
    DnsCache(int maxEntries) { limit = Math.max(1,maxEntries); }

    private static final class Key {
        final byte[] data;
        final int hash;
        Key(byte[] query) {
            data = query.clone(); data[0] = 0; data[1] = 0;
            hash = Arrays.hashCode(data);
        }
        @Override public int hashCode() { return hash; }
        @Override public boolean equals(Object o) {
            return o instanceof Key && Arrays.equals(data, ((Key)o).data);
        }
    }
    private static final class Entry {
        final byte[] response;
        final int[] ttlPositions;
        final long created, expiry;
        Entry(byte[] data, int[] offsets, long now, long ttl) {
            response = data.clone(); ttlPositions = offsets; created=now; expiry=now+ttl*1000L;
        }
    }

    synchronized byte[] get(byte[] query, long nowMs) {
        if (!cacheableQuery(query)) return null;
        Key key = new Key(query);
        Entry e = entries.get(key);
        if (e == null) return null;
        if (nowMs < e.created || nowMs >= e.expiry) {
            entries.remove(key); return null;
        }
        byte[] reply = e.response.clone(); reply[0] = query[0]; reply[1] = query[1];
        long age = (nowMs - e.created)/1000;
        for (int p : e.ttlPositions) put32(reply, p, Math.max(0, unsigned32(reply,p)-age));
        return reply;
    }

    synchronized void put(byte[] query, byte[] response, long nowMs) {
        if (!cacheableQuery(query) || response == null || response.length < 12 ||
            response.length > 1472 || response[0]!=query[0] || response[1]!=query[1] ||
            (DnsPacket.u16(response,2)&0x820f) != 0x8000 ||
            DnsPacket.u16(response,4)!=1 || DnsPacket.u16(response,6)==0) return;
        int qEnd = skipName(query,12);
        int p = skipName(response,12);
        if (qEnd < 0 || p < 0 || p+4>response.length || qEnd+4>query.length || p!=qEnd) return;
        // Require the response question to match the original exactly.
        for (int i=12;i<p+4;i++) if (query[i]!=response[i]) return;
        p+=4;
        int count = DnsPacket.u16(response,6)+DnsPacket.u16(response,8)+DnsPacket.u16(response,10);
        if (count<1 || count>128) return;
        int[] offsets = new int[count]; int used = 0;
        long minTtl = 120;
        for (int n=0;n<count;n++) {
            p=skipName(response,p);
            if (p<0 || p+10>response.length) return;
            int type=DnsPacket.u16(response,p), len=DnsPacket.u16(response,p+8);
            if (type==249 || type==250) return;
            if (type!=41) {
                long ttl=unsigned32(response,p+4);
                if (ttl==0) return;
                minTtl=Math.min(minTtl,ttl);
                offsets[used++]=p+4;
            }
            p+=10+len;
            if (p>response.length) return;
        }
        if (p!=response.length || used==0 || minTtl<1) return;
        entries.put(new Key(query), new Entry(response,Arrays.copyOf(offsets,used),nowMs,minTtl));
        while (entries.size()>limit) {
            Map.Entry<Key,Entry> first=entries.entrySet().iterator().next();
            entries.remove(first.getKey());
        }
    }

    synchronized void clear() { entries.clear(); }
    synchronized int size() { return entries.size(); }

    private static boolean cacheableQuery(byte[] q) {
        if (q==null || q.length<17 || q.length>1232 ||
            (DnsPacket.u16(q,2)&0xf800)!=0 ||
            DnsPacket.u16(q,4)!=1 || DnsPacket.u16(q,6)!=0 || DnsPacket.u16(q,8)!=0) return false;
        int p=skipName(q,12);
        if (p<0 || p+4>q.length) return false;
        p+=4;
        int extra=DnsPacket.u16(q,10);
        if (extra==0) return p==q.length;
        if (extra!=1 || p>=q.length || q[p]!=0 || p+11>q.length ||
            DnsPacket.u16(q,p+1)!=41) return false;
        return p+11+DnsPacket.u16(q,p+9)==q.length; // single EDNS OPT only
    }

    private static int skipName(byte[] b,int p) {
        for (int labels=0;labels<128 && p<b.length;labels++) {
            int n=b[p++]&255;
            if(n==0)return p;
            if((n&0xc0)==0xc0) {
                if(p>=b.length)return -1;
                int ptr=((n&63)<<8)|(b[p]&255);
                return ptr<b.length?p+1:-1;
            }
            if(n>63 || p+n>b.length)return -1;
            p+=n;
        }
        return -1;
    }
    private static long unsigned32(byte[] b,int p) { return DnsPacket.u32(b,p)&0xffffffffL; }
    private static void put32(byte[] b,int p,long n) {
        b[p]=(byte)(n>>>24);b[p+1]=(byte)(n>>>16);b[p+2]=(byte)(n>>>8);b[p+3]=(byte)n;
    }
}
