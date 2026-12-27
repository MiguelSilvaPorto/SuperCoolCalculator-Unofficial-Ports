/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Energizing Socket window adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/powah/EnergizingSocketScreen.java; CoFH receiver texts replace Powah orb texts.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.tools.client;

import java.util.Collections;
import java.util.List;
import java.util.Locale;

import net.minecraft.util.StatCollector;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.terminal.client.SccContainerScreen;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.StarFx;
import io.github.miguelsilvaporto.sccport.tools.ContainerEnergizingSocket;
import io.github.miguelsilvaporto.sccport.tools.TileEntityEnergizingSocket;

/** 176x190 socket window with animated 162x44 stage, rods/rate row, glass bar and state text. */
@SideOnly(Side.CLIENT)
public final class GuiEnergizingSocket extends SccContainerScreen<ContainerEnergizingSocket> {

    public static final int ORB_RGB = 16763210;
    public static final int RING_RGB = 16770984;
    public static final int BAR_WIDTH = 160;
    public static final int STAGE_X = 7;
    public static final int STAGE_Y = 18;
    public static final int STAGE_W = 162;
    public static final int STAGE_H = 44;

    private final ContainerEnergizingSocket socketContainer;

    public GuiEnergizingSocket(ContainerEnergizingSocket container) {
        super(container);
        this.socketContainer = container;
        this.xSize = ContainerEnergizingSocket.WIDTH;
        this.ySize = ContainerEnergizingSocket.HEIGHT;
        this.titleLabelX = 8;
        this.titleLabelY = 4;
    }

    @Override
    protected String windowTitle() {
        return StatCollector.translateToLocal("scc.gui.socket.title");
    }

    @Override
    protected int frameRgb() {
        return ORB_RGB;
    }

    @Override
    protected void drawWindowBackground(float partialTicks, int mouseX, int mouseY) {
        SccGui.panel(guiLeft, guiTop, xSize, ySize, SccGui.BG);
        SccGui.header(guiLeft + 1, guiTop + 1, xSize - 2, 14);
        TileEntityEnergizingSocket tile = socketContainer.tile();
        drawStage(tile, guiLeft + STAGE_X, guiTop + STAGE_Y, STAGE_W, STAGE_H);
        SccGui.slotsAround(guiLeft + ContainerEnergizingSocket.ROD_X, guiTop + ContainerEnergizingSocket.ROD_Y, 2, 2);
        SccGui.slotsAround(
            guiLeft + ContainerEnergizingSocket.ROD_X_RIGHT,
            guiTop + ContainerEnergizingSocket.ROD_Y,
            2,
            2);
        SccGui.slotsAround(guiLeft + 8, guiTop + ContainerEnergizingSocket.INV_Y, 9, 3);
        SccGui.slotsAround(guiLeft + 8, guiTop + ContainerEnergizingSocket.HOTBAR_Y, 9, 1);
    }

    private long seed() {
        return (socketContainer.posX() * 73856093L) ^ (socketContainer.posY() * 19349663L)
            ^ (socketContainer.posZ() * 83492791L);
    }

    private void drawStage(TileEntityEnergizingSocket tile, int x, int y, int width, int height) {
        StarFx.stage(x, y, width, height, ORB_RGB, seed());
        int state = tile == null ? 0 : tile.socketStateValue();
        boolean charging = state == 5;
        boolean warm = state == 4;
        float time = StarFx.time();
        int cx = x + width / 2;
        int cy = y + height / 2;
        float level = charging ? 1.0F : (warm ? 0.55F : 0.2F);
        StarFx.glow(cx, cy, 18, ORB_RGB, level);
        float spin = time * (charging ? 0.06F : 0.012F);
        int ringColor = StarFx.argb(RING_RGB, 0.35F + 0.4F * level);
        for (int i = 0; i < 60; i++) {
            double angle = spin + i * Math.PI * 2.0 / 60.0;
            if (!(Math.sin(angle) >= 0.0D)) {
                StarFx.px(cx + (int) Math.round(Math.cos(angle) * 14.0D), cy + (int) Math.round(Math.sin(angle) * 4.0D), ringColor);
            }
        }
        int back = StarFx.blend(-14017016, 0xFF000000 | ORB_RGB, 0.25F * level);
        int front = StarFx.blend(-9810408, -3392, level);
        for (int r = 9; r >= 1; r--) {
            StarFx.disc(
                cx - (9 - r) / 3,
                cy - (9 - r) / 3,
                r,
                StarFx.blend(back, front, 1.0F - r / 9.0F));
        }
        StarFx.disc(cx - 3, cy - 3, 1, StarFx.argb(16777215, 0.5F + 0.4F * level));
        for (int i = 0; i < 60; i++) {
            double angle = spin + i * Math.PI * 2.0 / 60.0;
            if (!(Math.sin(angle) < 0.0D)) {
                StarFx.px(cx + (int) Math.round(Math.cos(angle) * 14.0D), cy + (int) Math.round(Math.sin(angle) * 4.0D), ringColor);
            }
        }
        if (tile != null && (charging || warm)) {
            long tick = (long) (time / 3.0F);
            for (int i = 0; i < ContainerEnergizingSocket.MACHINE_SLOTS; i++) {
                if (tile.getStackInSlot(i) == null) {
                    continue;
                }
                if (warm && (tick + i * 5L) % 4L != 0L) {
                    continue;
                }
                int rodX = guiLeft + ContainerEnergizingSocket.rodX(i);
                int rodY = guiTop + ContainerEnergizingSocket.rodY(i) + 8;
                boolean left = i < 4;
                int fromX = left ? rodX + 17 : rodX - 1;
                int toX = cx + (left ? -9 : 9);
                int toY = cy + (rodY < cy ? -2 : 2);
                drawBolt(
                    fromX,
                    rodY,
                    toX,
                    toY,
                    ORB_RGB,
                    charging ? 0.95F : 0.6F,
                    tick * 17L + i,
                    3);
            }
        }
    }

    private static void drawBolt(int x1, int y1, int x2, int y2, int rgb, float alpha, long seed, int segments) {
        int count = Math.max(1, segments);
        int previousX = x1;
        int previousY = y1;
        for (int i = 1; i <= count; i++) {
            float t = (float) i / count;
            int x = Math.round(x1 + (x2 - x1) * t);
            int y = Math.round(y1 + (y2 - y1) * t);
            if (i < count) {
                long jitter = (seed * 31L + i * 17L) % 5L - 2L;
                y += (int) jitter;
            }
            drawLine(previousX, previousY, x, y, rgb, alpha);
            previousX = x;
            previousY = y;
        }
    }

    private static void drawLine(int x1, int y1, int x2, int y2, int rgb, float alpha) {
        int color = StarFx.argb(rgb, alpha);
        int dx = Math.abs(x2 - x1);
        int dy = Math.abs(y2 - y1);
        int steps = Math.max(1, Math.max(dx, dy));
        for (int i = 0; i <= steps; i++) {
            int x = x1 + (x2 - x1) * i / steps;
            int y = y1 + (y2 - y1) * i / steps;
            SccGui.rect(x, y, x + 1, y + 1, color);
            SccGui.rect(x + 1, y, x + 2, y + 1, StarFx.argb(rgb, alpha * 0.35F));
        }
    }

    @Override
    protected void drawOverlay(int mouseX, int mouseY) {
        TileEntityEnergizingSocket tile = socketContainer.tile();
        if (tile == null) {
            return;
        }
        int left = guiLeft + 8;
        int y = guiTop + STAGE_Y + STAGE_H + 4;
        String rods = StatCollector.translateToLocalFormatted(
            "scc.gui.socket.rods",
            Integer.valueOf(tile.rodCount()),
            Integer.valueOf(ContainerEnergizingSocket.MACHINE_SLOTS));
        fontRendererObj.drawString(rods, left, y, SccGui.TEXT, false);
        int rodsWidth = fontRendererObj.getStringWidth(rods);
        String rate = StatCollector.translateToLocalFormatted("scc.gui.socket.rate", fe(tile.rate()));
        int rateX = left + rodsWidth + 6;
        int right = guiLeft + xSize - 8;
        int available = right - rateX;
        if (available > 0) {
            if (fontRendererObj.getStringWidth(rate) <= available) {
                fontRendererObj.drawString(rate, right - fontRendererObj.getStringWidth(rate), y, SccGui.ACCENT, false);
            } else {
                SccGui.fittedText(fontRendererObj, rate, rateX, y, available, SccGui.ACCENT);
            }
        }
        int barY = y + 11;
        long capacity = tile.capacity();
        float fill = capacity > 0L ? (float) ((double) tile.energy() / (double) capacity) : 0.0F;
        StarFx.glassBar(left, barY, BAR_WIDTH, 5, fill, SccGui.ACCENT & 0xFFFFFF);
        int state = tile.socketStateValue();
        int stateColor;
        switch (state) {
            case 2:
            case 4:
                stateColor = SccGui.MUTED;
                break;
            case 5:
                stateColor = SccGui.GOOD;
                break;
            default:
                stateColor = SccGui.WARN;
                break;
        }
        String stateText = StatCollector.translateToLocal("scc.gui.socket.state." + state);
        List<String> lines = fontRendererObj.listFormattedStringToWidth(stateText, BAR_WIDTH);
        for (int i = 0; i < Math.min(2, lines == null ? 0 : lines.size()); i++) {
            fontRendererObj.drawString(lines.get(i), left, barY + 8 + i * 10, stateColor, false);
        }
        if (mouseX >= left && mouseX < left + BAR_WIDTH && mouseY >= y + 10 && mouseY < y + 17) {
            drawTooltip(
                Collections.singletonList(
                    StatCollector
                        .translateToLocalFormatted("scc.gui.socket.buffer", fe(tile.energy()), fe(capacity))),
                mouseX,
                mouseY);
        } else if (tile.rate() >= 1000L && mouseX >= left && mouseX < left + BAR_WIDTH
            && mouseY >= y && mouseY < y + 9) {
            drawTooltip(
                Collections.singletonList(
                    StatCollector.translateToLocalFormatted("scc.gui.socket.rate", fe(tile.rate()))),
                mouseX,
                mouseY);
        }
    }

    private static String fe(long value) {
        return String.format(Locale.ROOT, "%,d", value);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
