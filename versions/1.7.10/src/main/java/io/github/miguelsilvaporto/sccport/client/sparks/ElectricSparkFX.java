/*
 * Part of Super Cool Calculator (Unofficial Port).
 * The electric spark of Minecraft 1.21.1: a quarter of the given velocity, gone after two or three ticks. It is
 * drawn with the 1.7.10 spark frames 160..167.
 */
package io.github.miguelsilvaporto.sccport.client.sparks;

import net.minecraft.client.particle.EntityFX;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.sparks.SparkMath;

/** Electric spark particle on the 1.7.10 particle layer. */
@SideOnly(Side.CLIENT)
public final class ElectricSparkFX extends EntityFX {

    public ElectricSparkFX(World world, double x, double y, double z, double motionX, double motionY, double motionZ) {
        super(world, x, y, z);
        this.motionX = motionX * SparkMath.ELECTRIC_SPARK_VELOCITY_SCALE;
        this.motionY = motionY * SparkMath.ELECTRIC_SPARK_VELOCITY_SCALE;
        this.motionZ = motionZ * SparkMath.ELECTRIC_SPARK_VELOCITY_SCALE;
        this.particleGravity = 0.0F;
        this.particleMaxAge = SparkMath.electricSparkLifetime(this.rand.nextFloat());
        this.particleScale = SparkMath.electricSparkScale(this.particleScale);
        this.setParticleTextureIndex(167);
        this.setRBGColorF(1.0F, 0.9F, 1.0F);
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
        this.posX += this.motionX;
        this.posY += this.motionY;
        this.posZ += this.motionZ;
        this.motionX *= SparkMath.ELECTRIC_SPARK_FRICTION;
        this.motionY *= SparkMath.ELECTRIC_SPARK_FRICTION;
        this.motionZ *= SparkMath.ELECTRIC_SPARK_FRICTION;
        this.setParticleTextureIndex(167 - Math.min(7, this.particleAge * 8 / this.particleMaxAge));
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
