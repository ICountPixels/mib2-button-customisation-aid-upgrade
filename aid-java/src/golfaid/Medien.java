package golfaid;

import de.vw.mib.asl.internal.androidauto.target.AidZugang;
import de.vw.mib.bap.mqbab2.generated.audiosd.serializer.DedicatedAudioControl_StartResult;

/**
 * Hoch/runter am Lenkrad in der Medienansicht. Das AID schickt dafür den Befehl 24 (weiter = 1, zurück = 2).
 * Bei Android Auto (Tonquelle 6) antwortet VW mit "nicht unterstützt", der Befehl ist also frei.
 */
public final class Medien {
    private Medien() { }

    /** true = erledigt, VW soll nur noch "ok" melden. */
    public static boolean hochRunter(DedicatedAudioControl_StartResult s, int tonquelle) {
        Proto.fein("AID-Medienbefehl " + s.controlType + " Liste " + s.listType + " Zusatz " + s.additionalControlInformation
                + " Tonquelle " + tonquelle);
        if (Konfig.aus() || tonquelle != 6 || (s.controlType != 1 && s.controlType != 2)) return false;
        String was = Konfig.text("hochrunter", "aus").toLowerCase();
        try {
            if (was.equals("lyrics")) { Lyrics.umschalten(); return true; }
            if (was.equals("titel")) return AidZugang.taste(Start.dienste, s.controlType == 1 ? 87 : 88);
        } catch (Throwable t) {
            Proto.sag("hoch/runter fehlgeschlagen: " + t);
        }
        return false;
    }
}
