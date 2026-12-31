/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Sky Sensor window adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/cosmos/SkySensorScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos.client;

import java.util.Collections;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.util.EnumChatFormatting;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.cosmos.ContainerSkySensor;
import io.github.miguelsilvaporto.sccport.cosmos.CosmosText;
import io.github.miguelsilvaporto.sccport.cosmos.MeteorShowers;
import io.github.miguelsilvaporto.sccport.cosmos.SkySensorLayout;
import io.github.miguelsilvaporto.sccport.cosmos.SkySensorMode;
import io.github.miguelsilvaporto.sccport.sky.Conjunctions;
import io.github.miguelsilvaporto.sccport.sky.SkyObject;
import io.github.miguelsilvaporto.sccport.sky.SkyText;
import io.github.miguelsilvaporto.sccport.sky.SkyWorld;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccContainerScreen;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.StarFx;
import io.github.miguelsilvaporto.sccport.window.TextFit;
import io.github.miguelsilvaporto.sccport.window.client.ClientFont;

@SideOnly(Side.CLIENT)
public class GuiSkySensor extends SccContainerScreen<ContainerSkySensor> {

    private static final int TEXT_Y = 148;
    private static final int W = 236;
    private static final int H = 206;

    private final ContainerSkySensor sensor;
    private SccButton modePrev;
    private SccButton modeNext;
    private SccButton starPrev;
    private SccButton starNext;
    private SccButton down;
    private SccButton up;
    private SccButton invert;
    private int lastMode = -1;

    public GuiSkySensor(ContainerSkySensor container) {
        super(container);
        this.sensor = container;
        this.xSize = W;
        this.ySize = H;
        this.titleLabelX = 8;
        this.titleLabelY = 4;
    }

    @Override
    protected String windowTitle() {
        return CosmosText.tr("block.scc.sky_sensor", "Sky Sensor");
    }

    private void send(int action) {
        if (sensor != null) {
            sensor.sendAction(action);
        }
    }

    private SccButton make(String label, final int action) {
        SccButton button = new SccButton(label, new Runnable() {

            @Override
            public void run() {
                send(action);
            }
        });
        return button;
    }

    @Override
    public void initGui() {
        super.initGui();
        clearButtons();
        modePrev = addButton(make("<", ContainerSkySensor.MODE_PREV));
        modeNext = addButton(make(">", ContainerSkySensor.MODE_NEXT));
        starPrev = addButton(make("<", ContainerSkySensor.STAR_PREV));
        starNext = addButton(make(">", ContainerSkySensor.STAR_NEXT));
        down = addButton(make("-5", ContainerSkySensor.THRESHOLD_DOWN));
        up = addButton(make("+5", ContainerSkySensor.THRESHOLD_UP));
        invert = addButton(make("", ContainerSkySensor.INVERT));
        modePrev.tipLines(
            Collections.singletonList(EnumChatFormatting.GRAY + CosmosText.tr("scc.sky_sensor.mode.tip", "")));
        modeNext.tipLines(
            Collections.singletonList(EnumChatFormatting.GRAY + CosmosText.tr("scc.sky_sensor.mode.tip", "")));
        starPrev.tipLines(
            Collections.singletonList(EnumChatFormatting.GRAY + CosmosText.tr("scc.sky_sensor.star.tip", "")));
        starNext.tipLines(
            Collections.singletonList(EnumChatFormatting.GRAY + CosmosText.tr("scc.sky_sensor.star.tip", "")));
        down.tipLines(
            Collections.singletonList(EnumChatFormatting.GRAY + CosmosText.tr("scc.sky_sensor.above.tip", "")));
        up.tipLines(Collections.singletonList(EnumChatFormatting.GRAY + CosmosText.tr("scc.sky_sensor.above.tip", "")));
        invert.tipLines(
            Collections.singletonList(EnumChatFormatting.GRAY + CosmosText.tr("scc.sky_sensor.invert.tip", "")));
        lastMode = -1;
        layout();
    }

    private int[] rows() {
        SkySensorMode mode = sensor.mode();
        int[] rows = new int[] { -1, -1, -1, -1, 0 };
        int y = 23;
        rows[0] = y;
        y += 18;
        if (mode.usesStar) {
            rows[1] = y;
            y += 18;
        }
        if (mode == SkySensorMode.STAR_ABOVE) {
            rows[2] = y;
            y += 18;
        }
        if (mode != SkySensorMode.HARVEST) {
            rows[3] = y;
            y += 18;
        }
        rows[4] = y - 1;
        return rows;
    }

    private void layout() {
        if (sensor == null || modePrev == null) {
            return;
        }
        int[] rows = rows();
        modePrev.bounds(guiLeft + 54, guiTop + rows[0] - 3, 14, 14);
        modeNext.bounds(guiLeft + xSize - 22, guiTop + rows[0] - 3, 14, 14);
        starPrev.bounds(guiLeft + 54, guiTop + Math.max(0, rows[1]) - 3, 14, 14);
        starNext.bounds(guiLeft + xSize - 22, guiTop + Math.max(0, rows[1]) - 3, 14, 14);
        down.bounds(guiLeft + 54, guiTop + Math.max(0, rows[2]) - 3, 22, 14);
        up.bounds(guiLeft + xSize - 30, guiTop + Math.max(0, rows[2]) - 3, 22, 14);
        invert.bounds(guiLeft + 54, guiTop + Math.max(0, rows[3]) - 3, xSize - 62, 14);
        SkySensorMode mode = sensor.mode();
        starPrev.hidden(mode.usesStar == false);
        starNext.hidden(mode.usesStar == false);
        down.hidden(mode != SkySensorMode.STAR_ABOVE);
        up.hidden(mode != SkySensorMode.STAR_ABOVE);
        invert.hidden(mode == SkySensorMode.HARVEST);
        invert.selected(sensor.inverted());
    }

    @Override
    protected void drawWindowBackground(float partialTicks, int mouseX, int mouseY) {
        layout();
        SccGui.panel(guiLeft, guiTop, xSize, ySize, SccGui.BG);
        SccGui.header(guiLeft + 1, guiTop + 1, xSize - 2, 14);
        drawStage();
        drawTexts();
    }

    private void drawStage() {
        int[] rows = rows();
        int stageX = guiLeft + 6;
        int stageY = guiTop + rows[4];
        int stageW = xSize - 12;
        int stageH = 143 - rows[4];
        boolean on = sensor.signal() > 0;
        StarFx.stage(stageX, stageY, stageW, stageH, frameRgb(), sensor.x() * 73856093L ^ sensor.z());
        float time = StarFx.time();
        int cx = stageX + 20;
        int cy = stageY + stageH / 2;
        StarFx.glow(cx, cy, 20, 16765514, on ? 0.85F + 0.15F * (float) Math.sin(time * 0.2F) : 0.2F);
        drawSensorIcon(cx - 12, cy - 12, on);
        int barLeft = stageX + 44;
        int barRight = stageX + stageW - 6;
        int baseY = stageY + stageH - 8;
        StarFx.vGradient(barLeft, baseY + 1, barRight, stageY + stageH - 1, 1345470552, 271728728);
        SkySensorMode mode = sensor.mode();
        SkyObject star = sensor.star();
        int mid = (barLeft + barRight) / 2;
        int radius = (barRight - barLeft) / 2 - 8;
        int topY = stageY + 7;
        switch (mode) {
            case STAR_ABOVE:
            case STAR_PEAK:
            case HARVEST: {
                int rgb = star.color & 0xFFFFFF;
                for (int step = 0; step <= 60; step += 2) {
                    double angle = Math.PI * step / 60.0D;
                    StarFx.px(
                        mid - (int) Math.round(Math.cos(angle) * radius),
                        baseY - (int) Math.round(Math.sin(angle) * (baseY - topY)),
                        StarFx.argb(rgb, 0.35F));
                }
                if (mode == SkySensorMode.STAR_ABOVE) {
                    int lineY = baseY - (int) Math.round(Math.min(90, sensor.threshold()) / 90.0D * (baseY - topY));
                    for (int x = barLeft; x < barRight; x += 4) {
                        SccGui.rect(x, lineY, x + 2, lineY + 1, StarFx.argb(15909198, 0.7F));
                    }
                    String text = sensor.threshold() + "\u00b0";
                    fontRendererObj.drawString(
                        text,
                        barRight - fontRendererObj.getStringWidth(text) - 1,
                        Math.max(stageY + 2, lineY - 9),
                        StarFx.onStage(SccGui.WARN));
                }
                double altitude = Math.max(0.0D, Math.min(90.0D, sensor.altitude()));
                double angle = Math.asin(Math.min(1.0D, altitude / 90.0D));
                int sx = mid - (int) Math.round(Math.cos(angle) * radius);
                int sy = baseY - (int) Math.round(Math.sin(angle) * (baseY - topY));
                StarFx.glow(sx, sy, 10, rgb, on ? 1.0F : 0.45F);
                StarFx.star(sx, sy, on ? 3 : 2, 0xFF000000 | rgb);
                break;
            }
            case CONJUNCTION: {
                float pulse = on ? 0.5F + 0.5F * (float) Math.sin(time * 0.05F) : 0.0F;
                int sep = Math.round(30.0F * (1.0F - pulse)) + 3;
                int y = (topY + baseY) / 2;
                StarFx.glow(mid, y, 10 + Math.round(8.0F * pulse), 16770984, 0.3F + 0.7F * pulse);
                StarFx.glow(mid - sep, y - 2, 6, SkyObject.YELLOW_STAR.color, 0.8F);
                StarFx.glow(mid + sep, y + 2, 7, SkyObject.BLUE_GIANT.color, 0.8F);
                StarFx.disc(mid - sep, y - 2, 2, 0xFF000000 | SkyObject.YELLOW_STAR.color);
                StarFx.disc(mid + sep, y + 2, 3, 0xFF000000 | SkyObject.BLUE_GIANT.color);
                StarFx.star(mid - sep, y - 2, 4, -1);
                StarFx.star(mid + sep, y + 2, 4, -1);
                break;
            }
            case METEOR:
            case SHOWER: {
                int count = mode == SkySensorMode.SHOWER ? 5 : 2;
                for (int i = 0; i < count; i++) {
                    int period = 30 + i * 7;
                    float t = time + i * 11.0F;
                    long seed = (long) (t / period);
                    float phase = on ? t % period / period : 0.3F;
                    java.util.Random random = new java.util.Random(seed * 97L + i * 13L);
                    int sx = barLeft + 40 + random.nextInt(Math.max(1, barRight - barLeft - 40));
                    int sy = topY + random.nextInt(6);
                    int tx = sx - Math.round(phase * 44.0F);
                    int ty = sy + Math.round(phase * 24.0F);
                    for (int tail = 0; tail < 16; tail++) {
                        int px = tx + tail * 2;
                        int py = ty - tail;
                        if (px < barRight && py > stageY + 1 && py < baseY) {
                            StarFx.px(px, py, StarFx.argb(13627391, (on ? 0.95F : 0.3F) * (1.0F - tail / 16.0F)));
                        }
                    }
                }
                break;
            }
            default: {
                boolean day = mode == SkySensorMode.DAY;
                int y = topY + 12 + (on ? 0 : 8);
                int rgb = day ? 16765514 : 14542581;
                StarFx.glow(mid, y, 12, rgb, on ? 0.9F : 0.3F);
                StarFx.disc(mid, y, 5, StarFx.argb(rgb, on ? 1.0F : 0.5F));
                if (mode == SkySensorMode.NEW_MOON) {
                    StarFx.disc(mid, y, 4, -16315886);
                    StarFx.ring(mid, y, 5, StarFx.argb(rgb, 0.8F));
                } else if (!day) {
                    StarFx.disc(mid + 3, y - 1, 4, -16117990);
                }
                break;
            }
        }
    }

    private void drawSensorIcon(int x, int y, boolean on) {
        int rgb = on ? 0xF2C14E : 0x5C6878;
        SccGui.rect(x, y, x + 24, y + 24, 0xFF0A0E14);
        SccGui.rect(x + 2, y + 2, x + 22, y + 8, rgb);
        SccGui.rect(x + 4, y + 8, x + 20, y + 16, 0xFF232B3B);
        SccGui.rect(x + 8, y + 16, x + 16, y + 22, rgb);
    }

    private void drawTexts() {
        int[] rows = rows();
        SkySensorMode mode = sensor.mode();
        SkyObject star = sensor.star();
        int left = guiLeft + 8;
        int right = xSize - 16;
        label(CosmosText.tr("scc.sky_sensor.row.mode", "Watch"), left, guiTop + rows[0]);
        centred(CosmosText.tr("scc.sky_sensor.mode." + mode.id(), mode.id()), guiTop + rows[0], SccGui.TEXT);
        if (rows[1] >= 0) {
            label(CosmosText.tr("scc.sky_sensor.row.star", "Star"), left, guiTop + rows[1]);
            centred(SkyText.tr(star.nameKey(), star.id()), guiTop + rows[1], 0xFF000000 | star.color);
        }
        if (rows[2] >= 0) {
            label(CosmosText.tr("scc.sky_sensor.row.above", "Above"), left, guiTop + rows[2]);
            centred(sensor.threshold() + "\u00b0", guiTop + rows[2], SccGui.TEXT);
        }
        int textY = guiTop + TEXT_Y;
        String desc = CosmosText.trf(
            "scc.sky_sensor.mode." + mode.id() + ".desc",
            mode.id(),
            Integer.valueOf(sensor.threshold()),
            SkyText.tr(star.nameKey(), star.id()));
        SkySensorLayout.Description description = SkySensorLayout
            .description(ClientFont.width(fontRendererObj), desc);
        for (int i = 0; i < description.lines.size(); i++) {
            drawScaled(
                fontRendererObj,
                description.lines.get(i),
                left,
                textY + i * 10,
                description.scale,
                0xFF8D97AB);
        }
        String now = nowLine(mode, star);
        if (now != null && !now.isEmpty()) {
            SccGui.fittedText(fontRendererObj, now, left, textY + 22, right, SccGui.ACCENT);
        }
        boolean on = sensor.signal() > 0;
        int dot = left;
        int dotY = textY + 34;
        SccGui.rect(dot, dotY, dot + 5, dotY + 5, on ? SccGui.GOOD : SccGui.MUTED);
        SccGui.fittedText(
            fontRendererObj,
            CosmosText.trf(
                "scc.sky_sensor.output",
                "Redstone %s - comparator %s",
                Integer.valueOf(sensor.signal()),
                Integer.valueOf(sensor.analog())),
            dot + 10,
            dotY,
            right - 10,
            on ? SccGui.GOOD : SccGui.MUTED);
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null && mc.theWorld != null && !SkyWorld.isSkyWorld(mc.theWorld)) {
            SccGui.fittedText(
                fontRendererObj,
                CosmosText.tr("scc.sky_sensor.nosky", "No sky objects in this dimension - the sensor stays off."),
                left,
                textY + 46,
                right,
                SccGui.BAD);
        }
    }

    private void label(String text, int x, int y) {
        SccGui.fittedText(fontRendererObj, text, x, y, SkySensorLayout.ROW_LABEL_W, SccGui.MUTED);
    }

    private void centred(String text, int y, int color) {
        int left = guiLeft + SkySensorLayout.CENTRED_LEFT;
        int width = SkySensorLayout.CENTRED_W;
        SccGui.fittedCentered(fontRendererObj, text, left, y, width, color);
    }

    private static void drawScaled(net.minecraft.client.gui.FontRenderer font, String text, int x, int y, float scale,
        int color) {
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

    private String nowLine(SkySensorMode mode, SkyObject star) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.theWorld == null) {
            return "";
        }
        long dayTime = mc.theWorld.getWorldTime();
        switch (mode) {
            case STAR_ABOVE:
            case STAR_PEAK:
                return CosmosText.trf(
                    "scc.sky_sensor.now.altitude",
                    "%s at %s\u00b0 (peak %s\u00b0)",
                    SkyText.tr(star.nameKey(), star.id()),
                    String.format(Locale.ROOT, "%.1f", sensor.altitude()),
                    Integer.valueOf((int) Math.round(45.0D + star.polarDistance)));
            case HARVEST:
                return CosmosText.trf(
                    "scc.sky_sensor.now.factor",
                    "Harvest factor now: %s",
                    String.format(Locale.ROOT, "%.2f", SkySensorRulesForClient.harvestFactor(dayTime, star)));
            case CONJUNCTION: {
                List<Conjunctions.Event> active = Conjunctions.active(dayTime);
                if (!active.isEmpty()) {
                    return CosmosText.tr("scc.sky_sensor.now.conjunction", "Conjunction running");
                }
                Conjunctions.Event next = Conjunctions.next(dayTime);
                return next == null ? ""
                    : CosmosText
                        .trf("scc.sky_sensor.now.next", "Next in %s", Conjunctions.clock(next.start() - dayTime));
            }
            case SHOWER: {
                long day = MeteorShowers.nextShowerDay(dayTime);
                if (MeteorShowers.active(dayTime)) {
                    return CosmosText.tr("scc.sky_sensor.now.shower", "Meteor shower now!");
                }
                return day < 0L ? ""
                    : CosmosText.trf(
                        "scc.sky_sensor.now.next",
                        "Next in %s",
                        Conjunctions.clock(day * 24000L + 13000L - dayTime));
            }
            default:
                return "";
        }
    }

    @Override
    protected void drawOverlay(int mouseX, int mouseY) {
        if (drawButtonTooltip(mouseX, mouseY)) {
            return;
        }
    }

    /** Calls the shared pure harvest formula; separate helper keeps the client class free of world access. */
    private static final class SkySensorRulesForClient {

        static double harvestFactor(long dayTime, SkyObject star) {
            return star.heightFactor(SkyObject.turn(dayTime, 0.0F)) * star.bonus(dayTime)
                * Conjunctions.factor(star, dayTime);
        }
    }
}
