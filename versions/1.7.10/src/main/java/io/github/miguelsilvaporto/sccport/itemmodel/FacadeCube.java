/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Geometry of the stamped block cube drawn inside the facade item frame, from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX), client/FacadeItemRenderer.java: translate to
 * (0.34375, 0.34375, 0.3125) and scale 0.3125 of a block. Normalized to 0..1 model space.
 * See docs/research/item-models.md and licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.itemmodel;

/** Baked geometry of the stamped block cube of the facade item (six faces, block icon UVs). */
public final class FacadeCube {

    /** Same translation and size as the original FacadeItemRenderer.cube. */
    public static final float MIN_X = 0.34375F;
    public static final float MIN_Y = 0.34375F;
    public static final float MIN_Z = 0.3125F;
    public static final float SIZE = 0.3125F;
    public static final float MAX_X = MIN_X + SIZE;
    public static final float MAX_Y = MIN_Y + SIZE;
    public static final float MAX_Z = MIN_Z + SIZE;

    public static final int FACE_COUNT = 6;
    public static final int VERTICES_PER_FACE = 4;

    /** Directional face factor, in block side order down, up, north, south, west, east. */
    public static final float[] SHADE = { 0.5F, 1.0F, 0.8F, 0.8F, 0.6F, 0.6F };

    /** Face corners in block side order (down, up, north, south, west, east), Minecraft FaceInfo order. */
    private static final int[][][] CORNERS = { { { 0, 0, 1 }, { 0, 0, 0 }, { 1, 0, 0 }, { 1, 0, 1 } },
        { { 0, 1, 0 }, { 0, 1, 1 }, { 1, 1, 1 }, { 1, 1, 0 } }, { { 1, 1, 0 }, { 1, 0, 0 }, { 0, 0, 0 }, { 0, 1, 0 } },
        { { 0, 1, 1 }, { 0, 0, 1 }, { 1, 0, 1 }, { 1, 1, 1 } }, { { 0, 1, 0 }, { 0, 0, 0 }, { 0, 0, 1 }, { 0, 1, 1 } },
        { { 1, 1, 1 }, { 1, 0, 1 }, { 1, 0, 0 }, { 1, 1, 0 } } };

    private static final float[][] NORMALS = { { 0.0F, -1.0F, 0.0F }, { 0.0F, 1.0F, 0.0F }, { 0.0F, 0.0F, -1.0F },
        { 0.0F, 0.0F, 1.0F }, { -1.0F, 0.0F, 0.0F }, { 1.0F, 0.0F, 0.0F } };

    /** Normalized cube vertices: 6 faces x 4 corners x xyz. */
    public static final float[] POSITIONS;
    /** Normalized face normals: 6 faces x 4 corners x xyz. */
    public static final float[] NORMAL_VECTORS;
    /** Full-icon UVs (0..1): 6 faces x 4 corners x uv, same order as the block model faces. */
    public static final float[] UVS;

    static {
        int vertexCount = FACE_COUNT * VERTICES_PER_FACE;
        POSITIONS = new float[vertexCount * 3];
        NORMAL_VECTORS = new float[vertexCount * 3];
        UVS = new float[vertexCount * 2];
        for (int face = 0; face < FACE_COUNT; face++) {
            for (int corner = 0; corner < VERTICES_PER_FACE; corner++) {
                int vertex = face * VERTICES_PER_FACE + corner;
                int[] c = CORNERS[face][corner];
                POSITIONS[vertex * 3] = c[0] == 0 ? MIN_X : MAX_X;
                POSITIONS[vertex * 3 + 1] = c[1] == 0 ? MIN_Y : MAX_Y;
                POSITIONS[vertex * 3 + 2] = c[2] == 0 ? MIN_Z : MAX_Z;
                NORMAL_VECTORS[vertex * 3] = NORMALS[face][0];
                NORMAL_VECTORS[vertex * 3 + 1] = NORMALS[face][1];
                NORMAL_VECTORS[vertex * 3 + 2] = NORMALS[face][2];
                UVS[vertex * 2] = corner == 0 || corner == 1 ? 0.0F : 1.0F;
                UVS[vertex * 2 + 1] = corner == 0 || corner == 3 ? 0.0F : 1.0F;
            }
        }
    }

    private FacadeCube() {}
}
