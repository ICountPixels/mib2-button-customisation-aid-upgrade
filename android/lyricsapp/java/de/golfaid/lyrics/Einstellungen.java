package de.golfaid.lyrics;

import android.content.Context;
import android.content.SharedPreferences;

final class Einstellungen {
    /** Anzeige wie Spotify, Zeile im Interpretenfeld, Zeile im Album-Feld für das Jar im Auto, nur Texte sammeln. */
    static final int NORMAL = 0, INTERPRET = 1, ALBUM = 2, SAMMELN = 3;
    static final String[] WEGE = {
            "Lyrics im Interpretenfeld (ohne Umbau am Auto)",
            "Lyrics im Album-Feld (für Jar Stufe 2, Taste schaltet im Auto)",
            "Nur Texte sammeln (Spotify bleibt in Android Auto, Jar Stufe 2 liest die SD-Karte)" };

    final SharedPreferences p;
    Einstellungen(Context c) { p = c.getSharedPreferences("einstellungen", Context.MODE_PRIVATE); }

    int weg() { return p.getInt("weg", INTERPRET); }
    void weg(int w) { p.edit().putInt("weg", w).apply(); }
    boolean an() { return p.getBoolean("an", true); }
    void an(boolean b) { p.edit().putBoolean("an", b).apply(); }
    int vorhalt() { return p.getInt("vorhalt", 300); }
    void vorhalt(int ms) { p.edit().putInt("vorhalt", Math.max(-5000, Math.min(5000, ms))).apply(); }
    // Seit 0.3 eigene Schlüssel für das Interpretenfeld: Dort passen nur rund 30 Zeichen (Foto vom 25.12.), alte Werte sollen nicht weitergelten.
    private String zeichenSchluessel() { return weg() == INTERPRET ? "zeichen3" : "zeichen"; }
    int zeichen() { return p.getInt(zeichenSchluessel(), weg() == INTERPRET ? 28 : 34); }
    void zeichen(int n) { p.edit().putInt(zeichenSchluessel(), Math.max(16, Math.min(70, n))).apply(); }
    /** Lange Zeilen auf Interpreten- und Album-Feld verteilen. Nur beim Weg INTERPRET. */
    boolean zwei() { return p.getBoolean("zwei3", true); }
    void zwei(boolean b) { p.edit().putBoolean("zwei3", b).apply(); }
    boolean cover() { return p.getBoolean("cover", true); }
    void cover(boolean b) { p.edit().putBoolean("cover", b).apply(); }
    /** Auch andere Musik-Apps als Spotify. Ab Werk aus: Sonst gingen auch Titel von Videos und Podcasts an lrclib.net. */
    boolean andere() { return p.getBoolean("andere", false); }
    void andere(boolean b) { p.edit().putBoolean("andere", b).apply(); }
    String server() { return p.getString("server", "https://lrclib.net"); }
    /** Freiwillige Kontaktangabe für lrclib.net, leer = keine. */
    String kontakt() { return p.getString("kontakt", ""); }
    void kontakt(String s) { p.edit().putString("kontakt", s.trim()).apply(); }
}
