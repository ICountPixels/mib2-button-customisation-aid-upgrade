package golfaid;

import de.vw.mib.asl.internal.androidauto.target.AidZugang;
import golfaid.karte.Sendung;
import golfaid.karte.Zeile;
import org.dsi.ifc.androidauto2.PlaybackInfo;
import org.dsi.ifc.androidauto2.TrackData;

/**
 * Mitlaufende Lyrics im Kartenfenster des Tachos (nur Stufe 3). Nach dem Start aus. Eingeschaltet wird das Fenster nur
 * ausgeliehen, solange Musik mit Text läuft, sonst bleibt oder kommt die Google-Karte.
 */
public final class KartenLyrics {
    private static final Object SPERRE = new Object();
    private static final Zeile ZEILE = new Zeile();
    /** So lange darf Text oder Wiedergabe fehlen, bevor die Karte zurückkommt (Liedwechsel, kurze Pause). */
    private static final long GEDULD = Long.getLong("golfaid.geduld", 20000L).longValue();
    private static final long PAUSE_NACH_FEHLER = Long.getLong("golfaid.fehlerpause", 30000L).longValue();
    private static final int FEHLER_GRENZE = 3;

    private static boolean eingebaut;
    private static boolean wunsch;
    private static boolean spielt = true;       // Zustand kommt nur bei Änderung, das laufende Lied zählt als "spielt"
    private static long textZuletzt, spieltZuletzt;
    private static int stand;                   // zählt jede Änderung der Anzeige
    private static Thread ablauf;
    private static Sendung sendung;

    private KartenLyrics() { }

    // ---- Einklinkpunkte in AndroidAutoTarget (jeweils erste Anweisung der Methode), müssen sofort zurückkehren

    public static void lied(TrackData t, int gueltig) {
        synchronized (SPERRE) {
            eingebaut = true;
            if (t == null || gueltig != 1) return;
            long jetzt = System.currentTimeMillis();
            boolean neu = ZEILE.melde(t.title, t.artist, t.album, jetzt);
            if (ZEILE.text() != null) textZuletzt = jetzt;
            if (neu) { stand++; SPERRE.notifyAll(); }
        }
    }

    public static void zustand(PlaybackInfo p, int gueltig) {
        synchronized (SPERRE) {
            eingebaut = true;
            if (p == null || gueltig != 1) return;
            boolean s = p.status == 1;
            if (spielt && !s) spieltZuletzt = System.currentTimeMillis();
            if (s != spielt) { spielt = s; SPERRE.notifyAll(); }
        }
    }

    // ---- Bedienung

    /** true, wenn dieses Jar die Einklinkpunkte hat und schon Musikdaten kamen. */
    static boolean bereit() { synchronized (SPERRE) { return eingebaut; } }

    static void umschalten() {
        synchronized (SPERRE) {
            wunsch = !wunsch;
            Proto.sag("Kartenlyrics " + (wunsch ? "an" : "aus") + ", Text " + (ZEILE.text() != null ? "da" : "keiner"));
            if (wunsch) {
                textZuletzt = ZEILE.text() != null ? System.currentTimeMillis() : 0L;
                if (ablauf == null) {
                    ablauf = new Thread("golfaid-karte") {
                        public void run() { arbeite(); }
                    };
                    ablauf.setDaemon(true);
                    ablauf.start();
                    wache(ablauf);
                }
            }
            SPERRE.notifyAll();
        }
    }

    // ---- Eigener Ablauf, läuft nur vom Einschalten bis zur Rückgabe des Fensters

    /** Nur mit SPERRE. */
    private static boolean gewollt(long jetzt) {
        if (!wunsch || Konfig.aus()) return false;
        if (!spielt && jetzt - spieltZuletzt > GEDULD) return false;
        return ZEILE.text() != null || jetzt - textZuletzt < GEDULD;
    }

    private static void arbeite() {
        int fehler = 0, gezeigt = -1;
        long nichtVor = 0L, verbindungGeprueft = 0L, letztesBild = 0L, beginn = 0L;
        boolean verbunden = false, laeuft = false, gestoppt = false;
        Sendung s = null;
        try {
            while (true) {
                String titel, interpret, text;
                int nr;
                boolean soll, an;
                long jetzt = System.currentTimeMillis();
                if (jetzt - verbindungGeprueft >= 2000L || jetzt < verbindungGeprueft) {
                    verbindungGeprueft = jetzt;
                    verbunden = AidZugang.verbunden(Start.dienste);
                }
                synchronized (SPERRE) {
                    an = wunsch;
                    if (!an && s == null) { ablauf = null; return; }
                    soll = verbunden && gewollt(jetzt);
                    titel = ZEILE.titel();
                    interpret = ZEILE.interpret();
                    text = ZEILE.text();
                    nr = stand;
                    if (s == null && (!soll || jetzt < nichtVor)) { SPERRE.wait(1000L); continue; }
                }
                try {
                    if (s == null) {
                        s = new Sendung();
                        synchronized (SPERRE) { sendung = s; }
                        laeuft = gestoppt = false;
                        beginn = jetzt;
                    }
                    if (!gestoppt) {
                        if (!soll || s.skriptWeg()) { s.brichAb(); gestoppt = true; }
                        else if (!laeuft) {
                            // Skript und Player brauchen zusammen höchstens etwa 20 s
                            if (jetzt - beginn > 40000L) throw new java.io.IOException("Player kam nicht");
                            laeuft = s.verbinde(titel, interpret, text == null ? "" : text);
                            if (laeuft) { gezeigt = nr; letztesBild = System.currentTimeMillis(); Proto.sag("Kartenlyrics: Bild laeuft"); }
                        } else if (nr != gezeigt) {
                            s.zeige(titel, interpret, text == null ? "" : text);
                            gezeigt = nr;
                            letztesBild = jetzt;
                        } else if (jetzt - letztesBild >= 1000L || jetzt < letztesBild) {
                            s.lebenszeichen();
                            letztesBild = jetzt;
                        }
                    }
                } catch (Throwable t) {
                    Proto.sag("Kartenlyrics: " + t);
                    if (s != null) { s.brichAb(); gestoppt = true; }
                    else { nichtVor = jetzt + PAUSE_NACH_FEHLER; fehler++; }
                }
                if (s != null && s.fertig()) {
                    synchronized (SPERRE) { sendung = null; }
                    s = null;
                    if (soll) {         // nicht von uns gewollt zu Ende
                        // Lief das Bild lange gut, zählt der Fehler von vorn.
                        fehler = laeuft && jetzt - beginn > 300000L ? 1 : fehler + 1;
                        nichtVor = jetzt + PAUSE_NACH_FEHLER;
                    } else if (laeuft) fehler = 0;
                }
                synchronized (SPERRE) {
                    if (fehler >= FEHLER_GRENZE) {
                        wunsch = false;
                        fehler = 0;
                        Proto.sag("Kartenlyrics: " + FEHLER_GRENZE + " Fehler, ausgeschaltet bis zum naechsten Tastendruck");
                    }
                    if (s != null && nr == stand && (laeuft || gestoppt)) SPERRE.wait(250L);
                }
            }
        } catch (Throwable t) {
            Proto.sag("Kartenlyrics beendet: " + t);
            if (s != null) s.brichAb();
            synchronized (SPERRE) { ablauf = null; sendung = null; wunsch = false; }
        }
    }

    /** Nimmt der Player nichts mehr ab, hängt der Ablauf im Schreiben fest. Dann muss jemand anderes abbrechen. */
    private static void wache(final Thread wen) {
        Thread t = new Thread("golfaid-karte-wache") {
            public void run() {
                try {
                    while (wen.isAlive()) {
                        Sendung s;
                        synchronized (SPERRE) { s = sendung; }
                        if (s != null && s.klemmt(System.currentTimeMillis())) {
                            Proto.sag("Kartenlyrics: Player nimmt nichts mehr ab, breche ab");
                            s.brichAb();
                        }
                        Thread.sleep(1000L);
                    }
                } catch (InterruptedException e) {
                    // Ende
                }
            }
        };
        t.setDaemon(true);
        t.start();
    }
}
