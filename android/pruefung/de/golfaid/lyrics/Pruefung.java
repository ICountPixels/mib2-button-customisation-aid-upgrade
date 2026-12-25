package de.golfaid.lyrics;

import golfaid.lrc.Lrc;
import golfaid.lrc.Zeilen;
import java.util.List;
import java.util.Random;

/** Prüft Zweizeilig am PC. Eigene Beispieltexte, keine Liedtexte. */
public final class Pruefung {
    static int fehler;
    static void ist(boolean b, String was) { if (!b) { fehler++; System.out.println("FEHLER " + was); } }
    public static void main(String[] a) throws Exception {
        System.out.println("Breite Fototitel (20 Zeichen): " + Zweizeilig.breite("Break My Heart Again"));
        for (String s : new String[] { "", "Kurz", "Heute fahre ich mit dem Auto durch die Stadt", "Das hier ist eine wirklich sehr lange Zeile, die ganz bestimmt nicht auf zwei Felder im Tacho passt und weitergeht",
                "Donaudampfschifffahrtsgesellschaftskapitaensmuetze", "MMMMMMMMMMMMMMMMMMMMMMMMMMMMMMMMMMMMMM" })
            for (boolean z : new boolean[] { true, false }) System.out.println((z ? "zwei " : "eins ") + Zweizeilig.ansichten(s, 28, z, 68).toString().replace("\n", " // "));
        Random r = new Random(7);
        String zeichen = "abcdefgilmtw MWI '.,\u00fc\u00df\u4f60\u00e9  ";
        for (int n = 0; n < 200000; n++) {
            StringBuilder b = new StringBuilder();
            int len = r.nextInt(160);
            for (int i = 0; i < len; i++) { if (r.nextInt(40) == 0) b.append("\ud83d\ude00"); else b.append(zeichen.charAt(r.nextInt(zeichen.length()))); }
            String t = b.toString();
            boolean zwei = r.nextBoolean();
            int max = 16 + r.nextInt(55);
            List<String> l = Zweizeilig.ansichten(t, max, zwei, 68);
            StringBuilder alles = new StringBuilder();
            for (String s : l) {
                String o = Zweizeilig.oben(s), u = Zweizeilig.unten(s).replace(Zweizeilig.LEER, "");
                ist(zwei || s.indexOf('\n') < 0, "zweite Zeile trotz aus");
                ist(Zweizeilig.breite(o) <= max * 10 && Zeilen.bytes(o) <= 68, "oben zu breit " + max);
                ist(Zweizeilig.breite(u) <= max * 10 && Zeilen.bytes(u) <= 68, "unten zu breit " + max);
                for (String x : new String[] { o, u }) ist(x.isEmpty() || !Character.isLowSurrogate(x.charAt(0)) && !Character.isHighSurrogate(x.charAt(x.length() - 1)), "Emoji zerteilt");
                ist(l.size() == 1 || !o.isEmpty(), "leere Ansicht");
                alles.append(s);
            }
            ist(alles.toString().replaceAll("\\s", "").equals(t.replaceAll("\\s", "")), "Text verloren");
        }
        Lrc roh = Lrc.lies("[00:01.00]Kurz\n[00:03.00]Das hier ist eine wirklich sehr lange Zeile, die ganz bestimmt nicht auf zwei Felder im Tacho passt\n[00:09.00]\n[00:12.00]Ende");
        Lrc u = Zweizeilig.umbrechen(roh, 28, true, 68, 8000L);
        for (int i = 0; i < u.zeiten.length; i++) { System.out.println(u.zeiten[i] + " " + u.texte[i].replace("\n", " // ")); ist(i == 0 || u.zeiten[i] >= u.zeiten[i - 1], "Zeiten"); }
        ist(Zweizeilig.umbrechen(null, 28, true, 68, 8000L) == null, "null");
        ist(Zweizeilig.unten("nur oben").equals(Zweizeilig.LEER) && Zweizeilig.unten("a\nb").equals("b") && Zweizeilig.unten("").equals(Zweizeilig.LEER), "Albumfeld");
        System.out.println(fehler == 0 ? "ALLES BESTANDEN" : fehler + " FEHLER");
        System.exit(fehler == 0 ? 0 : 1);
    }
}
