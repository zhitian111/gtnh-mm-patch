package lab;

import java.util.*;
import java.util.concurrent.locks.LockSupport;
import net.minecraft.item.ItemStack;
import net.minecraft.init.Blocks;
import codechicken.multipart.TileMultipart;
import codechicken.lib.vec.BlockCoord;
import mrtjp.projectred.transmission.*;
import com.recursive_pineapple.matter_manipulator.common.building.*;
import com.recursive_pineapple.matter_manipulator.common.items.MMItemList;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.*;
import com.recursive_pineapple.matter_manipulator.common.utils.BigItemStack;
import it.unimi.dsi.fastutil.booleans.BooleanObjectImmutablePair;

final class TestBatches extends TestMM {
    static class Counted extends PendingBuild {
        int requests,powerCalls;
        @Override public boolean tryConsumePower(ItemStack tool,net.minecraft.world.World world,
                int x,int y,int z,ImmutableBlockSpec spec) {
            powerCalls++;
            return super.tryConsumePower(tool,world,x,y,z,spec);
        }
        boolean stall;
        Counted(List<PendingBlock> blocks) { super(TestMM.p,TestMM.state,TestMM.tier,blocks); }
        @Override public BooleanObjectImmutablePair<List<BigItemStack>> tryConsumeItems(List<BigItemStack> stacks,int flags) {
            requests++;
            if(stall) {
                stall=false;
                long until=System.nanoTime()+25000000L;
                while(System.nanoTime()<until) LockSupport.parkNanos(1000000L);
            }
            return super.tryConsumeItems(stacks,flags);
        }
    }

    static ItemStack wire,tool;
    static int placed() {
        int n=0;
        for(int x=16;x<32;x++) for(int z=0;z<16;z++)
            if(w.func_147438_o(x,y,z) instanceof TileMultipart) n++;
        return n;
    }
    static int left() {
        int n=0;
        for(ItemStack s:p.field_71071_by.field_70462_a) if(s!=null) {
            check(s.func_77969_a(wire) && ItemStack.func_77970_a(s,wire),"exact wire refund");
            n+=s.field_77994_a;
        }
        return n;
    }
    static Counted setup(int amount) {
        y+=4;
        p.func_70107_b(16,y,8);
        for(int x=16;x<32;x++) for(int z=0;z<16;z++)
            w.func_147449_b(x,y-1,z,Blocks.field_150348_b);
        w.func_147449_b(0,y-1,0,Blocks.field_150348_b);
        RedAlloyWirePart part=new RedAlloyWirePart();
        part.setSide(0);
        TileMultipart.addPart(w,new BlockCoord(0,y,0),part);
        wire=part.getDrops().iterator().next();
        ItemStack[] bag=p.field_71071_by.field_70462_a;
        Arrays.fill(bag,null);
        for(int i=1;amount>0;i++,amount-=64) {
            bag[i]=wire.func_77946_l();
            bag[i].field_77994_a=Math.min(64,amount);
        }
        List<PendingBlock> blocks=copy(0,0,16);
        check(blocks.size()==256,"array size");
        return new Counted(blocks);
    }
    static void plainBlocks() {
        y+=4;
        p.func_70107_b(16,y,8);
        w.func_147449_b(0,y,0,Blocks.field_150348_b);
        ItemStack[] bag=p.field_71071_by.field_70462_a;
        Arrays.fill(bag,null);
        for(int i=1;i<=4;i++) bag[i]=new ItemStack(Blocks.field_150348_b,64);
        Counted job=new Counted(copy(0,0,16));
        job.stall=true;
        int total=0;
        for(int i=0;i<256 && total<256;i++) {
            int last=job.requests;
            job.tryPlaceBlocks(tool,p);
            total=0;
            for(int x=16;x<32;x++) for(int z=0;z<16;z++)
                if(w.func_147439_a(x,y,z)==Blocks.field_150348_b) total++;
            int count=0;
            for(ItemStack s:bag) if(s!=null) count+=s.field_77994_a;
            check(count+total==256 && job.powerCalls==total,"one charge per block and exact refund");
            check(job.requests-last==1,"one request per normal build invocation");
            if(i==0) check(total>0 && total<=32,"normal build yields");
        }
        job.onStopped();
        check(total==256,"resume the same normal build");
    }

    static void mixed() {
        setup(128);
        FramedRedAlloyWirePart frame=new FramedRedAlloyWirePart();
        TileMultipart.addPart(w,new BlockCoord(1,y,0),frame);
        ItemStack[] bag=p.field_71071_by.field_70462_a;
        for(int i=3;i<=4;i++) {
            bag[i]=frame.getDrops().iterator().next().func_77946_l();
            bag[i].field_77994_a=64;
        }
        state.config.arraySpan=new org.joml.Vector3i(7,0,15);
        Counted job=new Counted(copy(0,1,16));
        for(int i=0;i<256 && placed()<256;i++) {
            int before=job.requests;
            job.tryPlaceBlocks(tool,p);
            check(job.requests-before<=1,"batch different multipart costs together");
        }
        job.onStopped();
        check(placed()==256,"all mixed parts placed");
        empty();
        for(int x=16;x<32;x++) check((partAt(x) instanceof FramedRedAlloyWirePart)==(x%2==1),"wire subtype");
    }
    static void runBatches() {
        y=140;
        for(int cx=-1;cx<=2;cx++) for(int cz=-1;cz<=1;cz++) w.field_73059_b.func_73158_c(cx,cz);
        state=new MMState();
        tool=MMItemList.MK3.get();
        state.manipulator=(ItemMatterManipulator)tool.func_77973_b();
        state.manipulator.charge(tool,1e9,10,true,false);
        state.config.arraySpan=new org.joml.Vector3i(15,0,15);
        Counted job=setup(256);
        job.stall=true;
        job.tryPlaceBlocks(tool,p);
        int first=placed();
        System.out.println("MMLAB delayed material call placed="+first+" requests="+job.requests);
        check(first>0 && first<=32 && job.requests==1,"slow extraction must yield after one group");
        check(left()+first==256,"unspent materials returned before cancellation");
        job.onStopped();
        check(left()+first==256,"cancel without duplicating materials");
        job=new Counted(copy(0,0,16));
        for(int i=0;i<256 && placed()<256;i++) {
            int before=placed(),calls=job.requests;
            job.tryPlaceBlocks(tool,p);
            check(placed()+left()==256,"items conserved at each yield");
            check(job.requests-calls<=1,"duplicate material requests");
            check(placed()>=before,"progress");
        }
        job.onStopped();
        check(placed()==256 && left()==0,"retry after cancellation");
        w.func_147449_b(15,y,0,Blocks.field_150451_bX);
        check(((RedwirePart)partAt(31)).getSignal()>0,"power across groups");
        w.func_147468_f(15,y,0);
        check(((RedwirePart)partAt(31)).getSignal()==0,"signal clears across groups");
        job=new Counted(copy(0,0,16));
        job.tryPlaceBlocks(tool,p);
        job.onStopped();
        check(job.requests==0,"repeat should not fetch parts");
        job=setup(73);
        for(int i=0;i<12;i++) job.tryPlaceBlocks(tool,p);
        job.onStopped();
        check(placed()==73 && left()==0,"partial material availability");
        job=setup(256);
        w.func_147468_f(27,y-1,7);
        for(int i=0;i<12;i++) job.tryPlaceBlocks(tool,p);
        job.onStopped();
        check(placed()==255 && left()==1,"refund unsupported placement");
        plainBlocks();
        mixed();
        System.out.println("MMLAB bounded batches and refunds OK");
    }
}
