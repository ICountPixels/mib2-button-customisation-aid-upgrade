package golfaid;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.util.Hashtable;
import java.util.StringTokenizer;

/**
 * Einstellungen aus einer Textdatei. Gelesen wird die erste vorhandene Datei der Liste.
 *
 * Dateien fasst nur ein eigener Hintergrund-Ablauf an, alle paar Sekunden. Tasten, Tacho und Lyrics sehen
 * immer nur den fertigen Stand im Speicher: Im Bedienablauf der Oberfläche hängt auch die Lebenszeichen-
 * Überwachung, eine träge SD-Karte dürfte ihn sonst nicht aufhalten.
 */
public final class Konfig {
    private static final String KARTE = System.getProperty("golfaid.karte", "/fs/sda0;/fs/sdb0");
    private static final String PFADE = System.getProperty("golfaid.konfig",
            "/tmp/golf-aid.conf;/fs/sda0/golf-aid.conf;/fs/sdb0/golf-aid.conf;/mnt/app/eso/hmi/lsd/golf-aid.conf");
    private static final String AUS = System.getProperty("golfaid.aus",
            "/tmp/golf-aid-aus;/fs/sda0/golf-aid-aus;/fs/sda0/golf-aid-aus.txt;/fs/sdb0/golf-aid-aus;/fs/sdb0/golf-aid-aus.txt;/mnt/app/eso/hmi/lsd/golf-aid-aus");
    private static final long TAKT = 3000L;

    /** Wird nur als Ganzes ausgetauscht, nie verändert. */
    private static volatile Hashtable werte = new Hashtable();
    private static volatile boolean aus = false;
    /** Vorab berechnet, weil es bei jeder Taste gefragt wird. */
    static volatile boolean tastenMitschreiben = false;
    private static String stand = "";
    private static Thread leser;

    private Konfig() { }

    /** Startet den Hintergrund-Ablauf. Der erste Blick auf die Karte kommt erst, wenn die Oberfläche läuft. */
    static synchronized void starte(final long wartezeit) {
        if (leser != null) return;
        leser = new Thread("golfaid-konfig") {
            public void run() {
                try {
                    Thread.sleep(wartezeit);
                    while (true) {
                        lies();
                        Thread.sleep(TAKT);
                    }
                } catch (Throwable t) {
                    Proto.sag("Einstellungen werden nicht mehr gelesen: " + t);
                }
            }
        };
        leser.setDaemon(true);
        leser.setPriority(Thread.MIN_PRIORITY + 1);
        leser.start();
    }

    /** true, wenn die Not-Aus-Datei liegt: Dann verhält sich alles wie ab Werk. */
    public static boolean aus() {
        return aus;
    }

    public static String text(String name, String sonst) {
        String s = (String) werte.get(name);
        return s == null || s.length() == 0 ? sonst : s;
    }

    public static int zahl(String name, int sonst) {
        try {
            return Integer.parseInt(text(name, String.valueOf(sonst)));
        } catch (NumberFormatException e) {
            return sonst;
        }
    }

    public static boolean ja(String name, boolean sonst) {
        String s = text(name, sonst ? "1" : "0").toLowerCase();
        return s.equals("1") || s.equals("ja") || s.equals("an");
    }

    private static File erste(String liste) {
        for (StringTokenizer t = new StringTokenizer(liste, ";"); t.hasMoreTokens();) {
            File f = new File(t.nextToken());
            if (f.exists()) return f;
        }
        return null;
    }

    /** Ein Lesedurchgang, nur im Hintergrund-Ablauf (und in der Prüfung). */
    static void lies() {
        try {
            boolean karte = erste(KARTE) != null;
            boolean a = erste(AUS) != null;
            // Karte gezogen: Das zuletzt Gültige bleibt bis zum Neustart.
            if (!a && aus && !karte) a = true;
            if (a != aus) Proto.sag(a ? "NOT-AUS: Datei gefunden, Verhalten wie ab Werk" : "Not-Aus aufgehoben");
            aus = a;
            File f = erste(PFADE);
            if (f == null) return;
            String neu = f.getPath() + "|" + f.lastModified() + "|" + f.length();
            if (neu.equals(stand)) return;
            Hashtable w = lies(f);
            stand = neu;
            Proto.an = !"0".equals(w.get("protokoll"));
            werte = w;
            tastenMitschreiben = ja("tasten_mitschreiben", false);
            Proto.sag("Einstellungen: " + neu + " " + w);
        } catch (Throwable t) {
            Proto.sag("Einstellungen nicht lesbar, alte bleiben: " + t);
        }
    }

    /** Als ISO 8859-1, damit eine als ANSI gespeicherte Datei nicht abgelehnt wird. Gebraucht wird nur ASCII. */
    private static Hashtable lies(File f) throws Exception {
        Hashtable h = new Hashtable();
        BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), "ISO8859_1"));
        try {
            String z;
            while ((z = r.readLine()) != null) {
                if (z.startsWith("\u00EF\u00BB\u00BF")) z = z.substring(3);
                int k = z.indexOf('#');
                if (k >= 0) z = z.substring(0, k);
                int g = z.indexOf('=');
                if (g > 0) h.put(z.substring(0, g).trim().toLowerCase(), z.substring(g + 1).trim());
            }
        } finally {
            r.close();
        }
        return h;
    }
}
