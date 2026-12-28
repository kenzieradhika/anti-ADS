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
    static synchronized String[] rules(){
        java.util.LinkedHashSet<String> names=new java.util.LinkedHashSet<>();
        for(Entry e:events)names.add(e.rule);
        return names.toArray(new String[0]);
    }
    static synchronized String json(){
        StringBuilder b=new StringBuilder("[");
        for(Entry e:events){
            if(b.length()>1)b.append(',');
            b.append("{\"time_ms\":").append(e.time).append(",\"type\":\"").append(e.alias?"CNAME":"DNS")
             .append("\",\"rule\":\"").append(e.rule).append("\"}");
        }
        return b.append(']').toString();
    }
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
