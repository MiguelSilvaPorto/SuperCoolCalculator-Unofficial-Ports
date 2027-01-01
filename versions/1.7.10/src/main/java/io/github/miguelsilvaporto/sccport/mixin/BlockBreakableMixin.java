package io.github.miguelsilvaporto.sccport.mixin;

import net.minecraft.block.Block;
import net.minecraft.block.BlockBreakable;
import net.minecraft.world.IBlockAccess;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import io.github.miguelsilvaporto.sccport.facade.FacadeGlass;

/** Glass draws no face towards a covered cable that shows the same glass. Everything else stays as it is. */
@Mixin(BlockBreakable.class)
public abstract class BlockBreakableMixin {

    @Inject(method = "shouldSideBeRendered", at = @At("HEAD"), cancellable = true)
    private void scc$noFaceTowardsTheSameFacade(IBlockAccess world, int x, int y, int z, int side,
        CallbackInfoReturnable<Boolean> result) {
        if (FacadeGlass.hidesFace(world, x, y, z, (Block) (Object) this, side)) {
            result.setReturnValue(Boolean.FALSE);
        }
    }
}
