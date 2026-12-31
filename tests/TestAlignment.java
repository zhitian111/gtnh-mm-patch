package lab;

import java.util.*;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.util.ForgeDirection;
import static net.minecraftforge.common.util.ForgeDirection.*;
import static lab.TestTunnels.tile;
import com.gtnewhorizon.structurelib.alignment.enumerable.*;
import gregtech.api.covers.CoverRegistry;
import gregtech.api.enums.ItemList;
import com.recursive_pineapple.matter_manipulator.common.items.MMItemList;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.*;
import com.recursive_pineapple.matter_manipulator.common.utils.ItemId;

final class TestAlignment extends TestMM {
    static final ExtendedFacing face=ExtendedFacing.of(EAST,Rotation.CLOCKWISE,Flip.HORIZONTAL);
    static final ItemStack cover=ItemList.Cover_ActivityDetector.get(1);

    static void expect(int x, ExtendedFacing target, ForgeDirection side, boolean imprinted) {
        System.out.println("MMLAB CAL "+x+" front="+tile(x).getFrontFacing()+" facing="+cal(x).getExtendedFacing()
            +" cover="+tile(x).hasCoverAtSide(side)+" imprint="+cal(x).isImprinted());
        check(tile(x).getFrontFacing()==target.getDirection() && cal(x).getExtendedFacing()==target,"CAL alignment "+x);
        check(tile(x).hasCoverAtSide(side),"CAL cover "+x);
        check(tile(x).getCoverAtSide(side).getTickRateAddition()==40,"CAL cover data "+x);
        check(imprinted ? correct(x) : !cal(x).isImprinted(),"CAL imprint "+x);
    }

    static void runAlignment() throws Exception {
        y=126;
        p.func_70107_b(7,y,0);
        state=new MMState();
        state.manipulator=(ItemMatterManipulator)MMItemList.MK3.get().func_77973_b();
        coreAt(1);
        p.field_71071_by.field_70462_a[0]=imprint.func_77946_l();
        cal(1).onLeftclick(tile(1),p);
        tile(1).setFrontFacing(EAST);
        cal(1).setExtendedFacing(face);
        CoverRegistry.getCoverPlacer(cover).placeCover(p,cover.func_77946_l(),tile(1),SOUTH);
        tile(1).getCoverAtSide(SOUTH).setTickRateAddition(40);
        expect(1,face,SOUTH,true);
        Map<ItemId,Long> need=plan(copy(1,1,2),true);
        check(need.size()==3 && need.get(ItemId.create(cover))==1L,"CAL cover plan");
        paste(copy(1,1,2),core,cover,imprint);
        expect(2,face,SOUTH,true);
        empty();
        paste(copy(1,1,3),core,cover);
        expect(3,face,SOUTH,false);
        empty();
        check(plan(copy(1,1,3),false).equals(Collections.singletonMap(ItemId.create(imprint),1L)),"CAL missing imprint only");
        paste(copy(1,1,3),imprint);
        expect(3,face,SOUTH,true);
        empty();
        // Already imprinted, missing the cover, facing the wrong way.
        coreAt(4);
        p.field_71071_by.field_70462_a[0]=imprint.func_77946_l();
        cal(4).onLeftclick(tile(4),p);
        tile(4).setFrontFacing(SOUTH);
        check(plan(copy(1,1,4),false).equals(Collections.singletonMap(ItemId.create(cover),1L)),"CAL missing cover only");
        check(tile(4).getFrontFacing()==SOUTH && !tile(4).hasCoverAtSide(SOUTH),"CAL plan changed machine");
        paste(copy(1,1,4),cover);
        expect(4,face,SOUTH,true);
        empty();
        check(plan(copy(1,1,4),false).isEmpty(),"CAL repeat plan");

        // Rotate and reflect both the controller axes and the side with the cover.
        Transform t=state.getTransform();
        t.flipX=true;
        t.rotate(UP,1);
        state.config.arraySpan=new org.joml.Vector3i(0,1,0);
        ExtendedFacing turned=transformed(t);
        ForgeDirection side=t.apply(SOUTH);
        paste(copy(1,1,5),core,core,cover,cover,imprint,imprint);
        empty();
        expect(5,turned,side,true);
        y++;
        expect(5,turned,side,true);
        y--;
        state.config.arraySpan=null;
        state.config.transform=null;
        expect(1,face,SOUTH,true);
        // A conflicting slot must protect an existing machine, including its GT settings.
        coreAt(6);
        tile(6).setFrontFacing(WEST);
        int slot=cal(6).getControllerSlotIndex();
        cal(6).mInventory[slot]=core.func_77946_l();
        paste(copy(1,1,6),cover,imprint);
        check(tile(6).getFrontFacing()==WEST && !tile(6).hasCoverAtSide(SOUTH)
            && cal(6).getControllerSlot()!=null && !cal(6).isImprinted(),"CAL conflict changed machine");
        check(p.field_71071_by.field_70462_a[1]!=null && p.field_71071_by.field_70462_a[2]!=null,"CAL conflict cost");

        // Exercise every allowed rotation and mirror on blank controllers in place.
        coreAt(7);
        coreAt(8);
        int cases=0;
        for (ExtendedFacing f:ExtendedFacing.values()) {
            if (!cal(7).isNewExtendedFacingValid(f)) continue;
            tile(7).setFrontFacing(f.getDirection());
            cal(7).setExtendedFacing(f);
            paste(copy(7,7,8));
            empty();
            check(tile(8).getFrontFacing()==f.getDirection() && cal(8).getExtendedFacing()==f,"CAL blank "+f);
            cases++;
        }
        check(cases==48,"CAL alignment combinations "+cases);
        System.out.println("MMLAB CAL alignment OK "+cases);
    }
    static ExtendedFacing transformed(Transform t) {
        for (ExtendedFacing f:ExtendedFacing.values()) {
            if (!f.getFlip().isVerticallyFliped() && f.getDirection()==t.apply(face.getDirection())
                && f.getRelativeLeftInWorld()==t.apply(face.getRelativeLeftInWorld())
                && f.getRelativeDownInWorld()==t.apply(face.getRelativeDownInWorld())) return f;
        }
        throw new AssertionError("no transformed CAL orientation");
    }

    static void verifyAlignment() {
        y=126;
        expect(2,face,SOUTH,true);
        expect(3,face,SOUTH,true);
        expect(4,face,SOUTH,true);
        System.out.println("MMLAB CAL persisted OK");
    }
}
