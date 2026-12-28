package id.wok.antiiklan;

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

    private DomainRules(Set<String> domains) { this.domains = domains; }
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

    private static boolean valid(String domain) {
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
        if (name == null) return null;
        String current = name.toLowerCase(Locale.ROOT);
        while (true) {
            if (domains.contains(current)) return current;
            int dot = current.indexOf('.');
            if (dot < 0) return null;
            current = current.substring(dot + 1);
        }
    }

    int size() { return domains.size(); }
}
