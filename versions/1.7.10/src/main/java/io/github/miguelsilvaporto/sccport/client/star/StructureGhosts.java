/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Shared ghost preview renderer, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/star/{StarForgeRenderer,GreatHarvesterRenderer,GreatCrafterRenderer}.java
 * (renderPreview and ghost).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client.star;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.structure.StructureKind;
import io.github.miguelsilvaporto.sccport.structure.StructureRequirement;
import io.github.miguelsilvaporto.sccport.structure.StructureStyle;
import io.github.miguelsilvaporto.sccport.structure.StructureSurvey;

/**
 * The one ghost renderer of all star machines: checks the held part first, then the distance,
 * then draws the missing loaded and replaceable parts from the shared structure definition.
 * The caller's matrix is already translated to the core block origin.
 */
@SideOnly(Side.CLIENT)
public final class StructureGhosts {

    private StructureGhosts() {}

    public static void render(World world, int x, int y, int z, StructureKind kind, int size, double time,
        Block coreBlock) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.thePlayer == null) {
            return;
        }
        EntityPlayer player = minecraft.thePlayer;
        ItemStack held = player.getCurrentEquippedItem();
        if (held == null || held.getItem() == null) {
            return;
        }
        // Cheapest and most important gate: no part held, no world query at all.
        if (!kind.holdsPart(held.getItem(), size, coreBlock)) {
            return;
        }
        if (world == null || !StarRender.playerNear(x + 0.5D, y + 0.5D, z + 0.5D, kind.maxDistanceSquared(size))) {
            return;
        }
        StructureSurvey survey = StructureGhostCache.get(world, x, y, z, kind, size);
        if (survey == null || survey.missing()
            .isEmpty()) {
            return;
        }
        float alpha = StructureStyle.previewAlpha(time);
        for (StructureRequirement requirement : survey.missing()) {
            if (!survey.supports(requirement)) {
                continue;
            }
            int bx = x + requirement.dx();
            int by = y + requirement.dy();
            int bz = z + requirement.dz();
            if (!world.blockExists(bx, by, bz)) {
                continue;
            }
            Block current = world.getBlock(bx, by, bz);
            if (!(current == null || current == Blocks.air || current.isReplaceable(world, bx, by, bz))) {
                continue;
            }
            StarRender.ghost(
                requirement.kind()
                    .model(),
                requirement.dx(),
                requirement.dy(),
                requirement.dz(),
                alpha * requirement.alphaScale(),
                requirement.kind()
                    .box());
        }
    }
}
