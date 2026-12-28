package id.wok.antiiklan;
import android.content.Context;
import android.util.AtomicFile;
import javax.net.ssl.HttpsURLConnection;
import java.io.*;
import java.net.URL;
import java.util.Arrays;

final class ThreatFeed {
    static final int MAX=250000;
    private static AtomicFile file(Context c){return new AtomicFile(new File(c.getFilesDir(),"phish-v1"));}
    static synchronized void load(Context c){
        if(!Preferences.store(c).getBoolean("phishing",false)||Policy.threats.length>0)return;
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(file(c).openRead()))){
            int count=in.readInt();if(count<1||count>MAX)return;
            long[] a=new long[count];
            for(int i=0;i<count;i++)a[i]=in.readLong();
            Policy.threats=a;
        }catch(IOException ignored){}
    }
    static synchronized String refresh(Context c,boolean force)throws Exception{
        if(!Preferences.store(c).getBoolean("phishing",false))return "Nonaktif";
        if(!force && System.currentTimeMillis()-Preferences.store(c).getLong("feedTime",0)<86400000)return "Belum waktunya";
        HttpsURLConnection conn=(HttpsURLConnection)new URL("https://phishing.army/download/phishing-army-domains.txt").openConnection();
        conn.setConnectTimeout(10000);conn.setReadTimeout(15000);conn.setInstanceFollowRedirects(false);
        long[] a=new long[MAX];int n=0;
        try{
            if(conn.getResponseCode()!=200)throw new IOException("Daftar tidak tersedia");
            try(InputStream in=new BufferedInputStream(conn.getInputStream())){
                StringBuilder line=new StringBuilder();int bytes=0;
                for(;;){
                    int ch=in.read();
                    if(++bytes>16000000 || line.length()>1000)throw new IOException("Daftar terlalu besar");
                    if(ch!=-1&&ch!=10){line.append((char)ch);continue;}
                    String d=line.toString().trim().toLowerCase(java.util.Locale.ROOT);line.setLength(0);
                    if(!d.startsWith("#")&&DomainRules.valid(d)){
                        if(n==MAX)throw new IOException("Terlalu banyak domain");
                        a[n++]=Policy.fingerprint(d);
                    }
                    if(ch==-1)break;
                }
            }
        }finally{conn.disconnect();}
        if(n<100)throw new IOException("Daftar tidak lengkap");
        if(!Preferences.store(c).getBoolean("phishing",false))return "Nonaktif";
        Arrays.sort(a,0,n);
        AtomicFile target=file(c);FileOutputStream raw=target.startWrite();
        try{
            DataOutputStream out=new DataOutputStream(new BufferedOutputStream(raw));
            out.writeInt(n);for(int i=0;i<n;i++)out.writeLong(a[i]);out.flush();target.finishWrite(raw);
        }catch(IOException e){target.failWrite(raw);throw e;}
        Preferences.store(c).edit().putLong("feedTime",System.currentTimeMillis()).apply();
        Policy.threats=Arrays.copyOf(a,n);
        return n+" aturan phishing dimuat";
    }
    static synchronized void disable(Context c){
        Policy.threats=new long[0];file(c).delete();Preferences.store(c).edit().remove("feedTime").apply();
    }
}
