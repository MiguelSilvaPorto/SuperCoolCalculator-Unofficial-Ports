/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Job Accelerator package entry point, kept in its own @Mod (modid scc_accelerator) so the
 * shared SccPort registration file stays untouched. Adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), network/SccRegistry.java and network/JobAcceleratorBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.accelerator;

import java.io.File;

import net.minecraft.item.Item;
import net.minecraftforge.common.config.Configuration;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartedEvent;
import cpw.mods.fml.common.event.FMLServerStoppedEvent;
import cpw.mods.fml.common.event.FMLServerStoppingEvent;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.Tags;
import io.github.miguelsilvaporto.sccport.crafter.CrafterBlocks;
import io.github.miguelsilvaporto.sccport.tier.SccRecipes;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

@Mod(
    modid = AcceleratorMod.MODID,
    version = Tags.VERSION,
    name = "SCC - Super Cool Calculator (Unofficial Port)",
    dependencies = "after:scc_unofficial;after:scc_crafters")
public final class AcceleratorMod {

    public static final String MODID = "scc_accelerator";

    @Mod.Instance(MODID)
    public static AcceleratorMod instance;

    @SidedProxy(
        clientSide = "io.github.miguelsilvaporto.sccport.accelerator.client.AcceleratorClientProxy",
        serverSide = "io.github.miguelsilvaporto.sccport.accelerator.AcceleratorCommonProxy")
    public static AcceleratorCommonProxy proxy;

    private File configDirectory;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        configDirectory = event.getModConfigurationDirectory();
        AcceleratorBlocks.register(SccPort.tabStorage);
        proxy.preInit();
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        Configuration config = new Configuration(new File(configDirectory, MODID + ".cfg"));
        config.load();
        config.setCategoryComment(SccRecipes.CATEGORY, "Every crafting table recipe of this mod can be switched off.");
        Item calculation = Item.getItemFromBlock(CrafterBlocks.CALCULATION.get(SccTier.BASIC));
        if (calculation != null) {
            AcceleratorRecipes
                .register(config, new AcceleratorRecipes.GameItems(AcceleratorBlocks.item(), calculation));
        }
        if (config.hasChanged()) {
            config.save();
        }
    }

    @Mod.EventHandler
    public void serverStarted(FMLServerStartedEvent event) {
        JobAccelerators.clearCaches();
    }

    @Mod.EventHandler
    public void serverStopping(FMLServerStoppingEvent event) {
        JobAccelerators.clearCaches();
    }

    @Mod.EventHandler
    public void serverStopped(FMLServerStoppedEvent event) {
        JobAccelerators.clearCaches();
    }
}
