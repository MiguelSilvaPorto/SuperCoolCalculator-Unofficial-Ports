package io.github.miguelsilvaporto.sccport.client;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.BlockIcons;
import io.github.miguelsilvaporto.sccport.block.BlockStorageConnector;
import io.github.miguelsilvaporto.sccport.block.CableBoxes;
import io.github.miguelsilvaporto.sccport.block.CableWiring;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.storage.WorldStorageWorld;

/**
 * ISBRH of the Network Cable and Storage Connector. Draws the cable core and arms and the
 * connector plates/necks with the original textures (Super Cool Calculator 1.7.3, MIT, XxRonaldxX;
 * models cable_core, cable_arm, storage_connector and part_neck_3).
 */
public class CableRenderer implements ISimpleBlockRenderingHandler {

    private final int renderId;

    public CableRenderer(int renderId) {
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
    public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId,
        RenderBlocks renderer) {
        boolean savedAO = renderer.enableAO;
        renderer.enableAO = false;
        try {
            Tessellator tessellator = Tessellator.instance;
            tessellator.setBrightness(block.getMixedBrightnessForBlock(world, x, y, z));
            tessellator.setColorOpaque_F(1.0F, 1.0F, 1.0F);
            if (block instanceof BlockCable) {
                renderCableWorld(world, x, y, z, block, renderer);
            } else if (block instanceof BlockStorageConnector) {
                int facing = BlockStorageConnector.facingAt(world, x, y, z);
                drawBox(renderer, block, x, y, z, CableBoxes.plate(facing), plateIcons(facing));
            }
        } finally {
            renderer.enableAO = savedAO;
        }
        return true;
    }

    private void renderCableWorld(IBlockAccess world, int x, int y, int z, Block block, RenderBlocks renderer) {
        boolean hasCable = BlockCable.hasCable(world.getBlockMetadata(x, y, z));
        int mask = 0;
        if (hasCable) {
            if (world instanceof World) {
                mask = CableWiring.armMask(new WorldStorageWorld((World) world), x, y, z);
            } else {
                for (int side = 0; side < 6; side++) {
                    ForgeDirection direction = ForgeDirection.getOrientation(side);
                    Block neighbour = world
                        .getBlock(x + direction.offsetX, y + direction.offsetY, z + direction.offsetZ);
                    if (neighbour instanceof BlockCable || neighbour instanceof BlockStorageConnector) {
                        mask |= 1 << side;
                    }
                }
            }
        }
        IIcon[] cableIcons = new IIcon[6];
        for (int i = 0; i < 6; i++) {
            cableIcons[i] = BlockIcons.cable;
        }
        if (hasCable) {
            drawBox(renderer, block, x, y, z, CableBoxes.core(), cableIcons);
            for (int side = 0; side < 6; side++) {
                if ((mask & (1 << side)) != 0) {
                    drawBox(renderer, block, x, y, z, CableBoxes.arm(side), cableIcons);
                }
            }
        }
        TileEntityCable cable = BlockCable.cableAt(world, x, y, z);
        if (cable == null) {
            return;
        }
        ConnectorState[] parts = cable.parts();
        for (int side = 0; side < 6; side++) {
            if (parts[side] == null) {
                continue;
            }
            drawBox(renderer, block, x, y, z, CableBoxes.plate(side), plateIcons(side));
            if (hasCable) {
                drawBox(renderer, block, x, y, z, CableBoxes.modelNeck(side), cableIcons);
            }
        }
    }

    @Override
    public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
        boolean savedAO = renderer.enableAO;
        renderer.enableAO = false;
        GL11.glPushMatrix();
        GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
        try {
            Tessellator tessellator = Tessellator.instance;
            tessellator.setBrightness(15728880);
            tessellator.setColorOpaque_F(1.0F, 1.0F, 1.0F);
            tessellator.startDrawingQuads();
            if (block instanceof BlockCable) {
                IIcon[] cableIcons = new IIcon[6];
                for (int i = 0; i < 6; i++) {
                    cableIcons[i] = BlockIcons.cable;
                }
                drawBox(renderer, block, 0.0D, 0.0D, 0.0D, CableBoxes.core(), cableIcons);
                drawBox(renderer, block, 0.0D, 0.0D, 0.0D, CableBoxes.arm(ForgeDirection.WEST.ordinal()), cableIcons);
                drawBox(renderer, block, 0.0D, 0.0D, 0.0D, CableBoxes.arm(ForgeDirection.EAST.ordinal()), cableIcons);
            } else if (block instanceof BlockStorageConnector) {
                drawBox(
                    renderer,
                    block,
                    0.0D,
                    0.0D,
                    0.0D,
                    CableBoxes.plate(ConnectorState.NORTH),
                    plateIcons(ConnectorState.NORTH));
            }
            tessellator.draw();
        } finally {
            GL11.glPopMatrix();
            renderer.enableAO = savedAO;
        }
    }

    private static IIcon[] plateIcons(int facing) {
        IIcon[] icons = new IIcon[6];
        int opposite = ForgeDirection.getOrientation(facing)
            .getOpposite()
            .ordinal();
        boolean horizontal = facing != ForgeDirection.DOWN.ordinal() && facing != ForgeDirection.UP.ordinal();
        for (int side = 0; side < 6; side++) {
            if (side == facing) {
                icons[side] = BlockIcons.connectorFront;
            } else if (side == opposite) {
                icons[side] = BlockIcons.connectorBack;
            } else if (horizontal) {
                if (side == ForgeDirection.UP.ordinal() || side == ForgeDirection.DOWN.ordinal()) {
                    icons[side] = BlockIcons.connectorTop;
                } else {
                    icons[side] = BlockIcons.connectorSide;
                }
            } else if (side == ForgeDirection.NORTH.ordinal() || side == ForgeDirection.SOUTH.ordinal()) {
                icons[side] = BlockIcons.connectorTop;
            } else {
                icons[side] = BlockIcons.connectorSide;
            }
        }
        return icons;
    }

    private static void drawBox(RenderBlocks renderer, Block block, double x, double y, double z, double[] box,
        IIcon[] icons) {
        renderer.setRenderBounds(box[0], box[1], box[2], box[3], box[4], box[5]);
        Tessellator tessellator = Tessellator.instance;
        if (icons[0] != null) {
            tessellator.setNormal(0.0F, -1.0F, 0.0F);
            renderer.renderFaceYNeg(block, x, y, z, icons[0]);
        }
        if (icons[1] != null) {
            tessellator.setNormal(0.0F, 1.0F, 0.0F);
            renderer.renderFaceYPos(block, x, y, z, icons[1]);
        }
        if (icons[2] != null) {
            tessellator.setNormal(0.0F, 0.0F, -1.0F);
            renderer.renderFaceZNeg(block, x, y, z, icons[2]);
        }
        if (icons[3] != null) {
            tessellator.setNormal(0.0F, 0.0F, 1.0F);
            renderer.renderFaceZPos(block, x, y, z, icons[3]);
        }
        if (icons[4] != null) {
            tessellator.setNormal(-1.0F, 0.0F, 0.0F);
            renderer.renderFaceXNeg(block, x, y, z, icons[4]);
        }
        if (icons[5] != null) {
            tessellator.setNormal(1.0F, 0.0F, 0.0F);
            renderer.renderFaceXPos(block, x, y, z, icons[5]);
        }
    }
}
