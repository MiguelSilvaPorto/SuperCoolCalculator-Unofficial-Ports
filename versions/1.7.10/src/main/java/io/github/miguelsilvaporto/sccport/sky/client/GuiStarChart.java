/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Star Chart window adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * files de/scc/calculator/client/screen/StarChartScreen.java and SkyMap.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sky.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.terminal.client.SizedScreen;
import io.github.miguelsilvaporto.sccport.sky.Conjunctions;
import io.github.miguelsilvaporto.sccport.sky.LensItem;
import io.github.miguelsilvaporto.sccport.sky.LensStats;
import io.github.miguelsilvaporto.sccport.sky.Photons;
import io.github.miguelsilvaporto.sccport.sky.Sky;
import io.github.miguelsilvaporto.sccport.sky.SkyConfig;
import io.github.miguelsilvaporto.sccport.sky.SkyObject;
import io.github.miguelsilvaporto.sccport.sky.SkyText;
import io.github.miguelsilvaporto.sccport.sky.SkyWorld;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Star Chart: sky map, object altitudes, conjunction, moon countdown and photon forecast. */
@SideOnly(Side.CLIENT)
public final class GuiStarChart extends SizedScreen {

    private static final int W = 256;
    private static final int H = 248;
    private static final int MAP_R = 46;
    private static final int BARS = 48;
    private static final int CHART_H = 40;
    private static final int COL_LABELS_Y = 20;
    private static final int ROWS_Y = 31;
    private static final int ROW_H = 11;
    private static final int CONJ_Y = 94;
    private static final int MOON_Y = 116;
    private static final int FORECAST_Y = 154;

    private final List<SccButton> buttons = new ArrayList<SccButton>();
    private SccTier lensTier = SccTier.BASIC;
    private double hoverValue;
    private int hoverBar = -1;

    public GuiStarChart() {
        if (mc != null && mc.thePlayer != null) {
            for (ItemStack stack : mc.thePlayer.inventory.mainInventory) {
                if (stack != null && stack.getItem() instanceof LensItem) {
                    SccTier tier = ((LensItem) stack.getItem()).tier();
                    if (tier.ordinal() > lensTier.ordinal()) {
                        lensTier = tier;
                    }
                }
            }
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private int left() {
        return (width - W) / 2;
    }

    private int top() {
        return (height - H) / 2;
    }

    @Override
    public int[] windowBounds() {
        return new int[] { left(), top(), W, H };
    }

    @Override
    public void initGui() {
        buttons.clear();
        SccButton previous = new SccButton("<", new Runnable() {

            @Override
            public void run() {
                cycle(-1);
            }
        });
        previous.bounds(left() + W - 8 - 14 - 90 - 14, top() + FORECAST_Y - 3, 14, 14);
        previous.tipLines(
            Collections.singletonList(
                EnumChatFormatting.GRAY + SkyText.tr("scc.gui.chart.lens.tip", "The forecast is for this lens.")));
        buttons.add(previous);
        SccButton next = new SccButton(">", new Runnable() {

            @Override
            public void run() {
                cycle(1);
            }
        });
        next.bounds(left() + W - 8 - 14, top() + FORECAST_Y - 3, 14, 14);
        next.tipLines(
            Collections.singletonList(
                EnumChatFormatting.GRAY + SkyText.tr("scc.gui.chart.lens.tip", "The forecast is for this lens.")));
        buttons.add(next);
    }

    private void cycle(int direction) {
        SccTier[] tiers = SccTier.values();
        lensTier = tiers[(lensTier.ordinal() + direction + tiers.length) % tiers.length];
    }

    private long dayTime() {
        return mc == null || mc.theWorld == null ? 0L : mc.theWorld.getWorldTime();
    }

    private int mapCx() {
        return left() + 8 + MAP_R;
    }

    private int mapCy() {
        return top() + 20 + MAP_R;
    }

    private int colX() {
        return left() + 8 + 92 + 10;
    }

    private int colW() {
        return left() + W - 8 - colX();
    }

    private int chartX() {
        return left() + 8;
    }

    private int chartY() {
        return top() + FORECAST_Y + 14;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        FontRenderer font = fontRendererObj;
        if (font == null || mc == null || mc.theWorld == null) {
            return;
        }
        long dayTime = dayTime();
        double turn = SkyObject.turn(dayTime, partialTicks);
        boolean sky = SkyWorld.isSkyWorld(mc.theWorld);
        float night = Math.min(1.0F, mc.theWorld.getStarBrightness(partialTicks) * 2.0F);
        SccGui.panel(left(), top(), W, H, SccGui.BG);
        SccGui.header(left() + 1, top() + 1, W - 2, 14);
        SccGui.clippedText(
            font,
            SkyText.tr("scc.gui.chart.title", "Star Chart"),
            left() + 8,
            top() + 4,
            240,
            SccGui.ACCENT);
        SkyMapClient.draw(font, mapCx(), mapCy(), MAP_R, turn, dayTime, night, 0, 0, false);
        drawObjects(font, dayTime, turn);
        drawConjunction(font, dayTime);
        drawMoon(font, dayTime, mc.theWorld.getMoonPhase());
        drawForecast(font, dayTime, mouseX, mouseY);
        if (!sky) {
            font.drawSplitString(
                EnumChatFormatting.YELLOW + SkyText.tr("scc.gui.chart.nosky", "No sky objects here"),
                left() + 8,
                top() + H - 20,
                W - 16,
                SccGui.WARN);
        }
        SccButton.renderAll(buttons, font, mouseX, mouseY);
        List<String> buttonTip = SccButton.tooltipAt(buttons, mouseX, mouseY);
        if (buttonTip != null) {
            SccGui.tooltip(font, buttonTip, mouseX, mouseY, width, height);
        } else {
            List<String> tip = hoverTip(font, mouseX, mouseY, dayTime, turn);
            if (tip != null) {
                SccGui.tooltip(font, tip, mouseX, mouseY, width, height);
            }
        }
    }

    private void drawObjects(FontRenderer font, long dayTime, double turn) {
        int x = colX();
        int w = colW();
        font.drawString(SkyText.tr("scc.gui.chart.sky", "In the sky"), x, top() + COL_LABELS_Y, SccGui.MUTED, false);
        String peak = SkyText.tr("scc.gui.chart.peak", "Highest in");
        int peakWidth = Math
            .min(font.getStringWidth(peak), w - font.getStringWidth(SkyText.tr("scc.gui.chart.sky", "In the sky")) - 6);
        SccGui.clippedText(
            font,
            peak,
            x + w - Math.min(font.getStringWidth(peak), peakWidth),
            top() + COL_LABELS_Y,
            peakWidth,
            SccGui.MUTED);
        long time = System.currentTimeMillis();
        List<SkyObject> sorted = sortedByAltitude(turn);
        for (int i = 0; i < sorted.size(); i++) {
            SkyObject object = sorted.get(i);
            int y = top() + ROWS_Y + i * ROW_H;
            if (i % 2 == 1) {
                SccGui.rect(x - 2, y - 1, x + w + 1, y + ROW_H - 1, SccGui.ROW_ALT);
            }
            SkyMapClient.drawObject(font, object, x + 5, y + 4, true, time);
            int altitude = (int) Math.round(Math.max(0.0D, object.altitude(turn)));
            boolean rising = rising(object, turn);
            String altitudeText = altitude + "\u00B0 " + (rising ? "\u25B2" : "\u25BC");
            String peakText = SkyMapClient.duration(Math.round(object.daysUntilPeak(turn) * 24000.0D));
            int peakX = x + w - font.getStringWidth(peakText);
            int altitudeX = peakX - 8 - font.getStringWidth(altitudeText);
            SccGui.clippedText(
                font,
                SkyText.tr(object.nameKey(), object.id()),
                x + 12,
                y,
                Math.max(0, altitudeX - x - 14),
                0xFF000000 | object.color);
            font.drawString(altitudeText, altitudeX, y, rising ? SccGui.GOOD : SccGui.MUTED, false);
            font.drawString(peakText, peakX, y, SccGui.TEXT, false);
        }
    }

    private static List<SkyObject> sortedByAltitude(final double turn) {
        List<SkyObject> list = new ArrayList<SkyObject>(Arrays.asList(SkyObject.values()));
        Collections.sort(list, new Comparator<SkyObject>() {

            @Override
            public int compare(SkyObject a, SkyObject b) {
                return Double.compare(b.altitude(turn), a.altitude(turn));
            }
        });
        return list;
    }

    private static boolean rising(SkyObject object, double turn) {
        double period = 360.0D / (360.0D + object.drift);
        return object.daysUntilPeak(turn) < period / 2.0D;
    }

    private void drawConjunction(FontRenderer font, long dayTime) {
        int x = colX();
        int w = colW();
        int y = top() + CONJ_Y;
        font.drawString(SkyText.tr("scc.gui.chart.conjunction", "Next conjunction"), x, y, SccGui.MUTED, false);
        if (!Conjunctions.enabled()) {
            SccGui.clippedText(
                font,
                SkyText.tr("scc.gui.chart.conjunction.off", "Switched off"),
                x,
                y + 11,
                w,
                SccGui.MUTED);
            return;
        }
        List<Conjunctions.Event> active = Conjunctions.active(dayTime);
        Conjunctions.Event event = active.isEmpty() ? Conjunctions.next(dayTime) : active.get(0);
        if (event == null) {
            return;
        }
        String label = SkyText.tr(
            event.a()
                .nameKey(),
            event.a()
                .id())
            + " & "
            + SkyText.tr(
                event.b()
                    .nameKey(),
                event.b()
                    .id());
        SccGui.clippedText(font, label, x, y + 11, w, 0xFFFFB347);
        String remaining = active.isEmpty()
            ? SkyText
                .trf("scc.gui.chart.conjunction.in", "Starts in %s", SkyMapClient.duration(event.start() - dayTime))
            : SkyText
                .trf("scc.gui.chart.conjunction.left", "Now! %s left", SkyMapClient.duration(event.end() - dayTime));
        SccGui.clippedText(font, remaining, x, y + 22, w, active.isEmpty() ? SccGui.TEXT : SccGui.GOOD);
        font.drawSplitString(
            EnumChatFormatting.GRAY + SkyText.tr("scc.gui.chart.conjunction.tip", "Both give double for 10 minutes."),
            x,
            y + 33,
            w,
            SccGui.MUTED);
    }

    private void drawMoon(FontRenderer font, long dayTime, int moonPhase) {
        int x = left() + 8;
        int y = top() + MOON_Y;
        SkyMapClient.drawMoon(x + 1, y, moonPhase);
        int width = 78;
        SccGui.clippedText(
            font,
            SkyText.tr("scc.gui.harvester.moon." + moonPhase, "Moon " + moonPhase),
            x + 14,
            y + 1,
            width,
            SccGui.TEXT);
        long timeOfDay = (dayTime % 24000L + 24000L) % 24000L;
        long fullIn = (8 - moonPhase) % 8 * 24000L - timeOfDay;
        long newIn = (12 - moonPhase) % 8 * 24000L - timeOfDay;
        String fullText = moonPhase == 0 ? SkyText.tr("scc.gui.chart.moon.full_now", "Full moon now")
            : SkyText.trf("scc.gui.chart.moon.full_in", "Full moon: %s", SkyMapClient.duration(fullIn));
        String newText = moonPhase == 4 ? SkyText.tr("scc.gui.chart.moon.new_now", "New moon now")
            : SkyText.trf("scc.gui.chart.moon.new_in", "New moon: %s", SkyMapClient.duration(newIn));
        int textWidth = colX() - x - 4;
        SccGui.clippedText(font, fullText, x, y + 13, textWidth, moonPhase == 0 ? SccGui.GOOD : SccGui.MUTED);
        SccGui.clippedText(font, newText, x, y + 24, textWidth, moonPhase == 4 ? SccGui.GOOD : SccGui.MUTED);
    }

    private void drawForecast(FontRenderer font, long dayTime, int mouseX, int mouseY) {
        hoverBar = -1;
        int x = chartX();
        int y = chartY();
        int barWidth = 5;
        int chartWidth = barWidth * BARS;
        font.drawString(
            SkyText.tr("scc.gui.chart.forecast", "Photon forecast"),
            x,
            top() + FORECAST_Y,
            SccGui.MUTED,
            false);
        String tierName = SkyText.tr("scc.tier." + lensTier.id(), lensTier.id());
        int nameX = left() + W - 8 - 14 - 90;
        SccGui.clippedText(
            font,
            tierName,
            nameX + (90 - Math.min(88, font.getStringWidth(tierName))) / 2,
            top() + FORECAST_Y,
            88,
            0xFF000000 | lensTier.color());
        SccGui.inset(x - 1, y - 1, chartWidth + 2, CHART_H + 2);
        if (!Photons.allowed()) {
            font.drawSplitString(
                EnumChatFormatting.GRAY + SkyText.tr("scc.gui.harvester.state.photonoff", "Photon mode is off"),
                x + 4,
                y + 14,
                chartWidth - 8,
                SccGui.MUTED);
            return;
        }
        double[] forecast = forecast(lensTier, dayTime);
        double max = LensStats.photonPerTick(lensTier) * 1.5D * SkyConfig.photonOutput() / 100.0D;
        for (double value : forecast) {
            max = Math.max(max, value);
        }
        long stepTicks = 500L;
        for (int i = 0; i < BARS; i++) {
            long at = dayTime + i * stepTicks;
            int bx = x + i * barWidth;
            long timeOfDay = (at % 24000L + 24000L) % 24000L;
            boolean day = timeOfDay < 12300L || timeOfDay > 23850L;
            SccGui.rect(bx, y, bx + barWidth, y + CHART_H, day ? 0x183C4A18 : 0x10000000);
            boolean conjunction = false;
            for (SkyObject object : SkyObject.values()) {
                if (LensStats.reaches(lensTier, object) && Conjunctions.factor(object, at) > 1.0D) {
                    conjunction = true;
                }
            }
            int height = (int) Math.round(forecast[i] / max * (CHART_H - 2));
            int color = conjunction ? 0xFFE6A850 : 0xFFC65C66;
            if (mouseX >= bx && mouseX < bx + barWidth && mouseY >= y && mouseY < y + CHART_H) {
                hoverBar = i;
                hoverValue = forecast[i];
                color = 0xFFFFB04A;
            }
            SccGui.rect(bx, y + CHART_H - height, bx + barWidth - 1, y + CHART_H, color);
        }
        font.drawString(SkyText.tr("scc.gui.chart.now", "now"), x, y + CHART_H + 3, SccGui.MUTED, false);
        String mid = "+" + SkyMapClient.duration(12000L);
        font.drawString(mid, x + chartWidth / 2 - font.getStringWidth(mid) / 2, y + CHART_H + 3, SccGui.MUTED, false);
        String end = "+" + SkyMapClient.duration(24000L);
        font.drawString(end, x + chartWidth - font.getStringWidth(end), y + CHART_H + 3, SccGui.MUTED, false);
        int best = 0;
        for (int i = 1; i < BARS; i++) {
            if (forecast[i] > forecast[best]) {
                best = i;
            }
        }
        String summary = SkyText.trf(
            "scc.gui.chart.forecast.summary",
            "Now %s FE/t, best %s FE/t in %s",
            SccGui.num(Math.round(forecast[0])),
            SccGui.num(Math.round(forecast[best])),
            SkyMapClient.duration(best * stepTicks));
        SccGui.clippedText(font, summary, x, y + CHART_H + 14, chartWidth, SccGui.TEXT);
    }

    public static double[] forecast(SccTier tier, long dayTime) {
        double[] values = new double[BARS];
        for (int i = 0; i < BARS; i++) {
            values[i] = Photons.rate(LensStats.photonPerTick(tier), LensStats.objects(tier), dayTime + i * 500L);
        }
        return values;
    }

    private List<String> hoverTip(FontRenderer font, int mouseX, int mouseY, long dayTime, double turn) {
        if (hoverBar >= 0) {
            List<String> lines = new ArrayList<String>();
            lines.add(
                EnumChatFormatting.WHITE + SkyText.trf(
                    "scc.gui.chart.bar",
                    "%s: %s FE/t",
                    "+" + SkyMapClient.duration(hoverBar * 500L),
                    SccGui.num(Math.round(hoverValue))));
            long at = dayTime + hoverBar * 500L;
            for (SkyObject object : SkyObject.values()) {
                if (LensStats.reaches(lensTier, object) && Conjunctions.factor(object, at) > 1.0D) {
                    lines.add(
                        EnumChatFormatting.GOLD + SkyText.tr("scc.gui.harvester.bonus.conjunction", "Conjunction: x2"));
                    break;
                }
            }
            lines.add(EnumChatFormatting.GRAY + SkyText.tr("scc.gui.chart.forecast.tip", ""));
            return lines;
        }
        SkyObject hovered = null;
        List<SkyObject> sorted = sortedByAltitude(turn);
        for (int i = 0; i < sorted.size(); i++) {
            int y = top() + ROWS_Y + i * ROW_H;
            if (mouseX >= colX() - 2 && mouseX < colX() + colW() && mouseY >= y - 1 && mouseY < y + ROW_H - 1) {
                hovered = sorted.get(i);
            }
        }
        for (SkyObject object : SkyObject.values()) {
            int[] point = SkyMapClient.project(object.direction(turn), mapCx(), mapCy(), MAP_R);
            if (Math.abs(mouseX - point[0]) <= 3 && Math.abs(mouseY - point[1]) <= 3) {
                hovered = object;
            }
        }
        if (hovered != null) {
            List<String> lines = new ArrayList<String>();
            lines.add(EnumChatFormatting.WHITE + SkyText.tr(hovered.nameKey(), hovered.id()));
            int altitude = (int) Math.round(Math.max(0.0D, hovered.altitude(turn)));
            int height = (int) Math.round(hovered.heightFactor(turn) * 100.0D);
            lines.add(
                EnumChatFormatting.GRAY
                    + SkyText.trf("scc.gui.harvester.altitude", "%s\u00B0 above - yield %s%%", altitude, height));
            lines.add(
                EnumChatFormatting.GRAY + SkyText.trf(
                    "scc.gui.chart.peak.tip",
                    "Highest in %s",
                    SkyMapClient.duration(Math.round(hovered.daysUntilPeak(turn) * 24000.0D))));
            if (hovered.bonus(dayTime) > 1.0D) {
                lines.add(EnumChatFormatting.GOLD + SkyText.tr("scc.gui.harvester.bonus." + hovered.id(), "Bonus"));
            } else {
                lines.add(EnumChatFormatting.DARK_GRAY + SkyText.tr("scc.gui.harvester.hint." + hovered.id(), ""));
            }
            if (Conjunctions.factor(hovered, dayTime) > 1.0D) {
                lines.add(
                    EnumChatFormatting.GOLD + SkyText.tr("scc.gui.harvester.bonus.conjunction", "Conjunction: x2"));
            }
            return lines;
        }
        int dx = mouseX - mapCx();
        int dy = mouseY - mapCy();
        if (dx * dx + dy * dy <= MAP_R * MAP_R) {
            List<String> lines = new ArrayList<String>();
            lines.add(SkyText.tr("scc.gui.harvester.map", "Sky map"));
            lines.add(EnumChatFormatting.GRAY + SkyText.tr("scc.gui.chart.map.tip", "The whole sky seen from below"));
            return lines;
        }
        return null;
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (button == 0 && SccButton.clicked(buttons, mouseX, mouseY)) {
            return;
        }
        super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == 1
            || (mc != null && mc.gameSettings != null && keyCode == mc.gameSettings.keyBindInventory.getKeyCode())) {
            mc.displayGuiScreen(null);
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    public static ItemStack lensStack(SccTier tier) {
        return new ItemStack(Sky.lens(tier), 1);
    }
}
