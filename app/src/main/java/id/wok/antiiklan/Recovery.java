package id.wok.antiiklan;
import android.content.*;
import android.app.*;
import android.net.*;
import android.os.SystemClock;
public final class Recovery extends BroadcastReceiver {
    static void retry(Context c){
        if(!Preferences.store(c).getBoolean("recover",false))return;
        long now=System.currentTimeMillis();
        if(now-Preferences.store(c).getLong("retry",0)<900000)return;
        Preferences.store(c).edit().putLong("retry",now).apply();
        PendingIntent p=PendingIntent.getBroadcast(c,92,new Intent(c,Recovery.class),PendingIntent.FLAG_IMMUTABLE);
        c.getSystemService(AlarmManager.class).set(AlarmManager.ELAPSED_REALTIME,SystemClock.elapsedRealtime()+60000,p);
    }
    @Override public void onReceive(Context c,Intent i){
        if(!Preferences.store(c).getBoolean("recover",false)||DnsVpnService.running||
            c.getSharedPreferences("vpn_diagnostics",0).getBoolean("userStopped",true))return;
        try{
            if(VpnService.prepare(c)!=null)return;
            ConnectivityManager m=c.getSystemService(ConnectivityManager.class);
            NetworkCapabilities caps=m.getNetworkCapabilities(m.getActiveNetwork());
            if(caps!=null&&caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN))return;
            c.startForegroundService(new Intent(c,DnsVpnService.class));
        }catch(RuntimeException e){DnsVpnService.recordError(c,"Pemulihan dibatasi sistem. Buka aplikasi.");}
    }
}
