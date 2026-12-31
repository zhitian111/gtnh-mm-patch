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
        splitBuild(cls,m);
    }

    static final String BATCH=PKG+"BuildBatch";

    // Keep labels and frames. Every replacement is stack-neutral at the original boundaries.
    static void erase(MethodNode m,AbstractInsnNode start,AbstractInsnNode end) {
        for (var op=start;op!=end;) {
            var next=op.getNext();
            require(!(op instanceof FrameNode),"unexpected branch target in "+m.name);
            if (op.getOpcode()>=0) m.instructions.remove(op);
            op=next;
        }
    }

    static MethodInsnNode batchHook(String name,String desc) {
        return new MethodInsnNode(INVOKESTATIC,BATCH,name,desc,false);
    }

    static void splitBuild(ClassNode cls,MethodNode m) {
        // Reuse slot 3, the vanilla ready list, as the third parameter of the group method.
        var args="Lnet/minecraft/item/ItemStack;Lnet/minecraft/entity/player/EntityPlayer;";
        var wrapper=new MethodNode(ACC_PUBLIC,m.name,m.desc,null,null);
        for (int slot:new int[]{0,1,2,0}) wrapper.visitVarInsn(ALOAD,slot);
        wrapper.visitFieldInsn(GETFIELD,cls.name,"pendingBlocks","Ljava/util/Deque;");
        wrapper.instructions.add(batchHook("run","(L"+cls.name+";"+args+"Ljava/util/Deque;)V"));
        wrapper.visitInsn(RETURN);
        cls.methods.add(wrapper);
        cls.interfaces.add(BATCH+"$Driver");
        m.name="placeGroup";
        m.desc="("+args+L+")V";
        m.parameters=null;
        var start=m.instructions.getFirst();
        while (start.getOpcode()<0) start=start.getNext();
        var init=call(m,"PendingBuild","refillPower","(Lnet/minecraft/item/ItemStack;)V",1);
        var store=nextOp(init);
        require(store instanceof TypeInsnNode t && t.desc.equals("java/util/ArrayList"),"ready list");
        while (store.getOpcode()!=ASTORE) store=nextOp(store);
        require(((VarInsnNode)store).var==3,"expected ready list in 3");
        erase(m,start,store.getNext());

        AbstractInsnNode size=null;
        // Locate the selection bound and the empty-list exit by their exact bytecode shapes.
        JumpInsnNode bound=null, finish=null;
        AbstractInsnNode progress=null, afterProgress=null;
        List<MethodInsnNode> flush=new ArrayList<>();
        for (var op:m.instructions) {
            if (op instanceof MethodInsnNode c && c.owner.equals("java/util/List")) {
                if (c.name.equals("size") && bound==null) {
                    size=c;
                    var limit=nextOp(nextOp(nextOp(c)));
                    require(limit instanceof FieldInsnNode f && f.name.equals("placeSpeed"),"place speed");
                    bound=(JumpInsnNode)nextOp(limit);
                    require(bound.getOpcode()==IF_ICMPGE,"size bound");
                }
            }
            if (op instanceof LdcInsnNode s && "mm.info.error.could_not_place".equals(s.cst)) {
                var jump=op;
                while (jump.getOpcode()!=GOTO) jump=nextOp(jump);
                finish=(JumpInsnNode)jump;
            }
            if (op instanceof LdcInsnNode s && "mm.info.placed_remaining".equals(s.cst)) progress=op.getPrevious();
            if (op instanceof MethodInsnNode c && c.name.equals("sendInfoToPlayer") && progress!=null)
                afterProgress=op.getNext();
            if (op instanceof MethodInsnNode c && (c.name.equals("actuallyGivePlayerStuff") || c.name.equals("playSounds")))
                flush.add(c);
        }
        require(bound!=null && finish!=null && flush.size()==4,"batch exits");
        var emptyCheck=nextOp(nextOp(bound.label));
        require(emptyCheck instanceof MethodInsnNode c && c.owner.equals("java/util/List") &&
            c.name.equals("isEmpty") && nextOp(c).getOpcode()==IFEQ,"empty ready list");
        var empty=(JumpInsnNode)nextOp(emptyCheck);
        require(progress instanceof VarInsnNode v && v.getOpcode()==ALOAD && v.var==2 && afterProgress!=null,
            "placement feedback");
        erase(m,size,bound);
        m.instructions.insertBefore(bound,batchHook("full","("+L+")Z"));
        bound.setOpcode(IFNE);
        var pause=new InsnList();
        pause.add(new VarInsnNode(ALOAD,3));
        pause.add(batchHook("paused","("+L+")Z"));
        pause.add(new JumpInsnNode(IFNE,finish.label));
        m.instructions.insert(empty,pause);

        erase(m,progress,afterProgress);
        var report=new InsnList();
        report.add(new VarInsnNode(ALOAD,3));
        report.add(new VarInsnNode(ILOAD,16));
        report.add(batchHook("count","("+L+"I)V"));
        m.instructions.insertBefore(afterProgress,report);
        for (var c:flush) m.instructions.set(c,new InsnNode(POP));

        var pair="Lit/unimi/dsi/fastutil/booleans/BooleanObjectImmutablePair;";
        var pull=call(m,"PendingBuild","tryConsumeItems","("+L+"I)"+pair,1);
        require(pull.getPrevious().getOpcode()==ICONST_4,"expected partial block extraction");
        m.instructions.insertBefore(pull,new VarInsnNode(ALOAD,3));
        m.instructions.set(pull,batchHook("blocks","(L"+cls.name+";"+L+"I"+L+")"+pair));

        String context="L"+PKG+"BlockAnalyzer$IBlockApplyContext;";
        call(m,"PendingBlock","apply","("+context+W+")Z",3);
        for (var op:m.instructions.toArray()) {
            if (op instanceof MethodInsnNode c && c.name.equals("apply") && c.owner.equals(PKG+"PendingBlock")) {
                m.instructions.insertBefore(c,new VarInsnNode(ALOAD,3));
                m.instructions.set(c,batchHook("apply","("+B+context+W+L+")Z"));
            }
        }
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

    static final String ROOT="com/recursive_pineapple/matter_manipulator/";
    static final String MANIP=ROOT+"common/items/manipulator/";
    static final String STATE="L"+MANIP+"MMState;";
    static final String MENU="L"+ROOT+"client/gui/RadialMenuBuilder;";
    static final String STICKS=PKG+"StickInventory";

    static void patchState(ClassNode cls) {
        // MM serializes instance fields via Gson. Old tools deserialize this field as zero.
        String flag="copyDataSticks";
        cls.interfaces.add(STICKS+"$Setting");
        cls.fields.add(new FieldNode(ACC_PRIVATE,flag,"I",null,null));
        var get=new MethodNode(ACC_PUBLIC,flag,"()I",null,null);
        get.visitVarInsn(ALOAD,0);
        get.visitFieldInsn(GETFIELD,cls.name,flag,"I");
        get.visitInsn(IRETURN);
        cls.methods.add(get);
        var set=new MethodNode(ACC_PUBLIC,flag,"(I)V",null,null);
        set.visitVarInsn(ALOAD,0);
        set.visitVarInsn(ILOAD,1);
        set.visitFieldInsn(PUTFIELD,cls.name,flag,"I");
        set.visitInsn(RETURN);
        cls.methods.add(set);

        var m=method(cls,"getAnalysis","("+W+")"+L);
        var region="L"+PKG+"BlockAnalyzer$RegionAnalysis;";
        var loc="L"+MANIP+"Location;";
        var analyze=call(m,"BlockAnalyzer","analyzeRegion","("+W+loc+loc+"Z)"+region,1);
        var extra=new InsnList();
        extra.add(new InsnNode(DUP));
        extra.add(new VarInsnNode(ALOAD,0));
        extra.add(new MethodInsnNode(INVOKESTATIC,STICKS,"configure","("+region+STATE+")V",false));
        m.instructions.insert(analyze,extra);
    }

    static void patchMenu(ClassNode cls) {
        var m=method(cls,"addCopyingOptions","("+MENU+"Lcom/gtnewhorizons/modularui/api/screen/UIBuildContext;Lnet/minecraft/item/ItemStack;"+STATE+")V");
        var exit=m.instructions.getLast();
        while (exit.getOpcode()<0) exit=exit.getPrevious();
        require(exit.getOpcode()==RETURN,"copy menu exit");
        var extra=new InsnList();
        extra.add(new VarInsnNode(ALOAD,1));
        extra.add(new VarInsnNode(ALOAD,4));
        extra.add(new MethodInsnNode(INVOKESTATIC,STICKS,"menu","("+MENU+STATE+")V",false));
        m.instructions.insertBefore(exit,extra);
    }

    // Append to both enum initialization and values(), preserving every existing packet ID.
    static void patchMessages(ClassNode cls) {
        String name="ToggleDataSticks", desc="L"+cls.name+";";
        int id=34;
        cls.fields.add(new FieldNode(ACC_PUBLIC|ACC_STATIC|ACC_FINAL|ACC_ENUM,name,desc,null,null));
        var values=method(cls,"$values","()["+desc);
        var size=values.instructions.getFirst();
        while (size.getOpcode()<0) size=size.getNext();
        require(size instanceof IntInsnNode n && n.operand==id,"packet count");
        ((IntInsnNode)size).operand++;
        var ret=values.instructions.getLast();
        while (ret.getOpcode()<0) ret=ret.getPrevious();
        require(ret.getOpcode()==ARETURN,"values exit");
        var append=new InsnList();
        append.add(new InsnNode(DUP));
        append.add(new IntInsnNode(BIPUSH,id));
        append.add(new FieldInsnNode(GETSTATIC,cls.name,name,desc));
        append.add(new InsnNode(AASTORE));
        values.instructions.insertBefore(ret,append);

        var init=method(cls,"<clinit>","()V");
        var extra=new InsnList();
        AbstractInsnNode last=null;
        for (var insn:init.instructions) {
            if (insn instanceof FieldInsnNode f && f.getOpcode()==PUTSTATIC && f.name.equals("BuildStatus"))
                last=f;
            if (!(insn instanceof LdcInsnNode c) || !"MarkCopy".equals(c.cst)) continue;
            // Reuse MM's server-side, held-tool-checked, no-payload message factory.
            var lambda=(InvokeDynamicInsnNode)nextOp(nextOp(c));
            var args=lambda.bsmArgs.clone();
            var target=(Handle)args[1];
            require(target.getTag()==H_INVOKESTATIC && target.getDesc().endsWith(STATE+")V"),"packet signature");
            args[1]=new Handle(H_INVOKESTATIC,STICKS,"toggle",target.getDesc(),false);
            extra.add(new TypeInsnNode(NEW,cls.name));
            extra.add(new InsnNode(DUP));
            extra.add(new LdcInsnNode(name));
            extra.add(new IntInsnNode(BIPUSH,id));
            extra.add(new InvokeDynamicInsnNode(lambda.name,lambda.desc,lambda.bsm,args));
            AbstractInsnNode op=lambda;
            for (String factory:List.of("simple","server","<init>")) {
                op=nextOp(op);
                require(op instanceof MethodInsnNode m && m.name.equals(factory),"message factory");
                extra.add(op.clone(null));
            }
            extra.add(new FieldInsnNode(PUTSTATIC,cls.name,name,desc));
        }
        require(last!=null && extra.size()==9,"message registration");
        init.instructions.insert(last,extra);
    }

    public static void main(String[] args) throws Exception {
        try (ZipFile jar = new ZipFile(args[0])) {
            for (String name : List.of("BlockAnalyzer", "PendingBlock", "PendingBuild", "GTAnalysisResult",
                    "MMState", "ItemMatterManipulator", "Messages")) {
                String path = switch (name) {
                    case "MMState", "ItemMatterManipulator" -> MANIP;
                    case "Messages" -> ROOT+"common/networking/";
                    default -> PKG;
                } + name + ".class";
                var reader = new ClassReader(jar.getInputStream(jar.getEntry(path)));
                var cls = new ClassNode();
                reader.accept(cls, name.equals("PendingBuild") ? ClassReader.EXPAND_FRAMES : 0);
                switch (name) {
                    case "BlockAnalyzer" -> patchAnalyzer(cls);
                    case "PendingBlock" -> patchBlock(cls);
                    case "PendingBuild" -> patchBuild(cls);
                    case "GTAnalysisResult" -> patchGT(cls);
                    case "MMState" -> patchState(cls);
                    case "ItemMatterManipulator" -> patchMenu(cls);
                    case "Messages" -> patchMessages(cls);
                }
                var writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
                cls.accept(writer);
                Files.createDirectories(Path.of(args[1], path).getParent());
                Files.write(Path.of(args[1], path), writer.toByteArray());
            }
        }
    }
}
