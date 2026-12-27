package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class NetworkCacheChunkTest {

    @BeforeEach
    void setUp() {
        NetworkCache.clear();
    }

    @AfterEach
    void tearDown() {
        NetworkCache.clear();
    }

    @Test
    void chunkLoadDropsOnlyNetworksTouchingThatChunk() {
        FakeStorageWorld world = new FakeStorageWorld();
        int count = 50;
        int[] xs = new int[count];
        int[] zs = new int[count];
        int[] cx = new int[count];
        int[] cz = new int[count];
        NetworkView[] views = new NetworkView[count];
        for (int i = 0; i < count; i++) {
            cx[i] = i * 4;
            cz[i] = (i % 7) * 4;
            xs[i] = cx[i] << 4;
            zs[i] = cz[i] << 4;
            world.cable(xs[i], 0, zs[i]);
            views[i] = NetworkCache.view(world, xs[i], 0, zs[i]);
            assertNotNull(views[i]);
        }
        assertEquals(count, NetworkCache.misses());
        assertEquals(0L, NetworkCache.hits());

        for (int load = 0; load < 500; load++) {
            int target = load % count;
            NetworkCache.invalidateChunk(world, cx[target], cz[target]);
            assertNull(NetworkCache.peek(world, xs[target], 0, zs[target]), "network " + target + " must drop");
            for (int other = 0; other < count; other++) {
                if (other != target) {
                    assertSame(
                        views[other],
                        NetworkCache.peek(world, xs[other], 0, zs[other]),
                        "load " + load + " must keep network " + other);
                }
            }
            views[target] = NetworkCache.view(world, xs[target], 0, zs[target]);
        }
        assertEquals(count + 500L, NetworkCache.misses());
    }

    @Test
    void emptyChunkLoadsDropNothing() {
        FakeStorageWorld world = new FakeStorageWorld();
        world.cable(0, 0, 0);
        NetworkView view = NetworkCache.view(world, 0, 0, 0);
        for (int i = 0; i < 500; i++) {
            NetworkCache.invalidateChunk(world, 1000 + i, -2000 - i);
            assertSame(view, NetworkCache.peek(world, 0, 0, 0));
        }
        assertEquals(1L, NetworkCache.misses());
        assertEquals(0L, NetworkCache.hits());
    }

    @Test
    void sleepingLinkIntoChunkDropsTheNetwork() {
        FakeStorageWorld world = new FakeStorageWorld();
        world.cable(15, 0, 0);
        world.unload(16, 0, 0);
        NetworkView view = NetworkCache.view(world, 15, 0, 0);
        assertNotNull(view);
        boolean hasLinkIntoChunkOne = false;
        for (NetworkView.Asleep asleep : view.asleep()) {
            if ((asleep.x() >> 4) == 1 && (asleep.z() >> 4) == 0) {
                hasLinkIntoChunkOne = true;
            }
        }
        assertTrue(hasLinkIntoChunkOne);

        NetworkCache.invalidateChunk(world, 2, 0);
        assertSame(view, NetworkCache.peek(world, 15, 0, 0));
        NetworkCache.invalidateChunk(world, 1, 0);
        assertNull(NetworkCache.peek(world, 15, 0, 0));
    }

    @Test
    void networkSpanningChunksIsDroppedAsAWhole() {
        FakeStorageWorld world = new FakeStorageWorld();
        world.cable(15, 0, 0);
        world.cable(16, 0, 0);
        NetworkView view = NetworkCache.view(world, 15, 0, 0);
        assertSame(view, NetworkCache.peek(world, 16, 0, 0));

        NetworkCache.invalidateChunk(world, 0, 0);
        assertNull(NetworkCache.peek(world, 15, 0, 0));
        assertNull(NetworkCache.peek(world, 16, 0, 0));

        NetworkView rescanned = NetworkCache.view(world, 16, 0, 0);
        assertNotSame(view, rescanned);
        assertSame(rescanned, NetworkCache.peek(world, 15, 0, 0));
    }

    @Test
    void chunksBeyondTheDisplayedAsleepListStillInvalidateTheView() {
        FakeStorageWorld world = new FakeStorageWorld();
        int chunks = 70;
        for (int x = 0; x < chunks * 16; x++) {
            world.cable(x, 0, 0);
        }
        NetworkView view = NetworkCache.view(world, 0, 0, 0);
        assertEquals(chunks * 16, view.nodeCount());
        assertEquals(
            64,
            view.asleep()
                .size());

        NetworkCache.invalidateChunk(world, 60, -1);
        assertNull(NetworkCache.peek(world, 0, 0, 0), "chunk 60,-1 is adjacent to the cable line");
    }

    @Test
    void unloadedNeighbourChunkOfAConnectorDropsTheViewWhenItLoads() {
        FakeStorageWorld world = new FakeStorageWorld();
        world.putConnector(15, 0, 0, 5);
        world.chest(14, 0, 0, 0, new net.minecraft.tileentity.TileEntityChest())
            .chest(15, 1, 0, 0, new net.minecraft.tileentity.TileEntityChest())
            .chest(15, -1, 0, 0, new net.minecraft.tileentity.TileEntityChest())
            .chest(15, 0, 1, 0, new net.minecraft.tileentity.TileEntityChest())
            .chest(15, 0, -1, 0, new net.minecraft.tileentity.TileEntityChest());
        world.cable(16, 0, 0);
        world.unload(16, 0, 0);

        NetworkView before = NetworkCache.view(world, 15, 0, 0);
        assertEquals(1, before.nodeCount());
        NetworkCache.invalidateChunk(world, 1, 0);
        assertNull(NetworkCache.peek(world, 15, 0, 0), "loading the cable's chunk must drop the old view");

        world.cable(16, 0, 0);
        NetworkView after = NetworkCache.view(world, 15, 0, 0);
        assertEquals(2, after.nodeCount(), "the loaded cable must appear after the rescan");
        assertSame(after, NetworkCache.peek(world, 16, 0, 0));
    }

    @Test
    void invalidatingAnUnrelatedChunkOnALargeNetworkStaysLinear() {
        FakeStorageWorld world = new FakeStorageWorld();
        int count = 3000;
        for (int i = 0; i < count; i++) {
            world.cable(i, 0, 0);
        }
        NetworkView view = NetworkCache.view(world, 0, 0, 0);
        assertEquals(count, view.nodeCount());

        assertTimeoutPreemptively(Duration.ofMillis(400), () -> {
            for (int i = 0; i < 30; i++) {
                NetworkCache.invalidateChunk(world, 2000 + i, 2000 - i);
                assertSame(view, NetworkCache.peek(world, 0, 0, 0));
            }
        });
    }

    @Test
    void cachedStartSiteInChunkIsDroppedEvenWhenTheViewIsEmpty() {
        FakeStorageWorld world = new FakeStorageWorld();
        NetworkView view = NetworkCache.view(world, 0, 0, 0);
        assertNotNull(view);
        assertSame(view, NetworkCache.peek(world, 0, 0, 0));
        NetworkCache.invalidateChunk(world, 0, 0);
        assertNull(NetworkCache.peek(world, 0, 0, 0));
    }

    @Test
    void chunkInvalidationOnlyDropsItsOwnWorld() {
        FakeStorageWorld a = new FakeStorageWorld();
        FakeStorageWorld b = new FakeStorageWorld();
        a.cable(0, 0, 0);
        b.cable(0, 0, 0);
        NetworkView viewA = NetworkCache.view(a, 0, 0, 0);
        NetworkView viewB = NetworkCache.view(b, 0, 0, 0);
        NetworkCache.invalidateChunk(a, 0, 0);
        assertNull(NetworkCache.peek(a, 0, 0, 0));
        assertSame(viewB, NetworkCache.peek(b, 0, 0, 0));
        assertNotSame(viewA, NetworkCache.view(a, 0, 0, 0));
    }

}
