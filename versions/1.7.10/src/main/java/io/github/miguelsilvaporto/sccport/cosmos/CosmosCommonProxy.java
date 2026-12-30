/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server side proxy of the cosmos package; never loads client-only classes.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

/** Server side no-op implementations of the client hooks. */
public class CosmosCommonProxy {

    public void preInit() {}

    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        return null;
    }

    public void receiveStarSync(String log, String stats, String fresh) {}

    public void receiveObservatory(int x, int y, int z, int window, NBTTagCompound data) {}

    public void receiveOrbit(int entityId, int packed) {}

    public void openStarLog() {}
}
