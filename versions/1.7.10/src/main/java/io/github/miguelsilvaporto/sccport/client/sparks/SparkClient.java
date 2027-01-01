/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client particle factory for the four 1.21.1 spark particles, moving dust and the closest
 * 1.7.10 vanilla particle for the other original kinds. All particles go through the game's
 * EffectRenderer layers; no texture is bound or left behind here.
 */
package io.github.miguelsilvaporto.sccport.client.sparks;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.EntityBubbleFX;
import net.minecraft.client.particle.EntityCritFX;
import net.minecraft.client.particle.EntityDiggingFX;
import net.minecraft.client.particle.EntityEnchantmentTableParticleFX;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.particle.EntityFlameFX;
import net.minecraft.client.particle.EntityLargeExplodeFX;
import net.minecraft.client.particle.EntityPortalFX;
import net.minecraft.client.particle.EntitySmokeFX;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.star.StarRender;
import io.github.miguelsilvaporto.sccport.sparks.SparkKind;
import io.github.miguelsilvaporto.sccport.sparks.SparkMath;
import io.github.miguelsilvaporto.sccport.sparks.SparkMessage;

/** Builds 1.7.10 client particles from a validated burst. */
@SideOnly(Side.CLIENT)
public final class SparkClient {

    private SparkClient() {}

    /** Entry point of SparkMessage (called on the client thread by the proxy). */
    public static void receive(SparkMessage message) {
        if (message == null || !message.isValid()) {
            return;
        }
        SparkKind kind = message.kind();
        if (kind == null) {
            return;
        }
        if (message.star() && !StarRender.anim()) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.theWorld == null) {
            return;
        }
        spawnBurst(
            minecraft.theWorld,
            kind,
            message.x(),
            message.y(),
            message.z(),
            message.count(),
            message.spreadX(),
            message.spreadY(),
            message.spreadZ(),
            message.speed(),
            message.color(),
            message.size(),
            message.star());
    }

    /** A burst with the original 1.21 distribution; count 0 is one fixed-velocity particle. */
    public static void spawnBurst(World world, SparkKind kind, double x, double y, double z, int count, double spreadX,
        double spreadY, double spreadZ, double speed, int rgb, float size, boolean star) {
        if (world == null || kind == null || count < 0) {
            return;
        }
        if (star && !StarRender.anim()) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.theWorld == null || minecraft.effectRenderer == null) {
            return;
        }
        // The original forces the bursts of its star machines: the game's particle setting does not thin them out.
        int setting = star ? 0 : particleSetting(minecraft);
        if (setting >= 2) {
            return;
        }
        if (count == 0) {
            if (setting == 1 && world.rand.nextInt(3) == 0) {
                return;
            }
            spawnRaw(
                minecraft,
                world,
                kind,
                x,
                y,
                z,
                spreadX * speed,
                spreadY * speed,
                spreadZ * speed,
                rgb,
                size,
                rgb,
                false);
            return;
        }
        int safeCount = Math.min(count, SparkMath.MAX_COUNT);
        for (int i = 0; i < safeCount; i++) {
            if (setting == 1 && world.rand.nextInt(3) == 0) {
                continue;
            }
            double px = x + world.rand.nextGaussian() * spreadX;
            double py = y + world.rand.nextGaussian() * spreadY;
            double pz = z + world.rand.nextGaussian() * spreadZ;
            double vx = world.rand.nextGaussian() * speed;
            double vy = world.rand.nextGaussian() * speed;
            double vz = world.rand.nextGaussian() * speed;
            spawnRaw(minecraft, world, kind, px, py, pz, vx, vy, vz, rgb, size, rgb, false);
        }
    }

    /** One exact client particle (renderers and entity trails), respecting the game setting. */
    public static void spawn(World world, SparkKind kind, double x, double y, double z, double vx, double vy, double vz,
        int rgb, float size) {
        if (world == null || kind == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.theWorld == null || minecraft.effectRenderer == null) {
            return;
        }
        if (!allowed(minecraft, world)) {
            return;
        }
        spawnRaw(minecraft, world, kind, x, y, z, vx, vy, vz, rgb, size, rgb, false);
    }

    /** A flame of another size (0.5 is the 1.21 SMALL_FLAME) or the blue soul fire flame. */
    public static void flame(World world, double x, double y, double z, double vx, double vy, double vz, float scale,
        boolean soul) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (world == null || minecraft == null || minecraft.theWorld == null || minecraft.effectRenderer == null) {
            return;
        }
        if (allowed(minecraft, world)) {
            minecraft.effectRenderer.addEffect(new FlameFX(world, x, y, z, vx, vy, vz, scale, soul));
        }
    }

    /** Moving/tinted dust with DustParticleOptions colour and size. */
    public static void dust(World world, double x, double y, double z, double vx, double vy, double vz, int rgb,
        float size) {
        if (world == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.theWorld == null || minecraft.effectRenderer == null) {
            return;
        }
        if (!allowed(minecraft, world)) {
            return;
        }
        spawnRaw(minecraft, world, SparkKind.DUST, x, y, z, vx, vy, vz, rgb, size, rgb, false);
    }

    /**
     * One vanilla block-digging crumb (the 1.7.10 form of 1.21 BlockParticleOption): the block's
     * own icon with the game's particle setting, colour multiplier and gravity. It goes through
     * EffectRenderer's terrain layer, so no texture is bound here.
     */
    public static void blockCrack(World world, Block block, int metadata, int side, double x, double y, double z,
        double vx, double vy, double vz, int blockX, int blockY, int blockZ) {
        if (world == null || block == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.theWorld == null || minecraft.effectRenderer == null) {
            return;
        }
        if (!allowed(minecraft, world)) {
            return;
        }
        EntityDiggingFX crumb = new EntityDiggingFX(world, x, y, z, vx, vy, vz, block, metadata, side);
        crumb.applyColourMultiplier(blockX, blockY, blockZ);
        minecraft.effectRenderer.addEffect(crumb);
    }

    /** Dust with DustColorTransitionOptions from -> to colour over its life. */
    public static void dustFade(World world, double x, double y, double z, double vx, double vy, double vz, int fromRgb,
        int toRgb, float size) {
        if (world == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.theWorld == null || minecraft.effectRenderer == null) {
            return;
        }
        if (!allowed(minecraft, world)) {
            return;
        }
        spawnRaw(minecraft, world, SparkKind.DUST, x, y, z, vx, vy, vz, fromRgb, size, toRgb, true);
    }

    private static boolean allowed(Minecraft minecraft, World world) {
        int setting = particleSetting(minecraft);
        if (setting >= 2) {
            return false;
        }
        if (setting <= 0) {
            return true;
        }
        return SparkMath.particleAllowed(setting, world.rand.nextInt(3));
    }

    private static int particleSetting(Minecraft minecraft) {
        if (minecraft == null || minecraft.gameSettings == null) {
            return 0;
        }
        return minecraft.gameSettings.particleSetting;
    }

    private static void spawnRaw(Minecraft minecraft, World world, SparkKind kind, double x, double y, double z,
        double vx, double vy, double vz, int rgb, float size, int toRgb, boolean fade) {
        EntityFX effect;
        switch (kind) {
            case END_ROD:
                effect = new EndRodFX(world, x, y, z, vx, vy, vz);
                break;
            case ELECTRIC_SPARK:
                effect = new ElectricSparkFX(world, x, y, z, vx, vy, vz);
                break;
            case REVERSE_PORTAL:
                effect = new ReversePortalFX(world, x, y, z, vx, vy, vz);
                break;
            case FLASH:
                effect = new FlashFX(world, x, y, z);
                break;
            case DUST:
                effect = new DustFX(world, x, y, z, vx, vy, vz, rgb, size, toRgb, fade);
                break;
            case EXPLOSION:
                // "explosion" of 1.21 is the large one; its velocity x is the size argument.
                effect = new EntityLargeExplodeFX(minecraft.getTextureManager(), world, x, y, z, vx, vy, vz);
                break;
            case LARGE_SMOKE:
                effect = new EntitySmokeFX(world, x, y, z, vx, vy, vz, 2.5F);
                break;
            case SQUID_INK:
                effect = new SquidInkFX(world, x, y, z, vx, vy, vz);
                break;
            case SOUL_FIRE_FLAME:
                effect = new FlameFX(world, x, y, z, vx, vy, vz, 1.0F, true);
                break;
            case FLAME:
                effect = new EntityFlameFX(world, x, y, z, vx, vy, vz);
                break;
            case ENCHANT:
            case WAX_ON:
                effect = new EntityEnchantmentTableParticleFX(world, x, y, z, vx, vy, vz);
                break;
            case CRIT:
                effect = new EntityCritFX(world, x, y, z, vx, vy, vz);
                break;
            case GLOW: {
                EntityCritFX glow = new EntityCritFX(world, x, y, z, vx, vy, vz);
                glow.setRBGColorF(0.2F, 0.65F, 1.0F);
                glow.setParticleTextureIndex(66);
                effect = glow;
                break;
            }
            case PORTAL:
                effect = new EntityPortalFX(world, x, y, z, vx, vy, vz);
                break;
            case BUBBLE:
                effect = new EntityBubbleFX(world, x, y, z, vx, vy, vz);
                break;
            default:
                effect = null;
                break;
        }
        if (effect != null) {
            minecraft.effectRenderer.addEffect(effect);
        }
    }
}
