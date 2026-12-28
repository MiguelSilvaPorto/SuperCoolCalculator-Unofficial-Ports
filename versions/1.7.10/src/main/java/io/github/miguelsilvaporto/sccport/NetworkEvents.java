package io.github.miguelsilvaporto.sccport;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.event.world.WorldEvent;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.security.BlockSecurityTerminal;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.terminal.BlockMonitor;
import io.github.miguelsilvaporto.sccport.terminal.BlockTerminalPanel;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPanelState;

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
        if (event.world.blockExists(event.x, event.y, event.z)
            && event.world.getBlock(event.x, event.y, event.z) instanceof BlockCable) {
            TileEntity tile = event.world.getTileEntity(event.x, event.y, event.z);
            if (tile instanceof TileEntityCable && ((TileEntityCable) tile).partCount() > 0) {
                if (!SccSecurity.checkBreak(event.entityPlayer, event.world, event.x, event.y, event.z, tile)) {
                    deny(event);
                    return;
                }
            }
        }
        if (handlePartBreak(event.world, event.x, event.y, event.z, event.entityPlayer)) {
            deny(event);
        }
    }

    /** 1.7.10 Forge checks useBlock/useItem; keep the canceled flag too when the event supports it. */
    public static void deny(PlayerInteractEvent event) {
        if (event == null) {
            return;
        }
        event.useBlock = PlayerInteractEvent.Result.DENY;
        event.useItem = PlayerInteractEvent.Result.DENY;
        cancel(event);
    }

    /** Cancels a Forge event, with a fallback for headless tests without FML's bytecode transform. */
    public static void cancel(cpw.mods.fml.common.eventhandler.Event event) {
        if (event == null) {
            return;
        }
        try {
            event.setCanceled(true);
        } catch (IllegalArgumentException ignored) {
            try {
                java.lang.reflect.Field canceled = cpw.mods.fml.common.eventhandler.Event.class
                    .getDeclaredField("isCanceled");
                canceled.setAccessible(true);
                canceled.setBoolean(event, true);
            } catch (ReflectiveOperationException secondary) {
                // Best effort for a stripped test runtime.
            }
        }
    }

    @SubscribeEvent
    public void onBreak(BlockEvent.BreakEvent event) {
        if (event.isCanceled() || event.world == null || event.world.isRemote || event.getPlayer() == null) {
            return;
        }
        if (event.world.blockExists(event.x, event.y, event.z)) {
            Block block = event.world.getBlock(event.x, event.y, event.z);
            if (block instanceof BlockCable || NetworkBlocks.isNetworkBlock(block)
                || block instanceof BlockSecurityTerminal
                || io.github.miguelsilvaporto.sccport.parts.PartWrenchLogic.isOwnBlock(block)) {
                TileEntity tile = event.world.getTileEntity(event.x, event.y, event.z);
                if (!SccSecurity.checkBreak(event.getPlayer(), event.world, event.x, event.y, event.z, tile)) {
                    cancel(event);
                    return;
                }
            }
        }
        if (handlePartBreak(event.world, event.x, event.y, event.z, event.getPlayer())) {
            cancel(event);
        }
    }

    @SubscribeEvent
    public void onPlace(BlockEvent.PlaceEvent event) {
        if (event.isCanceled() || event.world == null || event.world.isRemote || event.player == null) {
            return;
        }
        if (!ControllerConfig.get()
            .security()) {
            return;
        }
        Block placed = event.placedBlock;
        if (placed instanceof BlockCable && event.blockSnapshot != null
            && event.blockSnapshot.getReplacedBlock() instanceof BlockCable) {
            // Facade apply/remove and the wrench swap the cable block while keeping its tile;
            // those actions check BUILD (facade) or checkBreak (wrench) themselves.
            return;
        }
        if (!(placed instanceof BlockCable) && !NetworkBlocks.isNetworkBlock(placed)
            && !io.github.miguelsilvaporto.sccport.parts.PartWrenchLogic.isOwnBlock(placed)) {
            return;
        }
        if (!SccSecurity.mayJoin(event.player, event.world, event.x, event.y, event.z)) {
            SccSecurity.say(event.player, "scc.msg.security.denied", new ChatComponentTranslation("scc.right.build"));
            cancel(event);
        }
    }

    @SubscribeEvent
    public void onRightClick(PlayerInteractEvent event) {
        if (event.action != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK || event.world == null
            || event.world.isRemote
            || event.entityPlayer == null) {
            return;
        }
        if (!ControllerConfig.get()
            .security()) {
            return;
        }
        if (!event.world.blockExists(event.x, event.y, event.z)) {
            return;
        }
        Block block = event.world.getBlock(event.x, event.y, event.z);
        if (!(block instanceof BlockCable) && !NetworkBlocks.isNetworkBlock(block)) {
            return;
        }
        if (block instanceof BlockSecurityTerminal) {
            return;
        }
        if (block instanceof BlockCable) {
            TileEntityCable cable = BlockCable.cableAt(event.world, event.x, event.y, event.z);
            int side = BlockCable.hitPartByRay(event.world, event.x, event.y, event.z, event.entityPlayer);
            TerminalPanelState panel = side >= 0 && cable != null ? cable.getPanel(side) : null;
            if (panel != null) {
                if (panel.security()) {
                    return;
                }
                if (!SccSecurity
                    .check(event.entityPlayer, event.world, event.x, event.y, event.z, SccSecurity.Right.TAKE)) {
                    deny(event);
                }
                return;
            }
            if (!SccSecurity
                .check(event.entityPlayer, event.world, event.x, event.y, event.z, SccSecurity.Right.BUILD)) {
                deny(event);
            }
            return;
        }
        if (block instanceof io.github.miguelsilvaporto.sccport.block.BlockStorageTerminal
            || block instanceof io.github.miguelsilvaporto.sccport.terminal.BlockCraftingTerminal
            || block instanceof BlockTerminalPanel
            || block instanceof BlockMonitor) {
            if (!SccSecurity
                .check(event.entityPlayer, event.world, event.x, event.y, event.z, SccSecurity.Right.TAKE)) {
                deny(event);
            }
            return;
        }
        if (!SccSecurity.check(event.entityPlayer, event.world, event.x, event.y, event.z, SccSecurity.Right.BUILD)) {
            deny(event);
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
