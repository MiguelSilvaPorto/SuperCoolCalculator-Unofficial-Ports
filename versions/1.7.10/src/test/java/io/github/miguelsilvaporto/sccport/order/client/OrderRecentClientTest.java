package io.github.miguelsilvaporto.sccport.order.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.order.OrderRecentLine;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class OrderRecentClientTest {

    @Test
    void receiveStoresACopyAndBumpsTheRevision() {
        OrderRecentClient.clear();
        List<OrderRecentLine> lines = new ArrayList<OrderRecentLine>();
        Item item = new Item().setMaxStackSize(64);
        ItemKey key = ItemKey.of(new ItemStack(item, 1));
        lines.add(new OrderRecentLine(key, 7L));
        int before = OrderRecentClient.revision();
        OrderRecentClient.receive(lines);
        assertEquals(before + 1, OrderRecentClient.revision());
        assertEquals(
            1,
            OrderRecentClient.lines()
                .size());
        assertNotNull(OrderRecentClient.find(key));
        assertNull(OrderRecentClient.find(ItemKey.of(new ItemStack(new Item(), 1))));

        lines.clear();
        assertEquals(
            1,
            OrderRecentClient.lines()
                .size(),
            "the client list is a defensive copy");

        OrderRecentClient.receive(null);
        assertTrue(
            OrderRecentClient.lines()
                .isEmpty());
        assertEquals(before + 2, OrderRecentClient.revision());
        OrderRecentClient.clear();
        assertTrue(
            OrderRecentClient.lines()
                .isEmpty());
        assertEquals(before + 3, OrderRecentClient.revision());
    }
}
