/*
 * Part of Super Cool Calculator (Unofficial Port).
 * The little star made of cubes,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), client/gear/StarVoxels.java (star) and
 * client/gear/VoxelMesh.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gravity.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Faces of the figure: x, y, z, direction, colour with the shade of the direction already in it. No game class. */
final class StarFigure {

    private static final float[] SHADE = { 0.55F, 1.0F, 0.82F, 0.82F, 0.68F, 0.68F };
    private static final int[][] DIRECTIONS = { { 0, -1, 0 }, { 0, 1, 0 }, { 0, 0, -1 }, { 0, 0, 1 }, { -1, 0, 0 },
        { 1, 0, 0 } };
    /** Corners of each face in drawing order. */
    static final int[][][] CORNERS = { { { 0, 0, 0 }, { 1, 0, 0 }, { 1, 0, 1 }, { 0, 0, 1 } },
        { { 0, 1, 1 }, { 1, 1, 1 }, { 1, 1, 0 }, { 0, 1, 0 } }, { { 1, 0, 0 }, { 0, 0, 0 }, { 0, 1, 0 }, { 1, 1, 0 } },
        { { 0, 0, 1 }, { 1, 0, 1 }, { 1, 1, 1 }, { 0, 1, 1 } }, { { 0, 0, 0 }, { 0, 0, 1 }, { 0, 1, 1 }, { 0, 1, 0 } },
        { { 1, 0, 1 }, { 1, 0, 0 }, { 1, 1, 0 }, { 1, 1, 1 } } };

    static final List<int[]> FACES = build();

    private StarFigure() {}

    static Map<String, int[]> cubes() {
        Map<String, int[]> cubes = new HashMap<String, int[]>();
        for (int x = -3; x < 3; x++) {
            for (int y = -3; y < 3; y++) {
                for (int z = -3; z < 3; z++) {
                    int edges = edge(x) + edge(y) + edge(z);
                    put(cubes, x, y, z, edges >= 2 ? 15769632 : edges == 1 ? 16764992 : 16774320);
                }
            }
        }
        for (int axis = 0; axis < 3; axis++) {
            for (int sign = -1; sign <= 1; sign += 2) {
                if (axis == 2 && sign > 0) {
                    // The face is here.
                    continue;
                }
                for (int step = 1; step <= 2; step++) {
                    int out = sign > 0 ? 2 + step : -3 - step;
                    for (int a = -1; a <= 0; a++) {
                        for (int b = -1; b <= 0; b++) {
                            put(
                                cubes,
                                axis == 0 ? out : a,
                                axis == 1 ? out : axis == 0 ? a : b,
                                axis == 2 ? out : b,
                                step == 2 ? 16742938 : 16756784);
                        }
                    }
                }
            }
        }
        int[][] eyes = { { -2, 0 }, { -2, -1 }, { 1, 0 }, { 1, -1 } };
        for (int[] eye : eyes) {
            put(cubes, eye[0], eye[1], 2, 3807752);
        }
        put(cubes, -1, -2, 2, 12603408);
        put(cubes, 0, -2, 2, 12603408);
        put(cubes, -3, -1, 2, 16747114);
        put(cubes, 2, -1, 2, 16747114);
        return cubes;
    }

    private static int edge(int value) {
        return value == -3 || value == 2 ? 1 : 0;
    }

    private static String key(int x, int y, int z) {
        return x + "," + y + "," + z;
    }

    private static void put(Map<String, int[]> cubes, int x, int y, int z, int rgb) {
        cubes.put(key(x, y, z), new int[] { x, y, z, rgb });
    }

    private static List<int[]> build() {
        Map<String, int[]> cubes = cubes();
        List<int[]> faces = new ArrayList<int[]>();
        for (int[] cube : cubes.values()) {
            for (int side = 0; side < 6; side++) {
                int[] to = DIRECTIONS[side];
                if (!cubes.containsKey(key(cube[0] + to[0], cube[1] + to[1], cube[2] + to[2]))) {
                    faces.add(new int[] { cube[0], cube[1], cube[2], side, shade(cube[3], SHADE[side]) });
                }
            }
        }
        return faces;
    }

    private static int shade(int rgb, float factor) {
        return (int) ((rgb >> 16 & 255) * factor) << 16 | (int) ((rgb >> 8 & 255) * factor) << 8
            | (int) ((rgb & 255) * factor);
    }
}
