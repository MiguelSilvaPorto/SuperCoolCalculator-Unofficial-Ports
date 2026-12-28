package io.github.miguelsilvaporto.sccport.client.sparks;

import net.minecraft.client.particle.EntityFlameFX;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * The game's flame with a size (1.21 SMALL_FLAME is half a flame) and as blue soul fire. 1.7.10 has
 * no picture of the soul flame, and its orange one cannot be tinted blue: a soul flame is a round
 * white frame of particles.png in the soul fire colours, bright at first and darker at the end.
 */
@SideOnly(Side.CLIENT)
public final class FlameFX extends EntityFlameFX {

    static final int SOUL_FRAME = 4;
    private final float scale;
    private final boolean soul;

    public FlameFX(World world, double x, double y, double z, double vx, double vy, double vz, float scale,
        boolean soul) {
        super(world, x, y, z, vx, vy, vz);
        this.scale = scale;
        this.soul = soul;
        if (soul) {
            setParticleTextureIndex(SOUL_FRAME);
            colour(0.0F);
        }
    }

    /** Soul fire: 0xC4FBFF when born, 0x1FA9C9 at the end. */
    static int soulRgb(float progress) {
        float p = Math.max(0.0F, Math.min(1.0F, progress));
        int red = Math.round(0xC4 + (0x1F - 0xC4) * p);
        int green = Math.round(0xFB + (0xA9 - 0xFB) * p);
        int blue = Math.round(0xFF + (0xC9 - 0xFF) * p);
        return red << 16 | green << 8 | blue;
    }

    private void colour(float progress) {
        int rgb = soulRgb(progress);
        setRBGColorF((rgb >> 16 & 255) / 255.0F, (rgb >> 8 & 255) / 255.0F, (rgb & 255) / 255.0F);
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (soul) {
            colour(particleAge / (float) particleMaxAge);
        }
    }

    @Override
    public void renderParticle(Tessellator tessellator, float partialTicks, float rotationX, float rotationXZ,
        float rotationZ, float rotationYZ, float rotationXY) {
        // The parent works out its own size from the size at birth, so the view vectors are scaled.
        super.renderParticle(
            tessellator,
            partialTicks,
            rotationX * scale,
            rotationXZ * scale,
            rotationZ * scale,
            rotationYZ * scale,
            rotationXY * scale);
    }
}
