package golfaid;

import de.vw.mib.bap.datatypes.BAPString;
import de.vw.mib.bap.mqbab2.audiosd.functions.CurrentStationInfo;
import de.vw.mib.bap.mqbab2.generated.audiosd.serializer.CurrentStationInfo_Status;
import golfaid.lrc.Lrc;
import golfaid.lrc.Namen;
import golfaid.lrc.Uhr;
import golfaid.lrc.Zeilen;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.util.StringTokenizer;
import org.dsi.ifc.androidauto2.PlaybackInfo;
import org.dsi.ifc.androidauto2.TrackData;

/**
 * Lyrics-Zeile in der Medienansicht des Tachos. Zwei Quellen:
 *  1. Handy-App: schickt die Zeile im Album-Feld, erkennbar am Zeichen U+266A am Anfang.
 *  2. LRC-Datei auf der SD-Karte (Ordner lyrics): Das Auto schaltet selbst nach der Abspielzeit von Android Auto.
 * Titel und Hauptbildschirm bleiben unverändert, ersetzt wird nur das Feld auf dem Weg zum Tacho.
 */
public final class Lyrics {
    public static final char MARKE = '\u266A';
    private static final Object SPERRE = new Object();
    private static final Uhr UHR = new Uhr(1000L, 300L);

    /** Bis zum ersten Umschalten gilt lyrics_start, auch wenn die Datei erst nach dem ersten Lied gelesen wird. */
    private static boolean gewaehlt;
    private static boolean wahl;
    private static String lied;
    private static Lrc lrc;
    private static Lrc roh;
    private static int umbruch;
    private static String vomHandy;
    /** Echtes Album des laufenden Liedes, solange die Handy-App das Feld für die Textzeile benutzt. */
    private static String album = "";
    private static String gezeigt;
    private static Thread takt;
    private static long letztePos = -1L;
    private static long letztePosZeit;
    private static boolean sekunden;
    private static int gegenstimmen;
    private static int positionen;

    private Lyrics() { }

    static boolean an() {
        synchronized (SPERRE) {
            return gewaehlt ? wahl : Konfig.ja("lyrics_start", false);
        }
    }

    /** Zeilen neu teilen, wenn sich lyrics_zeichen geändert hat. Nur mit SPERRE aufrufen. */
    private static void teile() {
        int z = Konfig.zahl("lyrics_zeichen", 34);
        if (roh == null || (lrc != null && z == umbruch)) return;
        umbruch = z;
        lrc = Zeilen.umbrechen(roh, z, 72, 8000L);
    }

    /** Taste "Lyrics ein/aus". */
    public static void umschalten() {
        boolean jetzt;
        synchronized (SPERRE) {
            jetzt = !an();
            gewaehlt = true;
            wahl = jetzt;
            taktgeber();
            SPERRE.notifyAll();
        }
        Proto.sag("Lyrics " + (jetzt ? "an" : "aus") + ", Lied " + lied + ", Quelle "
                + (vomHandy != null ? "Handy" : lrc != null ? "Datei" : "keine"));
        zeichne();
    }

    // ---- Einklinkpunkte in AndroidAutoTarget (jeweils erste Anweisung der Methode)

    public static void lied(TrackData t, int gueltig) {
        if (t == null || gueltig != 1 || Konfig.aus()) return;
        boolean neu;
        boolean andereZeile = false;
        synchronized (SPERRE) {
            String zeile = null;
            if (t.album != null && t.album.length() > 0 && t.album.charAt(0) == MARKE) {
                zeile = t.album.substring(1).trim();
            }
            if (zeile == null ? vomHandy != null : !zeile.equals(vomHandy)) andereZeile = true;
            vomHandy = zeile;
            String name = Namen.rein(t.artist) + "\u0001" + Namen.rein(t.title);
            neu = !name.equals(lied);
            if (neu) album = "";
            // Das Musik-Jar erkennt ein neues Lied an Titel, Interpret und Album und verwirft dann ein älteres Cover.
            // Darum steht hier immer das Album, das zu diesem Lied schon einmal gemeldet wurde.
            if (zeile == null) album = t.album == null ? "" : t.album;
            else t.album = album;
            if (neu) {
                lied = name;
                lrc = null;
                roh = null;
                UHR.neu();
                letztePos = -1L;
                positionen = 0;
            }
            if (vomHandy == null) {     // Handy-App beendet: Die Datei übernimmt wieder
                taktgeber();
                SPERRE.notifyAll();
            }
        }
        if (neu) {
            Proto.fein("Lied: " + Namen.rein(t.artist) + " - " + Namen.rein(t.title) + ", Dauer " + t.duration);
            // Sekunden oder Millisekunden: Kein Lied dauert drei Stunden.
            lade(Namen.rein(t.artist), Namen.rein(t.title), t.duration > 10800 ? t.duration / 1000 : t.duration);
        }
        if (andereZeile) zeichne();
    }

    public static void zustand(PlaybackInfo p, int gueltig) {
        if (p == null || gueltig != 1) return;
        Proto.fein("Wiedergabe: Zustand " + p.status + " App " + p.playbackApp);
        synchronized (SPERRE) {
            UHR.laeuft(p.status == 1, System.currentTimeMillis());
            SPERRE.notifyAll();
        }
    }

    public static void position(int wert, int gueltig) {
        if (gueltig != 1 || wert < 0) return;
        long jetzt = System.currentTimeMillis();
        boolean sprung;
        synchronized (SPERRE) {
            String einheit = Konfig.text("position_einheit", "auto").toLowerCase();
            if (einheit.equals("s")) sekunden = true;
            else if (einheit.equals("ms")) sekunden = false;
            else if (letztePos >= 0L && wert > letztePos) {
                // Aus zwei Meldungen: Läuft der Wert etwa so schnell wie die Uhr in ms oder tausendmal langsamer?
                long werte = wert - letztePos;
                long zeit = jetzt - letztePosZeit;
                if (zeit > 400L && zeit < 5000L) {
                    boolean s = werte * 20L < zeit;
                    // Erst zwei gleiche Messungen hintereinander zählen, ein Vorspulen sieht einmal anders aus.
                    if (s == sekunden || (!s && werte * 5L <= zeit)) gegenstimmen = 0;
                    else if (++gegenstimmen >= 2) { sekunden = s; gegenstimmen = 0; }
                }
            }
            letztePos = wert;
            letztePosZeit = jetzt;
            sprung = UHR.melde(sekunden ? wert * 1000L : wert, jetzt);
            if (positionen++ < 5 || sprung) Proto.fein("Position " + wert + (sekunden ? " s" : " ms") + (sprung ? ", Uhr gestellt" : ""));
            teile();
            taktgeber();
            if (sprung) SPERRE.notifyAll();
        }
    }

    // ---- Einklinkpunkt in CurrentStationInfo (Android Auto, nach dem Füllen der Felder)

    public static void anwenden(CurrentStationInfo_Status s) {
        if (s == null || Konfig.aus()) return;
        String z;
        synchronized (SPERRE) {
            z = an() ? aktuelle(System.currentTimeMillis()) : null;
            gezeigt = z;
        }
        if (z == null) return;
        if (z.length() == 0) z = String.valueOf(MARKE);
        String feld = Konfig.text("lyrics_feld", "interpret").toLowerCase();
        if (feld.equals("titel")) setze(s.primaryInformation, z);
        else if (feld.equals("album")) { setze(s.tertiaryInformation, z); s.ti_Type = 74; }
        else { setze(s.secondaryInformation, z); s.si_Type = 73; }
    }

    private static void setze(BAPString ziel, String text) {
        ziel.setContent(text);
    }

    /** null = keine Lyrics, normale Anzeige lassen. "" = Pause im Text. */
    private static String aktuelle(long jetzt) {
        if (vomHandy != null) return vomHandy;
        if (lrc == null || !UHR.bekannt()) return null;
        int i = lrc.zeile(UHR.stand(jetzt) + Konfig.zahl("lyrics_vorhalt_ms", 0));
        return i < 0 ? "" : lrc.texte[i];
    }

    private static void zeichne() {
        CurrentStationInfo.refreshLater();
    }

    // ---- Datei und Takt

    private static void lade(final String interpret, final String titel, final int dauer) {
        if (titel.length() == 0) return;
        final String fuer = interpret + "\u0001" + titel;
        Thread t = new Thread("golfaid-lrc") {
            public void run() {
                Lrc l = null;
                String wo = null;
                try {
                    String name = Namen.datei(interpret, titel);
                    StringTokenizer o = new StringTokenizer(Konfig.text("lyrics_ordner", "/fs/sda0/lyrics;/fs/sda0/lyrics/lyrics;/fs/sdb0/lyrics;/fs/sdb0/lyrics/lyrics"), ";");
                    while (l == null && o.hasMoreTokens()) {
                        File f = new File(o.nextToken().trim(), name);
                        if (f.isFile() && f.length() < 100000L) {
                            l = Lrc.lies(inhalt(f));
                            wo = f.getPath();
                            if (l != null && l.andereFassung(dauer)) {
                                Proto.sag("LRC " + wo + " gehört zu einer anderen Fassung (" + l.laenge + " statt " + dauer + " s)");
                                l = null;
                            }
                        }
                    }
                    Proto.fein(l == null ? "Keine LRC-Datei: " + name : "LRC " + wo + ", " + l.zeiten.length + " Zeilen");
                } catch (Throwable e) {
                    Proto.sag("LRC nicht lesbar: " + e);
                }
                if (l == null) return;
                synchronized (SPERRE) {
                    if (!fuer.equals(lied)) return;     // inzwischen läuft ein anderes Lied
                    roh = l;
                    lrc = null;
                    teile();
                    taktgeber();
                    SPERRE.notifyAll();
                }
                zeichne();
            }
        };
        t.setDaemon(true);
        t.start();
    }

    private static String inhalt(File f) throws Exception {
        FileInputStream in = new FileInputStream(f);
        try {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[4096];
            int n;
            while ((n = in.read(b)) > 0) o.write(b, 0, n);
            return o.toString("UTF-8");
        } finally {
            in.close();
        }
    }

    /** Der Takt läuft nur, wenn er gebraucht wird. Nur mit SPERRE aufrufen. */
    private static void taktgeber() {
        if (takt != null || lrc == null || vomHandy != null || !an()) return;
        takt = new Thread("golfaid-takt") {
            public void run() {
                try {
                    takten();
                } catch (Throwable e) {
                    Proto.sag("Takt beendet: " + e);
                    synchronized (SPERRE) { takt = null; }
                }
            }
        };
        takt.setDaemon(true);
        takt.start();
    }

    private static void takten() throws InterruptedException {
        while (true) {
            boolean neu = false;
            synchronized (SPERRE) {
                if (!an() || lrc == null || vomHandy != null) { takt = null; return; }
                long jetzt = System.currentTimeMillis();
                String z = aktuelle(jetzt);
                if (z == null ? gezeigt != null : !z.equals(gezeigt)) {
                    gezeigt = z;
                    neu = true;
                } else {
                    long warte = 1000L;
                    if (UHR.laeuft() && UHR.bekannt()) {
                        long stelle = UHR.stand(jetzt) + Konfig.zahl("lyrics_vorhalt_ms", 0);
                        long n = lrc.naechste(stelle);
                        if (n >= 0L && n - stelle < warte) warte = n - stelle;
                    }
                    SPERRE.wait(warte < 20L ? 20L : warte);
                }
            }
            if (neu) zeichne();
        }
    }
}
