package lab;

import java.io.File;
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

    @Mod.EventHandler
    public void init(FMLServerStartedEvent event) {
        if (Boolean.getBoolean("mm.disposableLab") && new File("test.trigger").isFile()) {
            FMLCommonHandler.instance().bus().register(this);
        }
    }

    @SubscribeEvent
    public void run(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END) return;
        done = true;
        try {
            TestMM.run();
            System.out.println("MMLAB OK");
        } catch (Throwable ex) {
            ex.printStackTrace();
            System.out.println("MMLAB FAILED");
        } finally {
            MinecraftServer.func_71276_C().func_71263_m();
        }
    }
}
