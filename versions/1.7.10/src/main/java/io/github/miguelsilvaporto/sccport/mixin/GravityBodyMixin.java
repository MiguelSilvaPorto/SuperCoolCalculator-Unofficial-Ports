package io.github.miguelsilvaporto.sccport.mixin;

import net.minecraft.client.renderer.entity.RendererLivingEntity;
import net.minecraft.entity.EntityLivingBase;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import io.github.miguelsilvaporto.sccport.client.gear.GravityClient;

/** The drawn body stands on the surface. */
@Mixin(RendererLivingEntity.class)
public abstract class GravityBodyMixin {

    @Inject(method = "renderLivingAt", at = @At("TAIL"))
    private void scc$standOnTheSurface(EntityLivingBase entity, double x, double y, double z, CallbackInfo info) {
        GravityClient.turnBody(entity);
    }
}
