package lab;

import java.util.List;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraftforge.common.util.ForgeDirection;
import static net.minecraftforge.common.util.ForgeDirection.*;
import gregtech.api.GregTechAPI;
import gregtech.api.enums.MetaTileEntityIDs;
import static gregtech.api.enums.MetaTileEntityIDs.*;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.MetaTileEntity;
import tectech.thing.metaTileEntity.pipe.MTEPipeData;
import tectech.thing.metaTileEntity.pipe.MTEPipeLaser;
import com.recursive_pineapple.matter_manipulator.common.building.*;
import com.recursive_pineapple.matter_manipulator.common.data.WeightedSpecList;
import com.recursive_pineapple.matter_manipulator.common.items.MMItemList;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.*;

/** Exercise exchanges on existing, already initialized pipes, before a world reload can repair them. */
final class TestTunnels extends TestMM {
    static IGregTechTileEntity tile(int x) {
        return (IGregTechTileEntity)w.func_147438_o(x,y,0);
    }

    static ItemStack stack(MetaTileEntityIDs type) {
        return new ItemStack(GregTechAPI.sBlockMachines,1,type.ID);
    }

    static void place(int x, MetaTileEntityIDs type, ForgeDirection face, int dye) throws Exception {
        w.func_147468_f(x,y,0);
        ItemStack item=stack(type);
        item.func_77973_b().getClass().getMethod("placeBlockAt",ItemStack.class,net.minecraft.entity.player.EntityPlayer.class,
            net.minecraft.world.World.class,int.class,int.class,int.class,int.class,float.class,float.class,float.class,int.class)
            .invoke(item.func_77973_b(),item,p,w,x,y,0,1,0f,0f,0f,type.ID);
        if(face!=UNKNOWN) tile(x).setFrontFacing(face);
        tile(x).setColorization((byte)dye);
    }

    private static WeightedSpecList pick(int x) {
        return new WeightedSpecList(BlockSpec.fromPickBlock(w,p,
            new MovingObjectPosition(x,y,0,1,Vec3.func_72443_a(x+.5,y+.5,.5))));
    }

    private static void exchange(int x, MetaTileEntityIDs upgrade) throws Exception {
        ForgeDirection face=tile(x).getFrontFacing();
        byte dye=tile(x).getColorization();
        place(15,upgrade,NORTH,-1);
        state=new MMState();
        state.manipulator=(ItemMatterManipulator)MMItemList.MK3.get().func_77973_b();
        state.config.placeMode=MMState.PlaceMode.EXCHANGING;
        state.config.removeMode=MMState.BlockRemoveMode.ALL;
        state.config.coordA=new Location(w,x,y,0);
        state.config.coordB=new Location(w,x,y,0);
        state.config.replaceWhitelist=pick(x);
        state.config.replaceWith=pick(15);
        List<PendingBlock> blocks=state.getPendingBlocks(tier,w);
        check(blocks.size()==1,"exchange plan "+upgrade);
        paste(blocks,stack(upgrade));
        check(tile(x).getMetaTileID()==upgrade.ID && tile(x).getFrontFacing()==face &&
            tile(x).getColorization()==dye,"exchange "+upgrade+" at "+x+","+y+" got "+tile(x).getMetaTileID()+
                " face="+tile(x).getFrontFacing()+" dye="+tile(x).getColorization());
    }

    private static void feed(int last) {
        MetaTileEntity source=(MetaTileEntity)tile(1).getMetaTileEntity();
        ((MetaTileEntity)tile(last).getMetaTileEntity()).setEUVar(0);
        source.setEUVar(source.maxEUStore());
    }

    private static void laser(int tick, int last, boolean matching) throws Exception {
        if (tick==0) {
            place(1,IV256AtLaserSourceHatch,EAST,14);
            place(last,IV256AtLaserTargetHatch,WEST,matching?14:3);
            for(int x=2;x<last;x++) place(x,LaserVacuumPipe,UNKNOWN,14);
        }
        if (tick==10) feed(last);
        if (tick==60 || tick==120) {
            long received=((MetaTileEntity)tile(last).getMetaTileEntity()).getEUVar();
            check((received>0)==matching,"laser transfer tick="+tick+" y="+y+" received="+received);
            ((MetaTileEntity)tile(1).getMetaTileEntity()).setEUVar(0);
            ((MetaTileEntity)tile(last).getMetaTileEntity()).setEUVar(0);
        }
        if (tick==60) {
            exchange(last,LuV256AtLaserTargetHatch);
            MTEPipeLaser end=(MTEPipeLaser)tile(last-1).getMetaTileEntity();
            check(end.isConnectedAtSide(EAST)==matching,"laser target connection");
            exchange(1,LuV256AtLaserSourceHatch);
            check(((MTEPipeLaser)tile(2).getMetaTileEntity()).isConnectedAtSide(WEST),"laser source connection");
            feed(last);
        }
    }

    static boolean testExchanges(int tick) throws Exception {
        if (tick==0) p.func_70107_b(7,110,0);
        y=108;
        laser(tick,6,true);
        y=110;
        laser(tick,3,true);
        y=112;
        laser(tick,3,false);
        y=114;
        if (tick==0) {
            place(1,OpticalMasterConnector,EAST,0);
            place(3,OpticalSlaveConnector,WEST,0);
            place(2,OpticalFiberCable,UNKNOWN,0);
        }
        if (tick==60) {
            MTEPipeData data=(MTEPipeData)tile(2).getMetaTileEntity();
            check(data.connectionCount==2,"initial data connection");
            exchange(3,AssemblylineSlaveConnector);
            exchange(1,DataBankMasterConnector);
            check(data.connectionCount==2 && data.isConnectedAtSide(EAST) && data.isConnectedAtSide(WEST),
                "data connection after exchange");
        }
        if (tick<120) return false;
        System.out.println("MMLAB laser transfer, color isolation and data connections OK");
        return true;
    }
}
