/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Entry point of the Gravity Lift and the star gadgets. Kept in its own @Mod so that the shared registration of
 * SccPort stays untouched.
 */
package io.github.miguelsilvaporto.sccport.gravity;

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
import cpw.mods.fml.common.registry.EntityRegistry;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.Tags;
import io.github.miguelsilvaporto.sccport.tier.SccRecipes;

@Mod(
    modid = GravityMod.MODID,
    version = Tags.VERSION,
    name = "SCC - Super Cool Calculator (Unofficial Port)",
    dependencies = "after:scc_unofficial")
public final class GravityMod {

    public static final String MODID = "scc_gravity";

    @Mod.Instance(MODID)
    public static GravityMod instance;

    @SidedProxy(
        clientSide = "io.github.miguelsilvaporto.sccport.gravity.client.GravityClientProxy",
        serverSide = "io.github.miguelsilvaporto.sccport.gravity.GravityCommonProxy")
    public static GravityCommonProxy proxy;

    private File configFile;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        configFile = event.getSuggestedConfigurationFile();
        GravityContent.register(SccPort.tabStorage);
        GravityNetwork.init();
        entity(LiftedBlockEntity.class, "lifted_block", 0, 80, 1);
        entity(GravityGrenadeEntity.class, "gravity_grenade", 1, 128, 5);
        entity(LittleStarEntity.class, "little_star", 2, 160, 2);
        register(new GravityLift());
        register(new GadgetEvents());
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
        GravityRecipes.register(config);
        if (config.hasChanged()) {
            config.save();
        }
    }

    @Mod.EventHandler
    public void serverStopping(FMLServerStoppingEvent event) {
        Gauntlet.clear();
        GravityLift.clear();
        Gadgets.clear();
    }
}
