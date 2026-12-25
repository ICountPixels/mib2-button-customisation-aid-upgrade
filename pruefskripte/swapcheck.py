import sys,zipfile,struct
base,nav,mus,out=sys.argv[1:5]
def ints(d):
    p=8;n=struct.unpack('>H',d[p:p+2])[0];p+=2;i=1;r=[]
    while i<n:
        t=d[p];p+=1
        if t==1: l=struct.unpack('>H',d[p:p+2])[0];p+=2+l
        elif t==3: r.append(struct.unpack('>i',d[p:p+4])[0]);p+=4
        elif t in(4,9,10,11,12,17,18):p+=4
        elif t in(5,6):p+=8;i+=1
        elif t in(7,8,16,19,20):p+=2
        elif t==15:p+=3
        i+=1
    return r
swap=lambda v:struct.unpack('<i',struct.pack('>i',v))[0]
zb=zipfile.ZipFile(base); use={}
for x in zb.namelist():
    if x.endswith('.class'):
        for v in set(ints(zb.read(x))): use[v]=use.get(v,0)+1
for lab,path in(('NavActiveIgnore (laeuft im Auto)',nav),('Musik-Jar',mus)):
    z=zipfile.ZipFile(path);print('==',lab)
    for x in z.namelist():
        if not x.endswith('.class') or x.endswith('androidauto2/Constants.class'):continue
        for v in sorted(set(ints(z.read(x)))):
            s=swap(v)
            if use.get(v,0)==0 and use.get(s,0)>0: print('  VERDREHT %-28s %12d <-> %-11d Original in %d P4174-Klassen'%(x.split('/')[-1],v,s,use[s]))
nb=set(zb.namelist());zn=zipfile.ZipFile(nav);nn=[x for x in zn.namelist() if x.endswith('.class')]
o=zipfile.ZipFile(out,'w',zipfile.ZIP_STORED)
for x in nn:o.writestr(x,zn.read(x))
for x in zb.namelist():
    if x.endswith('.class') and x not in nn:o.writestr(x,zb.read(x))
o.close();print('Basis+NavActiveIgnore geschrieben, NavActiveIgnore-Klassen im Original vorhanden:',sum(x in nb for x in nn),'von',len(nn))
