package golfaid;

import de.vw.mib.asl.internal.androidauto.target.AidZugang;
import java.io.InputStream;

/**
 * Wechsel innerhalb des Kartenfensters: Der Displaymanager zeigt im Kombi-Zusammenhang 70 statt der
 * Google-Karte (Fenster 3) ein anderes Fenster. Nichts wird beendet, der Karten-Player läuft weiter.
 * Dieselben zwei Befehle benutzt der Player der Cluster Map selbst (player/opengl_gpu.cc, dmdt_pair).
 */
public final class Fenster {
    private static final String DMDT = System.getProperty("golfaid.dmdt",
            "LD_PRELOAD=/eso/lib/gal_dualscreen/libdmdt_flush.so LD_LIBRARY_PATH=/eso/lib:/lib:/usr/lib IPL_CONFIG_DIR=/etc/eso/production /eso/bin/apps/dmdt");
    private static final long ZEITGRENZE = 6000L;
    private static boolean anderes;
    private static boolean laeuft;

    private Fenster() { }

    static synchronized void wechsle() {
        int id = Konfig.zahl("fenster_id", 0);
        if (id <= 0 || id > 999) { Proto.sag("Kartenfenster: fenster_id ist nicht eingerichtet"); return; }
        // Endet Android Auto, stellt der Karten-Player das Fenster selbst zurück.
        if (anderes && !AidZugang.verbunden(Start.dienste)) anderes = false;
        if (anderes) karte();
        else zeige(DMDT + " dc 70 " + id + " && " + DMDT + " sc 4 70", true);
    }

    /** Fester Rückweg: Google-Karte (3), solange der Player lebt, sonst Karte von VW (33). */
    static synchronized void karte() {
        zeige("P=`pidin ar 2>/dev/null`; [ -n \"$P\" ] || echo 'pidin ohne Antwort'; F=33; "
                + "if echo \"$P\" | grep '[s]tream-player' >/dev/null; then F=3; fi; echo \"Fenster $F\"; "
                + DMDT + " dc 70 $F && " + DMDT + " sc 4 70", false);
    }

    private static void zeige(String befehl, final boolean ziel) {
        if (laeuft) { Proto.sag("Kartenfenster: voriger Wechsel läuft noch"); return; }
        laeuft = true;
        starte(befehl, new Ergebnis() {
            public void fertig(int ergebnis) {
                synchronized (Fenster.class) {
                    laeuft = false;
                    if (ergebnis == OK) anderes = ziel;
                    // Der Befehl kann noch wirken. Der nächste Druck nimmt dann den festen Rückweg zur Karte.
                    if (ergebnis == ZU_LANGE) anderes = true;
                }
                Proto.sag(ergebnis == OK ? "Kartenfenster zeigt jetzt " + (ziel ? "das andere Fenster" : "die Karte")
                        : ergebnis == ZU_LANGE ? "Kartenfenster: Stand unklar, der nächste Druck geht zur Karte"
                        : "Kartenfenster: Wechsel fehlgeschlagen, Stand bleibt");
            }
        });
    }

    /** Eigenes Skript, nur von der Karte oder aus dem Ordner der Oberfläche. */
    static void skript(String pfad) {
        boolean erlaubt = pfad.startsWith("/fs/sda0/") || pfad.startsWith("/fs/sdb0/") || pfad.startsWith("/mnt/app/eso/hmi/lsd/");
        for (int i = 0; i < pfad.length(); i++) {
            char c = pfad.charAt(i);
            if (!((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '/' || c == '.' || c == '_' || c == '-')) erlaubt = false;
        }
        if (!erlaubt || pfad.indexOf("..") >= 0) { Proto.sag("Skript nicht erlaubt: " + pfad); return; }
        starte("sh " + pfad, null);
    }

    private static final int OK = 0;
    private static final int FEHLER = 1;
    private static final int ZU_LANGE = 2;

    interface Ergebnis { void fertig(int ergebnis); }

    /** Führt den Befehl neben der Bedienung aus. Nach ZEITGRENZE wird nicht länger gewartet, er kann dann noch weiterlaufen. */
    private static void starte(final String befehl, final Ergebnis danach) {
        Thread t = new Thread("golfaid-befehl") {
            public void run() {
                int ergebnis = FEHLER;
                try {
                    final Process p = Runtime.getRuntime().exec(new String[] { "/bin/sh", "-c", "( " + befehl + " ) 2>&1" });
                    p.getOutputStream().close();
                    final InputStream in = p.getInputStream();
                    final StringBuffer b = new StringBuffer();
                    Thread l = new Thread("golfaid-ausgabe") {
                        public void run() {
                            try {
                                int c;
                                while ((c = in.read()) >= 0) if (b.length() < 600) b.append((char) c);
                            } catch (Throwable e) {
                                // Befehl wurde beendet
                            }
                        }
                    };
                    l.setDaemon(true);
                    l.start();
                    long bis = System.currentTimeMillis() + ZEITGRENZE;
                    int code = -1;
                    boolean fertig = false;
                    while (!fertig && System.currentTimeMillis() < bis) {
                        try {
                            code = p.exitValue();
                            fertig = true;
                        } catch (IllegalThreadStateException e) {
                            Thread.sleep(50L);
                        }
                    }
                    if (!fertig) p.destroy();
                    l.join(500L);
                    Proto.sag("Befehl " + (fertig ? "fertig, Rückgabe " + code : "dauert über 6 s, läuft vielleicht weiter") + ": " + b.toString().trim());
                    ergebnis = !fertig ? ZU_LANGE : code == 0 ? OK : FEHLER;
                } catch (Throwable e) {
                    Proto.sag("Befehl fehlgeschlagen: " + e);
                }
                if (danach != null) danach.fertig(ergebnis);
            }
        };
        t.setDaemon(true);
        t.start();
    }
}
