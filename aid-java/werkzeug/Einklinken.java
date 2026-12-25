import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/**
 * Baut die Aufrufe der eigenen Klassen in vorhandene Klassen ein, ohne sie neu zu übersetzen. Alles andere
 * bleibt Bytecode für Bytecode gleich. Jeder Aufruf steht in try/catch(Throwable), ein Fehler bleibt folgenlos.
 *
 *   java Einklinken <base.jar> <VCAndroidAutoMusic.jar> <ziel-ordner> <1|2>
 */
public final class Einklinken implements Opcodes {
    static final String FABRIK = "de/vw/mib/asl/internal/system/keypanel/lock/KeyLockServiceFactory";
    static final String AAT = "de/vw/mib/asl/internal/androidauto/target/AndroidAutoTarget";
    static final String CSI = "de/vw/mib/bap/mqbab2/audiosd/functions/CurrentStationInfo";
    static final String DAC = "de/vw/mib/bap/mqbab2/audiosd/functions/DedicatedAudioControl";
    static final String STATUS = "de/vw/mib/bap/mqbab2/generated/audiosd/serializer/CurrentStationInfo_Status";
    static final String START = "de/vw/mib/bap/mqbab2/generated/audiosd/serializer/DedicatedAudioControl_StartResult";

    public static void main(String[] a) throws Exception {
        Path ziel = Paths.get(a[2]);
        boolean lyrics = a[3].equals("2");
        schreibe(ziel, tasten(lies(a[0], FABRIK)));
        if (!lyrics) return;
        schreibe(ziel, handy(lies(a[1], AAT)));
        schreibe(ziel, anzeige(lies(a[1], CSI)));
        schreibe(ziel, befehle(lies(a[0], DAC)));
    }

    /** createKeyLockService: vor dem return durch golfaid.Start.huelle schicken. */
    static ClassNode tasten(ClassNode c) {
        MethodNode m = methode(c, "createKeyLockService", null);
        int n = 0;
        for (AbstractInsnNode i : m.instructions.toArray()) {
            if (i.getOpcode() != ARETURN) continue;
            int merk = m.maxLocals++;
            LabelNode von = new LabelNode(), bis = new LabelNode(), fang = new LabelNode(), ende = new LabelNode();
            InsnList l = new InsnList();
            l.add(new VarInsnNode(ASTORE, merk));
            l.add(von);
            l.add(new VarInsnNode(ALOAD, merk));
            l.add(new VarInsnNode(ALOAD, 1));
            l.add(new MethodInsnNode(INVOKESTATIC, "golfaid/Start", "huelle",
                    "(Lde/vw/mib/asl/internal/system/keypanel/lock/KeyLockService;Lde/vw/mib/asl/internal/system/SystemServices;)"
                    + "Lde/vw/mib/asl/internal/system/keypanel/lock/KeyLockService;", false));
            l.add(new VarInsnNode(ASTORE, merk));
            l.add(bis);
            l.add(new JumpInsnNode(GOTO, ende));
            l.add(fang);
            l.add(new InsnNode(POP));
            l.add(ende);
            l.add(new VarInsnNode(ALOAD, merk));
            m.instructions.insertBefore(i, l);
            m.tryCatchBlocks.add(new TryCatchBlockNode(von, bis, fang, "java/lang/Throwable"));
            m.maxStack = Math.max(m.maxStack, 2);
            n++;
        }
        genau(n, 1, "Rückgabe in createKeyLockService");
        return c;
    }

    static ClassNode handy(ClassNode c) {
        vorn(methode(c, "dsiAndroidAuto2UpdateNowPlayingData", null), "lied", "(Lorg/dsi/ifc/androidauto2/TrackData;I)V", ALOAD);
        vorn(methode(c, "dsiAndroidAuto2UpdatePlaybackState", null), "zustand", "(Lorg/dsi/ifc/androidauto2/PlaybackInfo;I)V", ALOAD);
        vorn(methode(c, "dsiAndroidAuto2UpdatePlayposition", null), "position", "(II)V", ILOAD);
        return c;
    }

    /** Aufruf golfaid.Lyrics.name(arg1, arg2) als Erstes. */
    static void vorn(MethodNode m, String name, String desc, int laden) {
        if (!m.desc.equals(desc)) throw new IllegalStateException(m.name + m.desc);
        InsnList l = new InsnList();
        l.add(new VarInsnNode(laden, 1));
        l.add(new VarInsnNode(ILOAD, 2));
        l.add(new MethodInsnNode(INVOKESTATIC, "golfaid/Lyrics", name, desc, false));
        m.instructions.insert(geschuetzt(m, l));
        m.maxStack = Math.max(m.maxStack, 2);
    }

    /** setStationInfoForMirrorLink: nach setStationInfoForMedia (Fall 3, Android Auto) die Zeile einsetzen. */
    static ClassNode anzeige(ClassNode c) {
        MethodNode m = methode(c, "setStationInfoForMirrorLink", "(L" + STATUS + ";)V");
        int n = 0;
        for (AbstractInsnNode i : m.instructions.toArray()) {
            if (!(i instanceof MethodInsnNode) || !((MethodInsnNode) i).name.equals("setStationInfoForMedia")) continue;
            InsnList l = new InsnList();
            l.add(new VarInsnNode(ALOAD, 1));
            l.add(new MethodInsnNode(INVOKESTATIC, "golfaid/Lyrics", "anwenden", "(L" + STATUS + ";)V", false));
            m.instructions.insert(i, geschuetzt(m, l));
            n++;
        }
        genau(n, 1, "setStationInfoForMedia in setStationInfoForMirrorLink");
        // Vier Kennungen stehen im Musik-Jar mit vertauschten Bytes. Richtig sind die Werte der Firmware P4174.
        int[][] tausch = { { 1114057728, 2910018 }, { 533079040, 2410015 }, { 516301824, 2410014 }, { -1995243392, -2147478647 } };
        for (int[] t : tausch) {
            int k = 0;
            if (Integer.reverseBytes(t[0]) != t[1]) throw new IllegalStateException("kein Bytetausch: " + t[0]);
            for (MethodNode x : c.methods) for (AbstractInsnNode i : x.instructions.toArray())
                if (i instanceof LdcInsnNode && Integer.valueOf(t[0]).equals(((LdcInsnNode) i).cst)) { ((LdcInsnNode) i).cst = t[1]; k++; }
            System.out.println("Kennung " + t[0] + " -> " + t[1] + ": " + k + " Stelle(n)");
            if (k == 0) throw new IllegalStateException("Kennung nicht gefunden: " + t[0]);
        }
        return c;
    }

    /** startDedicatedAudioControl: hoch/runter zuerst anbieten. Bei "erledigt" wie VW: sendResult(0), return 0. */
    static ClassNode befehle(ClassNode c) {
        MethodNode m = methode(c, "startDedicatedAudioControl", "(L" + START + ";)I");
        MethodNode vorbild = methode(c, "dedicatedAudioControlNext", null);
        MethodInsnNode dienst = null, quelle = null;
        for (AbstractInsnNode i : vorbild.instructions.toArray()) if (i instanceof MethodInsnNode) {
            MethodInsnNode x = (MethodInsnNode) i;
            if (x.name.equals("getSoundService") && dienst == null) dienst = x;
            if (x.name.equals("getCurrentAudioComponent") && quelle == null) quelle = x;
        }
        methode(c, "sendResult", "(I)V");
        int merk = m.maxLocals++;
        LabelNode von = new LabelNode(), bis = new LabelNode(), fang = new LabelNode(), ende = new LabelNode();
        InsnList l = new InsnList();
        l.add(new InsnNode(ICONST_0));
        l.add(new VarInsnNode(ISTORE, merk));
        l.add(von);
        l.add(new VarInsnNode(ALOAD, 1));
        l.add(new VarInsnNode(ALOAD, 0));
        l.add(dienst.clone(null));
        l.add(quelle.clone(null));
        l.add(new MethodInsnNode(INVOKESTATIC, "golfaid/Medien", "hochRunter", "(L" + START + ";I)Z", false));
        l.add(new VarInsnNode(ISTORE, merk));
        l.add(bis);
        l.add(new JumpInsnNode(GOTO, ende));
        l.add(fang);
        l.add(new InsnNode(POP));
        l.add(ende);
        l.add(new VarInsnNode(ILOAD, merk));
        LabelNode normal = new LabelNode();
        l.add(new JumpInsnNode(IFEQ, normal));
        l.add(new VarInsnNode(ALOAD, 0));
        l.add(new InsnNode(ICONST_0));
        l.add(new MethodInsnNode(INVOKESPECIAL, DAC, "sendResult", "(I)V", false));
        l.add(new InsnNode(ICONST_0));
        l.add(new InsnNode(IRETURN));
        l.add(normal);
        m.instructions.insert(l);
        m.tryCatchBlocks.add(new TryCatchBlockNode(von, bis, fang, "java/lang/Throwable"));
        m.maxStack = Math.max(m.maxStack, 2);
        return c;
    }

    static InsnList geschuetzt(MethodNode m, InsnList innen) {
        LabelNode von = new LabelNode(), bis = new LabelNode(), fang = new LabelNode(), ende = new LabelNode();
        InsnList l = new InsnList();
        l.add(von);
        l.add(innen);
        l.add(bis);
        l.add(new JumpInsnNode(GOTO, ende));
        l.add(fang);
        l.add(new InsnNode(POP));
        l.add(ende);
        m.tryCatchBlocks.add(0, new TryCatchBlockNode(von, bis, fang, "java/lang/Throwable"));
        m.maxStack = Math.max(m.maxStack, 1);
        return l;
    }

    static ClassNode lies(String jar, String klasse) throws IOException {
        try (ZipFile z = new ZipFile(jar); InputStream in = z.getInputStream(z.getEntry(klasse + ".class"))) {
            ClassNode n = new ClassNode();
            new ClassReader(in.readAllBytes()).accept(n, 0);
            return n;
        }
    }

    static void schreibe(Path ziel, ClassNode c) throws IOException {
        ClassWriter w = new ClassWriter(0);      // keine Neuberechnung, keine Frames
        c.accept(w);
        Path p = ziel.resolve(c.name + ".class");
        Files.createDirectories(p.getParent());
        Files.write(p, w.toByteArray());
        System.out.println("Eingeklinkt: " + c.name + " (Fassung " + (c.version & 0xffff) + ")");
    }

    static MethodNode methode(ClassNode c, String name, String desc) {
        MethodNode treffer = null;
        for (MethodNode m : c.methods) if (m.name.equals(name) && (desc == null || desc.equals(m.desc))) {
            if (treffer != null) throw new IllegalStateException("mehrdeutig: " + name);
            treffer = m;
        }
        if (treffer == null) throw new IllegalStateException("fehlt: " + c.name + "." + name);
        return treffer;
    }

    static void genau(int ist, int soll, String was) {
        if (ist != soll) throw new IllegalStateException(was + ": " + ist + " statt " + soll);
    }
}
