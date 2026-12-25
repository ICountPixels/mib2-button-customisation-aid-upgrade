package de.golfaid.lyrics;

import golfaid.lrc.Lrc;
import golfaid.lrc.Zeilen;
import java.util.ArrayList;
import java.util.List;

/**
 * Lange Textzeilen auf zwei Felder im Tacho verteilen: Interpretenfeld und Album-Feld. Der Titel bleibt frei.
 * Beide Teile stehen in einer Zeichenkette, getrennt durch TRENNER.
 * Nur für die Handy-App. Das Jar im Auto teilt weiter mit Zeilen.umbrechen nacheinander auf.
 */
final class Zweizeilig {
    static final char TRENNER = '\n';
    /** Unsichtbar, aber nicht leer: Sonst könnte die zweite Zeile von vorher stehen bleiben. */
    static final String LEER = "\u00A0";
    private Zweizeilig() { }

    /** Breite in Zehntelzeichen. Die Schrift im Tacho ist nicht gleich breit: "ill" braucht viel weniger Platz als "Mom". */
    static int breite(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ("ijlI.,:;'!|\u2019".indexOf(c) >= 0) n += 5;
            else if (" frt()-\"".indexOf(c) >= 0) n += 7;
            else if ("mwMW\u2026".indexOf(c) >= 0) n += 16;
            else if (Character.isUpperCase(c)) n += 13;
            else if (c >= 0x2E80 && !Character.isLowSurrogate(c)) n += 20;      // chinesische, japanische, koreanische Zeichen, Emojis
            else if (!Character.isLowSurrogate(c)) n += 11;
        }
        return n;
    }

    private static boolean passt(String s, int max, int maxBytes) { return breite(s) <= max * 10 && Zeilen.bytes(s) <= maxBytes; }

    /** Länge des ersten Stücks von s, das hineinpasst: an Leerzeichen getrennt, überlange Wörter hart. */
    private static int stueck(String s, int max, int maxBytes) {
        if (passt(s, max, maxBytes)) return s.length();
        int schnitt = 0, leer = 0;
        for (int i = 1; i < s.length() && passt(s.substring(0, i), max, maxBytes); i++) { schnitt = i; if (s.charAt(i) == ' ') leer = i; }
        if (leer > 0) return leer;
        if (schnitt > 1 && Character.isLowSurrogate(s.charAt(schnitt))) schnitt--;
        return Math.max(1, schnitt);
    }

    /** Abwechselnd oben und unten füllen, je Eintrag eine Ansicht. Nie leer. */
    static List<String> ansichten(String text, int maxOben, boolean zwei, int maxBytes) {
        List<String> r = new ArrayList<>();
        String rest = text.trim();
        do {
            int n = stueck(rest, maxOben, maxBytes);
            String a = rest.substring(0, n).trim();
            rest = rest.substring(n).trim();
            if (zwei && !rest.isEmpty()) {
                n = stueck(rest, maxOben, maxBytes);
                a += TRENNER + rest.substring(0, n).trim();
                rest = rest.substring(n).trim();
            }
            r.add(a);
        } while (!rest.isEmpty());
        return r;
    }

    /** Wie Zeilen.umbrechen, aber je Ansicht: Die Zeit einer Zeile wird nach Textlänge verteilt. */
    static Lrc umbrechen(Lrc l, int maxOben, boolean zwei, int maxBytes, long hoechstens) {
        if (l == null) return null;
        List<Long> z = new ArrayList<>();
        List<String> t = new ArrayList<>();
        for (int i = 0; i < l.zeiten.length; i++) {
            List<String> teile = ansichten(l.texte[i], maxOben, zwei, maxBytes);
            long start = l.zeiten[i];
            long dauer = Math.min(hoechstens, i + 1 < l.zeiten.length ? l.zeiten[i + 1] - start : hoechstens);
            int ganz = 0, bis = 0;
            for (String s : teile) ganz += s.length() + 1;
            for (String s : teile) {
                z.add(start + dauer * bis / ganz);
                t.add(s);
                bis += s.length() + 1;
            }
        }
        long[] zeiten = new long[z.size()];
        for (int i = 0; i < zeiten.length; i++) zeiten[i] = z.get(i);
        Lrc r = new Lrc(zeiten, t.toArray(new String[0]));
        r.laenge = l.laenge;
        return r;
    }

    static String oben(String zeile) { int i = zeile.indexOf(TRENNER); return i < 0 ? zeile : zeile.substring(0, i); }
    static String unten(String zeile) { int i = zeile.indexOf(TRENNER); return i < 0 ? LEER : zeile.substring(i + 1); }
}
