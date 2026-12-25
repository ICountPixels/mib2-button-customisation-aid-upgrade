package golfaid.lrc;

import java.util.Vector;

/**
 * Zeitgesteuerter Liedtext im LRC-Format. Gemeinsam genutzt von der Handy-App und vom Jar im Auto,
 * darum nur Sprachmittel von Java 1.3 und nur Klassen, die es im Auto gibt.
 */
public final class Lrc {
    /** Beginn je Zeile in Millisekunden, aufsteigend. */
    public final long[] zeiten;
    /** Text je Zeile, "" bei einer Pause. */
    public final String[] texte;

    /** Länge des Liedes in Sekunden, zu der dieser Text gehört, -1 = unbekannt. */
    public int laenge = -1;

    public Lrc(long[] zeiten, String[] texte) {
        this.zeiten = zeiten;
        this.texte = texte;
    }

    /** true, wenn der Text zu einer anderen Fassung des Liedes gehört (mehr als 5 s Unterschied). */
    public boolean andereFassung(int sekunden) {
        return laenge > 0 && sekunden > 0 && (laenge - sekunden > 5 || sekunden - laenge > 5);
    }

    /** Liest LRC. Ergebnis null, wenn keine einzige Zeile eine Zeitmarke hat. */
    public static Lrc lies(String quelle) {
        if (quelle == null) return null;
        Vector z = new Vector();
        Vector t = new Vector();
        long versatz = 0L;
        long laenge = -1L;
        int pos = 0;
        int ende = quelle.length();
        while (pos < ende) {
            int nl = quelle.indexOf('\n', pos);
            if (nl < 0) nl = ende;
            String zeile = quelle.substring(pos, nl);
            pos = nl + 1;
            zeile = zeile.trim();
            if (zeile.length() > 0 && zeile.charAt(0) == '\uFEFF') zeile = zeile.substring(1).trim();
            Vector marken = new Vector();
            while (zeile.length() > 0 && zeile.charAt(0) == '[') {
                int zu = zeile.indexOf(']');
                if (zu < 0) break;
                String innen = zeile.substring(1, zu).trim();
                long ms = zeit(innen);
                if (ms >= 0L) marken.addElement(new Long(ms));
                else if (innen.toLowerCase().startsWith("offset:")) versatz = ganz(innen.substring(7).trim());
                else if (innen.toLowerCase().startsWith("length:")) laenge = zeit(innen.substring(7).trim()) / 1000L;
                else if (marken.size() > 0 || innen.indexOf(':') < 0) break;   // Text wie "[Refrain]" bleibt stehen
                zeile = zeile.substring(zu + 1).trim();
            }
            if (marken.size() == 0) continue;
            String text = ohneWortmarken(zeile);
            for (int i = 0; i < marken.size(); i++) {
                z.addElement(marken.elementAt(i));
                t.addElement(text);
            }
        }
        int n = z.size();
        if (n == 0) return null;
        long[] zeiten = new long[n];
        String[] texte = new String[n];
        for (int i = 0; i < n; i++) {       // stabil einsortieren
            long ms = ((Long) z.elementAt(i)).longValue();
            int k = i;
            while (k > 0 && zeiten[k - 1] > ms) {
                zeiten[k] = zeiten[k - 1];
                texte[k] = texte[k - 1];
                k--;
            }
            zeiten[k] = ms;
            texte[k] = (String) t.elementAt(i);
        }
        // Gleiche Zeit zweimal (Original und Übersetzung): die erste nicht leere Zeile gilt.
        int m = 1;
        for (int i = 1; i < n; i++) {
            if (zeiten[i] == zeiten[m - 1]) {
                if (texte[m - 1].length() == 0) texte[m - 1] = texte[i];
                continue;
            }
            zeiten[m] = zeiten[i];
            texte[m++] = texte[i];
        }
        long[] z2 = new long[m];
        String[] t2 = new String[m];
        // Erst jetzt verschieben: Was dabei auf 0 fällt, sind verschiedene Zeilen, keine Übersetzungen.
        for (int i = 0; i < m; i++) z2[i] = zeiten[i] > versatz ? zeiten[i] - versatz : 0L;
        System.arraycopy(texte, 0, t2, 0, m);
        Lrc l = new Lrc(z2, t2);
        l.laenge = laenge > 0L ? (int) laenge : -1;
        return l;
    }

    /** Nummer der Zeile, die zur Zeit ms gilt, -1 vor der ersten. */
    public int zeile(long ms) {
        int u = 0;
        int o = zeiten.length - 1;
        int treffer = -1;
        while (u <= o) {
            int m = (u + o) / 2;
            if (zeiten[m] <= ms) { treffer = m; u = m + 1; } else o = m - 1;
        }
        return treffer;
    }

    /** Beginn der nächsten Zeile nach ms, -1 nach der letzten. */
    public long naechste(long ms) {
        int i = zeile(ms) + 1;
        return i < zeiten.length ? zeiten[i] : -1L;
    }

    /** "mm:ss", "mm:ss.xx", "mm:ss:xx" oder "h:mm:ss.xx" in Millisekunden, sonst -1. */
    static long zeit(String s) {
        int n = s.length();
        if (n < 4 || s.charAt(0) < '0' || s.charAt(0) > '9') return -1L;
        long[] teil = new long[3];
        int anzahl = 0;
        long wert = 0L;
        int stellen = 0;
        int i = 0;
        for (; i < n; i++) {
            char c = s.charAt(i);
            if (c >= '0' && c <= '9') { wert = wert * 10L + (c - '0'); if (++stellen > 4) return -1L; }
            else if (c == ':' && stellen > 0 && anzahl < 2) { teil[anzahl++] = wert; wert = 0L; stellen = 0; }
            else if ((c == '.' || c == ',') && stellen > 0 && anzahl > 0) break;
            else return -1L;
        }
        if (stellen == 0 || anzahl == 0) return -1L;
        teil[anzahl++] = wert;
        long bruch = 0L;
        if (i < n) {
            int st = 0;
            for (i++; i < n; i++) {
                char c = s.charAt(i);
                if (c < '0' || c > '9') return -1L;
                if (st < 3) { bruch = bruch * 10L + (c - '0'); st++; }
            }
            while (st < 3) { bruch *= 10L; st++; }
        }
        if (anzahl == 3) return ((teil[0] * 60L + teil[1]) * 60L + teil[2]) * 1000L + bruch;
        return (teil[0] * 60L + teil[1]) * 1000L + bruch;
    }

    private static long ganz(String s) {
        try {
            if (s.startsWith("+")) s = s.substring(1);
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    /** Entfernt Zeitmarken einzelner Wörter: "<00:12.34> Wort". */
    private static String ohneWortmarken(String s) {
        if (s.indexOf('<') < 0) return s;
        StringBuffer b = new StringBuffer();
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c == '<') {
                int zu = s.indexOf('>', i);
                if (zu > 0 && zeit(s.substring(i + 1, zu)) >= 0L) {
                    i = zu + 1;
                    continue;
                }
            }
            if (!(c == ' ' && (b.length() == 0 || b.charAt(b.length() - 1) == ' '))) b.append(c);
            i++;
        }
        return b.toString().trim();
    }
}
