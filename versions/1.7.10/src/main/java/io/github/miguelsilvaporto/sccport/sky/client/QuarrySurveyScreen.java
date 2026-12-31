/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Quarry Survey Tool window adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/QuarrySurveyScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sky.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.sky.QuarryEngine;
import io.github.miguelsilvaporto.sccport.sky.QuarrySurveyItem;
import io.github.miguelsilvaporto.sccport.sky.SkyNetwork;
import io.github.miguelsilvaporto.sccport.sky.TileEntityStarQuarry;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.StarFx;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Quarry Survey Tool window: six sliders and number fields, top view map, reset and close. */
@SideOnly(Side.CLIENT)
public final class QuarrySurveyScreen extends GuiScreen {

    public static final int[] ROWS = new int[] { 3, 4, 5, 1, 0, 2 };
    public static final int ROW_H = 15;
    public static final int LABEL_W = 52;
    public static final int SLIDER_X = 62;
    public static final int SLIDER_W = 84;
    public static final int NUM_X = 150;
    public static final int NUM_W = 36;
    public static final int MAP_X = 194;
    public static final int MAP_Y = 20;
    public static final int MAP_W = 100;
    public static final int MAP_H = 112;
    public static final int AREA_RGB = 8257456;
    public static final int ZONE_RGB = 5822207;
    public static final int BAD_RGB = 16734810;

    private final QuarrySurveyItem.Survey survey;
    private int[] fields;
    private final List<SccButton> buttons = new ArrayList<SccButton>();
    private int left;
    private int top;
    private int panelW;
    private int panelH;
    private int dragging = -1;
    private int typing = -1;
    private String typed = "";
    private boolean dirty;
    private int sendWait;

    public QuarrySurveyScreen(ItemStack stack) {
        this.survey = QuarrySurveyItem.survey(stack);
        this.fields = this.survey == null ? null : this.survey.clampAll(this.survey.fields());
    }

    public static int panelWidth(int screenWidth) {
        return Math.min(screenWidth - 20, 300);
    }

    public static int panelHeight(int screenHeight) {
        return Math.min(screenHeight - 20, 204);
    }

    public static int panelLeft(int screenWidth) {
        int width = panelWidth(screenWidth);
        return Math.max(10, Math.min(24, (screenWidth - width) / 2));
    }

    public static int panelTop(int screenHeight) {
        return (screenHeight - panelHeight(screenHeight)) / 2;
    }

    public static int rowY(int top, int row) {
        return top + (row < 3 ? 32 : 46) + row * ROW_H;
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void initGui() {
        panelW = panelWidth(width);
        panelH = panelHeight(height);
        left = panelLeft(width);
        top = panelTop(height);
        buttons.clear();
        SccButton reset = new SccButton(tr("scc.gui.survey.reset"), new Runnable() {

            @Override
            public void run() {
                resetToQuarry();
            }
        });
        reset.bounds(left + 6, top + panelH - 20, 120, 15)
            .icon("cycle")
            .tipLines(oneLine(tr("scc.gui.survey.reset.tip")));
        buttons.add(reset);
        SccButton close = new SccButton(tr("scc.gui.report.close"), new Runnable() {

            @Override
            public void run() {
                if (mc != null) {
                    mc.displayGuiScreen(null);
                }
            }
        });
        close.bounds(left + panelW - 66, top + panelH - 20, 60, 15)
            .icon("close");
        buttons.add(close);
        if (fields != null) {
            QuarrySurveyOverlay.preview(fields);
        }
    }

    private static String tr(String key) {
        return StatCollector.translateToLocal(key);
    }

    private static String trf(String key, Object... args) {
        return StatCollector.translateToLocalFormatted(key, args);
    }

    private static List<String> oneLine(String line) {
        List<String> list = new ArrayList<String>(1);
        list.add(line);
        return list;
    }

    private void resetToQuarry() {
        if (survey == null || mc == null || mc.theWorld == null) {
            return;
        }
        if (mc.theWorld.getTileEntity(survey.coreX(), survey.coreY(), survey.coreZ()) instanceof TileEntityStarQuarry) {
            TileEntityStarQuarry quarry = (TileEntityStarQuarry) mc.theWorld
                .getTileEntity(survey.coreX(), survey.coreY(), survey.coreZ());
            int[] values = new int[6];
            for (int i = 0; i < 6; i++) {
                values[i] = quarry.core()
                    .effective(i);
            }
            change(values);
        } else if (survey.a() != null && survey.b() != null) {
            change(survey.fieldsFor(survey.a(), survey.b()));
        }
    }

    private void change(int[] values) {
        int[] next = survey.clampAll(values);
        if (!Arrays.equals(next, fields)) {
            fields = next;
            dirty = true;
            QuarrySurveyOverlay.preview(fields);
        }
    }

    private void set(int field, int value) {
        int[] next = fields.clone();
        next[field] = value;
        change(next);
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (dirty && ++sendWait >= 3) {
            flush();
        }
    }

    private void flush() {
        if (dirty && fields != null) {
            dirty = false;
            sendWait = 0;
            SkyNetwork.sendSurvey(fields.clone());
        }
    }

    @Override
    public void onGuiClosed() {
        commitTyped();
        flush();
        QuarrySurveyOverlay.preview(null);
        super.onGuiClosed();
    }

    private int min(int field) {
        switch (field) {
            case 3:
            case 4:
                return -survey.maxSide();
            case 5:
                return -survey.maxDepth();
            default:
                return 1;
        }
    }

    private int max(int field) {
        switch (field) {
            case 2:
                return survey.maxDepth();
            case 3:
                return survey.maxSide() + survey.maxSize() - fields[1];
            case 4:
                return survey.maxSide() + survey.maxSize() - fields[0];
            case 5:
                return survey.maxHeight();
            default:
                return survey.maxSize();
        }
    }

    private int rgb() {
        SccTier tier = survey.sccTier();
        return tier == SccTier.BASIC ? 14722618 : tier.color() & 0xFFFFFF;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        int color = rgb();
        SccGui.panel(left, top, panelW, panelH, SccGui.BG);
        SccGui.header(left + 1, top + 1, panelW - 2, 14);
        StarFx.frame(left, top, panelW, panelH, color);
        String tierName = StatCollector.translateToLocal(
            "scc.tier." + survey.sccTier()
                .id());
        StarFx.badge(fontRendererObj, tierName, left + panelW - 8, top + 4, color);
        SccGui.clippedText(
            fontRendererObj,
            tr("item.quarry_survey_tool.name"),
            left + 8,
            top + 4,
            Math.max(0, panelW - 24 - fontRendererObj.getStringWidth(tierName)),
            SccGui.ACCENT);
        SccGui.section(left + 8, top + 20, left + 186, color);
        SccGui.clippedText(fontRendererObj, tr("scc.gui.survey.offset"), left + 8, top + 20, 120, SccGui.MUTED);
        SccGui.section(left + 8, top + 79, left + 186, color);
        SccGui.clippedText(fontRendererObj, tr("scc.gui.survey.size"), left + 8, top + 79, 120, SccGui.MUTED);
        int hoverRow = -1;
        for (int row = 0; row < ROWS.length; row++) {
            int field = ROWS[row];
            int y = rowY(top, row);
            SccGui
                .clippedText(fontRendererObj, tr("scc.gui.quarry.f." + field), left + 8, y + 2, LABEL_W, SccGui.MUTED);
            drawSlider(left + SLIDER_X, y + 1, field, color, dragging == row || overSlider(row, mouseX, mouseY));
            if (typing == row) {
                SccGui.inset(left + NUM_X, y, NUM_W, 11);
                SccGui.clippedText(fontRendererObj, typed + "_", left + NUM_X + 2, y + 2, NUM_W - 4, SccGui.ACCENT);
            } else {
                SccGui.inset(left + NUM_X, y, NUM_W, 11);
                String value = String.valueOf(fields[field]);
                int valueWidth = fontRendererObj.getStringWidth(value);
                SccGui.clippedText(
                    fontRendererObj,
                    value,
                    left + NUM_X + NUM_W - 3 - valueWidth,
                    y + 2,
                    NUM_W - 4,
                    SccGui.TEXT);
            }
            if (mouseX >= left + 8 && mouseX < left + NUM_X + NUM_W && mouseY >= y && mouseY < y + ROW_H - 2) {
                hoverRow = row;
            }
        }
        StarFx.stage(
            left + MAP_X - 1,
            top + MAP_Y - 1,
            MAP_W + 2,
            MAP_H + 2,
            color,
            survey.coreX() * 31L + survey.coreZ());
        sketch(left + MAP_X, top + MAP_Y, MAP_W, MAP_H, color);
        QuarryEngine.Area area = survey.area();
        int infoY = top + 138;
        SccGui.fittedText(
            fontRendererObj,
            trf(
                "scc.gui.survey.linked",
                StatCollector.translateToLocal(
                    "scc.tier." + survey.sccTier()
                        .id()),
                SccGui.num(survey.coreX()),
                SccGui.num(survey.coreY()),
                SccGui.num(survey.coreZ())),
            left + 8,
            infoY,
            panelW - 16,
            SccGui.TEXT);
        SccGui.fittedText(
            fontRendererObj,
            trf(
                "scc.gui.survey.limits",
                SccGui.num(survey.maxSize()),
                SccGui.num(survey.maxSide()),
                SccGui.num(survey.maxDepth())),
            left + 8,
            infoY + 11,
            panelW - 16,
            SccGui.MUTED);
        SccGui.fittedText(
            fontRendererObj,
            trf(
                "scc.gui.survey.area",
                SccGui.num(area.sizeX()),
                SccGui.num(area.sizeZ()),
                SccGui.num(area.sizeY()),
                SccGui.num(area.maxY()),
                SccGui.num(area.minY())),
            left + 8,
            infoY + 22,
            panelW - 16,
            0xFF7DD2E0);
        SccGui.fittedText(fontRendererObj, tr("scc.gui.survey.hint"), left + 8, infoY + 36, panelW - 16, SccGui.MUTED);
        SccButton.renderAll(buttons, fontRendererObj, mouseX, mouseY);
        boolean buttonTip = false;
        for (SccButton button : buttons) {
            if (button != null && button.isOver(mouseX, mouseY)
                && !button.tooltipLines()
                    .isEmpty()) {
                SccGui.tooltip(fontRendererObj, button.tooltipLines(), mouseX, mouseY, width, height);
                buttonTip = true;
                break;
            }
        }
        if (!buttonTip) {
            if (hoverRow >= 0 && dragging < 0 && typing < 0) {
                int field = ROWS[hoverRow];
                List<String> lines = new ArrayList<String>(4);
                lines.add(EnumChatFormatting.GOLD + tr("scc.gui.quarry.f." + field));
                lines.add(EnumChatFormatting.GRAY + tr("scc.gui.quarry.f." + field + ".tip"));
                lines.add(
                    EnumChatFormatting.AQUA
                        + trf("scc.gui.survey.range", SccGui.num(min(field)), SccGui.num(max(field))));
                lines.add(EnumChatFormatting.DARK_GRAY + tr("scc.gui.survey.step"));
                SccGui.tooltip(fontRendererObj, lines, mouseX, mouseY, width, height);
            } else if (mouseX >= left + MAP_X && mouseX < left + MAP_X + MAP_W
                && mouseY >= top + MAP_Y
                && mouseY < top + MAP_Y + MAP_H) {
                    List<String> lines = new ArrayList<String>(3);
                    lines.add(EnumChatFormatting.GOLD + tr("scc.gui.survey.map"));
                    lines.add(EnumChatFormatting.GRAY + tr("scc.gui.survey.map.tip"));
                    lines.add(
                        EnumChatFormatting.DARK_GRAY + (SccGui.num(area.minX()) + " "
                            + SccGui.num(area.maxY())
                            + " "
                            + SccGui.num(area.minZ())
                            + "  \u2192  "
                            + SccGui.num(area.maxX())
                            + " "
                            + SccGui.num(area.minY())
                            + " "
                            + SccGui.num(area.maxZ())));
                    SccGui.tooltip(fontRendererObj, lines, mouseX, mouseY, width, height);
                }
        }
    }

    private void drawSlider(int x, int y, int field, int color, boolean hover) {
        int low = min(field);
        int high = max(field);
        float fraction = high <= low ? 1.0F : (float) (fields[field] - low) / (high - low);
        SccGui.inset(x, y + 2, SLIDER_W, 6);
        int fill = Math.round(82.0F * fraction);
        if (fill > 0) {
            StarFx.vGradient(
                x + 1,
                y + 3,
                x + 1 + fill,
                y + 7,
                StarFx.blend(0xFF000000 | color, -1, 0.2F),
                StarFx.blend(0xFF000000 | color, -16777216, 0.4F));
        }
        if (low < 0 && high > 0) {
            int zero = x + 1 + Math.round(82.0F * ((float) (-low) / (high - low)));
            SccGui.rect(zero, y + 1, zero + 1, y + 9, StarFx.argb(0xFFFFFF, 0.35F));
        }
        int knob = x + 1 + fill;
        SccGui.rect(knob - 2, y, knob + 2, y + 10, hover ? 0xFFFFFFFF : StarFx.blend(0xFF000000 | color, -1, 0.5F));
        SccGui.rect(knob - 1, y + 1, knob + 1, y + 9, 0xFF000000 | color);
        if (hover) {
            StarFx.glow(knob, y + 5, 5, color, 0.5F);
        }
    }

    private void sketch(int x, int y, int width, int height, int color) {
        AxisAlignedBB reach = survey.reachBox(survey.coreY());
        QuarryEngine.Area area = survey.area();
        double reachX = Math.max(1.0D, reach.maxX - reach.minX);
        double reachZ = Math.max(1.0D, reach.maxZ - reach.minZ);
        float scale = (float) Math.min((width - 12) / reachX, (height - 22) / reachZ);
        double originX = x + (width - reachX * scale) / 2.0D;
        double originZ = y + 4 + (height - 16 - reachZ * scale) / 2.0D;
        int rx1 = (int) Math.round(originX);
        int rx2 = (int) Math.round(originX + reachX * scale);
        int rz1 = (int) Math.round(originZ);
        int rz2 = (int) Math.round(originZ + reachZ * scale);
        SccGui.rect(rx1, rz1, rx2, rz2, StarFx.argb(color, 0.08F));
        SccGui.outline(rx1, rz1, rx2 - rx1, rz2 - rz1, StarFx.argb(color, 0.7F));
        StarFx.corners(rx1 - 1, rz1 - 1, rx2 - rx1 + 2, rz2 - rz1 + 2, 4, StarFx.argb(color, 1.0F));
        int ax1 = (int) Math.floor(originX + (area.minX() - reach.minX) * scale);
        int ax2 = (int) Math.ceil(originX + (area.maxX() + 1 - reach.minX) * scale);
        int az1 = (int) Math.floor(originZ + (area.minZ() - reach.minZ) * scale);
        int az2 = (int) Math.ceil(originZ + (area.maxZ() + 1 - reach.minZ) * scale);
        ax2 = Math.max(ax2, ax1 + 2);
        az2 = Math.max(az2, az1 + 2);
        float pulse = 0.75F + 0.25F * (float) Math.sin(StarFx.time() * 0.15F);
        SccGui.rect(ax1, az1, ax2, az2, StarFx.argb(AREA_RGB, 0.28F));
        SccGui.outline(ax1, az1, ax2 - ax1, az2 - az1, StarFx.argb(AREA_RGB, pulse));
        int cx = (int) Math.round(originX + (survey.coreX() + 0.5D - reach.minX) * scale);
        int cz = (int) Math.round(originZ + (survey.coreZ() + 0.5D - reach.minZ) * scale);
        int back = survey.back();
        int dirX = back == 1 ? 1 : (back == 3 ? -1 : 0);
        int dirZ = back == 0 ? -1 : (back == 2 ? 1 : 0);
        drawLine(cx, cz, cx + dirX * 7, cz + dirZ * 7, 0xFFFFC64E);
        StarFx.glow(cx, cz, 4, 16762414, 0.7F);
        SccGui.rect(cx - 1, cz - 1, cx + 2, cz + 2, 0xFFFFC64E);
        QuarrySurveyItem.Pos[] points = new QuarrySurveyItem.Pos[] { survey.a(), survey.b() };
        for (QuarrySurveyItem.Pos point : points) {
            if (point == null) {
                continue;
            }
            int px = (int) Math.round(originX + (point.x() + 0.5D - reach.minX) * scale);
            int pz = (int) Math.round(originZ + (point.z() + 0.5D - reach.minZ) * scale);
            SccGui.rect(px - 1, pz - 1, px + 2, pz + 2, 0xFF58A6FF);
        }
        fontRendererObj.drawStringWithShadow("N", x + width - 8, y + 2, 0x9FFFFFFF);
        SccGui.clippedText(
            fontRendererObj,
            area.sizeX() + "\u00d7" + area.sizeZ() + "\u00d7" + area.sizeY(),
            x + 3,
            y + height - 10,
            width - 6,
            0xDFFFFFFF);
    }

    private static void drawLine(int x1, int y1, int x2, int y2, int color) {
        int steps = Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1));
        if (steps <= 0) {
            SccGui.rect(x1, y1, x1 + 1, y1 + 1, color);
            return;
        }
        for (int i = 0; i <= steps; i++) {
            int px = x1 + (x2 - x1) * i / steps;
            int py = y1 + (y2 - y1) * i / steps;
            SccGui.rect(px, py, px + 1, py + 1, color);
        }
    }

    private boolean overSlider(int row, double mouseX, double mouseY) {
        int y = rowY(top, row);
        return mouseX >= left + SLIDER_X - 2 && mouseX < left + SLIDER_X + SLIDER_W + 2
            && mouseY >= y
            && mouseY < y + 11;
    }

    private int numberFieldAt(double mouseX, double mouseY) {
        if (mouseX < left + NUM_X || mouseX >= left + NUM_X + NUM_W) {
            return -1;
        }
        for (int row = 0; row < ROWS.length; row++) {
            int y = rowY(top, row);
            if (mouseY >= y && mouseY < y + 11) {
                return row;
            }
        }
        return -1;
    }

    private void dragTo(double mouseX) {
        if (dragging < 0) {
            return;
        }
        int field = ROWS[dragging];
        int low = min(field);
        int high = max(field);
        double fraction = Math.max(0.0D, Math.min(1.0D, (mouseX - left - SLIDER_X - 1.0D) / 82.0D));
        set(field, (int) Math.round(low + fraction * (high - low)));
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        int fieldRow = numberFieldAt(mouseX, mouseY);
        if (fieldRow >= 0 && mouseButton == 0) {
            commitTyped();
            typing = fieldRow;
            typed = "";
            return;
        }
        commitTyped();
        for (SccButton button : buttons) {
            if (button != null && button.click(mouseX, mouseY)) {
                return;
            }
        }
        for (int row = 0; row < ROWS.length; row++) {
            if (mouseButton == 0 && overSlider(row, mouseX, mouseY)) {
                dragging = row;
                dragTo(mouseX);
                return;
            }
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedButton, long timeSinceLastClick) {
        if (dragging >= 0) {
            dragTo(mouseX);
            return;
        }
        super.mouseClickMove(mouseX, mouseY, clickedButton, timeSinceLastClick);
    }

    @Override
    protected void mouseMovedOrUp(int mouseX, int mouseY, int state) {
        if (dragging >= 0) {
            dragging = -1;
            flush();
            return;
        }
        super.mouseMovedOrUp(mouseX, mouseY, state);
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0 || mc == null || mc.displayWidth <= 0 || mc.displayHeight <= 0) {
            return;
        }
        int mx = Mouse.getEventX() * width / mc.displayWidth;
        int my = height - Mouse.getEventY() * height / mc.displayHeight - 1;
        for (int row = 0; row < ROWS.length; row++) {
            int y = rowY(top, row);
            if (mx >= left + 8 && mx < left + NUM_X + NUM_W && my >= y && my < y + ROW_H) {
                int step = isCtrlKeyDown() ? 64 : (isShiftKeyDown() ? 16 : 1);
                set(ROWS[row], fields[ROWS[row]] + (wheel > 0 ? step : -step));
                return;
            }
        }
    }

    private void commitTyped() {
        if (typing < 0) {
            return;
        }
        int field = ROWS[typing];
        typing = -1;
        String value = typed.trim();
        typed = "";
        if (!value.isEmpty() && !"-".equals(value)) {
            try {
                set(field, Integer.parseInt(value));
            } catch (NumberFormatException ignored) {
                // Leave the field unchanged.
            }
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (typing < 0) {
            super.keyTyped(typedChar, keyCode);
            return;
        }
        if (keyCode == Keyboard.KEY_ESCAPE) {
            typing = -1;
            typed = "";
            return;
        }
        if (keyCode == Keyboard.KEY_BACK) {
            if (!typed.isEmpty()) {
                typed = typed.substring(0, typed.length() - 1);
            }
            return;
        }
        if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER || keyCode == Keyboard.KEY_TAB) {
            int next = typing + 1;
            boolean tab = keyCode == Keyboard.KEY_TAB;
            commitTyped();
            if (tab && next < ROWS.length) {
                typing = next;
                typed = "";
            }
            return;
        }
        if ((typedChar >= '0' && typedChar <= '9'
            && typed.replace("-", "")
                .length() < 5)
            || typedChar == '-' && typed.isEmpty()) {
            typed = typed + typedChar;
        }
    }
}
