/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Visible-only, change-only, throttled monitor sync. The original only called sync() when a
 * displayed number changed; clients in 1.7.10 are reached with a small packet so a monitor with
 * nobody within view distance sends nothing and never loads a chunk.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.terminal.network.CraftingTerminalNetwork;
import io.github.miguelsilvaporto.sccport.terminal.network.MonitorSyncMessage;

/** Sends a monitor display snapshot to the players that can see it. */
public final class MonitorSync {

    private MonitorSync() {}

    public static List<EntityPlayerMP> visiblePlayers(World world, int x, int y, int z) {
        if (world == null || world.isRemote || world.playerEntities == null || !world.blockExists(x, y, z)) {
            return Collections.emptyList();
        }
        List<EntityPlayerMP> result = null;
        for (Object each : world.playerEntities) {
            if (!(each instanceof EntityPlayerMP)) {
                continue;
            }
            EntityPlayer player = (EntityPlayer) each;
            if (player.worldObj != world) {
                continue;
            }
            if (!MonitorReach.canSee(x, y, z, player.posX, player.posY, player.posZ)) {
                continue;
            }
            if (result == null) {
                result = new ArrayList<EntityPlayerMP>(2);
            }
            result.add((EntityPlayerMP) player);
        }
        return result == null ? Collections.<EntityPlayerMP>emptyList() : result;
    }

    public static boolean flush(World world, int x, int y, int z, int side, MonitorKind kind, NBTTagCompound display,
        MonitorSyncTracker tracker) {
        if (world == null || world.isRemote || display == null || tracker == null || kind == null) {
            return false;
        }
        if (!tracker.isDirty()) {
            return false;
        }
        long now = world.getTotalWorldTime();
        List<EntityPlayerMP> players = visiblePlayers(world, x, y, z);
        if (!tracker.canSend(now, !players.isEmpty())) {
            return false;
        }
        MonitorSyncMessage message = new MonitorSyncMessage(x, y, z, side, kind.ordinal(), display);
        for (EntityPlayerMP player : players) {
            CraftingTerminalNetwork.sendMonitorSync(player, message);
        }
        tracker.sent(now);
        return true;
    }

    /** Notes a display snapshot (change-only) and sends it when someone can see it and the gap passed. */
    public static boolean noteAndFlush(World world, int x, int y, int z, int side, MonitorKind kind,
        StorageMonitorState state) {
        if (state == null) {
            return false;
        }
        NBTTagCompound display = state.displayTag();
        state.syncTracker()
            .note(display);
        return flush(world, x, y, z, side, kind, display, state.syncTracker());
    }

    public static boolean noteAndFlush(World world, int x, int y, int z, int side, MonitorKind kind,
        CalculatorMonitorState state) {
        if (state == null) {
            return false;
        }
        NBTTagCompound display = state.displayTag();
        state.syncTracker()
            .note(display);
        return flush(world, x, y, z, side, kind, display, state.syncTracker());
    }

    /** Marks a state dirty after a click; the sender decides when it is really sent. */
    public static void note(StorageMonitorState state) {
        if (state != null) {
            state.syncTracker()
                .note(state.displayTag());
        }
    }

    public static void note(CalculatorMonitorState state) {
        if (state != null) {
            state.syncTracker()
                .note(state.displayTag());
        }
    }
}
