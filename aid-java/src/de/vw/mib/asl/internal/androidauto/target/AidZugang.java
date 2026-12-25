package de.vw.mib.asl.internal.androidauto.target;

import de.vw.mib.asl.internal.system.SystemServices;
import golfaid.Start;
import java.lang.reflect.Field;
import org.osgi.framework.BundleContext;
import org.osgi.framework.ServiceReference;

/**
 * Weg zum laufenden Android Auto. Liegt in diesem Paket, weil SpeechHandler.target und
 * SpeechHandler.startupHandler nur hier sichtbar sind. VW meldet SpeechHandler genau für die Dauer der
 * Verbindung als Dienst an (ASLHandler: ESTABLISHED bis LOST), darum taugt er auch als Verbindungsprüfung.
 */
public final class AidZugang {
    private static Field eigenschaften;

    private AidZugang() { }

    private static SpeechHandler sprache(SystemServices dienste) throws Exception {
        if (dienste == null) return null;
        BundleContext bc = dienste.getBundleContext();
        if (bc == null) return null;
        ServiceReference[] r = bc.getServiceReferences("de.vw.mib.dialogactivation.SpeechDialogActivationApplicant", null);
        for (int i = 0; r != null && i < r.length; i++) {
            Object o = bc.getService(r[i]);
            boolean gesucht = o instanceof SpeechHandler;
            bc.ungetService(r[i]);
            if (gesucht) {
                SpeechHandler s = (SpeechHandler) o;
                if (s.startupHandler.isDeviceConnected() && s.startupHandler.isDSI2Registered()) return s;
            }
        }
        return null;
    }

    public static boolean verbunden(SystemServices dienste) {
        try {
            return sprache(dienste) != null;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Taste ans Handy: gedrückt und losgelassen. Vom Handy angemeldet sind u. a. 84, 85, 87, 88, 126, 127. */
    public static boolean taste(SystemServices dienste, int code) throws Exception {
        SpeechHandler s = sprache(dienste);
        if (s == null || s.target.getDSIAndroidAuto2() == null) return false;
        s.target.getDSIAndroidAuto2().postButtonEvent(code, 0);
        s.target.getDSIAndroidAuto2().postButtonEvent(code, 1);
        return true;
    }

    /** Assistent (Gemini) auf demselben Weg wie VW beim langen Druck. Startet nicht, solange VW-Sprache läuft. */
    public static boolean assistent(SystemServices dienste) throws Exception {
        SpeechHandler s = sprache(dienste);
        if (s == null) return false;
        s.checkAndStartGALSpeech();
        final AndroidAutoGlobalProperties p = eigenschaften(s);
        // Der Merker gehört zu VWs eigener Tastenlogik, die hier nicht mehr läuft. Gesetzt wird er erst, wenn die
        // eingereihte Antwort der Sprachverwaltung da ist, darum hinten in dieselbe Warteschlange.
        Start.imTastenablauf(new Runnable() {
            public void run() {
                if (p != null) p.setPTTPressedToStartGALSpeech(false);
            }
        });
        return true;
    }

    public static boolean assistentAktiv(SystemServices dienste) {
        try {
            SpeechHandler s = sprache(dienste);
            AndroidAutoGlobalProperties p = s == null ? null : eigenschaften(s);
            return p != null && p.isGALSpeechActive();
        } catch (Throwable t) {
            return false;
        }
    }

    private static AndroidAutoGlobalProperties eigenschaften(SpeechHandler s) throws Exception {
        if (eigenschaften == null) {
            Field f = Class.forName("de.vw.mib.asl.internal.androidauto.target.SpeechHandler").getDeclaredField("properties");
            f.setAccessible(true);
            eigenschaften = f;
        }
        return (AndroidAutoGlobalProperties) eigenschaften.get(s);
    }
}
