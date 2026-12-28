package id.wok.antiiklan;

import android.content.Context;
import android.util.AtomicFile;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.HttpsURLConnection;

/** Local fallback plus periodic HTTPS refresh from the project repository. */
final class BlocklistStore {
    private static final String URL = "https://raw.githubusercontent.com/kenzieradhika/anti-ADS/main/blocklist/domains.txt";
    private static final int MAX_BYTES = 256 * 1024;
    private static final long PERIOD = 24L * 60L * 60L * 1000L;
    private static volatile DomainRules current;
    private static final Object LOCK = new Object();

    private static AtomicFile file(Context context) {
        return new AtomicFile(new File(context.getFilesDir(), "blocklist-domains-32.txt"));
    }

    static DomainRules get(Context context) {
        DomainRules cached = current;
        if (cached != null) return cached;
        synchronized (LOCK) {
            if (current != null) return current;
            try (FileInputStream in = file(context).openRead()) {
                current = DomainRules.parse(new InputStreamReader(
                        new ByteArrayInputStream(readBounded(in)), StandardCharsets.UTF_8));
            } catch (IOException e) {
                try (InputStream in = context.getAssets().open("domains.txt")) {
                    current = DomainRules.parse(new InputStreamReader(in, StandardCharsets.UTF_8));
                } catch (IOException bad) { current = DomainRules.empty(); }
            }
            return current;
        }
    }

    private static AtomicFile previous(Context c){return new AtomicFile(new File(c.getFilesDir(),"previous.rules"));}
    private static void persist(AtomicFile file,byte[] bytes)throws IOException{
        FileOutputStream out=file.startWrite();
        try{out.write(bytes);file.finishWrite(out);}
        catch(IOException|RuntimeException e){file.failWrite(out);throw e;}
    }
    static String rollback(Context c)throws IOException{
        synchronized(LOCK){
            if(!previous(c).getBaseFile().exists())return "Belum ada daftar sebelumnya.";
            byte[] data;
            try(InputStream in=previous(c).openRead()){data=readBounded(in);}
            DomainRules verified=DomainRules.parse(new InputStreamReader(new ByteArrayInputStream(data),StandardCharsets.UTF_8));
            persist(file(c),data);current=verified;
            c.getSharedPreferences("blocklist32",0).edit().remove("etag").putLong("last",System.currentTimeMillis()).apply();
            return "Daftar sebelumnya dipulihkan selama 24 jam.";
        }
    }

    static void reset(Context context)throws IOException {
        synchronized(LOCK){
            DomainRules rules;
            try(InputStream in=context.getAssets().open("domains.txt")){
                rules=DomainRules.parse(new InputStreamReader(in,StandardCharsets.UTF_8));
            }
            file(context).delete();current=rules;
            context.getSharedPreferences("blocklist32",0).edit().remove("etag").putLong("last",System.currentTimeMillis()).apply();
        }
    }

    static long lastRefresh(Context context) {
        return context.getSharedPreferences("blocklist32", Context.MODE_PRIVATE).getLong("last", 0);
    }

    static boolean refresh(Context context, boolean force) throws IOException {
        get(context); // publish local rules first; reader threads never wait on network I/O
        synchronized (LOCK) {
            long now = System.currentTimeMillis();
            long before = lastRefresh(context);
            if (!force && before > 0 && now >= before && now - before < PERIOD) return false;
            // Fixed HTTPS origin and no redirects or arbitrary host names.
            HttpsURLConnection conn = (HttpsURLConnection)new URL(URL).openConnection();
            conn.setConnectTimeout(8000); conn.setReadTimeout(10000);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("User-Agent", "AntiADS-Android");
            String etag = context.getSharedPreferences("blocklist32", Context.MODE_PRIVATE).getString("etag", "");
            if (!etag.isEmpty() && file(context).getBaseFile().isFile()) conn.setRequestProperty("If-None-Match", etag);
            try {
                int code = conn.getResponseCode();
                if (code == 304) {
                    context.getSharedPreferences("blocklist32", Context.MODE_PRIVATE).edit().putLong("last", now).apply();
                    return false;
                }
                if (code != 200) throw new IOException("HTTP " + code);
                byte[] bytes;
                try (InputStream in = conn.getInputStream()) { bytes = readBounded(in); }
                DomainRules validated = DomainRules.parse(new InputStreamReader(
                        new ByteArrayInputStream(bytes), StandardCharsets.UTF_8));
                AtomicFile target = file(context);
                try(InputStream prior=target.getBaseFile().isFile()?target.openRead():context.getAssets().open("domains.txt")){
                    byte[] old=readBounded(prior);
                    if(!java.util.Arrays.equals(bytes,old))persist(previous(context),old);
                }
                FileOutputStream out = target.startWrite();
                try { out.write(bytes); target.finishWrite(out); }
                catch (IOException | RuntimeException e) { target.failWrite(out); throw e; }
                current = validated;
                context.getSharedPreferences("blocklist32", Context.MODE_PRIVATE).edit()
                        .putLong("last", now).putString("etag", conn.getHeaderField("ETag")).apply();
                return true;
            } finally { conn.disconnect(); }
        }
    }

    private static byte[] readBounded(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int n;
        while ((n = in.read(buffer)) != -1) {
            if (n > MAX_BYTES - out.size()) throw new IOException("Daftar blokir terlalu besar");
            out.write(buffer,0,n);
        }
        return out.toByteArray();
    }
}
