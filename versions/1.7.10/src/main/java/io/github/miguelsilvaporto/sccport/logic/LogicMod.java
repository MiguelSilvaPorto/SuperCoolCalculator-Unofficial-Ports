/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Logic Calculator package entry point. Kept in its own @Mod (modid scc_logic) like the
 * Breaking/Processing packages so SccPort registration and GUI ids stay untouched.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.logic;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartedEvent;
import cpw.mods.fml.common.event.FMLServerStartingEvent;
import cpw.mods.fml.common.event.FMLServerStoppedEvent;
import cpw.mods.fml.common.event.FMLServerStoppingEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.Tags;

@Mod(
    modid = LogicMod.MODID,
    version = Tags.VERSION,
    name = "SCC - Logic Calculator (Unofficial Port)",
    dependencies = "after:scc_unofficial")
public final class LogicMod {

    public static final String MODID = "scc_logic";

    @Mod.Instance(MODID)
    public static LogicMod instance;

    @SidedProxy(
        clientSide = "io.github.miguelsilvaporto.sccport.logic.client.LogicClientProxy",
        serverSide = "io.github.miguelsilvaporto.sccport.logic.LogicCommonProxy")
    public static LogicCommonProxy proxy;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        instance = this;
        LogicLibrary.setConfigDirectory(event == null ? null : event.getModConfigurationDirectory());
        LogicLibrary.loadPrefs();
        LogicBlocks.register(SccPort.tabStorage);
        LogicNetwork.init();
        if (proxy != null) {
            proxy.preInit();
        }
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @Mod.EventHandler
    public void serverStarting(FMLServerStartingEvent event) {
        LogicOrders.shutdown();
        LogicRadio.clear();
        LogicJobLog.clear();
    }

    @Mod.EventHandler
    public void serverStarted(FMLServerStartedEvent event) {
        // no per-world state to warm up
    }

    @Mod.EventHandler
    public void serverStopping(FMLServerStoppingEvent event) {
        LogicOrders.shutdown();
        LogicRadio.clear();
        LogicJobLog.clear();
    }

    @Mod.EventHandler
    public void serverStopped(FMLServerStoppedEvent event) {
        LogicOrders.shutdown();
        LogicRadio.clear();
        LogicJobLog.clear();
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event != null && event.phase == TickEvent.Phase.END) {
            LogicOrders.tickServer();
        }
    }
}
