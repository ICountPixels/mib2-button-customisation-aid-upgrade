package golfaid.karte;

/**
 * Leiht das Kartenfenster aus, startet den Player und gibt alles zurück. Abgeleitet von kartenbild/aidbild.sh,
 * das am 25.12.2026 im Auto lief. Läuft als eigener Prozess: Stirbt die Oberfläche, endet der Bildstrom, damit der
 * Player, und das Skript räumt trotzdem auf. Aufruf: sh -c TEXT golfaid-karte Port Wurzel
 */
final class Skript {
    static final String FERTIG = "ENDE";
    static final String AUSGELIEHEN = "leihe";

    private Skript() { }

    /** Methode statt Konstante, damit die Prüfung am Laptop die Klasse austauschen kann. */
    static String text() { return "exec 2>&1\n"
        + "R=$2\n"
        + "PATH=/mnt/app/navigation:/proc/boot:/bin:/usr/bin:/usr/sbin:/sbin:/mnt/app/armle/bin:/mnt/app/armle/usr/bin:$PATH\n"
        + "[ -n \"$R\" ] && PATH=$R/stub:$PATH\n"
        + "export PATH\n"
        + "YIELD=$R/tmp/clustermap.yield\n"
        + "STOPP=$R/tmp/golfaid-karte.$1.stopp\n"
        + "PLOG=$R/tmp/golfaid-karte.log\n"
        + "PLAYER=$R/mnt/app/navigation/stream-player\n"
        + "SPID=\n"
        + "HABE=0\n"
        + "lebt() { [ -n \"$1\" ] && kill -0 \"$1\" 2>/dev/null; }\n"
        // alle stream-player außer unserem
        + "fremder() { pidin ar 2>/dev/null | awk -v u=\"${SPID:-0}\" '$2 ~ /stream-player$/ && $1 != u { print $1; exit }'; }\n"
        // dmdt mit Zeitgrenze, damit ein Hänger den Rückweg nicht blockiert
        + "dm() {\n"
        + " ( cd $R/eso && LD_LIBRARY_PATH=/eso/lib:/lib:/usr/lib IPL_CONFIG_DIR=/etc/eso/production exec $R/eso/bin/apps/dmdt \"$@\" ) >/dev/null 2>&1 &\n"
        + " DP=$!\n"
        + " k=0\n"
        + " while lebt $DP && [ $k -lt 4 ]; do sleep 1; k=$((k + 1)); done\n"
        + " lebt $DP && kill -9 $DP 2>/dev/null\n"
        + "}\n"
        + "zurueck() {\n"
        + " trap '' 1 2 13 15\n"
        // Nach dem Ende des Bildstroms hört der Player von selbst auf und stellt die VW-Karte zurück.
        + " n=0\n"
        + " while lebt \"$SPID\" && [ $n -lt 3 ]; do sleep 1; n=$((n + 1)); done\n"
        + " lebt \"$SPID\" && kill -TERM \"$SPID\" 2>/dev/null\n"
        + " n=0\n"
        + " while lebt \"$SPID\" && [ $n -lt 8 ]; do sleep 1; n=$((n + 1)); done\n"
        + " lebt \"$SPID\" && { echo \"Player reagiert nicht, erzwinge Ende\"; kill -9 \"$SPID\" 2>/dev/null; }\n"
        + " if [ -n \"$SPID\" ] && grep 'cluster switched to the player' $PLOG >/dev/null 2>&1 &&\n"
        + "  ! grep 'stock Kombi map restored' $PLOG >/dev/null 2>&1 && [ -z \"`fremder`\" ]; then\n"
        + "  echo \"stelle VW-Karte zurueck\"\n"
        + "  dm dc 70 33\n"
        + "  dm sc 4 70\n"
        + " fi\n"
        + " SPID=\n"
        + " [ $HABE = 1 ] && rm -f $YIELD\n"
        + " HABE=0\n"
        + " rm -f $STOPP\n"
        + " echo " + FERTIG + "\n"
        + "}\n"
        + "[ -f $PLAYER ] || { echo \"ABBRUCH Player fehlt\"; exit 3; }\n"
        + "[ -f $YIELD ] && { echo \"ABBRUCH Kartenfenster ist schon ausgeliehen\"; exit 4; }\n"
        + "[ -n \"`fremder`\" ] || { echo \"ABBRUCH Android-Auto-Karte laeuft nicht\"; exit 5; }\n"
        // 13: Endet die Oberfläche, darf eine Meldung das Skript nicht mitreißen.
        + "trap '' 1 13\n"
        + "trap 'zurueck' 0\n"
        + "trap 'exit 9' 2 15\n"
        + "echo \"" + AUSGELIEHEN + " Kartenfenster aus\"\n"
        + "HABE=1\n"
        + ": > $YIELD || exit 6\n"
        + "n=0\n"
        + "while [ -n \"`fremder`\" ] && [ $n -lt 12 ]; do [ -f $STOPP ] && exit 0; sleep 1; n=$((n + 1)); done\n"
        + "[ -n \"`fremder`\" ] && { echo \"ABBRUCH Karte gibt das Fenster nicht frei\"; exit 7; }\n"
        // Normal ist das Fenster nach 0,6 s frei und gal fasst die Anzeige nicht mehr an (Protokoll 25.12.2026). Nur wenn gal
        // seinen Player nach 3 s abschießen musste, stellt es die VW-Karte danach selbst zurück. Dann abwarten.
        + "[ $n -ge 3 ] && { echo \"Karte ging nur langsam, warte zur Sicherheit\"; sleep 3; }\n"
        + "[ -f $STOPP ] && exit 0\n"
        + ": > $PLOG\n"
        + "IPL_CONFIG_DIR=/etc/eso/production LD_LIBRARY_PATH=/proc/boot:/lib:/lib/dll:/usr/lib:/mnt/app/root/lib-target:/mnt/app/usr/lib:/mnt/app/armle/lib:/mnt/app/armle/lib/dll:/mnt/app/armle/usr/lib:/eso/lib:/mnt/app/eso/lib"
        + " $PLAYER --no-ack tcp://127.0.0.1:$1 >> $PLOG 2>&1 < /dev/null &\n"
        + "SPID=$!\n"
        + "echo \"Player $SPID gestartet\"\n"
        + "n=0\n"
        + "while [ ! -f $STOPP ]; do\n"
        + " sleep 1\n"
        + " n=$((n + 1))\n"
        + " lebt \"$SPID\" || { echo \"Player endete\"; break; }\n"
        + " [ -f $YIELD ] || { echo \"Ausleihe von aussen beendet\"; break; }\n"
        // Lebenszeichen für gal, sonst nimmt es das Fenster nach zehn Minuten zurück
        + " [ $n -ge 60 ] && { n=0; : > $YIELD; }\n"
        + "done\n"
        + "exit 0\n"; }
}
