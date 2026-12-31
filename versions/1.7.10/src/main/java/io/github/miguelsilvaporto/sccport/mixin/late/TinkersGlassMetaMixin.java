package io.github.miguelsilvaporto.sccport.mixin.late;

import net.minecraft.world.IBlockAccess;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import io.github.miguelsilvaporto.sccport.facade.FacadeGlass;

/** The coloured glass of Tinkers' Construct compares the colour as well. */
@Pseudo
@Mixin(targets = "tconstruct.smeltery.blocks.GlassBlockConnectedMeta", remap = false)
public abstract class TinkersGlassMetaMixin {

    @Redirect(
        method = "shouldConnectToBlock",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/IBlockAccess;getBlockMetadata(III)I",
            remap = true))
    private int scc$shownMeta(IBlockAccess world, int x, int y, int z) {
        return FacadeGlass.shownMeta(world, x, y, z);
    }
}
