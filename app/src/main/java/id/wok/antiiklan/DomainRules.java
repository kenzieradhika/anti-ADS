package id.wok.antiiklan;
import java.util.Collections;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** A bounded exact/suffix domain set. It never logs DNS names. */
final class DomainRules {
    static final int MAX_DOMAINS = 4096;
    private final Set<String> domains;

    private final RustIndex index;
    private DomainRules(Set<String> domains) { this.domains = domains; index=new RustIndex(domains); }
    static DomainRules empty() { return new DomainRules(new HashSet<>()); }

    static DomainRules parse(Reader reader) throws IOException {
        Set<String> names = new HashSet<>();
        BufferedReader in = new BufferedReader(reader);
        String line;
        int total = 0;
        while ((line = in.readLine()) != null) {
            if (++total > MAX_DOMAINS * 3 || line.length() > 300)
                throw new IOException("Daftar blokir melampaui batas");
            String domain = line.trim().toLowerCase(Locale.ROOT);
            if (domain.isEmpty() || domain.startsWith("#")) continue;
            if (!valid(domain)) throw new IOException("Format domain tidak valid pada baris " + total);
            names.add(domain);
            if (names.size() > MAX_DOMAINS) throw new IOException("Terlalu banyak domain");
        }
        if (names.isEmpty()) throw new IOException("Daftar blokir kosong");
        return new DomainRules(names);
    }

    static boolean valid(String domain) {
        if (domain.length() > 253 || !domain.contains(".") || domain.endsWith(".")) return false;
        String[] labels = domain.split("\\.", -1);
        for (String label : labels) {
            if (label.length() < 1 || label.length() > 63 ||
                    label.charAt(0) == '-' || label.charAt(label.length()-1) == '-') return false;
            for (int i=0; i<label.length(); i++) {
                char c=label.charAt(i);
                if (!(c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '-')) return false;
            }
        }
        String last = labels[labels.length-1];
        for (int i=0;i<last.length();i++)
            if (last.charAt(i) >= 'a' && last.charAt(i) <= 'z') return true;
        return false;
    }

    boolean blocks(String name) { return match(name)!=null; }

    String match(String name) {
        Policy policy=Policy.live;
        if(name==null||policy.permitted(name))return null;
        String current = name.toLowerCase(Locale.ROOT);
        if(Policy.risk(current))return current;
        if(RustIndex.loaded){
            int base=index.find(current), extra=policy.index.find(current);
            if(base>=-1 && extra>=-1){
                int offset=base<0?extra:extra<0?base:Math.min(base,extra);
                return offset<0?null:current.substring(offset);
            }
        }
        while (true) {
            if (domains.contains(current) || policy.deny.contains(current)) return current;
            int dot = current.indexOf('.');
            if (dot < 0) return null;
            current = current.substring(dot + 1);
        }
    }

    int size() { return domains.size(); }
}

final class Policy {
    static final String[] MODES={"Normal","Gaming","Browsing","Agresif","Kustom"};
    static final String POP="popads.net popcash.net popcashjs.b-cdn.net adsterratech.com onclickads.net onclickperformance.com popunder.net propellerads.com popmyads.com clickadu.com exoclick.com hilltopads.net adsterra.com popads.com";
    static final String TRACK="google-analytics.com analytics.google.com app-measurement.com adjust.com appsflyer.com branch.io mixpanel.com hotjar.com scorecardresearch.com quantserve.com";
    static final String STRICT="googletagmanager.com ads-twitter.com adservice.google.co.id taboola.com outbrain.com moatads.com adzerk.net ads.linkedin.com";
    static final Set<String> pops=set(POP),track=set(TRACK);
    static final Policy DEFAULT=new Policy(1,"","",true,true);
    static volatile Policy live=DEFAULT;
    static volatile long pauseEnd;
    static boolean paused(){return System.nanoTime()<pauseEnd && pauseEnd!=0;}
    final int mode;
    final boolean redirect;
    final RustIndex index;
    final Set<String> deny,allow;
    static Set<String> set(String value){
        Set<String> s=new HashSet<>();
        for(String line:value.toLowerCase(Locale.ROOT).split("[,\\s]+")){
            if(line.isEmpty())continue;
            if(!DomainRules.valid(line)||s.size()>=256)throw new IllegalArgumentException("Gunakan maksimal 256 domain tanpa https:// atau path.");
            s.add(line);
        }
        return s;
    }
    Policy(int mode,String block,String permit,boolean redirect,boolean tracker){
        this(mode,block,permit,mode==2||mode==3||mode==4&&redirect,tracker,true);
    }
    Policy(int mode,String block,String permit,boolean redirect,boolean tracker,boolean explicit){
        this.mode=mode;this.redirect=redirect;
        deny=set(block); allow=set(permit);
        if(!Collections.disjoint(deny,allow))throw new IllegalArgumentException("Domain ada di kedua daftar.");
        if(redirect)deny.addAll(pops);
        if(mode==3||mode==4&&tracker)deny.addAll(track);
        if(mode==3)deny.addAll(set(STRICT));
        index=new RustIndex(deny);
    }
    static volatile long[] threats=new long[0];
    static long fingerprint(String d){
        try{return java.nio.ByteBuffer.wrap(java.security.MessageDigest.getInstance("SHA-256")
            .digest(d.getBytes(java.nio.charset.StandardCharsets.US_ASCII))).getLong();}
        catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    static boolean risk(String d){
        long[] data=threats;
        return data.length!=0 && java.util.Arrays.binarySearch(data,fingerprint(d))>=0;
    }
    static String category(String d){
        return risk(d)?"Phishing":pops.contains(d)?"Redirect":track.contains(d)?"Tracker":"Filter";
    }
    boolean permitted(String d){
        if(d==null||allow.isEmpty())return false;
        d=d.toLowerCase(Locale.ROOT);
        for(;;){if(allow.contains(d))return true;int i=d.indexOf('.');if(i<0)return false;d=d.substring(i+1);}
    }
}

// Lives here so the existing Android-free rule tests also exercise fallback.
final class RustIndex {
    static volatile boolean loaded;
    static {
        try{
            System.loadLibrary("antiads");
            java.nio.ByteBuffer probe=pack(java.util.Collections.singleton("example.org"));
            loaded=lookup("www.example.org",probe)==4 && lookup("notexample.org",probe)==-1;
        } catch(LinkageError|RuntimeException ignored){loaded=false;}
    }
    private static native int lookup(String domain,java.nio.ByteBuffer index);
    static java.nio.ByteBuffer pack(Set<String> rules){
        String[] names=rules.toArray(new String[0]);java.util.Arrays.sort(names);
        int size=4*(names.length+1);
        for(String s:names)size+=s.length();
        java.nio.ByteBuffer b=java.nio.ByteBuffer.allocateDirect(size).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        b.position(4*(names.length+1));
        for(int i=0;i<names.length;i++){
            b.putInt(4*i,b.position());
            b.put(names[i].getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        }
        b.putInt(4*names.length,b.position());b.rewind();return b;
    }
    private final java.nio.ByteBuffer data;
    RustIndex(Set<String> rules){data=loaded?pack(rules):null;}
    int find(String domain){
        if(!loaded||data==null)return -2;
        try{return lookup(domain,data);}
        catch(LinkageError e){loaded=false;return -2;}
    }
}
