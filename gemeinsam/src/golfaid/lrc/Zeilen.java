package golfaid.lrc;

import java.util.Vector;

/** Bringt Zeilen auf die Länge, die im Tacho Platz hat. */
public final class Zeilen {
    private Zeilen() { }

    /** Bytes in UTF-8. Das Feld zum Tacho fasst höchstens 72 Bytes. */
    public static int bytes(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            n += c < 0x80 ? 1 : c < 0x800 ? 2 : (c >= 0xD800 && c <= 0xDFFF) ? 2 : 3;
        }
        return n;
    }

    private static boolean passt(String s, int maxZeichen, int maxBytes) {
        return s.length() <= maxZeichen && bytes(s) <= maxBytes;
    }

    /** Teilt an Leerzeichen, überlange Wörter hart. Nie leer. */
    public static String[] teile(String text, int maxZeichen, int maxBytes) {
        if (maxZeichen < 4) maxZeichen = 4;
        if (maxBytes < 12) maxBytes = 12;
        Vector v = new Vector();
        String rest = text.trim();
        while (!passt(rest, maxZeichen, maxBytes)) {
            int schnitt = 0;
            int leer = 0;
            for (int i = 1; i <= rest.length() && passt(rest.substring(0, i), maxZeichen, maxBytes); i++) {
                schnitt = i;
                if (i < rest.length() && rest.charAt(i) == ' ') leer = i;
            }
            int hier = leer > 0 ? leer : schnitt;
            if (leer == 0 && hier < rest.length() && rest.charAt(hier) >= 0xDC00 && rest.charAt(hier) <= 0xDFFF) hier--;
            v.addElement(rest.substring(0, hier).trim());
            rest = rest.substring(hier).trim();
        }
        v.addElement(rest);
        String[] r = new String[v.size()];
        for (int i = 0; i < r.length; i++) r[i] = (String) v.elementAt(i);
        return r;
    }

    /** Teilt lange Zeilen und verteilt ihre Zeit nach Textlänge. Eine Zeile dauert dabei höchstens hoechstens ms. */
    public static Lrc umbrechen(Lrc l, int maxZeichen, int maxBytes, long hoechstens) {
        if (l == null) return null;
        Vector z = new Vector();
        Vector t = new Vector();
        for (int i = 0; i < l.zeiten.length; i++) {
            String[] teile = teile(l.texte[i], maxZeichen, maxBytes);
            long start = l.zeiten[i];
            long dauer = i + 1 < l.zeiten.length ? l.zeiten[i + 1] - start : hoechstens;
            if (dauer > hoechstens) dauer = hoechstens;
            int ganz = 0;
            for (int k = 0; k < teile.length; k++) ganz += teile[k].length() + 1;
            int bis = 0;
            for (int k = 0; k < teile.length; k++) {
                z.addElement(new Long(start + dauer * bis / ganz));
                t.addElement(teile[k]);
                bis += teile[k].length() + 1;
            }
        }
        long[] zeiten = new long[z.size()];
        String[] texte = new String[z.size()];
        for (int i = 0; i < zeiten.length; i++) {
            zeiten[i] = ((Long) z.elementAt(i)).longValue();
            texte[i] = (String) t.elementAt(i);
        }
        Lrc r = new Lrc(zeiten, texte);
        r.laenge = l.laenge;
        return r;
    }
}
