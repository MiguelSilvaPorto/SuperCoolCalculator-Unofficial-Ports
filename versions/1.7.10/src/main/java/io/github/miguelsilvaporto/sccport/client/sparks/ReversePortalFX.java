/*
 * Part of Super Cool Calculator (Unofficial Port).
 * The reverse portal spark of Minecraft 1.21.1: purple, starts at rest, speeds up and shrinks for three seconds.
 */
package io.github.miguelsilvaporto.sccport.client.sparks;

import net.minecraft.client.particle.EntityFX;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.sparks.SparkMath;

/** Reverse portal particle on the 1.7.10 particle layer (vanilla portal cloud frames). */
@SideOnly(Side.CLIENT)
public final class ReversePortalFX extends EntityFX {

    private final float baseScale;

    public ReversePortalFX(World world, double x, double y, double z, double motionX, double motionY, double motionZ) {
        super(world, x, y, z);
        this.motionX = motionX;
        this.motionY = motionY;
        this.motionZ = motionZ;
        this.particleGravity = 0.0F;
        this.particleMaxAge = SparkMath.reversePortalLifetime(this.rand.nextFloat());
        this.baseScale = SparkMath.reversePortalScale(this.rand.nextFloat());
        this.particleScale = this.baseScale;
        float shade = this.rand.nextFloat() * 0.6F + 0.4F;
        this.setRBGColorF(shade * 0.9F, shade * 0.3F, shade);
        this.setParticleTextureIndex(this.rand.nextInt(8));
        this.setAlphaF(1.0F);
    }

    @Override
    public void onUpdate() {
        this.prevPosX = this.posX;
        this.prevPosY = this.posY;
        this.prevPosZ = this.posZ;
        if (this.particleAge++ >= this.particleMaxAge) {
            this.setDead();
            return;
        }
        this.posX += SparkMath.reversePortalStep(this.motionX, this.particleAge, this.particleMaxAge);
        this.posY += SparkMath.reversePortalStep(this.motionY, this.particleAge, this.particleMaxAge);
        this.posZ += SparkMath.reversePortalStep(this.motionZ, this.particleAge, this.particleMaxAge);
        this.particleScale = this.baseScale
            * SparkMath.reversePortalScaleFactor(this.particleAge / (float) this.particleMaxAge);
    }

    @Override
    public int getBrightnessForRender(float partialTicks) {
        return 0xF000F0;
    }

    @Override
    public int getFXLayer() {
        return 0;
    }
}
