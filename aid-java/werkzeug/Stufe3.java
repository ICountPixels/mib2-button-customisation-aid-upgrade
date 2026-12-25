import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import jdk.internal.org.objectweb.asm.*;
import jdk.internal.org.objectweb.asm.commons.*;
import jdk.internal.org.objectweb.asm.tree.*;

/**
 * Macht aus dem Jar der Stufe 1 das der Stufe 3. Alles aus Stufe 1 bleibt Byte für Byte, außer
 * golfaid/Aktionen (neu übersetzt) und AndroidAutoTarget (zwei Aufrufe am Methodenanfang, in try/catch).
 * Eigene Klassen kommen aus einem JDK 17 und werden auf den Stand des Autos gebracht: Fassung 46, ohne Rahmentabellen,
 * StringBuffer statt StringBuilder. Braucht nur das JDK (dessen eingebautes ASM).
 *
 *   java Stufe3 <stufe1.jar> <klassen-ordner> <ziel.jar>
 */
public final class Stufe3 implements Opcodes {
    static final String AAT = "de/vw/mib/asl/internal/androidauto/target/AndroidAutoTarget";

    public static void main(String[] a) throws Exception {
        TreeMap<String, byte[]> jar = new TreeMap<>();
        try (ZipFile z = new ZipFile(a[0])) {
            for (Enumeration<? extends ZipEntry> e = z.entries(); e.hasMoreElements();) {
                ZipEntry x = e.nextElement();
                if (!x.isDirectory()) jar.put(x.getName(), z.getInputStream(x).readAllBytes());
            }
        }
        jar.put(AAT + ".class", einklinken(jar.get(AAT + ".class")));
        Path w = Paths.get(a[1]);
        List<Path> klassen;
        try (java.util.stream.Stream<Path> s = Files.walk(w)) { klassen = s.filter(p -> p.toString().endsWith(".class")).sorted().toList(); }
        for (Path p : klassen) {
            String n = w.relativize(p).toString().replace('\\', '/');
            boolean da = jar.containsKey(n);
            if (da && !n.equals("golfaid/Aktionen.class")) throw new IllegalStateException("würde Stufe 1 ändern: " + n);
            jar.put(n, zurueck(Files.readAllBytes(p)));
            System.out.println((da ? "ersetzt: " : "neu:     ") + n);
        }
        try (ZipOutputStream o = new ZipOutputStream(new FileOutputStream(a[2]))) {
            schreibe(o, "META-INF/MANIFEST.MF", jar.remove("META-INF/MANIFEST.MF"));
            for (Map.Entry<String, byte[]> e : jar.entrySet()) schreibe(o, e.getKey(), e.getValue());
        }
    }

    static void schreibe(ZipOutputStream o, String n, byte[] b) throws IOException {
        ZipEntry z = new ZipEntry(n);
        z.setTimeLocal(java.time.LocalDateTime.of(2026, 12, 25, 0, 0));      // gleicher Quelltext, gleiches Jar
        o.putNextEntry(z);
        o.write(b);
        o.closeEntry();
    }

    static byte[] zurueck(byte[] b) {
        ClassNode c = new ClassNode();
        new ClassReader(b).accept(new ClassRemapper(c, new SimpleRemapper("java/lang/StringBuilder", "java/lang/StringBuffer")), ClassReader.SKIP_FRAMES);
        c.version = V1_2;
        c.nestHostClass = null;
        c.nestMembers = null;
        for (MethodNode m : c.methods) for (AbstractInsnNode i : m.instructions.toArray()) {
            if (i instanceof LdcInsnNode && ((LdcInsnNode) i).cst instanceof Type) throw new IllegalStateException("Klassenkonstante in " + c.name);
            if (i instanceof InvokeDynamicInsnNode) throw new IllegalStateException("invokedynamic in " + c.name);
        }
        ClassWriter w = new ClassWriter(0);
        c.accept(w);
        return w.toByteArray();
    }

    static byte[] einklinken(byte[] b) {
        ClassNode c = new ClassNode();
        new ClassReader(b).accept(c, 0);
        vorn(c, "dsiAndroidAuto2UpdateNowPlayingData", "lied", "(Lorg/dsi/ifc/androidauto2/TrackData;I)V");
        vorn(c, "dsiAndroidAuto2UpdatePlaybackState", "zustand", "(Lorg/dsi/ifc/androidauto2/PlaybackInfo;I)V");
        ClassWriter w = new ClassWriter(0);
        c.accept(w);
        return w.toByteArray();
    }

    static void vorn(ClassNode c, String methode, String name, String desc) {
        MethodNode m = null;
        for (MethodNode x : c.methods) if (x.name.equals(methode)) { if (m != null) throw new IllegalStateException("mehrdeutig: " + methode); m = x; }
        if (m == null || !m.desc.equals(desc)) throw new IllegalStateException("fehlt: " + methode);
        LabelNode von = new LabelNode(), bis = new LabelNode(), fang = new LabelNode(), ende = new LabelNode();
        InsnList l = new InsnList();
        l.add(von);
        l.add(new VarInsnNode(ALOAD, 1));
        l.add(new VarInsnNode(ILOAD, 2));
        l.add(new MethodInsnNode(INVOKESTATIC, "golfaid/KartenLyrics", name, desc, false));
        l.add(bis);
        l.add(new JumpInsnNode(GOTO, ende));
        l.add(fang);
        l.add(new InsnNode(POP));
        l.add(ende);
        m.instructions.insert(l);
        m.tryCatchBlocks.add(0, new TryCatchBlockNode(von, bis, fang, "java/lang/Throwable"));
        m.maxStack = Math.max(m.maxStack, 2);
        System.out.println("eingeklinkt: " + methode);
    }
}
