package io.github.miguelsilvaporto.sccport.mixin;

import net.minecraft.block.Block;
import net.minecraft.world.IBlockAccess;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import io.github.miguelsilvaporto.sccport.facade.FacadeGlass;

@Pseudo
@Mixin(targets = "tconstruct.smeltery.blocks.GlassBlockConnected", remap = false)
public abstract class TinkersGlassMixin {

    @Redirect(
        method = "shouldSideBeRendered",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/IBlockAccess;getBlock(III)Lnet/minecraft/block/Block;"))
    private Block redirectGetBlockShouldSide(IBlockAccess world, int x, int y, int z) {
        return FacadeGlass.shownBlock(world, x, y, z);
    }

    @Redirect(
        method = "getConnectedBlockTexture",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/IBlockAccess;getBlock(III)Lnet/minecraft/block/Block;"))
    private Block redirectGetBlockConnected(IBlockAccess world, int x, int y, int z) {
        return FacadeGlass.shownBlock(world, x, y, z);
    }

    @Redirect(
        method = "getConnectedBlockTexture",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/IBlockAccess;getBlockMetadata(III)I"))
    private int redirectGetMetaConnected(IBlockAccess world, int x, int y, int z) {
        return FacadeGlass.shownMeta(world, x, y, z);
    }
}
