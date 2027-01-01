/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Drawing and hit-test helpers for the nine filter slots of the parts windows.
 */
package io.github.miguelsilvaporto.sccport.parts.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.ItemLight;
import io.github.miguelsilvaporto.sccport.parts.ItemFilter;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;

@SideOnly(Side.CLIENT)
public final class FilterGridUi {

    private FilterGridUi() {}

    public static int slotAt(int mouseX, int mouseY, int gridX, int gridY) {
        if (mouseY < gridY || mouseY >= gridY + 18) {
            return -1;
        }
        int rel = mouseX - gridX;
        return rel >= 0 && rel < ItemFilter.SLOTS * 18 ? rel / 18 : -1;
    }

    public static void drawEntries(RenderItem itemRender, FontRenderer font, ItemFilter filter, int gridX, int gridY) {
        if (filter == null) {
            return;
        }
        ItemLight.gui();
        try {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            for (int slot = 0; slot < ItemFilter.SLOTS; slot++) {
                String entry = filter.entry(slot);
                if (entry == null) {
                    continue;
                }
                ItemStack icon = ItemFilter.stackOfEntry(entry);
                int x = gridX + slot * 18 + 1;
                int y = gridY + 1;
                if (icon != null && icon.getItem() != null) {
                    itemRender.renderItemAndEffectIntoGUI(
                        font,
                        net.minecraft.client.Minecraft.getMinecraft()
                            .getTextureManager(),
                        icon,
                        x,
                        y);
                    GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                    if (entry.startsWith("!")) {
                        font.drawStringWithShadow("!", x + 11, y + 9, SccGui.BAD);
                    }
                } else {
                    font.drawStringWithShadow("?", x + 5, y + 4, SccGui.BAD);
                }
            }
        } finally {
            RenderHelper.disableStandardItemLighting();
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    public static List<String> tooltip(ItemFilter filter, int slot, String emptyKey, String helpKey, String clearKey) {
        List<String> lines = new ArrayList<String>();
        String entry = filter == null ? null : filter.entry(slot);
        if (entry == null) {
            lines.add(EnumChatFormatting.WHITE + StatCollector.translateToLocal(emptyKey));
            lines.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal("scc.gui.connector.filter.empty.tip"));
        } else {
            boolean deny = entry.startsWith("!");
            ItemStack icon = ItemFilter.stackOfEntry(entry);
            if (icon != null) {
                lines.add((deny ? EnumChatFormatting.RED : EnumChatFormatting.WHITE) + icon.getDisplayName());
            } else {
                lines.add(EnumChatFormatting.RED + entry);
            }
            if (deny) {
                lines.add(EnumChatFormatting.RED + StatCollector.translateToLocal("scc.gui.connector.filter.deny"));
                lines.add(
                    EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("scc.gui.connector.filter.deny.tip"));
            }
        }
        if (helpKey != null) {
            lines.add(EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal(helpKey));
        }
        if (clearKey != null) {
            lines.add(EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal(clearKey));
        }
        return lines;
    }
}
