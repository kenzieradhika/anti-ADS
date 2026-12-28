package id.wok.antiiklan;
import javax.crypto.*;
import javax.crypto.spec.*;
import java.nio.ByteBuffer;
import java.security.SecureRandom;

final class BackupCipher {
    private static Cipher cipher(int mode,char[] password,byte[] salt,byte[] iv)throws Exception{
        PBEKeySpec spec=new PBEKeySpec(password,salt,600000,256);
        try{
            SecretKey key=SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec);
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode,new SecretKeySpec(key.getEncoded(),"AES"),new GCMParameterSpec(128,iv));
            return cipher;
        }finally{spec.clearPassword();}
    }
    static byte[] seal(byte[] data,char[] password)throws Exception{
        SecureRandom r=new SecureRandom();
        byte[] salt=new byte[16],iv=new byte[12];r.nextBytes(salt);r.nextBytes(iv);
        byte[] payload=cipher(Cipher.ENCRYPT_MODE,password,salt,iv).doFinal(data);
        return ByteBuffer.allocate(28+payload.length).put(salt).put(iv).put(payload).array();
    }
    static byte[] open(byte[] data,char[] password)throws Exception{
        if(data.length<44)throw new java.io.IOException();
        byte[] salt=new byte[16],iv=new byte[12];
        ByteBuffer.wrap(data).get(salt).get(iv);
        return cipher(Cipher.DECRYPT_MODE,password,salt,iv).doFinal(data,28,data.length-28);
    }
}
