/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Behaviour follows Minecraft 1.21.1 ReversePortalParticle: it starts at the given point, moves
 * away to start + velocity over its life, fades from white to portal purple and shrinks.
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

    private final double startX;
    private final double startY;
    private final double startZ;
    private final float baseScale;

    public ReversePortalFX(World world, double x, double y, double z, double motionX, double motionY, double motionZ) {
        super(world, x, y, z);
        this.startX = x;
        this.startY = y;
        this.startZ = z;
        this.motionX = motionX;
        this.motionY = motionY;
        this.motionZ = motionZ;
        this.particleGravity = 0.0F;
        this.particleMaxAge = SparkMath.reversePortalLifetime(this.rand.nextFloat());
        this.baseScale = SparkMath.reversePortalScale(this.rand.nextFloat());
        this.particleScale = this.baseScale;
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
        float progress = this.particleAge / (float) this.particleMaxAge;
        this.posX = this.startX + SparkMath.reversePortalOffset(this.motionX, progress);
        this.posY = this.startY + SparkMath.reversePortalOffset(this.motionY, progress);
        this.posZ = this.startZ + SparkMath.reversePortalOffset(this.motionZ, progress);
        this.particleAge++;
        float next = this.particleAge / (float) this.particleMaxAge;
        this.particleScale = this.baseScale * SparkMath.reversePortalScaleFactor(next);
        int frame = 7 - Math.min(7, this.particleAge * 8 / this.particleMaxAge);
        int rgb = SparkMath.fadeFromWhite(SparkMath.REVERSE_PORTAL_END_RGB, next);
        this.setParticleTextureIndex(frame);
        this.setRBGColorF((rgb >> 16 & 0xFF) / 255.0F, (rgb >> 8 & 0xFF) / 255.0F, (rgb & 0xFF) / 255.0F);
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
