/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server handler of chunked editor requests: reassembles, validates reach, permissions, text
 * size and save rate, then saves the plan or updates the watch list. Adapted from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX), network/LogicEditPayload.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.logic;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** Validating server side handler for editor packets. */
public final class LogicEditHandler implements IMessageHandler<LogicEditPayload, IMessage> {

    private static final int MAX_PENDING = 64;
    private static final long STALE_MS = 15000L;
    private static final long SAVE_INTERVAL_TICKS = 5L;
    private static final Map<UUID, Long> LAST_SAVE = new HashMap<UUID, Long>();
    private static final Map<String, Assembly> PENDING = new HashMap<String, Assembly>();

    private static final class Assembly {

        final UUID player;
        final int x;
        final int y;
        final int z;
        final int mode;
        final int parts;
        final String[] data;
        int received;
        final long at;

        Assembly(UUID player, int x, int y, int z, int mode, int parts) {
            this.player = player;
            this.x = x;
            this.y = y;
            this.z = z;
            this.mode = mode;
            this.parts = parts;
            this.data = new String[parts];
            this.at = System.currentTimeMillis();
        }
    }

    @Override
    public IMessage onMessage(final LogicEditPayload message, MessageContext ctx) {
        if (message == null || !message.isValid() || ctx == null || ctx.side != Side.SERVER) {
            return null;
        }
        try {
            final EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            if (player == null) {
                return null;
            }
            final int x = message.x();
            final int y = message.y();
            final int z = message.z();
            final int mode = message.mode();
            final int id = message.id();
            final int part = message.part();
            final int parts = message.parts();
            final String data = message.data();
            LogicOrders.enqueueServer(new Runnable() {

                @Override
                public void run() {
                    try {
                        receive(player, x, y, z, mode, id, part, parts, data);
                    } catch (Throwable error) {
                        // forged or stale editor packets must never disconnect a player
                    }
                }
            });
        } catch (RuntimeException ignored) {
            // ignored
        }
        return null;
    }

    private static void receive(EntityPlayerMP player, int x, int y, int z, int mode, int id, int part, int parts,
        String data) {
        if (player == null) {
            return;
        }
        clean();
        String key = player.getUniqueID() + "#" + id;
        Assembly assembly = PENDING.get(key);
        if (assembly == null) {
            if (PENDING.size() >= MAX_PENDING) {
                return;
            }
            assembly = new Assembly(player.getUniqueID(), x, y, z, mode, parts);
            PENDING.put(key, assembly);
        }
        if (assembly.x != x || assembly.y != y || assembly.z != z || assembly.mode != mode || assembly.parts != parts) {
            PENDING.remove(key);
            return;
        }
        if (assembly.data[part] != null) {
            return;
        }
        assembly.data[part] = data;
        assembly.received++;
        if (assembly.received != assembly.parts) {
            return;
        }
        PENDING.remove(key);
        StringBuilder base64 = new StringBuilder();
        for (String piece : assembly.data) {
            if (piece == null) {
                return;
            }
            base64.append(piece);
            if (base64.length() > 520000) {
                return;
            }
        }
        String text = LogicEditPayload.decodeTextOnly(base64.toString());
        if (text == null) {
            return;
        }
        apply(player, x, y, z, mode, text);
    }

    private static void apply(EntityPlayerMP player, int x, int y, int z, int mode, String text) {
        World world = player.worldObj;
        if (world == null || world.isRemote) {
            return;
        }
        if (mode == LogicEditPayload.ROUTE_RECIPES) {
            if (text.length() > 256 || !LogicAccess.inReach(player, x, y, z)
                || !world.blockExists(x, y, z)
                || !(world.getTileEntity(x, y, z) instanceof TileEntityLogicCalculator)) {
                return;
            }
            if (!LogicAccess.mayEdit(player, (TileEntityLogicCalculator) world.getTileEntity(x, y, z))) {
                return;
            }
            try {
                NetworkView view = NetworkCache.view(world, x, y, z);
                if (view == null) {
                    return;
                }
                String recipes = LogicOrders.routeRecipes(world, view, text);
                LogicNetwork.sendRouteRecipes(player, x, y, z, text, recipes);
            } catch (RuntimeException ignored) {
                // ignore broken networks
            }
            return;
        }
        if (mode == LogicEditPayload.CLOSE) {
            if (world.blockExists(x, y, z)) {
                TileEntity tile = world.getTileEntity(x, y, z);
                if (tile instanceof TileEntityLogicCalculator) {
                    ((TileEntityLogicCalculator) tile).unwatch(player);
                }
            }
            return;
        }
        if (!LogicAccess.inReach(player, x, y, z)) {
            return;
        }
        if (!world.blockExists(x, y, z)) {
            return;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof TileEntityLogicCalculator)) {
            return;
        }
        TileEntityLogicCalculator calculator = (TileEntityLogicCalculator) tile;
        if (mode == LogicEditPayload.PING) {
            if (LogicAccess.mayEdit(player, calculator)) {
                calculator.watch(player);
            }
            return;
        }
        if (mode != LogicEditPayload.SAVE) {
            return;
        }
        long now = world.getTotalWorldTime();
        UUID playerId = player.getUniqueID();
        Long last = LAST_SAVE.get(playerId);
        if (last != null && now >= last.longValue() && now - last.longValue() < SAVE_INTERVAL_TICKS) {
            return;
        }
        LAST_SAVE.put(playerId, Long.valueOf(now));
        if (LAST_SAVE.size() > 256) {
            cleanSaves();
        }
        if (text.length() > LogicPlan.MAX_TEXT) {
            return;
        }
        if (!LogicAccess.mayEdit(player, calculator)) {
            LogicNetwork.sendSaved(player, x, y, z, "rights");
            return;
        }
        String error = calculator.applyFromEditor(player, text);
        LogicNetwork.sendSaved(player, x, y, z, error == null ? "" : error);
    }

    private static void cleanSaves() {
        MinecraftServer server = null;
        try {
            server = MinecraftServer.getServer();
        } catch (Throwable ignored) {
            server = null;
        }
        if (server == null || server.getConfigurationManager() == null) {
            LAST_SAVE.clear();
            return;
        }
        Iterator<UUID> iterator = LAST_SAVE.keySet()
            .iterator();
        while (iterator.hasNext()) {
            UUID id = iterator.next();
            boolean online = false;
            try {
                for (Object value : server.getConfigurationManager().playerEntityList) {
                    if (value instanceof EntityPlayerMP && id != null
                        && id.equals(((EntityPlayerMP) value).getUniqueID())) {
                        online = true;
                        break;
                    }
                }
            } catch (RuntimeException ignored) {
                online = true;
            }
            if (!online) {
                iterator.remove();
            }
        }
    }

    private static void clean() {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<String, Assembly>> iterator = PENDING.entrySet()
            .iterator();
        while (iterator.hasNext()) {
            if (now - iterator.next()
                .getValue().at > STALE_MS) {
                iterator.remove();
            }
        }
    }

    /** Visible for tests: clears save throttle and pending chunks. */
    static void resetForTests() {
        LAST_SAVE.clear();
        PENDING.clear();
    }
}
