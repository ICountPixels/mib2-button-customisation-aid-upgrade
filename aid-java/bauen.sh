#!/bin/bash
# Baut die beiden Jars für das Auto. Ergebnis: ergebnis/stufe1/VCAndroidAutoMusic.jar und ergebnis/stufe2/...
#   Stufe 1: Musik-Jar unverändert + Sprachtaste (B)
#   Stufe 2: dazu Lyrics im Tacho und hoch/runter (C)
# Grundlage: original/VCAndroidAutoMusic.jar (MIT, genau die Datei, die im Auto läuft).
# Nötig: JDK 8 (JAVA8) für Klassen der Fassung 46, dazu ein neueres java/javac für das Einklink-Werkzeug, ASM.
set -euo pipefail
cd "$(dirname "$0")"
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS || true
JAVA8=${JAVA8:-/usr/lib/jvm/java-8-openjdk-amd64}
ASM=${ASM:-/opt/gradle/lib/asm-9.7.1.jar:/opt/gradle/lib/asm-tree-9.7.1.jar}
MUSIK=$PWD/original/VCAndroidAutoMusic.jar
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
echo "8bf78cce4b59eee9ffae0f88393ca3e06127bf8f6efab7e5ade69d501513c69f  $MUSIK" | sha256sum -c --quiet
cp ../firmware/base.jar "$T/base.jar"   # your own lsd.jxe, converted (docs/BUILD.md)
echo "34b60af07e17d52ba8810bc85ea5444c62806488a97c67da1f4b59ae39dcb7a6  $T/base.jar" | sha256sum -c --quiet
python3 werkzeug/hoerer_erzeugen.py "$T/base.jar" src/golfaid/TachoHoerer.java "$JAVA8/bin/javap"
mkdir -p "$T/eigen" "$T/werkzeug"
# Bootklassen = Firmware (enthält java.*), damit nur benutzt wird, was es im Auto gibt.
find src ../gemeinsam/src -name '*.java' | sort > "$T/quellen"
"$JAVA8/bin/javac" -source 1.3 -target 1.2 -encoding UTF-8 -Xlint:-options -bootclasspath "$MUSIK:$T/base.jar" -extdirs "" -d "$T/eigen" "@$T/quellen"
javac -cp "$ASM" -d "$T/werkzeug" werkzeug/Einklinken.java
for s in 1 2; do
    echo "--- Stufe $s"
    rm -rf "$T/jar"; mkdir "$T/jar"
    (cd "$T/jar" && unzip -q "$MUSIK")
    cp -r "$T/eigen/." "$T/jar/"
    java -cp "$ASM:$T/werkzeug" Einklinken "$T/base.jar" "$MUSIK" "$T/jar" $s
    mkdir -p ergebnis/stufe$s
    rm -f ergebnis/stufe$s/VCAndroidAutoMusic.jar
    find "$T/jar" -exec touch -h -d '2026-12-24 00:00:00 UTC' {} +
    (cd "$T/jar" && find . -type f ! -name MANIFEST.MF | sed 's|^\./||' | LC_ALL=C sort > ../inhalt && TZ=UTC zip -q -X "$OLDPWD/ergebnis/stufe$s/VCAndroidAutoMusic.jar" META-INF/MANIFEST.MF -@ < ../inhalt)
done
sha256sum ergebnis/stufe*/VCAndroidAutoMusic.jar | tee ergebnis/SHA256.txt
