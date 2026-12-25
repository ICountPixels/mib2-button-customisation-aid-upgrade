import difflib,sys,re
a,b=[open(p,encoding="utf-8",errors="replace").read().splitlines() for p in sys.argv[1:3]]
def n(s):
    s=re.sub(r"/\*.*?\*/","",s); s=re.sub(r"\bfinal ","",s); s=re.sub(r"\s+"," ",s).strip(); return s
A=[x for x in map(n,a) if x and not x.startswith(("import ","*"))]; B=[x for x in map(n,b) if x and not x.startswith(("import ","*"))]
for l in difflib.unified_diff(A,B,"AUTO_P4174","JAR",lineterm="",n=2): print(l)
