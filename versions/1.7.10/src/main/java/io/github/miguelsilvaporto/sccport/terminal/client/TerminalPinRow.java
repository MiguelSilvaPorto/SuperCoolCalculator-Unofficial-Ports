/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Pinned items row drawing and hit testing adapted from Super Cool Calculator 1.7.3 by
 * XxRonaldxX (MIT), file client/screen/PinRow.java (job/order pins left out).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalNumbers;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPins;

/** One row of pinned storage items above the terminal grid, as in the original PinRow. */
@SideOnly(Side.CLIENT)
public final class TerminalPinRow {

    public static final int COLS = 9;
    public static final int CELL = 18;

    private static final class Pin {

        private final ItemKey key;
        private final ItemStack icon;

        private Pin(ItemKey key) {
            this.key = key;
            this.icon = key.toStack(1);
        }
    }

    private final List<Pin> view = new ArrayList<Pin>();
    private int columns = COLS;

    public void update(TerminalPins pins, int columns) {
        update(pins, columns, null);
    }

    /** Updates the row, hiding pins whose item is not stored and hidden by NEI. */
    public void update(TerminalPins pins, int columns, Map<ItemKey, Long> stock) {
        this.columns = Math.max(1, columns);
        List<ItemKey> keys;
        if (pins == null) {
            keys = Collections.emptyList();
        } else if (stock == null) {
            keys = pins.view(this.columns);
        } else {
            keys = TerminalPins.lastColumns(NeiHidden.filterPins(pins.decoded(), stock), this.columns);
        }
        view.clear();
        for (ItemKey key : keys) {
            if (key != null) {
                view.add(new Pin(key));
            }
        }
    }

    public int columns() {
        return columns;
    }

    public boolean isEmpty() {
        return view.isEmpty();
    }

    public int size() {
        return view.size();
    }

    public ItemKey keyAt(int index) {
        return index >= 0 && index < view.size() ? view.get(index).key : null;
    }

    public ItemStack iconAt(int index) {
        return index >= 0 && index < view.size() ? view.get(index).icon : null;
    }

    /** 0 is shown too, as requested for the pinned row; single stacks stay unlabelled. */
    public static String countText(long count) {
        return count == 0L || count > 1L ? TerminalNumbers.shortNumber(count) : "";
    }

    public static boolean overSlot(double mouseX, double mouseY, int rowX, int rowY, int index) {
        int slotX = rowX + index * CELL;
        return mouseX >= slotX && mouseX < slotX + CELL && mouseY >= rowY && mouseY < rowY + CELL;
    }

    public int indexAt(double mouseX, double mouseY, int rowX, int rowY) {
        for (int i = 0; i < view.size(); i++) {
            if (overSlot(mouseX, mouseY, rowX, rowY, i)) {
                return i;
            }
        }
        return -1;
    }

    /** Dark slot row and bottom line drawn behind the pinned icons. */
    public void renderBackground(int x, int y) {
        if (view.isEmpty()) {
            return;
        }
        for (int i = 0; i < columns; i++) {
            SccGui.slot(x + i * CELL, y);
        }
        SccGui.rect(x, y + CELL - 1, x + columns * CELL, y + CELL, SccGui.WELL_HI);
    }

    /** Draws the icons inside the GUI item lighting pass (zLevel and depth set by the caller). */
    public void renderItems(FontRenderer font, RenderItem itemRender, TextureManager textureManager, int x, int y) {
        for (int i = 0; i < view.size(); i++) {
            itemRender.renderItemAndEffectIntoGUI(font, textureManager, view.get(i).icon, x + i * CELL + 1, y + 1);
        }
    }

    /** Dimming, hover veil, accent line and counts, drawn over the icons with depth test off. */
    public void renderOverlay(FontRenderer font, int x, int y, Map<ItemKey, Long> stock, double mouseX, double mouseY) {
        for (int i = 0; i < view.size(); i++) {
            Pin pin = view.get(i);
            final int slotX = x + i * CELL;
            final int slotY = y;
            final long count = stock == null ? 0L : stock.getOrDefault(pin.key, Long.valueOf(0L));
            final boolean hover = overSlot(mouseX, mouseY, x, y, i);
            SccGui.aboveItem(() -> {
                if (count <= 0L) {
                    SccGui.rect(
                        slotX + 1,
                        slotY + 1,
                        slotX + CELL - 1,
                        slotY + CELL - 1,
                        SccGui.argb(SccGui.SLOT_BG & 0xFFFFFF, 0.55F));
                }
                if (hover) {
                    SccGui.rect(slotX + 1, slotY + 1, slotX + CELL - 1, slotY + CELL - 1, SccGui.ITEM_VEIL);
                }
                SccGui.rect(slotX + 1, slotY + 1, slotX + CELL - 1, slotY + 2, SccGui.ACCENT);
            });
            SccGui.count(font, slotX, slotY, countText(count), true);
        }
    }
}
