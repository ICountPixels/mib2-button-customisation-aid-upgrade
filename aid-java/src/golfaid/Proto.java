package golfaid;

import java.io.File;
import java.io.FileOutputStream;

/** Protokoll nach /tmp (Arbeitsspeicher, nach einem Neustart leer). Wirft nie. */
public final class Proto {
    static String datei = System.getProperty("golfaid.log", "/tmp/golf-aid.log");
    private static final long GRENZE = 400000L;
    static boolean an = true;

    private Proto() { }

    /** Wichtiges, immer. */
    public static synchronized void sag(String text) {
        try {
            File f = new File(datei);
            FileOutputStream o = new FileOutputStream(datei, f.length() < GRENZE);
            try {
                o.write((System.currentTimeMillis() + " " + text + "\n").getBytes("UTF-8"));
            } finally {
                o.close();
            }
        } catch (Throwable t) {
            // ohne Protokoll weiter
        }
    }

    /** Einzelheiten, nur mit protokoll=1. */
    public static void fein(String text) {
        if (an) sag(text);
    }
}
