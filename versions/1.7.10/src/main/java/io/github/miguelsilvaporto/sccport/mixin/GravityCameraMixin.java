package io.github.miguelsilvaporto.sccport.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import io.github.miguelsilvaporto.sccport.client.gear.GravityClient;
import io.github.miguelsilvaporto.sccport.gear.gravity.GravityFrame;

/** The camera turns with the player. */
@Mixin(EntityRenderer.class)
public abstract class GravityCameraMixin {

    @Inject(method = "orientCamera", at = @At("TAIL"))
    private void scc$turnWithThePlayer(float partial, CallbackInfo info) {
        GravityClient.turnCamera(Minecraft.getMinecraft().renderViewEntity);
    }

    /** The camera behind the player stops at the wall that is really behind it. */
    @Redirect(
        method = "orientCamera",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/WorldClient;rayTraceBlocks(Lnet/minecraft/util/Vec3;Lnet/minecraft/util/Vec3;)Lnet/minecraft/util/MovingObjectPosition;"))
    private MovingObjectPosition scc$wallBehind(WorldClient world, Vec3 from, Vec3 to) {
        Entity viewer = Minecraft.getMinecraft().renderViewEntity;
        if (GravityFrame.localLook(viewer)) {
            Vec3 way = GravityFrame.toWorld(
                GravityFrame.gravity(viewer),
                to.xCoord - from.xCoord,
                to.yCoord - from.yCoord,
                to.zCoord - from.zCoord);
            to = from.addVector(way.xCoord, way.yCoord, way.zCoord);
        }
        return world.rayTraceBlocks(from, to);
    }
}
