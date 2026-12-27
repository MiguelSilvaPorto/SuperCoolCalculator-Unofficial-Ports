package io.github.miguelsilvaporto.sccport;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;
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
    public void onChunkLoad(ChunkEvent.Load event) {
        World world = event.getChunk() == null ? null : event.getChunk().worldObj;
        if (world == null) {
            return;
        }
        if (!world.isRemote) {
            NetworkCache.invalidate(world);
            return;
        }
        int minX = event.getChunk().xPosition << 4;
        int minZ = event.getChunk().zPosition << 4;
        world.markBlockRangeForRenderUpdate(minX - 1, 0, minZ - 1, minX, 255, minZ + 16);
        world.markBlockRangeForRenderUpdate(minX + 15, 0, minZ - 1, minX + 16, 255, minZ + 16);
        world.markBlockRangeForRenderUpdate(minX - 1, 0, minZ - 1, minX + 16, 255, minZ);
        world.markBlockRangeForRenderUpdate(minX - 1, 0, minZ + 15, minX + 16, 255, minZ + 16);
    }

    @SubscribeEvent
    public void onChunkUnload(ChunkEvent.Unload event) {
        World world = event.getChunk() == null ? null : event.getChunk().worldObj;
        if (world != null && !world.isRemote) {
            NetworkCache.invalidate(world);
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
