package id.wok.antiiklan;

import android.app.KeyguardManager;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.Build;
import java.io.*;
import java.time.LocalDate;
import java.security.MessageDigest;
import java.util.*;
import org.json.*;

final class Security {
    static boolean secure(Context c){return c.getSystemService(KeyguardManager.class).isDeviceSecure();}
    static boolean patch(){
        try{return !LocalDate.parse(Build.VERSION.SECURITY_PATCH).isBefore(LocalDate.now().minusMonths(6));}
        catch(Exception ignored){return false;}
    }
    static String report(Context c){
        SharedPreferences s=Preferences.store(c);
        boolean[] checks={secure(c),patch(),DnsVpnService.running&&!Policy.paused(),BlocklistStore.get(c).size()>0,
            s.getLong("backup",0)>0,s.getLong("audit",0)>System.currentTimeMillis()-30L*86400000,
            s.getLong("current",0)>System.currentTimeMillis()-7L*86400000};
        String[] names={"Kunci layar","Patch dalam 6 bulan","VPN Anti-ADS aktif","Aturan lokal tersedia",
            "Pernah menyimpan backup","Audit izin dalam 30 hari","Versi terbaru dikonfirmasi dalam 7 hari"};
        int ok=0;
        StringBuilder b=new StringBuilder("Android "+Build.VERSION.RELEASE+" · Patch "+Build.VERSION.SECURITY_PATCH+"\nAnti-ADS 4.1\n");
        for(int i=0;i<checks.length;i++){if(checks[i])ok++;b.append(checks[i]?"\n✓  ":"\n–  ").append(names[i]);}
        return ok+" / "+checks.length+" pemeriksaan terpenuhi\n"+b+
            (patch()?"":"\n\nPeriksa pembaruan sistem. Patch lama atau tidak terbaca.")+
            "\n\nSkor daftar periksa, bukan jaminan bebas malware.";
    }
    private static final Set<String> sensitive=new HashSet<>(Arrays.asList("CAMERA","RECORD_AUDIO","READ_CONTACTS",
        "WRITE_CONTACTS","READ_SMS","SEND_SMS","RECEIVE_SMS","ACCESS_FINE_LOCATION","ACCESS_COARSE_LOCATION",
        "ACCESS_BACKGROUND_LOCATION","READ_EXTERNAL_STORAGE","WRITE_EXTERNAL_STORAGE","READ_CALL_LOG",
        "REQUEST_INSTALL_PACKAGES","SYSTEM_ALERT_WINDOW","MANAGE_EXTERNAL_STORAGE","READ_PHONE_STATE","READ_MEDIA_IMAGES"));
    static String permissions(PackageInfo p,boolean installed){
        StringBuilder b=new StringBuilder();
        int count=0;
        if(p.requestedPermissions!=null)for(int i=0;i<p.requestedPermissions.length;i++){
            String permission=p.requestedPermissions[i];
            String n=permission.substring(permission.lastIndexOf('.')+1);
            if(!sensitive.contains(n))continue;
            boolean granted=p.requestedPermissionsFlags!=null&&(p.requestedPermissionsFlags[i]&PackageInfo.REQUESTED_PERMISSION_GRANTED)!=0;
            b.append("\n").append(n);
            if(installed)b.append(granted?" · diberikan":" · diminta");
            count++;
        }
        return count==0?"Tidak ada izin dalam daftar pemeriksaan.":count+" izin sensitif"+(count>=4?" · tinjau kebutuhan":"")+b;
    }
    static String audit(Context c){
        PackageManager pm=c.getPackageManager();
        Set<String> unique=new HashSet<>();
        ArrayList<String> results=new ArrayList<>();
        for(ResolveInfo a:pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)){
            String pkg=a.activityInfo.packageName;
            if(!unique.add(pkg))continue;
            try{
                PackageInfo p=pm.getPackageInfo(pkg,PackageManager.GET_PERMISSIONS);
                String installer=pm.getInstallerPackageName(pkg);
                boolean system=(p.applicationInfo.flags&ApplicationInfo.FLAG_SYSTEM)!=0;
                String source=system?"Sistem":installer==null?"Sumber tidak diketahui":installer;
                String perms=permissions(p,true);
                if(!system||!perms.startsWith("Tidak"))results.add(a.loadLabel(pm)+"\n"+pkg+"\n"+source+"\n"+perms);
            }catch(Exception ignored){}
        }
        if(results.isEmpty())return "Tidak ada aplikasi peluncur yang dapat diperiksa.";
        Collections.sort(results);
        Preferences.store(c).edit().putLong("audit",System.currentTimeMillis()).apply();
        return "Aplikasi yang terlihat · "+results.size()+"\nIzin sensitif atau asal tidak diketahui perlu ditinjau. Ini bukan bukti malware.\n\n"+String.join("\n\n",results);
    }
    static String scan(Context c,Uri uri)throws Exception{
        File temp=File.createTempFile("audit-",".apk",c.getCacheDir());
        try{
            MessageDigest md=MessageDigest.getInstance("SHA-256");
            try(InputStream in=c.getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(temp)){
                byte[] buf=new byte[32768]; int size=0;
                for(int n;(n=in.read(buf))!=-1;){
                    size+=n;if(size>268435456)throw new IOException("Batas APK 256 MB");
                    out.write(buf,0,n);md.update(buf,0,n);
                }
            }
            StringBuilder hash=new StringBuilder();
            for(byte b:md.digest())hash.append(String.format(Locale.ROOT,"%02x",b&255));
            PackageInfo p=c.getPackageManager().getPackageArchiveInfo(temp.getPath(),PackageManager.GET_PERMISSIONS|PackageManager.GET_SIGNING_CERTIFICATES);
            if(p==null)throw new IOException("APK tidak terbaca");
            Set<String> hashes=Preferences.store(c).getStringSet("hashes",Collections.emptySet());
            String risk=hashes.contains(hash.toString())?"PERINGATAN · Hash cocok dengan daftar risiko. Jangan instal.":hashes.isEmpty()?
                "Belum ada basis hash. Impor daftar SHA-256 untuk membandingkan.":"Tidak cocok dengan "+hashes.size()+" hash lokal. Ini tidak menjamin keamanan.";
            return risk+"\n\n"+p.packageName+" · "+p.versionName+"\n"+permissions(p,false)+"\n\nSHA-256\n"+hash;
        }finally{temp.delete();}
    }
    static String hashes(Context c,Uri uri)throws Exception {
        String input=new String(read(c,uri,1024*1024),java.nio.charset.StandardCharsets.UTF_8);
        Set<String> set=new HashSet<>();
        for(String line:input.split("\n")){
            line=line.trim().toLowerCase(Locale.ROOT);
            if(line.startsWith("#")||line.isEmpty())continue;
            if(!line.matches("[0-9a-f]{64}")||set.size()>=10000)throw new IOException("Gunakan satu SHA-256 per baris, maksimal 10.000.");
            set.add(line);
        }
        if(set.isEmpty())throw new IOException("Daftar kosong");
        Preferences.store(c).edit().putStringSet("hashes",set).apply();
        return set.size()+" hash diimpor";
    }
    static byte[] read(Context c,Uri uri,int max)throws Exception{
        try(InputStream in=c.getContentResolver().openInputStream(uri);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[8192];
            for(int n;(n=in.read(buf))!=-1;){if(out.size()+n>max)throw new IOException("File terlalu besar");out.write(buf,0,n);}
            return out.toByteArray();
        }
    }
    static void write(Context c,Uri uri,byte[] bytes)throws Exception{
        try(OutputStream out=c.getContentResolver().openOutputStream(uri,"wt")){out.write(bytes);}
    }
    static String backup(Context c,Uri uri,boolean restore,char[] password)throws Exception{
        SharedPreferences s=Preferences.store(c),v=c.getSharedPreferences("visual",0);
        try{
            if(!restore){
                JSONObject j=new JSONObject().put("format",1).put("mode",Policy.live.mode)
                    .put("theme",v.getInt("theme",0)).put("system",v.getBoolean("system",false))
                    .put("allow",s.getString("allow","")).put("deny",s.getString("deny",""))
                    .put("smart",s.getInt("smart",-1)).put("tracker",s.getBoolean("tracker",true)).put("redirect",s.getBoolean("redirect",true))
                    .put("whitelist",new JSONArray(Preferences.whitelist(c)));
                write(c,uri,BackupCipher.seal(j.toString().getBytes("UTF-8"),password));
                s.edit().putLong("backup",System.currentTimeMillis()).apply();
                return "Backup tersimpan. Simpan kata sandi secara terpisah.";
            }
            JSONObject j=new JSONObject(new String(BackupCipher.open(read(c,uri,262144),password),"UTF-8"));
            int mode=j.getInt("mode"),theme=j.getInt("theme");
            if(j.getInt("format")!=1||mode<0||mode>=5||theme<0||theme>=4)throw new IOException();
            String deny=j.getString("deny"),allow=j.getString("allow");
            int smart=j.optInt("smart",-1);if(smart < -1||smart>1)throw new IOException();
            boolean tracker=j.getBoolean("tracker"),redirect=j.getBoolean("redirect"),system=j.getBoolean("system");
            new Policy(mode,deny,allow,redirect,tracker);
            JSONArray a=j.getJSONArray("whitelist");Set<String> list=new HashSet<>();
            if(a.length()>1000)throw new IOException();
            for(int i=0;i<a.length();i++){String n=a.getString(i);if(!n.matches("[a-zA-Z0-9_.]{1,255}"))throw new IOException();list.add(n);}
            SharedPreferences.Editor edit=s.edit();if(smart<0)edit.remove("smart");else edit.putInt("smart",smart);
            edit.putInt("mode",mode).putBoolean("gaming",mode==1).putString("deny",deny).putString("allow",allow)
                .putBoolean("tracker",tracker).putBoolean("redirect",redirect).putStringSet("whitelist",list).apply();
            v.edit().putInt("theme",theme).putBoolean("system",system).apply();
            Preferences.load(c);
            return "Dipulihkan. Buka ulang aplikasi dan aktifkan ulang VPN.";
        }finally{Arrays.fill(password,'\0');}
    }
}
