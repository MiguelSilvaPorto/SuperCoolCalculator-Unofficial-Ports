/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Entry point of meteors, Sky Sensor, Chrono Dial, Star Logbook, Observatory and Planetarium.
 * Kept in its own @Mod so the shared registration of SccPort stays untouched.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import java.io.File;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.config.Configuration;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStoppedEvent;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.registry.EntityRegistry;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.Tags;

@Mod(
    modid = CosmosMod.MODID,
    version = Tags.VERSION,
    name = "SCC - Super Cool Calculator (Unofficial Port) - Cosmos",
    dependencies = "after:scc_unofficial;after:scc_gravity;after:scc_tools")
public final class CosmosMod {

    public static final String MODID = "scc_cosmos";
    public static final int GUI_SKY_SENSOR = 0;
    public static final int GUI_CHRONO_DIAL = 1;
    public static final int GUI_PEDESTAL = 2;
    public static final int GUI_PLANETARIUM = 3;
    public static final int GUI_OBSERVATORY = 4;

    @Mod.Instance(MODID)
    public static CosmosMod instance;

    @SidedProxy(
        clientSide = "io.github.miguelsilvaporto.sccport.cosmos.client.CosmosClientProxy",
        serverSide = "io.github.miguelsilvaporto.sccport.cosmos.CosmosCommonProxy")
    public static CosmosCommonProxy proxy;

    private File configDirectory;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        configDirectory = event.getModConfigurationDirectory();
        CreativeTabs tab = SccPort.tabStorage;
        CosmosContent.register(tab);
        CosmosNetwork.init();
        registerEntity(MeteorEntity.class, "meteor", 0, 64, 10, false);
        NetworkRegistry.INSTANCE.registerGuiHandler(instance, new CosmosGuiHandler());
        FMLCommonHandler.instance()
            .bus()
            .register(new CosmosEvents());
        MinecraftForge.EVENT_BUS.register(new CosmosForgeEvents());
        if (proxy != null) {
            proxy.preInit();
        }
    }

    private void registerEntity(Class<? extends Entity> type, String name, int id, int range, int every,
        boolean velocity) {
        EntityRegistry.registerModEntity(type, name, id, this, range, every, velocity);
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        Configuration config = new Configuration(new File(configDirectory, MODID + ".cfg"));
        config.load();
        config.setCategoryComment(
            CosmosRecipes.CATEGORY,
            "Every crafting recipe of the cosmos part can be switched off.");
        CosmosRecipes.register(config);
        if (config.hasChanged()) {
            config.save();
        }
    }

    @Mod.EventHandler
    public void serverStopped(FMLServerStoppedEvent event) {
        CosmosEvents.clear();
    }
}
