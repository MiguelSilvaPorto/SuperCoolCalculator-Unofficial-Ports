/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Breaking Calculator package entry point. Kept in its own @Mod so the shared SccPort
 * registration file stays small and the window number never collides.
 */
package io.github.miguelsilvaporto.sccport.breaking;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.network.NetworkRegistry;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.Tags;

@Mod(
    modid = BreakingMod.MODID,
    version = Tags.VERSION,
    name = "SCC - Breaking Calculator (Unofficial Port)",
    dependencies = "after:scc_unofficial;after:scc_terminals")
public final class BreakingMod {

    public static final String MODID = "scc_breaking";
    /** Own namespace GUI id; SccPort uses 0..11, Terminal 0..16, Processing 30..31, Distributor 0. */
    public static final int GUI_BREAKING_CALCULATOR = 0;

    @Mod.Instance(MODID)
    public static BreakingMod instance;

    @SidedProxy(
        clientSide = "io.github.miguelsilvaporto.sccport.breaking.client.BreakingClientProxy",
        serverSide = "io.github.miguelsilvaporto.sccport.breaking.BreakingCommonProxy")
    public static BreakingCommonProxy proxy;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        instance = this;
        BreakingLang.register();
        BreakingBlocks.register(SccPort.tabStorage);
        BreakingNetwork.init();
        NetworkRegistry.INSTANCE.registerGuiHandler(this, new BreakingGuiHandler());
        if (proxy != null) {
            proxy.preInit();
        }
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        // Recipe registration is complete now; the Chronon Overdrive switch follows the real tables.
        BreakingChronon.reset();
    }
}
