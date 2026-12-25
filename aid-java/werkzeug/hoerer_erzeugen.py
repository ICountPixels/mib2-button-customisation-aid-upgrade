#!/usr/bin/env python3
"""Erzeugt TachoHoerer.java: leere Umsetzung aller Methoden von DSICarKombiListener (aus javap)."""
import re, subprocess, sys
jar, ziel, javap = sys.argv[1:4]
aus = subprocess.run([javap, '-cp', jar, 'org.dsi.ifc.carkombi.DSICarKombiListener', 'org.dsi.ifc.base.DSIListener'],
                     capture_output=True, text=True, check=True).stdout
z = ['package golfaid;', '', '/** Erzeugt von werkzeug/hoerer_erzeugen.py. Leere Methoden, Tacho überschreibt die nötigen. */',
     'class TachoHoerer implements org.dsi.ifc.carkombi.DSICarKombiListener {']
n = 0
for m in re.finditer(r'public abstract void (\w+)\(([^)]*)\)', aus):
    arg = ', '.join('%s a%d' % (t.strip(), i) for i, t in enumerate(m.group(2).split(',')) if t.strip())
    z.append('    public void %s(%s) { }' % (m.group(1), arg)); n += 1
z.append('}')
open(ziel, 'w', encoding='utf-8').write('\n'.join(z) + '\n')
print('TachoHoerer: %d Methoden' % n)
