package io.github.miguelsilvaporto.sccport.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import io.github.miguelsilvaporto.sccport.gear.gravity.GravityFrame;

/** The body of a turned player lies along the surface; everybody else is left alone. */
@Mixin(Entity.class)
public abstract class GravityEntityMixin {

    @Shadow
    public double posX;
    @Shadow
    public double posY;
    @Shadow
    public double posZ;
    @Shadow
    public float width;
    @Shadow
    public float height;
    @Shadow
    public float yOffset;
    @Shadow
    public float fallDistance;
    @Shadow
    public World worldObj;
    @Shadow
    @Final
    public AxisAlignedBB boundingBox;

    @Shadow
    public abstract float getEyeHeight();

    @Inject(method = "setPosition", at = @At("HEAD"), cancellable = true)
    private void scc$bodyAlongTheSurface(double x, double y, double z, CallbackInfo info) {
        Entity self = (Entity) (Object) this;
        if (!GravityFrame.rotated(self)) {
            return;
        }
        ForgeDirection down = GravityFrame.gravity(self);
        posX = x;
        posY = y;
        posZ = z;
        boundingBox.setBB(
            GravityFrame.box(
                down,
                GravityFrame.above(down, Vec3.createVectorHelper(x, y, z), -yOffset),
                width,
                height));
        info.cancel();
    }

    @Inject(method = "moveEntity", at = @At("RETURN"))
    private void scc$placeOfTheFeet(double x, double y, double z, CallbackInfo info) {
        Entity self = (Entity) (Object) this;
        if (!GravityFrame.rotated(self)) {
            return;
        }
        ForgeDirection down = GravityFrame.gravity(self);
        Vec3 at = GravityFrame.above(down, GravityFrame.feet(down, boundingBox), yOffset);
        posX = at.xCoord;
        posY = at.yCoord;
        posZ = at.zCoord;
        fallDistance = 0.0F;
    }

    @Inject(method = "isEntityInsideOpaqueBlock", at = @At("HEAD"), cancellable = true)
    private void scc$headAtTheOtherEnd(CallbackInfoReturnable<Boolean> result) {
        Entity self = (Entity) (Object) this;
        if (GravityFrame.rotated(self)) {
            ForgeDirection down = GravityFrame.gravity(self);
            Vec3 eye = GravityFrame.above(down, Vec3.createVectorHelper(posX, posY, posZ), getEyeHeight());
            result.setReturnValue(
                Boolean.valueOf(
                    worldObj
                        .getBlock(
                            MathHelper.floor_double(eye.xCoord),
                            MathHelper.floor_double(eye.yCoord),
                            MathHelper.floor_double(eye.zCoord))
                        .isNormalCube()));
        }
    }
}
