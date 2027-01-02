package io.github.miguelsilvaporto.sccport.order.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.order.AvailableCodec;
import io.github.miguelsilvaporto.sccport.order.OrderAvailableMessage;
import io.github.miguelsilvaporto.sccport.order.OrderWire;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalTestSupport;

class AvailableClientTest {

    private static final int X = 11;
    private static final int Y = 64;
    private static final int Z = -7;

    @BeforeEach
    @AfterEach
    void clean() {
        AvailableClient.clear();
    }

    private static ItemKey key(Item item, int damage) {
        return ItemKey.of(new ItemStack(item, 1, damage));
    }

    private static OrderAvailableMessage full(int x, int y, int z, int version, ItemKey... keys) {
        Set<ItemKey> added = new LinkedHashSet<ItemKey>(Arrays.asList(keys));
        byte[] data = AvailableCodec.encode(
            new AvailableCodec.Payload(true, version, 0, Collections.<ItemKey>emptySet(), added),
            OrderWire.REGISTRY);
        return new OrderAvailableMessage(x, y, z, version, 0, 1, data);
    }

    private static OrderAvailableMessage delta(int x, int y, int z, int version, int baseVersion, ItemKey[] removed,
        ItemKey[] added) {
        byte[] data = AvailableCodec.encode(
            new AvailableCodec.Payload(
                false,
                version,
                baseVersion,
                new LinkedHashSet<ItemKey>(Arrays.asList(removed)),
                new LinkedHashSet<ItemKey>(Arrays.asList(added))),
            OrderWire.REGISTRY);
        return new OrderAvailableMessage(x, y, z, version, 0, 1, data);
    }

    @Test
    void reopeningATerminalShowsTheRememberedSetAtOnceBeforeTheServerAnswer() {
        Item a = TerminalTestSupport.registeredItem(64);
        Item b = TerminalTestSupport.registeredItem(64);
        ItemKey keyA = key(a, 0);
        ItemKey keyB = key(b, 0);
        AvailableClient.resetTerminal(X, Y, Z);
        assertFalse(
            AvailableClient.accept(full(X, Y, Z, 1, keyA, keyB))
                .needsResync());
        assertEquals(Arrays.asList(keyA, keyB), AvailableClient.keys(X, Y, Z));
        assertTrue(AvailableClient.hasAnswer(X, Y, Z));

        AvailableClient.forget(X, Y, Z);
        AvailableClient.resetTerminal(X, Y, Z);
        assertEquals(Arrays.asList(keyA, keyB), AvailableClient.keys(X, Y, Z));
        assertTrue(AvailableClient.contains(X, Y, Z, keyA));
        assertTrue(AvailableClient.contains(X, Y, Z, keyB));
        assertFalse(AvailableClient.hasAnswer(X, Y, Z), "the remembered set is not a fresh server answer");
    }

    @Test
    void rememberedTerminalsAreBoundedAndDroppedWithTheWorld() {
        for (int i = 0; i < 8; i++) {
            Item item = TerminalTestSupport.registeredItem(64);
            AvailableClient.resetTerminal(i, Y, Z);
            AvailableClient.accept(full(i, Y, Z, 1, key(item, 0)));
            AvailableClient.forget(i, Y, Z);
        }
        AvailableClient.resetTerminal(0, Y, Z);
        assertTrue(
            AvailableClient.keys(0, Y, Z)
                .isEmpty(),
            "the oldest remembered terminal is dropped");
        AvailableClient.resetTerminal(7, Y, Z);
        assertFalse(
            AvailableClient.keys(7, Y, Z)
                .isEmpty(),
            "a recent terminal is still remembered");

        AvailableClient.clear();
        AvailableClient.resetTerminal(7, Y, Z);
        assertTrue(
            AvailableClient.keys(7, Y, Z)
                .isEmpty(),
            "leaving the world drops the remembered sets");
    }

    @Test
    void newAnswerKeepsStayingEntriesInTheirPlaceAndDropsWhatIsGone() {
        Item a = TerminalTestSupport.registeredItem(64);
        Item c = TerminalTestSupport.registeredItem(64);
        Item b = TerminalTestSupport.registeredItem(64);
        ItemKey keyA = key(a, 0);
        ItemKey keyC = key(c, 0);
        ItemKey keyB = key(b, 0);
        AvailableClient.resetTerminal(X, Y, Z);
        assertFalse(
            AvailableClient.accept(full(X, Y, Z, 1, keyA))
                .needsResync());
        assertFalse(
            AvailableClient.accept(delta(X, Y, Z, 2, 1, new ItemKey[0], new ItemKey[] { keyB }))
                .needsResync());
        assertFalse(
            AvailableClient.accept(delta(X, Y, Z, 3, 2, new ItemKey[0], new ItemKey[] { keyC }))
                .needsResync());
        assertEquals(Arrays.asList(keyA, keyB, keyC), AvailableClient.keys(X, Y, Z));

        // A full answer is encoded in item id order (A, C, B); entries that stay must keep their place.
        assertFalse(
            AvailableClient.accept(full(X, Y, Z, 4, keyC, keyA, keyB))
                .needsResync());
        assertEquals(Arrays.asList(keyA, keyB, keyC), AvailableClient.keys(X, Y, Z));

        // What cannot be made any more vanishes with the answer, the rest keeps its order.
        int revision = AvailableClient.revision();
        assertFalse(
            AvailableClient.accept(full(X, Y, Z, 5, keyA, keyC))
                .needsResync());
        assertEquals(Arrays.asList(keyA, keyC), AvailableClient.keys(X, Y, Z));
        assertTrue(AvailableClient.contains(X, Y, Z, keyA));
        assertFalse(AvailableClient.contains(X, Y, Z, keyB));
        assertTrue(AvailableClient.revision() > revision, "the changed set is announced to the window");

        int steady = AvailableClient.revision();
        assertFalse(
            AvailableClient.accept(full(X, Y, Z, 6, keyC, keyA))
                .needsResync());
        assertEquals(Arrays.asList(keyA, keyC), AvailableClient.keys(X, Y, Z));
        assertEquals(steady, AvailableClient.revision(), "an unchanged answer does not make the grid blink");
    }

    /** From play: with "only with ingredients" off, the storage tiers of the Star Forge were not in the list. */
    @Test
    void whatMachinesMakeIsKeptBesideWhatCanBeMadeNow() {
        AvailableClient.clear();
        ItemKey now = key(TerminalTestSupport.registeredItem(64), 0);
        ItemKey later = key(TerminalTestSupport.registeredItem(64), 0);
        AvailableClient.resetTerminal(X, Y, Z);
        AvailableClient.accept(full(X, Y, Z, 1, now));
        io.netty.buffer.ByteBuf wire = io.netty.buffer.Unpooled.buffer();
        full(X, Y, Z, 1, now, later).ofMachines()
            .toBytes(wire);
        OrderAvailableMessage read = new OrderAvailableMessage();
        read.fromBytes(wire);
        AvailableClient.accept(read);
        assertEquals(Arrays.asList(now), AvailableClient.keys(X, Y, Z));
        assertEquals(Arrays.asList(now, later), AvailableClient.machineKeys(X, Y, Z));
        assertTrue(AvailableClient.machineMakes(X, Y, Z, later));
        assertFalse(AvailableClient.contains(X, Y, Z, later), "it cannot be made right now");
        AvailableClient.forget(X, Y, Z);
        assertTrue(
            AvailableClient.machineKeys(X, Y, Z)
                .isEmpty(),
            "another network may have other machines");
    }
}
