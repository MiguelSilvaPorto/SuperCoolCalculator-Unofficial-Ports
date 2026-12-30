/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Frame light, empty state stars and drawing helpers adapted from Super Cool Calculator 1.7.3
 * by XxRonaldxX (MIT), file client/screen/StarFx.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.client.gui.FontRenderer;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Animated frame lights, star fields and the moving-star empty state of the original screens. */
@SideOnly(Side.CLIENT)
public final class StarFx {

    public static final int STAGE_TEXT = 0xFFE8EDF5;
    public static final int STAGE_MUTED = 0xFFA4A9B2;
    public static final int FRAME_SWEEP_LENGTH = 20;
    public static final float FRAME_SPEED = 1.2F;
    public static final int EMPTY_STAR_COUNT = 6;

    private static final Map<Integer, int[][]> RINGS = new HashMap<Integer, int[][]>();

    private StarFx() {}

    public static float time() {
        return (System.currentTimeMillis() % 3600000L) / 50.0F;
    }

    public static int argb(int rgb, float alpha) {
        return SccGui.argb(rgb, alpha);
    }

    public static int blend(int from, int to, float amount) {
        return SccGui.blend(from, to, Math.max(0.0F, Math.min(1.0F, amount)));
    }

    public static void px(int x, int y, int color) {
        SccGui.rect(x, y, x + 1, y + 1, color);
    }

    public static void corners(int x, int y, int width, int height, int length, int color) {
        SccGui.rect(x, y, x + length, y + 1, color);
        SccGui.rect(x, y, x + 1, y + length, color);
        SccGui.rect(x + width - length, y, x + width, y + 1, color);
        SccGui.rect(x + width - 1, y, x + width, y + length, color);
        SccGui.rect(x, y + height - 1, x + length, y + height, color);
        SccGui.rect(x, y + height - length, x + 1, y + height, color);
        SccGui.rect(x + width - length, y + height - 1, x + width, y + height, color);
        SccGui.rect(x + width - 1, y + height - length, x + width, y + height, color);
    }

    /** Moving light under the title; identical speed, length and colours to 1.7.3. */
    public static void frame(int x, int y, int width, int height, int rgb) {
        SccGui.rect(x + 1, y + 15, x + width - 1, y + 16, argb(rgb, 0.45F));
        float time = time();
        int start = x + 1 + frameSweepOffset(width, time);
        for (int i = 0; i < FRAME_SWEEP_LENGTH; i++) {
            int pixel = start + i;
            if (pixel > x && pixel < x + width - 1) {
                float glow = 1.0F - Math.abs(i - 10) / 10.0F;
                SccGui.rect(pixel, y + 15, pixel + 1, y + 16, argb(0xFFFFFF, 0.55F * glow));
            }
        }
        corners(x + 2, y + 2, width - 4, height - 4, 5, argb(rgb, 0.6F));
    }

    /** Offset of the sweeping light from x + 1 in the original frame formula. */
    public static int frameSweepOffset(int width, float time) {
        int span = width - 2;
        return (int) (time * FRAME_SPEED % (span + 40)) - 20;
    }

    public static void badge(FontRenderer font, String text, int rightX, int y, int rgb) {
        if (text != null && !text.isEmpty() && font != null) {
            font.drawString(text, rightX - font.getStringWidth(text), y, 0xFF000000 | rgb, false);
        }
    }

    static int[][] ringPoints(int radius) {
        int[][] cached = RINGS.get(Integer.valueOf(radius));
        if (cached != null) {
            return cached;
        }
        LinkedHashMap<Long, int[]> points = new LinkedHashMap<Long, int[]>();
        int count = Math.max(16, (int) Math.ceil(Math.PI * 2.0D * radius * 2.0D));
        for (int i = 0; i < count; i++) {
            double angle = i * 2.0D * Math.PI / count;
            int dx = (int) Math.round(Math.sin(angle) * radius);
            int dy = (int) Math.round(-Math.cos(angle) * radius);
            long key = (long) dx << 32 ^ (long) dy & 4294967295L;
            if (!points.containsKey(Long.valueOf(key))) {
                points
                    .put(Long.valueOf(key), new int[] { dx, dy, (int) Math.round(angle / (Math.PI * 2.0D) * 1000.0D) });
            }
        }
        int[][] result = new int[points.size()][];
        points.values()
            .toArray(result);
        RINGS.put(Integer.valueOf(radius), result);
        return result;
    }

    public static void ring(int cx, int cy, int radius, int color) {
        for (int[] point : ringPoints(radius)) {
            px(cx + point[0], cy + point[1], color);
        }
    }

    public static void arc(int cx, int cy, int radius, float from, float to, int rgb, float alpha) {
        int start = Math.round(from * 1000.0F);
        int end = Math.round(to * 1000.0F);
        for (int[] point : ringPoints(radius)) {
            int angle = point[2];
            if (end > 1000 && angle < start) {
                angle += 1000;
            }
            if (angle >= start && angle <= end) {
                float along = end == start ? 1.0F : (float) (angle - start) / (end - start);
                px(cx + point[0], cy + point[1], argb(rgb, alpha * (0.25F + 0.75F * along)));
            }
        }
    }

    public static void disc(int cx, int cy, int radius, int color) {
        for (int row = -radius; row <= radius; row++) {
            int half = (int) Math.floor(Math.sqrt(Math.max(0.0D, radius * radius - row * row + radius * 0.8D)));
            SccGui.rect(cx - half, cy + row, cx + half + 1, cy + row + 1, color);
        }
    }

    /** Original StarForgeScreen.disc: ceil rows and round half width, no disc below radius 0.3. */
    public static void discExact(int cx, int cy, double radius, int color) {
        if (radius <= 0.3D) {
            return;
        }
        int rows = (int) Math.ceil(radius);
        for (int row = -rows; row <= rows; row++) {
            double rest = radius * radius - row * row;
            if (rest < 0.0D) {
                continue;
            }
            int half = (int) Math.round(Math.sqrt(rest));
            SccGui.rect(cx - half, cy + row, cx + half + 1, cy + row + 1, color);
        }
    }

    public static void line(int x1, int y1, int x2, int y2, int color) {
        int dx = Math.abs(x2 - x1);
        int dy = -Math.abs(y2 - y1);
        int stepX = x1 < x2 ? 1 : -1;
        int stepY = y1 < y2 ? 1 : -1;
        int error = dx + dy;
        for (int i = 0; i < 2000; i++) {
            px(x1, y1, color);
            if (x1 == x2 && y1 == y2) {
                return;
            }
            int twice = 2 * error;
            if (twice >= dy) {
                error += dy;
                x1 += stepX;
            }
            if (twice <= dx) {
                error += dx;
                y1 += stepY;
            }
        }
    }

    /** Original StarFx.beam: a faint line with three short bright pulses running to the star. */
    public static void beam(int x1, int y1, int x2, int y2, int rgb, float alpha, float speed) {
        line(x1, y1, x2, y2, argb(rgb, alpha * 0.35F));
        int length = Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1));
        if (length <= 0) {
            return;
        }
        float start = time() * speed % 1.0F;
        for (int pulse = 0; pulse < 3; pulse++) {
            float head = (start + pulse / 3.0F) % 1.0F;
            for (int tail = -3; tail <= 3; tail++) {
                float at = head + (float) tail / length;
                if (at < 0.0F || at > 1.0F) {
                    continue;
                }
                int px = x1 + Math.round((x2 - x1) * at);
                int py = y1 + Math.round((y2 - y1) * at);
                px(
                    px,
                    py,
                    argb(
                        blend(0xFF000000 | rgb, -1, 0.4F),
                        alpha * (1.0F - Math.abs(tail) / 4.0F)));
            }
        }
    }

    public static void glow(int cx, int cy, int radius, int rgb, float alpha) {
        for (int r = radius; r > 0; r -= Math.max(1, radius / 5)) {
            disc(cx, cy, r, argb(rgb, alpha * 0.18F * (1.0F - (float) r / (radius + 1)) + 0.02F));
        }
    }

    public static void vGradient(int left, int top, int right, int bottom, int topColor, int bottomColor) {
        int height = Math.max(1, bottom - top);
        for (int y = top; y < bottom; y++) {
            SccGui.rect(left, y, right, y + 1, blend(topColor, bottomColor, (float) (y - top) / height));
        }
    }

    public static void star(int x, int y, int size, int color) {
        px(x, y, color);
        if (size > 1) {
            int arm = (color >>> 24) * 3 / 5 << 24 | color & 0xFFFFFF;
            for (int i = 1; i < size; i++) {
                px(x - i, y, arm);
                px(x + i, y, arm);
                px(x, y - i, arm);
                px(x, y + i, arm);
            }
        }
    }

    public static void starfield(int x, int y, int width, int height, long seed, int count) {
        float time = time();
        Random random = new Random(seed * 31L + 7L);
        for (int i = 0; i < count; i++) {
            int px = x + random.nextInt(Math.max(1, width));
            int py = y + random.nextInt(Math.max(1, height));
            float twinkle = 0.5F + 0.5F * (float) Math.sin((time + i * 13) * 0.07F);
            float alpha = (50.0F + 160.0F * twinkle * random.nextFloat()) / 255.0F;
            int color = random.nextInt(5) == 0 ? 10481919 : (random.nextInt(7) == 0 ? 16770984 : 16777215);
            if (random.nextInt(9) == 0) {
                star(px, py, 2, argb(color, alpha));
            } else {
                px(px, py, argb(color, alpha));
            }
        }
    }

    public static void stage(int x, int y, int width, int height, int rgb, long seed) {
        SccGui.inset(x, y, width, height);
        vGradient(
            x + 1,
            y + 1,
            x + width - 1,
            y + height - 1,
            blend(0xFF05070D, 0xFF000000 | rgb, 0.05F),
            blend(0xFF0B1220, 0xFF000000 | rgb, 0.16F));
        starfield(x + 1, y + 1, width - 2, height - 2, seed, Math.max(6, width * height / 160));
    }

    public static void glassBar(int x, int y, int width, int height, float fill, int rgb) {
        SccGui.inset(x, y, width, height);
        int inner = width - 2;
        int filled = Math.round(inner * Math.max(0.0F, Math.min(1.0F, fill)));
        if (filled > 0) {
            vGradient(
                x + 1,
                y + 1,
                x + 1 + filled,
                y + height - 1,
                blend(0xFF000000 | rgb, -1, 0.25F),
                blend(0xFF000000 | rgb, -16777216, 0.35F));
            int start = x + 1 + (int) (time() * 1.6F % (filled + 16)) - 8;
            for (int i = 0; i < 8; i++) {
                int pixel = start + i;
                if (pixel >= x + 1 && pixel < x + 1 + filled) {
                    SccGui.rect(
                        pixel,
                        y + 1,
                        pixel + 1,
                        y + height - 1,
                        argb(0xFFFFFF, 0.28F * (1.0F - Math.abs(i - 4) / 4.0F)));
                }
            }
        }
        SccGui.rect(x + 1, y + 1, x + width - 1, y + 2, argb(0xFFFFFF, 0.1F));
    }

    /** Positions of the six orbiting stars of the empty state, as in the original. */
    public static int[][] orbitPoints(float time, int centerX, int centerY, int radius) {
        int[][] points = new int[EMPTY_STAR_COUNT][2];
        for (int i = 0; i < EMPTY_STAR_COUNT; i++) {
            double angle = time * 0.01D + i * Math.PI * 2.0D / EMPTY_STAR_COUNT + i % 2 * 0.35D;
            double arm = radius * (i % 2 == 0 ? 1.0D : 0.62D);
            points[i][0] = centerX + (int) Math.round(Math.cos(angle) * arm);
            points[i][1] = centerY + (int) Math.round(Math.sin(angle) * arm * 0.72D);
        }
        return points;
    }

    /**
     * Empty state of the original storage monitor: a pulsing glow, six orbiting stars joined by
     * faint lines, a central star and the wrapped message below.
     */
    public static void emptyState(FontRenderer font, int x, int y, int width, int height, String message, int rgb) {
        if (font == null) {
            return;
        }
        float time = time();
        List<String> lines = new ArrayList<String>(font.listFormattedStringToWidth(message, Math.max(40, width - 16)));
        if (lines.isEmpty()) {
            lines.add(message == null ? "" : message);
        }
        int textHeight = lines.size() * 10;
        int radius = Math.max(10, Math.min(22, (height - textHeight - 14) / 2));
        int centerX = x + width / 2;
        int centerY = y + Math.max(radius + 4, (height - textHeight - 8) / 2);
        glow(centerX, centerY, radius + 6, rgb, 0.35F);
        int[][] points = orbitPoints(time, centerX, centerY, radius);
        for (int i = 0; i < points.length; i++) {
            int next = (i + 1) % points.length;
            int distance = Math.max(Math.abs(points[next][0] - points[i][0]), Math.abs(points[next][1] - points[i][1]));
            for (int step = 1; step < distance; step += 2) {
                px(
                    points[i][0] + (points[next][0] - points[i][0]) * step / distance,
                    points[i][1] + (points[next][1] - points[i][1]) * step / distance,
                    argb(rgb, 0.28F));
            }
        }
        for (int i = 0; i < points.length; i++) {
            float twinkle = 0.55F + 0.45F * (float) Math.sin(time * 0.09F + i * 1.7F);
            star(points[i][0], points[i][1], i % 2 == 0 ? 2 : 1, argb(0xFFFFFF, 0.5F + 0.5F * twinkle));
        }
        star(centerX, centerY, 3, argb(rgb, 0.85F));
        int textY = centerY + (int) Math.round(radius * 0.72D) + 10;
        for (String line : lines) {
            font.drawString(line, centerX - font.getStringWidth(line) / 2, textY, SccGui.MUTED);
            textY += 10;
        }
    }

    public static int onStage(int color) {
        int red = color >> 16 & 0xFF;
        int green = color >> 8 & 0xFF;
        int blue = color & 0xFF;
        int brightness = (red * 299 + green * 587 + blue * 114) / 1000;
        int solid = 0xFF000000 | color & 0xFFFFFF;
        return brightness >= 130 ? solid : blend(solid, -1, 0.35F + (130 - brightness) / 260.0F);
    }
}
