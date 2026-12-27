/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Design Brush window adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/DesignBrushScreen.java, with a carried Stellar Gear picker replacing block designs.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.tools.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.gear.GearDesign;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.tools.BrushDesignMessage;
import io.github.miguelsilvaporto.sccport.tools.BrushDesigns;
import io.github.miguelsilvaporto.sccport.tools.BrushPaintMessage;
import io.github.miguelsilvaporto.sccport.tools.DesignBrushItem;
import io.github.miguelsilvaporto.sccport.tools.ToolsNetwork;

/** 300x210 maximum design picker with original list/swatch layout and a gear picker. */
@SideOnly(Side.CLIENT)
public final class DesignBrushScreen extends GuiScreen {

    public static final int ROW = 13;
    public static final int LIST_W = 120;
    public static final int TOP_PAD = 20;
    public static final int BOTTOM_PAD = 24;
    public static final int GEAR_CELLS = 9;

    private static final RenderItem ITEM_RENDER = new RenderItem();

    private final String[] entries = BrushDesigns.entries()
        .toArray(new String[0]);
    private final List<GearPick> gears = new ArrayList<GearPick>();
    private final SccButton closeButton;
    private String picked;
    private int scroll;
    private int gearScroll;
    private int panelW;
    private int panelH;
    private int left;
    private int top;

    private static final class GearPick {

        final ItemStack stack;
        final int slot;

        GearPick(ItemStack stack, int slot) {
            this.stack = stack;
            this.slot = slot;
        }
    }

    public DesignBrushScreen(String picked) {
        this.picked = picked == null || picked.isEmpty() ? "" : picked;
        this.closeButton = new SccButton(StatCollector.translateToLocal("scc.gui.report.close"), new Runnable() {

            @Override
            public void run() {
                close();
            }
        }).icon("close");
    }

    @Override
    public void initGui() {
        super.initGui();
        panelW = Math.min(width - 20, 300);
        panelH = Math.min(height - 20, 210);
        left = (width - panelW) / 2;
        top = (height - panelH) / 2;
        closeButton.bounds(left + panelW - 66, top + panelH - 20, 60, 15);
        int selected = indexOf(picked);
        scroll = Math.max(0, Math.min(maxScroll(), selected - 3));
        gears.clear();
        collectGears();
    }

    private void collectGears() {
        if (mc == null || mc.thePlayer == null || mc.thePlayer.inventory == null) {
            return;
        }
        EntityPlayer player = mc.thePlayer;
        for (int i = 0; i < player.inventory.armorInventory.length; i++) {
            ItemStack stack = player.inventory.armorInventory[i];
            if (GearDesign.paintable(stack)) {
                gears.add(new GearPick(stack, i));
            }
        }
        for (int i = 0; i < player.inventory.mainInventory.length; i++) {
            ItemStack stack = player.inventory.mainInventory[i];
            if (GearDesign.paintable(stack)) {
                gears.add(new GearPick(stack, BrushPaintMessage.ARMOR_SLOTS + i));
            }
        }
    }

    private int indexOf(String entry) {
        for (int i = 0; i < entries.length; i++) {
            if (entries[i].equals(entry)) {
                return i;
            }
        }
        return 0;
    }

    private void close() {
        if (mc != null) {
            mc.displayGuiScreen(null);
        }
    }

    public int visible() {
        return Math.max(1, (panelH - TOP_PAD - BOTTOM_PAD) / ROW);
    }

    public int maxScroll() {
        return Math.max(0, entries.length - visible());
    }

    private int listX() {
        return left + 6;
    }

    private int listY() {
        return top + TOP_PAD;
    }

    private int previewX() {
        return listX() + LIST_W + 6;
    }

    private int previewW() {
        return Math.max(40, left + panelW - 6 - previewX());
    }

    private int previewBoxY() {
        return listY() + 12;
    }

    private int gearY() {
        return previewBoxY() + 126;
    }

    private String hoveredEntry(int mouseX, int mouseY) {
        int x = listX();
        int y = listY();
        int rows = visible();
        if (mouseX >= x && mouseX < x + LIST_W && mouseY >= y && mouseY < y + rows * ROW) {
            int index = scroll + (mouseY - y) / ROW;
            return index >= 0 && index < entries.length ? entries[index] : null;
        }
        return null;
    }

    private int hoveredGear(int mouseX, int mouseY) {
        int x = previewX();
        int y = gearY();
        if (mouseX < x || mouseX >= x + previewW() || mouseY < y || mouseY >= y + 18) {
            return -1;
        }
        int visibleGears = Math.min(GEAR_CELLS, gears.size());
        for (int i = 0; i < visibleGears; i++) {
            int cellX = x + i * 18;
            if (mouseX >= cellX && mouseX < cellX + 18) {
                return gearScroll + i;
            }
        }
        return -1;
    }

    private String shownEntry(int mouseX, int mouseY) {
        String hovered = hoveredEntry(mouseX, mouseY);
        return hovered != null ? hovered : picked;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawGradientRect(0, 0, width, height, SccGui.SCREEN_BG, SccGui.SCREEN_BG);
        SccGui.panel(left, top, panelW, panelH, SccGui.BG);
        SccGui.header(left + 1, top + 1, panelW - 2, 14);
        SccGui.clippedText(
            fontRendererObj,
            StatCollector.translateToLocal("item.design_brush.name"),
            left + 6,
            top + 4,
            panelW - 12,
            SccGui.ACCENT);

        int x = listX();
        int y = listY();
        int rows = visible();
        for (int i = scroll; i < entries.length && i < scroll + rows; i++) {
            String entry = entries[i];
            int rowY = y + (i - scroll) * ROW;
            if (entry.equals(picked)) {
                SccGui.rect(x, rowY, x + LIST_W - 6, rowY + ROW, SccGui.HEADER);
            }
            if (mouseX >= x && mouseX < x + LIST_W - 6 && mouseY >= rowY && mouseY < rowY + ROW) {
                SccGui.rect(x, rowY, x + LIST_W - 6, rowY + ROW, SccGui.ROW_HOVER);
            }
            int[] swatch = BrushDesigns.swatch(entry);
            SccGui.rect(x + 2, rowY + 1, x + 12, rowY + 11, 0xFF000000 | swatch[1]);
            SccGui.rect(x + 4, rowY + 3, x + 10, rowY + 9, 0xFF000000 | swatch[0]);
            SccGui.clippedText(fontRendererObj, DesignBrushItem.name(entry), x + 16, rowY + 2, 96, SccGui.TEXT);
        }
        if (maxScroll() > 0) {
            SccGui.verticalScrollbar(x + LIST_W - 5, y, rows * ROW, entries.length, 1, rows, scroll);
        }

        String shown = shownEntry(mouseX, mouseY);
        String designId = shown == null || shown.isEmpty() ? null : shown;
        int px = previewX();
        int pw = previewW();
        SccGui.clippedText(
            fontRendererObj,
            DesignBrushItem.name(shown),
            px,
            listY(),
            pw,
            SccGui.ACCENT);

        int boxY = previewBoxY();
        SccGui.inset(px, boxY, pw, 80);
        int[] swatch = BrushDesigns.swatch(designId);
        int swatchSize = 36;
        int swatchX = px + (pw - swatchSize) / 2;
        int swatchY = boxY + 8;
        SccGui.rect(swatchX, swatchY, swatchX + swatchSize, swatchY + swatchSize, 0xFF000000 | swatch[1]);
        SccGui.rect(swatchX + 4, swatchY + 4, swatchX + swatchSize - 4, swatchY + swatchSize - 4, 0xFF000000 | swatch[0]);
        SccGui.rect(swatchX, swatchY, swatchX + swatchSize, swatchY + 1, 0x40000000);
        SccGui.rect(swatchX, swatchY + swatchSize - 1, swatchX + swatchSize, swatchY + swatchSize, 0x40FFFFFF);
        if (!gears.isEmpty()) {
            ItemStack sample = gears.get(0).stack;
            drawItem(sample, px + pw / 2 - 8, boxY + 44);
        }

        String desc = StatCollector.translateToLocal(
            designId == null ? "scc.brush.gui.standard" : "scc.brush.gui.design");
        int textY = boxY + 86;
        textY += drawWrapped(desc, px, textY, pw, 2, SccGui.MUTED);
        drawWrapped(StatCollector.translateToLocal("scc.brush.gui.hint"), px, textY + 4, pw, 2, SccGui.MUTED);

        int gy = gearY();
        SccGui.clippedText(
            fontRendererObj,
            StatCollector.translateToLocal(gears.isEmpty() ? "scc.brush.gui.no_gear" : "scc.brush.gui.gear"),
            px,
            gy - 11,
            pw,
            gears.isEmpty() ? SccGui.WARN : SccGui.MUTED);
        if (!gears.isEmpty()) {
            int visibleGears = Math.min(GEAR_CELLS, gears.size());
            int hoveredGear = hoveredGear(mouseX, mouseY);
            for (int i = 0; i < visibleGears; i++) {
                int gearIndex = gearScroll + i;
                if (gearIndex < 0 || gearIndex >= gears.size()) {
                    break;
                }
                int cellX = px + i * 18;
                SccGui.slot(cellX, gy);
                if (hoveredGear == gearIndex) {
                    SccGui.outline(cellX, gy, 18, 18, SccGui.ACCENT);
                }
                drawItem(gears.get(gearIndex).stack, cellX + 1, gy + 1);
            }
            if (gears.size() > GEAR_CELLS) {
                SccGui.clippedText(
                    fontRendererObj,
                    (gearScroll + 1) + "-" + Math.min(gears.size(), gearScroll + GEAR_CELLS) + "/" + gears.size(),
                    px,
                    gy + 19,
                    pw,
                    SccGui.MUTED);
            }
        }

        SccButton.renderAll(Collections.singletonList(closeButton), fontRendererObj, mouseX, mouseY);
        List<String> tip = SccButton.tooltipAt(Collections.singletonList(closeButton), mouseX, mouseY);
        if (tip == null || tip.isEmpty()) {
            int hoveredGear = hoveredGear(mouseX, mouseY);
            if (hoveredGear >= 0 && hoveredGear < gears.size()) {
                ItemStack gear = gears.get(hoveredGear).stack;
                tip = Collections.singletonList(
                    EnumChatFormatting.WHITE + safeName(gear)
                        + " "
                        + EnumChatFormatting.GRAY
                        + "("
                        + DesignBrushItem.name(GearDesign.design(gear))
                        + ")");
            }
        }
        if (tip != null && !tip.isEmpty()) {
            SccGui.tooltip(fontRendererObj, tip, mouseX, mouseY, width, height);
        }
    }

    private int drawWrapped(String text, int x, int y, int maxWidth, int maxLines, int color) {
        if (fontRendererObj == null || text == null || text.isEmpty()) {
            return 0;
        }
        List<String> lines = fontRendererObj.listFormattedStringToWidth(text, Math.max(10, maxWidth));
        int limit = Math.min(maxLines, lines == null ? 0 : lines.size());
        for (int i = 0; i < limit; i++) {
            fontRendererObj.drawStringWithShadow(lines.get(i), x, y + i * 10, color);
        }
        return limit * 10;
    }

    private void drawItem(ItemStack stack, int x, int y) {
        if (stack == null || mc == null) {
            return;
        }
        RenderHelper.enableGUIStandardItemLighting();
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        ITEM_RENDER.zLevel = 200.0F;
        ITEM_RENDER.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), stack, x, y);
        ITEM_RENDER.zLevel = 0.0F;
        RenderHelper.disableStandardItemLighting();
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (button == 0 && closeButton.click(mouseX, mouseY)) {
            return;
        }
        String hovered = hoveredEntry(mouseX, mouseY);
        if (hovered != null) {
            pick(hovered);
            return;
        }
        int gear = hoveredGear(mouseX, mouseY);
        if (button == 0 && gear >= 0 && gear < gears.size()) {
            ToolsNetwork.sendToServer(new BrushPaintMessage(gears.get(gear).slot));
            return;
        }
        super.mouseClicked(mouseX, mouseY, button);
    }

    private void pick(String design) {
        picked = design == null ? "" : design;
        ToolsNetwork.sendToServer(new BrushDesignMessage(picked));
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) {
            return;
        }
        int mouseX = Mouse.getEventX() * width / Math.max(1, mc.displayWidth);
        int mouseY = height - Mouse.getEventY() * height / Math.max(1, mc.displayHeight) - 1;
        if (mouseY >= gearY() - 11 && mouseY <= gearY() + 19) {
            int maxGear = Math.max(0, gears.size() - GEAR_CELLS);
            gearScroll = Math.max(0, Math.min(maxGear, gearScroll - (wheel > 0 ? -1 : 1)));
        } else {
            scroll = Math.max(0, Math.min(maxScroll(), scroll - (wheel > 0 ? -2 : 2)));
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == 1) {
            close();
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private static String safeName(ItemStack stack) {
        try {
            return stack.getDisplayName();
        } catch (Throwable ignored) {
            return "?";
        }
    }
}
