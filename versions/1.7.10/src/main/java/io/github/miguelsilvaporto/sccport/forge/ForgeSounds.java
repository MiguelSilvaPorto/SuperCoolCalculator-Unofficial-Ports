package io.github.miguelsilvaporto.sccport.forge;

import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.sparks.StarBurstPayload;

/** Sound and burst effects of the Star Forge (server side; 1.7.10 sends them to nearby clients). */
public final class ForgeSounds {

    public static final String LASER = "forge_laser";
    public static final String CHARGE = "forge_charge";
    public static final String COMPLETE = "forge_complete";
    public static final String SUPERNOVA = "forge_supernova";
    public static final String COLLAPSE = "forge_collapse";

    private ForgeSounds() {}

    public static String soundName(String key) {
        return SccPort.MODID + ":" + key;
    }

    public static void play(World world, double x, double y, double z, String key, float volume, float pitch) {
        if (world == null || world.isRemote || key == null) {
            return;
        }
        world.playSoundEffect(x, y, z, soundName(key), volume, pitch);
    }

    /** Burst kinds 0 harvester formed, 1 forge formed, 2 normal, 3 supernova, 4 collapse. */
    public static void burst(World world, double x, double y, double z, int kind) {
        StarBurstPayload.send(world, x, y, z, kind);
    }

    public static int burstKind(ForgeRecipe.Event event) {
        if (event == ForgeRecipe.Event.SUPERNOVA) {
            return 3;
        }
        if (event == ForgeRecipe.Event.COLLAPSE) {
            return 4;
        }
        return 2;
    }
}
