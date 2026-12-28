#!/usr/bin/env python3
"""Verify the APK ZIP structure, v2 signing block, content digests and DEX header."""
import zipfile, struct, hashlib, zlib, sys
from cryptography import x509
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import padding
data=open(sys.argv[1],'rb').read()
U32=lambda b,o:struct.unpack_from('<I',b,o)[0]
U64=lambda b,o:struct.unpack_from('<Q',b,o)[0]
def lp(b,pos=0):
    n=U32(b,pos); end=pos+4+n
    assert end<=len(b)
    return b[pos+4:end],end
eo=data.rindex(b'PK\x05\x06'); cd=U32(data,eo+16)
assert data[cd-16:cd]==b'APK Sig Block 42'
size=U64(data,cd-24); start=cd-size-8
assert U64(data,start)==size
pair_len=U64(data,start+8); assert U32(data,start+16)==0x7109871a
v=data[start+20:start+16+pair_len]
signers,pos=lp(v); assert pos==len(v)
signer,pos=lp(signers); assert pos==len(signers)
signed,pos=lp(signer); signs,pos=lp(signer,pos); pub,pos=lp(signer,pos); assert pos==len(signer)
sigrecord,_=lp(signs); assert U32(sigrecord,0)==0x0103
signature,_=lp(sigrecord,4)
digests,pos=lp(signed); certs,pos=lp(signed,pos); attribs,pos=lp(signed,pos); assert pos==len(signed)
record,_=lp(digests); assert U32(record,0)==0x0103; expected,_=lp(record,4)
certder,_=lp(certs); cert=x509.load_der_x509_certificate(certder)
publickey=cert.public_key()
assert pub==publickey.public_bytes(serialization.Encoding.DER,serialization.PublicFormat.SubjectPublicKeyInfo)
publickey.verify(signature,signed,padding.PKCS1v15(),hashes.SHA256())
corrected=bytearray(data[eo:]); struct.pack_into('<I',corrected,16,start)
chunks=[]
for sec in (data[:start],data[cd:eo],corrected):
    for i in range(0,len(sec),1048576):
        chunk=sec[i:i+1048576]
        chunks.append(hashlib.sha256(b'\xa5'+struct.pack('<I',len(chunk))+chunk).digest())
assert expected==hashlib.sha256(b'\x5a'+struct.pack('<I',len(chunks))+b''.join(chunks)).digest()
print('APK v2 signature and content digest: valid (cryptographic verification)')
with zipfile.ZipFile(sys.argv[1]) as z:
    assert z.testzip() is None
    dex=z.read('classes.dex')
    assert dex.startswith(b'dex\n035\0')
    assert U32(dex,32)==len(dex) and U32(dex,36)==112
    assert dex[12:32]==hashlib.sha1(dex[32:]).digest()
    assert U32(dex,8)==zlib.adler32(dex[12:])
    manifest=z.read('AndroidManifest.xml')
    assert U32(manifest,4)==len(manifest) and manifest[:2]==b'\x03\x00'
    print('ZIP, manifest header, DEX checksum: valid')
print('Note: no Android device/emulator runtime test performed.')
