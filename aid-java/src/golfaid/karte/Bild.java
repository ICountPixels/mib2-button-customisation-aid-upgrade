package golfaid.karte;

import java.util.Vector;

/**
 * Setzt Titel, Interpret und Textzeile in den Teil des Kartenfensters, den die runden Instrumente auch in voller
 * Größe frei lassen (gemessen am 25.12.2026: x 200 bis 590, y 62 bis 375 von 800x480; Mitte nach dem Probefilm nachgestellt).
 */
final class Bild {
    static final int SCHWARZ = 16;
    /** Ausschnitt in Bildblöcken zu 16 Punkten. Alles außerhalb bleibt schwarz. */
    static final int BX = 12, BY = 3, BB = 26, BH = 21;
    static final int BREITE = BB * 16, HOEHE = BH * 16;

    private static final int MITTE = 398 - BX * 16;
    private static final int PLATZ = 368;
    private static final int OBEN = 64 - BY * 16;
    private static final int UNTEN = 374 - BY * 16;
    private static final int WEISS = 235, HELL = 200, GRAU = 150;

    private final Schrift s;

    Bild(Schrift s) { this.s = s; }

    /** zeile "" = Pause im Text. */
    void male(byte[] ziel, String titel, String interpret, String zeile) {
        for (int i = 0; i < ziel.length; i++) ziel[i] = (byte) SCHWARZ;
        int y = OBEN;
        // Der Titel steht immer da, höchstens zwei Zeilen
        String[] t = teile(Schrift.MITTEL, s.sauber(titel), 2);
        for (int i = 0; i < t.length; i++, y += 34) mitte(Schrift.MITTEL, t[i], ziel, y, HELL);
        t = teile(Schrift.KLEIN, s.sauber(interpret), 1);
        for (int i = 0; i < t.length; i++, y += 26) mitte(Schrift.KLEIN, t[i], ziel, y, GRAU);
        y += 6;
        String z = s.sauber(zeile);
        if (z.length() == 0) z = "\u2022 \u2022 \u2022";
        int g = Schrift.GROSS, h = 50, platz = UNTEN - y;
        Vector v = umbruch(g, z);
        if (v.size() * h > platz) { g = Schrift.MITTEL; h = 36; v = umbruch(g, z); }
        t = kuerze(g, v, Math.max(1, platz / h));
        y += (platz - t.length * h) / 2;
        for (int i = 0; i < t.length; i++, y += h) mitte(g, t[i], ziel, y, WEISS);
    }

    private void mitte(int g, String z, byte[] ziel, int y, int hell) {
        s.zeichne(g, z, ziel, BREITE, MITTE - s.breite(g, z) / 2, y, hell);
    }

    private String[] teile(int g, String z, int hoechstens) { return kuerze(g, umbruch(g, z), hoechstens); }

    /** An Leerzeichen trennen, überlange Wörter hart. */
    private Vector umbruch(int g, String z) {
        Vector v = new Vector();
        while (z.length() > 0) {
            int n = 0, leer = 0;
            while (n < z.length() && s.breite(g, z.substring(0, n + 1)) <= PLATZ) {
                n++;
                if (n < z.length() && z.charAt(n) == ' ') leer = n;
            }
            if (n < z.length() && leer > 0) n = leer;
            if (n == 0) n = 1;
            v.addElement(z.substring(0, n).trim());
            z = z.substring(n).trim();
        }
        return v;
    }

    private String[] kuerze(int g, Vector v, int hoechstens) {
        String[] r = new String[Math.min(v.size(), hoechstens)];
        for (int i = 0; i < r.length; i++) r[i] = (String) v.elementAt(i);
        if (v.size() > r.length && r.length > 0) {
            String l = r[r.length - 1];
            while (l.length() > 0 && s.breite(g, l + "\u2026") > PLATZ) l = l.substring(0, l.length() - 1);
            r[r.length - 1] = l.trim() + "\u2026";
        }
        return r;
    }
}
