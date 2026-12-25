package de.golfaid.lyrics;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.MediaDescription;
import android.media.browse.MediaBrowser;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.os.Build;
import android.os.Bundle;
import android.service.media.MediaBrowserService;
import java.io.FileDescriptor;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.List;

/** Spiegel für Android Auto: zeigt Titel und Textzeile, alle Tasten gehen weiter an Spotify. */
public final class Dienst extends MediaBrowserService {
    private MediaSession sitzung;
    /** Meldet nur, dass Android Auto sich verbunden oder getrennt hat. Der Inhalt wird nicht ausgewertet. */
    private final BroadcastReceiver auto = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { Zentrale.hier(Dienst.this).neuVerbunden(); }
    };

    @Override public void onCreate() {
        super.onCreate();
        final Zentrale z = Zentrale.hier(this);
        sitzung = new MediaSession(this, "AID-Lyrics");
        sitzung.setCallback(new MediaSession.Callback() {
            private MediaController.TransportControls s() { return z.steuerung(); }
            @Override public void onPlay() { if (s() != null) s().play(); else starteSpotify(); }
            @Override public void onPause() { if (s() != null) s().pause(); }
            @Override public void onStop() { if (s() != null) s().pause(); }
            @Override public void onSkipToNext() { if (s() != null) s().skipToNext(); }
            @Override public void onSkipToPrevious() { if (s() != null) s().skipToPrevious(); }
            @Override public void onSeekTo(long p) { if (s() != null) s().seekTo(p); }
            @Override public void onPlayFromMediaId(String id, Bundle b) { if (id.startsWith("weg")) { z.e.weg(Integer.parseInt(id.substring(3))); z.umbruch(); z.sende(); } else onPlay(); }
            @Override public void onCustomAction(String a, Bundle b) { z.aktion(a); }
        });
        setSessionToken(sitzung.getSessionToken());
        z.spiegel(sitzung);
        IntentFilter f = new IntentFilter("androidx.car.app.connection.action.CAR_CONNECTION_UPDATED");
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(auto, f, Context.RECEIVER_EXPORTED); else registerReceiver(auto, f);
    }

    /** Spotify ist noch nicht gestartet: Medientaste nur an Spotify schicken. */
    private void starteSpotify() {
        for (int a : new int[] { android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.ACTION_UP })
            sendOrderedBroadcast(new Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(Lauscher.SPOTIFY)
                    .putExtra(Intent.EXTRA_KEY_EVENT, new android.view.KeyEvent(a, android.view.KeyEvent.KEYCODE_MEDIA_PLAY)), null);
        // Ab Android 12 darf Spotify so oft nicht starten.
        new android.os.Handler(getMainLooper()).postDelayed(() -> Zentrale.hier(this).spotifyFehlt(), 4000L);
    }

    /** Für die Fehlersuche per USB: nur Zustände und Längen, keine Titel. */
    @Override public void dump(FileDescriptor fd, PrintWriter w, String[] a) { w.println(Zentrale.hier(this).bericht()); }

    @Override public void onDestroy() {
        unregisterReceiver(auto);
        Zentrale.hier(this).spiegel(null);
        sitzung.release();
        super.onDestroy();
    }

    @Override public BrowserRoot onGetRoot(String paket, int uid, Bundle hinweise) {
        if (paket.equals("com.google.android.projection.gearhead")) Zentrale.hier(this).neuVerbunden();
        return new BrowserRoot("wurzel", null);
    }

    @Override public void onLoadChildren(String id, Result<List<MediaBrowser.MediaItem>> ergebnis) {
        List<MediaBrowser.MediaItem> l = new ArrayList<>();
        l.add(eintrag("spiel", "Spotify weiterspielen", "mit Lyrics im Tacho"));
        for (int i = 0; i < 2; i++) l.add(eintrag("weg" + (i + 1), Einstellungen.WEGE[i], ""));
        ergebnis.sendResult(l);
    }

    private static MediaBrowser.MediaItem eintrag(String id, String t, String u) {
        return new MediaBrowser.MediaItem(new MediaDescription.Builder().setMediaId(id).setTitle(t).setSubtitle(u).build(), MediaBrowser.MediaItem.FLAG_PLAYABLE);
    }
}
