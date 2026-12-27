/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Registration of the Processing Calculator additions (module items and the own-recipe editor
 * window). Kept in its own @Mod so the shared SccPort registration file stays untouched and
 * window numbers never collide with SccPort or TerminalGuiHandler.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.network.NetworkRegistry;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.Tags;

@Mod(
    modid = ProcessingMod.MODID,
    version = Tags.VERSION,
    name = "SCC - Super Cool Calculator (Unofficial Port)",
    dependencies = "after:scc_unofficial")
public final class ProcessingMod {

    public static final String MODID = "scc_processing";
    /** Unique GUI number in this mod namespace (SccPort uses 0..11, TerminalGuiHandler 0..16). */
    public static final int GUI_CUSTOM_RECIPE = 30;
    public static final int GUI_CUSTOM_FLOW = 31;

    @Mod.Instance(MODID)
    public static ProcessingMod instance;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        ProcessingNetwork.init();
        ProcessingModules.register(SccPort.tabStorage);
        ProcessingModules.registerRecipes();
        ProcessingWallBootstrap.register();
        NetworkRegistry.INSTANCE.registerGuiHandler(this, new ProcessingGuiHandler());
    }
}
