/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Registration entry point of the starlight decoration (package deco). Kept in its own @Mod so
 * the shared SccPort registration file stays untouched.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.deco;

import java.io.File;

import net.minecraftforge.common.config.Configuration;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.Tags;

@Mod(
    modid = DecoMod.MODID,
    version = Tags.VERSION,
    dependencies = "after:scc_unofficial",
    name = "Super Cool Calculator Starlight Decoration (Unofficial Port)")
public class DecoMod {

    public static final String MODID = "scc_deco";

    @Mod.Instance(MODID)
    public static DecoMod instance;

    private File configDirectory;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        configDirectory = event.getModConfigurationDirectory();
        DecoBlocks.register(SccPort.tabStorage);
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        Configuration config = new Configuration(new File(configDirectory, MODID + ".cfg"));
        config.load();
        config.setCategoryComment(DecoRecipes.CATEGORY, "Every starlight crafting recipe can be switched off.");
        DecoRecipes.register(config, DecoRecipes.BlockItems.current());
        if (config.hasChanged()) {
            config.save();
        }
    }
}
