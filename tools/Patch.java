import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import static org.objectweb.asm.Opcodes.*;

/** Only replace verified call sites. All existing stack map frames remain valid. */
public final class Patch {
    static final String PKG = "com/recursive_pineapple/matter_manipulator/common/building/";
    static final String B = "L" + PKG + "PendingBlock;";
    static final String S = "L" + PKG + "BlockSpec;";
    static final String W = "Lnet/minecraft/world/World;";
    static final String T = "Lnet/minecraft/tileentity/TileEntity;";
    static final String L = "Ljava/util/List;";

    static void require(boolean ok, String msg) {
        if (!ok) throw new IllegalStateException(msg);
    }

    static MethodNode method(ClassNode cls, String name, String desc) {
        var hits = cls.methods.stream().filter(m -> m.name.equals(name) && m.desc.equals(desc)).toList();
        require(hits.size() == 1, cls.name + "." + name + desc);
        return hits.getFirst();
    }

    static MethodInsnNode call(MethodNode m, String owner, String name, String desc, int count) {
        List<MethodInsnNode> hits = new ArrayList<>();
        for (var insn : m.instructions)
            if (insn instanceof MethodInsnNode c && c.owner.equals(PKG + owner) &&
                c.name.equals(name) && c.desc.equals(desc)) hits.add(c);
        require(hits.size() == count, m.name + "/" + name + ": " + hits.size());
        return hits.getLast();
    }

    static MethodInsnNode hook(String name, String desc) {
        return new MethodInsnNode(INVOKESTATIC, PKG + "CopySupport", name, desc, false);
    }

    static void removeSpec(MethodNode m, MethodInsnNode call) {
        var field = call.getPrevious();
        require(field instanceof FieldInsnNode f && f.getOpcode() == GETFIELD &&
            f.owner.equals(PKG + "PendingBlock") && f.name.equals("spec") &&
            f.desc.equals("L" + PKG + "ImmutableBlockSpec;"), "expected pending.spec");
        m.instructions.remove(field);
    }

    static AbstractInsnNode nextOp(AbstractInsnNode from) {
        do { from = from.getNext(); } while (from.getOpcode() < 0);
        return from;
    }

    static void patchAnalyzer(ClassNode cls) {
        var loc = "Lcom/recursive_pineapple/matter_manipulator/common/items/manipulator/Location;";
        var m = method(cls, "analyzeRegion", "(" + W + loc + loc + "Z)L" + PKG + "BlockAnalyzer$RegionAnalysis;");
        var skip = call(m, "BlockSpec", "skipWhenCopying", "()Z", 1);
        var loop = nextOp(nextOp(skip));
        require(nextOp(skip).getOpcode() == IFEQ && loop.getOpcode() == GOTO, "expected copy loop");
        m.instructions.insertBefore(skip, new VarInsnNode(ILOAD, 3));
        m.instructions.set(skip, hook("skip", "(" + S + "Z)Z"));
        var analyze = call(m, "PendingBlock", "analyze", "(" + T + "I)" + B, 1);
        require(analyze.getNext().getOpcode() == POP, "expected discarded analysis");
        m.instructions.set(analyze.getNext(), new JumpInsnNode(IFEQ, ((JumpInsnNode)loop).label));
        m.instructions.set(analyze, hook("analyze", "(" + B + T + "I)Z"));

        var plan = method(cls, "getRequiredItemsForBuild", "(Lnet/minecraft/entity/player/EntityPlayer;" + L +
            "Z)L" + PKG + "BlockAnalyzer$RequiredItemAnalysis;");
        var same = call(plan, "BlockSpec", "isEquivalent", "(L" + PKG + "ImmutableBlockSpec;)Z", 1);
        removeSpec(plan, same);
        plan.instructions.set(same, hook("existingForPlan", "(" + S + B + ")Z"));
    }

    static void patchBlock(ClassNode cls) {
        var m = method(cls, "getIntegrations", "()" + L);
        var exits = new ArrayList<AbstractInsnNode>();
        for (var insn : m.instructions) if (insn.getOpcode() == ARETURN) exits.add(insn);
        require(exits.size() == 1, "integration return");
        var exit = exits.getFirst();
        m.instructions.insertBefore(exit, new InsnNode(DUP));
        m.instructions.insertBefore(exit, new VarInsnNode(ALOAD, 0));
        m.instructions.insertBefore(exit, hook("includePart", "(" + L + B + ")V"));
        var reset = method(cls, "reset", "()" + B);
        var clear = new InsnList();
        clear.add(new VarInsnNode(ALOAD, 0));
        clear.add(new InsnNode(ACONST_NULL));
        clear.add(new FieldInsnNode(PUTFIELD, cls.name, "mp", "L" + PKG + "ITileAnalysisIntegration;"));
        reset.instructions.insert(clear);
    }

    static void patchBuild(ClassNode cls) {
        var m = method(cls, "tryPlaceBlocks", "(Lnet/minecraft/item/ItemStack;Lnet/minecraft/entity/player/EntityPlayer;)V");
        var same = call(m, "PendingBlock", "areEquivalent", "(" + B + B + ")Z", 1);
        m.instructions.set(same, hook("existingForBuild", same.desc));
        var air = call(m, "ImmutableBlockSpec", "isAir", "()Z", 2);
        require(air.getNext().getOpcode() == IFNE, "expected vanilla placement guard");
        removeSpec(m, air);
        m.instructions.set(air, hook("skipVanillaPlacement", "(" + B + ")Z"));
    }

    static void patchGT(ClassNode cls) {
        var m = method(cls, "apply", "(L" + PKG + "BlockAnalyzer$IBlockApplyContext;)Z");
        String tile = "gregtech/api/interfaces/tileentity/IGregTechTileEntity";
        String direction = "Lnet/minecraftforge/common/util/ForgeDirection;";
        var setters = new ArrayList<MethodInsnNode>();
        for (var insn : m.instructions) {
            if (insn instanceof MethodInsnNode c && c.getOpcode() == INVOKEINTERFACE &&
                c.owner.equals(tile) && c.name.equals("setFrontFacing") &&
                c.desc.equals("(" + direction + ")V")) setters.add(c);
        }
        require(setters.size() == 2, "expected both GT facing paths");
        for (var setter : setters) {
            m.instructions.set(setter, hook("setFrontFacing", "(L" + tile + ";" + direction + ")V"));
        }
    }

    public static void main(String[] args) throws Exception {
        try (ZipFile jar = new ZipFile(args[0])) {
            for (String name : List.of("BlockAnalyzer", "PendingBlock", "PendingBuild", "GTAnalysisResult")) {
                String path = PKG + name + ".class";
                var reader = new ClassReader(jar.getInputStream(jar.getEntry(path)));
                var cls = new ClassNode();
                reader.accept(cls, 0);
                switch (name) {
                    case "BlockAnalyzer" -> patchAnalyzer(cls);
                    case "PendingBlock" -> patchBlock(cls);
                    case "PendingBuild" -> patchBuild(cls);
                    case "GTAnalysisResult" -> patchGT(cls);
                }
                var writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
                cls.accept(writer);
                Files.write(Path.of(args[1], path), writer.toByteArray());
            }
        }
    }
}
