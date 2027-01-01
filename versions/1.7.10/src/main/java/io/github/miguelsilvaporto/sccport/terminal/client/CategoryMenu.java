/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Category popup adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file client/screen/CategoryMenu.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.resources.I18n;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.ItemLight;
import io.github.miguelsilvaporto.sccport.terminal.TerminalCategory;

/** The category popup opened from the category rail button. */
@SideOnly(Side.CLIENT)
public final class CategoryMenu {

    public interface Pick {

        void picked(TerminalCategory category);
    }

    private static final int ROW = 18;
    private static final int MIN_WIDTH = 134;
    private static final RenderItem ITEM_RENDER = new RenderItem();
    private static final ItemStack[] ICONS = new ItemStack[TerminalCategory.values().length];

    private boolean open;
    private int width = MIN_WIDTH;
    private int x;
    private int y;
    private TerminalCategory current = TerminalCategory.ALL;
    private Pick onPick = new Pick() {

        @Override
        public void picked(TerminalCategory category) {}
    };

    public boolean isOpen() {
        return open;
    }

    public void open(int x, int y, TerminalCategory current, Pick onPick) {
        this.open = true;
        this.x = x;
        this.y = y;
        this.current = current == null ? TerminalCategory.ALL : current;
        this.onPick = onPick == null ? this.onPick : onPick;
    }

    public void close() {
        open = false;
    }

    private int height() {
        return TerminalCategory.values().length * ROW + 4;
    }

    public void render(int mouseX, int mouseY, FontRenderer font) {
        if (!open) {
            return;
        }
        width = MIN_WIDTH;
        for (TerminalCategory category : TerminalCategory.values()) {
            width = Math.max(width, 25 + font.getStringWidth(I18n.format(category.labelKey())) + 8);
        }
        // In front of the items of the list and with depth: the glint of an enchanted icon needs it to stay on the
        // icon.
        GL11.glPushMatrix();
        GL11.glTranslatef(0.0F, 0.0F, 300.0F);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(true);
        SccGui.panel(x, y, width, height(), SccGui.PANEL);
        TerminalCategory[] categories = TerminalCategory.values();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        for (int i = 0; i < categories.length; i++) {
            TerminalCategory category = categories[i];
            int rowY = y + 2 + i * ROW;
            boolean hover = mouseX >= x && mouseX < x + width && mouseY >= rowY && mouseY < rowY + ROW;
            if (category == current) {
                SccGui.rect(x + 1, rowY, x + width - 1, rowY + ROW, SccGui.ROW_SELECTED);
            } else if (hover) {
                SccGui.rect(x + 1, rowY, x + width - 1, rowY + ROW, SccGui.ROW_HOVER);
            }
            if (category == current) {
                SccGui.rect(x + 1, rowY + 2, x + 3, rowY + ROW - 2, SccGui.ACCENT);
            }
            ItemLight.gui();
            GL11.glEnable(GL12.GL_RESCALE_NORMAL);
            ITEM_RENDER.zLevel = 100.0F;
            ITEM_RENDER.renderItemAndEffectIntoGUI(
                font,
                Minecraft.getMinecraft()
                    .getTextureManager(),
                iconFor(category),
                x + 5,
                rowY + 1);
            ITEM_RENDER.zLevel = 0.0F;
            RenderHelper.disableStandardItemLighting();
            GL11.glDisable(GL11.GL_LIGHTING);
            font.drawString(
                I18n.format(category.labelKey()),
                x + 25,
                rowY + 5,
                category == current ? SccGui.ACCENT : SccGui.TEXT,
                false);
        }
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glPopMatrix();
    }

    public boolean mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (!open) {
            return false;
        }
        open = false;
        if (mouseX >= x && mouseX < x + width && mouseY >= y + 2 && mouseY < y + height() - 2) {
            int row = (int) ((mouseY - y - 2.0) / ROW);
            TerminalCategory[] categories = TerminalCategory.values();
            if (row >= 0 && row < categories.length) {
                SccGui.clickSound();
                onPick.picked(categories[row]);
            }
        }
        return true;
    }

    private static ItemStack iconFor(TerminalCategory category) {
        int index = category.ordinal();
        ItemStack icon = ICONS[index];
        if (icon == null) {
            switch (category) {
                case ALL:
                    icon = new ItemStack(Blocks.chest);
                    break;
                case ORES:
                    icon = new ItemStack(Blocks.iron_ore);
                    break;
                case MATERIALS:
                    icon = new ItemStack(Items.iron_ingot);
                    break;
                case BLOCKS:
                    icon = new ItemStack(Blocks.stonebrick);
                    break;
                case GEAR:
                    icon = new ItemStack(Items.iron_pickaxe);
                    break;
                case FOOD:
                    icon = new ItemStack(Items.bread);
                    break;
                case PLANTS:
                    icon = new ItemStack(Blocks.sapling);
                    break;
                case MAGIC:
                    icon = new ItemStack(Items.enchanted_book);
                    break;
                case FLUIDS:
                    icon = new ItemStack(Items.water_bucket);
                    break;
                default:
                    icon = new ItemStack(Blocks.chest);
                    break;
            }
            ICONS[index] = icon;
        }
        return icon;
    }
}
