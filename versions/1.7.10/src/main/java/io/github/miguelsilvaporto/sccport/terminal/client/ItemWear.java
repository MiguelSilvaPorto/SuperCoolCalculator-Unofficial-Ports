/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Wear of tools in the lists of the port: the bar under the picture, as in every inventory, and the exact numbers.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.window.client.ClientLanguage;

/** Shows how worn an item is without taking it out of the network. */
@SideOnly(Side.CLIENT)
public final class ItemWear {

    private ItemWear() {}

    /** Worn part from 0 (new) to 1 (gone), or -1 for an item without a bar; an item of another mod may fail. */
    static double worn(ItemStack stack) {
        try {
            double ownCount = ownCount(stack);
            if (ownCount >= 0.0D) {
                return ownCount;
            }
            if (stack == null || stack.getItem() == null
                || !stack.getItem()
                    .showDurabilityBar(stack)) {
                return -1.0D;
            }
            double worn = stack.getItem()
                .getDurabilityForDisplay(stack);
            return Double.isNaN(worn) ? -1.0D : Math.max(0.0D, Math.min(1.0D, worn));
        } catch (RuntimeException e) {
            return -1.0D;
        } catch (LinkageError e) {
            return -1.0D;
        }
    }

    /** GregTech tools count their wear in their own data and have no bar of the game; a new one shows a full bar. */
    private static double ownCount(ItemStack stack) {
        NBTTagCompound tag = stack == null ? null : stack.stackTagCompound;
        if (tag == null || !tag.hasKey("GT.ToolStats", 10)) {
            return -1.0D;
        }
        NBTTagCompound stats = tag.getCompoundTag("GT.ToolStats");
        long most = stats.getLong("MaxDamage");
        return most <= 0L ? -1.0D : Math.max(0.0D, Math.min(1.0D, stats.getLong("Damage") / (double) most));
    }

    /** Length of the coloured part in pixels, of 13. */
    static int length(double worn) {
        return (int) Math.round(13.0D - worn * 13.0D);
    }

    /** From green over yellow to red, as the game colours it. */
    static int colour(double worn) {
        int left = (int) Math.round(255.0D - worn * 255.0D);
        return 0xFF000000 | (255 - left) << 16 | left << 8;
    }

    /** Draws the bar of an item whose picture begins at this place. */
    public static void draw(ItemStack stack, int x, int y) {
        final double worn = worn(stack);
        if (worn < 0.0D) {
            return;
        }
        SccGui.aboveItem(() -> {
            SccGui.rect(x + 2, y + 13, x + 15, y + 15, 0xFF000000);
            SccGui.rect(x + 2, y + 13, x + 2 + length(worn), y + 14, colour(worn));
        });
    }

    /** "Durability: 1.461 of 1.561 (94 %)", or null when the item is not worn. */
    public static String line(ItemStack stack) {
        double worn = worn(stack);
        if (worn < 0.0D) {
            return null;
        }
        String percent = String.valueOf((int) Math.floor((1.0D - worn) * 100.0D));
        if (stack.isItemStackDamageable() && stack.getMaxDamage() > 0) {
            return I18n.format(
                "gui.scc_unofficial.terminal.durability",
                ClientLanguage.grouped(Math.max(0, stack.getMaxDamage() - stack.getItemDamage())),
                ClientLanguage.grouped(stack.getMaxDamage()),
                percent);
        }
        return I18n.format("gui.scc_unofficial.terminal.durability.percent", percent);
    }
}
