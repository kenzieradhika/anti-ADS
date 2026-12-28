"""Run the actual update checks against fake Android package metadata (Java 17+)."""
import pathlib, tempfile, subprocess
source = pathlib.Path("app/src/main/java/id/wok/antiiklan/UpdateManager.java").read_text()
methods = source[source.index("    static void verifyArchive"):source.index("    static void notifyAvailable")]
test = """
import java.io.*;
import java.util.Arrays;
import java.security.MessageDigest;
class Check {
    static class Signature {
        byte id;
        Signature(int id){this.id=(byte)id;}
        byte[] toByteArray(){return new byte[]{id};}
    }
    static class PackageInfo {
        String packageName="app";
        PackageInfo signingInfo=this;
        Signature[] signatures={new Signature(1)};
        long version=8;
        long getLongVersionCode(){return version;}
        Signature[] getApkContentsSigners(){return signatures;}
    }
    static class PackageManager {
        static int GET_SIGNATURES=1,GET_SIGNING_CERTIFICATES=2;
        PackageInfo old=new PackageInfo(), apk=new PackageInfo();
        boolean noArchive, legacy;
        PackageManager(){old.version=7;}
        PackageInfo getPackageInfo(String name,int flags){return old;}
        PackageInfo getPackageArchiveInfo(String path,int flags){
            legacy=flags==1;
            return !legacy && noArchive?null:apk;
        }
    }
    static class Context extends PackageManager {
        PackageManager getPackageManager(){return this;}
        String getPackageName(){return "app";}
    }
""" + methods + """
    static void run(Context c,String error,boolean fallback) throws Exception {
        c.legacy=false;
        try {verifyArchive(c,new File("test.apk"),8);if(error!=null)throw new AssertionError(error);}
        catch(IOException ex){if(error==null||!ex.getMessage().contains(error))throw ex;}
        if(c.legacy!=fallback)throw new AssertionError("unexpected fallback");
    }
    public static void main(String[] args)throws Exception{
        Context c=new Context();
        run(c,null,false);
        c.noArchive=true;run(c,null,true);
        c.noArchive=false;c.apk.signingInfo=null;run(c,null,true);
        c.apk.signatures=new Signature[]{new Signature(2)};run(c,"berbeda",true);
        c.apk.signingInfo=c.apk;run(c,"berbeda",false);
        c.apk.signatures=null;run(c,"tidak terbaca",true);
        c.apk.packageName="wrong";run(c,"Nama paket",false);
        c.apk.packageName="app";c.apk.version=9;run(c,"Kode versi",false);
        c.old.version=8;run(c,"terpasang",false);
        System.out.println("9 update checks passed");
    }
}
"""
with tempfile.TemporaryDirectory() as tmp:
    p=pathlib.Path(tmp)/"Check.java"
    p.write_text(test)
    subprocess.run(["java",str(p)],check=True)
