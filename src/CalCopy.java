package com.recursive_pineapple.matter_manipulator.common.building;

import java.lang.reflect.Method;
import java.util.List;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.ForgeDirection;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import bartworks.common.tileentities.multis.MTECircuitAssemblyLine;
import bartworks.system.material.CircuitGeneration.BWMetaItems;
import com.recursive_pineapple.matter_manipulator.common.building.BlockAnalyzer.IBlockApplyContext;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.Transform;
import com.recursive_pineapple.matter_manipulator.common.utils.MMUtils;

/** Extra material and configuration on top of the normal GT facing, covers and modes. */
final class CalCopy implements ITileAnalysisIntegration {
    private final ITileAnalysisIntegration gt;
    private final ItemStack imprint;

    private CalCopy(ITileAnalysisIntegration gt, ItemStack imprint) {
        this.gt = gt;
        this.imprint = imprint;
    }

    static void capture(PendingBlock b, MTECircuitAssemblyLine machine) {
        // BlockSpec already cached the tagged stack during skipWhenCopying. Replace the
        // copy's spec, including the empty Type:{} case, without touching the world spec.
        BlockSpec source = (BlockSpec)b.spec;
        BlockSpec blank = new BlockSpec().setObject(source.getItem(), source.getItemMeta());
        blank.properties = source.properties;
        b.spec = blank;
        ItemStack imprint = read(machine);
        b.gt = new CalCopy(b.gt, imprint);
        if (imprint != null && b.inventory != null) b.inventory = new CalInventory(b.inventory);
    }

    /** compatible() has already checked the slot. During a dry run the matching
     * imprint is still there, but it will have been consumed before inventory sync. */
    private static final class CalInventory extends InventoryAnalysis {
        CalInventory(InventoryAnalysis inventory) {
            mItems = inventory.mItems;
            mFuzzy = inventory.mFuzzy;
        }

        @Override
        public boolean apply(IBlockApplyContext ctx, IInventory inv, boolean consume, boolean simulate) {
            MTECircuitAssemblyLine cal = CopySupport.cal(ctx.getTileEntity());
            if (simulate && cal != null && !cal.isImprinted() && cal.getControllerSlot() != null) {
                int slot = cal.getControllerSlotIndex();
                InventoryAnalysis view = super.clone();
                if (mItems[slot] != null) mItems[slot].getStack(ctx, consume);
                view.mItems[slot] = PortableItemStack.withNBT(cal.getControllerSlot());
                return view.apply(ctx, inv, consume, true);
            }
            return super.apply(ctx, inv, consume, simulate);
        }

        @Override
        protected CalInventory clone() { return new CalInventory(super.clone()); }
    }

    private static ItemStack read(MTECircuitAssemblyLine machine) {
        if (!machine.isImprinted()) return null;
        NBTTagCompound tag = new NBTTagCompound();
        machine.setItemNBT(tag);
        NBTTagCompound type = tag.func_74775_l("Type");
        return BWMetaItems.getCircuitParts().getStackWithNBT((NBTTagCompound)type.func_74737_b(), 0, 1);
    }

    public boolean getRequiredItemsForNewBlock(IBlockApplyContext ctx) {
        if (imprint != null) ctx.tryConsumeItems(imprint);
        return gt == null || gt.getRequiredItemsForNewBlock(ctx);
    }

    public boolean getRequiredItemsForExistingBlock(IBlockApplyContext ctx) {
        MTECircuitAssemblyLine machine = CopySupport.cal(ctx.getTileEntity());
        if (!compatible(ctx, machine)) return false;
        if (needsImprint(machine) && machine.getControllerSlot() == null) ctx.tryConsumeItems(imprint);
        if (!(gt instanceof GTAnalysisResult)) return gt == null || gt.getRequiredItemsForExistingBlock(ctx);

        // GT's only incremental materials here are covers. MM 0.0.51 mistakes
        // NO_COVER for an installed cover and checks the old front. CAL accepts
        // covers on every side except its final front, just as during gt.apply.
        GTAnalysisResult settings = (GTAnalysisResult) gt;
        IGregTechTileEntity tile = machine.getBaseMetaTileEntity();
        ForgeDirection front = settings.mGTFacing != null ? settings.mGTFacing.getDirection()
            : settings.mGTFront != null ? settings.mGTFront : tile.getFrontFacing();
        for (ForgeDirection side : ForgeDirection.VALID_DIRECTIONS) {
            CoverData data = settings.mCovers == null ? null : settings.mCovers[side.ordinal()];
            ItemStack wanted = data == null || side == front ? null : data.getCoverStack();
            ItemStack current = tile.hasCoverAtSide(side) ? tile.getCoverItemAtSide(side) : null;
            if (ItemStack.func_77989_b(current, wanted)) continue;
            if (current != null) ctx.givePlayerItems(current);
            if (wanted != null) ctx.tryConsumeItems(wanted);
        }
        return true;
    }

    public boolean apply(IBlockApplyContext ctx) {
        MTECircuitAssemblyLine machine = CopySupport.cal(ctx.getTileEntity());
        if (!compatible(ctx, machine)) return false;

        // Missing stock must not suppress GT's alignment, cover and settings pass.
        // Still stop inventory sync if the imprint wasn't installed.
        boolean ready = !needsImprint(machine) || install(ctx, machine, machine.getControllerSlot());
        boolean applied = gt == null || gt.apply(ctx);
        return ready && applied;
    }

    private boolean needsImprint(MTECircuitAssemblyLine machine) {
        return imprint != null && !machine.isImprinted();
    }

    private boolean compatible(IBlockApplyContext ctx, MTECircuitAssemblyLine machine) {
        if (machine == null) return false;
        if (machine.isImprinted()) {
            if (MMUtils.areStacksBasicallyEqual(read(machine), imprint)) return true;
            ctx.warn("CAL already has a different permanent imprint");
            return false;
        }
        if (imprint == null) return true;
        ItemStack slot = machine.getControllerSlot();
        if (slot != null && (!MMUtils.areStacksBasicallyEqual(slot, imprint) || slot.field_77994_a != 1)) {
            ctx.warn("CAL controller slot occupied");
            return false;
        }
        return true;
    }

    private boolean install(IBlockApplyContext ctx, MTECircuitAssemblyLine machine, ItemStack slot) {
        // This version of BartWorks exposes no public method for immediate imprinting.
        // Use the same single-use operation as its left click and checkProcessing paths.
        Method apply;
        try {
            apply = MTECircuitAssemblyLine.class.getDeclaredMethod("imprintMachine", ItemStack.class);
            apply.setAccessible(true);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            ctx.error("CAL imprint API unavailable");
            return false;
        }
        if (slot == null && !CopySupport.take(ctx, imprint)) {
            ctx.warn("Missing CAL imprint: " + imprint.func_82833_r());
            return false;
        }
        int index = machine.getControllerSlotIndex();
        ItemStack input = slot == null ? imprint.func_77946_l() : slot;
        machine.mInventory[index] = input;
        try {
            apply.invoke(machine, input);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            ctx.error("CAL imprint failed: " + ex.getClass().getSimpleName());
        } finally {
            // A block update may throw after GT has already consumed the imprint.
            if (!machine.isImprinted() && slot == null && machine.mInventory[index] == input) {
                machine.mInventory[index] = null;
                ctx.givePlayerItems(imprint.func_77946_l());
            }
            ctx.getTileEntity().func_70296_d();
        }
        return machine.isImprinted() && MMUtils.areStacksBasicallyEqual(read(machine), imprint);
    }

    public void transform(Transform t) { if (gt != null) gt.transform(t); }
    public void migrate() { if (gt != null) gt.migrate(); }
    public void getItemTag(NBTTagCompound tag) { if (gt != null) gt.getItemTag(tag); }
    public void getItemDetails(List<String> details) { if (gt != null) gt.getItemDetails(details); }
    public CalCopy clone() {
        return new CalCopy(gt == null ? null : gt.clone(), ItemStack.func_77944_b(imprint));
    }
}
