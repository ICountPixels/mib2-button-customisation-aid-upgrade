import static org.junit.Assert.*;
import golfaid.lrc.*;
import org.junit.Test;

/** Gemeinsamer Kern von Handy-App und Jar. Start: ./pruefen.sh */
public class KernTest {
    @Test public void einfacheDatei() {
        Lrc l = Lrc.lies("[ti:Lied]\r\n[ar:Wer]\r\n[00:12.50]Eins\r\n[00:15]Zwei\r\n[01:02.345]Drei\r\n");
        assertArrayEquals(new long[] { 12500, 15000, 62345 }, l.zeiten);
        assertEquals("Eins", l.texte[0]);
        assertEquals(-1, l.zeile(12499)); assertEquals(0, l.zeile(12500)); assertEquals(1, l.zeile(62344)); assertEquals(2, l.zeile(999999));
        assertEquals(12500, l.naechste(0)); assertEquals(62345, l.naechste(15000)); assertEquals(-1, l.naechste(62345));
    }
    @Test public void mehrereMarkenUndReihenfolge() {
        Lrc l = Lrc.lies("[00:20.00][00:10.00]Refrain\n[00:15.00]Strophe");
        assertArrayEquals(new long[] { 10000, 15000, 20000 }, l.zeiten);
        assertArrayEquals(new String[] { "Refrain", "Strophe", "Refrain" }, l.texte);
    }
    @Test public void versatzWortmarkenPausen() {
        Lrc l = Lrc.lies("\uFEFF[offset:+500]\n[00:01.00]<00:01.00> Hallo <00:01.50> du\n[00:03.00]\n[00:00.20]Früh");
        assertArrayEquals(new long[] { 0, 500, 2500 }, l.zeiten);
        assertArrayEquals(new String[] { "Früh", "Hallo du", "" }, l.texte);
    }
    @Test public void gleicheZeit() {
        Lrc l = Lrc.lies("[00:05.00]Original\n[00:05.00]Übersetzung\n[00:09.00]\n[00:09.00]Da\n[00:12.00]Ende");
        assertArrayEquals(new long[] { 5000, 9000, 12000 }, l.zeiten);
        assertArrayEquals(new String[] { "Original", "Da", "Ende" }, l.texte);
        l = Lrc.lies("[offset:1500]\n[00:00.20]A\n[00:01.20]B\n[00:06.00]C");
        assertEquals("B", l.texte[l.zeile(100)]); assertEquals(4500, l.naechste(100));
        l = Zeilen.umbrechen(l, 34, 72, 8000);
        assertEquals("B", l.texte[l.zeile(100)]);
    }
    @Test public void keinLrc() {
        assertNull(Lrc.lies(null)); assertNull(Lrc.lies("")); assertNull(Lrc.lies("nur Text\n[Refrain]\n[ti:x]")); assertNull(Lrc.lies("[00:]x\n[aa:bb]y\n["));
        assertEquals("[Refrain] la", Lrc.lies("[00:01.00][Refrain] la").texte[0]);
        assertEquals("a < b > c", Lrc.lies("[00:01.00]a < b > c").texte[0]);
    }
    @Test public void teilen() {
        for (String s : new String[] { "", "kurz", "Und ich fliege durch die Nacht, über alle Dächer dieser großen Stadt hinweg", "Donaudampfschifffahrtsgesellschaftskapitänsmützenabzeichen ja", "😀😀😀😀😀😀😀😀😀😀😀😀😀😀😀😀😀😀😀😀😀😀", "こんにちは世界こんにちは世界こんにちは世界こんにちは世界" })
            for (int z : new int[] { 4, 7, 20, 34, 70 }) {
                String[] t = Zeilen.teile(s, z, 72);
                StringBuilder b = new StringBuilder();
                for (String x : t) {
                    assertTrue(x, x.length() <= z && Zeilen.bytes(x) <= 72);
                    if (!x.isEmpty()) { assertFalse(Character.isLowSurrogate(x.charAt(0))); assertFalse(Character.isHighSurrogate(x.charAt(x.length() - 1))); }
                    b.append(x);
                }
                assertEquals(s.replace(" ", ""), b.toString().replace(" ", ""));
            }
        assertEquals("äöü€😀a".getBytes(java.nio.charset.StandardCharsets.UTF_8).length, Zeilen.bytes("äöü€😀a"));
    }
    @Test public void umbrechenVerteiltDieZeit() {
        Lrc l = Zeilen.umbrechen(Lrc.lies("[00:10.00]aaaa bbbb cccc\n[00:16.00]Ende"), 5, 72, 8000);
        assertArrayEquals(new String[] { "aaaa", "bbbb", "cccc", "Ende" }, l.texte);
        assertArrayEquals(new long[] { 10000, 12000, 14000, 16000 }, l.zeiten);
        assertNull(Zeilen.umbrechen(null, 30, 72, 8000));
    }
    @Test public void dateinamen() {
        assertEquals("die_probe-zaehlen.lrc", Namen.datei("Die Probe • Lossless", "Zählen"));
        assertEquals(Namen.datei("Beyoncé", "Halo"), Namen.datei("Beyoncé", "HALO"));
        assertNotEquals(Namen.datei("А", "x"), Namen.datei("Б", "x"));
        assertEquals("leer-leer.lrc", Namen.datei("...", null));
        String lang = Namen.datei("a", new String(new char[300]).replace('\0', 'b'));
        assertTrue(lang.length() <= 104 && lang.matches("[a-z0-9_-]+\\.lrc"));
        assertTrue(Namen.datei("AC/DC", "T.N.T. (Live) ?*:\"").matches("[a-z0-9_-]+\\.lrc"));
    }
    @Test public void tuerkisch() {
        java.util.Locale alt = java.util.Locale.getDefault();
        try {
            for (String s : new String[] { "de", "tr" }) {
                java.util.Locale.setDefault(new java.util.Locale(s));
                assertEquals("sezen_aksu-istanbul_istanbul_olali.lrc", Namen.datei("Sezen Aksu", "İstanbul İstanbul Olalı"));
                assertEquals("igor-i_will.lrc", Namen.datei("IGOR", "I Will"));
                assertEquals("İki İnsan", Namen.suchtitel("İki İnsan (feat. X)"));
            }
        } finally { java.util.Locale.setDefault(alt); }
    }
    @Test public void laenge() {
        Lrc l = Lrc.lies("[length:03:19]\n[00:01.00]x");
        assertEquals(199, l.laenge); assertFalse(l.andereFassung(200)); assertTrue(l.andereFassung(300)); assertFalse(l.andereFassung(0));
        assertEquals(199, Zeilen.umbrechen(l, 34, 72, 8000).laenge);
        assertFalse(Lrc.lies("[00:01.00]x").andereFassung(300));
    }
    @Test public void suchtitel() {
        assertEquals("Heroes", Namen.suchtitel("Heroes - 2017 Remaster"));
        assertEquals("Lied", Namen.suchtitel("Lied (feat. Wer) - Radio Edit"));
        assertEquals("99 Luftballons - Teil 2", Namen.suchtitel("99 Luftballons - Teil 2"));
        assertEquals("Eins", Namen.ersterInterpret("Eins, Zwei, Drei"));
    }
    @Test public void uhrImAuto() {        // Meldungen einmal je Sekunde, abgerundet
        Uhr u = new Uhr(1000, 300);
        assertFalse(u.bekannt());
        u.laeuft(true, 0);
        for (long t = 0; t <= 20000; t += 1000) { u.melde((t + 400) / 1000 * 1000, t); if (t > 0) assertTrue("bei " + t + ": " + u.stand(t), Math.abs(u.stand(t) - (t + 400)) <= 700); }
        assertTrue("Sprung vor", u.melde(60000, 20500)); assertEquals(60500, u.stand(21000));
        assertTrue("Sprung zurück", u.melde(5000, 21000)); assertEquals(5000, u.stand(21000));
        u.laeuft(false, 22000); assertEquals(6000, u.stand(99000));
        assertFalse(u.melde(6000, 99000)); u.laeuft(true, 100000); assertEquals(6500, u.stand(100500));
        u.neu(); assertFalse(u.bekannt());
    }
    @Test public void uhrAmHandy() {       // genaue Meldungen
        Uhr u = new Uhr(0, 120);
        u.laeuft(true, 1000); u.melde(500, 1000);
        assertEquals(1500, u.stand(2000));
        assertFalse(u.melde(1550, 2000)); assertEquals(1550, u.stand(2000));
        assertTrue(u.melde(9000, 2000));
    }
}
