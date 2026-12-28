package id.wok.antiiklan;
import java.io.*;
public class RustTest {
 public static void main(String[] args)throws Exception {
    assert RustIndex.loaded;
    DomainRules r=DomainRules.parse(new FileReader("blocklist/domains.txt"));
    Policy.live=new Policy(1,"custom.example","allow.doubleclick.net",true,true,true);
    assert "popads.net".equals(r.match("AD.POPADS.NET"));
    assert !r.blocks("notpopads.net")&&!r.blocks("allow.doubleclick.net");
    assert "custom.example".equals(r.match("custom.example"));
    assert r.blocks("a.doubleclick.net")&&!r.blocks("mediafire.com");
    for(String d:java.nio.file.Files.readAllLines(java.nio.file.Paths.get("blocklist/domains.txt"))){
        if(d.isEmpty()||d.startsWith("#"))continue;
        for(String q:new String[]{d,"sub."+d,"x"+d,d+".test"}){
            String result=r.match(q);RustIndex.loaded=false;
            assert java.util.Objects.equals(result,r.match(q)):q;
            RustIndex.loaded=true;
        }
    }
    System.out.println("JNI Rust and Java parity passed");
 }
}
