package id.wok.antiiklan;

import java.util.ArrayDeque;
import java.text.SimpleDateFormat;
import java.util.Locale;
import java.util.Date;

final class BlockLog {
    private static final ArrayDeque<Entry> events=new ArrayDeque<>();
    private static final class Entry {
        final long time=System.currentTimeMillis();
        final String rule;
        final boolean alias;
        Entry(String rule,boolean alias){this.rule=rule;this.alias=alias;}
    }
    static synchronized void add(String rule,boolean alias) {
        if(events.size()==100) events.removeLast();
        events.addFirst(new Entry(rule,alias));
    }
    static synchronized void clear(){events.clear();}
    static synchronized int size(){return events.size();}
    static String render(boolean csv) {
        Entry[] copy;
        synchronized(BlockLog.class){copy=events.toArray(new Entry[0]);}
        SimpleDateFormat fmt=new SimpleDateFormat(csv?"yyyy-MM-dd HH:mm:ss Z":"dd MMM HH:mm:ss",Locale.getDefault());
        StringBuilder out=new StringBuilder(csv?"waktu,jenis,aturan_domain\r\n":"");
        for(Entry e:copy) {
            out.append(fmt.format(new Date(e.time))).append(csv?",":"   ·   ")
               .append(e.alias?"CNAME":"DNS").append(csv?",":"\n")
               .append(e.rule).append(csv?"\r\n":"\n\n");
        }
        return out.toString();
    }
}
