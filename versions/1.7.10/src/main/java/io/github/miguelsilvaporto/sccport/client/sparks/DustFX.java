/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Moving, sized, coloured dust like Minecraft 1.21.1 DustParticle and
 * DustColorTransitionParticle, using the existing 1.7.10 reddust cloud frames 0..7.
 */
package io.github.miguelsilvaporto.sccport.client.sparks;

import net.minecraft.client.particle.EntityFX;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.sparks.SparkMath;

/**
 * Dust particle with true motion (1.7.10 reddust ignored velocity), colour/size and optional
 * colour transition. No collision; gravity zero; friction 0.96.
 */
@SideOnly(Side.CLIENT)
public final class DustFX extends EntityFX {

    private final int fromRgb;
    private final int toRgb;
    private final boolean fade;

    public DustFX(World world, double x, double y, double z, double motionX, double motionY, double motionZ, int rgb,
        float size, int endRgb, boolean fade) {
        super(world, x, y, z);
        this.motionX = SparkMath.dustVelocity(motionX);
        this.motionY = SparkMath.dustVelocity(motionY);
        this.motionZ = SparkMath.dustVelocity(motionZ);
        this.particleGravity = 0.0F;
        this.fromRgb = SparkMath.maskRgb(rgb);
        this.toRgb = SparkMath.maskRgb(endRgb);
        this.fade = fade;
        this.particleScale = SparkMath.dustScale(this.particleScale, size);
        this.particleMaxAge = SparkMath.dustLifetime(this.rand.nextFloat(), size);
        this.setParticleTextureIndex(7);
        applyColor(0.0F);
        this.setAlphaF(1.0F);
    }

    @Override
    public void onUpdate() {
        this.prevPosX = this.posX;
        this.prevPosY = this.posY;
        this.prevPosZ = this.posZ;
        if (this.particleAge >= this.particleMaxAge) {
            this.setDead();
            return;
        }
        this.posX += this.motionX;
        this.posY += this.motionY;
        this.posZ += this.motionZ;
        this.motionX = SparkMath.dustFrictionStep(this.motionX);
        this.motionY = SparkMath.dustFrictionStep(this.motionY);
        this.motionZ = SparkMath.dustFrictionStep(this.motionZ);
        this.particleAge++;
        int frame = 7 - Math.min(7, this.particleAge * 8 / this.particleMaxAge);
        this.setParticleTextureIndex(frame);
        applyColor(this.particleAge / (float) this.particleMaxAge);
    }

    private void applyColor(float progress) {
        int rgb = fade ? SparkMath.lerpRgb(fromRgb, toRgb, SparkMath.transitionFactor(progress)) : fromRgb;
        this.setRBGColorF((rgb >> 16 & 0xFF) / 255.0F, (rgb >> 8 & 0xFF) / 255.0F, (rgb & 0xFF) / 255.0F);
    }

    @Override
    public int getFXLayer() {
        return 0;
    }
}
