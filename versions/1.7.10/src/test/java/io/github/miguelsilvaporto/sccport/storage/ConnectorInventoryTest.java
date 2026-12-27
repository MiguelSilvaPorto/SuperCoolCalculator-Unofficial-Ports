package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityChest;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.ConnectorInventory;

class ConnectorInventoryTest {

    @Test
    void importOnlyConnectorCanGiveButNeverTakeAndExportOnlyTheOtherWay() {
        Item item = TestItems.item(64);
        TileEntityChest chest = new TileEntityChest();
        FakeStorageWorld world = new FakeStorageWorld().chest(1, 0, 0, 0, chest);
        NetworkView view = world.connected();
        assertEquals(
            1,
            view.storages()
                .size());
        ConnectorRef ref = view.storages()
            .get(0);
        ConnectorInventory inventory = new ConnectorInventory(ref);
        assertEquals(27, inventory.getSlotCount());
        assertEquals(64, inventory.getInventoryStackLimit());
        assertTrue(inventory.canImportInto());
        assertTrue(inventory.canExportFrom());

        chest.setInventorySlotContents(0, TestItems.stack(item, 3));
        ref.state()
            .setFlow(ConnectorState.Flow.IMPORT);
        assertFalse(inventory.canImportInto(), "a connector set to import only is a source for the network");
        assertTrue(inventory.canExportFrom());
        assertEquals(0L, inventory.insert(0, TestItems.stack(item, 1), 2L, false));
        assertEquals(3, chest.getStackInSlot(0).stackSize);
        ItemStack shown = inventory.getStackInSlot(0);
        assertNotNull(shown);
        assertEquals(3, shown.stackSize);
        assertEquals(2L, inventory.extract(0, TestItems.stack(item, 1), 2L, false));
        assertEquals(1, chest.getStackInSlot(0).stackSize);

        ref.state()
            .setFlow(ConnectorState.Flow.EXPORT);
        assertTrue(inventory.canImportInto(), "a connector set to export only can be filled by the network");
        assertFalse(inventory.canExportFrom());
        chest.setInventorySlotContents(0, TestItems.stack(item, 4));
        assertEquals(0L, inventory.extract(0, TestItems.stack(item, 1), 1L, false));
        assertEquals(4, chest.getStackInSlot(0).stackSize);
        assertNotNull(inventory.getStackInSlot(0), "the existing stack stays visible so writes fill it");
        assertEquals(2L, inventory.insert(0, TestItems.stack(item, 1), 2L, false));
        assertEquals(6, chest.getStackInSlot(0).stackSize);

        inventory.setInventorySlotContents(0, TestItems.stack(item, 9));
        assertEquals(9, chest.getStackInSlot(0).stackSize);
        inventory.setInventorySlotContents(0, TestItems.stack(item, 2));
        assertEquals(2, chest.getStackInSlot(0).stackSize);
        inventory.setInventorySlotContents(0, null);
        assertNull(chest.getStackInSlot(0));
    }

    @Test
    void aConnectorThatCannotWriteRefusesCapacityAndInsert() {
        Item item = TestItems.item(64);
        TileEntityChest chest = new TileEntityChest();
        FakeStorageWorld world = new FakeStorageWorld().chest(1, 0, 0, 0, chest);
        NetworkView view = world.connected();
        ConnectorRef ref = view.storages()
            .get(0);
        ConnectorInventory inventory = new ConnectorInventory(ref);
        ref.state()
            .setFlow(ConnectorState.Flow.IMPORT);
        assertEquals(0L, inventory.getCapacity(0, TestItems.stack(item, 1)));
        assertFalse(inventory.canInsert(0, TestItems.stack(item, 1)));
        assertFalse(inventory.isItemValidForSlot(0, TestItems.stack(item, 1)));
        inventory.setInventorySlotContents(0, TestItems.stack(item, 5));
        assertNull(chest.getStackInSlot(0), "a refused write cannot create items out of nothing");
    }
}
