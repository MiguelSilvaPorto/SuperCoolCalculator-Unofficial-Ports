/*
 * Part of Super Cool Calculator (Unofficial Port).
 * No natural monster spawns near a lit Mini Sun, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), gear/MiniSunBlockEntity.java onSpawnCheck and gear/GadgetLights.java sunNear.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle;

import net.minecraft.entity.EnumCreatureType;
import net.minecraftforge.event.world.WorldEvent;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Cancels monster spawn attempts within 16 blocks of a lit Mini Sun. */
public final class MiniSunSpawnGuard {

    @SubscribeEvent
    public void onPotentialSpawns(WorldEvent.PotentialSpawns event) {
        if (event == null || event.world == null || event.type != EnumCreatureType.monster) {
            return;
        }
        if (SunLights.spawnBlocked(event.world, event.x, event.y, event.z)) {
            event.setCanceled(true);
        }
    }
}
