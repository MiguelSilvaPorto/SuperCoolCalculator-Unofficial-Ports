package io.github.miguelsilvaporto.sccport.forge;

import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import io.github.miguelsilvaporto.sccport.SccPort;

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

    /** Burst kinds 2 normal, 3 supernova, 4 collapse; kind 1 is the forming pulse. */
    public static void burst(World world, double x, double y, double z, int kind) {
        if (!(world instanceof WorldServer)) {
            return;
        }
        WorldServer server = (WorldServer) world;
        if (kind == 1) {
            server.func_147487_a("enchantmenttable", x, y, z, 40, 1.2D, 0.4D, 1.2D, 0.15D);
            server.func_147487_a("portal", x, y, z, 20, 0.8D, 0.5D, 0.8D, 0.2D);
        } else if (kind == 3) {
            server.func_147487_a("hugeexplosion", x, y, z, 2, 0.4D, 0.4D, 0.4D, 0.05D);
            server.func_147487_a("flame", x, y, z, 80, 2.5D, 1.5D, 2.5D, 0.25D);
            server.func_147487_a("portal", x, y, z, 60, 2.0D, 1.5D, 2.0D, 0.4D);
        } else if (kind == 4) {
            server.func_147487_a("portal", x, y, z, 100, 2.4D, 2.0D, 2.4D, 0.6D);
            server.func_147487_a("largesmoke", x, y, z, 30, 2.0D, 1.2D, 2.0D, 0.05D);
            server.func_147487_a("hugeexplosion", x, y, z, 1, 0.2D, 0.2D, 0.2D, 0.02D);
        } else {
            server.func_147487_a("enchantmenttable", x, y, z, 40, 1.0D, 0.8D, 1.0D, 0.15D);
            server.func_147487_a("portal", x, y, z, 20, 0.8D, 0.6D, 0.8D, 0.15D);
        }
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
