/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Shape and texture mapping taken from the Super Cool Calculator 1.7.3 terminal model
 * assets/scc/models/block/terminal.json by XxRonaldxX (MIT).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.common.util.ForgeDirection;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.block.BlockStorageTerminal;
import io.github.miguelsilvaporto.sccport.terminal.BlockCraftingTerminal;

/** Renders the terminal block with the real 1.7.3 model shape in the world and in the inventory. */
@SideOnly(Side.CLIENT)
public final class TerminalBlockRenderer implements ISimpleBlockRenderingHandler {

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
    private static final int[] HORIZONTAL = { NORTH, EAST, SOUTH, WEST };

    /** Boxes in model pixels: minX, minY, minZ, maxX, maxY, maxZ. */
    private static final float[][] BOXES = { { 0, 0, 2, 16, 14, 14 }, { 0, 0, 0, 16, 3, 2 }, { 0, 13, 0, 16, 16, 2 },
        { 0, 3, 0, 3, 13, 2 }, { 13, 3, 0, 16, 13, 2 }, { 0, 0, 14, 16, 4, 16 }, { 0, 12, 14, 16, 16, 16 },
        { 0, 4, 14, 4, 12, 16 }, { 12, 4, 14, 16, 12, 16 }, { 0, 14, 0, 16, 16, 6 }, { 0, 14, 11, 16, 16, 16 },
        { 0, 14, 6, 5, 16, 11 }, { 11, 14, 6, 16, 16, 11 } };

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

    private final int renderId;

    public TerminalBlockRenderer(int renderId) {
        this.renderId = renderId;
    }

    @Override
    public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
        GL11.glPushMatrix();
        GL11.glRotatef(90.0F, 0.0F, 1.0F, 0.0F);
        GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        renderModel(tessellator, null, 0, 0, 0, metadata, block, renderer, false, true);
        tessellator.draw();
        GL11.glPopMatrix();
    }

    @Override
    public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId,
        RenderBlocks renderer) {
        int metadata = world.getBlockMetadata(x, y, z);
        // The chunk renderer already started the tessellator and draws it at the end.
        renderModel(Tessellator.instance, world, x, y, z, metadata, block, renderer, !renderer.renderAllFaces, false);
        io.github.miguelsilvaporto.sccport.client.CableWireRenderer.draw(
            world,
            x,
            y,
            z,
            block,
            metadata,
            Tessellator.instance,
            true,
            block.getMixedBrightnessForBlock(world, x, y, z));
        return true;
    }

    private static void renderModel(Tessellator tessellator, IBlockAccess world, int blockX, int blockY, int blockZ,
        int metadata, Block block, RenderBlocks renderer, boolean cull, boolean inventory) {
        int rotation = BlockStorageTerminal.rotationOf(BlockStorageTerminal.facingOf(metadata));
        IIcon override = renderer == null ? null : renderer.overrideBlockTexture;
        float scale = 1.0F / 16.0F;
        int brightness = 0xF000F0;
        if (!inventory && world != null) {
            brightness = block.getMixedBrightnessForBlock(world, blockX, blockY, blockZ);
        }
        for (int boxIndex = 0; boxIndex < BOXES.length; boxIndex++) {
            float[] box = BOXES[boxIndex];
            for (int direction = 0; direction < 6; direction++) {
                Face face = FACES[boxIndex][direction];
                if (cull && world != null
                    && isBoundary(box, direction)
                    && isOpaqueNeighbour(world, blockX, blockY, blockZ, direction, rotation)) {
                    continue;
                }
                IIcon icon = override != null ? override : modelIcon(block, face.texture);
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
                float rotatedX = rotateVectorX(nx, nz, rotation);
                float rotatedZ = rotateVectorZ(nx, nz, rotation);
                tessellator.setNormal(rotatedX, ny, rotatedZ);
                tessellator.setBrightness(face.fullbright ? 0xF000F0 : brightness);
                float shade;
                if (face.fullbright) {
                    shade = 1.0F;
                } else if (ny > 0.5F) {
                    shade = 1.0F;
                } else if (ny < -0.5F) {
                    shade = 0.5F;
                } else if (Math.abs(rotatedZ) > 0.5F) {
                    shade = 0.8F;
                } else {
                    shade = 0.6F;
                }
                tessellator.setColorOpaque_F(shade, shade, shade);
                addFace(tessellator, icon, face, box, direction, rotation, blockX, blockY, blockZ, scale);
            }
        }
    }

    private static IIcon modelIcon(Block block, int texture) {
        if (block instanceof BlockCraftingTerminal) {
            return ((BlockCraftingTerminal) block).getModelIcon(texture);
        }
        if (block instanceof BlockStorageTerminal) {
            return ((BlockStorageTerminal) block).getModelIcon(texture);
        }
        return null;
    }

    private static void addFace(Tessellator tessellator, IIcon icon, Face face, float[] box, int direction,
        int rotation, float originX, float originY, float originZ, float scale) {
        float x1 = box[0];
        float y1 = box[1];
        float z1 = box[2];
        float x2 = box[3];
        float y2 = box[4];
        float z2 = box[5];
        switch (direction) {
            case DOWN:
                vertex(tessellator, icon, face, box, direction, x1, y1, z2, rotation, originX, originY, originZ, scale);
                vertex(tessellator, icon, face, box, direction, x1, y1, z1, rotation, originX, originY, originZ, scale);
                vertex(tessellator, icon, face, box, direction, x2, y1, z1, rotation, originX, originY, originZ, scale);
                vertex(tessellator, icon, face, box, direction, x2, y1, z2, rotation, originX, originY, originZ, scale);
                break;
            case UP:
                vertex(tessellator, icon, face, box, direction, x2, y2, z2, rotation, originX, originY, originZ, scale);
                vertex(tessellator, icon, face, box, direction, x2, y2, z1, rotation, originX, originY, originZ, scale);
                vertex(tessellator, icon, face, box, direction, x1, y2, z1, rotation, originX, originY, originZ, scale);
                vertex(tessellator, icon, face, box, direction, x1, y2, z2, rotation, originX, originY, originZ, scale);
                break;
            case NORTH:
                vertex(tessellator, icon, face, box, direction, x1, y2, z1, rotation, originX, originY, originZ, scale);
                vertex(tessellator, icon, face, box, direction, x2, y2, z1, rotation, originX, originY, originZ, scale);
                vertex(tessellator, icon, face, box, direction, x2, y1, z1, rotation, originX, originY, originZ, scale);
                vertex(tessellator, icon, face, box, direction, x1, y1, z1, rotation, originX, originY, originZ, scale);
                break;
            case SOUTH:
                vertex(tessellator, icon, face, box, direction, x1, y2, z2, rotation, originX, originY, originZ, scale);
                vertex(tessellator, icon, face, box, direction, x1, y1, z2, rotation, originX, originY, originZ, scale);
                vertex(tessellator, icon, face, box, direction, x2, y1, z2, rotation, originX, originY, originZ, scale);
                vertex(tessellator, icon, face, box, direction, x2, y2, z2, rotation, originX, originY, originZ, scale);
                break;
            case WEST:
                vertex(tessellator, icon, face, box, direction, x1, y2, z2, rotation, originX, originY, originZ, scale);
                vertex(tessellator, icon, face, box, direction, x1, y2, z1, rotation, originX, originY, originZ, scale);
                vertex(tessellator, icon, face, box, direction, x1, y1, z1, rotation, originX, originY, originZ, scale);
                vertex(tessellator, icon, face, box, direction, x1, y1, z2, rotation, originX, originY, originZ, scale);
                break;
            default:
                vertex(tessellator, icon, face, box, direction, x2, y1, z2, rotation, originX, originY, originZ, scale);
                vertex(tessellator, icon, face, box, direction, x2, y1, z1, rotation, originX, originY, originZ, scale);
                vertex(tessellator, icon, face, box, direction, x2, y2, z1, rotation, originX, originY, originZ, scale);
                vertex(tessellator, icon, face, box, direction, x2, y2, z2, rotation, originX, originY, originZ, scale);
                break;
        }
    }

    private static void vertex(Tessellator tessellator, IIcon icon, Face face, float[] box, int direction, float modelX,
        float modelY, float modelZ, int rotation, float originX, float originY, float originZ, float scale) {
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
        double worldX = originX + rotateX(modelX, modelZ, rotation) * scale;
        double worldY = originY + modelY * scale;
        double worldZ = originZ + rotateZ(modelX, modelZ, rotation) * scale;
        tessellator.addVertexWithUV(worldX, worldY, worldZ, icon.getInterpolatedU(u), icon.getInterpolatedV(v));
    }

    private static boolean isBoundary(float[] box, int direction) {
        switch (direction) {
            case DOWN:
                return box[1] == 0.0F;
            case UP:
                return box[4] == 16.0F;
            case NORTH:
                return box[2] == 0.0F;
            case SOUTH:
                return box[5] == 16.0F;
            case WEST:
                return box[0] == 0.0F;
            default:
                return box[3] == 16.0F;
        }
    }

    private static boolean isOpaqueNeighbour(IBlockAccess world, int x, int y, int z, int modelDirection,
        int rotation) {
        int worldDirection;
        if (modelDirection == DOWN || modelDirection == UP) {
            worldDirection = modelDirection;
        } else {
            int index = 0;
            for (int i = 0; i < HORIZONTAL.length; i++) {
                if (HORIZONTAL[i] == modelDirection) {
                    index = i;
                    break;
                }
            }
            worldDirection = HORIZONTAL[(index + rotation) % HORIZONTAL.length];
        }
        ForgeDirection direction = ForgeDirection.getOrientation(worldDirection);
        Block neighbour = world.getBlock(x + direction.offsetX, y + direction.offsetY, z + direction.offsetZ);
        return neighbour != null && neighbour.isOpaqueCube();
    }

    private static float rotateX(float x, float z, int rotation) {
        float dx = x - 8.0F;
        float dz = z - 8.0F;
        switch (rotation) {
            case 1:
                return 8.0F - dz;
            case 2:
                return 8.0F - dx;
            case 3:
                return 8.0F + dz;
            default:
                return x;
        }
    }

    private static float rotateZ(float x, float z, int rotation) {
        float dx = x - 8.0F;
        float dz = z - 8.0F;
        switch (rotation) {
            case 1:
                return 8.0F + dx;
            case 2:
                return 8.0F - dz;
            case 3:
                return 8.0F - dx;
            default:
                return z;
        }
    }

    private static float rotateVectorX(float x, float z, int rotation) {
        switch (rotation) {
            case 1:
                return -z;
            case 2:
                return -x;
            case 3:
                return z;
            default:
                return x;
        }
    }

    private static float rotateVectorZ(float x, float z, int rotation) {
        switch (rotation) {
            case 1:
                return x;
            case 2:
                return -z;
            case 3:
                return -x;
            default:
                return z;
        }
    }

    private static Face[][] buildFaces() {
        int[] defaults = new int[6];
        defaults[DOWN] = BACK;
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
        faces[5][UP] = new Face(BACK, new float[] { 4, 15, 5, 16 }, false);
        faces[6][DOWN] = new Face(BACK, new float[] { 6, 5, 7, 6 }, false);
        faces[7][EAST] = new Face(BACK, new float[] { 0, 11, 1, 12 }, false);
        faces[8][WEST] = new Face(BACK, new float[] { 15, 11, 16, 12 }, false);
        faces[9][SOUTH] = new Face(TOP, new float[] { 8, 5, 9, 6 }, false);
        faces[10][NORTH] = new Face(TOP, new float[] { 8, 11, 9, 12 }, false);
        faces[11][EAST] = new Face(TOP, new float[] { 4, 6, 5, 7 }, false);
        faces[12][WEST] = new Face(TOP, new float[] { 11, 6, 12, 7 }, false);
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

    @Override
    public boolean shouldRender3DInInventory(int modelId) {
        return true;
    }

    @Override
    public int getRenderId() {
        return renderId;
    }
}
