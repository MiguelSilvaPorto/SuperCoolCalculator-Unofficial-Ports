/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client hooks of the cosmos package (shooting stars, configuration).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos.client;

import net.minecraftforge.common.MinecraftForge;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public final class CosmosClient {

    private CosmosClient() {}

    public static void init() {
        ShootingStars.register();
        StarLogToast.register();
        MinecraftForge.EVENT_BUS.register(new OrbitRenderer());
    }
}
