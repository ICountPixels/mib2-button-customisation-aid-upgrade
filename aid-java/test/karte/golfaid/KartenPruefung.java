package golfaid;

import de.vw.mib.asl.internal.androidauto.target.AidZugang;
import golfaid.karte.Zeile;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.dsi.ifc.androidauto2.*;

/** Fährt die echten Klassen aus dem Jar der Stufe 3 gegen ein nachgemachtes Auto (stufe3_pruefen.ps1). Ein Aufruf = ein Fall. */
public class KartenPruefung {
    static int gut, schlecht;
    static Path box;

    static void pruefe(String was, boolean ok) {
        if (ok) gut++; else schlecht++;
        System.out.println((ok ? "  ok      " : "  FEHLER  ") + was);
    }
    static String lies(String n) { try { return new String(Files.readAllBytes(box.resolve(n)), "UTF-8").trim(); } catch (IOException e) { return ""; } }
    static boolean da(String n) { return Files.exists(box.resolve(n)); }
    static boolean warte(int sek, java.util.function.BooleanSupplier b) throws Exception {
        for (int i = 0; i < sek * 10; i++) { if (b.getAsBoolean()) return true; Thread.sleep(100); }
        return b.getAsBoolean();
    }
    static boolean log(String s) { return lies("log").contains(s); }
    static int anzahl(String s) { return lies("log").split(java.util.regex.Pattern.quote(s), -1).length - 1; }
    static void lied(String t, String i, String a) { KartenLyrics.lied(new TrackData(t, 200, a, i, "", ""), 1); }
    static boolean karte() { return lies("anzeige").equals("3k") && !da("tmp/clustermap.yield"); }
    static boolean aufgeraeumt() { String[] l = box.resolve("tmp").toFile().list((d, n) -> n.endsWith(".stopp") || n.endsWith(".yield")); return l != null && l.length == 0; }

    static void start() throws Exception {
        lied("Vorher", "Wer", "A");
        lied("Gece Yarısı", "Şebnem Örnek", "Album");
        Thread.sleep(400);
        lied("Gece Yarısı", "İlk satır çok güzel ığüşöç", "und die zweite Hälfte");
        KartenLyrics.umschalten();
    }
    static boolean bild() throws Exception { return warte(40, () -> log("Bild laeuft")); }
    static void zurueck() throws Exception {
        pruefe("Karte ist wieder da, Ausleihe und Stoppdatei weg", warte(40, () -> karte() && aufgeraeumt()));
    }

    static void zeilen() {
        Zeile z = new Zeile();
        z.melde("T1", "I1", "A1", 0);
        pruefe("erstes Lied: kein Text", z.text() == null && z.interpret().equals("I1"));
        z.melde("T1", "oben", "unten", 1000);
        pruefe("erstes Lied weicht ab: Text, Interpret unbekannt", "oben unten".equals(z.text()) && z.interpret().equals(""));
        z.melde("T2 lang", "I2", "A2", 5000);
        z.melde("T2 lang", "I2 feat. X", "A2b", 5100);
        pruefe("zweite Fassung nach 100 ms: Interpret, kein Text", z.text() == null && z.interpret().equals("I2 feat. X"));
        z.melde("T2 lang", "\u266A", "\u00A0", 5400);
        pruefe("Notenzeichen = Pause", "".equals(z.text()) && z.interpret().equals("I2 feat. X"));
        z.melde("T2 lang", "nur oben", "\u00A0", 6000);
        pruefe("leere zweite Hälfte", "nur oben".equals(z.text()));
        z.melde("T2 lang", "einzeilig", "A2b", 7000);
        pruefe("einzeilig: Album zählt nicht als Text", "einzeilig".equals(z.text()));
        z.melde("T2 lang", "I2 feat. X", "A2b", 8000);
        pruefe("Lyrics am Handy aus: kein Text", z.text() == null);
        z.melde("T2 lang", "I2 feat. X", "\u266A Weg Album", 9000);
        pruefe("Weg Album mit Marke", "Weg Album".equals(z.text()));
        pruefe("gleiche Meldung: keine Änderung", !z.melde("T2 lang", "I2 feat. X", "\u266A Weg Album", 9100));
        z.melde(null, null, null, 9999);
        pruefe("leere Felder", z.text() == null && z.titel().equals(""));
        z = new Zeile();
        z.melde("T", "Zeile 1", "u1", 0); z.melde("T", "Zeile 2", "u2", 5000); z.melde("T", "Zeile 1", "u1", 9000);
        pruefe("eingeschaltet mitten im Lied, erste Zeile wiederholt sich", "Zeile 1 u1".equals(z.text()));
    }

    public static void main(String[] a) throws Exception {
        String fall = a[0];
        box = Paths.get(a[1]);
        System.setOut(new PrintStream(new FileOutputStream(FileDescriptor.out), true, "UTF-8"));
        AidZugang.da = true;
        switch (fall) {
            case "zeilen": zeilen(); break;
            case "einklinken": {        // die echte, umgebaute Klasse aus dem Jar
                java.lang.reflect.Field uf = sun.misc.Unsafe.class.getDeclaredField("theUnsafe"); uf.setAccessible(true);
                de.vw.mib.asl.internal.androidauto.target.AndroidAutoTarget z = (de.vw.mib.asl.internal.androidauto.target.AndroidAutoTarget)
                        ((sun.misc.Unsafe) uf.get(null)).allocateInstance(de.vw.mib.asl.internal.androidauto.target.AndroidAutoTarget.class);
                pruefe("vorher nicht bereit", !KartenLyrics.bereit());
                try { z.dsiAndroidAuto2UpdateNowPlayingData(new TrackData("T", 1, "A", "I", "", ""), 1); } catch (Throwable x) { /* der Rest braucht das volle System */ }
                pruefe("Musikdaten aus AndroidAutoTarget kommen an", KartenLyrics.bereit());
                java.lang.reflect.Field sp = KartenLyrics.class.getDeclaredField("spielt"); sp.setAccessible(true);
                try { z.dsiAndroidAuto2UpdatePlaybackState(new PlaybackInfo(2, 0, 0, "x"), 1); } catch (Throwable x) { /* ebenso */ }
                pruefe("Pause aus AndroidAutoTarget kommt an", !sp.getBoolean(null));
                Aktionen.los("lang", "lyrics");
                pruefe("Aktion lyrics schaltet die Kartenlyrics", log("Kartenlyrics an"));
                break;
            }
            case "normal": {
                pruefe("vor dem ersten Musikdatum nicht bereit (Taste bleibt beim Alten)", !KartenLyrics.bereit());
                start();
                pruefe("Bild läuft, eigenes Bild im Tacho", bild() && warte(5, () -> lies("anzeige").equals("3b")));
                String[] text = { "Wir laufen durch die Nacht", "Ğğ Şş İı Öö Üü Çç ß Ää éàñ", "Ein sehr langer Satz, der bis zur letzten Ecke gehen muss,", "Привет мир", "", "Schluss" };
                for (String s : text) { long t0 = System.nanoTime(); lied("Gece Yarısı", s.isEmpty() ? "\u266A" : s, "\u00A0"); if ((System.nanoTime() - t0) / 1000000 > 50) pruefe("Aufruf kehrt sofort zurück", false); Thread.sleep(700); }
                lied("Ein ziemlich langer Titel, der auf zwei Zeilen steht", "Neuer Interpret", "B"); Thread.sleep(700);
                lied("Ein ziemlich langer Titel, der auf zwei Zeilen steht", "Neue Zeile im neuen Lied und noch ein", "wenig mehr Text zum Umbrechen hier"); Thread.sleep(2500);
                pruefe("jede Änderung gesendet (" + anzahl("Kartenlyrics: Bild ") + ")", anzahl("Kartenlyrics: Bild ") >= 9);
                pruefe("ohne Pause gestartet", !log("warte zur Sicherheit"));
                KartenLyrics.umschalten();
                zurueck();
                Thread.sleep(500);
                pruefe("Ablauf beendet, nichts läuft weiter", Thread.getAllStackTraces().keySet().stream().noneMatch(t -> t.getName().startsWith("golfaid-karte") && !t.getName().endsWith("wache")));
                Files.copy(box.resolve("strom.h264"), Paths.get(a[2]), StandardCopyOption.REPLACE_EXISTING);
                break;
            }
            case "pause":
                start(); pruefe("Bild läuft", bild());
                KartenLyrics.zustand(new PlaybackInfo(2, 0, 0, "x"), 1);
                Thread.sleep(1500); pruefe("kurze Pause: Bild bleibt", lies("anzeige").equals("3b"));
                zurueck();
                KartenLyrics.zustand(new PlaybackInfo(1, 0, 0, "x"), 1);
                pruefe("weiter: Bild kommt von selbst wieder", warte(40, () -> anzahl("Bild laeuft") == 2));
                lied("Ohne Text", "Jemand", "C");
                pruefe("Lied ohne Text: Karte kommt zurück", warte(40, () -> karte())); Thread.sleep(2500);
                pruefe("... und bleibt", karte());
                break;
            case "ohnetext":
                lied("Vorher", "Wer", "A"); lied("Lied", "Jemand", "C"); KartenLyrics.umschalten(); Thread.sleep(6000);
                pruefe("ohne Text wird nichts ausgeliehen", karte() && !log("leihe")); break;
            case "getrennt":
                start(); pruefe("Bild läuft", bild()); AidZugang.da = false; zurueck(); break;
            case "schnell":
                start(); warte(20, () -> log("leihe")); KartenLyrics.umschalten(); Thread.sleep(300); KartenLyrics.umschalten(); Thread.sleep(300); KartenLyrics.umschalten();
                zurueck(); KartenLyrics.umschalten(); pruefe("danach geht es normal", bild()); KartenLyrics.umschalten(); zurueck(); break;
            case "absturz": case "ignoriert": case "keinekarte": {
                start();
                pruefe("nach drei Fehlern aus", warte(110, () -> log("3 Fehler, ausgeschaltet")));
                if (fall.equals("keinekarte")) pruefe("nichts ausgeliehen, nichts gestartet", aufgeraeumt() && !log("leihe")); else zurueck();
                int n = lies("log").length(); Thread.sleep(4000); pruefe("danach Ruhe", lies("log").length() == n); break;
            }
            case "haenger":
                start(); pruefe("Bild läuft", bild()); KartenLyrics.umschalten(); zurueck(); pruefe("Player musste erzwungen beendet werden", log("erzwinge Ende")); break;
            case "klemmt": {
                start(); pruefe("Bild läuft", bild());
                boolean w = false;
                for (int i = 0; i < 400 && !w; i++) { lied("Gece Yarısı", "Zeile " + i + " MMMM WWWW", "XXXX " + i * 7 + " mit viel Text"); Thread.sleep(50); w = log("nimmt nichts mehr ab"); }
                w = w || warte(10, () -> log("nimmt nichts mehr ab"));     // Windows puffert mehrere MB
                pruefe("Player nimmt nichts mehr ab: wird erkannt", w);
                KartenLyrics.umschalten(); zurueck(); break;
            }
            case "skripttot": {
                start(); pruefe("Bild läuft", bild());
                new ProcessBuilder(a[3], "-c", "kill -9 `cat " + a[4] + "/skriptpid`").inheritIO().start().waitFor();
                pruefe("Skript abgeschossen: wird erkannt", warte(10, () -> log("ohne Aufraeumen"))); KartenLyrics.umschalten(); zurueck(); break;
            }
            case "zaeh":        // gal braucht lange und stellt danach noch einmal die VW-Karte ein
                start(); pruefe("Bild läuft", bild()); Thread.sleep(3000);
                pruefe("Karte ging langsam: Pause eingelegt, eigenes Bild bleibt oben", log("warte zur Sicherheit") && lies("anzeige").equals("3b"));
                KartenLyrics.umschalten(); zurueck(); break;
            case "hmitot":
                start(); pruefe("Bild läuft", bild()); System.out.println("ERGEBNIS " + fall + ": Oberfläche wird jetzt abgeschossen"); System.out.flush(); Runtime.getRuntime().halt(0); break;
            default: throw new IllegalArgumentException(fall);
        }
        System.out.println("ERGEBNIS " + fall + ": " + gut + " bestanden, " + schlecht + " Fehler");
        Runtime.getRuntime().halt(schlecht == 0 ? 0 : 1);
    }
}
