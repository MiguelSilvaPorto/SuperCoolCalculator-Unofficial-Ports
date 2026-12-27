/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Sky map adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file de/scc/calculator/client/screen/SkyMap.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sky.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;

import io.github.miguelsilvaporto.sccport.sky.Conjunctions;
import io.github.miguelsilvaporto.sccport.sky.SkyObject;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.StarFx;

/** Top-down map of the whole sky seen from below: centre = zenith, rim = horizon, north up. */
public final class SkyMapClient {

    private static final ResourceLocation HOLE = sky("sky_black_hole_icon");
    private static final ResourceLocation MOON = new ResourceLocation("textures/environment/moon_phases.png");
    private static final float[] SIZES = { 7.0F, 8.0F, 9.0F, 5.0F, 16.0F };

    private SkyMapClient() {}

    public static ResourceLocation sky(String name) {
        return new ResourceLocation("scc_unofficial", "textures/environment/" + name + ".png");
    }

    public static void draw(FontRenderer font, int cx, int cy, int radius, double turn, long dayTime, float night,
        int beams, int reaches, boolean filterReaches) {
        for (int dy = -radius; dy <= radius; dy++) {
            int half = (int) Math.round(Math.sqrt(radius * radius - dy * dy));
            float t = (float) (dy + radius) / (2 * radius);
            int top = blend(-16117724, -15331270, t);
            int bottom = blend(-12817484, -7950618, t);
            SccGui.rect(cx - half, cy + dy, cx + half + 1, cy + dy + 1, blend(bottom, top, night));
        }
        ring(cx, cy, radius, -13747098);
        ring(cx, cy, radius * 2 / 3, 1076771942);
        ring(cx, cy, radius / 3, 1076771942);
        long state = 97279725L;
        int stars = Math.max(22, radius * radius / 40);
        for (int i = 0; i < stars; i++) {
            state = state * 6364136223846793005L + 1442695040888963407L;
            int sx = (int) ((state >>> 33) % (2 * radius)) - radius;
            int sy = (int) ((state >>> 17) % (2 * radius)) - radius;
            if (sx * sx + sy * sy < (radius - 2) * (radius - 2)) {
                SccGui.rect(cx + sx, cy + sy, cx + sx + 1, cy + sy + 1, -2134321921);
            }
        }
        if (font != null) {
            font.drawString("N", cx - 2, cy - radius + 2, -9535576, false);
        }
        long time = System.currentTimeMillis();
        drawConjunctions(cx, cy, radius, turn, dayTime, time);
        for (SkyObject object : SkyObject.values()) {
            int[] point = project(object.direction(turn), cx, cy, radius);
            boolean active = (beams & 1 << object.ordinal()) != 0;
            if (active) {
                int dx = point[0] - cx;
                int dy = point[1] - cy;
                int distance = Math.max(Math.abs(dx), Math.abs(dy));
                int phase = (int) (time / 90L % 4L);
                for (int step = 0; step < distance; step++) {
                    if ((step + phase) % 4 == 0) {
                        int px = cx + dx * step / Math.max(1, distance);
                        int py = cy + dy * step / Math.max(1, distance);
                        SccGui.rect(px, py, px + 1, py + 1, 0xC0000000 | object.color);
                    }
                }
                ring(point[0], point[1], object.size >= 9.0F ? 6 : 5, 0xB0000000 | object.color);
            }
            boolean bright = !filterReaches || object.ordinal() < reaches;
            drawObject(font, object, point[0], point[1], bright, time);
        }
    }

    private static void drawConjunctions(int cx, int cy, int radius, double turn, long dayTime, long time) {
        for (Conjunctions.Event event : Conjunctions.active(dayTime)) {
            int[] a = project(
                event.a()
                    .direction(turn),
                cx,
                cy,
                radius);
            int[] b = project(
                event.b()
                    .direction(turn),
                cx,
                cy,
                radius);
            float pulse = 0.6F + 0.4F * (float) Math.sin(time / 400.0D);
            int midX = (a[0] + b[0]) / 2;
            int midY = (a[1] + b[1]) / 2;
            int rgb = blend(0xFF000000 | event.a().color, 0xFF000000 | event.b().color, 0.5F) & 0xFFFFFF;
            int r = Math.max(4, (int) Math.round(Math.hypot(a[0] - b[0], a[1] - b[1]) / 2.0D) + 4);
            for (int i = 0; i < 3; i++) {
                int alpha = (int) ((80 - i * 24) * pulse);
                ring(midX, midY, r + i, (alpha & 0xFF) << 24 | rgb);
            }
            int dx = b[0] - a[0];
            int dy = b[1] - a[1];
            int steps = Math.max(1, Math.max(Math.abs(dx), Math.abs(dy)));
            int alpha = (int) (176.0F * pulse);
            for (int step = 0; step <= steps; step++) {
                int px = a[0] + dx * step / steps;
                int py = a[1] + dy * step / steps;
                SccGui.rect(px, py, px + 1, py + 1, (alpha & 0xFF) << 24 | 16774088);
            }
        }
    }

    public static void drawObject(FontRenderer font, SkyObject object, int x, int y, boolean bright, long time) {
        float alpha = bright ? 1.0F : 0.45F;
        org.lwjgl.opengl.GL11
            .glPushAttrib(org.lwjgl.opengl.GL11.GL_ENABLE_BIT | org.lwjgl.opengl.GL11.GL_COLOR_BUFFER_BIT);
        org.lwjgl.opengl.GL11.glEnable(org.lwjgl.opengl.GL11.GL_BLEND);
        org.lwjgl.opengl.GL11.glColor4f(1.0F, 1.0F, 1.0F, alpha);
        try {
            if (object == SkyObject.SINGULARITY) {
                bind(HOLE);
                Gui.func_152125_a(x - 8, y - 5, 0.0F, 0.0F, 16, 10, 16, 10, 16.0F, 10.0F);
                return;
            }
            int size = Math.round(SIZES[object.ordinal()]);
            int frame = (int) ((time / 350L + object.ordinal()) % 4L);
            bind(sky("sky_" + object.id()));
            Gui.func_152125_a(x - size / 2, y - size / 2, 0.0F, frame * 32.0F, 32, 32, size, size, 32.0F, 128.0F);
            org.lwjgl.opengl.GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            if (object == SkyObject.NEUTRON_STAR) {
                double pulse = 0.5D + 0.5D * Math.sin(time / 2500.0D * Math.PI * 2.0D);
                int beamAlpha = (int) (48.0D + 96.0D * pulse * pulse * (3.0D - 2.0D * pulse));
                SccGui.rect(x - 4, y, x + 5, y + 1, (beamAlpha & 0xFF) << 24 | 15135999);
                SccGui.rect(x, y - 4, x + 1, y + 5, (beamAlpha & 0xFF) << 24 | 15135999);
            }
        } finally {
            org.lwjgl.opengl.GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            org.lwjgl.opengl.GL11.glPopAttrib();
        }
    }

    public static void drawMoon(int x, int y, int moonPhase) {
        bind(MOON);
        int phase = ((moonPhase % 8) + 8) % 8;
        float u = (phase % 4) * 32 + 8;
        float v = phase / 4 * 32 + 8;
        SccGui.rect(x - 1, y - 1, x + 10, y + 10, 0xC0000000);
        Gui.func_152125_a(x, y, u, v, 16, 16, 9, 9, 128.0F, 64.0F);
    }

    public static int[] project(Vec3 direction, int cx, int cy, int radius) {
        double altitude = Math.toDegrees(Math.asin(Math.max(-1.0D, Math.min(1.0D, direction.yCoord))));
        double r = (90.0D - Math.max(0.0D, altitude)) / 90.0D * (radius - 3);
        double azimuth = Math.atan2(direction.xCoord, -direction.zCoord);
        return new int[] { cx + (int) Math.round(Math.sin(azimuth) * r), cy - (int) Math.round(Math.cos(azimuth) * r) };
    }

    public static void ring(int cx, int cy, int radius, int color) {
        int steps = Math.max(24, radius * 7);
        int lastX = Integer.MIN_VALUE;
        int lastY = Integer.MIN_VALUE;
        for (int i = 0; i < steps; i++) {
            double angle = i * Math.PI * 2.0D / steps;
            int x = cx + (int) Math.round(Math.cos(angle) * radius);
            int y = cy + (int) Math.round(Math.sin(angle) * radius);
            if (x != lastX || y != lastY) {
                SccGui.rect(x, y, x + 1, y + 1, color);
                lastX = x;
                lastY = y;
            }
        }
    }

    public static int blend(int from, int to, float amount) {
        amount = Math.max(0.0F, Math.min(1.0F, amount));
        int result = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int a = from >>> shift & 0xFF;
            int b = to >>> shift & 0xFF;
            result |= (Math.round(a + (b - a) * amount) & 0xFF) << shift;
        }
        return result;
    }

    public static String duration(long ticks) {
        return Conjunctions.clock(ticks);
    }

    private static void bind(ResourceLocation location) {
        Minecraft.getMinecraft()
            .getTextureManager()
            .bindTexture(location);
    }

    public static int objectColor(SkyObject object) {
        return 0xFF000000 | object.color;
    }

    public static void drawPanelBackdrop(int x, int y, int width, int height) {
        SccGui.inset(x, y, width, height);
        StarFx.stage(x + 1, y + 1, width - 2, height - 2, SccGui.ACCENT & 0xFFFFFF, width * 31L + height);
    }
}
