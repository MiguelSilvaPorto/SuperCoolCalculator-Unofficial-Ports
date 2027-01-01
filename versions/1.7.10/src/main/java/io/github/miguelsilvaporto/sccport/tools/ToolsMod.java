/*
 * Part of Super Cool Calculator (Unofficial Port).
 * scc_tools package entry point: pocket, portable scanner, design brush and energizing socket.
 * Kept in its own @Mod so the shared SccPort registration file and GUI ids stay small.
 */
package io.github.miguelsilvaporto.sccport.tools;

import java.io.File;

import net.minecraftforge.common.config.Configuration;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.network.NetworkRegistry;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.Tags;
import io.github.miguelsilvaporto.sccport.tier.SccRecipes;

/** Pocket, scanner, brush and energizing socket package. */
@Mod(
    modid = ToolsMod.MODID,
    version = Tags.VERSION,
    name = "SCC - Tools (Unofficial Port)",
    dependencies = "after:scc_unofficial;after:scc_parts;after:scc_terminals;after:scc_forge")
public final class ToolsMod {

    public static final String MODID = "scc_tools";

    @Mod.Instance(MODID)
    public static ToolsMod instance;

    @SidedProxy(
        clientSide = "io.github.miguelsilvaporto.sccport.tools.client.ToolsClientProxy",
        serverSide = "io.github.miguelsilvaporto.sccport.tools.ToolsCommonProxy")
    public static ToolsCommonProxy proxy;

    private static File configDirectory;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        instance = this;
        configDirectory = event.getModConfigurationDirectory();
        ToolsLang.register();
        ToolsNetwork.init();
        ToolsItems.register();
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new BlockDesigns.Events());
        SocketCompat.registerTileEntities();
        NetworkRegistry.INSTANCE.registerGuiHandler(this, new ToolsGuiHandler());
        if (proxy != null) {
            proxy.preInit();
        }
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        File file = new File(configDirectory == null ? new File(".") : configDirectory, SccPort.MODID + ".cfg");
        Configuration config = new Configuration(file);
        config.load();
        config.setCategoryComment(SccRecipes.CATEGORY, "Every crafting table recipe of this mod can be switched off.");
        ToolsRecipes.register(config);
        if (config.hasChanged()) {
            config.save();
        }
        if (proxy != null) {
            proxy.postInit();
        }
    }
}
