package golfaid.karte;

import golfaid.Proto;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;

/** Eine Ausleihe des Kartenfensters: vom Start des Skripts bis zur Rückgabe. Alles außer brichAb() ruft nur ein Ablauf. */
public final class Sendung {
    private static final String WURZEL = System.getProperty("golfaid.wurzel", "");
    private static final String SHELL = System.getProperty("golfaid.shell", "/bin/sh");
    /** So viele kleine Bilder nach jeder Zeile, damit der Player sie sofort zeigt und nicht erst beim nächsten Bild. */
    private static final int NACHSCHUB = 6;

    private final Video video = new Video();
    private final Bild bild;
    private final byte[] flaeche = new byte[Bild.BREITE * Bild.HOEHE];
    private final ServerSocket tuer;
    private final Process skript;
    private volatile Socket leitung;
    private OutputStream strom;
    private volatile boolean ausgeliehen;
    private volatile boolean aufgeraeumt;
    private volatile boolean gestoppt;
    private volatile boolean skriptWeg;
    /** Beginn eines Schreibvorgangs, 0 = keiner. */
    private volatile long schreibtSeit;
    private boolean schluss;

    public Sendung() throws Exception {
        bild = new Bild(new Schrift());
        tuer = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"));
        try {
            tuer.setSoTimeout(300);
            skript = Runtime.getRuntime().exec(new String[] { SHELL, "-c", Skript.text(), "golfaid-karte", String.valueOf(tuer.getLocalPort()), WURZEL });
        } catch (Exception e) {
            tuer.close();
            throw e;
        }
        Thread t = new Thread("golfaid-karte-skript") {
            public void run() { lausche(); }
        };
        t.setDaemon(true);
        t.start();
        try { skript.getOutputStream().close(); } catch (IOException e) { /* braucht es nicht */ }
    }

    private void lausche() {
        try {
            InputStream in = skript.getInputStream();
            StringBuffer b = new StringBuffer();
            int c;
            while ((c = in.read()) >= 0) {
                if (c != '\n') { if (b.length() < 200) b.append((char) c); continue; }
                String z = b.toString().trim();
                b.setLength(0);
                if (z.startsWith(Skript.AUSGELIEHEN)) ausgeliehen = true;
                if (z.equals(Skript.FERTIG)) aufgeraeumt = true;
                Proto.sag("Kartenlyrics: " + z);
            }
        } catch (Throwable t) {
            Proto.sag("Kartenlyrics: Skriptausgabe " + t);
        }
        // Der Player erbt die Ausgabe nicht, das Ende der Ausgabe ist also das Ende des Skripts.
        skriptWeg = true;
    }

    /** Wartet kurz auf den Player. true, sobald er da ist und das erste Bild hat. */
    public boolean verbinde(String titel, String interpret, String zeile) throws IOException {
        if (strom != null) return true;
        if (gestoppt || skriptWeg) return false;
        Socket s;
        try {
            s = tuer.accept();
        } catch (InterruptedIOException e) {
            return false;
        }
        leitung = s;
        s.setTcpNoDelay(true);
        strom = s.getOutputStream();
        video.leeren();
        video.beginne();
        video.wieVorher();
        zeige(titel, interpret, zeile);
        return true;
    }

    /** Zeichnet und sendet. */
    public void zeige(String titel, String interpret, String zeile) throws IOException {
        long t0 = System.currentTimeMillis();
        bild.male(flaeche, titel, interpret, zeile);
        int bloecke = video.zeige(flaeche);
        for (int i = 0; i < NACHSCHUB; i++) video.wieVorher();
        long t1 = System.currentTimeMillis();
        int n = video.laenge();
        sende();
        Proto.fein("Kartenlyrics: Bild " + bloecke + " Bloecke, " + n + " Byte, gezeichnet " + (t1 - t0) + " ms, gesendet " + (System.currentTimeMillis() - t1) + " ms");
    }

    /** Kleines Bild ohne Änderung. Merkt nebenbei, wenn der Player weg ist. */
    public void lebenszeichen() throws IOException {
        video.wieVorher();
        sende();
    }

    private void sende() throws IOException {
        schreibtSeit = System.currentTimeMillis();
        try {
            strom.write(video.puffer(), 0, video.laenge());
            strom.flush();
        } finally {
            video.leeren();
            schreibtSeit = 0L;
        }
    }

    /** Aus jedem Ablauf: true, wenn der Player seit mehreren Sekunden nichts mehr abnimmt. */
    public boolean klemmt(long jetzt) {
        long s = schreibtSeit;
        return s != 0L && jetzt - s > 5000L;
    }

    /** Beendet die Ausleihe, wartet aber nicht. Darf mehrfach und aus jedem Ablauf gerufen werden. Wirft nie. */
    public void brichAb() {
        if (gestoppt) return;
        gestoppt = true;
        try {
            new FileOutputStream(WURZEL + "/tmp/golfaid-karte." + tuer.getLocalPort() + ".stopp").close();
        } catch (Throwable t) {
            Proto.sag("Kartenlyrics: Stoppdatei " + t);
        }
        // Ohne Bildstrom endet der Player von selbst, auch wenn das Skript nicht mehr lebt.
        try { if (leitung != null) leitung.close(); } catch (Throwable t) { /* ist zu */ }
        try { tuer.close(); } catch (Throwable t) { /* ist zu */ }
    }

    public boolean skriptWeg() { return skriptWeg; }

    /** true, wenn das Fenster zurückgegeben ist. Erst danach darf es neu ausgeliehen werden. */
    public boolean fertig() {
        if (!skriptWeg) return false;
        if (!schluss) {
            schluss = true;
            brichAb();
            if (ausgeliehen && !aufgeraeumt) {
                // Das Skript wurde abgeschossen. Der Player hört mit dem Bildstrom auf, die Karte muss von hier zurück.
                Proto.sag("Kartenlyrics: Skript endete ohne Aufraeumen, gebe das Fenster frei");
                try { Thread.sleep(3000L); } catch (InterruptedException e) { /* dann gleich */ }
                new File(WURZEL + "/tmp/clustermap.yield").delete();
            }
            new File(WURZEL + "/tmp/golfaid-karte." + tuer.getLocalPort() + ".stopp").delete();
        }
        return true;
    }
}
