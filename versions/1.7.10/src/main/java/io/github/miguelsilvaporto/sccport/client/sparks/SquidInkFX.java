package io.github.miguelsilvaporto.sccport.client.sparks;

import net.minecraft.client.particle.EntityFX;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * A black puff of ink as in 1.21 (friction 0.92, sinking slowly in air, fading in its second half).
 * The specks that float in water, used here before, are blue and die at once outside of water.
 */
@SideOnly(Side.CLIENT)
public final class SquidInkFX extends EntityFX {

    /** quadSize 0.5 of 1.21; the game multiplies particleScale by 0.1. */
    static final float SCALE = 5.0F;

    public SquidInkFX(World world, double x, double y, double z, double vx, double vy, double vz) {
        super(world, x, y, z);
        this.motionX = vx;
        this.motionY = vy;
        this.motionZ = vz;
        this.noClip = true;
        this.particleScale = SCALE;
        this.particleMaxAge = lifetime(this.rand.nextFloat());
        this.setRBGColorF(0.0F, 0.0F, 0.0F);
        this.setParticleTextureIndex(7);
    }

    static int lifetime(float random01) {
        return (int) (6.0D / (random01 * 0.8D + 0.2D));
    }

    static float alpha(int age, int lifetime) {
        return age > lifetime / 2 ? 1.0F - (float) (age - lifetime / 2) / lifetime : 1.0F;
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
        this.moveEntity(this.motionX, this.motionY, this.motionZ);
        this.motionX *= 0.92D;
        this.motionY = this.motionY * 0.92D - 0.0074D;
        this.motionZ *= 0.92D;
        this.setParticleTextureIndex(7 - Math.min(7, this.particleAge * 8 / this.particleMaxAge));
        this.setAlphaF(alpha(this.particleAge, this.particleMaxAge));
    }
}
