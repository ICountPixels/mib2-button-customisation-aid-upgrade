package golfaid.karte;

import java.util.zip.Inflater;

/** Vorgezeichnete Schrift, 16 Graustufen. Das Java im Auto hat keine eigenen Schriften. */
final class Schrift {
    static final int GROSS = 0;     // 42 fett
    static final int MITTEL = 1;    // 28 fett
    static final int KLEIN = 2;     // 20 normal

    private final byte[] d;
    /** Zeichen aufsteigend, dazu Beginn der Angaben und der Punkte in d. */
    private final char[][] zeichen = new char[3][];
    private final int[][] punkte = new int[3][];
    private final int[] kopf = new int[3];

    Schrift() throws Exception {
        d = auspacken();
        int p = 0;
        for (int g = 0; g < 3; g++) {
            int n = kurz(p + 2);
            kopf[g] = p + 4;
            p = kopf[g] + 7 * n;
            zeichen[g] = new char[n];
            punkte[g] = new int[n];
            for (int i = 0; i < n; i++) {
                int k = kopf[g] + 7 * i;
                zeichen[g][i] = (char) kurz(k);
                punkte[g][i] = p;
                p += ((d[k + 5] & 255) * (d[k + 6] & 255) + 1) / 2;
            }
        }
        if (p != d.length) throw new IllegalStateException("Schrift: " + p + " statt " + d.length);
    }

    private int kurz(int p) { return (d[p] & 255) << 8 | (d[p + 1] & 255); }

    private static byte[] auspacken() throws Exception {
        String[] t = SchriftDaten.teile();
        byte[] z = new byte[SchriftDaten.GEPACKT];
        int n = 0, wert = 0, bits = 0;
        for (int i = 0; i < t.length; i++) for (int j = 0; j < t[i].length(); j++) {
            wert = (wert << 7 | t[i].charAt(j)) & 0xFFFF;
            bits += 7;
            if (bits >= 8 && n < z.length) { bits -= 8; z[n++] = (byte) (wert >> bits); }
        }
        byte[] r = new byte[SchriftDaten.ROH];
        Inflater f = new Inflater();
        try {
            f.setInput(z);
            int m = 0;
            while (m < r.length) {
                int k = f.inflate(r, m, r.length - m);
                if (k <= 0) throw new IllegalStateException("Schrift unvollständig: " + m);
                m += k;
            }
        } finally {
            f.end();
        }
        return r;
    }

    private int stelle(int g, char c) {
        char[] z = zeichen[g];
        int a = 0, b = z.length - 1;
        while (a <= b) {
            int m = (a + b) >> 1;
            if (z[m] == c) return m;
            if (z[m] < c) a = m + 1; else b = m - 1;
        }
        return -1;
    }

    private int finde(int g, char c) {
        int i = stelle(g, c);
        return i >= 0 ? i : stelle(g, '?');
    }

    /** Ersetzt, was die Schrift nicht kennt, und wirft Unsichtbares weg. */
    String sauber(String s) {
        StringBuffer b = new StringBuffer();
        for (int i = 0; i < s.length(); i++) {
            int c = s.charAt(i);
            if (c <= 0x20 || c == 0xA0 || (c >= 0x2000 && c <= 0x200A) || c == 0x202F || c == 0x3000) {
                if (b.length() > 0 && b.charAt(b.length() - 1) != ' ') b.append(' ');
            } else if (c == 0x259) b.append('e');        // aserbaidschanisch
            else if (c == 0x18F) b.append('E');
            else if (c == 0x1E9E) b.append("SS");
            else if (c == 0x2010 || c == 0x2011 || c == 0x2012 || c == 0x2212) b.append('-');
            else if (c == 0x2032 || c == 0x2BC) b.append('\'');
            else if (stelle(GROSS, (char) c) >= 0) b.append((char) c);
            else if (!unsichtbar(c)) b.append('?');
        }
        return b.toString().trim();
    }

    /** Einzelne Akzente, Richtungszeichen, Emojis und Notenzeichen fallen weg. */
    private static boolean unsichtbar(int c) {
        return c == 0xAD || (c >= 0x7F && c < 0xA0) || (c >= 0x300 && c <= 0x36F) || (c >= 0x200B && c <= 0x200F) || (c >= 0x2028 && c <= 0x202E)
                || (c >= 0x2060 && c <= 0x206F) || (c >= 0x2190 && c <= 0x2BFF) || (c >= 0xD800 && c <= 0xDFFF) || (c >= 0xFE00 && c <= 0xFE0F) || c == 0xFEFF;
    }

    int breite(int g, String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) n += d[kopf[g] + 7 * finde(g, s.charAt(i)) + 2] & 255;
        return n;
    }

    /** Zeichnet s ab x, Oberkante y der Schriftzeile, in ein Helligkeitsbild. hell = volle Helligkeit (17 bis 235). */
    void zeichne(int g, String s, byte[] bild, int breite, int x, int y, int hell) {
        int hoehe = bild.length / breite;
        for (int i = 0; i < s.length(); i++) {
            int n = finde(g, s.charAt(i));
            int k = kopf[g] + 7 * n;
            int w = d[k + 5] & 255, h = d[k + 6] & 255, p = punkte[g][n] * 2;
            int x0 = x + d[k + 3], y0 = y + d[k + 4];
            for (int zy = y0; zy < y0 + h; zy++) for (int zx = x0; zx < x0 + w; zx++, p++) {
                int a = (p & 1) == 0 ? d[p >> 1] >> 4 & 15 : d[p >> 1] & 15;
                if (a == 0 || zx < 0 || zx >= breite || zy < 0 || zy >= hoehe) continue;
                int neu = Bild.SCHWARZ + (hell - Bild.SCHWARZ) * a / 15;
                int o = zy * breite + zx;
                if (neu > (bild[o] & 255)) bild[o] = (byte) neu;
            }
            x += d[k + 2] & 255;
        }
    }
}
