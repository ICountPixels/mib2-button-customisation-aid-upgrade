package golfaid.karte;

/**
 * Nur für die Prüfung unter Windows: Java kann dort keinen Befehl mit Anführungszeichen übergeben. Der echte Text aus
 * dem Jar liegt darum als Datei bereit (stufe3_pruefen.ps1), ausgeführt wird genau er.
 */
final class Skript {
    static final String FERTIG = "ENDE";
    static final String AUSGELIEHEN = "leihe";
    static String text() { return ". $BOX/skript.sh"; }
}
