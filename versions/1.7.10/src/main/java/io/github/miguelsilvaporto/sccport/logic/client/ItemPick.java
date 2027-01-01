/*
 * Part of Super Cool Calculator (Unofficial Port).
 * An empty hand on a filter slot opens the list of every item, so that nobody has to own the item first.
 */
package io.github.miguelsilvaporto.sccport.logic.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public final class ItemPick {

    /** Gets one of the chosen item. */
    public interface Chosen {

        void item(ItemStack stack);
    }

    private ItemPick() {}

    public static boolean emptyHand() {
        Minecraft mc = Minecraft.getMinecraft();
        return mc != null && mc.thePlayer != null && mc.thePlayer.inventory.getItemStack() == null;
    }

    /** Opens the list over the window; the window comes back with the choice made. */
    public static void open(GuiScreen window, final Chosen chosen) {
        if (!emptyHand()) {
            return;
        }
        Minecraft.getMinecraft()
            .displayGuiScreen(new LogicItemPickerScreen(window, false, picked -> {
                if (picked != null && picked.isItem() && picked.item() != null) {
                    chosen.item(
                        picked.item()
                            .toStack(1));
                }
            }));
    }
}
