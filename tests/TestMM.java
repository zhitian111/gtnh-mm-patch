package lab;

import java.util.*;
import net.minecraft.world.*;
import net.minecraft.item.*;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.util.*;
import gregtech.api.enums.MetaTileEntityIDs;
import gregtech.api.GregTechAPI;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import bartworks.common.tileentities.multis.MTECircuitAssemblyLine;
import bartworks.system.material.CircuitGeneration.*;
import codechicken.multipart.*;
import codechicken.lib.vec.BlockCoord;
import mrtjp.projectred.transmission.*;
import mrtjp.projectred.integration.ComboGatePart;
import mrtjp.projectred.integration.GateDefinition;
import mrtjp.projectred.illumination.*;
import com.recursive_pineapple.matter_manipulator.common.building.*;
import com.recursive_pineapple.matter_manipulator.common.items.MMItemList;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.*;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.ItemMatterManipulator.ManipulatorTier;
import com.recursive_pineapple.matter_manipulator.common.utils.ItemId;

public class TestMM {
    static WorldServer w = DimensionManager.getWorld(0);
    static FakePlayer p = FakePlayerFactory.getMinecraft(w);
    static int id = MetaTileEntityIDs.CircuitAssemblyLine.ID;
    static ItemStack core = new ItemStack(GregTechAPI.sBlockMachines, 1, id);
    static ItemStack imprint = BWMetaItems.getCircuitParts().getStackWithNBT(
        CircuitImprintLoader.getTagFromStack(gregtech.api.enums.ItemList.Circuit_Integrated_Good.get(1)), 0, 1);
    static MMState state = new MMState();
    static ManipulatorTier tier = ManipulatorTier.Tier3;
    static int y=100;
    static void check(boolean ok, String what) { if(!ok) throw new AssertionError(what); }
    static MTECircuitAssemblyLine cal(int x) {
        return (MTECircuitAssemblyLine)((IGregTechTileEntity)w.func_147438_o(x,y,0)).getMetaTileEntity();
    }
    static void coreAt(int x) throws Exception {
        ItemBlock item = (ItemBlock)core.func_77973_b();
        item.getClass().getMethod("placeBlockAt",ItemStack.class, net.minecraft.entity.player.EntityPlayer.class,
            World.class,int.class,int.class,int.class,int.class,float.class,float.class,float.class,int.class)
            .invoke(item,core.func_77946_l(),p,w,x,y,0,1,0f,0f,0f,id);
        check(!cal(x).isImprinted(),"blank core");
    }
    static List<PendingBlock> copy(int a,int b,int c) {
        state.config.placeMode = MMState.PlaceMode.COPYING;
        state.config.coordA=new Location(w,a,y,0);
        state.config.coordB=new Location(w,b,y,0);
        state.config.coordC=new Location(w,c,y,0);
        return state.getPendingBlocks(tier,w);
    }
    static Map<ItemId,Long> plan(List<PendingBlock> blocks, boolean scratch) {
        Map<ItemId,Long> items=BlockAnalyzer.getRequiredItemsForBuild(p,blocks,scratch).requiredItems;
        for(ItemId i:items.keySet()) System.out.println("MMLAB item "+items.get(i)+" "+i.getItemStack()+" "+i.getItemStack().func_77978_p());
        return items;
    }
    static void paste(List<PendingBlock> blocks, ItemStack... supply) {
        ItemStack tool=MMItemList.MK3.get();
        state.manipulator=(ItemMatterManipulator)tool.func_77973_b();
        state.manipulator.charge(tool,1e9,10,true,false);
        ItemStack[] inv=p.field_71071_by.field_70462_a;
        Arrays.fill(inv,null);
        for(int i=0;i<supply.length;i++) inv[i+1]=supply[i].func_77946_l();
        blocks.sort(PendingBlock.getComparator());
        PendingBuild job=new PendingBuild(p,state,tier,blocks);
        for(int i=0;i<blocks.size()+1;i++) job.tryPlaceBlocks(tool,p);
        job.onStopped();
        System.out.println("MMLAB remaining "+Arrays.asList(inv).subList(1,supply.length+1));
    }
    static TMultiPart partAt(int x) {
        TileMultipart tile=(TileMultipart)w.func_147438_o(x,y,0);
        check(tile!=null && tile.jPartList().size()==1,"expected one part at "+x);
        return tile.jPartList().get(0);
    }
    static void empty() {
        for(ItemStack i:p.field_71071_by.field_70462_a) check(i==null,"leftover "+i);
    }
    static boolean correct(int x) {
        NBTTagCompound tag=new NBTTagCompound();
        cal(x).setItemNBT(tag);
        return tag.func_74775_l("Type").equals(imprint.func_77978_p()) && cal(x).getControllerSlot()==null;
    }
    public static void persisted() {
        w.func_72964_e(0,0);
        check(correct(6) && correct(13) && correct(14),"persisted CAL");
        check(((TileMultipart)w.func_147438_o(7,y,0)).jPartList().size()==2,"persisted multipart");
        check(((ComboGatePart)partAt(12)).shape()==3,"persisted repeater");
        w.func_147449_b(7,y,1,Blocks.field_150451_bX);
        check(((FramedRedwirePart)partAt(8)).getSignal()>0,"power after reload");
        w.func_147468_f(7,y,1);
        check(((FramedRedwirePart)partAt(8)).getSignal()==0,"off after reload");
        System.out.println("MMLAB reload OK");
    }
    public static void run() throws Exception {
        if (new java.io.File("test.reload").isFile()) persisted();
        p.func_70107_b(7,y,0);
        w.func_147468_f(7,y,1);
        for(int x=0;x<16;x++) {
            w.func_147468_f(x,y,0);
            w.func_147449_b(x,y-1,0,Blocks.field_150348_b);
        }
        coreAt(1);
        p.field_71071_by.field_70462_a[0]=imprint.func_77946_l();
        cal(1).onLeftclick((IGregTechTileEntity)w.func_147438_o(1,y,0),p);
        check(cal(1).isImprinted(),"source CAL");
        RedAlloyWirePart wire=new RedAlloyWirePart();
        wire.setSide(0);
        TileMultipart.addPart(w,new BlockCoord(2,y,0),wire);
        FramedRedAlloyWirePart framed=new FramedRedAlloyWirePart();
        TileMultipart.addPart(w,new BlockCoord(3,y,0),framed);
        for(TMultiPart part:new TMultiPart[]{wire,framed}) {
            NBTTagCompound tag=new NBTTagCompound();
            part.save(tag);
            System.out.println("MMLAB source "+part.getType()+" "+tag+" "+part.getDrops());
        }
        List<PendingBlock> blocks=copy(1,3,6);
        Map<ItemId,Long> items=plan(blocks,true);
        System.out.println("MMLAB blocks="+blocks.size()+" core="+items.get(ItemId.create(core))+" imprint="+items.get(ItemId.create(imprint)));
        paste(blocks,core,imprint,wire.getDrops().get(0),framed.getDrops().get(0));
        System.out.println("MMLAB target "+w.func_147438_o(6,y,0)+" "+w.func_147438_o(7,y,0)+" "+w.func_147438_o(8,y,0));
        check(blocks.size()==3 && items.size()==4 && Long.valueOf(1).equals(items.get(ItemId.create(core)))
            && Long.valueOf(1).equals(items.get(ItemId.create(imprint))),"expected core + imprint + wire + framed wire");

        empty();
        check(correct(1) && correct(6),"imprint applied exactly once");
        check(partAt(7) instanceof RedAlloyWirePart && partAt(8) instanceof FramedRedAlloyWirePart,"wire types");
        check(plan(copy(1,3,6),false).isEmpty(),"incremental plan");
        paste(copy(1,3,6),core,imprint,wire.getDrops().get(0),framed.getDrops().get(0));
        ItemStack[] inv=p.field_71071_by.field_70462_a;
        for(int i=1;i<=4;i++) check(inv[i]!=null && inv[i].field_77994_a==1,"repeat consumed "+i);
        ItemStack wrong=BWMetaItems.getCircuitParts().getStackWithNBT(
            CircuitImprintLoader.getTagFromStack(new ItemStack(Blocks.field_150348_b)),0,1);
        paste(copy(1,1,9),core,wrong);
        check(inv[1]==null && inv[2]!=null && !cal(9).isImprinted(),"wrong imprint");
        check(plan(copy(1,1,9),false).equals(Collections.singletonMap(ItemId.create(imprint),1L)),"retry plan");
        paste(copy(1,1,9),imprint);
        empty();
        check(correct(9),"retrofit");
        coreAt(4);
        paste(copy(4,4,10),core);
        empty();
        check(!cal(10).isImprinted(),"blank CAL");
        inv[0]=wrong.func_77946_l();
        cal(10).onLeftclick((IGregTechTileEntity)w.func_147438_o(10,y,0),p);
        paste(copy(1,1,10),imprint);
        check(inv[1]!=null && cal(10).isImprinted() && !correct(10),"conflicting imprint");
        w.func_147468_f(11,y-1,0);
        paste(copy(2,2,11),wire.getDrops().get(0));
        check(inv[1]!=null && w.func_147437_c(11,y,0),"unsupported wire");
        paste(copy(3,3,11),framed.getDrops().get(0));
        empty();
        check(partAt(11) instanceof FramedRedAlloyWirePart,"unsupported frame");
        paste(copy(2,2,12));
        check(w.func_147437_c(12,y,0),"missing wire leaves air");
        ComboGatePart gate=new ComboGatePart();
        gate.preparePlacement(p,new BlockCoord(5,y,0),1,GateDefinition.Repeater().meta());
        gate.setShape(3);
        gate.setRotation(1);
        TileMultipart.addPart(w,new BlockCoord(5,y,0),gate);
        ItemStack gateItem=gate.getDrops().iterator().next();
        state.getTransform().rotate(ForgeDirection.UP,1);
        paste(copy(5,5,12),gateItem);
        empty();
        ComboGatePart result=(ComboGatePart)partAt(12);
        check(result.side()==0 && result.rotation()!=gate.rotation() && result.shape()==3 && result.subID()==gate.subID(),"gate transform");
        state.config.transform=null;
        state.config.arraySpan=new org.joml.Vector3i(1,0,0);
        List<PendingBlock> array=copy(1,1,13);
        check(plan(array,true).get(ItemId.create(imprint))==2L,"array planning");
        paste(array,core,core,imprint,imprint);
        empty();
        check(correct(13) && correct(14),"array CAL");
        state.config.arraySpan=null;
        check(((RedwirePart)partAt(7)).getSignal()==0,"initially off");
        w.func_147449_b(7,y,1,Blocks.field_150451_bX);
        check(((RedwirePart)partAt(7)).getSignal()==255,"powered wire");
        w.func_147468_f(7,y,1);
        check(((RedwirePart)partAt(7)).getSignal()==0,"off after power removed");
        w.func_147468_f(15,y-1,0);
        copy(2,2,15);
        state.config.coordB.y--;
        List<PendingBlock> support=state.getPendingBlocks(tier,w);
        paste(support,new ItemStack(Blocks.field_150348_b),wire.getDrops().get(0));
        empty();
        check(partAt(15) instanceof RedAlloyWirePart,"support built first");
        paste(copy(3,3,7),framed.getDrops().get(0));
        empty();
        check(((TileMultipart)w.func_147438_o(7,y,0)).jPartList().size()==2,"merge multipart");
        w.func_147449_b(7,y,1,Blocks.field_150451_bX);
        System.out.println("MMLAB framed signal "+((FramedRedwirePart)partAt(8)).getSignal());
        check(((FramedRedwirePart)partAt(8)).getSignal()>0,"power reached adjacent frame");
        w.func_147468_f(7,y,1);
        check(((FramedRedwirePart)partAt(8)).getSignal()==0,"frame off");
        paste(copy(7,7,0),wire.getDrops().get(0),framed.getDrops().get(0));
        empty();
        check(((TileMultipart)w.func_147438_o(0,y,0)).jPartList().size()==2,"two parts copied");
        check(plan(copy(7,7,0),false).isEmpty(),"multipart increment");
        y=102;
        for(int x=0;x<16;x++) {
            w.func_147468_f(x,y,0);
            w.func_147449_b(x,y-1,0,Blocks.field_150348_b);
        }
        BaseLightPart light=LightObjCage$.MODULE$.createPart();
        light.preparePlacement(0,6,true);
        TileMultipart.addPart(w,new BlockCoord(0,y,0),light);
        w.func_147449_b(1,y,-1,Blocks.field_150348_b);
        w.func_147449_b(6,y,-1,Blocks.field_150348_b);
        LightButtonPart button=new LightButtonPart(3);
        button.colorMeta_$eq((byte)4);
        TileMultipart.addPart(w,new BlockCoord(1,y,0),button);
        InsulatedRedAlloyPart insulated=new InsulatedRedAlloyPart();
        insulated.setSide(0);
        insulated.colour_$eq((byte)4);
        TileMultipart.addPart(w,new BlockCoord(2,y,0),insulated);
        BundledCablePart bundled=new BundledCablePart();
        bundled.setSide(0);
        bundled.colour_$eq((byte)7);
        TileMultipart.addPart(w,new BlockCoord(3,y,0),bundled);
        List<PendingBlock> extra=copy(0,3,5);
        check(plan(extra,true).size()==4,"light, button, insulated, bundled");
        paste(extra,light.getDrops().get(0),button.getDrops().get(0),insulated.getDrops().get(0),bundled.getDrops().get(0));
        empty();
        check(((BaseLightPart)partAt(5)).inverted() && ((BaseLightPart)partAt(5)).meta()==6,"light");
        check(((LightButtonPart)partAt(6)).colorMeta()==4,"button");
        check(((InsulatedRedAlloyPart)partAt(7)).colour()==4,"insulated");
        check(((BundledCablePart)partAt(8)).colour()==7,"bundled");
        check(plan(copy(0,3,5),false).isEmpty(),"extra increment");
        coreAt(9);
        IGregTechTileEntity source=(IGregTechTileEntity)w.func_147438_o(9,y,0);
        source.setFrontFacing(ForgeDirection.WEST);
        ItemStack cover=gregtech.api.enums.ItemList.Cover_ActivityDetector.get(1);
        gregtech.api.covers.CoverRegistry.getCoverPlacer(cover).placeCover(p,cover.func_77946_l(),source,ForgeDirection.UP);
        check(source.hasCoverAtSide(ForgeDirection.UP),"source cover");
        paste(copy(9,9,10),core,cover);
        empty();
        IGregTechTileEntity dest=(IGregTechTileEntity)w.func_147438_o(10,y,0);
        check(dest.getFrontFacing()==source.getFrontFacing() && dest.hasCoverAtSide(ForgeDirection.UP),"GT facing and cover");
        ItemStack cable=appeng.api.AEApi.instance().definitions().parts().cableGlass()
            .stack(appeng.api.util.AEColor.Transparent,1);
        w.func_147449_b(11,y,0,InteropConstants.AE_BLOCK_CABLE.getBlock());
        appeng.api.parts.IPartHost host=(appeng.api.parts.IPartHost)w.func_147438_o(11,y,0);
        check(host.addPart(cable.func_77946_l(),ForgeDirection.UNKNOWN,p)!=null,"source AE cable");
        paste(copy(11,11,12),cable);
        empty();
        appeng.api.parts.IPartHost pasted=(appeng.api.parts.IPartHost)w.func_147438_o(12,y,0);
        check(pasted.getPart(ForgeDirection.UNKNOWN)!=null,"AE cable");
        y=100;
        w.func_147468_f(4,y,0);
        coreAt(4);
        cal(4).mInventory[cal(4).getControllerSlotIndex()]=imprint.func_77946_l();
        List<PendingBlock> preloaded=copy(1,1,4);
        preloaded.addAll(copy(1,1,16));
        w.func_147468_f(16,y,0);
        check(Long.valueOf(1).equals(plan(preloaded,false).get(ItemId.create(imprint))),"preloaded CAL must not refund its imprint to next position");
        paste(copy(1,1,4));
        check(correct(4),"preloaded imprint");
        empty();
        // Full inventory and cancel between the controller batch and the wires.
        y=104;
        for(int x=0;x<4;x++) {
            w.func_147468_f(x,y,0);
            w.func_147449_b(x,y-1,0,Blocks.field_150348_b);
        }
        y=100;
        List<PendingBlock> jobBlocks=copy(1,3,0);
        for(PendingBlock block:jobBlocks) block.y=104;
        jobBlocks.sort(PendingBlock.getComparator());
        ItemStack tool=MMItemList.MK3.get();
        state.manipulator.charge(tool,1e9,10,true,false);
        for(int i=0;i<inv.length;i++) inv[i]=new ItemStack(Blocks.field_150348_b,64);
        inv[1]=core.func_77946_l();
        inv[2]=imprint.func_77946_l();
        inv[3]=wire.getDrops().get(0).func_77946_l();
        inv[4]=framed.getDrops().get(0).func_77946_l();
        PendingBuild cancel=new PendingBuild(p,state,tier,jobBlocks);
        cancel.tryPlaceBlocks(tool,p);
        cancel.onStopped();
        y=104;
        check(correct(0) && inv[1]==null && inv[2]==null,"controller batch completed");
        check(inv[3]!=null && inv[4]!=null && w.func_147437_c(1,y,0) && w.func_147437_c(2,y,0),"cancel left wires untouched");
        check(state.manipulator.getCharge(tool)<1e9,"MM used power");
        System.out.println("MMLAB checked repeat, missing, conflict, support, gate, array");
    }
}
