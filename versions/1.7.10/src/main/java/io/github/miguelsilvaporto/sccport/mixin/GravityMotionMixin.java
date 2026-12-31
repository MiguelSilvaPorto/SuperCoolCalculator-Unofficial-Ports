package io.github.miguelsilvaporto.sccport.mixin;

import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.util.Vec3;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import io.github.miguelsilvaporto.sccport.gear.gravity.GravityFrame;

/** The server hears where the feet are; the eyes of a turned player are not above them. */
@Mixin(EntityClientPlayerMP.class)
public abstract class GravityMotionMixin {

    @Unique
    private double[] scc$kept;

    @Inject(method = "sendMotionUpdates", at = @At("HEAD"))
    private void scc$sayTheFeet(CallbackInfo info) {
        EntityClientPlayerMP self = (EntityClientPlayerMP) (Object) this;
        if (!GravityFrame.rotated(self)) {
            return;
        }
        Vec3 feet = GravityFrame.feet(GravityFrame.gravity(self), self.boundingBox);
        scc$kept = new double[] { self.posX, self.posY, self.posZ, self.boundingBox.minY };
        self.posX = feet.xCoord;
        self.posY = feet.yCoord + 1.62D;
        self.posZ = feet.zCoord;
        self.boundingBox.minY = feet.yCoord;
    }

    @Inject(method = "sendMotionUpdates", at = @At("RETURN"))
    private void scc$backToTheEyes(CallbackInfo info) {
        if (scc$kept != null) {
            EntityClientPlayerMP self = (EntityClientPlayerMP) (Object) this;
            self.posX = scc$kept[0];
            self.posY = scc$kept[1];
            self.posZ = scc$kept[2];
            self.boundingBox.minY = scc$kept[3];
            scc$kept = null;
        }
    }
}
