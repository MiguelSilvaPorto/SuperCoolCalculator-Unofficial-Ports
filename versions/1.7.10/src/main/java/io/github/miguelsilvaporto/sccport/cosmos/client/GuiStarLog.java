/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Star Logbook window adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/StarLogScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.terminal.client.SizedScreen;
import io.github.miguelsilvaporto.sccport.cosmos.StarLog;
import io.github.miguelsilvaporto.sccport.cosmos.StarLogLayout;
import io.github.miguelsilvaporto.sccport.cosmos.StarStats;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.window.TextFit;
import io.github.miguelsilvaporto.sccport.window.client.ClientFont;

@SideOnly(Side.CLIENT)
class GuiStarLog extends SizedScreen {

    private static final int ROW = 24;
    private static final int HEAD = 48;
    private static final int FOOT = 24;
    private static boolean lastStats;

    private final List<SccButton> buttons = new ArrayList<SccButton>();
    private int left;
    private int top;
    private int panelW;
    private int panelH;
    private int listX;
    private int listY;
    private int listW;
    private int listH;
    private int scroll;
    private boolean statsTab;

    GuiStarLog() {
        this.statsTab = lastStats;
    }

    @Override
    public int[] windowBounds() {
        return new int[] { left, top, panelW, panelH };
    }

    @Override
    public void initGui() {
        super.initGui();
        panelW = Math.min(width - 16, 300);
        panelH = Math.min(height - 16, 280);
        left = (width - panelW) / 2;
        top = (height - panelH) / 2;
        listX = left + 6;
        listY = top + HEAD;
        listW = panelW - 12;
        listH = panelH - HEAD - FOOT - 2;
        buttons.clear();
        buttons.add(new SccButton(StatCollector.translateToLocal("gui.done"), new Runnable() {

            @Override
            public void run() {
                close();
            }
        }).bounds(left + panelW - 88, top + panelH - 20, 80, 16));
        int tabW = (panelW - 20) / 2;
        final boolean wantStats = statsTab;
        SccButton milestones = new SccButton(
            StatCollector.translateToLocal("scc.starlog.tab.milestones"),
            new Runnable() {

                @Override
                public void run() {
                    setTab(false);
                }
            }).bounds(left + 8, top + 23, tabW, 13)
                .tabStyle(true)
                .selected(!statsTab);
        SccButton stats = new SccButton(StatCollector.translateToLocal("scc.starlog.tab.stats"), new Runnable() {

            @Override
            public void run() {
                setTab(true);
            }
        }).bounds(left + 12 + tabW, top + 23, tabW, 13)
            .tabStyle(true)
            .selected(statsTab);
        buttons.add(milestones);
        buttons.add(stats);
        if (statsTab) {
            StarLogClient.requestStats();
        }
        clampScroll();
    }

    private void close() {
        Minecraft.getMinecraft()
            .displayGuiScreen(null);
    }

    private void setTab(boolean stats) {
        if (stats != statsTab) {
            statsTab = stats;
            lastStats = stats;
            scroll = 0;
            initGui();
        }
    }

    private int rows() {
        return statsTab ? StarStats.ALL.size() : StarLog.ALL.size();
    }

    private void clampScroll() {
        int max = Math.max(0, rows() * ROW - listH);
        scroll = Math.max(0, Math.min(max, scroll));
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        FontRenderer font = fontRendererObj;
        Map<String, Integer> log = StarLogClient.log();
        int reached = 0;
        for (StarLog.Milestone milestone : StarLog.ALL) {
            if (log.containsKey(milestone.id())) {
                reached++;
            }
        }
        int total = StarLog.ALL.size();
        SccGui.panel(left, top, panelW, panelH, SccGui.BG);
        SccGui.header(left + 1, top + 1, panelW - 2, 20);
        TextFit.Width metrics = ClientFont.width(font);
        String count = StatCollector
            .translateToLocalFormatted("scc.starlog.count", Integer.valueOf(reached), Integer.valueOf(total));
        TextFit.Fit titleFit = StarLogLayout.title(metrics, StatCollector.translateToLocal("scc.starlog.title"), count);
        ClientFont.draw(font, titleFit, left + 8, top + 7, SccGui.ACCENT, false);
        TextFit.Fit countFit = StarLogLayout.count(metrics, count);
        ClientFont.draw(font, countFit, left + panelW - 8 - countFit.width(metrics), top + 7, SccGui.WARN, false);
        int barLeft = left + 8;
        int barRight = left + panelW - 8;
        SccGui.rect(barLeft, top + 39, barRight, top + 42, SccGui.BAR_BG);
        int fill = total == 0 ? 0 : (barRight - barLeft) * reached / total;
        if (fill > 0) {
            SccGui.rect(barLeft, top + 39, barLeft + fill, top + 42, SccGui.WARN);
        }
        SccGui.inset(listX, listY - 2, listW, listH + 4);
        List<String> tooltip = null;
        if (statsTab) {
            Map<String, Long> stats = StarLogClient.stats();
            int size = StarStats.ALL.size();
            enableScissor(listX, listY, listW, listH);
            for (int i = scroll / ROW; i < size; i++) {
                int y = listY + i * ROW - scroll;
                if (y >= listY + listH) {
                    break;
                }
                if (y + ROW <= listY) {
                    continue;
                }
                StarStats.Stat stat = StarStats.ALL.get(i);
                long value = stats.get(stat.id()) == null ? -1L
                    : stats.get(stat.id())
                        .longValue();
                int right = listX + listW - 8;
                if (overRow(mouseX, mouseY, y)) {
                    SccGui.rect(listX + 1, y, right, y + ROW, SccGui.ROW_HOVER);
                }
                if (value > 0L) {
                    SccGui.rect(listX + 1, y + 2, listX + 3, y + ROW - 2, SccGui.WARN);
                }
                drawIcon(StarLog.iconStack(stat.icon()), listX + 6, y + 4);
                String valueText = value < 0L ? "..." : String.valueOf(value);
                TextFit.Fit valueFit = StarLogLayout.statValue(metrics, valueText);
                int valueWidth = valueFit.width(metrics);
                int textX = listX + 28;
                TextFit.Fit nameFit = StarLogLayout
                    .statName(metrics, StatCollector.translateToLocal("scc.starlog.stat." + stat.id()), valueText);
                ClientFont.draw(font, nameFit, textX, y + 8, value > 0L ? SccGui.TEXT : SccGui.MUTED, false);
                ClientFont.draw(
                    font,
                    valueFit,
                    right - 4 - valueWidth,
                    y + 8,
                    value > 0L ? SccGui.WARN : SccGui.MUTED,
                    false);
            }
            disableScissor();
            if (mouseX >= listX && mouseX < listX + listW - 8 && mouseY >= listY && mouseY < listY + listH) {
                int index = (mouseY - listY + scroll) / ROW;
                if (index >= 0 && index < size) {
                    StarStats.Stat stat = StarStats.ALL.get(index);
                    tooltip = new ArrayList<String>();
                    tooltip
                        .add(EnumChatFormatting.GOLD + StatCollector.translateToLocal("scc.starlog.stat." + stat.id()));
                    tooltip.add(
                        EnumChatFormatting.GRAY
                            + StatCollector.translateToLocal("scc.starlog.stat." + stat.id() + ".hint"));
                }
            }
        } else {
            int size = StarLog.ALL.size();
            enableScissor(listX, listY, listW, listH);
            RenderHelper.enableGUIStandardItemLighting();
            for (int i = scroll / ROW; i < size; i++) {
                int y = listY + i * ROW - scroll;
                if (y >= listY + listH) {
                    break;
                }
                if (y + ROW <= listY) {
                    continue;
                }
                StarLog.Milestone milestone = StarLog.ALL.get(i);
                Integer day = log.get(milestone.id());
                boolean found = day != null;
                int right = listX + listW - 8;
                if (overRow(mouseX, mouseY, y)) {
                    SccGui.rect(listX + 1, y, right, y + ROW, SccGui.ROW_HOVER);
                }
                if (found) {
                    SccGui.rect(listX + 1, y + 2, listX + 3, y + ROW - 2, SccGui.WARN);
                }
                drawIcon(milestone.iconStack(), listX + 6, y + 4);
                if (!found) {
                    SccGui.rect(listX + 6, y + 4, listX + 22, y + 20, 0xB0080B10);
                }
                int textX = listX + 28;
                String dayText = found ? (day.intValue() == 0 ? StatCollector.translateToLocal("scc.starlog.before")
                    : StatCollector.translateToLocalFormatted("scc.starlog.day", day)) : "";
                String name = StatCollector.translateToLocal("scc.starlog." + milestone.id());
                if (found) {
                    TextFit.Fit dayFit = TextFit.single(dayText, 80, metrics, true);
                    int dayWidth = dayFit.width(metrics);
                    TextFit.Fit nameFit = StarLogLayout.rowName(metrics, name, dayText);
                    ClientFont.draw(font, nameFit, textX, y + 8, SccGui.TEXT, false);
                    ClientFont.draw(
                        font,
                        dayFit,
                        right - 4 - dayWidth,
                        y + 8,
                        day.intValue() == 0 ? SccGui.MUTED : SccGui.WARN,
                        false);
                } else {
                    TextFit.Fit nameFit = StarLogLayout.rowName(metrics, name, null);
                    ClientFont.draw(font, nameFit, textX, y + 2, SccGui.MUTED, false);
                    StarLogLayout.Hint hint = StarLogLayout
                        .rowHint(metrics, StatCollector.translateToLocal("scc.starlog." + milestone.id() + ".hint"));
                    int hintY = hint.lines.size() > 1 ? y + 10 : y + 13;
                    for (int h = 0; h < hint.lines.size(); h++) {
                        drawScaled(font, hint.lines.get(h), textX, hintY + h * 6, hint.scale, SccGui.MUTED);
                    }
                }
            }
            RenderHelper.disableStandardItemLighting();
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            disableScissor();
            if (mouseX >= listX && mouseX < listX + listW - 8 && mouseY >= listY && mouseY < listY + listH) {
                int index = (mouseY - listY + scroll) / ROW;
                if (index >= 0 && index < size) {
                    StarLog.Milestone milestone = StarLog.ALL.get(index);
                    Integer day = log.get(milestone.id());
                    tooltip = new ArrayList<String>();
                    tooltip
                        .add(EnumChatFormatting.GOLD + StatCollector.translateToLocal("scc.starlog." + milestone.id()));
                    if (day == null) {
                        tooltip.add(
                            EnumChatFormatting.GRAY
                                + StatCollector.translateToLocal("scc.starlog." + milestone.id() + ".hint"));
                    } else {
                        tooltip.add(
                            (day.intValue() == 0 ? EnumChatFormatting.GRAY : EnumChatFormatting.YELLOW)
                                + (day.intValue() == 0 ? StatCollector.translateToLocal("scc.starlog.before")
                                    : StatCollector.translateToLocalFormatted("scc.starlog.day", day)));
                    }
                }
            }
        }
        SccButton.renderAll(buttons, font, mouseX, mouseY);
        String footer = StatCollector.translateToLocal(statsTab ? "scc.starlog.stats.footer" : "scc.starlog.footer");
        TextFit.Fit footerFit = StarLogLayout.footer(metrics, footer);
        ClientFont.draw(font, footerFit, left + 8, top + panelH - 16, SccGui.MUTED, false);
        if (tooltip != null) {
            SccGui.tooltip(font, tooltip, mouseX, mouseY, width, height);
        }
        if (buttonsHover(mouseX, mouseY)) {
            List<String> tip = SccButton.tooltipAt(buttons, mouseX, mouseY);
            if (tip != null && !tip.isEmpty()) {
                SccGui.tooltip(font, tip, mouseX, mouseY, width, height);
            }
        }
    }

    private boolean buttonsHover(int mouseX, int mouseY) {
        return SccButton.tooltipAt(buttons, mouseX, mouseY) != null;
    }

    private boolean overRow(int mouseX, int mouseY, int y) {
        return mouseX >= listX && mouseX < listX + listW - 8
            && mouseY >= Math.max(y, listY)
            && mouseY < Math.min(y + ROW, listY + listH);
    }

    private static void drawScaled(FontRenderer font, String text, int x, int y, float scale, int color) {
        if (scale >= 0.999F) {
            font.drawString(text, x, y, color, false);
            return;
        }
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(x, y + (1.0F - scale) * 4.0F, 0.0F);
            GL11.glScalef(scale, scale, 1.0F);
            font.drawString(text, 0, 0, color, false);
        } finally {
            GL11.glPopMatrix();
        }
    }

    private void drawIcon(ItemStack stack, int x, int y) {
        if (stack == null || RenderItem.getInstance() == null) {
            return;
        }
        RenderItem.getInstance()
            .renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), stack, x, y);
    }

    private void enableScissor(int x, int y, int w, int h) {
        ScaledResolution resolution = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
        int scale = resolution.getScaleFactor();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(x * scale, mc.displayHeight - (y + h) * scale, w * scale, h * scale);
    }

    private void disableScissor() {
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton == 0 && SccButton.clicked(buttons, mouseX, mouseY)) {
            return;
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            scroll -= (wheel > 0 ? -1 : 1) * ROW * 2;
            clampScroll();
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
