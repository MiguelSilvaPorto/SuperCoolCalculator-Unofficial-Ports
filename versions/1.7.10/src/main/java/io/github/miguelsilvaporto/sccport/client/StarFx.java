package io.github.miguelsilvaporto.sccport.client;

import java.util.Random;

/**
 * Stars, glow, glass bars and the dark stage backdrop of the Storage Connector window. Ported
 * from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), de/scc/calculator/client/screen/StarFx.java,
 * drawing with the 1.7.10 Gui primitives instead of GuiGraphics.
 */
public final class StarFx {

    private StarFx() {}

    public static float time() {
        return (float) (System.currentTimeMillis() % 3600000L) / 50.0F;
    }

    public static int argb(int rgb, float alpha) {
        return Math.max(0, Math.min(255, Math.round(alpha * 255.0F))) << 24 | rgb & 16777215;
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

    public static void px(int x, int y, int color) {
        SccGui.rect(x, y, x + 1, y + 1, color);
    }

    public static void disc(int cx, int cy, int radius, int color) {
        for (int dy = -radius; dy <= radius; dy++) {
            int half = (int) Math.floor(Math.sqrt(Math.max(0.0D, radius * radius - dy * dy + radius * 0.8D)));
            SccGui.rect(cx - half, cy + dy, cx + half + 1, cy + dy + 1, color);
        }
    }

    public static void glow(int cx, int cy, int radius, int rgb, float strength) {
        for (int r = radius; r > 0; r -= Math.max(1, radius / 5)) {
            disc(cx, cy, r, argb(rgb, strength * 0.18F * (1.0F - (float) r / (radius + 1)) + 0.02F));
        }
    }

    public static void vGradient(int x1, int y1, int x2, int y2, int top, int bottom) {
        int height = Math.max(1, y2 - y1);
        for (int y = y1; y < y2; y++) {
            SccGui.rect(x1, y, x2, y + 1, blend(top, bottom, (float) (y - y1) / height));
        }
    }

    public static void star(int x, int y, int size, int color) {
        px(x, y, color);
        if (size > 1) {
            int arm = (color >>> 24) * 3 / 5 << 24 | color & 16777215;
            for (int i = 1; i < size; i++) {
                px(x - i, y, arm);
                px(x + i, y, arm);
                px(x, y - i, arm);
                px(x, y + i, arm);
            }
        }
    }

    public static void starfield(int x, int y, int width, int height, long seed, int count) {
        float t = time();
        Random random = new Random(seed * 31L + 7L);
        for (int i = 0; i < count; i++) {
            int px = x + random.nextInt(Math.max(1, width));
            int py = y + random.nextInt(Math.max(1, height));
            float wave = 0.5F + 0.5F * (float) Math.sin((t + i * 13) * 0.07F);
            float alpha = (50.0F + 160.0F * wave * random.nextFloat()) / 255.0F;
            int rgb = random.nextInt(5) == 0 ? 10481919 : (random.nextInt(7) == 0 ? 16770984 : 16777215);
            if (random.nextInt(9) == 0) {
                star(px, py, 2, argb(rgb, alpha));
            } else {
                px(px, py, argb(rgb, alpha));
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
            blend(-16447731, 0xFF000000 | rgb, 0.05F),
            blend(-16051680, 0xFF000000 | rgb, 0.16F));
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
            int shimmer = x + 1 + (int) (time() * 1.6F % (filled + 16)) - 8;
            for (int i = 0; i < 8; i++) {
                int sx = shimmer + i;
                if (sx >= x + 1 && sx < x + 1 + filled) {
                    SccGui.rect(
                        sx,
                        y + 1,
                        sx + 1,
                        y + height - 1,
                        argb(16777215, 0.28F * (1.0F - Math.abs(i - 4) / 4.0F)));
                }
            }
        }
        SccGui.rect(x + 1, y + 1, x + width - 1, y + 2, argb(16777215, 0.1F));
    }
}
