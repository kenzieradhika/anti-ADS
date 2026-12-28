#!/usr/bin/env python3
"""Build the original Anti Iklan Wok Android helper without an Android SDK.
Requires Python 3 and cryptography. Outputs an APK signed using APK Signature Scheme v2.
"""
import os, struct, hashlib, zlib, zipfile, io, datetime, pathlib
from cryptography import x509
from cryptography.x509.oid import NameOID
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import rsa, padding

def u16(n): return struct.pack('<H',n & 65535)
def u32(n): return struct.pack('<I',n & 0xffffffff)
def p32(*v): return b''.join(u32(x) for x in v)
def leb(n):
    out=bytearray()
    while n>=128: out.append((n&127)|128); n>>=7
    out.append(n); return bytes(out)
def align(b,n=4):
    while len(b)%n: b.append(0)
def utf16len(s): return len(s.encode('utf-16-le'))//2

ACT='Landroid/app/Activity;'; MAIN='Lid/wok/antiiklan/MainActivity;'
OBJ='Ljava/lang/Object;'; STR='Ljava/lang/String;'; CH='Ljava/lang/CharSequence;'
VIEW='Landroid/view/View;'; VG='Landroid/view/ViewGroup;'; LL='Landroid/widget/LinearLayout;'
SC='Landroid/widget/ScrollView;'; TV='Landroid/widget/TextView;'; BTN='Landroid/widget/Button;'
CTX='Landroid/content/Context;'; LIST='Landroid/view/View$OnClickListener;'
WINDOW='Landroid/view/Window;'; BUNDLE='Landroid/os/Bundle;'; INTENT='Landroid/content/Intent;'
CLIP='Landroid/content/ClipData;'; CM='Landroid/content/ClipboardManager;'
TOAST='Landroid/widget/Toast;'; CSL='Landroid/content/res/ColorStateList;'
def m(c,n,r='V',*p): return (c,n,r,tuple(p))
CINIT=m(MAIN,'<init>'); CREATE=m(MAIN,'onCreate','V',BUNDLE); CLICK=m(MAIN,'onClick','V',VIEW)
LABEL=m(MAIN,'label','V',MAIN,LL,STR,'F','I'); BUTTON=m(MAIN,'button','V',MAIN,LL,STR,'I')
# DSL with exact Dalvik instruction forms.
def inv(kind,method,*regs): return ('inv',kind,method,regs)
def const(r,n): return ('const',r,n)
def string(r,s): return ('string',r,s)
def new(r,t): return ('new',r,t)
def result(r): return ('result',r)
def ret(): return ('return',)
def f32(x): return struct.unpack('<I',struct.pack('<f',x))[0]
def virt(c,n,r,*args): return m(c,n,r,*args)

methods={}
methods[CINIT]=(1,1,1,0x10001,[inv('direct',m(ACT,'<init>'),0),ret()],True)
# label helper: v5=activity v6=layout v7=text v8=size v9=color.
methods[LABEL]=(10,5,5,0x000a,[
    new(0,TV),inv('direct',m(TV,'<init>','V',CTX),0,5),
    inv('virtual',m(TV,'setText','V',CH),0,7),
    inv('virtual',m(TV,'setTextSize','V','F'),0,8),
    inv('virtual',m(TV,'setTextColor','V','I'),0,9),
    const(1,0),const(2,12),inv('virtual',m(VIEW,'setPadding','V','I','I','I','I'),0,1,2,1,2),
    inv('virtual',m(VG,'addView','V',VIEW),6,0),ret()
],True)
# button helper: v5=activity v6=layout v7=text v8=id.
methods[BUTTON]=(9,4,2,0x000a,[
    new(0,BTN),inv('direct',m(BTN,'<init>','V',CTX),0,5),
    inv('virtual',m(TV,'setText','V',CH),0,7),
    const(1,0),inv('virtual',m(TV,'setAllCaps','V','Z'),0,1),
    inv('virtual',m(VIEW,'setId','V','I'),0,8),
    inv('virtual',m(VIEW,'setOnClickListener','V',LIST),0,5),
    const(1,0xff52e1a8),inv('static',m(CSL,'valueOf',CSL,'I'),1),result(2),
    inv('virtual',m(VIEW,'setBackgroundTintList','V',CSL),0,2),
    const(1,0xff06251c),inv('virtual',m(TV,'setTextColor','V','I'),0,1),
    inv('virtual',m(VG,'addView','V',VIEW),6,0),ret()
],True)
# onCreate: v10=this, v11=Bundle. Layout using native UI.
a=[
    inv('super',m(ACT,'onCreate','V',BUNDLE),10,11),
    const(2,1),inv('virtual',m(ACT,'requestWindowFeature','Z','I'),10,2),
    inv('virtual',m(ACT,'getWindow',WINDOW),10),result(2),
    const(3,0xff0b1420),inv('virtual',m(WINDOW,'setStatusBarColor','V','I'),2,3),
    inv('virtual',m(WINDOW,'setNavigationBarColor','V','I'),2,3),
    new(0,SC),inv('direct',m(SC,'<init>','V',CTX),0,10),
    new(1,LL),inv('direct',m(LL,'<init>','V',CTX),1,10),
    const(2,1),inv('virtual',m(LL,'setOrientation','V','I'),1,2),
    const(2,48),inv('virtual',m(VIEW,'setPadding','V','I','I','I','I'),1,2,2,2,2),
    const(3,0xff0b1420),inv('virtual',m(VIEW,'setBackgroundColor','V','I'),1,3),
    const(2,1),
    inv('virtual',m(SC,'setFillViewport','V','Z'),0,2),
    inv('virtual',m(VG,'addView','V',VIEW),0,1),
    inv('virtual',m(ACT,'setContentView','V',VIEW),10,0),
]
def add_label(s,sz,color):
    a.extend([string(2,s),const(3,f32(sz)),const(4,color),inv('static',LABEL,10,1,2,3,4)])
def add_button(s,i):
    a.extend([string(2,s),const(3,i),inv('static',BUTTON,10,1,2,3)])
add_label('ANTI IKLAN WOK',30,0xff52e1a8)
add_label('Private DNS • Android 9 ke atas',16,0xff91a6ba)
add_label('Kurangi iklan tanpa root dan tanpa VPN.',21,0xfff1f6fb)
add_label('1. Salin alamat DNS anti-iklan berikut.',16,0xffdbe7f2)
add_label('dns.adguard-dns.com',19,0xff52e1a8)
add_button('SALIN ALAMAT DNS',1)
add_label('2. Buka pengaturan jaringan, cari DNS Pribadi (Private DNS), pilih nama host penyedia DNS, lalu tempel alamat dan simpan.',16,0xffdbe7f2)
add_button('BUKA PENGATURAN JARINGAN',2)
add_label('3. Tutup lalu buka lagi game atau aplikasi yang menampilkan iklan.',16,0xffdbe7f2)
add_label('Jika koneksi bermasalah atau game gagal masuk, ubah DNS Pribadi ke Otomatis. Iklan hadiah atau iklan dari server game sendiri mungkin tetap muncul.',15,0xff91a6ba)
add_label('Aplikasi ini hanya membantu pengaturan DNS. Aktivasi dilakukan oleh Android; layanan DNS disediakan oleh AdGuard. Tidak mengubah game atau meminta izin internet.',14,0xff91a6ba)
a.append(ret())
methods[CREATE]=(12,2,5,0x0004,a,False)
# onClick: v6=this v7=View
methods[CLICK]=(8,2,3,0x0001,[
    inv('virtual',m(VIEW,'getId','I'),7),('result_int',0),const(1,1),('ifne',0,1,'settings'),
    string(0,'clipboard'),inv('virtual',m(CTX,'getSystemService',OBJ,STR),6,0),result(1),
    ('cast',1,CM),string(2,'DNS anti-iklan'),string(3,'dns.adguard-dns.com'),
    inv('static',m(CLIP,'newPlainText',CLIP,CH,CH),2,3),result(2),
    inv('virtual',m(CM,'setPrimaryClip','V',CLIP),1,2),
    string(0,'Alamat DNS disalin. Tempel di pengaturan DNS Pribadi.'),const(1,0),
    inv('static',m(TOAST,'makeText',TOAST,CTX,CH,'I'),6,0,1),result(2),
    inv('virtual',m(TOAST,'show'),2),ret(),
    ('label','settings'),new(0,INTENT),string(1,'android.settings.WIRELESS_SETTINGS'),
    inv('direct',m(INTENT,'<init>','V',STR),0,1),
    inv('virtual',m(ACT,'startActivity','V',INTENT),6,0),ret()
],False)

# DEX builder; sections and identifiers sorted per DEX format.
def dex():
    ms=set(methods); types={MAIN,ACT,LIST}; strings=set()
    for _meta in methods.values():
        for x in _meta[4]:
            if x[0]=='inv': ms.add(x[2])
            elif x[0]=='string': strings.add(x[2])
            elif x[0] in ('new','cast'): types.add(x[2])
    ps=set()
    for c,n,r,p in ms: types.update([c,r,*p]); strings.add(n); ps.add((r,p))
    def shorty(r,p): return ''.join('L' if t[0] in 'L[' else t for t in (r,*p))
    strings.update(types); strings.update(shorty(*p) for p in ps)
    strings=sorted(strings,key=lambda s:s.encode('utf-16-be')); si={x:i for i,x in enumerate(strings)}
    types=sorted(types,key=si.__getitem__); ti={x:i for i,x in enumerate(types)}
    ps=sorted(ps,key=lambda p:(ti[p[0]],tuple(ti[t] for t in p[1]))); pi={x:i for i,x in enumerate(ps)}
    ms=sorted(ms,key=lambda x:(ti[x[0]],si[x[1]],pi[(x[2],x[3])])); mi={x:i for i,x in enumerate(ms)}
    soff=112; toff=soff+4*len(strings); poff=toff+4*len(types); moff=poff+12*len(ps); coff=moff+8*len(ms); doff=coff+32
    data=bytearray(b'\0'*doff); entries=[]
    def entry(t,count,off):
        if count: entries.append((t,count,off))
    for t,count,off in [(0,1,0),(1,len(strings),soff),(2,len(types),toff),(3,len(ps),poff),(5,len(ms),moff),(6,1,coff)]: entry(t,count,off)
    # type_list items incl implemented interface
    lists=sorted(set(p for r,p in ps if p)|{(LIST,)},key=lambda x:tuple(ti[t] for t in x))
    list_off={}; first=len(data)
    for p in lists:
        align(data); list_off[p]=len(data); data+=u32(len(p))+b''.join(u16(ti[t]) for t in p)
    entry(0x1001,len(lists),first)
    # string data items
    first=len(data); str_off=[]
    for s in strings:
        str_off.append(len(data)); data+=leb(utf16len(s))+s.encode('utf-8')+b'\0'
    entry(0x2002,len(strings),first)
    # code item generator
    def assemble(ops):
        units=[]; labels={}; branches=[]
        for x in ops:
            op=x[0]
            if op=='label': labels[x[1]]=len(units); continue
            if op=='const':
                r,n=x[1:]; units.extend([0x14|(r<<8),n&65535,(n>>16)&65535])
            elif op=='string': units.extend([0x1a|(x[1]<<8),si[x[2]]])
            elif op=='new': units.extend([0x22|(x[1]<<8),ti[x[2]]])
            elif op=='cast': units.extend([0x1f|(x[1]<<8),ti[x[2]]])
            elif op=='result': units.append(0x0c|(x[1]<<8))
            elif op=='result_int': units.append(0x0a|(x[1]<<8))
            elif op=='return': units.append(0x0e)
            elif op=='ifne':
                _,a,b,l=x; branches.append((len(units),l)); units.extend([0x33|(a<<8)|(b<<12),0])
            elif op=='inv':
                _,kind,method,rs=x; assert len(rs)<=5 and all(r<16 for r in rs)
                r=list(rs)+[0]*(5-len(rs)); opcode={'virtual':0x6e,'super':0x6f,'direct':0x70,'static':0x71,'interface':0x72}[kind]
                units.extend([opcode|(r[4]<<8)|(len(rs)<<12),mi[method], r[0]|r[1]<<4|r[2]<<8|r[3]<<12])
            else: raise ValueError(x)
        for i,l in branches: units[i+1]=(labels[l]-i)&65535
        return b''.join(u16(n) for n in units)
    co={}; align(data); first=len(data)
    for method in sorted(methods,key=mi.__getitem__):
        regs,ins,outs,flags,ops,direct=methods[method]; code=assemble(ops)
        align(data); co[method]=len(data)
        data+=u16(regs)+u16(ins)+u16(outs)+u16(0)+u32(0)+u32(len(code)//2)+code
    entry(0x2001,len(co),first)
    # class data.
    classdata=len(data)
    ds=sorted((m for m,v in methods.items() if v[5]),key=mi.__getitem__)
    vs=sorted((m for m,v in methods.items() if not v[5]),key=mi.__getitem__)
    data+=leb(0)+leb(0)+leb(len(ds))+leb(len(vs))
    for group in [ds,vs]:
        last=0
        for method in group:
            index=mi[method]; data+=leb(index-last)+leb(methods[method][3])+leb(co[method]); last=index
    entry(0x2000,1,classdata)
    align(data); mapoff=len(data); entry(0x1000,1,mapoff)
    entries.sort(key=lambda x:x[2]); data+=u32(len(entries))
    for t,count,off in entries: data+=u16(t)+u16(0)+u32(count)+u32(off)
    # tables
    data[soff:toff]=p32(*str_off)
    data[toff:poff]=p32(*(si[t] for t in types))
    data[poff:moff]=b''.join(p32(si[shorty(r,p)],ti[r],list_off[p] if p else 0) for r,p in ps)
    data[moff:coff]=b''.join(u16(ti[c])+u16(pi[(r,p)])+u32(si[n]) for c,n,r,p in ms)
    data[coff:doff]=p32(ti[MAIN],1,ti[ACT],list_off[(LIST,)],0xffffffff,0,classdata,0)
    data[:8]=b'dex\n035\0'
    data[32:112]=p32(len(data),112,0x12345678,0,0,mapoff,len(strings),soff,len(types),toff,len(ps),poff,0,0,len(ms),moff,1,coff,len(data)-doff,doff)
    data[12:32]=hashlib.sha1(data[32:]).digest()
    data[8:12]=u32(zlib.adler32(data[12:])&0xffffffff)
    return bytes(data)

# AXML manifest with resource IDs for framework attributes.
def axml():
    NS='http://schemas.android.com/apk/res/android'
    ids={'label':0x01010001,'name':0x01010003,'exported':0x01010010,'minSdkVersion':0x0101020c,'targetSdkVersion':0x01010270,'versionCode':0x0101021b,'versionName':0x0101021c,'allowBackup':0x01010280}
    attrs=sorted(ids,key=ids.get)
    strings=attrs+['android',NS,'manifest','package','id.wok.antiiklan','1.0','uses-sdk','application','Anti Iklan Wok','activity','id.wok.antiiklan.MainActivity','intent-filter','action','android.intent.action.MAIN','category','android.intent.category.LAUNCHER']
    ix={s:i for i,s in enumerate(strings)}; no=0xffffffff
    def chunk(t,hs,body): return u16(t)+u16(hs)+u32(len(body)+8)+body
    def slen(n): return bytes([n]) if n<128 else bytes([0x80|(n>>8),n&255])
    raw=bytearray(); offsets=[]
    for s in strings:
        b=s.encode('utf-8'); offsets.append(len(raw)); raw+=slen(utf16len(s))+slen(len(b))+b+b'\0'
    align(raw)
    pool=chunk(1,28,p32(len(strings),0,0x100,28+4*len(strings),0)+p32(*offsets)+raw)
    res=chunk(0x180,8,p32(*(ids[a] for a in attrs)))
    def nod(t,body): return chunk(t,16,p32(1,no)+body)
    def nspace(t): return nod(t,p32(ix['android'],ix[NS]))
    def start(tag,a=[]):
        aa=[]
        for name,val,android in a:
            typ=3 if isinstance(val,str) else (18 if isinstance(val,bool) else 16)
            d=ix[val] if typ==3 else (0xffffffff if val is True else int(val))
            aa.append(p32(ix[NS] if android else no,ix[name],d if typ==3 else no)+u16(8)+bytes([0,typ])+u32(d))
        return nod(0x102,p32(no,ix[tag])+u16(20)+u16(20)+u16(len(aa))+u16(0)+u16(0)+u16(0)+b''.join(aa))
    def end(tag): return nod(0x103,p32(no,ix[tag]))
    body=pool+res+nspace(0x100)
    body+=start('manifest',[('package','id.wok.antiiklan',False),('versionCode',1,True),('versionName','1.0',True)])
    body+=start('uses-sdk',[('minSdkVersion',28,True),('targetSdkVersion',32,True)])+end('uses-sdk')
    body+=start('application',[('label','Anti Iklan Wok',True),('allowBackup',False,True)])
    body+=start('activity',[('name','id.wok.antiiklan.MainActivity',True),('exported',True,True)])
    body+=start('intent-filter')+start('action',[('name','android.intent.action.MAIN',True)])+end('action')+start('category',[('name','android.intent.category.LAUNCHER',True)])+end('category')+end('intent-filter')+end('activity')+end('application')+end('manifest')+nspace(0x101)
    return chunk(3,8,body)

def lp(b): return u32(len(b))+b
def digest_sections(sections):
    chunks=[]
    for sec in sections:
        for i in range(0,len(sec),1024*1024):
            c=sec[i:i+1024*1024]; chunks.append(hashlib.sha256(b'\xa5'+u32(len(c))+c).digest())
    return hashlib.sha256(b'\x5a'+u32(len(chunks))+b''.join(chunks)).digest()

def sign_v2(unsigned,key,cert):
    eo=unsigned.rfind(b'PK\x05\x06'); assert eo>=0
    cd=struct.unpack_from('<I',unsigned,eo+16)[0]
    before=unsigned[:cd]; central=unsigned[cd:eo]; eocd=unsigned[eo:]
    digest=digest_sections([before,central,eocd]); alg=0x0103
    cert_der=cert.public_bytes(serialization.Encoding.DER)
    pub=key.public_key().public_bytes(serialization.Encoding.DER,serialization.PublicFormat.SubjectPublicKeyInfo)
    signed=lp(lp(u32(alg)+lp(digest)))+lp(lp(cert_der))+lp(b'')
    sig=key.sign(signed,padding.PKCS1v15(),hashes.SHA256())
    signer=lp(signed)+lp(lp(u32(alg)+lp(sig)))+lp(pub)
    value=lp(lp(signer))
    pair=struct.pack('<Q',4+len(value))+u32(0x7109871a)+value
    size=len(pair)+24
    block=struct.pack('<Q',size)+pair+struct.pack('<Q',size)+b'APK Sig Block 42'
    fixed=bytearray(eocd); struct.pack_into('<I',fixed,16,cd+len(block))
    out=before+block+central+fixed
    # independently recover and verify the signature bytes and content hash.
    assert out[cd+len(block)-16:cd+len(block)]==b'APK Sig Block 42'
    key.public_key().verify(sig,signed,padding.PKCS1v15(),hashes.SHA256())
    assert digest_sections([out[:cd],out[cd+len(block):eo+len(block)],eocd])==digest
    return out

def build():
    out=pathlib.Path(__file__).resolve().parent
    keyfile=out/'signing-key.pem'
    if keyfile.exists(): key=serialization.load_pem_private_key(keyfile.read_bytes(),None)
    else:
        key=rsa.generate_private_key(public_exponent=65537,key_size=2048)
        keyfile.write_bytes(key.private_bytes(serialization.Encoding.PEM,serialization.PrivateFormat.PKCS8,serialization.NoEncryption()))
        os.chmod(keyfile,0o600)
    name=x509.Name([x509.NameAttribute(NameOID.COMMON_NAME,'Anti Iklan Wok')])
    now=datetime.datetime.now(datetime.timezone.utc)
    cert=(x509.CertificateBuilder().subject_name(name).issuer_name(name).public_key(key.public_key()).serial_number(x509.random_serial_number()).not_valid_before(now-datetime.timedelta(days=1)).not_valid_after(now+datetime.timedelta(days=3650)).sign(key,hashes.SHA256()))
    raw=io.BytesIO()
    with zipfile.ZipFile(raw,'w',compression=zipfile.ZIP_DEFLATED) as z:
        for n,d in [('AndroidManifest.xml',axml()),('classes.dex',dex())]:
            z.writestr(n,d)
    apk=sign_v2(raw.getvalue(),key,cert)
    dest=out/'Anti-Iklan-Wok.apk'; dest.write_bytes(apk)
    with zipfile.ZipFile(dest) as z:
        assert z.testzip() is None
        d=z.read('classes.dex')
        assert d[12:32]==hashlib.sha1(d[32:]).digest()
        assert struct.unpack_from('<I',d,8)[0]==zlib.adler32(d[12:])&0xffffffff
    print(dest, len(apk),'bytes',hashlib.sha256(apk).hexdigest())
if __name__=='__main__': build()
