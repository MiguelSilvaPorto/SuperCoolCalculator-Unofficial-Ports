/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Behaviour follows Minecraft 1.21.1 FlashParticle: one big, short, full-bright white light
 * that shrinks and fades in four ticks; it uses the existing 1.7.10 white cloud frame.
 */
package io.github.miguelsilvaporto.sccport.client.sparks;

import net.minecraft.client.particle.EntityFX;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.sparks.SparkMath;

/** One big short light. */
@SideOnly(Side.CLIENT)
public final class FlashFX extends EntityFX {

    public FlashFX(World world, double x, double y, double z) {
        super(world, x, y, z);
        this.motionX = 0.0D;
        this.motionY = 0.0D;
        this.motionZ = 0.0D;
        this.particleGravity = 0.0F;
        this.particleMaxAge = SparkMath.flashLifetime();
        this.particleScale = SparkMath.FLASH_BASE_SCALE;
        this.setParticleTextureIndex(7);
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
        this.particleAge++;
        float progress = this.particleAge / (float) this.particleMaxAge;
        this.particleScale = SparkMath.FLASH_BASE_SCALE * SparkMath.flashScaleFactor(progress);
        this.setAlphaF(SparkMath.flashAlpha(progress));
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
