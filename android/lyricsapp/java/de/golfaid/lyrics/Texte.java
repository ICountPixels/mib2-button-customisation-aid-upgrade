package de.golfaid.lyrics;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import golfaid.lrc.Lrc;
import golfaid.lrc.Namen;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Liedtexte von lrclib.net, einmal geholt bleiben sie auf dem Handy. Anfragen laufen einzeln nacheinander. */
final class Texte {
    /** fehler = Netz oder Server, ein neuer Versuch lohnt sich. */
    interface Fertig { void text(String lrc, String meldung, boolean fehler); }
    private static final long NICHTS_GILT = 3L * 24 * 3600 * 1000;    // "nicht gefunden" drei Tage merken
    private static final long ABSTAND = 400L;

    private final File ordner;
    private final Einstellungen e;
    private final ExecutorService arbeiter = Executors.newSingleThreadExecutor();
    private final java.util.ArrayDeque<Runnable> auftraege = new java.util.ArrayDeque<>();
    private final Handler haupt = new Handler(Looper.getMainLooper());
    private long sperreBis, letzte;

    Texte(Context c, Einstellungen e) {
        this.e = e;
        ordner = new File(c.getFilesDir(), "lyrics");
        ordner.mkdirs();
    }

    /** Das laufende Lied kommt immer vor allen vorab geholten. */
    private void reihe(Runnable r, boolean zuerst) {
        synchronized (auftraege) { if (zuerst) auftraege.addFirst(r); else auftraege.addLast(r); }
        arbeiter.execute(() -> { Runnable n; synchronized (auftraege) { n = auftraege.pollFirst(); } if (n != null) n.run(); });
    }

    /** dauerMs = 0: Länge unbekannt (vorab geholt). Der Text gilt dann als vorläufig, bis das Lied wirklich läuft. */
    void hole(String interpret, String titel, String album, long dauerMs, Fertig f) {
        reihe(() -> {
            String lrc = null, m;
            boolean fehler = false;
            int s = (int) Math.round(dauerMs / 1000.0);
            try {
                File d = new File(ordner, Namen.datei(interpret, titel)), nichts = new File(d.getPath() + ".nichts");
                if (d.isFile()) lrc = new String(Files.readAllBytes(d.toPath()), StandardCharsets.UTF_8);
                Lrc alt = Lrc.lies(lrc);
                if (alt != null && !alt.andereFassung(s)) m = "gespeichert";
                else if (alt == null && nichts.isFile() && System.currentTimeMillis() - nichts.lastModified() < NICHTS_GILT) m = "kein Text mit Zeiten (gemerkt)";
                else {
                    lrc = null;
                    String[] r = frage(interpret, titel, album, dauerMs);
                    lrc = r[0];
                    m = r[1];
                    if (lrc != null) { schreibe(d, lrc); nichts.delete(); }
                    else if (r[2] != null && s > 0) { d.delete(); schreibe(nichts, ""); }      // nur bei sicherer Antwort merken
                }
            } catch (IOException | JSONException | RuntimeException x) {
                m = "Fehler: " + x.getMessage();
                lrc = null;
                fehler = true;
            }
            final String l = lrc, mm = m;
            final boolean ff = fehler;
            haupt.post(() -> f.text(l, mm, ff));
        }, dauerMs > 0);
    }

    /** Ergebnis: Text oder null, Meldung, "sicher" wenn der Server eindeutig nichts hat. */
    private String[] frage(String interpret, String titel, String album, long dauerMs) throws IOException, JSONException {
        long s = Math.round(dauerMs / 1000.0);
        String t = Namen.rein(titel), i = Namen.rein(interpret), kurz = Namen.suchtitel(titel), erster = Namen.ersterInterpret(interpret);
        JSONObject o = null;
        if (s > 0) {
            o = einzeln("/api/get?artist_name=" + u(i) + "&track_name=" + u(t) + (album.isEmpty() ? "" : "&album_name=" + u(album)) + "&duration=" + s);
            if (o == null && (!kurz.equals(t) || !erster.equals(i) || !album.isEmpty())) o = einzeln("/api/get?artist_name=" + u(erster) + "&track_name=" + u(kurz) + "&duration=" + s);
        }
        if (o != null && o.optBoolean("instrumental")) return new String[] { null, "Instrumentalstück", "sicher" };
        if (o == null || leer(o)) o = beste(anfrage("/api/search?artist_name=" + u(erster) + "&track_name=" + u(kurz)), s);
        if (o == null || leer(o)) return new String[] { null, "kein Text mit Zeiten gefunden", "sicher" };
        String lrc = o.getString("syncedLyrics");
        if (Lrc.lies(lrc) == null) return new String[] { null, "Text ohne brauchbare Zeiten", "sicher" };
        long l = Math.round(o.optDouble("duration", 0));
        if (l > 0) lrc = String.format(java.util.Locale.ROOT, "[length:%02d:%02d]\n", l / 60, l % 60) + lrc;
        return new String[] { lrc, "lrclib Nr. " + o.optLong("id"), null };
    }

    private static boolean leer(JSONObject o) { return o.isNull("syncedLyrics") || o.optString("syncedLyrics").trim().isEmpty(); }

    /**
     * Mit bekannter Länge nur Treffer bis 3 s Abweichung: Ein Text zu einer anderen Fassung liefe neben der Musik her.
     * Ohne Länge die Fassung, die am häufigsten vorkommt.
     */
    static JSONObject beste(String antwort, long sekunden) throws JSONException {
        if (antwort == null) return null;
        JSONArray a = new JSONArray(antwort);
        JSONObject b = null;
        double best = 3.01;
        int meiste = 0;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            if (leer(o)) continue;
            double l = o.optDouble("duration", -999);
            if (sekunden > 0) {
                double d = Math.abs(l - sekunden);
                if (d < best) { best = d; b = o; }
            } else {
                int n = 0;
                for (int k = 0; k < a.length(); k++) if (!leer(a.getJSONObject(k)) && Math.abs(a.getJSONObject(k).optDouble("duration", -99) - l) <= 2) n++;
                if (n > meiste) { meiste = n; b = o; }
            }
        }
        return b;
    }

    private JSONObject einzeln(String pfad) throws IOException, JSONException { String s = anfrage(pfad); return s == null ? null : new JSONObject(s); }

    /** null = 404. Hält Abstand und die Wartezeit des Servers ein. */
    private String anfrage(String pfad) throws IOException {
        long jetzt = System.currentTimeMillis();
        if (jetzt < sperreBis) throw new IOException("Server bittet um Pause, noch " + (sperreBis - jetzt) / 1000 + " s");
        try { Thread.sleep(Math.max(0, letzte + ABSTAND - jetzt)); } catch (InterruptedException x) { Thread.currentThread().interrupt(); }
        letzte = System.currentTimeMillis();
        HttpURLConnection c = (HttpURLConnection) new URL(e.server() + pfad).openConnection();
        try {
            c.setConnectTimeout(8000);
            c.setReadTimeout(12000);
            String k = e.kontakt();
            c.setRequestProperty("User-Agent", "LyricsPrototype/0.1" + (k.isEmpty() ? " (Android)" : " (" + k.replaceAll("[^\\x20-\\x7E]", "") + ")"));
            int code = c.getResponseCode();
            if (code == 404) return null;
            if (code == 429) {
                int s = 60;
                try { s = Integer.parseInt(c.getHeaderField("Retry-After")); } catch (NumberFormatException x) { /* Vorgabe */ }
                sperreBis = System.currentTimeMillis() + s * 1300L;
                throw new IOException("zu viele Anfragen, Pause " + s + " s");
            }
            if (code != 200) throw new IOException("Server antwortet " + code);
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                byte[] b = new byte[8192];
                int n;
                while ((n = in.read(b)) > 0) { o.write(b, 0, n); if (o.size() > 3_000_000) throw new IOException("Antwort zu groß"); }
                return o.toString("UTF-8");
            }
        } finally {
            c.disconnect();
        }
    }

    private static String u(String s) throws IOException { return URLEncoder.encode(s, "UTF-8"); }

    private static void schreibe(File ziel, String s) throws IOException {
        File t = new File(ziel.getPath() + ".neu");
        try (FileOutputStream o = new FileOutputStream(t)) { o.write(s.getBytes(StandardCharsets.UTF_8)); }
        if (!t.renameTo(ziel)) throw new IOException("Speichern ging nicht");
    }

    int anzahl() { String[] n = ordner.list((d, x) -> x.endsWith(".lrc")); return n == null ? 0 : n.length; }

    /** Alle Texte als ZIP ohne Unterordner. Der Inhalt gehört in den Ordner "lyrics" auf der SD-Karte des Autos. */
    int packe(OutputStream ziel) throws IOException {
        int n = 0;
        try (ZipOutputStream z = new ZipOutputStream(ziel)) {
            File[] a = ordner.listFiles((d, x) -> x.endsWith(".lrc"));
            if (a != null) for (File f : a) { z.putNextEntry(new ZipEntry(f.getName())); z.write(Files.readAllBytes(f.toPath())); z.closeEntry(); n++; }
        }
        return n;
    }
}
