/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Behaviour follows Minecraft 1.21.1 EndRodParticle; spark frames are the existing 1.7.10
 * particles.png frames 160..167 used by EntityFireworkSparkFX.
 */
package io.github.miguelsilvaporto.sccport.client.sparks;

import net.minecraft.client.particle.EntityFX;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.sparks.SparkMath;

/** End rod particle on the 1.7.10 particle layer, using the vanilla spark frames. */
@SideOnly(Side.CLIENT)
public final class EndRodFX extends EntityFX {

    public EndRodFX(World world, double x, double y, double z, double motionX, double motionY, double motionZ) {
        super(world, x, y, z);
        this.motionX = motionX;
        this.motionY = motionY;
        this.motionZ = motionZ;
        this.particleGravity = 0.0F;
        this.particleMaxAge = SparkMath.endRodLifetime(this.rand.nextFloat());
        this.particleScale = SparkMath.endRodScale(this.particleScale);
        this.setParticleTextureIndex(167);
        this.setRBGColorF(1.0F, 1.0F, 1.0F);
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
        this.motionY -= SparkMath.END_ROD_FALL;
        this.posX += this.motionX;
        this.posY += this.motionY;
        this.posZ += this.motionZ;
        this.motionX *= SparkMath.END_ROD_FRICTION;
        this.motionY *= SparkMath.END_ROD_FRICTION;
        this.motionZ *= SparkMath.END_ROD_FRICTION;
        this.setParticleTextureIndex(167 - Math.min(7, this.particleAge * 8 / this.particleMaxAge));
        int end = SparkMath.END_ROD_END_RGB;
        this.setRBGColorF(
            SparkMath.endRodChannel(
                this.particleRed,
                (end >> 16 & 0xFF) / 255.0F,
                this.particleAge,
                this.particleMaxAge),
            SparkMath.endRodChannel(
                this.particleGreen,
                (end >> 8 & 0xFF) / 255.0F,
                this.particleAge,
                this.particleMaxAge),
            SparkMath
                .endRodChannel(this.particleBlue, (end & 0xFF) / 255.0F, this.particleAge, this.particleMaxAge));
        this.setAlphaF(SparkMath.endRodAlpha(this.particleAge, this.particleMaxAge));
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
