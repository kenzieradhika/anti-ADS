package id.wok.antiiklan;
import java.io.StringReader;
public class BlockLogTest {
    public static void main(String[] args)throws Exception {
        DomainRules r=DomainRules.parse(new StringReader("ads.example.org"));
        if(!"ads.example.org".equals(r.match("private.ads.example.org")))throw new AssertionError();
        for(int i=0;i<105;i++)BlockLog.add("ads"+i+".test",i%2==0);
        String csv=BlockLog.render(true);
        if(BlockLog.size()!=100||csv.split("\r\n").length!=101||
            !csv.split("\r\n")[1].endsWith(",CNAME,ads104.test")||
            !csv.contains(",DNS,ads5.test")||csv.contains(",ads4.test"))throw new AssertionError();
        BlockLog.clear();
        if(!BlockLog.render(false).isEmpty())throw new AssertionError();
        System.out.println("Rule privacy, limit, ordering, CSV, clear passed");
    }
}
