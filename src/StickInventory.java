package com.recursive_pineapple.matter_manipulator.common.building;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentText;
import gregtech.api.enums.ItemList;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.implementations.MTEHatchDataAccess;
import com.recursive_pineapple.matter_manipulator.client.gui.RadialMenuBuilder;
import com.recursive_pineapple.matter_manipulator.common.building.BlockAnalyzer.IBlockApplyContext;
import com.recursive_pineapple.matter_manipulator.common.building.providers.IItemProvider;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.ItemMatterManipulator;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.MMState;
import com.recursive_pineapple.matter_manipulator.common.networking.Messages;

/** Only physical data hatches. Optical and wireless receivers have virtual inventories. */
public final class StickInventory extends InventoryAnalysis {
    public interface Setting {
        int copyDataSticks();
        void copyDataSticks(int value);
    }

    public static void menu(RadialMenuBuilder menu, MMState state) {
        String label=((Setting)state).copyDataSticks()==1 ? "复制闪存 §a开" : "复制闪存 §7关";
        menu.option().label(label).onClicked(() -> Messages.valueOf("ToggleDataSticks").sendToServer()).done();
    }

    // Messages.simple loads and saves the held tool's state on the server.
    public static void toggle(EntityPlayer player, ItemStack tool, ItemMatterManipulator item, MMState state) {
        if (state.config.placeMode!=MMState.PlaceMode.COPYING) return;
        Setting setting=(Setting)state;
        boolean enable=setting.copyDataSticks()!=1;
        setting.copyDataSticks(enable?1:0);
        player.func_145747_a(new ChatComponentText(enable?"§a复制闪存已开启，每份数据消耗一枚空白闪存":"§7复制闪存已关闭"));
    }

    public static void configure(BlockAnalyzer.RegionAnalysis region, MMState state) {
        if (((Setting)state).copyDataSticks()==1) return;
        for (PendingBlock block:region.blocks)
            if (block.inventory instanceof StickInventory) block.inventory=null;
    }

    private static MTEHatchDataAccess hatch(TileEntity tile) {
        if (!(tile instanceof IGregTechTileEntity)) return null;
        Object m=((IGregTechTileEntity)tile).getMetaTileEntity();
        return m!=null && m.getClass()==MTEHatchDataAccess.class ? (MTEHatchDataAccess)m : null;
    }

    static void capture(PendingBlock block,TileEntity tile) {
        MTEHatchDataAccess h=hatch(tile);
        if (h==null) return;
        ItemStack[] slots=new ItemStack[h.getInventoryHandler().getSlots()];
        for (int i=0;i<slots.length;i++) {
            ItemStack s=h.getInventoryHandler().getStackInSlot(i);
            if (s!=null && s.field_77994_a==1 && ItemList.Tool_DataStick.isStackEqual(s,false,true))
                slots[i]=s.func_77946_l();
        }
        block.inventory=new StickInventory(slots);
    }

    private final ItemStack[] data;
    private StickInventory(ItemStack[] slots) {
        data=slots;
        // MM reads mItems directly for a new block's bill of materials.
        mItems=new IItemProvider[slots.length];
        for (int i=0;i<slots.length;i++)
            if (slots[i]!=null) mItems[i]=PortableItemStack.withNBT(ItemList.Tool_DataStick.get(1));
    }

    @Override protected StickInventory clone() {
        // Snapshots are immutable. Every installed stick receives its own deep copy.
        return new StickInventory(data);
    }

    @Override public boolean apply(IBlockApplyContext ctx,IInventory inventory,boolean consume,boolean simulate) {
        MTEHatchDataAccess h=hatch(ctx.getTileEntity());
        if (h==null || h.getInventoryHandler().getSlots()!=data.length) return false;
        boolean ok=true;
        for (int i=0;i<data.length;i++) {
            ItemStack desired=data[i];
            if (desired==null) continue;
            ItemStack actual=h.getInventoryHandler().getStackInSlot(i);
            if (ItemStack.func_77989_b(actual,desired)) continue;
            if (actual!=null || h.getBaseMetaTileEntity().isActive()) {
                ctx.warn("数据访问仓忙碌或闪存槽已占用 #"+(i+1));
                ok=false;
                continue;
            }
            ItemStack blank=ItemList.Tool_DataStick.get(1);
            if (simulate) {
                if (consume) ctx.tryConsumeItems(blank);
                continue;
            }
            if (!consume) return false;
            boolean exact=CopySupport.take(ctx,desired);
            if (!exact && !CopySupport.take(ctx,blank)) {
                ctx.warn("缺少空白闪存 #"+(i+1));
                ok=false;
                continue;
            }
            ItemStack copy=desired.func_77946_l();
            try {
                if (h.getInventoryHandler().getStackInSlot(i)!=null || h.getBaseMetaTileEntity().isActive()) {
                    ok=false;
                    continue;
                }
                h.getInventoryHandler().setStackInSlot(i,copy);
                inventory.func_70296_d();
            } finally {
                if (h.getInventoryHandler().getStackInSlot(i)!=copy)
                    ctx.givePlayerItems(exact?desired.func_77946_l():blank);
            }
        }
        return ok;
    }
}
