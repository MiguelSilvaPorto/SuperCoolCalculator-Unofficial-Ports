package io.github.miguelsilvaporto.sccport.mixin;

import net.minecraft.client.entity.EntityPlayerSP;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import io.github.miguelsilvaporto.sccport.gear.gravity.GravityFrame;

/** The push out of blocks only knows upright players. */
@Mixin(EntityPlayerSP.class)
public abstract class GravityOwnPlayerMixin {

    @Inject(method = "func_145771_j", at = @At("HEAD"), cancellable = true)
    private void scc$noPushWhileTurned(double x, double y, double z, CallbackInfoReturnable<Boolean> result) {
        if (GravityFrame.rotated((EntityPlayerSP) (Object) this)) {
            result.setReturnValue(Boolean.FALSE);
        }
    }
}
