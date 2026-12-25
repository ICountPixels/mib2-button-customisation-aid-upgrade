import java.io.InputStream;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** Vergleicht die eingeklinkten Klassen Befehl für Befehl mit dem Original und nennt jede geänderte Methode. */
public final class Unterschied {
    static final String[][] K = {
        { "de/vw/mib/asl/internal/system/keypanel/lock/KeyLockServiceFactory", "base", "createKeyLockService" },
        { "de/vw/mib/asl/internal/androidauto/target/AndroidAutoTarget", "musik", "dsiAndroidAuto2UpdateNowPlayingData,dsiAndroidAuto2UpdatePlaybackState,dsiAndroidAuto2UpdatePlayposition" },
        { "de/vw/mib/bap/mqbab2/audiosd/functions/CurrentStationInfo", "musik", "<clinit>,setStationInfoForMirrorLink" },
        { "de/vw/mib/bap/mqbab2/audiosd/functions/DedicatedAudioControl", "base", "startDedicatedAudioControl" } };

    public static void main(String[] a) throws Exception {
        boolean ok = true;
        for (String[] k : K) {
            ClassNode neu = lies(a[0], k[0]), alt = lies(k[1].equals("base") ? a[1] : a[2], k[0]);
            if (neu == null) { System.out.println("nicht im Jar: " + k[0]); continue; }
            Map<String, List<String>> n = methoden(neu), o = methoden(alt);
            TreeSet<String> anders = new TreeSet<>();
            for (String m : n.keySet()) if (!n.get(m).equals(o.get(m))) anders.add(m.substring(0, m.indexOf('(')));
            boolean gut = n.keySet().equals(o.keySet()) && anders.equals(new TreeSet<>(Arrays.asList(k[2].split(","))))
                    && felder(neu).equals(felder(alt)) && neu.superName.equals(alt.superName) && neu.interfaces.equals(alt.interfaces);
            ok &= gut;
            System.out.println((gut ? "  ok      " : "  FEHLER  ") + k[0].substring(k[0].lastIndexOf('/') + 1) + ": " + n.size() + " Methoden, geändert nur " + anders);
        }
        System.exit(ok ? 0 : 1);
    }
    static List<String> felder(ClassNode c) { List<String> l = new ArrayList<>(); for (FieldNode f : c.fields) l.add(f.access + f.name + f.desc + f.value); return l; }
    static Map<String, List<String>> methoden(ClassNode c) {
        Map<String, List<String>> r = new TreeMap<>();
        for (MethodNode m : c.methods) {
            Map<AbstractInsnNode, Integer> nr = new IdentityHashMap<>(); int i = 0;
            for (AbstractInsnNode x : m.instructions.toArray()) { nr.put(x, i); if (x.getOpcode() >= 0) i++; }
            List<String> l = new ArrayList<>();
            for (AbstractInsnNode x : m.instructions.toArray()) {
                if (x.getOpcode() < 0) continue;
                String s = x.getOpcode() + " ";
                if (x instanceof JumpInsnNode) s += nr.get(((JumpInsnNode) x).label);
                else if (x instanceof MethodInsnNode) { MethodInsnNode y = (MethodInsnNode) x; s += y.owner + "." + y.name + y.desc; }
                else if (x instanceof FieldInsnNode) { FieldInsnNode y = (FieldInsnNode) x; s += y.owner + "." + y.name + y.desc; }
                else if (x instanceof LdcInsnNode) { Object v = ((LdcInsnNode) x).cst; s += v.getClass() + ":" + v; }
                else if (x instanceof VarInsnNode) s += ((VarInsnNode) x).var;
                else if (x instanceof IntInsnNode) s += ((IntInsnNode) x).operand;
                else if (x instanceof TypeInsnNode) s += ((TypeInsnNode) x).desc;
                else if (x instanceof IincInsnNode) s += ((IincInsnNode) x).var + "+" + ((IincInsnNode) x).incr;
                else if (x instanceof TableSwitchInsnNode) { TableSwitchInsnNode y = (TableSwitchInsnNode) x; s += y.min + "-" + y.max + ziele(y.labels, y.dflt, nr); }
                else if (x instanceof LookupSwitchInsnNode) { LookupSwitchInsnNode y = (LookupSwitchInsnNode) x; s += y.keys + ziele(y.labels, y.dflt, nr); }
                else if (x instanceof MultiANewArrayInsnNode) s += ((MultiANewArrayInsnNode) x).desc;
                l.add(s);
            }
            for (TryCatchBlockNode t : m.tryCatchBlocks) l.add("try " + nr.get(t.start) + "-" + nr.get(t.end) + ">" + nr.get(t.handler) + t.type);
            r.put(m.name + m.desc + "(" + m.access, l);
        }
        return r;
    }
    static String ziele(List<LabelNode> l, LabelNode d, Map<AbstractInsnNode, Integer> nr) { StringBuilder b = new StringBuilder(); for (LabelNode x : l) b.append(',').append(nr.get(x)); return b.append(" sonst ").append(nr.get(d)).toString(); }
    static ClassNode lies(String jar, String k) throws Exception {
        try (ZipFile z = new ZipFile(jar)) {
            ZipEntry e = z.getEntry(k + ".class"); if (e == null) return null;
            try (InputStream in = z.getInputStream(e)) { ClassNode n = new ClassNode(); new ClassReader(in.readAllBytes()).accept(n, ClassReader.SKIP_DEBUG); return n; }
        }
    }
}
