package io.github.miguelsilvaporto.sccport;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.event.world.WorldEvent;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;

/**
 * Keeps the network cache honest when chunks or worlds load/unload, and lets a player break a
 * single connector part (or only the cable) from a cable block instead of losing the whole thing.
 */
public class NetworkEvents {

    @SubscribeEvent
    public void onChunkLoad(final ChunkEvent.Load event) {
        Chunk chunk = event.getChunk();
        final World world = chunk == null ? null : chunk.worldObj;
        if (world == null) {
            return;
        }
        final int chunkX = chunk.xPosition;
        final int chunkZ = chunk.zPosition;
        if (!world.isRemote) {
            NetworkCache.invalidateChunk(world, chunkX, chunkZ);
            return;
        }
        final int[] lastCoords = { Integer.MIN_VALUE, Integer.MIN_VALUE };
        final Chunk[] lastChunk = { null };
        ChunkBorderRedraw.markCableBorders((x, y, z) -> {
            int cx = x >> 4;
            int cz = z >> 4;
            if (cx != lastCoords[0] || cz != lastCoords[1]) {
                lastCoords[0] = cx;
                lastCoords[1] = cz;
                try {
                    lastChunk[0] = world.getChunkFromChunkCoords(cx, cz);
                } catch (Throwable ignored) {
                    lastChunk[0] = null;
                }
            }
            Chunk current = lastChunk[0];
            if (current == null) {
                return false;
            }
            Block block = current.getBlock(x & 15, y, z & 15);
            return block instanceof BlockCable && BlockCable.hasCable(current.getBlockMetadata(x & 15, y, z & 15));
        }, world::markBlockRangeForRenderUpdate, chunkX, chunkZ);
    }

    @SubscribeEvent
    public void onChunkUnload(ChunkEvent.Unload event) {
        Chunk chunk = event.getChunk();
        World world = chunk == null ? null : chunk.worldObj;
        if (world != null && !world.isRemote) {
            NetworkCache.invalidateChunk(world, chunk.xPosition, chunk.zPosition);
        }
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        if (event.world != null && !event.world.isRemote) {
            NetworkCache.invalidate(event.world);
        }
    }

    @SubscribeEvent
    public void onWorldLoad(WorldEvent.Load event) {
        if (event.world != null && !event.world.isRemote) {
            NetworkCache.invalidate(event.world);
        }
    }

    @SubscribeEvent
    public void onLeftClick(PlayerInteractEvent event) {
        if (event.action != PlayerInteractEvent.Action.LEFT_CLICK_BLOCK || event.world == null
            || event.world.isRemote
            || event.entityPlayer == null
            || !event.entityPlayer.capabilities.isCreativeMode) {
            return;
        }
        if (handlePartBreak(event.world, event.x, event.y, event.z, event.entityPlayer)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onBreak(BlockEvent.BreakEvent event) {
        if (event.isCanceled() || event.world == null || event.world.isRemote || event.getPlayer() == null) {
            return;
        }
        if (handlePartBreak(event.world, event.x, event.y, event.z, event.getPlayer())) {
            event.setCanceled(true);
        }
    }

    private static boolean handlePartBreak(World world, int x, int y, int z, EntityPlayer player) {
        Block block = world.getBlock(x, y, z);
        if (!(block instanceof BlockCable)) {
            return false;
        }
        TileEntityCable cable = BlockCable.cableAt(world, x, y, z);
        if (cable == null || cable.partCount() <= 0) {
            return false;
        }
        int part = BlockCable.hitPartByRay(world, x, y, z, player);
        return ((BlockCable) block).breakHit(world, x, y, z, part, player);
    }
}
