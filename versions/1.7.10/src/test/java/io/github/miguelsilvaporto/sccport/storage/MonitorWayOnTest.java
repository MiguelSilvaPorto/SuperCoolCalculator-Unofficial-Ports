package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityChest;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.terminal.MonitorServer;
import io.github.miguelsilvaporto.sccport.terminal.StorageMonitorState;

/** A monitor advances the first discovery itself instead of waiting for a tick that never comes. */
class MonitorWayOnTest {

    @BeforeEach
    @AfterEach
    void clear() {
        NetworkCache.clear();
    }

    @Test
    void monitorFinishesDiscoveryEvenWithoutAnotherConsumerTickingTheNetwork() {
        Item item = new Item().setMaxStackSize(64);
        NoticeNetworkTest.NoticeWorld world = NoticeNetworkTest.NoticeWorld.create();
        world.time = 1L;
        for (int i = 0; i < 256; i++) {
            TileEntityCable cable = new TileEntityCable(true);
            if ((i & 1) == 0) {
                cable.addPart(3, new ConnectorState()); // south, targets (i, 0, 1)
                TileEntityChest chest = new TileEntityChest();
                chest.setInventorySlotContents(0, new ItemStack(item, 5));
                world.put(i, 0, 1, new NoticeNetworkTest.TestChestBlock(), 0, chest);
            }
            world.put(i, 0, 0, new BlockCable(), BlockCable.META_CABLE, cable);
        }
        NetworkView view = NetworkCache.view(world, 0, 0, 0);
        view.advanceRefresh(0L);
        assertTrue(view.isDiscovering(), "the first discovery needs several turns");

        StorageMonitorState state = new StorageMonitorState(new ItemStack(item, 1));
        for (int tick = 0; tick < 200 && !state.sampled(); tick++) {
            MonitorServer.tickStorage(world, 0, 0, 0, 1, state);
        }
        assertTrue(state.sampled(), "the monitor sampled the full stock");
        assertEquals(640L, state.count(), "128 chests with five items each");
    }
}
