package golfaid;

import de.vw.mib.asl.internal.androidauto.target.AidZugang;

/** Was eine Taste tun kann. Neue Einträge hier ergänzen, die Zuordnung steht in golf-aid.conf. */
public final class Aktionen {
    private Aktionen() { }

    static boolean istAus(String aktion) {
        return aktion.equals("aus") || aktion.equals("nichts") || aktion.length() == 0;
    }

    /** Wirft nie. */
    public static void los(String anlass, String aktion) {
        try {
            aktion = aktion.trim();
            String klein = aktion.toLowerCase();
            Proto.sag("Sprachtaste " + anlass + " -> " + aktion);
            // Läuft gerade der Assistent, beendet jeder Druck zuerst die Sitzung.
            if (Konfig.ja("gemini_beenden", true) && AidZugang.assistentAktiv(Start.dienste)) {
                Proto.sag("Assistent aktiv, wird beendet: " + AidZugang.taste(Start.dienste, 84));
                return;
            }
            if (istAus(klein)) return;
            if (klein.equals("tacho")) Tacho.wechsle();
            else if (klein.equals("tacho_reiter")) Tacho.reiter();
            else if (klein.equals("tacho_fenster")) Fenster.wechsle();
            else if (klein.equals("karte")) Fenster.karte();
            // Stufe 3 zeigt Lyrics im Kartenfenster, Stufe 1 und 2 haben dafür keine Einklinkpunkte.
            else if (klein.equals("lyrics") && KartenLyrics.bereit()) KartenLyrics.umschalten();
            else if (klein.equals("lyrics")) Lyrics.umschalten();
            else if (klein.equals("gemini")) melde(AidZugang.assistent(Start.dienste));
            else if (klein.equals("playpause")) melde(AidZugang.taste(Start.dienste, 85));
            else if (klein.equals("weiter")) melde(AidZugang.taste(Start.dienste, 87));
            else if (klein.equals("zurueck")) melde(AidZugang.taste(Start.dienste, 88));
            else if (klein.startsWith("skript:")) Fenster.skript(aktion.substring(7).trim());
            else Proto.sag("Unbekannte Aktion: " + aktion);
        } catch (Throwable t) {
            Proto.sag("Aktion " + aktion + " fehlgeschlagen: " + t);
        }
    }

    private static void melde(boolean ok) {
        if (!ok) Proto.sag("Android Auto ist nicht verbunden oder nicht bereit, nichts gesendet");
    }
}
