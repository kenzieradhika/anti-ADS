package id.wok.antiiklan;
import android.content.*;
import android.net.ConnectivityManager;
import android.os.Build;
import java.net.*;
import java.time.LocalDate;
import java.util.*;

final class Monitor {
    static final java.util.concurrent.atomic.AtomicLong redirects=new java.util.concurrent.atomic.AtomicLong();
    static volatile boolean enabled;
    static final ArrayDeque<String> recent=new ArrayDeque<>();
    static final Map<String,Integer> hits=new HashMap<>();

    static synchronized void clear(){enabled=false;recent.clear();}
    static synchronized String[] rows(){return recent.toArray(new String[0]);}
    static void inspect(Context c,DnsPacket p,String name){
        if(name==null)return;

        if(!enabled)return;
        String app="UID tak tersedia";
        if(Build.VERSION.SDK_INT>=29)try{
            byte[] ip={(byte)(p.sourceIp>>>24),(byte)(p.sourceIp>>>16),(byte)(p.sourceIp>>>8),(byte)p.sourceIp};
            int uid=c.getSystemService(ConnectivityManager.class).getConnectionOwnerUid(17,
                new InetSocketAddress(InetAddress.getByAddress(ip),p.sourcePort),
                new InetSocketAddress(InetAddress.getByAddress(new byte[]{10,77,0,1}),53));
            if(uid>=0){String[] a=c.getPackageManager().getPackagesForUid(uid);
                app=a!=null&&a.length==1?a[0]:"UID "+uid;}
        }catch(Exception ignored){}
        synchronized(Monitor.class){
            if(!enabled)return;
            if(recent.size()==50)recent.removeLast();
            recent.addFirst(name+"\n"+app);
        }
    }
    private static long lastFlush,lastWarning;
    private static int today;
    private static String day="";
    static synchronized void record(Context c,String rule,boolean alias){
        if(Policy.live.redirect&&Policy.pops.contains(rule))redirects.incrementAndGet();
        BlockLog.add(rule,alias);
        if(Policy.risk(rule)&&System.currentTimeMillis()-lastWarning>60000){
            lastWarning=System.currentTimeMillis();
            new android.os.Handler(c.getMainLooper()).post(()->android.widget.Toast.makeText(c.getApplicationContext(),"Anti-ADS memblokir domain terindikasi phishing",1).show());
        }
        if(hits.size()<256||hits.containsKey(rule))hits.put(rule,hits.getOrDefault(rule,0)+1);
        String d=LocalDate.now().toString();
        if(!day.equals(d)){
            flush(c);day=d;today=c.getSharedPreferences("counts",0).getInt(d,0);
        }
        today++;
        if(android.os.SystemClock.elapsedRealtime()-lastFlush>60000||today==1)flush(c);
    }
    static synchronized void flush(Context c){
        if(day.isEmpty())return;
        lastFlush=android.os.SystemClock.elapsedRealtime();
        SharedPreferences s=c.getSharedPreferences("counts",0);
        SharedPreferences.Editor e=s.edit().putInt(day,today);
        String cutoff=LocalDate.now().minusDays(6).toString();
        for(String k:s.getAll().keySet())if(k.compareTo(cutoff)<0)e.remove(k);
        e.apply();
    }
    static synchronized String chart(Context c){
        flush(c);
        SharedPreferences s=c.getSharedPreferences("counts",0);
        int[] values=new int[7];int max=1,sum=0;
        LocalDate end=LocalDate.now();
        for(int i=0;i<7;i++){values[i]=s.getInt(end.minusDays(6-i).toString(),0);max=Math.max(max,values[i]);sum+=values[i];}
        StringBuilder out=new StringBuilder("7 hari  ·  "+sum+" blokir lokal\n\n");
        for(int i=0;i<7;i++){
            out.append(end.minusDays(6-i).toString().substring(5)).append("  ");
            for(int k=0;k<Math.ceil(10.0*values[i]/max);k++)out.append('▰');
            out.append("  ").append(values[i]).append('\n');
        }
        out.append("\nTeratas selama proses ini\n");
        hits.entrySet().stream().sorted((a,b)->Integer.compare(b.getValue(),a.getValue())).limit(8)
          .forEach(e->out.append(e.getValue()).append(" × ").append(e.getKey()).append(" · ").append(Policy.category(e.getKey())).append('\n'));
        return out.toString();
    }
}
