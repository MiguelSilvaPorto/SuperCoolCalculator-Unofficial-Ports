/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Per-player recent order service adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * files network/RecentOrders.java and client/RecentOrdersClient.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.storage.MapStorage;

import cpw.mods.fml.common.FMLCommonHandler;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Server side service of the recent orders list stored in the overworld saved data. */
public final class RecentOrders {

    private RecentOrders() {}

    private static RecentOrdersData data(EntityPlayerMP player) {
        try {
            MinecraftServer server = FMLCommonHandler.instance()
                .getMinecraftServerInstance();
            if (server == null && player != null) {
                server = player.mcServer;
            }
            if (server == null) {
                return null;
            }
            World world = server.worldServerForDimension(0);
            if (world == null || world.mapStorage == null) {
                return null;
            }
            MapStorage storage = world.mapStorage;
            WorldSavedData loaded = storage.loadData(RecentOrdersData.class, RecentOrdersData.DATA_NAME);
            if (loaded instanceof RecentOrdersData) {
                return (RecentOrdersData) loaded;
            }
            RecentOrdersData created = new RecentOrdersData(RecentOrdersData.DATA_NAME);
            storage.setData(RecentOrdersData.DATA_NAME, created);
            return created;
        } catch (RuntimeException | LinkageError e) {
            SccPort.LOG.warn("Could not open the recent orders data", e);
            return null;
        }
    }

    private static String playerKey(EntityPlayerMP player) {
        if (player == null) {
            return null;
        }
        try {
            UUID id = player.getUniqueID();
            if (id != null) {
                return id.toString();
            }
        } catch (RuntimeException ignored) {
            // Fall through to the game profile id.
        }
        return player.getGameProfile() == null ? null
            : player.getGameProfile()
                .getId()
                .toString();
    }

    public static List<OrderRecentLine> lines(EntityPlayerMP player) {
        RecentOrdersData store = data(player);
        if (store == null) {
            return Collections.emptyList();
        }
        return store.lines(playerKey(player));
    }

    /** Records a successful order and pushes the updated list to the player. */
    public static void record(EntityPlayerMP player, ItemKey key, long amount) {
        if (player == null || key == null || amount < 1L) {
            return;
        }
        RecentOrdersData store = data(player);
        if (store == null) {
            return;
        }
        try {
            store.record(playerKey(player), key, amount);
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Could not save the recent order", e);
            return;
        }
        send(player);
    }

    public static void forget(EntityPlayerMP player, ItemKey key) {
        if (player == null || key == null) {
            return;
        }
        RecentOrdersData store = data(player);
        if (store == null) {
            return;
        }
        store.forget(playerKey(player), key);
        send(player);
    }

    /** Sends the current list of the player; used on terminal open, record and forget. */
    public static void send(EntityPlayerMP player) {
        if (!isOnline(player)) {
            return;
        }
        try {
            RecentOrdersData store = data(player);
            List<OrderRecentLine> lines = store == null ? Collections.<OrderRecentLine>emptyList()
                : store.lines(playerKey(player));
            byte[] encoded = OrderRecentCodec.encode(lines, OrderWire.REGISTRY);
            OrderNetwork.sendTo(new OrderRecentMessage(encoded), player);
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Could not send the recent orders", e);
        }
    }

    /** Server thread handler for recent list requests and forget operations. */
    public static void handleRequest(EntityPlayerMP player, OrderRecentRequestMessage message) {
        if (player == null || message == null || !message.isValid()) {
            return;
        }
        io.github.miguelsilvaporto.sccport.terminal.ContainerTerminal container = OrderValidation
            .openTerminal(player, message.getX(), message.getY(), message.getZ());
        if (container == null) {
            return;
        }
        if (!SccSecurity.check(
            player,
            container.getWorld(),
            container.getX(),
            container.getY(),
            container.getZ(),
            SccSecurity.Right.ORDER)) {
            return;
        }
        if (!message.isForget()) {
            send(player);
            return;
        }
        ItemStack target = OrderValidation.validTarget(message.getTargetStack());
        if (target == null) {
            return;
        }
        ItemKey key = ItemKey.of(target);
        if (key != null) {
            forget(player, key);
        }
    }

    private static boolean isOnline(EntityPlayerMP player) {
        return player != null && player.playerNetServerHandler != null;
    }
}
