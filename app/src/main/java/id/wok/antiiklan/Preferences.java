package id.wok.antiiklan;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.HashSet;
import java.util.Set;

final class Preferences {
    static SharedPreferences store(Context context) {
        return context.getSharedPreferences("antiads_options", Context.MODE_PRIVATE);
    }
    static boolean gaming(Context context) { return store(context).getBoolean("gaming", true); }
    static void gaming(Context context, boolean enabled) {
        store(context).edit().putBoolean("gaming", enabled).apply();
    }
    static Set<String> whitelist(Context context) {
        return new HashSet<>(store(context).getStringSet("whitelist", new HashSet<>()));
    }
    static void whitelist(Context context, Set<String> packages) {
        store(context).edit().putStringSet("whitelist", new HashSet<>(packages)).apply();
    }
    static boolean deferBackgroundUpdates(Context context) {
        return gaming(context) && DnsVpnService.running;
    }

    static void load(Context c){
        SharedPreferences s=store(c);
        int m=s.getInt("mode",gaming(c)?1:0);
        int smart=s.getInt("smart",-1);
        boolean redirect=smart<0?(m==2||m==3||m==4&&s.getBoolean("redirect",true)):smart==1;
        Policy.live=new Policy(m,s.getString("deny",""),s.getString("allow",""),redirect,s.getBoolean("tracker",true),true);
    }
}
