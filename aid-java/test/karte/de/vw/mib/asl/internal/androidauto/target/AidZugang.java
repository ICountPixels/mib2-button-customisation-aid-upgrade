package de.vw.mib.asl.internal.androidauto.target;

/** Nur für die Prüfung am Laptop: Verbindung von Hand schaltbar. */
public final class AidZugang {
    public static volatile boolean da;
    public static boolean verbunden(de.vw.mib.asl.internal.system.SystemServices s) { return da; }
    public static boolean assistentAktiv(de.vw.mib.asl.internal.system.SystemServices s) { return false; }
    public static boolean taste(de.vw.mib.asl.internal.system.SystemServices s, int code) { return false; }
    public static boolean assistent(de.vw.mib.asl.internal.system.SystemServices s) { return false; }
}
