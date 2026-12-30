/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Monitor world events: left click drawer gesture and wall cache invalidation on chunk changes,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), SccEvents.onLeftClickMonitor.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.event.world.WorldEvent;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import io.github.miguelsilvaporto.sccport.block.BlockCable;

/** Server/client hooks for monitor gestures and wall recalculation. */
public final class MonitorEvents {

    @SubscribeEvent
    public void onLeftClick(PlayerInteractEvent event) {
        if (event == null || event.action != PlayerInteractEvent.Action.LEFT_CLICK_BLOCK
            || event.world == null
            || event.entityPlayer == null) {
            return;
        }
        EntityPlayer player = event.entityPlayer;
        // Sneaking + left click breaks the panel normally; creative players break it too.
        if (player.isSneaking() || player.capabilities.isCreativeMode) {
            return;
        }
        World world = event.world;
        if (world.isRemote) {
            return;
        }
        int x = event.x;
        int y = event.y;
        int z = event.z;
        if (!world.blockExists(x, y, z)) {
            return;
        }
        Block block = world.getBlock(x, y, z);
        int side = -1;
        if (block instanceof BlockCable) {
            side = BlockCable.hitPartByRay(world, x, y, z, player);
            if (side < 0) {
                return;
            }
        }
        if (block instanceof BlockMonitor) {
            if (!((BlockMonitor) block).monitorKind()
                .storage()) {
                return;
            }
        } else if (block instanceof BlockCable) {
            MonitorCell cell = MonitorAccess.cellAt(world, x, y, z, side, MonitorKind.STORAGE);
            if (cell == null) {
                return;
            }
        } else {
            return;
        }
        MonitorCell cell = MonitorAccess.cellAt(world, x, y, z, side, MonitorKind.STORAGE);
        if (cell == null) {
            return;
        }
        MonitorCell master = MonitorAccess.masterCell(world, x, y, z, side);
        if (master == null) {
            master = cell;
        }
        StorageMonitorState state = MonitorAccess.storageState(world, master);
        if (state == null || !state.hasWatch()) {
            return;
        }
        io.github.miguelsilvaporto.sccport.NetworkEvents.deny(event);
        if (!world.isRemote) {
            MonitorActions.leftClickStorage(world, player, x, y, z, side);
        }
    }

    @SubscribeEvent
    public void onChunkLoad(ChunkEvent.Load event) {
        MonitorWalls.changed();
    }

    @SubscribeEvent
    public void onChunkUnload(ChunkEvent.Unload event) {
        MonitorWalls.changed();
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        MonitorWalls.changed();
    }
}
