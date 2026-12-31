package com.recursive_pineapple.matter_manipulator.common.building;

import java.util.*;
import com.recursive_pineapple.matter_manipulator.common.utils.ItemId;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;
import codechicken.lib.vec.BlockCoord;
import codechicken.lib.vec.Rotation;
import codechicken.multipart.*;
import codechicken.multipart.minecraft.ButtonPart;
import mrtjp.core.world.PlacementLib;
import mrtjp.projectred.illumination.BaseLightPart;
import mrtjp.projectred.illumination.LightButtonPart;
import mrtjp.projectred.integration.GatePart;
import mrtjp.projectred.transmission.FramedWirePart;
import mrtjp.projectred.transmission.WirePart;
import com.recursive_pineapple.matter_manipulator.common.building.BlockAnalyzer.IBlockApplyContext;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.Transform;

/**
 * Backport of GTNH MatterManipulator #34 (9d76ed6, LGPL-3.0), scoped to circuit parts.
 * Existing parts are retained. FMP owns collision checks, host creation and network updates.
 */
final class RedParts implements ITileAnalysisIntegration {
    private final List<Part> parts = new ArrayList<>();

    // Bound only while PendingBlock.apply runs on the server thread.
    transient BuildBatch batch;

    void addCost(Map<ItemId,Long> totals) {
        for (Part part:parts) for (ItemStack stack:part.drops)
            totals.merge(ItemId.create(stack),(long)stack.field_77994_a,Long::sum);
    }

    private static final class Part {
        final String type;
        final NBTTagCompound tag;
        final ItemStack[] drops;

        Part(String type, NBTTagCompound tag, ItemStack[] drops) {
            this.type = type;
            this.tag = tag;
            this.drops = drops;
        }

        boolean button() {
            return tag.func_74764_b("colorMeta");
        }

        int face() {
            if (button()) return ButtonPart.metaSideMap[tag.func_74771_c("meta") & 7];
            if (tag.func_74764_b("orient")) return (tag.func_74771_c("orient") & 255) >> 2;
            return tag.func_74764_b("side") ? tag.func_74771_c("side") & 255 : -1;
        }

        boolean supported(World world, BlockCoord at) {
            int face = face();
            if (face == -1) return !button();
            if (face >= 6) return false;
            BlockCoord support = new BlockCoord(at.x, at.y, at.z).offset(face);
            if (button()) {
                return world.func_147439_a(support.x, support.y, support.z)
                    .func_149721_r();
            }
            if (tag.func_74764_b("inv"))
                return BaseLightPart.canPlaceLight(world, support.x, support.y, support.z, face ^ 1);
            if (tag.func_74764_b("orient"))
                return PlacementLib.canPlaceGateOnSide(world, support.x, support.y, support.z, face ^ 1);
            return PlacementLib.canPlaceWireOnSide(world, support.x, support.y, support.z, face ^ 1);
        }

        void transform(Transform t) {
            int side = face();
            if (side < 0 || side >= 6) return;
            int rotated = t.apply(ForgeDirection.getOrientation(side)).ordinal();
            if (button()) {
                tag.func_74774_a("meta", (byte)ButtonPart.sideMetaMap[rotated]);
            } else if (tag.func_74764_b("orient")) {
                int front = Rotation.rotateSide(side, tag.func_74771_c("orient") & 3);
                int newFront = t.apply(ForgeDirection.getOrientation(front)).ordinal();
                tag.func_74774_a("orient", (byte)((rotated << 2) | Rotation.rotationTo(rotated, newFront)));
            } else {
                tag.func_74774_a("side", (byte)rotated);
            }
        }
    }

    static RedParts capture(TileMultipart tile) {
        RedParts result = new RedParts();
        for (TMultiPart source : tile.jPartList()) {
            if (!(source instanceof WirePart || source instanceof FramedWirePart || source instanceof GatePart
                    || source instanceof BaseLightPart || source instanceof LightButtonPart)) continue;
            NBTTagCompound tag = new NBTTagCompound();
            source.save(tag);
            // The destination must calculate its own connections and input signals.
            if (tag.func_74764_b("connMap")) tag.func_74768_a("connMap", 0);
            if (tag.func_150297_b("signal", 7)) {
                tag.func_74773_a("signal", new byte[tag.func_74770_j("signal").length]);
            } else if (tag.func_150297_b("signal", 1)) {
                tag.func_74774_a("signal", (byte)0);
            }
            if (source instanceof LightButtonPart) tag.func_74774_a("meta", (byte)(tag.func_74771_c("meta") & 7));
            List<ItemStack> cost = new ArrayList<>();
            for (ItemStack drop : source.getDrops()) {
                if (drop != null && drop.field_77994_a > 0) cost.add(drop.func_77946_l());
            }
            if (!cost.isEmpty()) result.parts.add(new Part(source.getType(), tag, cost.toArray(new ItemStack[0])));
        }
        return result.parts.isEmpty() ? null : result;
    }

    private static final String[] CONFIG_KEYS = {
        "side", "orient", "shape", "subID", "colour", "hasmat", "mat", "meta", "inv", "colorMeta", "itemTag"
    };

    private static boolean present(TileEntity tile, Part part) {
        if (!(tile instanceof TileMultipart)) return false;
        for (TMultiPart other : ((TileMultipart)tile).jPartList()) {
            if (!part.type.equals(other.getType())) continue;
            NBTTagCompound actual = new NBTTagCompound();
            other.save(actual);
            if (part.button()) actual.func_74774_a("meta", (byte)(actual.func_74771_c("meta") & 7));
            // Ignore live signal, scheduled ticks and connection masks.
            boolean matches = true;
            for (String key : CONFIG_KEYS) {
                if (!Objects.equals(actual.func_74781_a(key), part.tag.func_74781_a(key))) {
                    matches = false;
                    break;
                }
            }
            if (matches) return true;
        }
        return false;
    }

    public boolean getRequiredItemsForNewBlock(IBlockApplyContext ctx) {
        for (Part part : parts) ctx.tryConsumeItems(part.drops);
        return true;
    }

    public boolean getRequiredItemsForExistingBlock(IBlockApplyContext ctx) {
        for (Part part : parts) if (!present(ctx.getTileEntity(), part)) ctx.tryConsumeItems(part.drops);
        return true;
    }

    public boolean apply(IBlockApplyContext ctx) {
        World world = ctx.getWorld();
        BlockCoord pos = new BlockCoord(ctx.getX(), ctx.getY(), ctx.getZ());
        for (Part part : parts) {
            if (present(ctx.getTileEntity(), part)) continue;
            if (!part.supported(world, pos)) {
                ctx.warn("Missing support for " + part.type);
                continue;
            }
            NBTTagCompound tag = (NBTTagCompound)part.tag.func_74737_b();
            TMultiPart placed = MultiPartRegistry.loadPart(part.type, tag);
            if (placed == null) {
                ctx.error("Unknown part " + part.type);
                continue;
            }
            placed.load(tag);
            if (!TileMultipart.canPlacePart(world, pos, placed)) {
                ctx.warn("No room for " + part.type);
                continue;
            }
            if (!(batch==null ? CopySupport.take(ctx,part.drops) : batch.take(ctx,this,part.drops))) {
                ctx.warn("Missing parts for " + part.drops[0].func_82833_r());
                continue;
            }
            try {
                TileMultipart.addPart(world, pos, placed);
            } catch (RuntimeException ex) {
                ctx.error("Failed to place " + part.type + ": " + ex.getClass().getSimpleName());
            }
            TileEntity tile = ctx.getTileEntity();
            // FMP's addPart_impl already sends the part update, notifies neighbours,
            // marks the tile dirty and refreshes rendering. Avoid a second full block sync.
            if (!(tile instanceof TileMultipart && ((TileMultipart)tile).jPartList().contains(placed))) {
                ctx.givePlayerItems(part.drops);
                ctx.warn("Could not install " + part.type);
            }
        }
        return true;
    }

    public void transform(Transform t) { for (Part part : parts) part.transform(t); }
    public RedParts clone() {
        RedParts result = new RedParts();
        for (Part part : parts) {
            ItemStack[] drops = Arrays.stream(part.drops).map(ItemStack::func_77946_l).toArray(ItemStack[]::new);
            result.parts.add(new Part(part.type, (NBTTagCompound)part.tag.func_74737_b(), drops));
        }
        return result;
    }
    public void getItemDetails(List<String> details) {}
    public void getItemTag(NBTTagCompound tag) {}
    public void migrate() {}
}
