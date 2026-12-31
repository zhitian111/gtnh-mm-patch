package com.recursive_pineapple.matter_manipulator.common.building;

import java.util.*;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;
import it.unimi.dsi.fastutil.booleans.BooleanObjectImmutablePair;
import net.minecraft.world.World;
import com.recursive_pineapple.matter_manipulator.common.building.BlockAnalyzer.IBlockApplyContext;
import com.recursive_pineapple.matter_manipulator.common.utils.BigItemStack;
import com.recursive_pineapple.matter_manipulator.common.utils.ItemId;
import com.recursive_pineapple.matter_manipulator.common.utils.MMUtils;

/** The ready list for a single tryPlaceBlocks invocation. No stock survives a yield. */
public final class BuildBatch extends ArrayList<PendingBlock> {
    // A network call or a GT/FMP callback cannot be preempted. Stop between paid groups.
    private static final long BUDGET_NS=8_000_000L;
    private static final int GROUP=32;
    private static final int MAX_SCANS=4096;

    public interface Driver {
        void placeGroup(ItemStack tool,EntityPlayer player,List<PendingBlock> ready);
    }

    private final long start=System.nanoTime();
    private final Deque<PendingBlock> queue;
    private final int limit;
    private int forecastEnd=Integer.MAX_VALUE;
    private int scans,groupLimit,placed,completed;
    private boolean paused;
    private Map<ItemId,Long> stock;
    private BigItemStack blocks;

    private BuildBatch(PendingBuild job,Deque<PendingBlock> queue) {
        this.queue=queue;
        limit=job.tier.placeSpeed;
    }

    public static void run(PendingBuild job,ItemStack tool,EntityPlayer player,Deque<PendingBlock> queue) {
        BuildBatch batch=new BuildBatch(job,queue);
        job.resetWarnings();
        job.refillPower(tool);
        try {
            do {
                batch.clear();
                batch.completed=0;
                batch.groupLimit=Math.min(GROUP,batch.limit-batch.placed);
                ((Driver)job).placeGroup(tool,player,batch);
                // Do not retry failed placements, cross a block-type boundary, or exceed the tier cap.
                if (batch.completed==0 || batch.completed!=batch.groupLimit || batch.placed>=batch.limit ||
                    queue.isEmpty() || batch.expired() ||
                    !queue.getFirst().spec.isEquivalent(batch.get(0).spec)) break;
            } while (true);
            if (batch.placed>0)
                MMUtils.sendInfoToPlayer(player,StatCollector.func_74837_a("mm.info.placed_remaining",
                    batch.placed,queue.size()));
        } finally {
            if (batch.blocks!=null && batch.blocks.stackSize>0)
                job.givePlayerItems(Collections.singletonList(batch.blocks));
            if (batch.stock!=null) job.givePlayerItems(stacks(batch.stock));
            job.actuallyGivePlayerStuff();
            job.playSounds();
        }
    }

    // MM already coalesces ordinary blocks. Splitting its paid work into smaller groups
    // must not multiply network calls for machines, cables or simple building blocks.
    public static BooleanObjectImmutablePair<List<BigItemStack>> blocks(PendingBuild job,
        List<BigItemStack> request,int flags,List<PendingBlock> ready) {
        BuildBatch b=(BuildBatch)ready;
        BigItemStack cost=request.get(0);
        if (b.blocks==null && b.size()==b.groupLimit && b.placed+b.size()<b.limit) {
            long total=cost.stackSize;
            int remaining=b.limit-b.placed-b.size();
            for (PendingBlock next:b.queue) {
                if (remaining--<=0 || !next.spec.isEquivalent(b.get(0).spec) || next.isFree()) break;
                ItemStack stack=next.getStack();
                if (stack==null || !ItemId.create(stack).equals(cost.getId())) break;
                total+=stack.field_77994_a;
            }
            if (total>cost.stackSize) {
                List<BigItemStack> got=job.tryConsumeItems(Collections.singletonList(
                    BigItemStack.create(cost.getId(),total)),flags).right();
                b.blocks=BigItemStack.create(cost.getId(),0);
                if (got!=null) for (BigItemStack s:got) {
                    if (s.getId().equals(cost.getId())) b.blocks.stackSize+=s.stackSize;
                    else job.givePlayerItems(Collections.singletonList(s));
                }
            }
        }
        if (b.blocks==null || !cost.getId().equals(b.blocks.getId()))
            return job.tryConsumeItems(request,flags);
        long n=Math.min(cost.stackSize,b.blocks.stackSize);
        b.blocks.stackSize-=n;
        return BooleanObjectImmutablePair.of(true,n==0 ? Collections.<BigItemStack>emptyList() :
            Collections.singletonList(BigItemStack.create(cost.getId(),n)));
    }

    private boolean expired() {
        return scans>=forecastEnd || scans>=MAX_SCANS || System.nanoTime()-start>=BUDGET_NS;
    }

    // Called at the original selection loop guard, before either power charge or queue removal.
    public static boolean full(List<PendingBlock> ready) {
        BuildBatch b=(BuildBatch)ready;
        if (b.size()>=b.groupLimit) return true;
        if (b.scans>0 && b.expired()) {
            b.paused=true;
            return true;
        }
        b.scans++;
        return false;
    }

    public static boolean paused(List<PendingBlock> ready) {
        return ((BuildBatch)ready).paused;
    }

    public static void count(List<PendingBlock> ready,int done) {
        BuildBatch b=(BuildBatch)ready;
        b.completed=done;
        b.placed+=done;
    }

    public static boolean apply(PendingBlock block,IBlockApplyContext ctx,World world,List<PendingBlock> ready) {
        if (!(block.mp instanceof RedParts)) return block.apply(ctx,world);
        RedParts parts=(RedParts)block.mp;
        BuildBatch previous=parts.batch;
        parts.batch=(BuildBatch)ready;
        try {
            return block.apply(ctx,world);
        } finally {
            parts.batch=previous;
        }
    }

    private static List<BigItemStack> stacks(Map<ItemId,Long> counts) {
        List<BigItemStack> result=new ArrayList<>();
        counts.forEach((id,n)->{ if (n>0) result.add(BigItemStack.create(id,n)); });
        return result;
    }

    // Estimate only the contiguous multipart run. This reads immutable plans, never the world
    // beyond the current permission check. Support, collision and existing parts are checked live.
    private void reserve(IPseudoInventory inventory,RedParts current) {
        Map<ItemId,Long> wanted=new LinkedHashMap<>();
        boolean included=false;
        for (PendingBlock block:this) if (block.mp instanceof RedParts) {
            ((RedParts)block.mp).addCost(wanted);
            if (block.mp==current) included=true;
        }
        if (!included) current.addCost(wanted);
        int remaining=limit-placed-size()-(included?0:1);
        forecastEnd=scans;
        for (PendingBlock next:queue) {
            if (remaining--<=0 || !(next.mp instanceof RedParts)) break;
            ((RedParts)next.mp).addCost(wanted);
            forecastEnd++;
        }
        stock=new HashMap<>();
        List<BigItemStack> got=inventory.tryConsumeItems(stacks(wanted),IPseudoInventory.CONSUME_PARTIAL).right();
        // Simulation is advisory. Only credit the stacks that actually came back.
        if (got!=null) for (BigItemStack s:got) {
            if (s.stackSize>0) stock.merge(s.getId(),s.stackSize,Long::sum);
        }
    }

    boolean take(IPseudoInventory inventory,RedParts current,ItemStack[] drops) {
        if (stock==null) reserve(inventory,current);
        if (drops.length==1) {
            ItemId id=ItemId.create(drops[0]);
            long left=stock.getOrDefault(id,0L)-drops[0].field_77994_a;
            if (left<0) return false;
            stock.put(id,left);
            return true;
        }
        Map<ItemId,Long> cost=new HashMap<>();
        for (ItemStack s:drops) cost.merge(ItemId.create(s),(long)s.field_77994_a,Long::sum);
        for (Map.Entry<ItemId,Long> e:cost.entrySet())
            if (stock.getOrDefault(e.getKey(),0L)<e.getValue()) return false;
        cost.forEach((id,n)->stock.merge(id,-n,Long::sum));
        return true;
    }
}
