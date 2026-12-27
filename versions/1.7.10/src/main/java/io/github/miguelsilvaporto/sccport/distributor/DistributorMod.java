/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Stellar Distributor package entry point. Kept in its own @Mod so the shared SccPort
 * registration file stays untouched and the window number never collides.
 */
package io.github.miguelsilvaporto.sccport.distributor;

import java.io.File;

import net.minecraftforge.common.config.Configuration;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.network.NetworkRegistry;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.Tags;

@Mod(
    modid = DistributorMod.MODID,
    version = Tags.VERSION,
    name = "SCC - Super Cool Calculator (Unofficial Port)",
    dependencies = "after:scc_unofficial;after:scc_terminals")
public final class DistributorMod {

    public static final String MODID = "scc_distributor";
    /** Own namespace GUI id; SccPort uses 0..11, Terminal 0..16, Processing 30..31. */
    public static final int GUI_STELLAR_DISTRIBUTOR = 0;

    @Mod.Instance(MODID)
    public static DistributorMod instance;

    @SidedProxy(
        clientSide = "io.github.miguelsilvaporto.sccport.distributor.client.DistributorClientProxy",
        serverSide = "io.github.miguelsilvaporto.sccport.distributor.DistributorCommonProxy")
    public static DistributorCommonProxy proxy;

    private File configFile;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        configFile = event.getSuggestedConfigurationFile();
        DistributorLang.register();
        DistributorConfig.load(configFile);
        DistributorItems.register(SccPort.tabStorage);
        DistributorBlocks.register(SccPort.tabStorage);
        DistributorNetwork.init();
        NetworkRegistry.INSTANCE.registerGuiHandler(this, new DistributorGuiHandler());
        if (proxy != null) {
            proxy.preInit();
        }
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        try {
            DistributorRecipes.register(configFile);
        } catch (Throwable ignored) {
            // Missing optional ingredients (Network Antenna, Energy Storage) skip only their recipe.
        }
        // Make sure the rule category exists even on a fresh installation.
        if (configFile != null) {
            try {
                Configuration config = new Configuration(configFile);
                config.load();
                config.setCategoryComment(DistributorConfig.CATEGORY_CLASSIFY, "Distributor classification rules.");
                if (config.hasChanged()) {
                    config.save();
                }
            } catch (Throwable ignored) {
                // Defaults remain usable without a writable config file.
            }
        }
    }
}
