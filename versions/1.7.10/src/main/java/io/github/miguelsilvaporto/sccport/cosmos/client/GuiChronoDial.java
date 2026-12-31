/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Chrono Dial window adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/ChronoDialScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos.client;

import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.cosmos.ContainerChronoDial;
import io.github.miguelsilvaporto.sccport.cosmos.CosmosText;
import io.github.miguelsilvaporto.sccport.cosmos.TileEntityChronoDial;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccContainerScreen;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.StarFx;

/** Kept as its own file with the package's other screens. */
@SideOnly(Side.CLIENT)
public class GuiChronoDial extends SccContainerScreen<ContainerChronoDial> {

    private static final String[] TIME_ICONS = { "cycle", "photon", "moon", "clock" };
    private static final String[] TIME_KEYS = { "off", "day", "night", "fixed" };
    private static final String[] WEATHER_ICONS = { "cycle", "photon", "rain", "bolt" };
    private static final String[] WEATHER_KEYS = { "off", "clear", "rain", "thunder" };

    private final ContainerChronoDial dialContainer;
    private final SccButton[] timeButtons = new SccButton[4];
    private final SccButton[] weatherButtons = new SccButton[4];
    private SccButton hourMinus;
    private SccButton hourPlus;

    public GuiChronoDial(ContainerChronoDial container) {
        super(container);
        this.dialContainer = container;
        this.xSize = 176;
        this.ySize = 180;
        this.titleLabelX = 8;
        this.titleLabelY = 4;
    }

    @Override
    protected String windowTitle() {
        return CosmosText.tr("block.scc.chrono_dial", "Chrono Dial");
    }

    @Override
    protected boolean starFrame() {
        return true;
    }

    @Override
    protected int frameRgb() {
        TileEntityChronoDial tile = dial();
        if (tile != null && tile.skipping()) {
            return 0xFF6FD4FF;
        }
        if (tile != null && (tile.status() == TileEntityChronoDial.ST_NO_CHRONON
            || tile.status() == TileEntityChronoDial.ST_NO_NETWORK
            || tile.status() == TileEntityChronoDial.ST_NO_SKY)) {
            return 0xFFF2C14E;
        }
        return 0xFF5FC9F8;
    }

    private TileEntityChronoDial dial() {
        if (dialContainer == null) {
            return null;
        }
        Minecraft mc = Minecraft.getMinecraft();
        World world = mc == null ? null : mc.theWorld;
        if (world == null || !world.blockExists(dialContainer.x(), dialContainer.y(), dialContainer.z())) {
            return null;
        }
        Object tile = world.getTileEntity(dialContainer.x(), dialContainer.y(), dialContainer.z());
        return tile instanceof TileEntityChronoDial ? (TileEntityChronoDial) tile : null;
    }

    private void send(int action) {
        if (dialContainer != null) {
            dialContainer.sendAction(action);
        }
    }

    @Override
    public void initGui() {
        super.initGui();
        clearButtons();
        for (int i = 0; i < 4; i++) {
            final int index = i;
            timeButtons[i] = addButton(new SccButton("", new Runnable() {

                @Override
                public void run() {
                    send(ContainerChronoDial.ACTION_TIME + index);
                }
            }).icon(TIME_ICONS[i])
                .bounds(guiLeft + 64 + i * 26, guiTop + 80, 24, 18)
                .describe(
                    CosmosText.tr("scc.gui.chrono.time." + TIME_KEYS[i], TIME_KEYS[i]),
                    null,
                    CosmosText.tr("scc.gui.chrono.time." + TIME_KEYS[i] + ".tip", "")));
            weatherButtons[i] = addButton(new SccButton("", new Runnable() {

                @Override
                public void run() {
                    send(ContainerChronoDial.ACTION_WEATHER + index);
                }
            }).icon(WEATHER_ICONS[i])
                .bounds(guiLeft + 64 + i * 26, guiTop + 120, 24, 18)
                .describe(
                    CosmosText.tr("scc.gui.chrono.weather." + WEATHER_KEYS[i], WEATHER_KEYS[i]),
                    null,
                    CosmosText.tr("scc.gui.chrono.weather." + WEATHER_KEYS[i] + ".tip", "")));
        }
        String hourTip = CosmosText.tr("scc.gui.chrono.hour.tip", "");
        hourMinus = addButton(new SccButton("-", new Runnable() {

            @Override
            public void run() {
                stepHour(-1);
            }
        }).bounds(guiLeft + xSize - 8 - 30, guiTop + 100, 14, 14)
            .describe(CosmosText.tr("scc.gui.chrono.hour.less", "Earlier"), null, hourTip));
        hourPlus = addButton(new SccButton("+", new Runnable() {

            @Override
            public void run() {
                stepHour(1);
            }
        }).bounds(guiLeft + xSize - 8 - 14, guiTop + 100, 14, 14)
            .describe(CosmosText.tr("scc.gui.chrono.hour.more", "Later"), null, hourTip));
        refreshButtons();
    }

    private void stepHour(int direction) {
        TileEntityChronoDial tile = dial();
        int current = tile == null ? 12 : tile.hour();
        int step = isShiftKeyDown() ? 6 : 1;
        int hour = Math.floorMod(current + direction * step, 24);
        send(ContainerChronoDial.ACTION_HOUR + hour);
    }

    private void refreshButtons() {
        TileEntityChronoDial tile = dial();
        int time = tile == null ? 0 : tile.timeMode();
        int weather = tile == null ? 0 : tile.weatherMode();
        for (int i = 0; i < 4; i++) {
            if (timeButtons[i] != null) {
                timeButtons[i].selected(time == i);
            }
            if (weatherButtons[i] != null) {
                weatherButtons[i].selected(weather == i);
            }
        }
    }

    @Override
    protected void drawWindowBackground(float partialTicks, int mouseX, int mouseY) {
        refreshButtons();
        TileEntityChronoDial tile = dial();
        SccGui.panel(guiLeft, guiTop, xSize, ySize, SccGui.BG);
        SccGui.header(guiLeft + 1, guiTop + 1, xSize - 2, 14);
        drawStage(tile, partialTicks);
        int textX = guiLeft + 8;
        SccGui.fittedText(
            fontRendererObj,
            CosmosText.tr("scc.gui.chrono.time", "Time"),
            textX,
            guiTop + 85,
            54,
            SccGui.TEXT);
        SccGui.fittedText(
            fontRendererObj,
            CosmosText.tr("scc.gui.chrono.weather", "Weather"),
            textX,
            guiTop + 125,
            54,
            SccGui.TEXT);
        int hour = tile == null ? 12 : tile.hour();
        boolean fixed = tile != null && tile.timeMode() == TileEntityChronoDial.TIME_FIXED;
        SccGui.fittedText(
            fontRendererObj,
            CosmosText.trf("scc.gui.chrono.hour", "Fixed time: %s", String.format(Locale.ROOT, "%02d:00", hour)),
            textX,
            guiTop + 103,
            xSize - 16 - 34,
            fixed ? SccGui.TEXT : SccGui.MUTED);
        boolean offMode = tile == null || (tile.timeMode() == TileEntityChronoDial.TIME_OFF
            && tile.weatherMode() == TileEntityChronoDial.WEATHER_OFF);
        int status = tile == null ? 0 : tile.status();
        String key = offMode ? "off" : statusKey(status);
        boolean warn = !offMode
            && (status == TileEntityChronoDial.ST_NO_CHRONON || status == TileEntityChronoDial.ST_NO_NETWORK
                || status == TileEntityChronoDial.ST_NO_SKY
                || status == TileEntityChronoDial.ST_OTHER);
        SccGui.fittedText(
            fontRendererObj,
            CosmosText.tr("scc.gui.chrono.status." + key, key),
            textX,
            guiTop + 142,
            xSize - 16,
            warn ? SccGui.WARN : SccGui.TEXT);
        int lineY = 154;
        if (tile != null && !offMode && status == TileEntityChronoDial.ST_OTHER) {
            SccGui.fittedText(
                fontRendererObj,
                CosmosText.trf(
                    "scc.gui.chrono.other.at",
                    "Active dial: %s at %s",
                    tile.otherOwnerText(),
                    tile.otherPosText()),
                textX,
                guiTop + lineY,
                xSize - 16,
                SccGui.WARN);
            lineY += 12;
        }
        if (tile != null) {
            SccGui.fittedText(
                fontRendererObj,
                CosmosText.trf(
                    "scc.gui.chrono.used",
                    "Skips %s - weather %s - Chronon used %s",
                    SccGui.num(tile.skips()),
                    SccGui.num(tile.weatherChanges()),
                    SccGui.num(tile.chrononUsed())),
                textX,
                guiTop + lineY,
                xSize - 16,
                SccGui.MUTED);
        }
    }

    private static String statusKey(int status) {
        switch (status) {
            case TileEntityChronoDial.ST_SKIPPING:
                return "skipping";
            case TileEntityChronoDial.ST_NO_CHRONON:
                return "no_chronon";
            case TileEntityChronoDial.ST_NO_NETWORK:
                return "no_network";
            case TileEntityChronoDial.ST_NO_SKY:
                return "no_sky";
            case TileEntityChronoDial.ST_PAUSED:
                return "paused";
            case TileEntityChronoDial.ST_OTHER:
                return "other";
            case TileEntityChronoDial.ST_HOLDING:
                return "holding";
            default:
                return "idle";
        }
    }

    private void drawStage(TileEntityChronoDial tile, float partialTicks) {
        int stageX = guiLeft + 7;
        int stageY = guiTop + 18;
        int stageW = xSize - 14;
        int stageH = 56;
        StarFx.stage(stageX, stageY, stageW, stageH, frameRgb(), dialContainer.x() * 31L + dialContainer.z());
        float time = StarFx.time();
        boolean skipping = tile != null && tile.skipping();
        Minecraft mc = Minecraft.getMinecraft();
        long dayTime = mc != null && mc.theWorld != null ? mc.theWorld.getWorldTime() : 6000L;
        float now = (float) Math.floorMod(dayTime, 24000L) + (skipping ? 0.0F : partialTicks);
        int cx = stageX + 30;
        int cy = stageY + stageH / 2;
        int radius = 20;
        int light = StarFx.argb(14722618, 0.7F);
        int dark = StarFx.argb(14722618, 0.3F);
        float spin = time * (skipping ? 0.25F : 0.02F);
        for (int i = 0; i < 96; i++) {
            double angle = Math.PI * 2.0D * i / 96.0D;
            double x = Math.cos(angle) * radius;
            double y = Math.sin(angle) * radius * 0.28D;
            StarFx.px(cx + (int) Math.round(x), cy + (int) Math.round(y), y < 0.0D ? dark : light);
            double x2 = Math.cos(angle) * radius * Math.cos(spin);
            double y2 = Math.sin(angle) * radius;
            StarFx.px(
                cx + (int) Math.round(x2),
                cy + (int) Math.round(y2),
                Math.sin(angle) * Math.sin(spin) < 0.0D ? dark : light);
            double a = 0.41D;
            double x3 = Math.cos(angle) * radius * 0.92D;
            double y3 = Math.sin(angle) * radius * 0.3D;
            int rx = (int) Math.round(x3 * Math.cos(a) - y3 * Math.sin(a));
            int ry = (int) Math.round(x3 * Math.sin(a) + y3 * Math.cos(a));
            StarFx.px(cx + rx, cy + ry, StarFx.argb(9427199, y3 < 0.0D ? 0.25F : 0.6F));
        }
        StarFx.glow(cx, cy, 7, 6277624, skipping ? 0.9F : 0.5F);
        StarFx.disc(cx, cy, 2, StarFx.argb(6277624, 0.95F));
        double orbit = (now - 6000.0D) / 24000.0D * Math.PI * 2.0D;
        int sunX = cx + (int) Math.round(Math.sin(orbit) * (radius - 2));
        int sunY = cy - (int) Math.round(Math.cos(orbit) * (radius - 2));
        int moonX = cx - (int) Math.round(Math.sin(orbit) * (radius - 2));
        int moonY = cy + (int) Math.round(Math.cos(orbit) * (radius - 2));
        if (skipping) {
            for (int k = 1; k <= 10; k++) {
                double trail = orbit - k * 0.09D;
                StarFx.disc(
                    cx + (int) Math.round(Math.sin(trail) * (radius - 2)),
                    cy - (int) Math.round(Math.cos(trail) * (radius - 2)),
                    1,
                    StarFx.argb(16765530, 0.5F * (1.0F - k / 11.0F)));
                StarFx.disc(
                    cx - (int) Math.round(Math.sin(trail) * (radius - 2)),
                    cy + (int) Math.round(Math.cos(trail) * (radius - 2)),
                    1,
                    StarFx.argb(13162751, 0.4F * (1.0F - k / 11.0F)));
            }
        }
        StarFx.glow(sunX, sunY, 7, 16762414, 0.9F);
        StarFx.disc(sunX, sunY, 3, StarFx.argb(16769658, 1.0F));
        StarFx.glow(moonX, moonY, 5, 13162751, 0.7F);
        StarFx.disc(moonX, moonY, 2, StarFx.argb(15265535, 1.0F));

        int cloudX = stageX + 74;
        int cloudY = stageY + 15;
        float rain = mc != null && mc.theWorld != null ? mc.theWorld.getRainStrength(partialTicks) : 0.0F;
        float thunder = mc != null && mc.theWorld != null ? mc.theWorld.getWeightedThunderStrength(partialTicks) : 0.0F;
        int cloudColor = StarFx.blend(-2234640, -9800568, rain);
        StarFx.disc(cloudX, cloudY + 2, 5, cloudColor);
        StarFx.disc(cloudX + 7, cloudY - 1, 6, cloudColor);
        StarFx.disc(cloudX + 15, cloudY + 2, 5, cloudColor);
        SccGui.rect(cloudX - 3, cloudY + 3, cloudX + 19, cloudY + 8, cloudColor);
        if (rain > 0.05F) {
            for (int i = 0; i < 7; i++) {
                float phase = (time * 0.12F + i * 0.37F) % 1.0F;
                int x = cloudX - 2 + i * 3;
                int y = cloudY + 9 + (int) (phase * 18.0F);
                SccGui.rect(x, y, x + 1, y + 2, StarFx.argb(6271231, rain * (1.0F - phase)));
            }
        }
        if (thunder > 0.1F && (long) (time / 7.0F) % 5L == 0L) {
            int lx = cloudX + 8;
            SccGui.rect(lx, cloudY + 8, lx + 1, cloudY + 15, StarFx.argb(16775382, 1.0F));
            SccGui.rect(lx - 3, cloudY + 15, lx + 2, cloudY + 16, StarFx.argb(16775382, 1.0F));
            SccGui.rect(lx + 1, cloudY + 16, lx + 2, cloudY + 24, StarFx.argb(16775382, 1.0F));
        }
        int clockX = stageX + 100;
        int clockHour = (int) ((now / 1000.0F + 6.0F) % 24.0F);
        int clockMinute = (int) (now % 1000.0F * 60.0F / 1000.0F);
        String clock = String.format(Locale.ROOT, "%02d:%02d", clockHour, clockMinute);
        GL11.glPushMatrix();
        GL11.glTranslatef(clockX, stageY + 9, 0.0F);
        GL11.glScalef(1.5F, 1.5F, 1.0F);
        fontRendererObj.drawString(clock, 0, 0, 0xFF000000 | frameRgb());
        GL11.glPopMatrix();
        SccGui.fittedText(
            fontRendererObj,
            CosmosText.trf("scc.gui.chrono.day", "Day %s", Long.valueOf(dayTime / 24000L + 1L)),
            clockX,
            stageY + 26,
            stageX + stageW - 4 - clockX,
            SccGui.MUTED);
        long stock = tile == null ? -1L : tile.stock();
        if (stock >= 0L) {
            SccGui.fittedText(
                fontRendererObj,
                CosmosText.trf("scc.gui.chrono.stock", "%s Chronon", SccGui.num(stock)),
                clockX,
                stageY + stageH - 12,
                stageX + stageW - 4 - clockX,
                SccGui.MUTED);
        }
    }

    @Override
    protected void drawOverlay(int mouseX, int mouseY) {
        if (drawButtonTooltip(mouseX, mouseY)) {
            return;
        }
    }
}
