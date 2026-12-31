/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Shared world drawing of the wires behind non-full network blocks; models cable_core,
 * cable_arm, part_neck_2 and part_neck_3 of Super Cool Calculator 1.7.3 (MIT, XxRonaldxX).
 */
package io.github.miguelsilvaporto.sccport.client;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.block.BlockIcons;
import io.github.miguelsilvaporto.sccport.block.CableWires;
import io.github.miguelsilvaporto.sccport.terminal.client.BlockModelRenderer;

/** The one drawing helper used by every renderer for the cable wires inside network blocks. */
@SideOnly(Side.CLIENT)
public final class CableWireRenderer {

    private static final double[] CORE_BOX = { 6, 6, 6, 10, 10, 10 };
    private static final double[][] CORE_UV = { { 6, 6, 10, 10 }, { 6, 6, 10, 10 }, { 6, 6, 10, 10 }, { 6, 6, 10, 10 },
        { 6, 6, 10, 10 }, { 6, 6, 10, 10 } };
    private static final double[] ARM_BOX = { 6, 6, 0, 10, 10, 6 };
    private static final double[][] ARM_UV = { { 0, 4, 4, 10 }, { 0, 4, 4, 10 }, { 6, 6, 10, 10 }, null, { 0, 0, 6, 4 },
        { 0, 0, 6, 4 } };

    private CableWireRenderer() {}

    /**
     * Draws the wires for the block at position into the current tessellator pass. Brightness -1
     * keeps the brightness the owning renderer already set; otherwise it is applied to each box.
     */
    public static void draw(IBlockAccess world, int x, int y, int z, Block block, int meta, Tessellator tessellator,
        boolean shaded, int brightness) {
        if (world == null || block == null || tessellator == null) {
            return;
        }
        CableWires.WirePlan plan = CableWires.plan(block, meta, world, x, y, z);
        if (plan.empty()) {
            return;
        }
        IIcon icon = BlockIcons.cable;
        if (icon == null) {
            return;
        }
        IIcon[] icons = { icon, icon, icon, icon, icon, icon };
        if (plan.core) {
            BlockModelRenderer.drawBox(tessellator, x, y, z, CORE_BOX, CORE_UV, icons, 2, shaded, brightness);
        }
        if (plan.neckFacing >= 0 && plan.neckDepthPx >= 0.0D) {
            double[] neck = { 6, 6, plan.neckDepthPx, 10, 10, 6 };
            BlockModelRenderer.drawBox(
                tessellator,
                x,
                y,
                z,
                neck,
                BlockModelRenderer.defaultUvs(neck),
                icons,
                plan.neckFacing,
                shaded,
                brightness);
        }
        for (int side = 0; side < 6; side++) {
            if ((plan.armMask & (1 << side)) != 0) {
                BlockModelRenderer.drawBox(tessellator, x, y, z, ARM_BOX, ARM_UV, icons, side, shaded, brightness);
            }
        }
    }
}
