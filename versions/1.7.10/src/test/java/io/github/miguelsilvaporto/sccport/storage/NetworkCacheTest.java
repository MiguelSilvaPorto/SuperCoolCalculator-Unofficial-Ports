package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.TileEntityCable;

class NetworkCacheTest {

    private Item itemA;
    private Item itemB;

    @BeforeEach
    void setUp() {
        NetworkCache.clear();
        itemA = TestItems.item(64);
        itemB = TestItems.item(64);
    }

    @Test
    void cachesTheViewAndReadsLiveContentsWithoutRescanning() {
        TileEntityChest chest = new TileEntityChest();
        FakeStorageWorld world = new FakeStorageWorld().chest(0, 1, 0, 0, chest)
            .cable(0, 0, 0);
        TileEntityCable cable = world.getCable(0, 0, 0);
        cable.addPart(ForgeDirection.UP.ordinal(), new ConnectorState());

        NetworkView first = NetworkCache.view(world, 0, 0, 0);
        assertNotNull(first);
        assertEquals(1L, NetworkCache.misses());
        assertEquals(0L, NetworkCache.hits());
        assertTrue(
            first.list()
                .isEmpty());

        NetworkView second = NetworkCache.view(world, 0, 0, 0);
        assertSame(first, second);
        assertEquals(1L, NetworkCache.misses());
        assertEquals(1L, NetworkCache.hits());
        assertSame(first, NetworkCache.peek(world, 0, 0, 0));

        chest.setInventorySlotContents(0, TestItems.stack(itemA, 7));
        assertEquals(Long.valueOf(7L), first.count(ItemKey.of(TestItems.stack(itemA, 1))));
        assertEquals(1L, NetworkCache.misses());
        assertEquals(1L, NetworkCache.hits());

        ItemStack remainder = first.insert(TestItems.stack(itemB, 3), false);
        assertNull(remainder);
        assertEquals(3, chest.getStackInSlot(1).stackSize);
        assertEquals(1L, NetworkCache.misses());
        assertEquals(Long.valueOf(3L), first.count(ItemKey.of(TestItems.stack(itemB, 1))));
    }

    @Test
    void settingsChangeAndBlockChangeDropTheCachedView() {
        TileEntityChest chest = new TileEntityChest();
        FakeStorageWorld world = new FakeStorageWorld().chest(0, 1, 0, 0, chest)
            .cable(0, 0, 0);
        TileEntityCable cable = world.getCable(0, 0, 0);
        ConnectorState state = new ConnectorState();
        state.setPriority(1);
        cable.addPart(ForgeDirection.UP.ordinal(), state);

        NetworkView first = NetworkCache.view(world, 0, 0, 0);
        ConnectorRef ref = first.storages()
            .get(0);
        state.setPriority(50);
        ref.markChanged();
        assertNull(NetworkCache.peek(world, 0, 0, 0));

        NetworkView changed = NetworkCache.view(world, 0, 0, 0);
        assertNotSame(first, changed);
        assertEquals(
            50,
            changed.storages()
                .get(0)
                .state()
                .priority());
        assertEquals(2L, NetworkCache.misses());

        cable.removePart(ForgeDirection.UP.ordinal());
        NetworkCache.invalidate(world);
        assertNull(NetworkCache.peek(world, 0, 0, 0));
        NetworkView empty = NetworkCache.view(world, 0, 0, 0);
        assertTrue(
            empty.storages()
                .isEmpty());
        assertNotNull(empty);
    }

    @Test
    void invalidateOnlyDropsTheChangedWorld() {
        FakeStorageWorld worldA = new FakeStorageWorld().cable(0, 0, 0);
        FakeStorageWorld worldB = new FakeStorageWorld().cable(0, 0, 0);
        NetworkView viewA = NetworkCache.view(worldA, 0, 0, 0);
        NetworkView viewB = NetworkCache.view(worldB, 0, 0, 0);
        assertEquals(2L, NetworkCache.misses());

        NetworkCache.invalidate(worldA);
        assertNull(NetworkCache.peek(worldA, 0, 0, 0));
        assertSame(viewB, NetworkCache.view(worldB, 0, 0, 0));
        assertEquals(1L, NetworkCache.hits());
        assertSame(viewB, NetworkCache.peek(worldB, 0, 0, 0));
        assertNotSame(viewA, NetworkCache.view(worldA, 0, 0, 0));
        assertEquals(3L, NetworkCache.misses());
    }

    @Test
    void clearResetsViewsAndCounters() {
        FakeStorageWorld world = new FakeStorageWorld().cable(0, 0, 0);
        NetworkCache.view(world, 0, 0, 0);
        NetworkCache.view(world, 0, 0, 0);
        assertEquals(1L, NetworkCache.hits());
        assertEquals(1L, NetworkCache.misses());
        NetworkCache.clear();
        assertEquals(0L, NetworkCache.hits());
        assertEquals(0L, NetworkCache.misses());
        assertNull(NetworkCache.peek(world, 0, 0, 0));
    }
}
