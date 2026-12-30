/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Registration of the Wormhole Gate and Wormhole Remote in their own @Mod (modid scc_wormhole).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wormhole;

import java.io.File;

import net.minecraft.item.Item;
import net.minecraftforge.common.config.Configuration;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.registry.EntityRegistry;
import cpw.mods.fml.common.registry.GameRegistry;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.Tags;
import io.github.miguelsilvaporto.sccport.tier.SccRecipes;

@Mod(
    modid = WormholeMod.MODID,
    name = "SCC - Super Cool Calculator (Unofficial Port)",
    version = Tags.VERSION,
    dependencies = "after:scc_unofficial;after:scc_terminals")
public class WormholeMod {

    public static final String MODID = "scc_wormhole";
    public static final int GUI_GATE = 0;
    public static final int GUI_REMOTE = 1;

    @Mod.Instance(MODID)
    public static WormholeMod instance;

    @SidedProxy(
        clientSide = "io.github.miguelsilvaporto.sccport.wormhole.client.WormholeClientProxy",
        serverSide = "io.github.miguelsilvaporto.sccport.wormhole.WormholeCommonProxy")
    public static WormholeCommonProxy proxy;

    public static BlockWormholeGate wormholeGate;
    public static ItemWormholeRemote wormholeRemote;
    private File recipeConfigFile;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        recipeConfigFile = event.getSuggestedConfigurationFile();
        wormholeGate = new BlockWormholeGate();
        if (SccPort.tabStorage != null) {
            wormholeGate.setCreativeTab(SccPort.tabStorage);
        }
        GameRegistry.registerBlock(wormholeGate, ItemWormholeGate.class, "wormhole_gate");
        Item gateItem = Item.getItemFromBlock(wormholeGate);
        if (gateItem != null && SccPort.tabStorage != null) {
            gateItem.setCreativeTab(SccPort.tabStorage);
        }
        GameRegistry.registerTileEntity(TileEntityWormholeGate.class, MODID + ":wormhole_gate");

        wormholeRemote = new ItemWormholeRemote();
        if (SccPort.tabStorage != null) {
            wormholeRemote.setCreativeTab(SccPort.tabStorage);
        }
        GameRegistry.registerItem(wormholeRemote, "wormhole_remote");

        EntityRegistry.registerModEntity(WormholePortalEntity.class, "wormhole_portal", 0, this, 64, 1, false);
        WormholeNetwork.init();
        NetworkRegistry.INSTANCE.registerGuiHandler(this, new WormholeGuiHandler());
        if (proxy != null) {
            proxy.preInit();
        }
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        if (recipeConfigFile == null) {
            return;
        }
        try {
            Configuration config = new Configuration(recipeConfigFile);
            config.load();
            config.setCategoryComment(
                SccRecipes.CATEGORY,
                "Every crafting table recipe of this mod can be switched off.");
            WormholeRecipes.register(config);
            if (config.hasChanged()) {
                config.save();
            }
        } catch (Throwable ignored) {
            // A broken recipe config must never stop the mod from loading.
        }
    }
}
