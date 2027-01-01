package io.github.miguelsilvaporto.sccport.mixin;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import io.github.miguelsilvaporto.sccport.tools.client.design.DesignPaint;

/** Tells the textures of this mod which design the block being drawn has. */
@Mixin(RenderBlocks.class)
public abstract class DesignBlockMixin {

    @Inject(method = "renderBlockByRenderType", at = @At("HEAD"))
    private void scc$startPainted(Block block, int x, int y, int z, CallbackInfoReturnable<Boolean> result) {
        DesignPaint.start(block, x, y, z);
    }

    @Inject(method = "renderBlockByRenderType", at = @At("RETURN"))
    private void scc$endPainted(Block block, int x, int y, int z, CallbackInfoReturnable<Boolean> result) {
        DesignPaint.end();
    }
}
