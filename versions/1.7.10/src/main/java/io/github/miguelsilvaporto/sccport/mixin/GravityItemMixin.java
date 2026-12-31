package io.github.miguelsilvaporto.sccport.mixin;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import io.github.miguelsilvaporto.sccport.gear.gravity.GravityFrame;

/** Buckets, boats and other items that look for their target by themselves. */
@Mixin(Item.class)
public abstract class GravityItemMixin {

    private static final double REACH = 5.0D;

    @Inject(method = "getMovingObjectPositionFromPlayer", at = @At("HEAD"), cancellable = true)
    private void scc$aimFromTheTurnedEyes(World world, EntityPlayer player, boolean liquids,
        CallbackInfoReturnable<MovingObjectPosition> result) {
        if (!GravityFrame.rotated(player)) {
            return;
        }
        Vec3 eye = GravityFrame.above(
            GravityFrame.gravity(player),
            Vec3.createVectorHelper(player.posX, player.posY, player.posZ),
            1.62D - player.yOffset);
        Vec3 look = player.getLook(1.0F);
        Vec3 end = eye.addVector(look.xCoord * REACH, look.yCoord * REACH, look.zCoord * REACH);
        result.setReturnValue(world.func_147447_a(eye, end, liquids, !liquids, false));
    }
}
