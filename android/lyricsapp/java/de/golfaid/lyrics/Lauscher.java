package de.golfaid.lyrics;

import android.content.ComponentName;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.NotificationListenerService;
import java.util.List;

/** Der Benachrichtigungszugriff ist nur der Schlüssel zu den Mediensitzungen. Benachrichtigungen selbst liest die App nicht. */
public final class Lauscher extends NotificationListenerService {
    static final String SPOTIFY = "com.spotify.music";
    static boolean verbunden;
    private MediaSessionManager manager;
    private final MediaSessionManager.OnActiveSessionsChangedListener wechsel = this::waehle;

    @Override public void onListenerConnected() {
        verbunden = true;
        manager = (MediaSessionManager) getSystemService(MEDIA_SESSION_SERVICE);
        ComponentName ich = new ComponentName(this, Lauscher.class);
        manager.addOnActiveSessionsChangedListener(wechsel, ich, new Handler(Looper.getMainLooper()));
        waehle(manager.getActiveSessions(ich));
    }

    @Override public void onListenerDisconnected() {
        verbunden = false;
        if (manager != null) manager.removeOnActiveSessionsChangedListener(wechsel);
        Zentrale.hier(this).quelle(null);
        requestRebind(new ComponentName(this, Lauscher.class));
    }

    /** Nur Spotify. Andere Apps erst, wenn sie in den Einstellungen erlaubt sind, und dann nur, was gerade spielt. */
    private void waehle(List<MediaController> alle) {
        waehleQuelle(alle);
        Zentrale.hier(this).reihenfolge(alle);
    }

    private void waehleQuelle(List<MediaController> alle) {
        MediaController beste = null;
        boolean andere = Zentrale.hier(this).e.andere();
        if (alle != null) for (MediaController c : alle) {
            if (c.getPackageName().equals(getPackageName())) continue;
            if (c.getPackageName().equals(SPOTIFY)) { beste = c; break; }
            if (!andere) continue;
            PlaybackState s = c.getPlaybackState();
            if (beste == null && s != null && s.getState() == PlaybackState.STATE_PLAYING && c.getMetadata() != null) beste = c;
        }
        Zentrale.hier(this).quelle(beste);
    }
}
