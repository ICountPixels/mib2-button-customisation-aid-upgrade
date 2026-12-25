package golfaid;

import de.vw.mib.asl.framework.api.dsiproxy.DSIProxy;
import de.vw.mib.asl.framework.api.dsiproxy.DSIServiceStateListener;
import org.dsi.ifc.carkombi.DCAdditionalInfo;
import org.dsi.ifc.carkombi.DCDisplayDependency;
import org.dsi.ifc.carkombi.DCDisplayedAdditionalInfos;
import org.dsi.ifc.carkombi.DCMainItems;
import org.dsi.ifc.carkombi.DCViewOptions;
import org.dsi.ifc.carkombi.DCDisplayViewConfiguration;
import org.dsi.ifc.carkombi.DSICarKombi;
import org.dsi.ifc.global.CarViewOption;

/**
 * Reiter im Tacho wechseln. VW selbst tut das nirgends. In der Schnittstelle DSICarKombi gibt es aber
 * setDCDisplay3MainSelection mit den Feldern navigation und audioMedia. Ob das AID im Golf den Auftrag
 * annimmt, sagt es selbst über DCViewOptions.display3MainSelection: Zustand 2, Grund 0 heißt "geht".
 *
 * Angemeldet wird erst beim ersten Druck, damit beim Hochfahren nichts Neues passiert.
 */
public final class Tacho extends TachoHoerer implements DSIServiceStateListener {
    private static final int[] MELDUNGEN = { 82, 86, 87, 88, 89, 90, 91, 98, 99, 100 };
    private static Tacho einzig;

    private DSICarKombi kombi;
    private final CarViewOption[] kann = new CarViewOption[4];
    private boolean optionenDa;
    private final DCMainItems[] wahl = new DCMainItems[4];
    private boolean zuletztMedien;
    private boolean offen;
    private boolean gewartet;

    private Tacho() { }

    /** Zuerst der echte Reiter, sonst (falls eingerichtet) der Wechsel im Kartenfenster. */
    static void wechsle() throws Exception {
        String weg = Konfig.text("tacho_weg", "auto").toLowerCase();
        if (weg.equals("fenster")) { Fenster.wechsle(); return; }
        hole().auftrag(weg.equals("auto"));
    }

    static void reiter() throws Exception {
        hole().auftrag(false);
    }

    private static synchronized Tacho hole() throws Exception {
        if (einzig == null) {
            Tacho t = new Tacho();
            DSIProxy p = Start.dienste.getDsiProxy();
            Class dienst = Class.forName("org.dsi.ifc.carkombi.DSICarKombi");
            t.kombi = (DSICarKombi) p.getService(null, dienst);
            // Fehlermeldungen auf unsere Aufträge kommen nur über diesen Weg.
            p.addResponseListener(null, Class.forName("org.dsi.ifc.carkombi.DSICarKombiListener"), t);
            einzig = t;
            // Meldet registered() sofort, wenn der Dienst läuft, und wieder nach jedem Neuanlauf.
            p.addServiceStateListener(dienst, (DSIServiceStateListener) t);
        }
        return einzig;
    }

    public void registered(String name, int nr) {
        try {
            kombi.setNotification(MELDUNGEN, this);
            Proto.sag("Tacho: Dienst da, Meldungen angemeldet");
        } catch (Throwable t) {
            Proto.sag("Tacho: Anmeldung ging nicht: " + t);
        }
    }

    public void unregistered(String name, int nr) {
        synchronized (this) {
            optionenDa = false;
            for (int i = 0; i < kann.length; i++) { kann[i] = null; wahl[i] = null; }
        }
        Proto.sag("Tacho: Dienst abgemeldet");
    }

    private static int display() {
        int nr = Konfig.zahl("tacho_display", 3);
        return nr < 1 || nr > 3 ? 3 : nr;
    }

    /** Alles Nötige bekannt? Kann das AID den Wechsel nicht, braucht es die laufende Auswahl auch nicht. */
    private boolean bereit() {
        int nr = display();
        return optionenDa && (wahl[nr] != null || gewartet || kann[nr] == null || kann[nr].state != 2);
    }

    private void auftrag(final boolean mitErsatz) {
        synchronized (this) {
            if (offen) return;
            if (bereit()) { ausfuehren(mitErsatz); return; }
            offen = true;
        }
        // Erster Druck: kurz auf die Antwort des Tachos warten, ohne die Bedienung anzuhalten.
        Thread t = new Thread("golfaid-tacho") {
            public void run() {
                synchronized (Tacho.this) {
                    long bis = System.currentTimeMillis() + 2000L;
                    while (!bereit()) {
                        long rest = bis - System.currentTimeMillis();
                        if (rest <= 0L) break;
                        try { Tacho.this.wait(rest); } catch (InterruptedException e) { break; }
                    }
                    if (optionenDa && wahl[display()] == null) gewartet = true;     // nur einmal darauf warten
                }
                Start.imTastenablauf(new Runnable() {
                    public void run() {
                        synchronized (Tacho.this) {
                            offen = false;
                            ausfuehren(mitErsatz);
                        }
                    }
                });
            }
        };
        t.setDaemon(true);
        t.start();
    }

    private void ausfuehren(boolean mitErsatz) {
        int nr = display();
        CarViewOption o = kann[nr];
        boolean geht = o != null && o.state == 2 && o.reason == 0;
        boolean trotzdem = Konfig.ja("tacho_erzwingen", false);
        Proto.sag("Tacho: Display " + nr + " Hauptauswahl laut AID: " + zeige(o) + (geht ? " = geht" : " = geht nicht")
                + (trotzdem ? ", trotzdem senden" : ""));
        if (!geht && !trotzdem) {
            if (mitErsatz && Konfig.zahl("fenster_id", 0) > 0) Fenster.wechsle();
            return;
        }
        DCMainItems jetzt = wahl[nr];
        if (jetzt == null) Proto.sag("Tacho: Das AID hat nicht gemeldet, welcher Reiter gerade steht");
        boolean medien = jetzt == null || (!jetzt.navigation && !jetzt.audioMedia) ? !zuletztMedien : !jetzt.audioMedia;
        DCMainItems neu = new DCMainItems();
        neu.audioMedia = medien;
        neu.navigation = !medien;
        if (nr == 1) kombi.setDCDisplay1MainSelection(neu);
        else if (nr == 2) kombi.setDCDisplay2MainSelection(neu);
        else kombi.setDCDisplay3MainSelection(neu);
        zuletztMedien = medien;
        Proto.sag("Tacho: Display " + nr + " -> " + (medien ? "Medien" : "Navigation") + " gesendet");
    }

    private static String zeige(CarViewOption o) {
        return o == null ? "keine Angabe" : "Zustand " + o.state + ", Grund " + o.reason;
    }

    // ---- Meldungen des Tachos. Sie kommen in einem eigenen Ablauf, hier wird nur gemerkt und protokolliert.

    public void updateDCViewOptions(DCViewOptions v, int gueltig) {
        Proto.sag("Tacho meldet Möglichkeiten (" + gueltig + "): D1 " + zeige(v == null ? null : v.getDisplay1MainSelection())
                + " | D2 " + zeige(v == null ? null : v.getDisplay2MainSelection())
                + " | D3 " + zeige(v == null ? null : v.getDisplay3MainSelection())
                + " | D3-Aufbau " + zeige(v == null ? null : v.getDisplay3Setup())
                + " | Ansicht " + zeige(v == null ? null : v.getDisplayViewConfiguration())
                + " | Preset " + zeige(v == null ? null : v.getActiveDisplayPreset())
                + " | " + (v == null ? null : v.getConfiguration()));
        if (v == null || gueltig != 1) return;
        synchronized (this) {
            kann[1] = v.getDisplay1MainSelection();
            kann[2] = v.getDisplay2MainSelection();
            kann[3] = v.getDisplay3MainSelection();
            optionenDa = true;
            notifyAll();
        }
    }

    private void merke(int nr, DCMainItems m, int gueltig) {
        Proto.sag("Tacho meldet Hauptauswahl Display " + nr + " (" + gueltig + "): " + m);
        if (gueltig == 1) synchronized (this) { wahl[nr] = m; notifyAll(); }
    }

    private static void aufbau(int nr, DCMainItems m, DCDisplayedAdditionalInfos z, DCAdditionalInfo a, DCAdditionalInfo b, int gueltig) {
        Proto.sag("Tacho meldet Aufbau Display " + nr + " (" + gueltig + "): " + m + " | " + z + " | " + a + " | " + b);
    }

    public void updateDCDisplay1Setup(DCMainItems m, DCDisplayedAdditionalInfos z, DCAdditionalInfo a, DCAdditionalInfo b, int gueltig) { aufbau(1, m, z, a, b, gueltig); }

    public void updateDCDisplay2Setup(DCMainItems m, DCDisplayedAdditionalInfos z, DCAdditionalInfo a, DCAdditionalInfo b, int gueltig) { aufbau(2, m, z, a, b, gueltig); }

    public void updateDCDisplay3Setup(DCMainItems m, DCDisplayedAdditionalInfos z, DCAdditionalInfo a, DCAdditionalInfo b, int gueltig) { aufbau(3, m, z, a, b, gueltig); }

    public void updateDCDisplayDependencySetup(DCDisplayDependency d, int gueltig) {
        Proto.sag("Tacho meldet Kopplung (" + gueltig + "): " + d);
    }

    public void updateDCDisplay1MainSelection(DCMainItems m, int gueltig) { merke(1, m, gueltig); }

    public void updateDCDisplay2MainSelection(DCMainItems m, int gueltig) { merke(2, m, gueltig); }

    public void updateDCDisplay3MainSelection(DCMainItems m, int gueltig) { merke(3, m, gueltig); }

    public void updateDCDisplayViewConfiguration(DCDisplayViewConfiguration c, int gueltig) {
        Proto.sag("Tacho meldet Ansicht (" + gueltig + "): " + c);
    }

    public void updateDCActiveDisplayPreset(int preset, int gueltig) {
        Proto.sag("Tacho meldet Preset (" + gueltig + "): " + preset);
    }

    public void asyncException(int code, String text, int anfrage) {
        Proto.sag("Tacho meldet Fehler " + code + " " + text + " bei " + anfrage);
    }
}
