/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Small oriented box helper used by the panel, wireless and monitor renderers; follows the
 * same north-model convention as CableRenderer (Super Cool Calculator 1.7.3 models, MIT,
 * XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraftforge.common.util.ForgeDirection;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public final class BlockModelRenderer {

    private static final float[] SHADE = { 0.5F, 1.0F, 0.8F, 0.8F, 0.6F, 0.6F };

    private BlockModelRenderer() {}

    /** Box in model pixels: x1, y1, z1, x2, y2, z2. */
    public static double[] box(double x1, double y1, double z1, double x2, double y2, double z2) {
        return new double[] { x1, y1, z1, x2, y2, z2 };
    }

    /** UV of a box whose faces have none of their own: the part of the texture the face covers. */
    public static double[][] defaultUvs(double[] box) {
        double x1 = box[0];
        double y1 = box[1];
        double z1 = box[2];
        double x2 = box[3];
        double y2 = box[4];
        double z2 = box[5];
        double[][] result = { { x1, 16.0D - z2, x2, 16.0D - z1 }, { x1, z1, x2, z2 },
            { 16.0D - x2, 16.0D - y2, 16.0D - x1, 16.0D - y1 }, { x1, 16.0D - y2, x2, 16.0D - y1 },
            { z1, 16.0D - y2, z2, 16.0D - y1 }, { 16.0D - z2, 16.0D - y2, 16.0D - z1, 16.0D - y1 } };
        for (double[] face : result) {
            keepInside(face, 0);
            keepInside(face, 1);
        }
        return result;
    }

    /** Boxes may leave the block, their texture must not run into the neighbour on the atlas. */
    private static void keepInside(double[] face, int from) {
        double shift = face[from + 2] > 16.0D ? 16.0D - face[from + 2] : face[from] < 0.0D ? -face[from] : 0.0D;
        face[from] += shift;
        face[from + 2] += shift;
    }

    /** UV pairs in model pixels: {u1,v1,u2,v2} per face, null for no face. */
    public static double[][] uvs(double[]... faces) {
        return faces;
    }

    public static void drawBox(Tessellator tessellator, double offsetX, double offsetY, double offsetZ, double[] box,
        double[][] uv, IIcon[] icons, int facing, boolean shaded) {
        drawBox(tessellator, offsetX, offsetY, offsetZ, box, uv, icons, facing, shaded, -1);
    }

    public static void drawBox(Tessellator tessellator, double offsetX, double offsetY, double offsetZ, double[] box,
        double[][] uv, IIcon[] icons, int facing, boolean shaded, int brightness) {
        double x1 = box[0] / 16.0D;
        double y1 = box[1] / 16.0D;
        double z1 = box[2] / 16.0D;
        double x2 = box[3] / 16.0D;
        double y2 = box[4] / 16.0D;
        double z2 = box[5] / 16.0D;
        double[][][] corners = { { { x1, y1, z2 }, { x1, y1, z1 }, { x2, y1, z1 }, { x2, y1, z2 } },
            { { x1, y2, z1 }, { x1, y2, z2 }, { x2, y2, z2 }, { x2, y2, z1 } },
            { { x2, y2, z1 }, { x2, y1, z1 }, { x1, y1, z1 }, { x1, y2, z1 } },
            { { x1, y2, z2 }, { x1, y1, z2 }, { x2, y1, z2 }, { x2, y2, z2 } },
            { { x1, y2, z1 }, { x1, y1, z1 }, { x1, y1, z2 }, { x1, y2, z2 } },
            { { x2, y2, z2 }, { x2, y1, z2 }, { x2, y1, z1 }, { x2, y2, z1 } } };
        if (brightness >= 0) {
            tessellator.setBrightness(brightness);
        }
        for (int side = 0; side < 6; side++) {
            if (uv == null || side >= uv.length
                || uv[side] == null
                || icons == null
                || side >= icons.length
                || icons[side] == null) {
                continue;
            }
            ForgeDirection normal = turned(ForgeDirection.getOrientation(side), facing);
            tessellator.setNormal(normal.offsetX, normal.offsetY, normal.offsetZ);
            float shade = shaded ? SHADE[normal.ordinal()] : 1.0F;
            tessellator.setColorOpaque_F(shade, shade, shade);
            double[] f = uv[side];
            double[] cornerU = { f[0], f[0], f[2], f[2] };
            double[] cornerV = { f[1], f[3], f[3], f[1] };
            IIcon icon = icons[side];
            for (int corner = 0; corner < 4; corner++) {
                double[] point = turn(corners[side][corner], facing);
                tessellator.addVertexWithUV(
                    offsetX + point[0],
                    offsetY + point[1],
                    offsetZ + point[2],
                    icon.getInterpolatedU(cornerU[corner]),
                    icon.getInterpolatedV(cornerV[corner]));
            }
        }
    }

    public static double[] turn(double[] p, int facing) {
        switch (facing) {
            case 0:
                return new double[] { p[0], p[2], 1.0D - p[1] };
            case 1:
                return new double[] { p[0], 1.0D - p[2], p[1] };
            case 3:
                return new double[] { 1.0D - p[0], p[1], 1.0D - p[2] };
            case 4:
                return new double[] { p[2], p[1], 1.0D - p[0] };
            case 5:
                return new double[] { 1.0D - p[2], p[1], p[0] };
            default:
                return p;
        }
    }

    public static ForgeDirection turned(ForgeDirection direction, int facing) {
        double[] tip = turn(
            new double[] { 0.5D + direction.offsetX * 0.5D, 0.5D + direction.offsetY * 0.5D,
                0.5D + direction.offsetZ * 0.5D },
            facing);
        for (ForgeDirection candidate : ForgeDirection.VALID_DIRECTIONS) {
            if (candidate.offsetX == (int) Math.round(tip[0] * 2.0D - 1.0D)
                && candidate.offsetY == (int) Math.round(tip[1] * 2.0D - 1.0D)
                && candidate.offsetZ == (int) Math.round(tip[2] * 2.0D - 1.0D)) {
                return candidate;
            }
        }
        return direction;
    }
}
