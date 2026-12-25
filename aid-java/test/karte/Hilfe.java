import java.io.*;
import java.lang.reflect.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;

/** Hilfen für stufe3_pruefen.ps1: "skript" holt den echten Skripttext aus dem Jar, "bilder" schreibt Video und Sollbilder. */
public class Hilfe {
    static Object neu(Class<?> c, Object... a) throws Exception { Constructor<?> k = c.getDeclaredConstructors()[0]; k.setAccessible(true); return k.newInstance(a); }
    static Object ruf(Object o, String n, Object... a) throws Exception {
        for (Method m : o.getClass().getDeclaredMethods()) if (m.getName().equals(n) && m.getParameterCount() == a.length) { m.setAccessible(true); return m.invoke(o, a); }
        throw new NoSuchMethodException(n);
    }
    /** Probefilm mit erfundenen Zeilen fürs Auto: 30 Bilder je Sekunde, jede Zeile drei Sekunden, dazwischen eine schnelle Folge. */
    static void film(ClassLoader l, Path ziel) throws Exception {
        Object b = neu(l.loadClass("golfaid.karte.Bild"), neu(l.loadClass("golfaid.karte.Schrift"))), v = neu(l.loadClass("golfaid.karte.Video"));
        String[][] lied = { { "Probelied", "Testband" }, { "Ein langer Titel, der auf zwei Zeilen steht", "Zweite Testband" } };
        String[][] zeilen = {
            { "", "Das ist die erste Zeile", "Hier läuft der Text im Tacho mit", "Diese Zeile ist länger und braucht deshalb etwas mehr Platz", "Güneş doğar, ışık çoğalır", "Şimdi yavaş yavaş gidiyoruz",
              "eins", "zwei", "drei", "vier", "fünf", "sechs", "sieben", "acht", "Und wieder ganz in Ruhe" },
            { "", "Neues Lied, neuer Titel", "Der Titel bleibt immer oben stehen", "Äpfel, Öl, Übermut und Straße", "Eine wirklich sehr lange Zeile, damit wir sehen, ob auch die kleinere Schrift noch gut lesbar ist", "Kurz", "Die Karte kommt gleich zurück", "Ende der Probe" } };
        byte[] fl = new byte[416 * 336];
        ruf(v, "beginne"); ruf(v, "wieVorher");
        int bilder = 2;
        for (int i = 0; i < 2; i++) for (String z : zeilen[i]) {
            ruf(b, "male", fl, lied[i][0], lied[i][1], z);
            ruf(v, "zeige", fl); bilder++;
            boolean schnell = Arrays.asList("eins", "zwei", "drei", "vier", "fünf", "sechs", "sieben", "acht").contains(z);
            for (int n = 1; n < (schnell ? 10 : 108); n++) { ruf(v, "wieVorher"); bilder++; }
        }
        int len = (Integer) ruf(v, "laenge");
        Files.write(ziel, Arrays.copyOf((byte[]) ruf(v, "puffer"), len));
        System.out.println("Film: " + bilder + " Bilder, " + bilder / 30 + " s, " + len + " Byte");
    }
    public static void main(String[] a) throws Exception {
        ClassLoader l = new URLClassLoader(new URL[] { Paths.get(a[1]).toUri().toURL() }, null);
        if (a[0].equals("skript")) {
            Method f = l.loadClass("golfaid.karte.Skript").getDeclaredMethod("text"); f.setAccessible(true);
            Files.write(Paths.get(a[2]), ((String) f.invoke(null)).getBytes("UTF-8"));
            return;
        }
        if (a[0].equals("film")) { film(l, Paths.get(a[2])); return; }
        Path ziel = Paths.get(a[2]);
        long t0 = System.nanoTime();
        Object s = neu(l.loadClass("golfaid.karte.Schrift"));
        long t1 = System.nanoTime();
        Object b = neu(l.loadClass("golfaid.karte.Bild"), s), v = neu(l.loadClass("golfaid.karte.Video"));
        System.out.println("Schrift auspacken: " + (t1 - t0) / 1000000 + " ms");
        String[][] faelle = {
            { "Gece Yarısı", "Şebnem Örnek", "Wir laufen durch die Nacht" },
            { "Gece Yarısı", "Şebnem Örnek", "Ğğ Şş İı Öö Üü Çç ß Ää éàñ" },
            { "Gece Yarısı", "Şebnem Örnek", "" },
            { "Ein ziemlich langer Titel, der sicher nicht mehr auf nur zwei Zeilen passt", "Ein Interpret mit einem ebenfalls sehr langen Namen feat. noch jemand", "Ein sehr langer Satz, der bis zur letzten Ecke gehen muss, weil er kein Ende hat" },
            { "Titel", "", "Donaudampfschifffahrtsgesellschaftskapitänsmütze" },
            { "Привет", "Группа", "Мы идём сквозь ночь 你好 \uD83C\uDFB5 ok" },
            { "Lied", "Band", "Kurz" } };
        ByteArrayOutputStream strom = new ByteArrayOutputStream(), soll = new ByteArrayOutputStream();
        int bx = 192, by = 48, bw = 416, bh = 336, links = 800, rechts = 0, oben = 480, unten = 0;
        byte[] fl = new byte[bw * bh];
        ruf(v, "beginne"); ruf(v, "wieVorher");
        for (int runde = 0; runde < 50; runde++) for (int i = 0; i < faelle.length; i++) {      // 350 Bilder: Bildnummer läuft über
            long x0 = System.nanoTime();
            ruf(b, "male", fl, faelle[i][0], faelle[i][1], faelle[i][2]);
            long x1 = System.nanoTime();
            Object n = ruf(v, "zeige", fl); ruf(v, "wieVorher");
            long x2 = System.nanoTime();
            int len = (Integer) ruf(v, "laenge");
            if (runde == 0) System.out.println("Bild " + i + ": " + n + " Blöcke, " + len + " Byte, malen " + (x1 - x0) / 1000 + " µs, schreiben " + (x2 - x1) / 1000 + " µs");
            strom.write((byte[]) ruf(v, "puffer"), 0, len); ruf(v, "leeren");
            if (runde == 0) {
                byte[] y = new byte[800 * 480]; Arrays.fill(y, (byte) 16);
                for (int z = 0; z < bh; z++) System.arraycopy(fl, z * bw, y, (by + z) * 800 + bx, bw);
                soll.write(y);
                for (int p = 0; p < y.length; p++) if (y[p] != 16) { links = Math.min(links, p % 800); rechts = Math.max(rechts, p % 800); oben = Math.min(oben, p / 800); unten = Math.max(unten, p / 800); }
            }
        }
        Files.write(ziel.resolve("strom.h264"), strom.toByteArray());
        Files.write(ziel.resolve("soll.y"), soll.toByteArray());
        boolean ok = links >= 200 && rechts <= 590 && oben >= 62 && unten <= 375;
        System.out.println((ok ? "ok      " : "FEHLER  ") + "Text liegt in x " + links + ".." + rechts + ", y " + oben + ".." + unten + " (frei: 200..590, 62..375)");
        if (!ok) System.exit(1);
    }
}
