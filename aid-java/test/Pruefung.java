package de.vw.mib.asl.internal.androidauto.target;

import de.vw.mib.asl.api.system.DoublePressKeyAdapter;
import de.vw.mib.asl.api.system.KeyAdapter;
import de.vw.mib.asl.internal.system.*;
import de.vw.mib.asl.internal.system.keypanel.lock.*;
import de.vw.mib.asl.internal.system.util.*;
import de.vw.mib.asl.internal.system.util.keymapping.HardKeyReader;
import de.vw.mib.bap.mqbab2.audiosd.functions.*;
import de.vw.mib.bap.mqbab2.generated.audiosd.serializer.*;
import de.vw.mib.collections.ints.*;
import de.vw.mib.genericevents.EventGeneric;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import org.dsi.ifc.androidauto2.*;
import org.dsi.ifc.carkombi.*;
import org.dsi.ifc.global.CarViewOption;

/**
 * Prüft das fertige Jar mit den echten Klassen der Firmware P4174 (Java 8, -Xverify:all).
 * Echt sind: AslTargetSystemKeyPanelHandling, KeyLockServiceFactory/-Impl/-Manager, SystemKeyUtil, KeyHandler,
 * SpeechHandler, AndroidAutoTarget, CurrentStationInfo, DedicatedAudioControl, BAPString. Nachgebaut sind nur
 * Zeitgeber, Dienstverzeichnis und die Gegenstellen (Handy, Tacho).
 */
public class Pruefung {
    static sun.misc.Unsafe U;
    static int gut, schlecht;
    static final List<String> handy = Collections.synchronizedList(new ArrayList<String>());
    static final List<String> tacho = Collections.synchronizedList(new ArrayList<String>());
    static final List<String> vw = new ArrayList<String>();
    static long jetzt;
    static boolean verbunden, tachoKann, gesperrt;
    static DSICarKombiListener tachoHoerer;
    static File ordner;

    static class Wecker { long um; Object was; boolean tot; }
    static final List<Wecker> wecker = new ArrayList<Wecker>();
    static AslTargetSystemKeyPanelHandling tasten;
    static SpeechHandler sprache;
    static AndroidAutoGlobalProperties eigen;

    static void pruefe(String was, boolean ok) {
        if (ok) gut++; else schlecht++;
        System.out.println((ok ? "  ok      " : "  FEHLER  ") + was);
    }
    static Object leer(Class<?> r) {
        if (!r.isPrimitive() || r == Void.TYPE) return null;
        if (r == Boolean.TYPE) return false;
        if (r == Long.TYPE) return 0L;
        if (r == Float.TYPE) return 0f;
        if (r == Short.TYPE) return (short) 0;
        if (r == Byte.TYPE) return (byte) 0;
        return 0;
    }
    interface Antwort { Object auf(Method m, Object[] a) throws Throwable; }
    static final Object WEITER = new Object();
    static Object attrappe(final Class<?> c, final Antwort eigene) {
        return Proxy.newProxyInstance(Pruefung.class.getClassLoader(), new Class[] { c }, new InvocationHandler() {
            public Object invoke(Object p, Method m, Object[] a) throws Throwable {
                if (eigene != null) { Object o = eigene.auf(m, a); if (o != WEITER) return o; }
                if (m.getName().equals("sendTimedEvent")) { stelle(((Long) a[2]).longValue(), a[1]); return leer(m.getReturnType()); }
                if (m.getName().equals("stopTimedEvent")) { for (Wecker w : wecker) if (w.was.equals(a[1])) w.tot = true; return leer(m.getReturnType()); }
                if (m.getName().equals("createTimer") && a.length == 5) {
                    final long d = ((Long) a[1]).longValue(); final Object r = a[3];
                    return attrappe(m.getReturnType(), new Antwort() { public Object auf(Method m2, Object[] a2) { if (m2.getName().equals("start")) stelle(d, r); return WEITER; } });
                }
                if (m.getName().equals("hashCode")) return 1;
                if (m.getName().equals("equals")) return p == a[0];
                if (m.getName().equals("toString")) return "attrappe " + c.getName();
                if (m.getReturnType().isInterface()) return attrappe(m.getReturnType(), null);
                return leer(m.getReturnType());
            }
        });
    }
    static void stelle(long in, Object was) { Wecker w = new Wecker(); w.um = jetzt + in; w.was = was; wecker.add(w); }
    static Field feld(Class<?> c, String n) throws Exception {
        for (; c != null; c = c.getSuperclass()) try { Field f = c.getDeclaredField(n); f.setAccessible(true); return f; } catch (NoSuchFieldException e) { }
        throw new NoSuchFieldException(n);
    }
    static void setze(Object o, String n, Object v) throws Exception { Field f = feld(o.getClass(), n); if (f.getType() == Boolean.TYPE) f.setBoolean(o, (Boolean) v); else U.putObject(o, U.objectFieldOffset(f), v); }
    @SuppressWarnings("unchecked") static <T> T roh(Class<T> c) throws Exception { return (T) U.allocateInstance(c); }

    static void laufe(long bis) throws Exception {
        while (true) {
            Wecker b = null;
            for (Wecker w : wecker) if (!w.tot && w.um <= bis && (b == null || w.um < b.um)) b = w;
            if (b == null) break;
            b.tot = true; jetzt = b.um;
            if (b.was instanceof Runnable) ((Runnable) b.was).run();
            else { EventGeneric e = new EventGeneric(); e.setReceiverEventId((Integer) b.was); tasten.gotEvent(e); }
        }
        jetzt = bis;
    }
    static final List<Runnable> warteschlange = Collections.synchronizedList(new ArrayList<Runnable>());
    static void leere() throws Exception { while (!warteschlange.isEmpty()) warteschlange.remove(0).run(); }

    static void taste(int z) { tasten.updateKey2(4, 50, z, 0, 1); }
    /** Ohne Angabe zu "doppelt" gilt hier doppelt=aus, damit "kurz" sofort wirkt. */
    static void konfig(String text) throws Exception {
        if (text.indexOf("doppelt=") < 0) text = text + "\ndoppelt=aus\n";
        FileOutputStream o = new FileOutputStream(new File(ordner, "golf-aid.conf")); o.write(text.getBytes(zeichensatz)); o.close();
        new File(ordner, "golf-aid.conf").setLastModified(System.currentTimeMillis() - 100000 + (konfigNr++) * 2000);
        lies();
    }
    static int konfigNr;
    static String zeichensatz = "UTF-8";
    static void lies() throws Exception { Method v = Class.forName("golfaid.Konfig").getDeclaredMethod("lies"); v.setAccessible(true); v.invoke(null); }

    static void tastenAufbau() throws Exception {
        wecker.clear(); jetzt = 0; vw.clear(); handy.clear();
        final KeyLockManager sperre = new KeyLockManager((de.vw.mib.log4mib.Logger) attrappe(de.vw.mib.log4mib.Logger.class, null));
        final Object bc = attrappe(org.osgi.framework.BundleContext.class, new Antwort() { public Object auf(Method m, Object[] a) {
            if (m.getName().equals("getServiceReferences")) return verbunden ? new org.osgi.framework.ServiceReference[] { (org.osgi.framework.ServiceReference) attrappe(org.osgi.framework.ServiceReference.class, null) } : null;
            if (m.getName().equals("getService")) return sprache;
            return WEITER; } });
        final Object dsi = attrappe(DSICarKombi.class, new Antwort() { public Object auf(Method m, Object[] a) {
            if (m.getName().equals("setNotification") && a.length == 2 && a[0] instanceof int[]) { tachoHoerer = (DSICarKombiListener) a[1]; tacho.add("angemeldet " + Arrays.toString((int[]) a[0]));
                new Thread() { public void run() { try { Thread.sleep(150); } catch (Exception e) { } moeglichkeiten(); } }.start(); return null; }
            if (m.getName().endsWith("MainSelection")) { DCMainItems i = (DCMainItems) a[0]; tacho.add(m.getName() + " nav=" + i.navigation + " medien=" + i.audioMedia); return null; }
            return WEITER; } });
        final Antwort dienstAntwort = new Antwort() { public Object auf(Method m, Object[] a) {
            String n = m.getName();
            if (n.equals("getKeyLockManager")) return sperre;
            if (n.equals("getBundleContext")) return bc;
            if (n.equals("getThreadSwitcher")) return attrappe(m.getReturnType(), new Antwort() { public Object auf(Method m2, Object[] a2) { if (m2.getName().equals("enqueue")) { warteschlange.add((Runnable) a2[0]); return null; } return WEITER; } });
            if (n.equals("getDsiProxy")) return attrappe(m.getReturnType(), new Antwort() { public Object auf(Method m2, Object[] a2) { if (m2.getName().equals("addServiceStateListener") && a2.length == 2) { ((de.vw.mib.asl.framework.api.dsiproxy.DSIServiceStateListener) a2[1]).registered("x", 0); return null; }
                return !m2.getName().equals("getService") ? WEITER : a2[1] == DSICarKombi.class ? dsi : attrappe((Class<?>) a2[1], null); } });
            return WEITER; } };
        SystemServices dienste = (SystemServices) attrappe(SystemServices.class, dienstAntwort);
        tasten = roh(AslTargetSystemKeyPanelHandling.class);
        setze(tasten, "services", dienste);
        SystemLogger sl = roh(SystemLogger.class); setze(sl, "logger", attrappe(feld(SystemLogger.class, "logger").getType(), null)); setze(tasten, "keyPanelLogger", sl);
        setze(tasten, "longpressedTriggered", new IntIntOptHashMap()); setze(tasten, "standardShortPressReleaseEventDisabled", new IntIntOptHashMap());
        SystemKeyUtil sku = roh(SystemKeyUtil.class);
        de.vw.mib.log4mib.Logger lg = (de.vw.mib.log4mib.Logger) attrappe(de.vw.mib.log4mib.Logger.class, null);
        HardKeyReader hr = new HardKeyReader(new int[] { -3, 1, 50, 1, 4, 1, 99, -1, 1000, 3000 }, lg);
        IntIntOptHashMap a = new IntIntOptHashMap(117), b = new IntIntOptHashMap(117); hr.installAllTimingValues(a, b);
        setze(sku, "longpressTimes", a); setze(sku, "ultraLongPressTimes", b); setze(sku, "hardKeyReader", hr); setze(sku, "logger", lg);
        setze(sku, "mapKeyId2Listeners", new IntObjectMultimap()); setze(sku, "mapKeyboardId2Listeners", new IntObjectMultimap()); setze(sku, "mapKeyIdWithKeyboardId2Listeners", new IntObjectMultimap());
        SystemKeyUtil.setSystemKeyUtil(sku);
        // echte Android-Auto-Klassen
        AndroidAutoTarget ziel = roh(AndroidAutoTarget.class);
        setze(ziel, "dsiAndroidAuto2", attrappe(DSIAndroidAuto2.class, new Antwort() { public Object auf(Method m, Object[] x) { if (m.getName().equals("postButtonEvent")) handy.add(x[0] + "/" + x[1]); return WEITER; } }));
        setze(ziel, "logger", attrappe(feld(ziel.getClass(), "logger").getType(), null));
        eigen = new AndroidAutoGlobalProperties();
        StartupHandler sh = roh(StartupHandler.class); setze(sh, "target", ziel);
        for (Field f : StartupHandler.class.getDeclaredFields()) if (f.getType() == Boolean.TYPE) { f.setAccessible(true); f.setBoolean(sh, true); }
        setze(ziel, "startupHandler", sh);
        sprache = roh(SpeechHandler.class); sprache.target = ziel; sprache.startupHandler = sh; setze(sprache, "properties", eigen);
        setze(sprache, "sdsAdmin", attrappe(de.vw.mib.dialogactivation.SpeechDialogActivationAdmin.class, new Antwort() { public Object auf(Method m, Object[] x) {
            if (m.getName().equals("readActivationState")) warteschlange.add(new Runnable() { public void run() { sprache.resultReadActivationState(de.vw.mib.dialogactivation.ActivationState.INACTIVE); } }); return WEITER; } }));
        KeyHandler kh = roh(KeyHandler.class); setze(kh, "target", ziel); setze(kh, "properties", eigen); setze(kh, "startupHandler", sh); setze(kh, "speechHandler", sprache);
        sku.addKeyListener(0, 15, kh);
        sku.addKeyListener(0, 15, new DoublePressKeyAdapter((de.vw.mib.asl.framework.api.framework.Services) attrappe(de.vw.mib.asl.framework.api.framework.Services.class, null)) {
            public void onSinglePressed(int n) { vw.add("VW gedrückt"); } public void onDoublePressed(int n) { vw.add("VW doppelt"); }
            public void onSingleReleased(int n) { vw.add("VW los"); } public void onLongPressed(int n) { vw.add("VW lang"); } });
        sku.addKeyListener(0, 21, new KeyAdapter() { public void onPressed(int n) { vw.add("Mute gedrückt"); } public void onReleased(int n) { vw.add("Mute los"); } });
        setze(tasten, "keyLockService", new KeyLockServiceFactory().createKeyLockService(dienste, sku));
        // Die sieben Sperrbausteine sind echt, melden hier ohne laufendes System aber "gesperrt".
        letzteSperre = sperre;
        if (!gesperrt) entsperre();
    }
    static void moeglichkeiten() {
        CarViewOption ja = new CarViewOption(2, 0), nein = new CarViewOption(0, 1);
        try {
            DCViewOptions v = roh(DCViewOptions.class);
            for (Field f : DCViewOptions.class.getDeclaredFields()) if (f.getType() == CarViewOption.class) { f.setAccessible(true); f.set(v, f.getName().equals("display3MainSelection") && tachoKann ? ja : nein); }
            tachoHoerer.updateDCViewOptions(v, 1);
            if (meldet != null) tachoHoerer.updateDCDisplay3MainSelection(meldet, 1);
        } catch (Exception e) { e.printStackTrace(); }
    }
    static DCMainItems meldet;
    static KeyLockManager letzteSperre;
    static void entsperre() throws Exception { for (Field f : KeyLockManager.class.getDeclaredFields()) { f.setAccessible(true); Object x = f.get(letzteSperre); if (x instanceof Collection && f.getName().toLowerCase().contains("component")) ((Collection<?>) x).clear(); } }
    static void tachoVergessen() throws Exception { Field f = feld(Class.forName("golfaid.Tacho"), "einzig"); f.set(null, null); }
    static String log() throws Exception { File f = new File(System.getProperty("golfaid.log")); byte[] b = new byte[(int) f.length()]; DataInputStream d = new DataInputStream(new FileInputStream(f)); d.readFully(b); d.close(); return new String(b, "UTF-8"); }

    static void druck(int ms) throws Exception { taste(1); laufe(jetzt + ms); taste(0); laufe(jetzt + 6000); leere(); }

    static void teilB() throws Exception {
        System.out.println("B  Sprachtaste");
        verbunden = true;
        konfig("kurz=playpause\n"); gesperrt = true; tastenAufbau(); druck(200);
        pruefe("Tasten gesperrt (Hochfahren, Valet ...): nichts passiert " + handy + vw, handy.isEmpty() && vw.isEmpty());
        entsperre(); handy.clear(); vw.clear(); konfig("lang=lyrics\n");
        tasten.updateGesture2(13, 4, 0, false, 0, 0, 0, 0, 0, 0); taste(1); tasten.updateGesture2(13, 3, 0, false, 0, 0, 0, 0, 0, 0); laufe(jetzt + 1500); taste(0); laufe(jetzt + 6000); leere();
        pruefe("gesperrter Druck, sp\u00e4ter verlorenes Dr\u00fccken und lang: VW-Weg startet nichts " + handy + vw, handy.isEmpty() && vw.isEmpty());
        gesperrt = false;
        konfig("aktiv=0\n"); tastenAufbau();
        taste(1); laufe(200); taste(0); laufe(6000);
        pruefe("Gegenprobe aktiv=0: Werksverhalten, VW-Sprache bekommt den Druck " + vw, vw.contains("VW gedrückt") && vw.contains("VW los"));
        vw.clear(); druck(1500);
        pruefe("Gegenprobe aktiv=0, lang: Assistent startet wie ab Werk " + handy, handy.contains("84/0"));

        konfig("\uFEFFkurz=playpause   # Kommentar\r\nlang=gemini\r\n"); tastenAufbau(); druck(200);
        pruefe("kurz=playpause sendet 85 gedrückt/los " + handy, handy.toString().equals("[85/0, 85/1]"));
        pruefe("kurz: VW-Sprache erfährt nichts " + vw, vw.isEmpty());
        handy.clear(); druck(1500);
        pruefe("lang=gemini sendet genau einmal 84 " + handy, handy.toString().equals("[84/0, 84/1]"));
        pruefe("lang: VW-Sprache erfährt nichts " + vw, vw.isEmpty());
        pruefe("lang: Merker von VW steht wieder auf aus", !eigen.isPTTPressedToStartGALSpeech());
        handy.clear(); druck(5000);
        pruefe("sehr lang (5 s) löst nur einmal aus " + handy + vw, handy.size() == 2 && vw.isEmpty());

        eigen.setGALSpeechActive(true); handy.clear(); druck(200);
        pruefe("Assistent läuft: kurzer Druck beendet ihn statt Aktion " + handy, handy.toString().equals("[84/0, 84/1]"));
        eigen.setGALSpeechActive(false);

        handy.clear(); taste(1); laufe(jetzt + 600); taste(3); laufe(jetzt + 200); taste(0); laufe(jetzt + 6000); leere();
        pruefe("Steuergerät meldet 'lang' selbst: nur lang, kein zusätzliches kurz " + handy, handy.toString().equals("[84/0, 84/1]"));
        handy.clear(); taste(1); laufe(jetzt + 100); tasten.updateGesture2(13, 4, 0, false, 0, 0, 0, 0, 0, 0); taste(0); laufe(jetzt + 200); tasten.updateGesture2(13, 3, 0, false, 0, 0, 0, 0, 0, 0); laufe(jetzt + 6000);
        handy.clear(); druck(200);
        pruefe("nach verlorenem Loslassen (Finger auf Bildschirm) geht der nächste Druck normal " + handy, handy.toString().equals("[85/0, 85/1]"));

        verbunden = false; handy.clear(); vw.clear(); druck(200); druck(1500);
        pruefe("ohne Android Auto: nichts gesendet, VW-Sprache startet trotzdem nicht " + handy + vw, handy.isEmpty() && vw.isEmpty());
        verbunden = true;

        tasten.updateKey2(4, 57, 1, 0, 1); laufe(jetzt + 100); tasten.updateKey2(4, 57, 0, 0, 1); laufe(jetzt + 6000);
        pruefe("andere Taste (Mute 57) kommt unverändert an " + vw, vw.toString().equals("[Mute gedrückt, Mute los]"));

        handy.clear(); taste(1); laufe(jetzt + 100); taste(1); laufe(jetzt + 100); taste(0); laufe(jetzt + 6000); leere();
        pruefe("Gedr\u00fcckt zweimal gemeldet: Aktion nur einmal " + handy, handy.toString().equals("[85/0, 85/1]"));
        handy.clear(); vw.clear(); konfig("aktiv=0\n"); taste(1); laufe(jetzt + 100); konfig("kurz=playpause\nlang=gemini\n"); taste(0); laufe(jetzt + 6000); leere();
        pruefe("Einstellung w\u00e4hrend des Drucks ge\u00e4ndert: VW bekommt Dr\u00fccken und Loslassen, wir nichts " + vw + handy, vw.contains("VW gedr\u00fcckt") && vw.contains("VW los") && handy.isEmpty());
        zeichensatz = "windows-1252"; konfig("# \u00c4nderung mit altem Editor\nkurz=weiter\n"); zeichensatz = "UTF-8"; handy.clear(); druck(200);
        pruefe("als ANSI gespeicherte Belegung wird gelesen " + handy, handy.toString().equals("[87/0, 87/1]"));

        konfig("kurz=weiter\nlang=zurueck\ndoppelt=gemini\ndoppelt_ms=250\n"); tastenAufbau();
        taste(1); laufe(jetzt + 80); taste(0); Thread.sleep(50); leere();
        pruefe("doppelt eingerichtet: kurz wartet noch " + handy, handy.isEmpty());
        Thread.sleep(400); leere();
        pruefe("... und kommt nach der Frist: 87 " + handy, handy.toString().equals("[87/0, 87/1]"));
        handy.clear(); taste(1); laufe(jetzt + 80); taste(0); Thread.sleep(60); taste(1); laufe(jetzt + 80); taste(0); Thread.sleep(500); leere(); leere();
        pruefe("doppelt = nur Gemini " + handy, handy.toString().equals("[84/0, 84/1]"));
        handy.clear(); druck(1500);
        pruefe("lang=zurueck sendet 88 " + handy, handy.toString().equals("[88/0, 88/1]"));

        konfig("kurz=tacho\n"); tachoKann = true; tastenAufbau(); tachoVergessen(); tacho.clear();
        druck(200); Thread.sleep(2400); leere();
        pruefe("Tacho kann es, meldet aber keinen Reiter: erster Druck -> Medien " + tacho, tacho.toString().contains("setDCDisplay3MainSelection nav=false medien=true"));
        DCMainItems m = new DCMainItems(); m.audioMedia = true; tachoHoerer.updateDCDisplay3MainSelection(m, 1);
        tachoVergessen(); meldet = m; tacho.clear(); druck(200); Thread.sleep(500); leere();
        pruefe("Tacho steht beim ersten Druck schon auf Medien -> Navigation " + tacho, tacho.toString().contains("nav=true medien=false")); meldet = null;
        tacho.clear(); druck(200); leere();
        pruefe("Tacho steht auf Medien -> Navigation " + tacho, tacho.toString().equals("[setDCDisplay3MainSelection nav=true medien=false]"));
        m = new DCMainItems(); m.tripScreen = true; tachoHoerer.updateDCDisplay3MainSelection(m, 1); tacho.clear(); druck(200); leere();
        pruefe("Tacho steht auf Fahrdaten -> Medien " + tacho, tacho.toString().equals("[setDCDisplay3MainSelection nav=false medien=true]"));

        // Vorgaben aus dem Programm (Zeile ist nur ein Kommentar, keine Taste ist belegt)
        konfig("# doppelt= fehlt\n"); handy.clear(); vw.clear(); tacho.clear();
        taste(1); laufe(jetzt + 80); taste(0); Thread.sleep(700); leere();
        pruefe("Vorgabe kurz = Wiedergabe/Pause, Tacho bleibt " + handy + tacho, handy.toString().equals("[85/0, 85/1]") && tacho.isEmpty());
        handy.clear(); taste(1); laufe(jetzt + 80); taste(0); Thread.sleep(60); taste(1); laufe(jetzt + 80); taste(0); Thread.sleep(700); leere(); leere();
        pruefe("Vorgabe doppelt = genau ein Reiterwechsel, Musik läuft weiter " + handy + tacho, handy.isEmpty() && tacho.size() == 1 && tacho.get(0).startsWith("setDCDisplay3MainSelection"));
        handy.clear(); tacho.clear(); druck(1500); Thread.sleep(500); leere();
        pruefe("Vorgabe lang = Lyrics, sonst nichts " + handy + tacho + vw, handy.isEmpty() && tacho.isEmpty() && vw.isEmpty() && log().contains("Sprachtaste lang -> lyrics"));
        for (String feld : new String[] { "gewaehlt", "wahl" }) {       // wie frisch gestartet, sonst gilt die Wahl für die folgenden Fälle
            java.lang.reflect.Field f = Class.forName("golfaid.Lyrics").getDeclaredField(feld); f.setAccessible(true); f.setBoolean(null, false);
        }

        tachoKann = false; konfig("kurz=tacho\n"); tachoVergessen(); tacho.clear(); druck(200); Thread.sleep(500); leere();
        pruefe("Tacho kann es nicht: nichts gesendet " + tacho, tacho.size() == 1 && tacho.get(0).startsWith("angemeldet"));
        pruefe("... und der Grund steht im Protokoll", log().contains("Display 3 Hauptauswahl laut AID: Zustand 0, Grund 1 = geht nicht"));
        konfig("kurz=tacho\nfenster_id=59\n"); druck(200); leere(); Thread.sleep(700);
        pruefe("Ersatz im Kartenfenster: dc 70 59, dann sc 4 70", log().contains("DMDT dc 70 59\nDMDT sc 4 70"));
        druck(200); leere(); Thread.sleep(700);
        pruefe("... und zurück zur Karte (33, weil hier kein Player läuft)", log().contains("DMDT dc 70 33\nDMDT sc 4 70"));

        new File(ordner, "dmdt_kaputt").createNewFile(); druck(200); leere(); Thread.sleep(700); new File(ordner, "dmdt_kaputt").delete();
        pruefe("dmdt meldet Fehler: Stand bleibt, kein falsches 'zeigt jetzt'", log().trim().endsWith("Kartenfenster: Wechsel fehlgeschlagen, Stand bleibt"));
        new File(ordner, "dmdt_haengt").createNewFile(); druck(200); leere(); Thread.sleep(7200); new File(ordner, "dmdt_haengt").delete();
        pruefe("dmdt h\u00e4ngt: nach 6 s wird nicht l\u00e4nger gewartet", log().contains("dauert \u00fcber 6 s"));
        druck(200); leere(); Thread.sleep(700);
        pruefe("... und der n\u00e4chste Druck geht sicher zur Karte zur\u00fcck", log().trim().endsWith("Kartenfenster zeigt jetzt die Karte"));
        druck(200); leere(); Thread.sleep(700);
        verbunden = false; Method we = Class.forName("golfaid.Fenster").getDeclaredMethod("wechsle"); we.setAccessible(true); we.invoke(null); Thread.sleep(700); verbunden = true;
        pruefe("Android Auto war weg: Merker zur\u00fcckgesetzt, n\u00e4chster Druck schaltet hin statt zur\u00fcck", log().trim().endsWith("Kartenfenster zeigt jetzt das andere Fenster"));

        konfig("kurz=skript:/fs/sda0/../etc/x.sh\n"); druck(200);
        pruefe("Skriptpfad mit .. wird abgelehnt", log().contains("Skript nicht erlaubt: /fs/sda0/../etc/x.sh"));

        konfig("kurz=playpause\n"); new File(ordner, "aus").createNewFile(); lies(); handy.clear(); vw.clear(); druck(200);
        pruefe("Not-Aus-Datei: Verhalten wie ab Werk " + vw, vw.contains("VW gedrückt") && handy.isEmpty());
        new File(ordner, "aus").delete(); new File(ordner, "karte").delete(); lies(); vw.clear(); druck(200);
        pruefe("Karte gezogen: Not-Aus gilt weiter " + vw, vw.contains("VW gedr\u00fcckt"));
        new File(ordner, "karte").mkdir(); lies(); vw.clear(); druck(200);
        pruefe("Karte steckt ohne Not-Aus-Datei: Tastenfilter wieder aktiv " + vw + handy, vw.isEmpty() && handy.contains("85/0")); konfig("kurz=playpause\n");
    }

    static void teilC() throws Exception {
        System.out.println("C  Lyrics im Tacho");
        konfig("lang=lyrics\nlyrics_ordner=" + ordner + "/lyrics\nlyrics_zeichen=30\n");
        final AndroidAutoTarget ziel = sprache.target;
        // echte Anzeigeklasse ohne Fahrzeugbus
        final CurrentStationInfo csi = roh(CurrentStationInfo.class);
        final TrackData[] letzter = new TrackData[1];
        CurrentStationInfo_Status s = new CurrentStationInfo_Status();
        new File(ordner, "lyrics").mkdirs();
        FileOutputStream o = new FileOutputStream(new File(new File(ordner, "lyrics"), "die_probe-zaehlen.lrc"));
        o.write("[ti:x]\n[00:00.00]Erste Zeile\n[00:02.00]Zweite Zeile mit ganz viel Text, der umbrochen werden muss\n[00:04.50]\n[00:06.00]Schluss \u00fc\n".getBytes("UTF-8")); o.close();
        Class<?> ly = Class.forName("golfaid.Lyrics");
        Method an0 = ly.getDeclaredMethod("an"); an0.setAccessible(true);
        ruf(ziel, new TrackData("Vorher", 200, "A", "Wer", "", ""));      // Lied kommt vor dem ersten Lesen der Einstellungen
        boolean vorher = (Boolean) an0.invoke(null);
        konfig("lyrics_start=an\nlyrics_ordner=" + ordner + "/lyrics\nlyrics_zeichen=30\n");
        pruefe("lyrics_start=an wirkt auch, wenn das erste Lied schneller war als die Einstellungen", !vorher && (Boolean) an0.invoke(null));
        konfig("lang=lyrics\nlyrics_ordner=" + ordner + "/lyrics\nlyrics_zeichen=30\n");
        Method anw = ly.getMethod("anwenden", CurrentStationInfo_Status.class), um = ly.getMethod("umschalten"), an = ly.getDeclaredMethod("an"); an.setAccessible(true);

        // Handy-Weg über die echte Methode im AndroidAutoTarget
        setze(ziel, "lastTrackKey", null);
        ruf(ziel, new TrackData("Titel", 200, "Echtes Album", "K\u00fcnstler", "", ""));
        String k0 = (String) feld(AndroidAutoTarget.class, "lastTrackKey").get(ziel);
        TrackData t = new TrackData("Titel", 200, "\u266A Erste Textzeile", "K\u00fcnstler", "", "");
        ruf(ziel, t);
        pruefe("Zeile vom Handy: Album-Feld bekommt das echte Album zur\u00fcck (" + t.album + ")", "Echtes Album".equals(t.album));
        pruefe("Wechsel vom echten Album zur ersten Textzeile: gleiches Lied, Cover bleibt g\u00fcltig", k0.equals(feld(AndroidAutoTarget.class, "lastTrackKey").get(ziel)));
        String k1 = (String) feld(AndroidAutoTarget.class, "lastTrackKey").get(ziel);
        ruf(ziel, new TrackData("Titel", 200, "\u266A Zweite Textzeile", "K\u00fcnstler", "", ""));
        pruefe("nächste Textzeile: Liedschlüssel unverändert, Cover bleibt gültig", k1.equals(feld(AndroidAutoTarget.class, "lastTrackKey").get(ziel)));
        s.secondaryInformation.setContent("K\u00fcnstler"); anw.invoke(null, s);
        pruefe("Lyrics aus: Interpret bleibt stehen (" + s.secondaryInformation + ")", s.secondaryInformation.toString().equals("K\u00fcnstler"));
        um.invoke(null); anw.invoke(null, s);
        pruefe("Lyrics an: Zeile im zweiten Feld (" + s.secondaryInformation + ")", s.secondaryInformation.toString().equals("Zweite Textzeile"));
        ruf(ziel, new TrackData("Titel", 200, "Echtes Album", "K\u00fcnstler", "", ""));
        s.secondaryInformation.setContent("K\u00fcnstler"); anw.invoke(null, s);
        pruefe("Handy-App beendet: normale Anzeige kommt zurück", s.secondaryInformation.toString().equals("K\u00fcnstler"));

        // Datei-Weg mit Takt aus der Abspielzeit
        ruf(ziel, new TrackData("Z\u00e4hlen \u2022 Lossless", 200, "A", "Die Probe", "", ""));
        long t0 = System.currentTimeMillis();
        ziel.dsiAndroidAuto2UpdatePlaybackState(new PlaybackInfo(1, 0, 0, "Spotify"), 1);
        ziel.dsiAndroidAuto2UpdatePlayposition(0, 1);
        List<String> folge = new ArrayList<String>(); List<Long> zeiten = new ArrayList<Long>();
        int gemeldet = 0;
        while (System.currentTimeMillis() - t0 < 6600) {
            long ms = System.currentTimeMillis() - t0;
            if (ms / 1000 > gemeldet) { gemeldet++; ziel.dsiAndroidAuto2UpdatePlayposition(gemeldet * 1000, 1); }
            s.secondaryInformation.setContent("Die Probe"); anw.invoke(null, s);
            String z = s.secondaryInformation.toString();
            if (folge.isEmpty() || !folge.get(folge.size() - 1).equals(z)) { folge.add(z); zeiten.add(ms); }
            Thread.sleep(20);
        }
        System.out.println("          Folge " + folge + " bei " + zeiten + " ms");
        pruefe("Datei gefunden trotz Umlaut und ' \u2022 Lossless'", folge.contains("Erste Zeile"));
        pruefe("lange Zeile auf h\u00f6chstens 30 Zeichen geteilt", folge.contains("Zweite Zeile mit ganz viel") && folge.contains("Text, der umbrochen werden"));
        int i2 = folge.indexOf("Zweite Zeile mit ganz viel"), i4 = folge.indexOf("Schluss \u00fc");
        pruefe("Zeilen kommen zur richtigen Zeit (2,0 s und 6,0 s, Abweichung unter 0,15 s)", i2 > 0 && Math.abs(zeiten.get(i2) - 2000) < 150 && i4 > 0 && Math.abs(zeiten.get(i4) - 6000) < 150);
        pruefe("Pause im Text zeigt das Notenzeichen", folge.contains("\u266A"));
        // Handy-App liefert eine Zeile und verschwindet mitten im Lied: Die Datei muss weiterlaufen
        ruf(ziel, new TrackData("Z\u00e4hlen", 200, "\u266A vom Handy", "Die Probe", "", ""));
        ziel.dsiAndroidAuto2UpdatePlayposition(1000, 1); Thread.sleep(1200);
        ruf(ziel, new TrackData("Z\u00e4hlen", 200, "A", "Die Probe", "", "")); Thread.sleep(150);
        Field takt = feld(ly, "takt");
        pruefe("Handy-App mitten im Lied beendet: Takt f\u00fcr die Datei l\u00e4uft wieder", takt.get(null) != null);
        ziel.dsiAndroidAuto2UpdatePlaybackState(new PlaybackInfo(2, 0, 0, "Spotify"), 1);
        ziel.dsiAndroidAuto2UpdatePlayposition(2000, 1); Thread.sleep(700); anw.invoke(null, s);
        pruefe("Pause gedr\u00fcckt und zur\u00fcckgespult: Zeile bleibt stehen (" + s.secondaryInformation + ")", s.secondaryInformation.toString().equals("Zweite Zeile mit ganz viel"));

        // Datei zu einer anderen Fassung des Liedes
        FileOutputStream o2 = new FileOutputStream(new File(new File(ordner, "lyrics"), "die_probe-lang.lrc")); o2.write("[length:03:20]\n[00:00.00]Falsche Fassung\n".getBytes("UTF-8")); o2.close();
        ruf(ziel, new TrackData("Lang", 300, "A", "Die Probe", "", "")); ziel.dsiAndroidAuto2UpdatePlayposition(1000, 1); Thread.sleep(300);
        s.secondaryInformation.setContent("Die Probe"); anw.invoke(null, s);
        pruefe("Text einer anderen Fassung (200 statt 300 s) wird nicht gezeigt", s.secondaryInformation.toString().equals("Die Probe"));
        ruf(ziel, new TrackData("Weg", 1, "A", "X", "", "")); ruf(ziel, new TrackData("Lang", 200000, "A", "Die Probe", "", "")); ziel.dsiAndroidAuto2UpdatePlayposition(1000, 1); Thread.sleep(300); anw.invoke(null, s);
        pruefe("passende Fassung, L\u00e4nge in Millisekunden: wird gezeigt", s.secondaryInformation.toString().equals("Falsche Fassung"));
        // Einheit Sekunden
        ruf(ziel, new TrackData("Anderes", 200, "A", "X", "", "")); ruf(ziel, new TrackData("Z\u00e4hlen", 200, "A", "Die Probe", "", ""));
        ziel.dsiAndroidAuto2UpdatePlaybackState(new PlaybackInfo(1, 0, 0, "Spotify"), 1);
        for (int k = 0; k < 5; k++) { ziel.dsiAndroidAuto2UpdatePlayposition(k, 1); Thread.sleep(1000); }
        anw.invoke(null, s);
        pruefe("Position in Sekunden wird erkannt (" + s.secondaryInformation + ")", folge.contains(s.secondaryInformation.toString()) && !s.secondaryInformation.toString().equals("Erste Zeile"));

        ziel.dsiAndroidAuto2UpdatePlayposition(232, 1); Object sek = feld(ly, "sekunden").get(null);
        pruefe("Vorspulen um 228 s: Einheit bleibt Sekunden", Boolean.TRUE.equals(sek));

        // Einbau in CurrentStationInfo und DedicatedAudioControl
        pruefe("CurrentStationInfo: Kennungen wie Firmware P4174", Arrays.toString((int[]) feld(CurrentStationInfo.class, "SMARTPHONE_INTEGRATION_LISTENER_IDS").get(null)).contains("2910018"));
        DedicatedAudioControl dac = roh(DedicatedAudioControl.class);
        final List<Integer> antwort = new ArrayList<Integer>();
        final int[] quelle = { 6 };
        dacAufbau(dac, antwort, quelle);
        DedicatedAudioControl_StartResult sr = new DedicatedAudioControl_StartResult(); sr.controlType = 1;
        Method st = DedicatedAudioControl.class.getDeclaredMethod("startDedicatedAudioControl", DedicatedAudioControl_StartResult.class); st.setAccessible(true);
        pruefe("hochrunter=aus: Antwort wie ab Werk (1 = nicht unterst\u00fctzt)", ((Integer) st.invoke(dac, sr)).intValue() == 1 && antwort.isEmpty());
        konfig("hochrunter=lyrics\nlyrics_ordner=" + ordner + "/lyrics\n");
        boolean vor = (Boolean) an.invoke(null);
        int r = (Integer) st.invoke(dac, sr);
        pruefe("hochrunter=lyrics: schaltet um und antwortet dem Tacho mit ok " + antwort, r == 0 && antwort.toString().equals("[0]") && vor != (Boolean) an.invoke(null));
        konfig("hochrunter=titel\n"); handy.clear(); antwort.clear(); sr.controlType = 2; r = (Integer) st.invoke(dac, sr);
        pruefe("hochrunter=titel: zur\u00fcck sendet 88 " + handy, r == 0 && handy.toString().equals("[88/0, 88/1]"));
        // echte Methode der Anzeigeklasse: Verbindungstyp 3 = Android Auto
        for (Class<?> c = CurrentStationInfo.class.getSuperclass(); c != null; c = c.getSuperclass()) for (Field f : c.getDeclaredFields())
            if (f.getType().isInterface() && !Modifier.isStatic(f.getModifiers())) { f.setAccessible(true); f.set(csi, attrappe(f.getType(), tief(antwort, quelle))); }
        konfig("lyrics_ordner=" + ordner + "/lyrics\n");
        if (!(Boolean) an.invoke(null)) um.invoke(null);
        ruf(ziel, new TrackData("Titel", 200, "\u266A Zeile im Bus", "K\u00fcnstler", "", ""));
        Method ml = CurrentStationInfo.class.getDeclaredMethod("setStationInfoForMirrorLink", CurrentStationInfo_Status.class); ml.setAccessible(true);
        CurrentStationInfo_Status s2 = new CurrentStationInfo_Status(); ml.invoke(csi, s2);
        pruefe("CurrentStationInfo.setStationInfoForMirrorLink f\u00fcllt das Feld f\u00fcrs AID (" + s2.secondaryInformation + ", Typ " + s2.si_Type + ")", s2.secondaryInformation.toString().equals("Zeile im Bus") && s2.si_Type == 73);
        verbindung[0] = 1; s2 = new CurrentStationInfo_Status(); ml.invoke(csi, s2); verbindung[0] = 3;
        pruefe("MirrorLink statt Android Auto: Anzeige unver\u00e4ndert (" + s2.primaryInformation + ")", s2.primaryInformation.toString().startsWith("MirrorLink") && s2.secondaryInformation.toString().length() == 0);
        quelle[0] = 2; handy.clear(); vor = (Boolean) an.invoke(null);
        try { st.invoke(dac, sr); } catch (InvocationTargetException e) { }
        pruefe("andere Tonquelle (USB/Bluetooth): unser Teil h\u00e4lt sich raus", handy.isEmpty() && vor == (Boolean) an.invoke(null));
    }
    /** Nur die Listenaktualisierung am Ende braucht das volle System, alles davor ist echt. */
    static void ruf(AndroidAutoTarget z, TrackData t) { try { z.dsiAndroidAuto2UpdateNowPlayingData(t, 1); } catch (Throwable e) { if (!erwartet) { erwartet = true; System.out.println("          (Listenverwaltung fehlt hier erwartungsgem\u00e4\u00df: " + e + ")"); } } }
    static boolean erwartet;
    static final int[] verbindung = { 3 };

    static void dacAufbau(final DedicatedAudioControl dac, final List<Integer> antwort, final int[] quelle) throws Exception {
        Class<?> api = Class.forName("de.vw.mib.bap.mqbab2.common.api.APIFactory");
        for (Field f : api.getDeclaredFields()) if (f.getType().isInterface() && !f.getName().equals("INSTANCE")) { f.setAccessible(true); f.set(null, attrappe(f.getType(), tief(antwort, quelle))); }
        Class<?> c = dac.getClass().getSuperclass();
        for (; c != null; c = c.getSuperclass()) for (Field f : c.getDeclaredFields()) if (f.getType().isInterface() && !Modifier.isStatic(f.getModifiers())) {
            f.setAccessible(true);
            f.set(dac, attrappe(f.getType(), tief(antwort, quelle)));
        }
    }
    static Antwort tief(final List<Integer> antwort, final int[] quelle) { return new Antwort() { public Object auf(Method m, Object[] a) throws Throwable {
        if (m.getName().equals("getCurrentAudioComponent")) return quelle[0];
        if (m.getName().equals("getSmarphoneIntegrationActiveConnectionType")) return verbindung[0];
        if (m.getName().equals("dequeueBAPEntity")) return new DedicatedAudioControl_Result();
        if (m.getName().equals("result")) { antwort.add(((DedicatedAudioControl_Result) a[0]).dedicatedAudioControlResult); return null; }
        if (m.getReturnType().isInterface()) return attrappe(m.getReturnType(), this);
        return WEITER; } }; }

    static void teilD(String jar) throws Exception {
        System.out.println("D  Laden und Pr\u00fcfen aller Klassen (-Xverify:all)");
        java.util.zip.ZipFile z = new java.util.zip.ZipFile(jar); int n = 0, f = 0;
        for (Enumeration<? extends java.util.zip.ZipEntry> e = z.entries(); e.hasMoreElements();) {
            String k = e.nextElement().getName(); if (!k.endsWith(".class")) continue;
            try { Class<?> c = Class.forName(k.substring(0, k.length() - 6).replace('/', '.'), false, Pruefung.class.getClassLoader()); c.getDeclaredMethods(); U.ensureClassInitialized(c); n++; }
            catch (ExceptionInInitializerError x) { n++; }
            catch (NoClassDefFoundError x) { if (String.valueOf(x.getMessage()).startsWith("Could not init")) n++; else { f++; System.out.println("  FEHLER " + k + " " + x); } }
            catch (LinkageError x) { f++; System.out.println("  FEHLER " + k + " " + x); }
        }
        pruefe(n + " Klassen geladen und gepr\u00fcft, Fehler: " + f, f == 0 && n > 20);
    }

    public static void main(String[] a) throws Exception {
        Field uf = sun.misc.Unsafe.class.getDeclaredField("theUnsafe"); uf.setAccessible(true); U = (sun.misc.Unsafe) uf.get(null);
        ordner = new File(a[1]);
        teilD(a[0]);
        teilB();
        if (a[2].equals("2")) teilC();
        System.out.println("ERGEBNIS Stufe " + a[2] + ": " + gut + " bestanden, " + schlecht + " Fehler");
        System.exit(schlecht == 0 ? 0 : 1);
    }
}
