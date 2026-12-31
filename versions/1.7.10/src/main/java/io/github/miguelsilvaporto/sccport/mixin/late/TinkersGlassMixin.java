package io.github.miguelsilvaporto.sccport.mixin.late;

import net.minecraft.block.Block;
import net.minecraft.world.IBlockAccess;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import io.github.miguelsilvaporto.sccport.facade.FacadeGlass;

/** The connected glass of Tinkers' Construct joins with a covered cable that shows the same glass. */
@Pseudo
@Mixin(targets = "tconstruct.smeltery.blocks.GlassBlockConnected", remap = false)
public abstract class TinkersGlassMixin {

    // The first name is the one of a development game, the second the one of a real game.
    @Redirect(
        method = { "shouldSideBeRendered", "func_149646_a", "getConnectedBlockTexture" },
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/IBlockAccess;getBlock(III)Lnet/minecraft/block/Block;",
            remap = true))
    private Block scc$shownBlock(IBlockAccess world, int x, int y, int z) {
        return FacadeGlass.shownBlock(world, x, y, z);
    }

    @Redirect(
        method = { "shouldSideBeRendered", "func_149646_a", "getConnectedBlockTexture" },
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/IBlockAccess;getBlockMetadata(III)I",
            remap = true))
    private int scc$shownMeta(IBlockAccess world, int x, int y, int z) {
        return FacadeGlass.shownMeta(world, x, y, z);
    }
}
