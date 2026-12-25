package de.golfaid.lyrics;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.media.browse.MediaBrowser;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.IOException;
import java.io.OutputStream;

public final class Haupt extends Activity {
    private Zentrale z;
    private TextView stand, vorschau, versatz, breite, sammlung;
    private Button an;
    private MediaBrowser verbindung;
    private RadioGroup weg;
    private EditText kontakt;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        z = Zentrale.hier(this);
        String server = getIntent().getStringExtra("server");
        if (server != null && server.startsWith("http://10.0.2.2:")) z.e.p.edit().putString("server", server).apply();   // Prüfserver im Emulator
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        int p = (int) (14 * getResources().getDisplayMetrics().density);
        l.setPadding(p, p, p, p);
        text(l, 22, "AID-Lyrics");
        stand = text(l, 14, "");
        vorschau = text(l, 24, "");
        vorschau.setMinLines(3);
        knopf(l, "1. Benachrichtigungszugriff erlauben", v -> startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)));
        an = knopf(l, "", v -> { z.aktion("lyrics"); zeige(); });
        text(l, 16, "Weg ins Auto");
        RadioGroup g = new RadioGroup(this);
        for (int i = 0; i < Einstellungen.WEGE.length; i++) { RadioButton r = new RadioButton(this); r.setId(100 + i + 1); r.setText(Einstellungen.WEGE[i]); g.addView(r); }
        g.check(100 + z.e.weg());
        g.setOnCheckedChangeListener((gr, id) -> { if (id - 100 == z.e.weg()) return; z.e.weg(id - 100); z.umbruch(); z.sende(); });
        l.addView(g);
        weg = g;
        versatz = text(l, 16, "");
        LinearLayout r1 = reihe(l);
        for (int d : new int[] { -500, -100, 100, 500 }) knopf(r1, (d > 0 ? "+" : "") + d, v -> { z.e.vorhalt(z.e.vorhalt() + d); z.umbruch(); zeige(); });
        breite = text(l, 16, "");
        LinearLayout r2 = reihe(l);
        for (int d : new int[] { -4, -1, 1, 4 }) knopf(r2, (d > 0 ? "+" : "") + d, v -> { z.e.zeichen(z.e.zeichen() + d); z.umbruch(); zeige(); });
        CheckBox d2 = new CheckBox(this);
        d2.setText("Lange Zeilen auf zwei Zeilen verteilen (nur Interpretenfeld, die zweite steht im Album-Feld)");
        d2.setChecked(z.e.zwei());
        d2.setOnCheckedChangeListener((v, w) -> { z.e.zwei(w); z.umbruch(); z.sende(); });
        l.addView(d2);
        CheckBox c = new CheckBox(this);
        c.setText("Cover mitschicken");
        c.setChecked(z.e.cover());
        c.setOnCheckedChangeListener((v, w) -> { z.e.cover(w); z.sende(); });
        l.addView(c);
        CheckBox o = new CheckBox(this);
        o.setText("Auch andere Musik-Apps als Spotify (deren Titel gehen dann an lrclib.net)");
        o.setChecked(z.e.andere());
        o.setOnCheckedChangeListener((v, w) -> z.e.andere(w));
        l.addView(o);
        sammlung = text(l, 16, "");
        EditText liste = feld(l, "Lieder vorab holen, je Zeile: Interpret - Titel", true);
        knopf(l, "Texte für diese Liste holen", v -> vorab(liste.getText().toString()));
        knopf(l, "Texte als ZIP speichern (für die SD-Karte)", v -> startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/zip").putExtra(Intent.EXTRA_TITLE, "lyrics.zip"), 1));
        EditText k = feld(l, "Kontakt für lrclib.net (freiwillig, geht mit jeder Anfrage hinaus)", false);
        k.setText(z.e.kontakt());
        kontakt = k;
        ScrollView s = new ScrollView(this);
        s.addView(l);
        android.widget.FrameLayout rahmen = new android.widget.FrameLayout(this);     // schiebt Eingabefelder über die Tastatur
        rahmen.setFitsSystemWindows(true);
        rahmen.addView(s);
        setContentView(rahmen);
        verbindung = new MediaBrowser(this, new ComponentName(this, Dienst.class), new MediaBrowser.ConnectionCallback(), null);
        verbindung.connect();
    }

    private void vorab(String alles) {
        int n = 0;
        final int[] gut = { 0, 0 };
        for (String s : alles.split("\n")) {
            int i = s.indexOf(" - ");
            if (i <= 0) continue;
            n++;
            texte(s.substring(0, i).trim(), s.substring(i + 3).trim(), gut);
        }
        toast(n + " Lieder in Arbeit");
    }

    private void texte(String interpret, String titel, int[] gut) {
        z.texte.hole(interpret, titel, "", 0L, (t, m, x) -> { gut[1]++; if (t != null) gut[0]++; z.meldung = "Vorab: " + gut[0] + " von " + gut[1] + " gefunden"; zeige(); });
    }

    @Override protected void onActivityResult(int nr, int ergebnis, Intent d) {
        if (nr != 1 || ergebnis != RESULT_OK || d == null || d.getData() == null) return;
        try (OutputStream o = getContentResolver().openOutputStream(d.getData())) { toast(z.texte.packe(o) + " Texte gespeichert"); }
        catch (IOException x) { toast("Speichern ging nicht: " + x.getMessage()); }
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    private void zeige() {
        if (weg.getCheckedRadioButtonId() != 100 + z.e.weg()) weg.check(100 + z.e.weg());      // im Auto umgeschaltet
        stand.setText((Lauscher.verbunden ? "Zugriff: ja" : "Zugriff: FEHLT (Knopf 1)") + "\nQuelle: " + (z.quelle == null ? "keine" : z.quelle.getPackageName())
                + "\n" + z.interpret + " - " + z.titel + "\nText: " + z.meldung);
        String[] f = Zentrale.felder(z.e.weg(), z.e.an(), z.e.zwei(), z.titel, z.interpret, z.album, z.zeile);
        vorschau.setText(f[1] + "\n" + f[2] + "\n" + f[0]);
        an.setText(z.e.an() ? "Lyrics sind AN" : "Lyrics sind AUS");
        versatz.setText("Zeitausgleich: Zeilen " + z.e.vorhalt() + " ms früher");
        breite.setText("Zeichen je Zeile: " + z.e.zeichen());
        sammlung.setText("Gespeicherte Texte: " + z.texte.anzahl());
    }

    private LinearLayout reihe(LinearLayout l) { LinearLayout r = new LinearLayout(this); l.addView(r); return r; }

    private EditText feld(LinearLayout l, String hinweis, boolean mehrzeilig) {
        EditText x = new EditText(this);
        x.setHint(hinweis);
        x.setInputType(InputType.TYPE_CLASS_TEXT | (mehrzeilig ? InputType.TYPE_TEXT_FLAG_MULTI_LINE : 0));
        l.addView(x);
        return x;
    }

    private TextView text(LinearLayout l, int g, String t) { TextView v = new TextView(this); v.setTextSize(g); v.setText(t); l.addView(v); return v; }

    private Button knopf(LinearLayout l, String t, View.OnClickListener was) {
        Button b = new Button(this);
        b.setText(t);
        b.setAllCaps(false);
        b.setOnClickListener(was);
        boolean quer = l.getOrientation() == LinearLayout.HORIZONTAL;
        l.addView(b, new LinearLayout.LayoutParams(quer ? 0 : LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, quer ? 1f : 0f));
        return b;
    }

    @Override protected void onResume() { super.onResume(); z.anzeige = this::zeige; zeige(); }
    @Override protected void onPause() { z.e.kontakt(kontakt.getText().toString()); z.anzeige = null; super.onPause(); }
    @Override protected void onDestroy() { verbindung.disconnect(); super.onDestroy(); }
}
