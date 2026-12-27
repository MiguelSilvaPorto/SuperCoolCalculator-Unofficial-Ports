package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

class CraftableSyncTest {

    @Test
    void sendsEachVersionOncePerPlayerAndOneChunkPerTick() {
        CraftableSync sync = new CraftableSync();
        Object alice = new Object();
        Object bob = new Object();
        CraftableSync.Payload payload = new CraftableSync.Payload(
            11,
            Arrays.asList(new byte[] { 1, 2 }, new byte[] { 3 }, new byte[] { 4, 5, 6 }));
        assertTrue(sync.needs(alice, payload));

        sync.offer(alice, payload);
        sync.offer(alice, payload);
        assertTrue(sync.hasPending(alice));
        List<CraftableSync.Outgoing> first = sync.tick();
        assertEquals(1, first.size());
        assertEquals(
            0,
            first.get(0)
                .getChunkIndex());
        assertEquals(
            3,
            first.get(0)
                .getChunkCount());
        assertEquals(
            alice,
            first.get(0)
                .getPlayer());
        assertTrue(sync.hasPending(alice));

        List<CraftableSync.Outgoing> second = sync.tick();
        assertEquals(1, second.size());
        assertEquals(
            1,
            second.get(0)
                .getChunkIndex());
        List<CraftableSync.Outgoing> third = sync.tick();
        assertEquals(1, third.size());
        assertEquals(
            2,
            third.get(0)
                .getChunkIndex());
        assertFalse(sync.hasPending(alice));
        assertFalse(sync.needs(alice, payload));
        assertTrue(
            sync.tick()
                .isEmpty(),
            "already sent version is not sent again");
        sync.offer(alice, payload);
        assertTrue(
            sync.tick()
                .isEmpty());

        assertTrue(sync.needs(bob, payload), "another player gets the set once too");
        sync.offer(bob, payload);
        assertEquals(
            1,
            sync.tick()
                .size());
        assertEquals(
            1,
            sync.tick()
                .size());
        assertEquals(
            1,
            sync.tick()
                .size());
        assertTrue(
            sync.tick()
                .isEmpty());
    }

    @Test
    void newVersionReplacesPendingTransferAndForgotPlayerCanReceiveAgain() {
        CraftableSync sync = new CraftableSync();
        Object player = new Object();
        CraftableSync.Payload old = new CraftableSync.Payload(1, Arrays.asList(new byte[] { 1 }, new byte[] { 2 }));
        CraftableSync.Payload fresh = new CraftableSync.Payload(2, Arrays.asList(new byte[] { 9 }, new byte[] { 8 }));
        sync.offer(player, old);
        List<CraftableSync.Outgoing> oldFirst = sync.tick();
        assertEquals(1, oldFirst.size());
        assertEquals(
            1,
            oldFirst.get(0)
                .getVersion());
        assertEquals(
            0,
            oldFirst.get(0)
                .getChunkIndex());
        sync.offer(player, fresh);
        List<CraftableSync.Outgoing> next = sync.tick();
        assertEquals(1, next.size());
        assertEquals(
            2,
            next.get(0)
                .getVersion());
        assertEquals(
            0,
            next.get(0)
                .getChunkIndex(),
            "new version starts from its first chunk");
        assertEquals(
            1,
            sync.tick()
                .size());
        assertFalse(sync.needs(player, fresh));
        assertTrue(sync.needs(player, old));

        sync.forget(player);
        assertTrue(sync.needs(player, fresh));
        sync.clear();
        assertTrue(sync.needs(player, fresh));
    }
}
