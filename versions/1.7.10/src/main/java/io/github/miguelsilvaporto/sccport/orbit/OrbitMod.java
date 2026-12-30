/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Entry point of the Orbit Formation, satellites and Constellation Pedestal, kept in its own @Mod
 * so that the shared registration of SccPort stays untouched.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit;

import java.io.File;

import net.minecraft.entity.Entity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.config.Configuration;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStoppingEvent;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.registry.EntityRegistry;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.Tags;
import io.github.miguelsilvaporto.sccport.tier.SccRecipes;

@Mod(
    modid = OrbitMod.MODID,
    version = Tags.VERSION,
    name = "SCC - Super Cool Calculator (Unofficial Port) Orbit",
    dependencies = "after:scc_unofficial")
public final class OrbitMod {

    public static final String MODID = "scc_orbit";

    @Mod.Instance(MODID)
    public static OrbitMod instance;

    @SidedProxy(
        clientSide = "io.github.miguelsilvaporto.sccport.orbit.client.OrbitClientProxy",
        serverSide = "io.github.miguelsilvaporto.sccport.orbit.OrbitCommonProxy")
    public static OrbitCommonProxy proxy;

    private File configFile;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        configFile = event.getSuggestedConfigurationFile();
        OrbitContent.register(SccPort.tabStorage);
        OrbitNetwork.init();
        NetworkRegistry.INSTANCE.registerGuiHandler(this, new OrbitGuiHandler());
        entity(StarBoltEntity.class, "star_bolt", 0, 64, 2);
        OrbitEvents events = new OrbitEvents();
        register(events);
        proxy.preInit();
    }

    private void entity(Class<? extends Entity> type, String name, int id, int range, int every) {
        EntityRegistry.registerModEntity(type, name, id, this, range, every, true);
    }

    private static void register(Object handler) {
        MinecraftForge.EVENT_BUS.register(handler);
        FMLCommonHandler.instance()
            .bus()
            .register(handler);
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        Configuration config = new Configuration(configFile);
        config.load();
        config.setCategoryComment(SccRecipes.CATEGORY, "Every recipe can be switched off.");
        OrbitRecipes.register(config);
        if (config.hasChanged()) {
            config.save();
        }
    }

    @Mod.EventHandler
    public void serverStopping(FMLServerStoppingEvent event) {
        OrbitTicker.clear();
        OrbitHide.clear();
        OrbitClientData.reset();
    }
}
