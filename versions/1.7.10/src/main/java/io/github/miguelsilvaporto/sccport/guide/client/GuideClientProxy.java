/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client proxy of the SCC Manual, connecting the item/command open path to GuideScreen.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.guide.client;

import net.minecraft.client.Minecraft;
import net.minecraft.item.Item;
import net.minecraftforge.common.MinecraftForge;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.itemmodel.ItemModelClient;
import io.github.miguelsilvaporto.sccport.guide.GuideCommonProxy;
import io.github.miguelsilvaporto.sccport.guide.GuideMod;

/** Client proxy of the manual: key binding, item model and the screen. */
@SideOnly(Side.CLIENT)
public final class GuideClientProxy extends GuideCommonProxy {

    @Override
    public void preInit() {
        Item item = GuideMod.ITEM_GUIDE;
        if (item != null) {
            ItemModelClient.register(item, "item/guide");
        }
        ClientRegistry.registerKeyBinding(GuideKeys.OPEN);
        GuideClientEvents events = new GuideClientEvents();
        MinecraftForge.EVENT_BUS.register(events);
        FMLCommonHandler.instance()
            .bus()
            .register(events);
    }

    @Override
    public void openGuide(String chapter, String head) {
        final String targetChapter = chapter == null ? "" : chapter;
        final String targetHead = head == null ? "" : head;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) {
            return;
        }
        mc.func_152344_a(new Runnable() {

            @Override
            public void run() {
                Minecraft.getMinecraft()
                    .displayGuiScreen(new GuideScreen(targetChapter, targetHead));
            }
        });
    }
}
