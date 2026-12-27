/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server side of the tier-upgrade effect adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/UpgradeEffect.java: a 19-tick shot announces the effect at tick 0,
 * plays level-up at tick 2 and the chime at tick 18. The particle animation itself is made by
 * the client UpgradeFxClient after the 64-block UpgradeFxMessage.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.tier;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.sound.SccSoundEvents;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;
import io.github.miguelsilvaporto.sccport.sound.SoundCues;
import io.github.miguelsilvaporto.sccport.sparks.UpgradeFxMessage;

/** Sound and particle burst of a tier upgrade. */
public final class UpgradeEffect {

    public static final String SOUND_ANVIL = SccSoundEvents.VANILLA_ANVIL_USE;
    public static final String SOUND_LEVEL_UP = SccSoundEvents.VANILLA_LEVELUP;
    public static final String SOUND_CHIME = SccSoundEvents.AMETHYST_CHIME;
    public static final int LENGTH = 19;
    public static final int MAX_RUNNING = 24;

    private static final List<Shot> RUNNING = new ArrayList<Shot>();

    private UpgradeEffect() {}

    public static void play(World world, int x, int y, int z, int fromColor, int toColor, float step) {
        if (!(world instanceof net.minecraft.world.WorldServer) || RUNNING.size() >= MAX_RUNNING) {
            return;
        }
        int blockId = 0;
        int meta = 0;
        if (world.blockExists(x, y, z)) {
            net.minecraft.block.Block block = world.getBlock(x, y, z);
            if (block != null) {
                blockId = net.minecraft.block.Block.getIdFromBlock(block);
                meta = world.getBlockMetadata(x, y, z);
            }
        }
        RUNNING.add(new Shot(world, x, y, z, fromColor & 0xFFFFFF, toColor & 0xFFFFFF, step, blockId, meta));
    }

    /** Called once per server tick; cheap and silent when no shot is running. */
    public static void tickServer() {
        if (RUNNING.isEmpty()) {
            return;
        }
        Iterator<Shot> iterator = RUNNING.iterator();
        while (iterator.hasNext()) {
            Shot shot = iterator.next();
            if (shot.world.isRemote || !shot.world.blockExists(shot.x, shot.y, shot.z)) {
                iterator.remove();
                continue;
            }
            frame(shot);
            if (++shot.age > LENGTH) {
                iterator.remove();
            }
        }
    }

    public static void clear() {
        RUNNING.clear();
    }

    public static int running() {
        return RUNNING.size();
    }

    private static void frame(Shot shot) {
        World world = shot.world;
        double px = shot.x + 0.5D;
        double py = shot.y + 0.5D;
        double pz = shot.z + 0.5D;
        if (shot.age == 0) {
            if (shot.blockId != 0) {
                world.playAuxSFX(2001, shot.x, shot.y, shot.z, shot.blockId + (shot.meta << 12));
            }
            UpgradeFxMessage.send(world, shot.x, shot.y, shot.z, shot.from, shot.to);
            ServerSounds.playAt(world, px, py, pz, SoundCues.UPGRADE_EFFECT_ANVIL);
        }
        if (shot.age == 2) {
            ServerSounds.playAt(world, px, py, pz, SoundCues.upgradeLevel(shot.step));
        }
        if (shot.age == 18) {
            ServerSounds.playAt(world, px, py, pz, SoundCues.upgradeChime(shot.step));
        }
    }

    private static final class Shot {

        final World world;
        final int x;
        final int y;
        final int z;
        final int from;
        final int to;
        final float step;
        final int blockId;
        final int meta;
        int age;

        Shot(World world, int x, int y, int z, int from, int to, float step, int blockId, int meta) {
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
            this.from = from;
            this.to = to;
            this.step = step;
            this.blockId = blockId;
            this.meta = meta;
        }
    }
}
