package lab;

import java.io.File;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.server.MinecraftServer;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLServerStartedEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Test-only entry point. Only run in the disposable namespace made by run.sh. */
@Mod(modid="mmlab", version="test", name="MM Lab")
public class Runner {
    private boolean done;
    private int tick;

    @Mod.EventHandler
    public void init(FMLServerStartedEvent event) {
        if (Boolean.getBoolean("mm.disposableLab") && new File("test.trigger").isFile()) {
            FMLCommonHandler.instance().bus().register(this);
            // No players are online to keep the test lines loaded between transfer ticks.
            ForgeChunkManager.setForcedChunkLoadingCallback(this, (tickets, world) -> {});
            ForgeChunkManager.Ticket ticket=ForgeChunkManager.requestTicket(this,
                net.minecraftforge.common.DimensionManager.getWorld(0), ForgeChunkManager.Type.NORMAL);
            ForgeChunkManager.forceChunk(ticket,new ChunkCoordIntPair(0,0));
        }
    }

    @SubscribeEvent
    public void run(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END) return;
        // The lab runs at END, after GT drops the normal tick lock. Keep background
        // machine updates out of the fixture while test hatches are being placed.
        java.util.concurrent.locks.Lock tickLock=gregtech.GTMod.proxy.TICK_LOCK;
        tickLock.lock();
        try {
            if (tick == 0) {
                TestMM.run();
                if (new File("test.reload").exists()) TestSticks.persistedSticks();
                else {
                    TestSticks.runSticks();
                    TestAlignment.runAlignment();
                }
            }
            if (!new File("test.reload").exists()) {
                if (!TestTunnels.testExchanges(tick++)) return;
                TestBatches.runBatches();
            }
            TestAlignment.verifyAlignment();
            System.out.println("MMLAB OK");
        } catch (Throwable ex) {
            ex.printStackTrace();
            System.out.println("MMLAB FAILED");
        } finally {
            tickLock.unlock();
        }
        done = true;
        MinecraftServer.func_71276_C().func_71263_m();
    }
}
