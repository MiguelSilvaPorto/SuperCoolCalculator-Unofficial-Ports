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

import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidAmount;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidCodec;

/** Builds and sends scanner snapshots; validates distance, loading and permissions. */
public final class ScannerServer {

    public static final double RANGE = 16.0D;
    /** Far below the 2 MB a packet to the client may hold. */
    public static final int DATA_LIMIT = 1000000;

    private ScannerServer() {}

    /** Sends a new view to an open window, when the player may still look at the block. */
    public static boolean refresh(EntityPlayer player, int x, int y, int z, int part, int face) {
        World world = player.worldObj;
        return world.blockExists(x, y, z) && player.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) <= RANGE * RANGE
            && world.canMineBlock(player, x, y, z)
            && send(player, world, x, y, z, part, face, false);
    }

    /** False when the block has neither an inventory nor a tank. */
    static boolean send(EntityPlayer player, World world, int x, int y, int z, int part, int face, boolean open) {
        if (player == null || world == null) {
            return false;
        }
        if (!SccSecurity.check(player, world, x, y, z, SccSecurity.Right.TAKE)) {
            return false;
        }
        ScannerContents.Result result;
        try {
            result = ScannerContents.read(world, x, y, z, part, face);
        } catch (RuntimeException e) {
            // A foreign inventory that breaks while it is read is reported like a block without one.
            return false;
        }
        if (!result.found()) {
            return false;
        }
        if (player instanceof EntityPlayerMP) {
            byte[][] encoded = encode(result, DATA_LIMIT);
            ToolsNetwork.sendTo(
                new ScannerViewMessage(x, y, z, part, face, open, result.title(), encoded[0], encoded[1]),
                (EntityPlayerMP) player);
        }
        return true;
    }

    /** Encodes items and fluids; of a view that is too large the smallest amounts are left out. */
    public static byte[][] encode(ScannerContents.Result result, int limit) {
        List<Map.Entry<ItemKey, Long>> items = new ArrayList<Map.Entry<ItemKey, Long>>(
            result.items()
                .entrySet());
        byte[] fluids = TerminalFluidCodec
            .encodeResult(TerminalFluidAmount.sorted(result.fluids(), 0), TerminalFluidCodec.REGISTRY, limit / 2)
            .getData();
        while (true) {
            Map<ItemKey, Long> part = new LinkedHashMap<ItemKey, Long>();
            for (Map.Entry<ItemKey, Long> entry : items) {
                part.put(entry.getKey(), entry.getValue());
            }
            byte[] data = TerminalItemCodec.encode(part);
            if (data.length + fluids.length <= limit || items.isEmpty()) {
                return new byte[][] { data, fluids };
            }
            items = items.subList(0, items.size() / 2);
        }
    }
}
