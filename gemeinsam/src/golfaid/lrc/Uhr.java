package golfaid.lrc;

/**
 * Abspielzeit zwischen den Meldungen weiterrechnen. Im Auto kommen Meldungen etwa einmal je Sekunde und
 * auf ganze Sekunden abgerundet: Die echte Zeit liegt dann zwischen Meldung und Meldung + schritt.
 */
public final class Uhr {
    private final long schritt;
    private final long toleranz;
    private boolean bekannt;
    private boolean laeuft;
    private long position;
    private long seit;

    /** schritt = Rundung der Meldungen in ms (Auto 1000, Handy 0), toleranz = erlaubtes Zittern. */
    public Uhr(long schritt, long toleranz) {
        this.schritt = schritt;
        this.toleranz = toleranz;
    }

    public synchronized void neu() {
        bekannt = false;
        position = 0L;
    }

    public synchronized boolean bekannt() {
        return bekannt;
    }

    public synchronized boolean laeuft() {
        return laeuft;
    }

    public synchronized void laeuft(boolean an, long jetzt) {
        if (an == laeuft) return;
        if (laeuft) position += jetzt - seit;
        seit = jetzt;
        laeuft = an;
    }

    /** Gemeldete Position. true = Sprung (Spulen, neues Lied), false = passt oder nur nachgezogen. */
    public synchronized boolean melde(long ms, long jetzt) {
        long vor = stand(jetzt) - ms;
        if (bekannt && vor >= 0L && vor <= schritt + toleranz) return false;
        if (bekannt && vor < 0L && vor >= -(schritt + toleranz)) {
            position = ms;
            seit = jetzt;
            return false;
        }
        bekannt = true;
        position = ms;
        seit = jetzt;
        return true;
    }

    public synchronized long stand(long jetzt) {
        return laeuft ? position + (jetzt - seit) : position;
    }
}
