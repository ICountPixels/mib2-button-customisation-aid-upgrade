package golfaid;

import de.vw.mib.asl.internal.system.SystemServices;
import de.vw.mib.asl.internal.system.keypanel.lock.KeyLockService;

/**
 * Sitzt vor KeyLockServiceImpl.processKeyEvent. Hier kommen alle Tasten vorbei, bevor VW-Sprache,
 * Android Auto oder Bedienoberfläche etwas davon erfahren. Nur die Sprachtaste (50) wird abgefangen.
 *
 * Zustände von VW: 1 gedrückt, 0 kurz losgelassen, 3 lang, 4 sehr lang, 100 nach lang losgelassen.
 * Nach lang kommt normalerweise nur 100. Verlorene und doppelte Meldungen sind möglich.
 * Wer das Drücken bekommt (VW oder wir), bekommt auch alles Weitere bis zum nächsten Drücken.
 */
public final class Tastenfilter implements KeyLockService {
    public static final int SPRACHTASTE = 50;
    private static final int DOPPEL_MS = 350;

    private final KeyLockService original;
    private final SystemServices dienste;
    private boolean beiVW;
    private boolean gedrueckt;
    private long gedruecktUm;
    private boolean erledigt;
    /** Zähler statt Zeitgeber: Ein wartender kurzer Druck gilt nur, solange seine Nummer aktuell ist. */
    private int wartend;
    private boolean kurzWartet;

    public Tastenfilter(KeyLockService original, SystemServices dienste) {
        if (original == null) throw new IllegalArgumentException("original fehlt");
        this.original = original;
        this.dienste = dienste;
    }

    public void processKeyEvent(int tastenfeld, int taste, int zustand) {
        if (taste != SPRACHTASTE) {
            if (Konfig.tastenMitschreiben) Proto.fein("Taste Feld " + tastenfeld + " Nr " + taste + " Zustand " + zustand);
            original.processKeyEvent(tastenfeld, taste, zustand);
            return;
        }
        boolean anVW = false;
        try {
            anVW = !behandle(tastenfeld, zustand);
        } catch (Throwable t) {
            // Auch bei einem Fehler darf die Taste nie die VW-Spracheingabe starten: anVW bleibt false.
            Proto.sag("Fehler bei Sprachtaste, Zustand " + zustand + ": " + t);
        }
        if (anVW) original.processKeyEvent(tastenfeld, taste, zustand);
    }

    private boolean gesperrt(int feld) {
        return dienste != null && dienste.getKeyLockManager() != null && dienste.getKeyLockManager().isLocked(feld, SPRACHTASTE);
    }

    /** true = erledigt, false = an VW weitergeben. */
    private boolean behandle(int feld, int zustand) {
        Proto.fein("Sprachtaste Feld " + feld + " Zustand " + zustand);
        long jetzt = System.currentTimeMillis();
        if (zustand == 1) {
            // Zweite Meldung zum selben Druck, ohne Loslassen dazwischen
            if (gedrueckt && jetzt >= gedruecktUm && jetzt - gedruecktUm < 1000L) return true;
            // Bei gesperrten Tasten (Valet, Werksreset ...) führt VWs Weg zu keiner Spracheingabe, nur zu einem Hinweis.
            beiVW = Konfig.aus() || !Konfig.ja("aktiv", true) || gesperrt(feld);
            gedrueckt = !beiVW;
            gedruecktUm = jetzt;
            erledigt = false;
        }
        if (beiVW) {
            // Nach dem Loslassen nicht stehen lassen: Geht das nächste Drücken verloren, bekäme sonst VW dessen "lang".
            if (zustand == 0 || zustand == 100) beiVW = Konfig.aus() || !Konfig.ja("aktiv", true);
            return false;
        }
        switch (zustand) {
            case 1:
                if (kurzWartet) {
                    kurzWartet = false;
                    wartend++;
                    erledigt = true;
                    Aktionen.los("doppelt", Konfig.text("doppelt", "tacho"));
                }
                break;
            case 3:
                if (gedrueckt && !erledigt) {
                    erledigt = true;
                    Aktionen.los("lang", Konfig.text("lang", "lyrics"));
                }
                break;
            case 0:
                if (gedrueckt && !erledigt) kurz();
                gedrueckt = false;
                break;
            case 100:
                gedrueckt = false;
                break;
            default:
                break;      // 4, 5: sehr lang, nichts Weiteres
        }
        return true;
    }

    private void kurz() {
        if (Aktionen.istAus(Konfig.text("doppelt", "tacho"))) {
            Aktionen.los("kurz", Konfig.text("kurz", "playpause"));
            return;
        }
        kurzWartet = true;
        final int nummer = ++wartend;
        final long frist = Konfig.zahl("doppelt_ms", DOPPEL_MS);
        Thread t = new Thread("golfaid-doppelt") {
            public void run() {
                try {
                    Thread.sleep(frist);
                } catch (InterruptedException e) {
                    return;
                }
                Start.imTastenablauf(new Runnable() {
                    public void run() {
                        if (!kurzWartet || nummer != wartend) return;
                        kurzWartet = false;
                        Aktionen.los("kurz", Konfig.text("kurz", "playpause"));
                    }
                });
            }
        };
        t.setDaemon(true);
        t.start();
    }
}
