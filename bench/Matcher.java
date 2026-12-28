import java.util.*;
import java.nio.file.*;
class Matcher {
    public static void main(String[] args)throws Exception{
        Set<String> rules=new HashSet<>();
        for(String s:Files.readAllLines(Paths.get("blocklist/domains.txt")))
            if(!s.trim().isEmpty()&&!s.startsWith("#"))rules.add(s.trim());
        String[] samples={"pagead2.googlesyndication.com","play.googleapis.com","a.b.doubleclick.net","mediafire.com"};
        for(int j=0;j<4;j++){
            long start=System.nanoTime();
            int hits=0;
            for(int i=0;i<400000;i++){
                String s=samples[i%4];
                while(true){
                    if(rules.contains(s)){hits++;break;}
                    int dot=s.indexOf('.');
                    if(dot<0)break;
                    s=s.substring(dot+1);
                }
            }
            if(hits!=200000)throw new AssertionError();
            System.out.println("Java suffix ns/op: "+(System.nanoTime()-start)/400000);
        }
    }
}
