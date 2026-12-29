/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Harvester block models adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * files models/block/{sky_harvester,big_sky_harvester,huge_sky_harvester,harvester_mast,
 * harvester_mirror}.json, star_forge/frame_port*.json and blockstates of the same blocks.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sky.client;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.star.StarModel;
import io.github.miguelsilvaporto.sccport.forge.BlockStarForgeFrame;
import io.github.miguelsilvaporto.sccport.sky.BlockHarvesterMast;
import io.github.miguelsilvaporto.sccport.sky.BlockHarvesterMirror;
import io.github.miguelsilvaporto.sccport.sky.BlockSkyHarvester;

/**
 * ISBRH of the Sky Harvester blocks. Formed cores and formed masts emit no quads (their parts
 * are drawn by the tile entity renderers); formed mirrors switch from their standalone model to
 * the dish deck model plus frame ports toward cables and other network parts, like the original blockstate.
 */
@SideOnly(Side.CLIENT)
public class SkyBlockRenderer implements ISimpleBlockRenderingHandler {

    private final int renderId;

    public SkyBlockRenderer(int renderId) {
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
        boolean harvester = block instanceof BlockSkyHarvester;
        boolean mast = block instanceof BlockHarvesterMast;
        boolean mirror = block instanceof BlockHarvesterMirror;
        if (!harvester && !mast && !mirror) {
            return false;
        }
        boolean savedAO = renderer.enableAO;
        renderer.enableAO = false;
        try {
            int meta = world.getBlockMetadata(x, y, z);
            if (harvester) {
                if (BlockSkyHarvester.isFormed(meta)) {
                    // Hidden blockstate: the tile entity renderer draws the whole machine.
                    int formedBrightness = block.getMixedBrightnessForBlock(world, x, y, z);
                    io.github.miguelsilvaporto.sccport.client.CableWireRenderer
                        .draw(world, x, y, z, block, meta, Tessellator.instance, true, formedBrightness);
                    return true;
                }
                int brightness = block.getMixedBrightnessForBlock(world, x, y, z);
                StarModel.bindAtlas();
                Tessellator tessellator = Tessellator.instance;
                String part;
                int size = ((BlockSkyHarvester) block).harvesterSize();
                if (size >= 5) {
                    part = "huge_sky_harvester";
                } else if (size >= 3) {
                    part = "big_sky_harvester";
                } else {
                    part = "sky_harvester";
                }
                StarModel.emitWorld(tessellator, part, 0xFFFFFF, brightness, x, y, z, true);
                io.github.miguelsilvaporto.sccport.client.CableWireRenderer
                    .draw(world, x, y, z, block, meta, tessellator, true, brightness);
            } else if (mast) {
                if (BlockHarvesterMast.isFormed(meta)) {
                    // Hidden blockstate: drawn as lattice columns by the core renderer.
                    return true;
                }
                int brightness = block.getMixedBrightnessForBlock(world, x, y, z);
                StarModel.bindAtlas();
                StarModel.emitWorld(Tessellator.instance, "harvester_mast", 0xFFFFFF, brightness, x, y, z, true);
            } else {
                int brightness = block.getMixedBrightnessForBlock(world, x, y, z);
                StarModel.bindAtlas();
                Tessellator tessellator = Tessellator.instance;
                if (!BlockHarvesterMirror.isFormed(meta)) {
                    StarModel.emitWorld(tessellator, "harvester_mirror", 0xFFFFFF, brightness, x, y, z, true);
                } else {
                    StarModel.emitWorld(tessellator, "harvester/deck", 0xFFFFFF, brightness, x, y, z, true);
                    int[][] links = { { 0, -1, 0 }, { 1, 0, 3 }, { 0, 1, 2 }, { -1, 0, 1 } };
                    for (int[] link : links) {
                        if (linked(world, x + link[0], y, z + link[1])) {
                            StarModel.emitWorldRotated(
                                tessellator,
                                "star_forge/frame_port",
                                0xFFFFFF,
                                brightness,
                                x,
                                y,
                                z,
                                true,
                                link[2]);
                        }
                    }
                    if (linked(world, x, y + 1, z)) {
                        StarModel
                            .emitWorld(tessellator, "star_forge/frame_port_up", 0xFFFFFF, brightness, x, y, z, true);
                    }
                }
            }
        } finally {
            renderer.enableAO = savedAO;
        }
        return true;
    }

    private static boolean exists(IBlockAccess world, int x, int y, int z) {
        return !(world instanceof World) || ((World) world).blockExists(x, y, z);
    }

    private static boolean linked(IBlockAccess world, int x, int y, int z) {
        if (!exists(world, x, y, z)) {
            return false;
        }
        return BlockStarForgeFrame.hasPortTo(world.getBlock(x, y, z));
    }

    @Override
    public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
        boolean harvester = block instanceof BlockSkyHarvester;
        boolean mast = block instanceof BlockHarvesterMast;
        boolean mirror = block instanceof BlockHarvesterMirror;
        if (!harvester && !mast && !mirror) {
            return;
        }
        boolean savedAO = renderer.enableAO;
        renderer.enableAO = false;
        GL11.glPushMatrix();
        GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
        try {
            StarModel.bindAtlas();
            Tessellator tessellator = Tessellator.instance;
            tessellator.startDrawingQuads();
            if (harvester) {
                int size = ((BlockSkyHarvester) block).harvesterSize();
                String part = size >= 5 ? "huge_sky_harvester" : (size >= 3 ? "big_sky_harvester" : "sky_harvester");
                StarModel.emitWorld(tessellator, part, 0xFFFFFF, 0xF000F0, 0.0D, 0.0D, 0.0D, false);
            } else if (mast) {
                StarModel.emitWorld(tessellator, "harvester_mast", 0xFFFFFF, 0xF000F0, 0.0D, 0.0D, 0.0D, false);
            } else {
                StarModel.emitWorld(tessellator, "harvester_mirror", 0xFFFFFF, 0xF000F0, 0.0D, 0.0D, 0.0D, false);
            }
            tessellator.draw();
        } finally {
            GL11.glPopMatrix();
            renderer.enableAO = savedAO;
        }
    }
}
