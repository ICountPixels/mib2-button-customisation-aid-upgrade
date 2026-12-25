import struct,sys
d=open(sys.argv[1],'rb').read()
def i(o): return struct.unpack_from('<i',d,o)[0]
for o in range(4,len(d)-12):
    v,n,L=i(o),i(o+4),i(o-4)
    if not(-9<=v<=-2 and 5<n<200 and 50<L<5000 and o+4*L<=len(d)): continue
    a=struct.unpack_from('<%di'%L,d,o); p=2; e=[]
    try:
        for _ in range(n):
            k=a[p];c=a[p+1];kb=a[p+2:p+2+c];p+=2+c;st=[]
            if v<-2:
                s=a[p];st=[(a[p+1+2*j],a[p+2+2*j]) for j in range(s)];p+=1+2*s
            e.append((k,kb,st,a[p],a[p+1]));p+=2
    except IndexError: continue
    if v==-2:
        try:
            m=a[p];p+=1
            for _ in range(m): p+=2+2*a[p+1]
        except IndexError: continue
    print('Stelle',o,'Fassung',v,'Einträge',n,'gelesen',p,'von',L)
    for x in e: print(('>>> ' if x[0]==50 else '    ')+'Taste %d Felder %s Zustände %s lang %d sehr lang %d'%(x[0],x[1],x[2],x[3],x[4]))
