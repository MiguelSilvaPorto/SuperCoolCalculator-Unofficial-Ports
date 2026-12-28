package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.processing.WorldOrderHost;

/** Orders share machines by the name of their network. */
class OrderNetworkNameTest {

    @Test
    void aNetworkHasOneNameFromEverywhereAndTwoNetworksHaveTwo() {
        NetworkCache.clear();
        FakeStorageWorld world = new FakeStorageWorld().cable(5, 0, 0)
            .cable(6, 0, 0)
            .cable(7, 0, 0)
            .cable(20, 0, 0)
            .cable(21, 0, 0);
        String name = WorldOrderHost.networkKeyOf(NetworkCache.view(world, 5, 0, 0));
        NetworkCache.clear();
        assertEquals(name, WorldOrderHost.networkKeyOf(NetworkCache.view(world, 7, 0, 0)));
        assertNotEquals(name, WorldOrderHost.networkKeyOf(NetworkCache.view(world, 21, 0, 0)));
        assertEquals("", WorldOrderHost.networkKeyOf(null));
        NetworkCache.clear();
    }
}
