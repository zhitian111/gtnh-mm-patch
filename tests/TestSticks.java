package lab;

import java.util.*;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import gregtech.api.enums.ItemList;
import gregtech.api.metatileentity.implementations.MTEHatchDataAccess;
import com.recursive_pineapple.matter_manipulator.common.building.*;
import com.recursive_pineapple.matter_manipulator.common.items.MMItemList;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.*;
import com.recursive_pineapple.matter_manipulator.common.networking.Messages;
import com.recursive_pineapple.matter_manipulator.common.utils.ItemId;
import com.recursive_pineapple.matter_manipulator.client.gui.RadialMenuBuilder;
import com.gtnewhorizons.modularui.api.screen.UIBuildContext;
import static gregtech.api.enums.MetaTileEntityIDs.*;
import static net.minecraftforge.common.util.ForgeDirection.*;

final class TestSticks extends TestMM {
    static ItemStack blank() { return ItemList.Tool_DataStick.get(1); }
    static ItemStack stick(int data) {
        ItemStack s=blank();
        NBTTagCompound tag=new NBTTagCompound();
        tag.func_74768_a("testData",data);
        s.func_77982_d(tag);
        return s;
    }
    static MTEHatchDataAccess hatch(int x) {
        return (MTEHatchDataAccess)TestTunnels.tile(x).getMetaTileEntity();
    }
    static ItemStack read(int x,int slot) { return hatch(x).getInventoryHandler().getStackInSlot(slot); }
    static void put(int x,int slot,ItemStack s) { hatch(x).getInventoryHandler().setStackInSlot(slot,s); }
    static void runSticks() throws Exception {
        y=118;
        p=new net.minecraftforge.common.util.FakePlayer(w,new com.mojang.authlib.GameProfile(UUID.randomUUID(),"StickLab")) {
            @Override public void func_145747_a(net.minecraft.util.IChatComponent message) {}
        };
        p.func_70107_b(7,y,0);
        state=new MMState();
        state.manipulator=(ItemMatterManipulator)MMItemList.MK3.get().func_77973_b();
        state.config.placeMode=MMState.PlaceMode.COPYING;
        TestTunnels.place(1,DATA_ACCESS_HATCH,EAST,3);
        put(1,2,stick(17));
        List<PendingBlock> off=copy(1,1,5);
        Map<ItemId,Long> planned=plan(off,true);
        ItemStack shell=TestTunnels.stack(DATA_ACCESS_HATCH);
        paste(off,shell,blank());
        check(planned.size()==1 && read(5,2)==null,"disabled copying requires only a hatch");
        checkMenu("关");
        toggle();
        checkMenu("开");
        List<PendingBlock> on=copy(1,1,6);
        planned=plan(on,true);
        check(planned.size()==2 && Long.valueOf(1).equals(planned.get(ItemId.create(blank()))),"plan blank stick");
        paste(on,shell,blank());
        check(ItemStack.func_77989_b(read(6,2),stick(17)) && read(6,2)!=read(1,2),"copied data");
        empty();
        check(plan(copy(1,1,6),false).isEmpty(),"no repeated cost");
        paste(copy(1,1,5),stick(18));
        check(read(5,2)==null && ItemStack.func_77989_b(p.field_71071_by.field_70462_a[1],stick(18)),"protect unrelated data");
        paste(copy(1,1,5),stick(17));
        empty();
        check(ItemStack.func_77989_b(read(5,2),stick(17)),"exact match");
        put(5,2,stick(99));
        paste(copy(1,1,5),blank());
        check(ItemStack.func_77989_b(read(5,2),stick(99)) && p.field_71071_by.field_70462_a[1]!=null,"conflict");
        put(5,2,null);
        TestTunnels.tile(5).setActive(true);
        paste(copy(1,1,5),blank());
        check(read(5,2)==null && p.field_71071_by.field_70462_a[1]!=null,"busy");
        TestTunnels.tile(5).setActive(false);
        check(Long.valueOf(1).equals(plan(copy(1,1,5),false).get(ItemId.create(blank()))),"existing hatch missing stick");
        paste(copy(1,1,5),blank());
        empty();
        TestTunnels.place(2,ADVANCED_DATA_ACCESS_HATCH,EAST,3);
        TestTunnels.place(3,AUTOMATABLE_DATA_ACCESS_HATCH,EAST,3);
        put(2,15,stick(22)); put(3,12,stick(33));
        paste(copy(2,3,7),TestTunnels.stack(ADVANCED_DATA_ACCESS_HATCH),
            TestTunnels.stack(AUTOMATABLE_DATA_ACCESS_HATCH),blank(),blank());
        empty();
        ItemStack recipe=blank();
        check(gregtech.api.util.AssemblyLineUtils.setAssemblyLineRecipeOnDataStick(recipe,
            gregtech.api.util.GTRecipe.RecipeAssemblyLine.sAssemblylineRecipes.get(0)),"GT recipe");
        put(1,2,recipe);
        TestTunnels.place(9,DATA_ACCESS_HATCH,EAST,3);
        check(hatch(9).getAssemblyLineRecipes().isEmpty(),"prime recipe cache");
        state.config.arraySpan=new org.joml.Vector3i(1,0,0);
        List<PendingBlock> array=copy(1,1,9);
        check(Long.valueOf(2).equals(plan(array,false).get(ItemId.create(blank()))),"array stick cost");
        paste(array,shell,blank(),blank());
        empty();
        state.config.arraySpan=null;
        check(ItemStack.func_77989_b(recipe,read(9,2)) && ItemStack.func_77989_b(recipe,read(10,2))
            && read(9,2).func_77978_p()!=read(10,2).func_77978_p(),"independent recipe copies");
        System.out.println("MMLAB GT recipe array copy OK");
        persistedSticks();
        toggle();
        paste(copy(1,1,6),blank());
        check(read(6,2)!=null && p.field_71071_by.field_70462_a[1]!=null,"off preserves sticks");
        System.out.println("MMLAB stick toggle, plan, paste, conflict, retry OK");
    }
    static void persistedSticks() {
        y=118;
        check(!hatch(9).getAssemblyLineRecipes().isEmpty() && !hatch(10).getAssemblyLineRecipes().isEmpty(),
            "GT must read installed recipes without reopening the GUI");
        check(ItemStack.func_77989_b(read(5,2),stick(17)) && ItemStack.func_77989_b(read(6,2),stick(17))
            && ItemStack.func_77989_b(read(7,15),stick(22)) && ItemStack.func_77989_b(read(8,12),stick(33)),"physical data hatches");
    }
    static void checkMenu(String suffix) throws Exception {
        ItemStack tool=MMItemList.MK3.get();
        RadialMenuBuilder menu=new RadialMenuBuilder(null);
        java.lang.reflect.Method add=ItemMatterManipulator.class.getDeclaredMethod("addCopyingOptions",
            RadialMenuBuilder.class,UIBuildContext.class,ItemStack.class,MMState.class);
        add.setAccessible(true);
        add.invoke(tool.func_77973_b(),menu,null,tool,state);
        String label=menu.options.get(menu.options.size()-1).label.get();
        check(label.startsWith("复制闪存") && label.endsWith(suffix),"radial menu state");
    }
    static void toggle() {
        ItemStack tool=MMItemList.MK3.get();
        ItemMatterManipulator.setState(tool,state);
        p.field_71071_by.field_70462_a[p.field_71071_by.field_70461_c]=tool;
        Messages msg=Messages.valueOf("ToggleDataSticks");
        msg.handle(p,msg.getNewPacket());
        state=ItemMatterManipulator.getState(tool);
    }
}
