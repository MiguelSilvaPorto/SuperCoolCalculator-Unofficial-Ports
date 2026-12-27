/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Behaviour follows Minecraft 1.21.1 ElectricSparkParticle; the 1.7.10 spark frames 160..167
 * are reused and tinted from white toward electric blue.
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
        this.motionX = motionX;
        this.motionY = motionY;
        this.motionZ = motionZ;
        this.particleGravity = 0.0F;
        this.particleMaxAge = SparkMath.electricSparkLifetime(this.rand.nextFloat());
        this.particleScale = SparkMath.electricSparkScale(this.particleScale);
        this.setParticleTextureIndex(167);
        this.setRBGColorF(1.0F, 1.0F, 1.0F);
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
        this.motionX = SparkMath.frictionStep(this.motionX);
        this.motionY = SparkMath.frictionStep(this.motionY);
        this.motionZ = SparkMath.frictionStep(this.motionZ);
        this.particleAge++;
        float progress = this.particleAge / (float) this.particleMaxAge;
        int frame = 167 - Math.min(7, this.particleAge * 8 / this.particleMaxAge);
        int rgb = SparkMath.fadeFromWhite(SparkMath.ELECTRIC_SPARK_END_RGB, progress);
        this.setParticleTextureIndex(frame);
        this.setRBGColorF((rgb >> 16 & 0xFF) / 255.0F, (rgb >> 8 & 0xFF) / 255.0F, (rgb & 0xFF) / 255.0F);
        this.setAlphaF(SparkMath.sparkAlpha(this.particleAge, this.particleMaxAge));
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
