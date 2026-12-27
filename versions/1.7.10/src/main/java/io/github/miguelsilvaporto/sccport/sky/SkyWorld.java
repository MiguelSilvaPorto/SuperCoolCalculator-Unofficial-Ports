package io.github.miguelsilvaporto.sccport.sky;

import net.minecraft.world.World;

/**
 * Sky dimension rule in 1.7.10. The original checks the dimension type's sky light, ceiling,
 * overworld effects location and the {@code scc:sky_objects} tag; 1.7.10 has none of these, so
 * only the Overworld (dimension 0, surface world without a ceiling) has the five objects.
 * Other dimensions keep their own sky untouched and harvesters report {@code nodim}.
 */
public final class SkyWorld {

    private SkyWorld() {}

    public static boolean isSkyWorld(World world) {
        return world != null && world.provider != null
            && world.provider.dimensionId == 0
            && world.provider.isSurfaceWorld()
            && !world.provider.hasNoSky;
    }
}
