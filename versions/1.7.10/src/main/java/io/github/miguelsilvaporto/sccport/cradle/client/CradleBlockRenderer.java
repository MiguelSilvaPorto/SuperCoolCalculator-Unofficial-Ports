/*
 * Part of Super Cool Calculator (Unofficial Port).
 * ISBRH of the Stellar Cradle blocks, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX) blockstates and block models of stellar_cradle, big/huge_stellar_cradle,
 * confinement_coil, cradle_deck and cradle_obelisk.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle.client;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.cradle.BlockConfinementCoil;
import io.github.miguelsilvaporto.sccport.cradle.BlockCradleDeck;
import io.github.miguelsilvaporto.sccport.cradle.BlockCradleObelisk;
import io.github.miguelsilvaporto.sccport.cradle.BlockStellarCradle;
import io.github.miguelsilvaporto.sccport.cradle.CradleDeckRules;
import io.github.miguelsilvaporto.sccport.cradle.CradleModel;
import io.github.miguelsilvaporto.sccport.forge.BlockStarForgeFrame;

/** Block models of the cradle parts; formed small core and coils are drawn by the TESR. */
@SideOnly(Side.CLIENT)
public class CradleBlockRenderer implements ISimpleBlockRenderingHandler {

    private final int renderId;

    public CradleBlockRenderer(int renderId) {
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
        if (!(block instanceof BlockStellarCradle) && !(block instanceof BlockConfinementCoil)
            && !(block instanceof BlockCradleDeck)
            && !(block instanceof BlockCradleObelisk)) {
            return false;
        }
        boolean savedAO = renderer.enableAO;
        renderer.enableAO = false;
        try {
            int meta = world.getBlockMetadata(x, y, z);
            int brightness = block.getMixedBrightnessForBlock(world, x, y, z);
            Tessellator tessellator = Tessellator.instance;
            CradleModel.bindAtlas();
            if (block instanceof BlockStellarCradle) {
                BlockStellarCradle core = (BlockStellarCradle) block;
                int size = core.size();
                boolean formed = BlockStellarCradle.isFormed(meta);
                if (size <= 3) {
                    if (formed) {
                        return true;
                    }
                    CradleModel.emitWorld(tessellator, "stellar_cradle", 0xFFFFFF, brightness, x, y, z, true);
                } else {
                    String base = size >= 7 ? "cradle/core_huge" : "cradle/core_big";
                    if (formed) {
                        CradleModel.emitWorld(tessellator, base, 0xFFFFFF, brightness, x, y, z, true);
                        CradleModel.emitWorld(tessellator, base + "_glow", 0xFFFFFF, brightness, x, y, z, true);
                    } else {
                        CradleModel.emitWorld(tessellator, base + "_off", 0xFFFFFF, brightness, x, y, z, true);
                    }
                }
            } else if (block instanceof BlockConfinementCoil) {
                if (BlockConfinementCoil.isFormed(meta)) {
                    return true;
                }
                CradleModel.emitWorld(tessellator, "confinement_coil", 0xFFFFFF, brightness, x, y, z, true);
            } else if (block instanceof BlockCradleDeck) {
                if (!BlockCradleDeck.isFormed(meta)) {
                    CradleModel.emitWorld(tessellator, "cradle/deck_unformed", 0xFFFFFF, brightness, x, y, z, true);
                } else {
                    CradleDeckRules.Spot spot = BlockCradleDeck.spot(meta);
                    boolean grand = BlockCradleDeck.isGrand(meta);
                    String base = spot.modelBase() + (grand ? "_g" : "");
                    int rotation = spot.rotationQuarters();
                    CradleModel.emitWorldRotated(tessellator, base, 0xFFFFFF, brightness, x, y, z, true, rotation);
                    CradleModel
                        .emitWorldRotated(tessellator, base + "_glow", 0xFFFFFF, brightness, x, y, z, true, rotation);
                    emitLinks(tessellator, world, x, y, z, brightness);
                }
            } else {
                if (!BlockCradleObelisk.isFormed(meta)) {
                    CradleModel.emitWorld(tessellator, "cradle/obelisk_unformed", 0xFFFFFF, brightness, x, y, z, true);
                } else {
                    int part = BlockCradleObelisk.part(meta);
                    boolean grand = BlockCradleObelisk.isGrand(meta);
                    String base;
                    if (part == BlockCradleObelisk.PART_SINGLE) {
                        base = "cradle/obelisk_single";
                    } else {
                        base = (part == BlockCradleObelisk.PART_UPPER ? "cradle/obelisk_upper" : "cradle/obelisk_lower")
                            + (grand ? "_g" : "");
                    }
                    CradleModel.emitWorld(tessellator, base, 0xFFFFFF, brightness, x, y, z, true);
                    CradleModel.emitWorld(tessellator, base + "_glow", 0xFFFFFF, brightness, x, y, z, true);
                }
            }
        } finally {
            renderer.enableAO = savedAO;
        }
        return true;
    }

    private static void emitLinks(Tessellator tessellator, IBlockAccess world, int x, int y, int z, int brightness) {
        // North, east, south, west: blockstate y values divided by 90 (CradleModel rotates clockwise).
        int[][] links = { { 0, -1, 0 }, { 1, 0, 1 }, { 0, 1, 2 }, { -1, 0, 3 } };
        for (int[] link : links) {
            if (linked(world, x + link[0], y, z + link[1])) {
                CradleModel.emitWorldRotated(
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
            CradleModel.emitWorld(tessellator, "star_forge/frame_port_up", 0xFFFFFF, brightness, x, y, z, true);
        }
    }

    private static boolean exists(IBlockAccess world, int x, int y, int z) {
        return !(world instanceof World) || ((World) world).blockExists(x, y, z);
    }

    private static boolean linked(IBlockAccess world, int x, int y, int z) {
        return exists(world, x, y, z) && BlockStarForgeFrame.hasPortTo(world.getBlock(x, y, z));
    }

    @Override
    public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
        String model;
        if (block instanceof BlockStellarCradle) {
            int size = ((BlockStellarCradle) block).size();
            model = size >= 7 ? "cradle/core_huge_off" : (size >= 5 ? "cradle/core_big_off" : "stellar_cradle");
        } else if (block instanceof BlockConfinementCoil) {
            model = "confinement_coil";
        } else if (block instanceof BlockCradleDeck) {
            model = "cradle/deck_unformed";
        } else if (block instanceof BlockCradleObelisk) {
            model = "cradle/obelisk_unformed";
        } else {
            return;
        }
        boolean savedAO = renderer.enableAO;
        renderer.enableAO = false;
        GL11.glPushMatrix();
        GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
        try {
            CradleModel.bindAtlas();
            Tessellator tessellator = Tessellator.instance;
            tessellator.startDrawingQuads();
            CradleModel.emitWorld(tessellator, model, 0xFFFFFF, 0xF000F0, 0.0D, 0.0D, 0.0D, false);
            tessellator.draw();
        } finally {
            GL11.glPopMatrix();
            renderer.enableAO = savedAO;
        }
    }
}
