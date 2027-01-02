/*
 * Part of Super Cool Calculator (Unofficial Port). Own addition, not in the original.
 */
package io.github.miguelsilvaporto.sccport.growth.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.growth.GrowthMenu;
import io.github.miguelsilvaporto.sccport.growth.GrowthSamples;
import io.github.miguelsilvaporto.sccport.growth.TileEntityGrowthCalculator;
import io.github.miguelsilvaporto.sccport.terminal.client.SccContainerScreen;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;

@SideOnly(Side.CLIENT)
public class GuiGrowthCalculator extends SccContainerScreen<GrowthMenu> {

    private static final int W = 176;
    private static final int H = 192;
    private static final int TEXT_X = 40;
    private static final int SHOWN = 9;

    private final TileEntityGrowthCalculator tile;

    public GuiGrowthCalculator(GrowthMenu menu) {
        super(menu);
        this.tile = menu.tile();
        this.xSize = W;
        this.ySize = H;
        this.titleLabelX = 8;
        this.titleLabelY = 4;
    }

    @Override
    protected String windowTitle() {
        return StatCollector.translateToLocal("scc.gui.growth.title");
    }

    @Override
    protected int frameRgb() {
        return tile.tier()
            .color() & 0xFFFFFF;
    }

    @Override
    protected void drawWindowBackground(float partialTicks, int mouseX, int mouseY) {
        int left = guiLeft;
        int top = guiTop;
        SccGui.panel(left, top, W, H, SccGui.BG);
        SccGui.header(left + 1, top + 1, W - 2, 14);
        SccGui.slotsAround(left + GrowthMenu.SLOT_X, top + GrowthMenu.SEED_Y, 1, 1);
        SccGui.slotsAround(left + GrowthMenu.SLOT_X, top + GrowthMenu.SOIL_Y, 1, 1);
        SccGui.slotsAround(left + 8, top + GrowthMenu.YIELD_Y, SHOWN, 1);
        SccGui.slotsAround(left + 8, top + GrowthMenu.INV_Y, 9, 3);
        SccGui.slotsAround(left + 8, top + GrowthMenu.HOTBAR_Y, 9, 1);
        int barW = W - TEXT_X - 8;
        SccGui.inset(left + TEXT_X, top + 22, barW, 8);
        float fill = (barW - 2) * tile.growth(partialTicks);
        int full = (int) fill;
        int barX = left + TEXT_X + 1;
        if (full > 0) {
            SccGui.rect(barX, top + 23, barX + full, top + 29, SccGui.GOOD);
        }
        // The last column fades in, so that a slow plant moves evenly too.
        int fade = (int) ((fill - full) * 255.0F);
        if (fade > 8) {
            SccGui.rect(barX + full, top + 23, barX + full + 1, top + 29, fade << 24 | SccGui.GOOD & 0xFFFFFF);
        }
    }

    private int stateColour() {
        String state = tile.state();
        if ("growing".equals(state)) {
            return SccGui.GOOD;
        }
        return "empty".equals(state) || "looking".equals(state) ? SccGui.MUTED : SccGui.WARN;
    }

    private String stateText() {
        String state = tile.state();
        int space = state.indexOf(' ');
        String key = "scc.gui.growth.state." + (space < 0 ? state : state.substring(0, space));
        String text = StatCollector.translateToLocal(key);
        return text.equals(key) ? StatCollector.translateToLocal("scc.gui.growth.state.error") : text;
    }

    @Override
    protected void drawOverlay(int mouseX, int mouseY) {
        int left = guiLeft;
        int top = guiTop;
        int width = W - TEXT_X - 8;
        text().text(stateText(), left + TEXT_X, top + 34, width, stateColour());
        int ticks = TileEntityGrowthCalculator.ticksPerHarvest(tile.tier());
        text().text(
            StatCollector.translateToLocalFormatted(
                "scc.gui.growth.speed",
                Integer.valueOf(ticks / 20),
                Integer.valueOf(TileEntityGrowthCalculator.fePerTick(tile.tier()))),
            left + TEXT_X,
            top + 46,
            width,
            SccGui.MUTED);
        text().text(
            StatCollector.translateToLocalFormatted("scc.gui.growth.harvests", Long.valueOf(tile.harvests())),
            left + TEXT_X,
            top + 57,
            width,
            SccGui.MUTED);
        text().text(
            StatCollector.translateToLocal("scc.gui.growth.gives"),
            left + 8,
            top + GrowthMenu.YIELD_Y - 11,
            W - 16,
            SccGui.TEXT);
        List<GrowthSamples.Yield> yields = tile.yields();
        for (int i = 0; i < yields.size() && i < SHOWN; i++) {
            drawYield(yields.get(i), left + 8 + i * 18, top + GrowthMenu.YIELD_Y);
        }
        List<String> tip = tip(mouseX - left, mouseY - top);
        if (!tip.isEmpty()) {
            SccGui.tooltip(fontRendererObj, tip, mouseX, mouseY, this.width, height);
        }
    }

    private void drawYield(GrowthSamples.Yield yield, int x, int y) {
        RenderHelper.enableGUIStandardItemLighting();
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), yield.stack(), x, y);
        RenderHelper.disableStandardItemLighting();
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        String amount = amount(yield.hundredths(), true);
        GL11.glPushMatrix();
        GL11.glTranslatef(x + 17 - fontRendererObj.getStringWidth(amount) * 0.5F, y + 12.0F, 0.0F);
        GL11.glScalef(0.5F, 0.5F, 1.0F);
        fontRendererObj.drawStringWithShadow(amount, 0, 0, 0xFFFFFF);
        GL11.glPopMatrix();
    }

    private static String amount(long hundredths, boolean brief) {
        if (hundredths % 100L == 0L || brief && hundredths >= 1000L) {
            return Long.toString(Math.round(hundredths / 100.0D));
        }
        return String.format(Locale.ROOT, brief ? "%.1f" : "%.2f", hundredths / 100.0D);
    }

    private List<String> tip(int x, int y) {
        if (x >= 8 && x < 8 + SHOWN * 18 && y >= GrowthMenu.YIELD_Y && y < GrowthMenu.YIELD_Y + 17) {
            int at = (x - 8) / 18;
            if (at < tile.yields()
                .size()) {
                GrowthSamples.Yield yield = tile.yields()
                    .get(at);
                List<String> lines = new ArrayList<String>();
                lines.add(
                    yield.stack()
                        .getDisplayName());
                lines.add(
                    EnumChatFormatting.GRAY + StatCollector
                        .translateToLocalFormatted("scc.gui.growth.mean", amount(yield.hundredths(), false)));
                return lines;
            }
        }
        if (x >= GrowthMenu.SLOT_X && x < GrowthMenu.SLOT_X + 16) {
            ItemStack held = mc.thePlayer.inventory.getItemStack();
            boolean seed = y >= GrowthMenu.SEED_Y && y < GrowthMenu.SEED_Y + 16;
            boolean soil = y >= GrowthMenu.SOIL_Y && y < GrowthMenu.SOIL_Y + 16;
            int slot = seed ? TileEntityGrowthCalculator.SLOT_SEED : TileEntityGrowthCalculator.SLOT_SOIL;
            if ((seed || soil) && held == null
                && tile.content()
                    .getStackInSlot(slot) == null) {
                return Collections.singletonList(
                    StatCollector.translateToLocal(seed ? "scc.gui.growth.seed" : "scc.gui.growth.soil"));
            }
        }
        return Collections.emptyList();
    }
}
