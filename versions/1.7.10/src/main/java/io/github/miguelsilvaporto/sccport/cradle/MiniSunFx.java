/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Pure voxel, colour and timing numbers of the Mini Sun, adapted from Super Cool Calculator
 * 1.7.3 by XxRonaldxX (MIT), client/gear/{MiniSunRenderer,StarVoxels,VoxelMesh}.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle;

import java.util.HashMap;
import java.util.Map;

import io.github.miguelsilvaporto.sccport.assembly.AssemblyMath;

/** Pure Mini Sun mesh and animation numbers. No GL, no Minecraft, no Tessellator. */
public final class MiniSunFx {

    public static final float UNIT = 0.08F;
    public static final float RING_UNIT = 0.064F;
    public static final float ENTITY_SCALE = 0.6F;
    public static final int FULL_BRIGHT = 15728880;
    public static final int SUN_LIT = 16770138;
    public static final int SUN_LIT_LOW = 16742928;
    public static final int SUN_HIGHLIGHT = 16774856;
    public static final int SUN_LOW = 15751692;
    public static final int SUN_OFF_MIX = 5913122;
    public static final int RING_HIGHLIGHT = 16775382;
    public static final int RING_MID = 16762414;
    public static final int RING_DARK = 12087820;

    private static final float[] SHADE = { 0.55F, 1.0F, 0.82F, 0.82F, 0.68F, 0.68F };
    private static final int[][] DIRS = { { 0, -1, 0 }, { 0, 1, 0 }, { 0, 0, -1 }, { 0, 0, 1 }, { -1, 0, 0 },
        { 1, 0, 0 } };
    private static final float SUN_RADIUS = 3.1F;
    private static final float RING_RADIUS = 7.2F;
    private static final int RING_POINTS = 56;

    private static Map<Long, int[]> sunLitVoxels;
    private static Map<Long, int[]> sunOffVoxels;
    private static Map<Long, int[]> ringVoxels;
    private static int[][] sunLitFaces;
    private static int[][] sunOffFaces;
    private static int[][] ringFaces;

    private MiniSunFx() {}

    public static float shade(int direction) {
        return SHADE[direction & 7];
    }

    public static int fullBright() {
        return FULL_BRIGHT;
    }

    public static float entityScale() {
        return ENTITY_SCALE;
    }

    public static float sunUnit() {
        return UNIT;
    }

    public static float ringUnit() {
        return RING_UNIT;
    }

    public static float timeOfDay(long worldTotal, float partialTicks) {
        return (float) (worldTotal % 24000L) + partialTicks;
    }

    public static float bob(float time) {
        return (float) Math.sin(time * 0.05D) * 0.03F;
    }

    public static float sunYawDegrees(float time) {
        return time * 0.8F;
    }

    public static float sunTiltXDegrees() {
        return 12.0F;
    }

    public static float ringTiltZDegrees() {
        return 22.0F;
    }

    public static float ringYawDegrees(float time) {
        return -time * 1.6F;
    }

    public static float ringOffset() {
        return -0.032F;
    }

    public static float glowPulse(float time) {
        return 0.5F + 0.5F * (float) Math.sin(time * 0.09D);
    }

    public static float glowRadius(float pulse) {
        return 0.95F + 0.08F * pulse;
    }

    public static float glowAlpha(float pulse) {
        return 0.55F + 0.15F * pulse;
    }

    public static float glowCoreRadius() {
        return 0.5F;
    }

    public static float glowCoreAlpha() {
        return 0.9F;
    }

    public static float glowYawRadians(float time) {
        return time * 0.01F;
    }

    public static float glowCoreYawRadians(float time) {
        return -time * 0.015F;
    }

    /** Original VoxelMesh.hash. */
    public static float hash(int x, int y, int z) {
        int value = x * 73856093 ^ y * 19349663 ^ z * 83492791;
        value = (value ^ value >>> 13) * 1274126177;
        return (value >>> 8 & 65535) / 65535.0F;
    }

    public static int sunColour(float x, float y, float z, boolean lit) {
        int colour = AssemblyMath.mix(SUN_LIT, SUN_LIT_LOW, (0.5F - y / 6.0F) * 1.1F);
        float value = hash(Math.round(x * 2.0F), Math.round(y * 2.0F), Math.round(z * 2.0F));
        if (value > 0.9F) {
            colour = SUN_HIGHLIGHT;
        } else if (value < 0.12F) {
            colour = SUN_LOW;
        }
        return lit ? colour : AssemblyMath.mix(colour, SUN_OFF_MIX, 0.6F);
    }

    public static int ringColour(int index) {
        if (index % 7 == 0) {
            return RING_HIGHLIGHT;
        }
        return index % 2 == 0 ? RING_MID : RING_DARK;
    }

    public static int sunCubeCount() {
        sunVoxels(true);
        return sunLitVoxels.size();
    }

    public static int ringCubeCount() {
        ringVoxels();
        return ringVoxels.size();
    }

    public static int[][] sunFaces(boolean lit) {
        if (lit) {
            sunVoxels(true);
            if (sunLitFaces == null) {
                sunLitFaces = faces(sunLitVoxels);
            }
            return sunLitFaces;
        }
        sunVoxels(false);
        if (sunOffFaces == null) {
            sunOffFaces = faces(sunOffVoxels);
        }
        return sunOffFaces;
    }

    public static int[][] ringFaces() {
        ringVoxels();
        if (ringFaces == null) {
            ringFaces = faces(ringVoxels);
        }
        return ringFaces;
    }

    private static void sunVoxels(boolean lit) {
        Map<Long, int[]> target = lit ? sunLitVoxels : sunOffVoxels;
        if (target != null) {
            return;
        }
        Map<Long, int[]> cubes = new HashMap<Long, int[]>();
        int bound = (int) Math.ceil(SUN_RADIUS) + 1;
        for (int x = -bound; x <= bound; x++) {
            for (int y = -bound; y <= bound; y++) {
                for (int z = -bound; z <= bound; z++) {
                    float cx = x + 0.5F;
                    float cy = y + 0.5F;
                    float cz = z + 0.5F;
                    float distance = (float) Math.sqrt(cx * cx + cy * cy + cz * cz);
                    if (distance <= SUN_RADIUS) {
                        put(cubes, x, y, z, sunColour(cx, cy, cz, lit));
                    }
                }
            }
        }
        if (lit) {
            sunLitVoxels = cubes;
        } else {
            sunOffVoxels = cubes;
        }
    }

    private static void ringVoxels() {
        if (ringVoxels != null) {
            return;
        }
        Map<Long, int[]> cubes = new HashMap<Long, int[]>();
        for (int i = 0; i < RING_POINTS; i++) {
            double angle = i * 2.0D * Math.PI / RING_POINTS;
            int x = (int) Math.round(Math.cos(angle) * RING_RADIUS);
            int z = (int) Math.round(Math.sin(angle) * RING_RADIUS);
            put(cubes, x, 0, z, ringColour(i));
        }
        ringVoxels = cubes;
    }

    private static long key(int x, int y, int z) {
        return (long) (x + 512) << 20 | (long) (y + 512) << 10 | (long) z + 512;
    }

    private static void put(Map<Long, int[]> cubes, int x, int y, int z, int rgb) {
        cubes.put(Long.valueOf(key(x, y, z)), new int[] { x, y, z, rgb });
    }

    private static int[][] faces(Map<Long, int[]> cubes) {
        int count = 0;
        for (int[] cube : cubes.values()) {
            for (int side = 0; side < 6; side++) {
                int[] dir = DIRS[side];
                if (!cubes.containsKey(Long.valueOf(key(cube[0] + dir[0], cube[1] + dir[1], cube[2] + dir[2])))) {
                    count++;
                }
            }
        }
        int[][] faces = new int[count][];
        int index = 0;
        for (int[] cube : cubes.values()) {
            for (int side = 0; side < 6; side++) {
                int[] dir = DIRS[side];
                if (!cubes.containsKey(Long.valueOf(key(cube[0] + dir[0], cube[1] + dir[1], cube[2] + dir[2])))) {
                    faces[index++] = new int[] { cube[0], cube[1], cube[2], side, cube[3] };
                }
            }
        }
        return faces;
    }
}
