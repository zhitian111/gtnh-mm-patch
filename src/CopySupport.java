package com.recursive_pineapple.matter_manipulator.common.building;

import java.util.*;

import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import codechicken.multipart.TileMultipart;
import net.minecraftforge.common.util.ForgeDirection;
import gregtech.api.metatileentity.implementations.MTEHatch;
import tectech.mechanics.pipe.IConnectsToDataPipe;
import tectech.mechanics.pipe.IConnectsToEnergyTunnel;
import tectech.thing.metaTileEntity.pipe.MTEPipeData;
import tectech.thing.metaTileEntity.pipe.MTEPipeLaser;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import bartworks.common.tileentities.multis.MTECircuitAssemblyLine;
import com.recursive_pineapple.matter_manipulator.common.utils.BigItemStack;
import com.recursive_pineapple.matter_manipulator.common.utils.ItemId;

/** MM copy hooks and GT facing restoration for placed blocks. */
public final class CopySupport {
    private CopySupport() {}

    // GT refreshes pipe connections during dyeing, before MM restores the hatch facing.
    public static void setFrontFacing(IGregTechTileEntity tile, ForgeDirection facing) {
        ForgeDirection before = tile.getFrontFacing();
        tile.setFrontFacing(facing);
        ForgeDirection after = tile.getFrontFacing();
        if (before == after || !tile.isServerSide()) return;

        Object hatch = tile.getMetaTileEntity();
        if (!(hatch instanceof MTEHatch)) return;
        boolean laser = hatch instanceof IConnectsToEnergyTunnel;
        if (!laser && !(hatch instanceof IConnectsToDataPipe)) return;

        // Drop any connection made on the temporary front, then check the final front.
        refreshPipe(tile, before, laser);
        refreshPipe(tile, after, laser);
    }

    private static void refreshPipe(IGregTechTileEntity tile, ForgeDirection side, boolean laser) {
        if (side == null || side == ForgeDirection.UNKNOWN) return;
        IGregTechTileEntity neighbor = tile.getIGregTechTileEntityAtSide(side);
        if (neighbor == null) return;
        Object pipe = neighbor.getMetaTileEntity();
        // true keeps GT's recomputation local to this pipe. GT checks color and direction.
        if (laser && pipe instanceof MTEPipeLaser) ((MTEPipeLaser) pipe).updateNetwork(true);
        if (!laser && pipe instanceof MTEPipeData) ((MTEPipeData) pipe).updateNetwork(true);
    }

    public static boolean skip(BlockSpec spec, boolean checkTiles) {
        return spec.skipWhenCopying() && !(checkTiles && InteropConstants.FMP_BLOCK.matches(spec.getBlock(), 0));
    }

    public static boolean analyze(PendingBlock b, TileEntity tile, int flags) {
        if (InteropConstants.FMP_BLOCK.matches(b.getBlock(), 0)) {
            if (!(tile instanceof TileMultipart)) return false;
            b.mp = RedParts.capture((TileMultipart) tile);
            b.buildOrder = Math.max(100, b.buildOrder);
            return b.mp != null;
        }
        b.analyze(tile, flags);
        StickInventory.capture(b, tile);
        MTECircuitAssemblyLine machine = cal(tile);
        if (machine != null) CalCopy.capture(b, machine);
        return true;
    }

    static MTECircuitAssemblyLine cal(TileEntity tile) {
        if (!(tile instanceof IGregTechTileEntity)) return null;
        Object mte = ((IGregTechTileEntity) tile).getMetaTileEntity();
        return mte instanceof MTECircuitAssemblyLine ? (MTECircuitAssemblyLine) mte : null;
    }

    public static void includePart(List<ITileAnalysisIntegration> list, PendingBlock b) {
        if (b.mp != null) list.add(b.mp);
    }

    private static boolean sameHost(ImmutableBlockSpec existing, PendingBlock b) {
        if (existing.getBlock() != b.getBlock()) return false;
        return b.mp instanceof RedParts ||
            ((b.gt instanceof CalCopy || b.inventory instanceof StickInventory) && existing.getItemMeta() == b.spec.getItemMeta());
    }

    public static boolean existingForPlan(BlockSpec existing, PendingBlock b) {
        if (b.mp instanceof RedParts || (b.gt instanceof CalCopy || b.inventory instanceof StickInventory)) return sameHost(existing, b);
        return existing.isEquivalent(b.spec);
    }

    public static boolean existingForBuild(PendingBlock existing, PendingBlock b) {
        if (b.mp instanceof RedParts || (b.gt instanceof CalCopy || b.inventory instanceof StickInventory)) return sameHost(existing.spec, b);
        return PendingBlock.areEquivalent(existing, b);
    }

    // TileMultipart.addPart creates its own host. An empty FMP block is not a valid intermediate state.
    public static boolean skipVanillaPlacement(PendingBlock b) {
        return b.mp instanceof RedParts || b.spec.isAir();
    }

    // A network can change between MMInventory's simulation and its actual extraction.
    // Only spend the exact items returned, including subtype, count and NBT.
    static boolean take(IPseudoInventory inventory, ItemStack... items) {
        Map<ItemId, Long> needed = new LinkedHashMap<>();
        for (ItemStack item : items) needed.merge(ItemId.create(item), (long)item.field_77994_a, Long::sum);
        List<BigItemStack> request = new ArrayList<>();
        needed.forEach((id, count) -> request.add(BigItemStack.create(id, count)));
        List<BigItemStack> got = inventory.tryConsumeItems(request, 0).right();
        if (got == null) return false;
        for (BigItemStack item : got) needed.merge(item.getId(), -item.stackSize, Long::sum);
        if (needed.values().stream().allMatch(n -> n == 0L)) return true;
        inventory.givePlayerItems(got);
        return false;
    }
}
