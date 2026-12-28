package id.wok.antiiklan;
import java.util.*;
class PolicyTest {
 public static void main(String[] args)throws Exception{
    DomainRules r=DomainRules.parse(new java.io.StringReader("ads.example.org"));
    for(int i=0;i<5;i++){
        Policy.live=new Policy(i,"extra.example.org","good.ads.example.org",true,true);
        assert !r.blocks("good.ads.example.org") && r.blocks("x.extra.example.org");
        assert r.blocks("x.popads.net")==(i>=2);
        assert r.blocks("x.google-analytics.com")==(i>=3);
        assert !r.blocks("mediafire.com");
    }
    Policy.threats=new long[]{Policy.fingerprint("phishing.invalid")};
    assert r.blocks("phishing.invalid")&&!r.blocks("other.invalid");
    byte[] original="configuration".getBytes();
    char[] pass="only-for-unit-test".toCharArray();
    byte[] sealed=BackupCipher.seal(original,pass);
    assert Arrays.equals(original,BackupCipher.open(sealed,pass));
    sealed[29]^=1;
    try{BackupCipher.open(sealed,pass);throw new AssertionError();}
    catch(javax.crypto.AEADBadTagException expected){}
    System.out.println("Profiles, allow, deny, threat matching and backup checks passed");
 }
}
