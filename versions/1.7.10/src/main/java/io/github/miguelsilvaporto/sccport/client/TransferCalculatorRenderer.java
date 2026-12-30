/*
 * Shape and texture mapping taken from the Super Cool Calculator 1.7.3 Transfer Calculator
 * model assets/scc/models/block/transfer_calculator*.json by XxRonaldxX (MIT).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.block.BlockTransferCalculator;
import io.github.miguelsilvaporto.sccport.block.BlockWallTransferCalculator;

/** Draws the full Transfer Calculator with the real 1.7.3 model and its active textures. */
@SideOnly(Side.CLIENT)
public final class TransferCalculatorRenderer implements ISimpleBlockRenderingHandler {

    private static final int FRONT = 0;
    private static final int BACK = 1;
    private static final int SIDE_LEFT = 2;
    private static final int SIDE_RIGHT = 3;
    private static final int TOP = 4;
    private static final int BOTTOM = 5;

    private static final int DOWN = 0;
    private static final int UP = 1;
    private static final int NORTH = 2;
    private static final int SOUTH = 3;
    private static final int WEST = 4;
    private static final int EAST = 5;

    /** Boxes in model pixels: minX, minY, minZ, maxX, maxY, maxZ. */
    private static final float[][] BOXES = { { 0, 0, 2, 16, 14, 14 }, { 0, 0, 0, 16, 3, 2 }, { 0, 13, 0, 16, 16, 2 },
        { 0, 3, 0, 3, 13, 2 }, { 13, 3, 0, 16, 13, 2 }, { 0, 0, 14, 16, 4, 16 }, { 0, 12, 14, 16, 16, 16 },
        { 0, 4, 14, 4, 12, 16 }, { 12, 4, 14, 16, 12, 16 }, { 0, 14, 0, 16, 16, 6 }, { 0, 14, 11, 16, 16, 16 },
        { 0, 14, 6, 5, 16, 11 }, { 11, 14, 6, 16, 16, 11 } };

    /** The wall model's single 12x12x1.8 plate, in the original JSON's model pixels. */
    private static final float[][] WALL_BOXES = { { 2, 2, 0.2F, 14, 14, 2 } };

    private static final class Face {

        private final int texture;
        private final float[] uv;
        private final boolean fullbright;

        private Face(int texture, float[] uv, boolean fullbright) {
            this.texture = texture;
            this.uv = uv;
            this.fullbright = fullbright;
        }
    }

    private static final Face[][] FACES = buildFaces();
    private static final Face[][] WALL_FACES = buildWallFaces();

    private final int renderId;

    public TransferCalculatorRenderer(int renderId) {
        this.renderId = renderId;
    }

    @Override
    public int getRenderId() {
        return renderId;
    }

    @Override
    public boolean shouldRender3DInInventory(int modelId) {
        return true;
    }

    @Override
    public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
        if (!(block instanceof BlockTransferCalculator)) {
            return;
        }
        GL11.glPushMatrix();
        GL11.glRotatef(90.0F, 0.0F, 1.0F, 0.0F);
        GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
        Tessellator tessellator = Tessellator.instance;
        boolean wall = block instanceof BlockWallTransferCalculator;
        tessellator.startDrawingQuads();
        drawModel(
            tessellator,
            0.0D,
            0.0D,
            0.0D,
            BlockTransferCalculator.facingOf(metadata),
            BlockTransferCalculator.isActive(metadata),
            (BlockTransferCalculator) block,
            0xF000F0,
            false,
            wall ? WALL_BOXES : BOXES,
            wall ? WALL_FACES : FACES);
        tessellator.draw();
        GL11.glPopMatrix();
    }

    @Override
    public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId,
        RenderBlocks renderer) {
        if (!(block instanceof BlockTransferCalculator)) {
            return false;
        }
        int metadata = world.getBlockMetadata(x, y, z);
        int brightness = block.getMixedBrightnessForBlock(world, x, y, z);
        boolean wall = block instanceof BlockWallTransferCalculator;
        drawModel(
            Tessellator.instance,
            x,
            y,
            z,
            BlockTransferCalculator.facingOf(metadata),
            BlockTransferCalculator.isActive(metadata),
            (BlockTransferCalculator) block,
            brightness,
            true,
            wall ? WALL_BOXES : BOXES,
            wall ? WALL_FACES : FACES);
        CableWireRenderer.draw(world, x, y, z, block, metadata, Tessellator.instance, true, brightness);
        return true;
    }

    private static void drawModel(Tessellator tessellator, double originX, double originY, double originZ, int facing,
        boolean active, BlockTransferCalculator block, int brightness, boolean shaded, float[][] boxes,
        Face[][] faces) {
        double scale = 1.0D / 16.0D;
        IIcon override = null;
        for (int boxIndex = 0; boxIndex < boxes.length; boxIndex++) {
            float[] box = boxes[boxIndex];
            for (int direction = 0; direction < 6; direction++) {
                Face face = faces[boxIndex][direction];
                IIcon icon = override != null ? override : block.modelIcon(face.texture, active);
                if (icon == null) {
                    continue;
                }
                float nx;
                float ny;
                float nz;
                switch (direction) {
                    case DOWN:
                        nx = 0.0F;
                        ny = -1.0F;
                        nz = 0.0F;
                        break;
                    case UP:
                        nx = 0.0F;
                        ny = 1.0F;
                        nz = 0.0F;
                        break;
                    case NORTH:
                        nx = 0.0F;
                        ny = 0.0F;
                        nz = -1.0F;
                        break;
                    case SOUTH:
                        nx = 0.0F;
                        ny = 0.0F;
                        nz = 1.0F;
                        break;
                    case WEST:
                        nx = -1.0F;
                        ny = 0.0F;
                        nz = 0.0F;
                        break;
                    default:
                        nx = 1.0F;
                        ny = 0.0F;
                        nz = 0.0F;
                        break;
                }
                float[] normal = rotateNormal(nx, ny, nz, facing);
                tessellator.setNormal(normal[0], normal[1], normal[2]);
                tessellator.setBrightness(face.fullbright ? 0xF000F0 : brightness);
                float shade = 1.0F;
                if (shaded) {
                    if (normal[1] > 0.5F) {
                        shade = 1.0F;
                    } else if (normal[1] < -0.5F) {
                        shade = 0.5F;
                    } else if (Math.abs(normal[2]) > 0.5F) {
                        shade = 0.8F;
                    } else {
                        shade = 0.6F;
                    }
                }
                tessellator.setColorOpaque_F(shade, shade, shade);
                addFace(tessellator, icon, face, box, direction, facing, originX, originY, originZ, scale);
            }
        }
    }

    private static void addFace(Tessellator tessellator, IIcon icon, Face face, float[] box, int direction, int facing,
        double originX, double originY, double originZ, double scale) {
        float x1 = box[0];
        float y1 = box[1];
        float z1 = box[2];
        float x2 = box[3];
        float y2 = box[4];
        float z2 = box[5];
        switch (direction) {
            case DOWN:
                vertex(tessellator, icon, face, box, direction, x1, y1, z2, facing, originX, originY, originZ, scale);
                vertex(tessellator, icon, face, box, direction, x1, y1, z1, facing, originX, originY, originZ, scale);
                vertex(tessellator, icon, face, box, direction, x2, y1, z1, facing, originX, originY, originZ, scale);
                vertex(tessellator, icon, face, box, direction, x2, y1, z2, facing, originX, originY, originZ, scale);
                break;
            case UP:
                vertex(tessellator, icon, face, box, direction, x2, y2, z2, facing, originX, originY, originZ, scale);
                vertex(tessellator, icon, face, box, direction, x2, y2, z1, facing, originX, originY, originZ, scale);
                vertex(tessellator, icon, face, box, direction, x1, y2, z1, facing, originX, originY, originZ, scale);
                vertex(tessellator, icon, face, box, direction, x1, y2, z2, facing, originX, originY, originZ, scale);
                break;
            case NORTH:
                vertex(tessellator, icon, face, box, direction, x1, y2, z1, facing, originX, originY, originZ, scale);
                vertex(tessellator, icon, face, box, direction, x2, y2, z1, facing, originX, originY, originZ, scale);
                vertex(tessellator, icon, face, box, direction, x2, y1, z1, facing, originX, originY, originZ, scale);
                vertex(tessellator, icon, face, box, direction, x1, y1, z1, facing, originX, originY, originZ, scale);
                break;
            case SOUTH:
                vertex(tessellator, icon, face, box, direction, x1, y2, z2, facing, originX, originY, originZ, scale);
                vertex(tessellator, icon, face, box, direction, x1, y1, z2, facing, originX, originY, originZ, scale);
                vertex(tessellator, icon, face, box, direction, x2, y1, z2, facing, originX, originY, originZ, scale);
                vertex(tessellator, icon, face, box, direction, x2, y2, z2, facing, originX, originY, originZ, scale);
                break;
            case WEST:
                vertex(tessellator, icon, face, box, direction, x1, y2, z2, facing, originX, originY, originZ, scale);
                vertex(tessellator, icon, face, box, direction, x1, y2, z1, facing, originX, originY, originZ, scale);
                vertex(tessellator, icon, face, box, direction, x1, y1, z1, facing, originX, originY, originZ, scale);
                vertex(tessellator, icon, face, box, direction, x1, y1, z2, facing, originX, originY, originZ, scale);
                break;
            default:
                vertex(tessellator, icon, face, box, direction, x2, y1, z2, facing, originX, originY, originZ, scale);
                vertex(tessellator, icon, face, box, direction, x2, y1, z1, facing, originX, originY, originZ, scale);
                vertex(tessellator, icon, face, box, direction, x2, y2, z1, facing, originX, originY, originZ, scale);
                vertex(tessellator, icon, face, box, direction, x2, y2, z2, facing, originX, originY, originZ, scale);
                break;
        }
    }

    private static void vertex(Tessellator tessellator, IIcon icon, Face face, float[] box, int direction, float modelX,
        float modelY, float modelZ, int facing, double originX, double originY, double originZ, double scale) {
        float[] uv = face.uv;
        float x1 = box[0];
        float y1 = box[1];
        float z1 = box[2];
        float x2 = box[3];
        float y2 = box[4];
        float z2 = box[5];
        float tx = x2 == x1 ? 0.0F : (modelX - x1) / (x2 - x1);
        float ty = y2 == y1 ? 0.0F : (modelY - y1) / (y2 - y1);
        float tz = z2 == z1 ? 0.0F : (modelZ - z1) / (z2 - z1);
        float u;
        float v;
        switch (direction) {
            case DOWN:
                u = uv[0] + (uv[2] - uv[0]) * tx;
                v = uv[1] + (uv[3] - uv[1]) * (1.0F - tz);
                break;
            case UP:
                u = uv[0] + (uv[2] - uv[0]) * tx;
                v = uv[1] + (uv[3] - uv[1]) * tz;
                break;
            case NORTH:
                u = uv[2] + (uv[0] - uv[2]) * tx;
                v = uv[1] + (uv[3] - uv[1]) * (1.0F - ty);
                break;
            case SOUTH:
                u = uv[0] + (uv[2] - uv[0]) * tx;
                v = uv[1] + (uv[3] - uv[1]) * (1.0F - ty);
                break;
            case WEST:
                u = uv[0] + (uv[2] - uv[0]) * tz;
                v = uv[1] + (uv[3] - uv[1]) * (1.0F - ty);
                break;
            default:
                u = uv[2] + (uv[0] - uv[2]) * tz;
                v = uv[1] + (uv[3] - uv[1]) * (1.0F - ty);
                break;
        }
        float[] point = rotatePoint(modelX, modelY, modelZ, facing);
        double worldX = originX + point[0] * scale;
        double worldY = originY + point[1] * scale;
        double worldZ = originZ + point[2] * scale;
        tessellator.addVertexWithUV(worldX, worldY, worldZ, icon.getInterpolatedU(u), icon.getInterpolatedV(v));
    }

    private static float[] rotatePoint(float x, float y, float z, int facing) {
        switch (facing) {
            case 0:
                return new float[] { x, z, 16.0F - y };
            case 1:
                return new float[] { x, 16.0F - z, y };
            case 3:
                return new float[] { 16.0F - x, y, 16.0F - z };
            case 4:
                return new float[] { z, y, 16.0F - x };
            case 5:
                return new float[] { 16.0F - z, y, x };
            default:
                return new float[] { x, y, z };
        }
    }

    private static float[] rotateNormal(float x, float y, float z, int facing) {
        switch (facing) {
            case 0:
                return new float[] { x, z, -y };
            case 1:
                return new float[] { x, -z, y };
            case 3:
                return new float[] { -x, y, -z };
            case 4:
                return new float[] { z, y, -x };
            case 5:
                return new float[] { -z, y, x };
            default:
                return new float[] { x, y, z };
        }
    }

    private static Face[][] buildFaces() {
        int[] defaults = new int[6];
        defaults[DOWN] = BOTTOM;
        defaults[UP] = TOP;
        defaults[NORTH] = FRONT;
        defaults[SOUTH] = BACK;
        defaults[WEST] = SIDE_LEFT;
        defaults[EAST] = SIDE_RIGHT;
        Face[][] faces = new Face[BOXES.length][6];
        for (int box = 0; box < BOXES.length; box++) {
            for (int direction = 0; direction < 6; direction++) {
                faces[box][direction] = new Face(defaults[direction], defaultUv(BOXES[box], direction), false);
            }
        }
        faces[0][NORTH] = new Face(FRONT, defaultUv(BOXES[0], NORTH), true);
        faces[0][SOUTH] = new Face(BACK, defaultUv(BOXES[0], SOUTH), true);
        faces[0][UP] = new Face(TOP, defaultUv(BOXES[0], UP), true);
        faces[1][UP] = new Face(FRONT, new float[] { 11, 13, 12, 14 }, false);
        faces[2][DOWN] = new Face(FRONT, new float[] { 11, 2, 12, 3 }, false);
        faces[3][EAST] = new Face(FRONT, new float[] { 13, 12, 14, 13 }, false);
        faces[4][WEST] = new Face(FRONT, new float[] { 2, 12, 3, 13 }, false);
        faces[5][UP] = new Face(BACK, new float[] { 4, 12, 5, 13 }, false);
        faces[6][DOWN] = new Face(BACK, new float[] { 4, 3, 5, 4 }, false);
        faces[7][EAST] = new Face(BACK, new float[] { 3, 11, 4, 12 }, false);
        faces[8][WEST] = new Face(BACK, new float[] { 12, 11, 13, 12 }, false);
        faces[9][SOUTH] = new Face(TOP, new float[] { 8, 5, 9, 6 }, false);
        faces[10][NORTH] = new Face(TOP, new float[] { 8, 11, 9, 12 }, false);
        faces[11][EAST] = new Face(TOP, new float[] { 4, 6, 5, 7 }, false);
        faces[12][WEST] = new Face(TOP, new float[] { 11, 6, 12, 7 }, false);
        return faces;
    }

    private static Face[][] buildWallFaces() {
        Face[][] faces = new Face[WALL_BOXES.length][6];
        faces[0][DOWN] = new Face(BOTTOM, new float[] { 2, 14, 14, 16 }, false);
        faces[0][UP] = new Face(TOP, new float[] { 2, 0, 14, 2 }, false);
        faces[0][NORTH] = new Face(FRONT, new float[] { 0, 0, 16, 16 }, false);
        faces[0][SOUTH] = new Face(BACK, new float[] { 0, 0, 16, 16 }, false);
        faces[0][WEST] = new Face(SIDE_LEFT, new float[] { 0, 2, 2, 14 }, false);
        faces[0][EAST] = new Face(SIDE_RIGHT, new float[] { 14, 2, 16, 14 }, false);
        return faces;
    }

    private static float[] defaultUv(float[] box, int direction) {
        float x1 = box[0];
        float y1 = box[1];
        float z1 = box[2];
        float x2 = box[3];
        float y2 = box[4];
        float z2 = box[5];
        switch (direction) {
            case DOWN:
                return new float[] { x1, 16.0F - z2, x2, 16.0F - z1 };
            case UP:
                return new float[] { x1, z1, x2, z2 };
            case NORTH:
                return new float[] { 16.0F - x2, 16.0F - y2, 16.0F - x1, 16.0F - y1 };
            case SOUTH:
                return new float[] { x1, 16.0F - y2, x2, 16.0F - y1 };
            case WEST:
                return new float[] { z1, 16.0F - y2, z2, 16.0F - y1 };
            default:
                return new float[] { 16.0F - z2, 16.0F - y2, 16.0F - z1, 16.0F - y1 };
        }
    }
}
