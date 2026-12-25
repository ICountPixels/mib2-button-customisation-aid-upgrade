package golfaid.karte;

/**
 * Trennt Titel, Interpret und Textzeile. Die Handy-App (ab 0.4) schreibt die Zeile ohne Kennzeichen in die Felder
 * Interpret und Album. Darum gilt: Was direkt mit einem neuen Titel kommt, sind Interpret und Album. Weicht das
 * Interpretenfeld später davon ab, ist es Text.
 */
public final class Zeile {
    private static final String MARKE = "\u266A";
    /** Spotify meldet jedes Lied zweimal kurz nacheinander, die App sucht erst nach 350 ms einen Text. */
    private static final long NACHTRAG = 300L;

    private String titel;
    private String interpret = "", album = "";
    /** false beim allerersten Lied: Es kann schon mitten im Text sein, dann ist der Interpret unbekannt. */
    private boolean sicher;
    private long seit;
    private String text;

    public String titel() { return titel == null ? "" : titel; }
    public String interpret() { return interpret; }
    /** null = kein Text, "" = Pause. */
    public String text() { return text; }

    private static String rein(String s) { return s == null ? "" : s.replace('\u00A0', ' ').replace('\n', ' ').trim(); }

    private String stand() { return titel + '\n' + interpret + '\n' + text; }

    /** true, wenn sich an der Anzeige etwas ändert. */
    public boolean melde(String t, String i, String a, long jetzt) {
        t = rein(t);
        i = rein(i);
        a = rein(a);
        String vorher = stand();
        boolean marke = i.startsWith(MARKE) || a.startsWith(MARKE);
        if (!t.equals(titel)) {
            sicher = titel != null && !marke;
            titel = t;
            seit = jetzt;
            interpret = i.startsWith(MARKE) ? "" : i;
            album = marke ? "" : a;
            text = null;
        } else if (sicher && text == null && !marke && jetzt >= seit && jetzt - seit < NACHTRAG) {
            interpret = i;
            album = a;
        }
        if (a.startsWith(MARKE)) text = a.substring(1).trim();                 // Weg "Album" der App
        else if (i.equals(interpret)) text = null;
        else {
            if (!sicher) {
                interpret = "";
                if (!a.equals(album)) album = "";       // auch unten stand schon Text
            }
            text = i.startsWith(MARKE) ? "" : i;
            if (text.length() > 0 && a.length() > 0 && !a.equals(album)) text = text + ' ' + a;
        }
        return !vorher.equals(stand());
    }
}
