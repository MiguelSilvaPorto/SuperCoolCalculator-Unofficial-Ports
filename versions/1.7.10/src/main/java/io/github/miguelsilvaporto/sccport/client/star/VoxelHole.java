/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Voxel singularity adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file de/scc/calculator/client/star/VoxelHole.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client.star;

import java.util.Random;

import net.minecraft.client.renderer.Tessellator;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * The voxel singularity of the Singularity Star Quarry. Geometry is generated once with the
 * original seed 1337 and drawn with the current OpenGL matrix (the caller has translated to the
 * tile, so positions passed to draw are block-local). No per-frame allocations.
 */
@SideOnly(Side.CLIENT)
public final class VoxelHole {

    private static final float CORE_VOXEL = 0.13F;
    private static final int CORE_R = 5;
    private static final float TILT_X = 0.44F;
    private static final float TILT_Z = 0.16F;
    private static final int[] DISK = { 16774880, 16769162, 16757575, 16747050, 15753758, 14173724, 11022360 };
    private static final int[] CORE = { 722962, 1051418, 460044, 1314082 };
    private static final float[] SHADE = { 0.8F, 0.8F, 1.0F, 0.55F, 0.68F, 0.68F };
    private static final float[] UV = { 0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F, 1.0F, 0.0F };

    private static boolean built;
    private static Mesh coreMesh;
    private static RingMesh[] disk;
    private static RingMesh photonA;
    private static RingMesh photonB;

    private VoxelHole() {}

    public static void draw(double x, double y, double z, double time, float life, float scale) {
        build();
        float bright = 0.35F + 0.65F * clamp01(life);
        int previousTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(true);
        GL11.glTranslatef((float) x, (float) y, (float) z);
        GL11.glScalef(scale, scale, scale);
        StarFx.bind(StarFx.VOXEL);

        GL11.glPushMatrix();
        GL11.glRotatef((float) Math.toDegrees(time * 0.004D), 0.0F, 1.0F, 0.0F);
        drawMesh(coreMesh, bright);
        GL11.glPopMatrix();

        GL11.glPushMatrix();
        GL11.glRotatef((float) Math.toDegrees(TILT_Z), 0.0F, 0.0F, 1.0F);
        GL11.glRotatef((float) Math.toDegrees(TILT_X), 1.0F, 0.0F, 0.0F);
        for (int i = 0; i < disk.length; i++) {
            float pulse = 0.88F + 0.12F * (float) Math.sin(time * Math.PI * 2.0D / (60 + i * 9) + i * 1.7D);
            drawRing(disk[i], time, bright * pulse, 1.35F);
        }
        drawRing(photonA, time, bright, 1.2F);
        GL11.glRotatef(90.0F, 1.0F, 0.0F, 0.0F);
        drawRing(photonB, time, bright, 1.2F);
        GL11.glPopMatrix();

        StarFx.beginGlow();
        StarFx.bind(StarFx.GLOW);
        GL11.glDepthMask(false);
        float pulse = 0.9F + 0.1F * (float) Math.sin(time * 0.07D);
        StarFx.billboard(0.0D, 0.0D, 0.0D, 2.9F * pulse, 16751168, 0.3F * bright, 0.0F);
        StarFx.billboard(0.0D, 0.0D, 0.0D, 3.9F, 11562239, 0.22F * bright, 0.0F);

        GL11.glPopMatrix();
        GL11.glPopAttrib();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, previousTexture);
    }

    private static float clamp01(float value) {
        return Math.max(0.0F, Math.min(1.0F, value));
    }

    private static void build() {
        if (built) {
            return;
        }
        built = true;
        Random random = new Random(1337L);
        int size = 11;
        boolean[] filled = new boolean[size * size * size];
        double radiusSq = 29.7025D;
        for (int a = -CORE_R; a <= CORE_R; a++) {
            for (int b = -CORE_R; b <= CORE_R; b++) {
                for (int c = -CORE_R; c <= CORE_R; c++) {
                    filled[idx(a, b, c)] = a * a + b * b + c * c <= radiusSq;
                }
            }
        }
        int[][] directions = { { 1, 0, 0 }, { -1, 0, 0 }, { 0, 1, 0 }, { 0, -1, 0 }, { 0, 0, 1 }, { 0, 0, -1 } };
        Builder coreBuilder = new Builder();
        for (int a = -CORE_R; a <= CORE_R; a++) {
            for (int b = -CORE_R; b <= CORE_R; b++) {
                for (int c = -CORE_R; c <= CORE_R; c++) {
                    if (!filled[idx(a, b, c)]) {
                        continue;
                    }
                    int colour = CORE[random.nextInt(CORE.length)];
                    for (int dir = 0; dir < 6; dir++) {
                        int na = a + directions[dir][0];
                        int nb = b + directions[dir][1];
                        int nc = c + directions[dir][2];
                        boolean inside = Math.abs(na) <= CORE_R && Math.abs(nb) <= CORE_R
                            && Math.abs(nc) <= CORE_R
                            && filled[idx(na, nb, nc)];
                        if (!inside) {
                            float cx = a * CORE_VOXEL;
                            float cy = b * CORE_VOXEL;
                            float cz = c * CORE_VOXEL;
                            float half = 0.065F;
                            switch (dir) {
                                case 0:
                                    face(
                                        coreBuilder,
                                        cx + half,
                                        cy,
                                        cz,
                                        0.0F,
                                        half,
                                        0.0F,
                                        0.0F,
                                        0.0F,
                                        half,
                                        1.0F,
                                        0.0F,
                                        0.0F,
                                        colour,
                                        SHADE[0]);
                                    break;
                                case 1:
                                    face(
                                        coreBuilder,
                                        cx - half,
                                        cy,
                                        cz,
                                        0.0F,
                                        half,
                                        0.0F,
                                        0.0F,
                                        0.0F,
                                        half,
                                        -1.0F,
                                        0.0F,
                                        0.0F,
                                        colour,
                                        SHADE[1]);
                                    break;
                                case 2:
                                    face(
                                        coreBuilder,
                                        cx,
                                        cy + half,
                                        cz,
                                        half,
                                        0.0F,
                                        0.0F,
                                        0.0F,
                                        0.0F,
                                        half,
                                        0.0F,
                                        1.0F,
                                        0.0F,
                                        colour,
                                        SHADE[2]);
                                    break;
                                case 3:
                                    face(
                                        coreBuilder,
                                        cx,
                                        cy - half,
                                        cz,
                                        half,
                                        0.0F,
                                        0.0F,
                                        0.0F,
                                        0.0F,
                                        half,
                                        0.0F,
                                        -1.0F,
                                        0.0F,
                                        colour,
                                        SHADE[3]);
                                    break;
                                case 4:
                                    face(
                                        coreBuilder,
                                        cx,
                                        cy,
                                        cz + half,
                                        half,
                                        0.0F,
                                        0.0F,
                                        0.0F,
                                        half,
                                        0.0F,
                                        0.0F,
                                        0.0F,
                                        1.0F,
                                        colour,
                                        SHADE[4]);
                                    break;
                                default:
                                    face(
                                        coreBuilder,
                                        cx,
                                        cy,
                                        cz - half,
                                        half,
                                        0.0F,
                                        0.0F,
                                        0.0F,
                                        half,
                                        0.0F,
                                        0.0F,
                                        0.0F,
                                        -1.0F,
                                        colour,
                                        SHADE[5]);
                                    break;
                            }
                        }
                    }
                }
            }
        }
        coreMesh = coreBuilder.toMesh();

        int ringCount = 7;
        disk = new RingMesh[ringCount];
        for (int ring = 0; ring < ringCount; ring++) {
            float radius = 1.05F + ring * 0.2F;
            float voxel = 0.13F + ring * 0.008F;
            float speed = (float) (0.06981317007977318D * Math.pow(radius / 1.05D, -1.5D));
            int count = (int) Math.round(Math.PI * 2.0D * radius / (voxel * 1.45D));
            Builder builder = new Builder();
            for (int i = 0; i < count; i++) {
                if (random.nextFloat() < 0.18F) {
                    continue;
                }
                float angle = (float) (Math.PI * 2.0D * (i + random.nextFloat() * 0.3F) / count);
                float lift = (random.nextInt(5) - 2) * 0.25F * voxel;
                int colourIndex = Math.max(0, Math.min(DISK.length - 1, ring + random.nextInt(3) - 1));
                int colour = random.nextFloat() < 0.06F ? 16777215 : DISK[colourIndex];
                addRingVoxel(builder, radius, voxel, angle, lift, colour, 1.35F);
                if (ring < 5 && random.nextFloat() < 0.14F) {
                    float extraLift = lift + voxel * (random.nextBoolean() ? 1.0F : -1.0F);
                    int extraColour = DISK[Math.min(DISK.length - 1, colourIndex + 1)];
                    addRingVoxel(builder, radius, voxel, angle, extraLift, extraColour, 1.35F);
                }
            }
            disk[ring] = new RingMesh(builder.toMesh(), speed);
        }
        photonA = buildPhoton(random, 0.86F, 0.055F, 0.11F, 16774096);
        photonB = buildPhoton(random, 0.93F, 0.05F, -0.05F, 15390975);
    }

    private static RingMesh buildPhoton(Random random, float radius, float voxel, float speed, int baseColour) {
        int count = (int) Math.round(Math.PI * 2.0D * radius / (voxel * 1.6D));
        Builder builder = new Builder();
        for (int i = 0; i < count; i++) {
            if (random.nextFloat() < 0.1F) {
                continue;
            }
            float angle = (float) (Math.PI * 2.0D * i / count);
            int colour = random.nextFloat() < 0.2F ? 16777215 : baseColour;
            addRingVoxel(builder, radius, voxel, angle, 0.0F, colour, 1.2F);
        }
        return new RingMesh(builder.toMesh(), speed);
    }

    private static void addRingVoxel(Builder builder, float radius, float voxel, float angle, float lift, int colour,
        float thickness) {
        float half = voxel / 2.0F;
        float cos = (float) Math.cos(angle);
        float sin = (float) Math.sin(angle);
        float px = cos * radius;
        float pz = sin * radius;
        float ax = cos * half;
        float az = sin * half;
        float bx = -sin * half * thickness;
        float bz = cos * half * thickness;
        face(builder, px, lift + half, pz, ax, 0.0F, az, bx, 0.0F, bz, 0.0F, 1.0F, 0.0F, colour, 1.0F);
        face(builder, px, lift - half, pz, ax, 0.0F, az, bx, 0.0F, bz, 0.0F, -1.0F, 0.0F, colour, 0.55F);
        face(builder, px + ax, lift, pz + az, 0.0F, half, 0.0F, bx, 0.0F, bz, cos, 0.0F, sin, colour, 0.8F);
        face(builder, px - ax, lift, pz - az, 0.0F, half, 0.0F, bx, 0.0F, bz, -cos, 0.0F, -sin, colour, 0.8F);
        face(builder, px + bx, lift, pz + bz, ax, 0.0F, az, 0.0F, half, 0.0F, -sin, 0.0F, cos, colour, 0.68F);
        face(builder, px - bx, lift, pz - bz, ax, 0.0F, az, 0.0F, half, 0.0F, sin, 0.0F, -cos, colour, 0.68F);
    }

    private static void face(Builder builder, float x, float y, float z, float ax, float ay, float az, float bx,
        float by, float bz, float nx, float ny, float nz, int colour, float shadeFactor) {
        float crossX = ay * bz - az * by;
        float crossY = az * bx - ax * bz;
        float crossZ = ax * by - ay * bx;
        if (crossX * nx + crossY * ny + crossZ * nz < 0.0F) {
            bx = -bx;
            by = -by;
            bz = -bz;
        }
        builder.quad(
            x - ax - bx,
            y - ay - by,
            z - az - bz,
            x - ax + bx,
            y - ay + by,
            z - az + bz,
            x + ax + bx,
            y + ay + by,
            z + az + bz,
            x + ax - bx,
            y + ay - by,
            z + az - bz,
            colour,
            shadeFactor);
    }

    private static int idx(int a, int b, int c) {
        return ((a + 5) * 11 + b + 5) * 11 + c + 5;
    }

    private static void drawMesh(Mesh mesh, float bright) {
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        tessellator.setBrightness(0xF000F0);
        for (int q = 0; q < mesh.count; q++) {
            int shaded = shade(mesh.colour[q], mesh.shade[q] * bright);
            float red = (shaded >> 16 & 0xFF) / 255.0F;
            float green = (shaded >> 8 & 0xFF) / 255.0F;
            float blue = (shaded & 0xFF) / 255.0F;
            int base = q * 12;
            for (int corner = 0; corner < 4; corner++) {
                tessellator.setColorRGBA_F(red, green, blue, 1.0F);
                tessellator.addVertexWithUV(
                    mesh.xyz[base + corner * 3],
                    mesh.xyz[base + corner * 3 + 1],
                    mesh.xyz[base + corner * 3 + 2],
                    UV[corner * 2],
                    UV[corner * 2 + 1]);
            }
        }
        tessellator.draw();
    }

    private static void drawRing(RingMesh ring, double time, float bright, float thickness) {
        double turns = time * ring.speed;
        float phase = (float) (turns - Math.floor(turns / (Math.PI * 2.0D)) * Math.PI * 2.0D);
        GL11.glPushMatrix();
        GL11.glRotatef((float) Math.toDegrees(-phase), 0.0F, 1.0F, 0.0F);
        drawMesh(ring.mesh, bright);
        GL11.glPopMatrix();
    }

    private static int shade(int rgb, float factor) {
        int red = Math.min(255, Math.round((rgb >> 16 & 0xFF) * factor));
        int green = Math.min(255, Math.round((rgb >> 8 & 0xFF) * factor));
        int blue = Math.min(255, Math.round((rgb & 0xFF) * factor));
        return red << 16 | green << 8 | blue;
    }

    private static final class RingMesh {

        final Mesh mesh;
        final float speed;

        RingMesh(Mesh mesh, float speed) {
            this.mesh = mesh;
            this.speed = speed;
        }
    }

    private static final class Mesh {

        final float[] xyz;
        final int[] colour;
        final float[] shade;
        final int count;

        Mesh(float[] xyz, int[] colour, float[] shade, int count) {
            this.xyz = xyz;
            this.colour = colour;
            this.shade = shade;
            this.count = count;
        }
    }

    private static final class Builder {

        private float[] xyz = new float[64 * 12];
        private int[] colour = new int[64];
        private float[] shade = new float[64];
        private int count;

        void quad(float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3, float z3, float x4,
            float y4, float z4, int rgb, float shadeFactor) {
            if (count == colour.length) {
                int next = count * 2;
                float[] newXyz = new float[next * 12];
                System.arraycopy(xyz, 0, newXyz, 0, count * 12);
                xyz = newXyz;
                int[] newColour = new int[next];
                System.arraycopy(colour, 0, newColour, 0, count);
                colour = newColour;
                float[] newShade = new float[next];
                System.arraycopy(shade, 0, newShade, 0, count);
                shade = newShade;
            }
            int base = count * 12;
            xyz[base] = x1;
            xyz[base + 1] = y1;
            xyz[base + 2] = z1;
            xyz[base + 3] = x2;
            xyz[base + 4] = y2;
            xyz[base + 5] = z2;
            xyz[base + 6] = x3;
            xyz[base + 7] = y3;
            xyz[base + 8] = z3;
            xyz[base + 9] = x4;
            xyz[base + 10] = y4;
            xyz[base + 11] = z4;
            colour[count] = rgb;
            shade[count] = shadeFactor;
            count++;
        }

        Mesh toMesh() {
            return new Mesh(xyz, colour, shade, count);
        }
    }
}
