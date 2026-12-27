/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server side scanner validation and payload assembly adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), network/ScannerRefreshPayload.java and network/ScannerViewPayload.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.tools;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidAmount;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidCodec;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey;

/** Builds and sends scanner snapshots; validates distance, loading and permissions. */
public final class ScannerServer {

    public static final double RANGE = 16.0D;
    /** Leave room for the position, side, face, title and length ints in the 32 KiB custom payload. */
    public static final int DATA_LIMIT = 26000;

    private ScannerServer() {}

    public static boolean refresh(EntityPlayerMP player, int x, int y, int z, int side, int face) {
        if (player == null || player.worldObj == null) {
            return false;
        }
        return refreshInWorld(player, player.worldObj, x, y, z, side, face);
    }

    public static boolean refreshInWorld(EntityPlayer player, World world, int x, int y, int z, int side, int face) {
        if (player == null || world == null || !ScannerRefreshMessage.validSide(side)
            || !ScannerRefreshMessage.validSide(face)) {
            return false;
        }
        if (!world.blockExists(x, y, z)) {
            return false;
        }
        try {
            if (!world.canMineBlock(player, x, y, z)) {
                return false;
            }
        } catch (RuntimeException ignored) {
            return false;
        }
        if (player.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) > RANGE * RANGE) {
            return false;
        }
        ScannerContents.Result result = ScannerContents.read(world, x, y, z, side);
        if (!result.found()) {
            return false;
        }
        sendView(player, x, y, z, side, face, false, result);
        return true;
    }

    /** Sends a scan to a player (only EntityPlayerMP receives packets). */
    public static boolean sendView(EntityPlayer player, int x, int y, int z, int side, int face, boolean open,
        ScannerContents.Result result) {
        if (player == null || result == null || !result.found()) {
            return false;
        }
        if (!(player instanceof EntityPlayerMP)) {
            return false;
        }
        byte[][] encoded = encode(result, DATA_LIMIT);
        ToolsNetwork.sendTo(
            new ScannerViewMessage(x, y, z, side, face, open, result.title(), encoded[0], encoded[1]),
            (EntityPlayerMP) player);
        return true;
    }

    /** Encodes items and fluids, trimming the lowest-count entries until the combined data fits. */
    public static byte[][] encode(ScannerContents.Result result, int dataLimit) {
        int limit = Math.max(64, dataLimit);
        List<Map.Entry<ItemKey, Long>> itemEntries = new ArrayList<Map.Entry<ItemKey, Long>>(
            result == null ? new ArrayList<Map.Entry<ItemKey, Long>>() : result.items().entrySet());
        List<TerminalFluidAmount> fluidEntries = result == null ? new ArrayList<TerminalFluidAmount>()
            : TerminalFluidAmount.sorted(result.fluids(), 0);
        // result.items() is count-descending; the last entry is the lowest count and is trimmed first.
        while (true) {
            Map<ItemKey, Long> items = new LinkedHashMap<ItemKey, Long>();
            for (Map.Entry<ItemKey, Long> entry : itemEntries) {
                items.put(entry.getKey(), entry.getValue());
            }
            byte[] itemBytes = TerminalItemCodec.encode(items);
            if (itemBytes.length > limit && !itemEntries.isEmpty()) {
                itemEntries.remove(itemEntries.size() - 1);
                continue;
            }
            int fluidLimit = Math.max(1, limit - itemBytes.length);
            List<TerminalFluidAmount> fluidPart = new ArrayList<TerminalFluidAmount>(fluidEntries);
            byte[] fluidBytes = TerminalFluidCodec.encodeResult(
                fluidPart,
                TerminalFluidCodec.REGISTRY,
                fluidLimit).getData();
            while (itemBytes.length + fluidBytes.length > limit && !fluidPart.isEmpty()) {
                fluidPart.remove(fluidPart.size() - 1);
                fluidBytes = TerminalFluidCodec.encodeResult(
                    fluidPart,
                    TerminalFluidCodec.REGISTRY,
                    fluidLimit).getData();
            }
            if (itemBytes.length + fluidBytes.length <= limit) {
                return new byte[][] { itemBytes, fluidBytes };
            }
            if (!itemEntries.isEmpty()) {
                itemEntries.remove(itemEntries.size() - 1);
                continue;
            }
            return new byte[][] { itemBytes, fluidBytes };
        }
    }
}
