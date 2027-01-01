package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.order.client.ReservedClient;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.network.ReservedMessage;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

class ReservedMessageTest {

    @Test
    void whatOrdersKeepBackReachesTheTerminal() {
        Item item = TerminalTestSupport.registeredItem(64);
        Map<ItemKey, Long> sent = new LinkedHashMap<ItemKey, Long>();
        sent.put(ItemKey.of(new ItemStack(item, 1, 0)), Long.valueOf(12L));
        sent.put(ItemKey.of(new ItemStack(item, 1, 3)), Long.valueOf(5_000_000_000L));
        ByteBuf buf = Unpooled.buffer();
        new ReservedMessage(4, 5, 6, sent).toBytes(buf);
        ReservedMessage read = new ReservedMessage();
        read.fromBytes(buf);
        assertEquals(sent, read.getAmounts());

        ReservedClient.accept(read.getX(), read.getY(), read.getZ(), read.getAmounts());
        ItemKey key = ItemKey.of(new ItemStack(item, 1, 3));
        assertEquals(5_000_000_000L, ReservedClient.amount(4, 5, 6, key));
        assertEquals(0L, ReservedClient.amount(4, 5, 7, key), "another terminal knows nothing of it");
        ReservedClient.accept(4, 5, 6, Collections.<ItemKey, Long>emptyMap());
        assertEquals(0L, ReservedClient.amount(4, 5, 6, key));
    }
}
