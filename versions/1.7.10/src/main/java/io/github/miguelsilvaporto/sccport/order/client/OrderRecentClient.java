/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Recent orders client state adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file client/RecentOrdersClient.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.ClientNetwork;
import io.github.miguelsilvaporto.sccport.order.OrderNetwork;
import io.github.miguelsilvaporto.sccport.order.OrderRecentHistory;
import io.github.miguelsilvaporto.sccport.order.OrderRecentLine;
import io.github.miguelsilvaporto.sccport.order.OrderRecentRequestMessage;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Client side holder of the player's recent orders and the requests that refresh them. */
@SideOnly(Side.CLIENT)
public final class OrderRecentClient {

    private static volatile List<OrderRecentLine> lines = Collections.emptyList();
    private static volatile int revision;

    private OrderRecentClient() {}

    public static void request(int x, int y, int z) {
        OrderNetwork.sendToServer(OrderRecentRequestMessage.get(x, y, z), ClientNetwork.player());
    }

    public static void forget(int x, int y, int z, ItemKey key) {
        if (key == null) {
            return;
        }
        OrderNetwork.sendToServer(OrderRecentRequestMessage.forget(x, y, z, key.toStack(1)), ClientNetwork.player());
    }

    public static void receive(List<OrderRecentLine> incoming) {
        lines = incoming == null ? Collections.<OrderRecentLine>emptyList()
            : Collections.unmodifiableList(new ArrayList<OrderRecentLine>(incoming));
        revision++;
    }

    public static List<OrderRecentLine> lines() {
        return lines;
    }

    public static OrderRecentLine find(ItemKey key) {
        return OrderRecentHistory.find(lines, key);
    }

    public static int revision() {
        return revision;
    }

    public static void clear() {
        lines = Collections.emptyList();
        revision++;
    }
}
