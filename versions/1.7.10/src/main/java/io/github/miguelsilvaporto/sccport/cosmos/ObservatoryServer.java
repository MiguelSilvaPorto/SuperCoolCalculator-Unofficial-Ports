/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server answer of the Stellar Observatory report, adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), network/ObservatoryPayload.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** Rate limits per player (20 ticks, 5 on window change) and answers with the report tag. */
final class ObservatoryServer {

    private static final class Asked {

        long tick;
        int window;
    }

    private static final Map<UUID, Asked> ASKED = new HashMap<UUID, Asked>();

    private ObservatoryServer() {}

    static void clear() {
        ASKED.clear();
    }

    static void answer(EntityPlayerMP player, TileEntityObservatory tile, int window) {
        if (player == null || tile == null || player.worldObj == null || player.worldObj.isRemote) {
            return;
        }
        World world = player.worldObj;
        if (!world.blockExists(tile.xCoord, tile.yCoord, tile.zCoord)
            || !(world.getTileEntity(tile.xCoord, tile.yCoord, tile.zCoord) instanceof TileEntityObservatory)) {
            return;
        }
        if (!SccSecurity.inReach(player, world, tile.xCoord, tile.yCoord, tile.zCoord)
            || !SccSecurity.check(player, world, tile.xCoord, tile.yCoord, tile.zCoord, SccSecurity.Right.TAKE)) {
            return;
        }
        int win = Math.max(0, Math.min(2, window));
        long now = world.getTotalWorldTime();
        UUID id = player.getUniqueID();
        Asked previous = ASKED.get(id);
        if (previous != null) {
            long wait = previous.window == win ? 20L : 5L;
            if (now - previous.tick < wait && now >= previous.tick) {
                return;
            }
        }
        if (ASKED.size() > 256) {
            Iterator<Map.Entry<UUID, Asked>> iterator = ASKED.entrySet()
                .iterator();
            while (iterator.hasNext() && ASKED.size() > 128) {
                iterator.next();
                iterator.remove();
            }
        }
        Asked entry = new Asked();
        entry.tick = now;
        entry.window = win;
        ASKED.put(id, entry);
        NetworkView view = NetworkCache.view(world, tile.xCoord, tile.yCoord, tile.zCoord);
        if (view != null) {
            view.keepFresh(tile);
        }
        NBTTagCompound report = ObservatoryReport.build(world, view, tile, win);
        CosmosNetwork.sendObservatory(player, tile.xCoord, tile.yCoord, tile.zCoord, win, report);
    }
}
