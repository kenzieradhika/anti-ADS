package id.wok.antiiklan;
import android.app.PendingIntent;
import android.content.*;
import android.net.VpnService;
import android.os.Build;
import android.service.quicksettings.*;

public final class QuickTile extends TileService {
    static void changed(Context c){
        try{requestListeningState(c,new ComponentName(c,QuickTile.class));}catch(RuntimeException ignored){}
    }
    @Override public void onStartListening(){super.onStartListening();sync();}
    private void sync(){
        Tile t=getQsTile();if(t==null)return;
        t.setState(DnsVpnService.running?Tile.STATE_ACTIVE:Tile.STATE_INACTIVE);
        t.setLabel(Policy.paused()?"Anti-ADS · Jeda":"Anti-ADS");t.updateTile();
    }
    @Override public void onClick(){
        super.onClick();
        if(isLocked()){unlockAndRun(this::toggle);return;}
        toggle();
    }
    private void toggle(){
        if(Preferences.store(this).getBoolean("lock",false)||VpnService.prepare(this)!=null){
            Intent open=new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if(Build.VERSION.SDK_INT>=34)startActivityAndCollapse(PendingIntent.getActivity(this,80,open,PendingIntent.FLAG_IMMUTABLE));
            else startActivityAndCollapse(open);
            return;
        }
        if(DnsVpnService.running)DnsVpnService.stopByUser(this);
        else try{startForegroundService(new Intent(this,DnsVpnService.class));}
        catch(RuntimeException e){android.widget.Toast.makeText(this,"Buka Anti-ADS untuk mengaktifkan VPN",1).show();}
        sync();
    }
}
