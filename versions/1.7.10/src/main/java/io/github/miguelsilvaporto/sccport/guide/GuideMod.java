/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Registration of the SCC Manual item, its recipe, network channel and client screen.
 * Kept in its own @Mod so SccPort's registration file stays untouched.
 */
package io.github.miguelsilvaporto.sccport.guide;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.registry.GameRegistry;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.Tags;

@Mod(
    modid = GuideMod.MODID,
    name = "SCC - Super Cool Calculator (Unofficial Port)",
    version = Tags.VERSION,
    dependencies = "after:scc_unofficial")
public final class GuideMod {

    public static final String MODID = "scc_guide";

    public static final ItemGuide ITEM_GUIDE = new ItemGuide();

    @Mod.Instance(MODID)
    public static GuideMod instance;

    @SidedProxy(
        clientSide = "io.github.miguelsilvaporto.sccport.guide.client.GuideClientProxy",
        serverSide = "io.github.miguelsilvaporto.sccport.guide.GuideCommonProxy")
    public static GuideCommonProxy proxy;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        GuideLang.register();
        if (SccPort.tabStorage != null) {
            ITEM_GUIDE.setCreativeTab(SccPort.tabStorage);
        }
        GameRegistry.registerItem(ITEM_GUIDE, "guide");
        GuideNetwork.init();
        if (proxy != null) {
            proxy.preInit();
        }
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        try {
            // Original recipe: shapeless book + redstone -> one SCC Manual.
            GameRegistry.addShapelessRecipe(
                new ItemStack(ITEM_GUIDE),
                new ItemStack(Items.book),
                new ItemStack(Items.redstone));
        } catch (Throwable ignored) {
            // Missing vanilla items only happen outside a bootstrapped game; the item is in the tab.
        }
    }
}
