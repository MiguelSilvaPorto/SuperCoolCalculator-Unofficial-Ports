/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Registration entry point of the Calculation Crafters, Big/Huge crafters, lattice and spire.
 * Kept in its own @Mod (modid scc_crafters) so SccPort's reserved registration file stays untouched.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.crafter;

import java.io.File;

import net.minecraftforge.common.config.Configuration;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.network.NetworkRegistry;
import io.github.miguelsilvaporto.sccport.Tags;

@Mod(
    modid = CrafterMod.MODID,
    version = Tags.VERSION,
    dependencies = "after:scc_unofficial",
    name = "Super Cool Calculator Crafters (Unofficial Port)")
public class CrafterMod {

    public static final String MODID = "scc_crafters";
    public static final int GUI_GREAT_CRAFTER = 0;

    @Mod.Instance(MODID)
    public static CrafterMod instance;

    @SidedProxy(
        clientSide = "io.github.miguelsilvaporto.sccport.crafter.client.CrafterClientProxy",
        serverSide = "io.github.miguelsilvaporto.sccport.crafter.CrafterProxy")
    public static CrafterProxy proxy;

    private File configDirectory;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        configDirectory = event.getModConfigurationDirectory();
        proxy.preInit();
        NetworkRegistry.INSTANCE.registerGuiHandler(instance, new CrafterGuiHandler());
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        Configuration config = new Configuration(new File(configDirectory, MODID + ".cfg"));
        config.load();
        config.setCategoryComment("recipes", "Every crafter crafting-table recipe can be switched off.");
        CrafterRecipes.register(config, CrafterRecipes.GameItems.current());
        if (config.hasChanged()) {
            config.save();
        }
    }
}
