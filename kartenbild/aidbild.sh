#!/bin/sh
# Zeigt fuer kurze Zeit ein eigenes Bild im Kartenfenster des Tachos und gibt die Karte danach zurueck.
#   aidbild.sh zeigen [Sekunden]   aidbild.sh zurueck
# Liegt nur in /tmp (Arbeitsspeicher): Ein Neustart des Systems raeumt alles weg. Schreibt nichts nach /mnt/app.
# Ablauf nach docs/Development.md "Another app borrowing the cockpit (yield file)".
R=${AIDBILD_WURZEL:-}   # nur fuer die Probe am Laptop
PATH=$R/mnt/app/navigation:/proc/boot:/bin:/usr/bin:/usr/sbin:/sbin:/mnt/app/armle/bin:/mnt/app/armle/usr/bin:$PATH
[ -n "$R" ] && PATH=$R/stub:$PATH
export PATH
YIELD=$R/tmp/clustermap.yield
PLAYER=$R/mnt/app/navigation/stream-player
VIDEO=$R/tmp/aidbild.h264
PIDDATEI=$R/tmp/aidbild.pid
PLOG=$R/tmp/aidbild_player.log
DMDT=$R/eso/bin/apps/dmdt
SPID=
HABE_YIELD=0

sag() { echo "aidbild $*"; }
lebt() { [ -n "$1" ] && kill -0 "$1" 2>/dev/null; }
# Player der Android-Auto-Karte: alle stream-player ausser unserem
fremder() { pidin ar 2>/dev/null | awk -v u="${SPID:-0}" '$2 ~ /stream-player$/ && $1 != u { print $1; exit }'; }

# dmdt mit Zeitgrenze, damit ein Haenger den Rueckweg nicht blockiert
dm() {
    ( cd $R/eso && LD_LIBRARY_PATH=/eso/lib:/lib:/usr/lib IPL_CONFIG_DIR=/etc/eso/production exec $DMDT "$@" ) >/dev/null 2>&1 &
    DP=$!
    k=0
    while lebt $DP && [ $k -lt 4 ]; do sleep 1; k=$((k + 1)); done
    lebt $DP && kill -9 $DP 2>/dev/null
}

zurueck() {
    trap '' 1 2 15
    if lebt "$SPID"; then
        sag "beende Player $SPID"
        kill -TERM "$SPID" 2>/dev/null
        n=0
        while lebt "$SPID" && [ $n -lt 8 ]; do sleep 1; n=$((n + 1)); done
        lebt "$SPID" && { sag "Player reagiert nicht, erzwinge Ende"; kill -9 "$SPID" 2>/dev/null; }
    fi
    # Der Player stellt die VW-Karte selbst zurueck. Nur wenn er das nicht mehr konnte, hier nachholen.
    # Laeuft schon wieder die Android-Auto-Karte, bleibt das Fenster unberuehrt.
    if [ -n "$SPID" ] && grep 'cluster switched to the player' $PLOG >/dev/null 2>&1 &&
       ! grep 'stock Kombi map restored' $PLOG >/dev/null 2>&1 && [ -z "`fremder`" ]; then
        sag "stelle VW-Karte zurueck"
        dm dc 70 33
        dm sc 4 70
    fi
    SPID=
    rm -f $PIDDATEI
    [ $HABE_YIELD = 1 ] && rm -f $YIELD
    HABE_YIELD=0
}

warte_auf_karte() {
    n=0
    while [ $n -lt 20 ]; do
        [ -n "`fremder`" ] && { sag "KARTE_ZURUECK nach $n s"; return 0; }
        sleep 1
        n=$((n + 1))
    done
    sag "KARTE_FEHLT Android-Auto-Karte nach 20 s nicht wieder da"
    return 1
}

case "$1" in
zurueck)
    SPID=`cat $PIDDATEI 2>/dev/null`
    # Prozessnummern werden neu vergeben: nur beenden, was wirklich unser Player ist
    [ -n "$SPID" ] && [ -z "`pidin ar 2>/dev/null | grep "^ *$SPID " | grep aidbild.h264`" ] && SPID=
    HABE_YIELD=1
    zurueck
    warte_auf_karte
    exit $?
    ;;
zeigen) ;;
*) sag "zeigen oder zurueck"; exit 2 ;;
esac

DAUER=${2:-60}
[ "$DAUER" -ge 10 ] 2>/dev/null && [ "$DAUER" -le 180 ] || { sag "ABBRUCH Dauer 10 bis 180"; exit 2; }
[ -f $PLAYER ] && [ -f $VIDEO ] || { sag "ABBRUCH Player oder Bild fehlt"; exit 3; }
[ -f $YIELD ] && { sag "ABBRUCH Kartenfenster ist schon ausgeliehen"; exit 4; }
[ -n "`fremder`" ] || { sag "ABBRUCH Android-Auto-Karte laeuft nicht"; exit 5; }

trap '' 1                       # Verbindungsabriss beendet weder Skript noch Player
trap 'zurueck' 0
trap 'exit 9' 2 15

sag "leihe Kartenfenster aus"
HABE_YIELD=1
: > $YIELD || { sag "ABBRUCH /tmp nicht beschreibbar"; exit 6; }
n=0
while [ -n "`fremder`" ] && [ $n -lt 12 ]; do sleep 1; n=$((n + 1)); done
[ -n "`fremder`" ] && { sag "ABBRUCH Karte gibt das Fenster nicht frei"; exit 7; }
sag "Fenster frei nach $n s"
sleep 3                         # falls gal die VW-Karte noch nachtraeglich zurueckstellt

: > $PLOG
IPL_CONFIG_DIR=/etc/eso/production \
LD_LIBRARY_PATH=/proc/boot:/lib:/lib/dll:/usr/lib:/mnt/app/root/lib-target:/mnt/app/usr/lib:/mnt/app/armle/lib:/mnt/app/armle/lib/dll:/mnt/app/armle/usr/lib:/eso/lib:/mnt/app/eso/lib \
    $PLAYER --no-ack --loop $VIDEO >> $PLOG 2>&1 < /dev/null &
SPID=$!
echo $SPID > $PIDDATEI
sag "BILD_START Player $SPID fuer $DAUER s"

n=0
while [ $n -lt $DAUER ]; do
    sleep 1
    n=$((n + 1))
    lebt "$SPID" || { sag "FEHLER Player endete nach $n s"; break; }
    [ -f $YIELD ] || { sag "Ausleihe wurde beendet nach $n s"; break; }
done
zurueck
trap - 0
warte_auf_karte
sag "ENDE"
exit 0
