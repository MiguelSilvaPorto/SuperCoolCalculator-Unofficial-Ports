package io.github.miguelsilvaporto.sccport.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.Vec3;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import io.github.miguelsilvaporto.sccport.gear.gravity.GravityFrame;
import io.github.miguelsilvaporto.sccport.gear.gravity.GravityWalk;

/** Walking, jumping and looking of a turned player. */
@Mixin(EntityLivingBase.class)
public abstract class GravityLivingMixin {

    @Shadow
    protected boolean isJumping;

    @Inject(method = "moveEntityWithHeading", at = @At("HEAD"), cancellable = true)
    private void scc$walkOnTheSurface(float strafe, float forward, CallbackInfo info) {
        if (GravityWalk.travel(this, strafe, forward)) {
            info.cancel();
        }
    }

    @Inject(method = "moveEntityWithHeading", at = @At("TAIL"))
    private void scc$lookForAWall(float strafe, float forward, CallbackInfo info) {
        GravityWalk.afterTravel(this, strafe, forward, isJumping);
    }

    @Inject(method = "jump", at = @At("HEAD"), cancellable = true)
    private void scc$jumpOffTheSurface(CallbackInfo info) {
        if (GravityWalk.jump(this)) {
            info.cancel();
        }
    }

    @Inject(method = "getLook", at = @At("RETURN"), cancellable = true)
    private void scc$lookIntoTheWorld(float partial, CallbackInfoReturnable<Vec3> result) {
        Entity self = (Entity) (Object) this;
        if (GravityFrame.localLook(self)) {
            result.setReturnValue(GravityFrame.toWorld(GravityFrame.gravity(self), result.getReturnValue()));
        }
    }
}
