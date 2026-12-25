#!/usr/bin/env python3
"""refcheck.py <addon.jar> <stock.jar>

Forward: every field/method reference in the add-on's classes must resolve
(name + descriptor) in the add-on or the stock classes, through supers/interfaces.
Reverse: every stock class's reference to a class the add-on REPLACES must
still resolve in the add-on's version of that class.
Only reads files; writes nothing.
"""
import struct, sys, zipfile

def parse(data):
    p = 8
    n = struct.unpack('>H', data[p:p+2])[0]; p += 2
    cp = [None]*n
    i = 1
    while i < n:
        t = data[p]; p += 1
        if t == 1:
            l = struct.unpack('>H', data[p:p+2])[0]; p += 2
            cp[i] = ('u', data[p:p+l].decode('utf-8', 'replace')); p += l
        elif t in (3, 4): cp[i] = ('n',); p += 4
        elif t in (5, 6): cp[i] = ('n',); p += 8; i += 1
        elif t == 7: cp[i] = ('c', struct.unpack('>H', data[p:p+2])[0]); p += 2
        elif t in (8, 16, 19, 20): p += 2
        elif t in (9, 10, 11): cp[i] = ('r', t, *struct.unpack('>HH', data[p:p+4])); p += 4
        elif t == 12: cp[i] = ('nt', *struct.unpack('>HH', data[p:p+4])); p += 4
        elif t == 15: p += 3
        elif t in (17, 18): p += 4
        else: raise ValueError('cp tag %d' % t)
        i += 1
    u = lambda k: cp[k][1]
    cname = lambda k: u(cp[k][1])
    acc, this, sup = struct.unpack('>HHH', data[p:p+6]); p += 6
    ic = struct.unpack('>H', data[p:p+2])[0]; p += 2
    ifs = [cname(x) for x in struct.unpack('>%dH' % ic, data[p:p+2*ic])]; p += 2*ic
    def members():
        nonlocal p
        out = set()
        cnt = struct.unpack('>H', data[p:p+2])[0]; p += 2
        for _ in range(cnt):
            fl, ni, di, ac = struct.unpack('>HHHH', data[p:p+8]); p += 8
            out.add((u(ni), u(di), fl))
            for _ in range(ac):
                p += 2; l = struct.unpack('>I', data[p:p+4])[0]; p += 4 + l
        return out
    fields = members(); methods = members()
    refs = set()
    for e in cp:
        if e and e[0] == 'r':
            nt = cp[e[3]]
            refs.add((e[1], cname(e[2]), u(nt[1]), u(nt[2])))
    return dict(name=cname(this), sup=cname(sup) if sup else None, ifs=ifs,
                fields=fields, methods=methods, refs=refs)

class Jar:
    def __init__(self, path):
        self.z = zipfile.ZipFile(path)
        self.names = {n[:-6]: n for n in self.z.namelist() if n.endswith('.class')}
        self.cache = {}
    def get(self, c):
        if c not in self.names: return None
        if c not in self.cache:
            self.cache[c] = parse(self.z.read(self.names[c]))
        return self.cache[c]

def main():
    addon, stock = Jar(sys.argv[1]), Jar(sys.argv[2])
    def get(c):
        return addon.get(c) or stock.get(c)
    def has(c, name, desc, kind, seen=None):
        k = get(c)
        if k is None: return None
        seen = seen if seen is not None else set()
        if c in seen: return False
        seen.add(c)
        pool = k['fields'] if kind == 9 else k['methods']
        if any(m[0] == name and m[1] == desc for m in pool): return True
        for s in ([k['sup']] if k['sup'] else []) + k['ifs']:
            r = has(s, name, desc, kind, seen)
            if r: return True
        return False

    print('=== VORWAERTS: Jar -> Auto (%d Klassen im Jar) ===' % len(addon.names))
    missing_cls, missing_mem, total = set(), set(), 0
    for c in sorted(addon.names):
        for kind, owner, name, desc in addon.get(c)['refs']:
            if owner.startswith('['): continue
            total += 1
            r = has(owner, name, desc, kind)
            if r is None: missing_cls.add(owner)
            elif not r: missing_mem.add((c, owner, name, desc))
    print('Referenzen geprueft:', total)
    print('Klassen, die weder im Jar noch in der lsd.jxe stehen: %d' % len(missing_cls))
    for x in sorted(missing_cls): print('   ', x)
    print('Member (Methode/Feld) nicht gefunden: %d' % len(missing_mem))
    for x in sorted(missing_mem): print('   %s -> %s.%s %s' % x)

    replaced = [c for c in addon.names if c in stock.names]
    print()
    print('=== RUECKWAERTS: Auto -> ersetzte Klassen (%d ersetzt) ===' % len(replaced))
    for c in sorted(replaced): print('   ersetzt:', c)
    rset = set(replaced)
    bad, seen_refs = set(), 0
    for c in stock.names:
        if c in addon.names: continue
        k = stock.get(c)
        for kind, owner, name, desc in k['refs']:
            if owner in rset:
                seen_refs += 1
                if not has(owner, name, desc, kind): bad.add((c, owner, name, desc))
        stock.cache.pop(c, None)
    print('Zugriffe des Autos auf ersetzte Klassen:', seen_refs)
    print('davon im Jar nicht mehr vorhanden: %d' % len(bad))
    for x in sorted(bad)[:60]: print('   %s -> %s.%s %s' % x)

    print()
    print('=== KLASSENKOPF UND MEMBER-FLAGS der ersetzten Klassen (Jar gegen Auto) ===')
    vis = lambda f: 'public' if f & 1 else 'private' if f & 2 else 'protected' if f & 4 else 'package'
    for c in sorted(replaced):
        a, s = addon.get(c), stock.get(c)
        print(c.split('/')[-1])
        print('   Oberklasse: Jar=%s Auto=%s %s' % (a['sup'], s['sup'], 'OK' if a['sup'] == s['sup'] else '<<< ANDERS'))
        print('   Interfaces: %s' % ('gleich' if sorted(a['ifs']) == sorted(s['ifs']) else '<<< ANDERS Jar=%s Auto=%s' % (a['ifs'], s['ifs'])))
        sm = {(n, d): f for n, d, f in s['methods'] | s['fields']}
        am = {(n, d): f for n, d, f in a['methods'] | a['fields']}
        diffs = []
        for key, f in sm.items():
            if key not in am:
                diffs.append('fehlt im Jar: %s %s (%s%s)' % (key[0], key[1], vis(f), ' static' if f & 8 else ''))
            else:
                g = am[key]
                if (f & 8) != (g & 8): diffs.append('STATIC anders: %s %s' % key)
                if vis(f) != vis(g) and not (f & 2): diffs.append('Sichtbarkeit anders: %s %s Auto=%s Jar=%s' % (key[0], key[1], vis(f), vis(g)))
                if (f & 0x400) != (g & 0x400): diffs.append('abstract anders: %s %s' % key)
        print('   Abweichungen: %d' % len(diffs))
        for d in diffs[:25]: print('      ' + d)

if __name__ == '__main__':
    main()
