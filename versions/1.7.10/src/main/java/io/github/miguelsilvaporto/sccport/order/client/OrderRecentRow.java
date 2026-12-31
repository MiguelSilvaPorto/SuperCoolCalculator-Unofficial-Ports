/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Recent orders row drawing, hit testing and tooltip adapted from Super Cool Calculator 1.7.3
 * by XxRonaldxX (MIT), file client/screen/NetworkTerminalScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.order.OrderRecentLine;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.window.client.ClientLanguage;

/** One row of recently ordered items above the pinned row, as in the original 1.7.3 screen. */
@SideOnly(Side.CLIENT)
public final class OrderRecentRow {

    public static final int CELL = 18;

    private OrderRecentRow() {}

    public static int shown(int columns, List<OrderRecentLine> lines) {
        if (lines == null || lines.isEmpty()) {
            return 0;
        }
        return Math.min(Math.max(1, columns), lines.size());
    }

    /** Index of the recent entry under local screen coordinates, or -1. */
    public static int indexAt(int mouseX, int mouseY, int rowX, int rowY, int columns, List<OrderRecentLine> lines) {
        int shown = shown(columns, lines);
        if (shown <= 0) {
            return -1;
        }
        if (mouseX < rowX || mouseY < rowY || mouseY >= rowY + CELL) {
            return -1;
        }
        int col = (mouseX - rowX) / CELL;
        return col >= 0 && col < shown ? col : -1;
    }

    public static void renderBackground(int x, int y, int columns) {
        for (int i = 0; i < columns; i++) {
            SccGui.slot(x + i * CELL, y);
        }
    }

    public static void renderItems(FontRenderer font, RenderItem itemRender, TextureManager textureManager, int x,
        int y, int columns, List<OrderRecentLine> lines) {
        int shown = shown(columns, lines);
        for (int i = 0; i < shown; i++) {
            ItemStack icon = lines.get(i)
                .getKey()
                .toStack(1);
            itemRender.renderItemAndEffectIntoGUI(font, textureManager, icon, x + i * CELL + 1, y + 1);
        }
    }

    public static void renderOverlay(FontRenderer font, int x, int y, int columns, List<OrderRecentLine> lines,
        int mouseX, int mouseY) {
        final int shown = shown(columns, lines);
        SccGui.aboveItem(() -> {
            for (int i = 0; i < shown; i++) {
                int slotX = x + i * CELL;
                SccGui.rect(slotX + 1, y + 1, slotX + CELL - 1, y + 2, SccGui.MUTED);
                if (mouseX >= slotX && mouseX < slotX + CELL && mouseY >= y && mouseY < y + CELL) {
                    SccGui.rect(slotX + 1, y + 1, slotX + CELL - 1, y + CELL - 1, SccGui.GRID_HOVER);
                }
            }
            SccGui.rect(x, y + CELL - 1, x + columns * CELL, y + CELL, SccGui.WELL_HI);
        });
    }

    public static List<String> tooltip(OrderRecentLine line) {
        List<String> lines = new ArrayList<String>(4);
        if (line == null) {
            return lines;
        }
        lines.add(
            line.getKey()
                .toStack(1)
                .getDisplayName());
        long amount = line.getAmount();
        if (amount > 0L) {
            lines.add(EnumChatFormatting.AQUA + I18n.format("scc.gui.recent.amount", ClientLanguage.grouped(amount)));
            lines.add(EnumChatFormatting.GRAY + I18n.format("scc.gui.recent.shift"));
        }
        lines.add(EnumChatFormatting.GRAY + I18n.format("scc.gui.terminal.recent.tip"));
        lines.add(EnumChatFormatting.DARK_GRAY + I18n.format("scc.gui.terminal.recent.remove"));
        return lines;
    }
}
