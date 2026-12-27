/*
 * Part of Super Cool Calculator (Unofficial Port).
 * 19-tick tier-upgrade particle animation adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), client/UpgradeFxClient.java. Dust transitions use DustFX; the other kinds use
 * the port's spark particles or the closest 1.7.10 vanilla particle.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client.sparks;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.sparks.SparkKind;
import io.github.miguelsilvaporto.sccport.terminal.client.TerminalClientConfig;

/** Client animation of the original UpgradeFxClient. */
@SideOnly(Side.CLIENT)
public final class UpgradeFxClient {

    private static final int LENGTH = 19;
    private static final int BUSY = 3;
    private static final int MAX = 12;
    private static final List<Shot> RUNNING = new ArrayList<Shot>();

    private UpgradeFxClient() {}

    public static void start(int x, int y, int z, int fromRgb, int toRgb) {
        if ("off".equals(
            TerminalClientConfig.get()
                .getUpgradeParticles())) {
            return;
        }
        if (RUNNING.size() < MAX) {
            RUNNING.add(new Shot(x, y, z, fromRgb & 0xFFFFFF, toRgb & 0xFFFFFF));
        }
    }

    public static void clear() {
        RUNNING.clear();
    }

    public static void tick() {
        if (RUNNING.isEmpty()) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        World world = minecraft == null ? null : minecraft.theWorld;
        if (world == null) {
            RUNNING.clear();
            return;
        }
        if (minecraft.isGamePaused()) {
            return;
        }
        boolean reduced = "reduced".equals(
            TerminalClientConfig.get()
                .getUpgradeParticles())
            || RUNNING.size() > BUSY;
        Iterator<Shot> iterator = RUNNING.iterator();
        while (iterator.hasNext()) {
            Shot shot = iterator.next();
            frame(world, shot, reduced);
            if (++shot.age > LENGTH) {
                iterator.remove();
            }
        }
    }

    private static void frame(World world, Shot shot, boolean reduced) {
        double cx = shot.x + 0.5D;
        double cy = shot.y + 0.5D;
        double cz = shot.z + 0.5D;
        int t = shot.age;
        if (t == 0) {
            emit(world, SparkKind.FLASH, cx, cy, cz, 1, 0.0D, 0.0D, 0.0D, 0.0D);
            emit(world, SparkKind.EXPLOSION, cx, cy + 0.45D, cz, 1, 0.0D, 0.0D, 0.0D, 0.0D);
            if (!reduced) {
                emit(world, SparkKind.EXPLOSION, cx + 0.45D, cy, cz - 0.45D, 1, 0.0D, 0.0D, 0.0D, 0.0D);
                emit(world, SparkKind.EXPLOSION, cx - 0.45D, cy, cz + 0.45D, 1, 0.0D, 0.0D, 0.0D, 0.0D);
            }
            emit(world, SparkKind.ELECTRIC_SPARK, cx, cy, cz, reduced ? 6 : 16, 0.3D, 0.3D, 0.3D, 0.4D);
        }
        if (t <= 7 && (!reduced || t % 2 == 0)) {
            double radius = 0.35D + t * 0.28D;
            float scale = (float) (1.7D - t * 0.15D);
            wave(world, cx, cy, cz, radius, scale, shot.to, reduced ? 6 : 12, t, !reduced);
        }
        if ((t == 6 || t == 12) && !reduced) {
            wave(world, cx, cy, cz, 0.4D, 1.4F, shot.to, 10, 0, false);
            emit(world, SparkKind.END_ROD, cx, cy, cz, 4, 0.2D, 0.2D, 0.2D, 0.04D);
        }
        if (t <= 10) {
            double height = 0.2D + t * 0.16D;
            double baseAngle = t * 1.1D;
            int count = reduced ? 1 : 3;
            for (int i = 0; i < count; i++) {
                double angle = baseAngle + i * (Math.PI * 2.0D / 3.0D);
                SparkClient.dustFade(
                    world,
                    cx + Math.cos(angle) * 0.32D,
                    cy + height,
                    cz + Math.sin(angle) * 0.32D,
                    0.0D,
                    0.0D,
                    0.0D,
                    shot.from,
                    shot.to,
                    1.0F);
            }
        }
        if (t >= 8 && t < 18 && (!reduced || t % 2 == 0)) {
            int count = reduced ? 1 : 2;
            for (int i = 0; i < count; i++) {
                double angle = t * 0.9D + i * Math.PI;
                double px = cx + Math.cos(angle) * 1.8D;
                double py = cy + (i == 0 ? -0.3D : 0.3D);
                double pz = cz + Math.sin(angle) * 1.8D;
                SparkClient.spawn(world, SparkKind.ENCHANT, px, py, pz, cx - px, cy - py, cz - pz, 0xFFFFFF, 1.0F);
            }
        }
    }

    private static void wave(World world, double cx, double cy, double cz, double radius, float scale, int color,
        int count, int tick, boolean sphere) {
        float size = Math.max(0.6F, scale);
        for (int i = 0; i < count; i++) {
            double angle = Math.PI * 2.0D * i / count + tick * 0.12D;
            SparkClient.dust(
                world,
                cx + Math.cos(angle) * radius,
                cy,
                cz + Math.sin(angle) * radius,
                0.0D,
                0.0D,
                0.0D,
                color,
                size);
        }
        if (sphere) {
            int points = 6;
            for (int i = 0; i < points; i++) {
                double y = 1.0D - 2.0D * (i + 0.5D) / points;
                double ring = Math.sqrt(Math.max(0.0D, 1.0D - y * y));
                double angle = Math.PI * (3.0D - Math.sqrt(5.0D)) * (i + tick);
                SparkClient.dust(
                    world,
                    cx + Math.cos(angle) * ring * radius,
                    cy + y * radius * 0.8D,
                    cz + Math.sin(angle) * ring * radius,
                    0.0D,
                    0.0D,
                    0.0D,
                    color,
                    size);
            }
        }
    }

    private static void emit(World world, SparkKind kind, double x, double y, double z, int count, double spreadX,
        double spreadY, double spreadZ, double speed) {
        SparkClient.spawnBurst(world, kind, x, y, z, count, spreadX, spreadY, spreadZ, speed, 0xFFFFFF, 1.0F, false);
    }

    private static final class Shot {

        final int x;
        final int y;
        final int z;
        final int from;
        final int to;
        int age;

        Shot(int x, int y, int z, int from, int to) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.from = from;
            this.to = to;
        }
    }
}
