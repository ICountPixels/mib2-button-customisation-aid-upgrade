package golfaid;

import de.vw.mib.asl.internal.system.SystemServices;
import de.vw.mib.asl.internal.system.keypanel.lock.KeyLockService;

/** Einziger Einklinkpunkt für die Tasten, gerufen am Ende von KeyLockServiceFactory.createKeyLockService. */
public final class Start {
    static SystemServices dienste;

    private Start() { }

    public static KeyLockService huelle(KeyLockService original, SystemServices systemServices) {
        try {
            dienste = systemServices;
            KeyLockService neu = new Tastenfilter(original, systemServices);
            Konfig.starte(20000L);
            Proto.sag("golf-aid " + Version.TEXT + ": Tastenfilter aktiv");
            return neu;
        } catch (Throwable t) {
            Proto.sag("Tastenfilter nicht aktiv, Original bleibt: " + t);
            return original;
        }
    }

    /** Führt etwas im selben Ablauf aus, in dem VW Tasten verarbeitet. */
    public static void imTastenablauf(Runnable r) {
        try {
            if (dienste != null && dienste.getThreadSwitcher() != null) {
                dienste.getThreadSwitcher().enqueue(r);
                return;
            }
        } catch (Throwable t) {
            Proto.sag("Ablaufwechsel ging nicht: " + t);
        }
        r.run();
    }
}
