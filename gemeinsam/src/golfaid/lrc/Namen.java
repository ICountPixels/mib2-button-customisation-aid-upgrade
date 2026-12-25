package golfaid.lrc;

/** Macht aus Interpret und Titel auf Handy und Auto denselben Dateinamen. */
public final class Namen {
    private Namen() { }

    /** Klein schreiben ohne Spracheinstellung und Zeichen für Zeichen: Handy und Auto müssen dasselbe Ergebnis haben. */
    public static String klein(String s) {
        char[] c = s.toCharArray();
        for (int i = 0; i < c.length; i++) {
            if (c[i] >= 'A' && c[i] <= 'Z') c[i] += 32;
            else if (c[i] == '\u0130' || c[i] == '\u0131') c[i] = 'i';      // türkisches I mit und ohne Punkt
            else if (c[i] >= 0x80) c[i] = Character.toLowerCase(c[i]);
        }
        return new String(c);
    }

    /** Schneidet Zusätze ab, die Spotify anhängt, etwa " • Lossless". */
    public static String rein(String s) {
        if (s == null) return "";
        int p = s.indexOf(" \u2022 ");
        if (p > 0) s = s.substring(0, p);
        return s.trim();
    }

    /** Titel für die Suche: ohne "- Remastered 2011", "(feat. ...)" und Ähnliches. */
    public static String suchtitel(String s) {
        s = rein(s);
        String k = klein(s);
        int p = k.indexOf(" - ");
        while (p > 0) {
            String rest = k.substring(p + 3);
            if (rest.indexOf("remaster") >= 0 || rest.indexOf("version") >= 0 || rest.indexOf("edit") >= 0
                    || rest.indexOf("mono") >= 0 || rest.indexOf("stereo") >= 0 || rest.indexOf("mix") >= 0
                    || rest.indexOf("live") >= 0 || rest.indexOf("feat") >= 0 || rest.startsWith("from ")) {
                s = s.substring(0, p);
                k = k.substring(0, p);
                break;
            }
            p = k.indexOf(" - ", p + 3);
        }
        String[] auf = { " (feat", " [feat", " (with ", " (ft", " (remaster", " [remaster" };
        for (int i = 0; i < auf.length; i++) {
            int q = k.indexOf(auf[i]);
            if (q > 0) { s = s.substring(0, q); k = k.substring(0, q); }
        }
        return s.trim();
    }

    /** Erster Interpret einer Liste "A, B, C". Für die zweite Suche, falls die volle Angabe nichts findet. */
    public static String ersterInterpret(String s) {
        s = rein(s);
        int p = s.indexOf(", ");
        return p > 0 ? s.substring(0, p) : s;
    }

    /** Dateiname ohne Ordner. Nur a-z, 0-9, "_" und "-", höchstens 100 Zeichen vor ".lrc". */
    public static String datei(String interpret, String titel) {
        String s = einfach(rein(interpret)) + "-" + einfach(rein(titel));
        if (s.length() > 100) s = s.substring(0, 91) + "_" + Integer.toHexString(s.hashCode());
        return s + ".lrc";
    }

    private static String einfach(String s) {
        s = klein(s);
        StringBuffer b = new StringBuffer();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) b.append(c);
            else if (c < 0x80) { if (b.length() > 0 && b.charAt(b.length() - 1) != '_') b.append('_'); }
            else if (c == '\u00E4') b.append("ae");
            else if (c == '\u00F6') b.append("oe");
            else if (c == '\u00FC') b.append("ue");
            else if (c == '\u00DF') b.append("ss");
            else { b.append('x'); b.append(Integer.toHexString(c)); }
        }
        while (b.length() > 0 && b.charAt(b.length() - 1) == '_') b.setLength(b.length() - 1);
        return b.length() == 0 ? "leer" : b.toString();
    }
}
