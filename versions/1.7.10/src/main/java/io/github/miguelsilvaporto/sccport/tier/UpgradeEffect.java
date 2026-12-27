package io.github.miguelsilvaporto.sccport.tier;

import net.minecraft.block.Block;
import net.minecraft.world.World;

/**
 * Sound and break-particle burst for a tier upgrade. Adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), {@code de/scc/calculator/network/UpgradeEffect.java} and
 * {@code client/UpgradeFxClient.java}.
 *
 * The original schedules sounds at ticks 0, 2 and 18 (anvil use, player level-up, amethyst chime)
 * and a 19-tick colour-transition particle wave. 1.7.10 has no amethyst chime and no dust
 * transition particle, so the port plays the three corresponding sounds at once and asks the
 * server to send the vanilla block-break burst (event 2001) for the fresh block; the coloured wave
 * is documented in the study as a visible difference.
 */
public final class UpgradeEffect {

    public static final String SOUND_ANVIL = io.github.miguelsilvaporto.sccport.sound.SccSoundEvents.VANILLA_ANVIL_USE;
    public static final String SOUND_LEVEL_UP = io.github.miguelsilvaporto.sccport.sound.SccSoundEvents.VANILLA_LEVELUP;
    public static final String SOUND_CHIME = io.github.miguelsilvaporto.sccport.sound.SccSoundEvents.AMETHYST_CHIME;

    private UpgradeEffect() {}

    public static void play(World world, int x, int y, int z, int fromColor, int toColor, float step) {
        if (world == null || world.isRemote) {
            return;
        }
        Block fresh = world.getBlock(x, y, z);
        if (fresh != null) {
            int meta = world.getBlockMetadata(x, y, z);
            world.playAuxSFX(2001, x, y, z, Block.getIdFromBlock(fresh) + (meta << 12));
        }
        double px = x + 0.5D;
        double py = y + 0.5D;
        double pz = z + 0.5D;
        io.github.miguelsilvaporto.sccport.sound.ServerSounds
            .playAt(world, px, py, pz, io.github.miguelsilvaporto.sccport.sound.SoundCues.UPGRADE_EFFECT_ANVIL);
        io.github.miguelsilvaporto.sccport.sound.ServerSounds
            .playAt(world, px, py, pz, io.github.miguelsilvaporto.sccport.sound.SoundCues.upgradeLevel(step));
        io.github.miguelsilvaporto.sccport.sound.ServerSounds
            .playAt(world, px, py, pz, io.github.miguelsilvaporto.sccport.sound.SoundCues.upgradeChime(step));
    }
}
