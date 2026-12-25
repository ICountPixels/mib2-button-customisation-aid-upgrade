package de.golfaid.lyrics;

import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaDescription;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import golfaid.lrc.Lrc;
import golfaid.lrc.Namen;
import golfaid.lrc.Uhr;
import golfaid.lrc.Zeilen;
import java.util.List;
import java.util.Objects;

/**
 * Mittelpunkt der App, alles im Hauptablauf: liest mit, was Spotify abspielt, wählt die passende Textzeile
 * und gibt beides an die eigene Mediensitzung weiter. Die App macht selbst keinen Ton und nimmt keinen Audiofokus.
 */
final class Zentrale {
    static final char MARKE = '\u266A';
    private static final int MAX_BYTES = 68;     // das Feld zum Tacho fasst 72 Byte, dazu kommen Marke und Leerzeichen
    private static Zentrale einzig;
    static Zentrale hier(Context c) { if (einzig == null) einzig = new Zentrale(c.getApplicationContext()); return einzig; }

    final Einstellungen e;
    final Texte texte;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Uhr uhr = new Uhr(0L, 120L);
    private MediaSession spiegel;
    MediaController quelle;
    Runnable anzeige;

    String titel = "", interpret = "", album = "", meldung = "Noch keine Musik erkannt";
    String zeile;               // null = kein Text, "" = Pause
    private long dauer;
    private String lied = "";
    private Lrc lrc, roh;
    private Bitmap cover;
    private String gesendet;
    private String gesendetesLied;
    private boolean spotifyFehlt;
    private int geholteWarteschlange;
    private int gesendeterZustand = -1;
    private boolean gesendetesAn;
    private long gesendeterAnker;

    private Zentrale(Context c) {
        e = new Einstellungen(c);
        texte = new Texte(c, e);
    }

    private final Runnable takt = this::taktSchritt;
    private final Runnable sucheSpaeter = this::suche;

    private final MediaController.Callback hoerer = new MediaController.Callback() {
        @Override public void onMetadataChanged(MediaMetadata m) { angaben(m); }
        @Override public void onPlaybackStateChanged(PlaybackState s) { zustand(s); }
        @Override public void onSessionDestroyed() { quelle(null); }
    };

    /** Neue Quelle (Spotify) oder null. */
    void quelle(MediaController c) {
        if (quelle != null && c != null && quelle.getSessionToken().equals(c.getSessionToken())) return;
        if (quelle != null) quelle.unregisterCallback(hoerer);
        quelle = c;
        if (c != null) spotifyFehlt = false;
        if (c == null) {
            uhr.laeuft(false, SystemClock.elapsedRealtime());
            meldung = "Warte auf Spotify";
            gesendet = null;
            sende();
            return;
        }
        c.registerCallback(hoerer, h);
        angaben(c.getMetadata());
        zustand(c.getPlaybackState());
    }

    private static String text(MediaMetadata m, String a, String b) {
        String s = m.getString(a);
        if (s == null || s.isEmpty()) s = m.getString(b);
        return s == null ? "" : s;
    }

    private void angaben(MediaMetadata m) {
        if (m == null) return;
        titel = text(m, MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
        interpret = text(m, MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE);
        album = text(m, MediaMetadata.METADATA_KEY_ALBUM, MediaMetadata.METADATA_KEY_ALBUM);
        dauer = m.getLong(MediaMetadata.METADATA_KEY_DURATION);
        Bitmap b = m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
        if (b == null) b = m.getBitmap(MediaMetadata.METADATA_KEY_ART);
        if (b == null) b = m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
        cover = b;
        String neu = Namen.rein(interpret) + "\u0001" + Namen.rein(titel);
        if (!neu.equals(lied)) {
            lied = neu;
            lrc = roh = null;
            zeile = null;
            uhr.neu();
            if (quelle != null) zustand(quelle.getPlaybackState());
            meldung = titel.isEmpty() ? "Kein Titel" : "Suche Text ...";
            h.removeCallbacks(sucheSpaeter);
            // Spotify schickt je Lied zwei Fassungen kurz nacheinander: erst suchen, wenn Ruhe ist.
            if (!titel.isEmpty() && !interpret.isEmpty()) h.postDelayed(sucheSpaeter, 350L);
            else meldung = "Kein Interpret (Werbung oder Podcast): Anzeige bleibt normal";
        }
        sende();
    }

    private void suche() {
        if (quelle == null) return;
        final String fuer = lied;
        texte.hole(interpret, titel, Namen.rein(album), dauer, (t, m, fehler) -> {
            if (!fuer.equals(lied)) return;
            roh = Lrc.lies(t);
            meldung = m;
            if (fehler) {       // Funkloch oder Server: dasselbe Lied später noch einmal
                h.removeCallbacks(sucheSpaeter);
                h.postDelayed(sucheSpaeter, 20000L);
            }
            umbruch();
            sende();
            holeWarteschlange();
        });
    }

    void umbruch() {
        lrc = e.weg() == Einstellungen.INTERPRET ? Zweizeilig.umbrechen(roh, e.zeichen(), e.zwei(), MAX_BYTES, 8000L)
                : Zeilen.umbrechen(roh, e.zeichen(), MAX_BYTES, 8000L);
        taktSchritt();
    }

    /** Die nächsten Lieder schon einmal holen, falls Spotify seine Warteschlange zeigt. */
    private void holeWarteschlange() {
        List<MediaSession.QueueItem> q = quelle == null ? null : quelle.getQueue();
        if (q == null) return;
        int n = 0;
        for (MediaSession.QueueItem i : q) {
            MediaDescription d = i.getDescription();
            if (d.getTitle() == null || d.getSubtitle() == null || n++ >= 5) continue;
            texte.hole(d.getSubtitle().toString(), d.getTitle().toString(), "", 0L, (t, m, x) -> { if (t != null) geholteWarteschlange++; });
        }
    }

    private void zustand(PlaybackState s) {
        long jetzt = SystemClock.elapsedRealtime();
        if (s == null) { uhr.laeuft(false, jetzt); sende(); return; }
        boolean spielt = s.getState() == PlaybackState.STATE_PLAYING;
        if (spielt && !uhr.laeuft() && !vorn) { versuche = 0; plane(400L); }
        uhr.laeuft(spielt, jetzt);
        if (s.getPosition() >= 0) {
            long alter = spielt && s.getLastPositionUpdateTime() > 0 ? (long) ((jetzt - s.getLastPositionUpdateTime()) * s.getPlaybackSpeed()) : 0L;
            uhr.melde(s.getPosition() + Math.max(0L, alter), jetzt);
        }
        sende();
        taktSchritt();
    }

    boolean spielt() { return uhr.laeuft(); }
    long position() { return uhr.stand(SystemClock.elapsedRealtime()); }

    private void taktSchritt() {
        h.removeCallbacks(takt);
        long stelle = position() + e.vorhalt();
        String z = null;
        if (lrc != null && uhr.bekannt()) { int i = lrc.zeile(stelle); z = i < 0 ? "" : lrc.texte[i]; }
        if (!Objects.equals(z, zeile)) { zeile = z; sende(); }
        if (lrc != null && uhr.laeuft()) {
            long n = lrc.naechste(stelle);
            if (n >= 0) h.postDelayed(takt, Math.max(15L, Math.min(5000L, n - stelle)));
        }
    }

    /** Titel, zweite Zeile, Album so, wie sie ans Auto gehen. */
    static String[] felder(int weg, boolean an, boolean zwei, String titel, String interpret, String album, String zeile) {
        if (weg == Einstellungen.INTERPRET && an && zeile != null) return new String[] { titel,
                zeile.isEmpty() ? String.valueOf(MARKE) : Zweizeilig.oben(zeile), zwei ? Zweizeilig.unten(zeile) : album };
        // Beim Weg über das Jar geht die Zeile immer mit: Ein- und ausgeschaltet wird im Auto.
        if (weg == Einstellungen.ALBUM && zeile != null) return new String[] { titel, interpret, MARKE + " " + zeile };
        return new String[] { titel, interpret, album };
    }

    void spiegel(MediaSession s) { spiegel = s; gesendet = null; gesendeterZustand = -1; vorn = false; sende(); plane(500L); }

    // --- Vorrang in Android Auto -------------------------------------------------------------------------------
    // Android Auto nimmt die erste spielende App aus der Sitzungsliste. Android verschickt die Liste bei Wiedergabe nicht neu,
    // sondern nur, wenn eine Sitzung aktiv oder inaktiv wird (siehe befunde/E_android_auto_medienwahl.md). Steht die eigene Sitzung
    // hinter der Quelle, setzt sich die App deshalb an die Spitze und löst die Liste neu aus.
    private static final int VERSUCHE = 4;
    private static final long FENSTER = 30000L;
    private boolean vorn;               // laut der zuletzt verschickten Liste
    private int versuche, umgeschaltet;
    private long fensterStart;
    private final Runnable vorrang = this::vorrang;

    /** Neue Liste von Android, dieselbe Reihenfolge bekommt auch Android Auto. */
    void reihenfolge(List<MediaController> alle) {
        if (alle == null || quelle == null) return;
        int ich = -1, sie = -1;
        for (int i = 0; i < alle.size(); i++) {
            String p = alle.get(i).getPackageName();
            if (ich < 0 && p.equals("de.golfaid.lyrics")) ich = i;
            if (sie < 0 && p.equals(quelle.getPackageName())) sie = i;
        }
        vorn = ich >= 0 && (sie < 0 || ich < sie);
        if (vorn) h.removeCallbacks(vorrang); else plane(400L);
    }

    /** Android Auto holt sich beim Verbinden eine eigene Liste, deren Reihenfolge hier nicht bekannt ist. */
    void neuVerbunden() { vorn = false; versuche = 0; plane(3000L); }

    private void plane(long ms) { h.removeCallbacks(vorrang); h.postDelayed(vorrang, ms); }

    private void vorrang() {
        if (vorn || spiegel == null || quelle == null || e.weg() == Einstellungen.SAMMELN) return;
        long jetzt = SystemClock.elapsedRealtime();
        if (jetzt - fensterStart > FENSTER) { fensterStart = jetzt; versuche = 0; }
        if (versuche++ >= VERSUCHE) return;         // Schutz gegen Endlosschleife: weiter erst beim nächsten Play oder Verbinden
        umgeschaltet++;
        PlaybackState s = zustandFuersAuto();
        spiegel.setActive(false);
        // "Weiter" setzt eine Sitzung in Android immer an die Spitze, auch wenn sie schon spielt.
        spiegel.setPlaybackState(new PlaybackState.Builder(s).setState(PlaybackState.STATE_SKIPPING_TO_NEXT, s.getPosition(), 0f).build());
        spiegel.setPlaybackState(s);
        spiegel.setActive(true);
        gesendeterZustand = -1;
        sende();
        plane(1500L);                               // greift nur, wenn die neue Liste ausbleibt oder nicht passt
    }

    /** Nur Zustände und Längen, keine Titel. */
    String bericht() {
        String[] f = felder(e.weg(), e.an(), e.zwei(), Namen.rein(titel), Namen.rein(interpret), Namen.rein(album), zeile);
        return "vorn=" + vorn + " umgeschaltet=" + umgeschaltet + " versuche=" + versuche + " weg=" + e.weg() + " an=" + e.an() + " zwei=" + e.zwei() + " zeichen=" + e.zeichen()
                + " quelle=" + (quelle != null) + " spielt=" + spielt() + " text=" + (lrc != null) + " zweiteZeile=" + (zeile != null && zeile.indexOf(Zweizeilig.TRENNER) >= 0)
                + " oben=" + f[1].length() + " unten=" + f[2].trim().length() + " titel=" + f[0].length();
    }

    void sende() {
        if (spiegel != null) {
            boolean aktiv = e.weg() != Einstellungen.SAMMELN;
            if (spiegel.isActive() != aktiv) spiegel.setActive(aktiv);
            String[] f = felder(e.weg(), e.an(), e.zwei(), Namen.rein(titel), Namen.rein(interpret), Namen.rein(album), zeile);
            String schluessel = f[0] + "\u0001" + f[1] + "\u0001" + f[2] + "\u0001" + dauer + "\u0001" + (e.cover() && cover != null ? cover.getGenerationId() + "/" + System.identityHashCode(cover) : "-");
            if (!schluessel.equals(gesendet)) {
                gesendet = schluessel;
                MediaMetadata.Builder m = new MediaMetadata.Builder()
                        .putString(MediaMetadata.METADATA_KEY_TITLE, f[0]).putString(MediaMetadata.METADATA_KEY_ARTIST, f[1]).putString(MediaMetadata.METADATA_KEY_ALBUM, f[2])
                        .putString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE, f[0]).putString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, f[1])
                        // Das Album fürs Auto nimmt Android Auto aus der Beschreibung, nicht aus METADATA_KEY_ALBUM. Bis 0.3 fehlte sie.
                        .putString(MediaMetadata.METADATA_KEY_DISPLAY_DESCRIPTION, f[2])
                        .putLong(MediaMetadata.METADATA_KEY_DURATION, dauer);
                if (e.cover() && cover != null) m.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, cover);
                // Ohne dieses Kennzeichen blendet Android Auto bei jeder Änderung einen Hinweis ein, also bei jeder Textzeile.
                if (lied.equals(gesendetesLied)) m.putLong("android.media.metadata.ADVERTISEMENT", 1L);
                gesendetesLied = lied;
                spiegel.setMetadata(m.build());
                android.util.Log.i("AIDLYRICS", "SETZE " + f[0] + " | " + f[1] + " | " + f[2] + " | Stelle " + position());
            }
            // Zustand nur schicken, wenn sich etwas geändert hat oder die Stelle mehr als eine halbe Sekunde daneben liegt.
            PlaybackState neu = zustandFuersAuto();
            long anker = neu.getPosition() - (neu.getState() == PlaybackState.STATE_PLAYING ? SystemClock.elapsedRealtime() : 0L);
            if (gesendeterZustand != neu.getState() || gesendetesAn != e.an() || Math.abs(anker - gesendeterAnker) > 500L) {
                gesendeterZustand = neu.getState();
                gesendetesAn = e.an();
                gesendeterAnker = anker;
                spiegel.setPlaybackState(neu);
            }
        }
        if (anzeige != null) anzeige.run();
    }

    private PlaybackState zustandFuersAuto() {
        PlaybackState q = quelle == null ? null : quelle.getPlaybackState();
        long rechte = PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_STOP
                | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_SEEK_TO | PlaybackState.ACTION_PLAY_FROM_MEDIA_ID;
        int z = quelle == null || e.weg() == Einstellungen.SAMMELN ? PlaybackState.STATE_PAUSED : spielt() ? PlaybackState.STATE_PLAYING
                : q != null && q.getState() == PlaybackState.STATE_BUFFERING ? PlaybackState.STATE_BUFFERING : PlaybackState.STATE_PAUSED;
        PlaybackState.Builder b = new PlaybackState.Builder();
        if (spotifyFehlt) { z = PlaybackState.STATE_ERROR; b.setErrorMessage("Bitte zuerst Spotify auf dem Handy starten"); }
        return b.setActions(rechte).setState(z, position(), z == PlaybackState.STATE_PLAYING ? 1f : 0f)
                .addCustomAction(new PlaybackState.CustomAction.Builder("lyrics", e.an() ? "Lyrics aus" : "Lyrics an", R.drawable.zeile).build())
                .addCustomAction(new PlaybackState.CustomAction.Builder("frueher", "Zeilen früher", R.drawable.frueher).build())
                .addCustomAction(new PlaybackState.CustomAction.Builder("spaeter", "Zeilen später", R.drawable.spaeter).build()).build();
    }

    /** Wiedergabe verlangt, aber Spotify läuft noch nicht: Hinweis zeigen, bis es da ist. */
    void spotifyFehlt() { if (quelle == null) { spotifyFehlt = true; sende(); } }

    /** Knopf auf dem Bildschirm oder in der App. */
    void aktion(String was) {
        switch (was) {
            case "lyrics": e.an(!e.an()); break;
            case "frueher": e.vorhalt(e.vorhalt() + 100); break;
            case "spaeter": e.vorhalt(e.vorhalt() - 100); break;
            default: return;
        }
        gesendet = null;
        sende();
        taktSchritt();
    }

    MediaController.TransportControls steuerung() { return quelle == null ? null : quelle.getTransportControls(); }
}
