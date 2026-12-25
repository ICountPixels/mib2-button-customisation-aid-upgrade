#!/bin/bash
# Prüft ergebnis/stufe1 und stufe2 mit den echten Firmwareklassen auf Java 8.
set -euo pipefail
cd "$(dirname "$0")"
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS || true
JAVA8=${JAVA8:-/usr/lib/jvm/java-8-openjdk-amd64}

T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
cp ../firmware/base.jar "$T/base.jar"
MUSIK=$PWD/original/VCAndroidAutoMusic.jar
NAI=../firmware/NavActiveIgnore.jar
printf '#!/bin/sh\nD=`dirname "$LOGZIEL"`\n[ -e "$D/dmdt_kaputt" ] && exit 1\n[ -e "$D/dmdt_haengt" ] && exec sleep 30\necho "DMDT $*" >> "$LOGZIEL"\n' > "$T/dmdt"; chmod +x "$T/dmdt"
fehler=0
for s in 1 2; do
    J=$PWD/ergebnis/stufe$s/VCAndroidAutoMusic.jar
    echo "=== Stufe $s: $(sha256sum "$J" | cut -c1-16)..."
    echo "Verweise (refcheck: jede Klasse, Methode, jedes Feld muss in Firmware oder Jar vorhanden sein):"
    python3 ../pruefskripte/refcheck.py "$J" "$T/base.jar" > "$T/ref"; grep -E "^(Referenzen|Klassen, die|Member|Zugriffe|davon)|<<<|Abweichungen: [1-9]" "$T/ref"
    mkdir -p "$T/k$s" "$T/o$s/karte"
    "$JAVA8/bin/javac" -nowarn -XDignore.symbol.file -encoding UTF-8 -cp "$J:$NAI:$T/base.jar" -d "$T/k$s" test/Pruefung.java 2>&1 | grep -v -E '^Note|warning|Unsafe|\^' || true
    LOGZIEL="$T/o$s/log" "$JAVA8/bin/java" -Xverify:all -Dfile.encoding=UTF-8 -Dgolfaid.log="$T/o$s/log" -Dgolfaid.konfig="$T/o$s/golf-aid.conf" -Dgolfaid.aus="$T/o$s/aus" -Dgolfaid.karte="$T/o$s/karte" \
        -Dgolfaid.dmdt="$T/dmdt" -cp "$T/k$s:$J:$NAI:$T/base.jar" de.vw.mib.asl.internal.androidauto.target.Pruefung "$J" "$T/o$s" $s 2>"$T/err" || { fehler=1; tail -20 "$T/err"; }
    cp "$T/o$s/log" "${PROTOKOLL:-/dev/null}" 2>/dev/null || true
done
echo "=== Vergleich der eingeklinkten Klassen mit dem Original (Stufe 2)"
ASM=${ASM:-/opt/gradle/lib/asm-9.7.1.jar:/opt/gradle/lib/asm-tree-9.7.1.jar}
javac -cp "$ASM" -d "$T" werkzeug/Unterschied.java
java -Dstdout.encoding=UTF-8 -cp "$ASM:$T" Unterschied ergebnis/stufe2/VCAndroidAutoMusic.jar "$T/base.jar" "$MUSIK" || fehler=1
echo "=== Unveränderte Klassen des Musik-Jars"
python3 - "$MUSIK" ergebnis/stufe1/VCAndroidAutoMusic.jar ergebnis/stufe2/VCAndroidAutoMusic.jar <<'PY'
import sys, zipfile
o = zipfile.ZipFile(sys.argv[1]); k = [x for x in o.namelist() if x.endswith('.class')]
for p in sys.argv[2:]:
    n = zipfile.ZipFile(p); a = [x.split('/')[-1] for x in k if n.read(x) != o.read(x)]
    print('  %s: %d von %d Klassen bytegleich, anders: %s, neu: %d' % (p.split('/')[1], len(k)-len(a), len(k), a or 'keine', len([x for x in n.namelist() if x.endswith('.class') and x not in k])))
PY
exit $fehler
