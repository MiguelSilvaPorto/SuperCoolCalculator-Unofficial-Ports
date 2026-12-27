package io.github.miguelsilvaporto.sccport.block;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class ConnectorItemTest {

    @Test
    void freshAndBrokenUnchangedConnectorStackTogether() {
        Item item = new ItemStorageConnector(new BlockStorageConnector());
        ItemStack fresh = new ItemStack(item, 1, 0);
        ConnectorState untouched = new ConnectorState();
        untouched.setFacing(5);
        ItemStack broken = ItemStorageConnector.stackFor(item, untouched);

        assertNull(fresh.stackTagCompound);
        assertNull(broken.stackTagCompound);
        assertTrue(ItemStack.areItemStacksEqual(fresh, broken));
        assertTrue(ItemStack.areItemStackTagsEqual(fresh, broken));
        assertEquals(ItemKey.of(fresh), ItemKey.of(broken));
    }

    @Test
    void unchangedConnectorInCablePartAlsoHasNoItemTag() {
        Item item = new ItemStorageConnector(new BlockStorageConnector());
        for (int side = 0; side < 6; side++) {
            ConnectorState state = new ConnectorState();
            state.setFacing(side);
            ItemStack stack = ItemStorageConnector.stackFor(item, state);
            assertNull(stack.stackTagCompound, "side " + side);
            assertTrue(ItemStack.areItemStacksEqual(new ItemStack(item, 1, 0), stack));
        }
    }

    @Test
    void changedSettingsStillTravelInTheItem() {
        Item item = new ItemStorageConnector(new BlockStorageConnector());
        ConnectorState changed = new ConnectorState();
        changed.setFacing(4);
        changed.setFlow(ConnectorState.Flow.IMPORT);
        changed.setPriority(7);
        changed.filter()
            .set(2, "!i:test:item");
        changed.setFilterReads(true);
        ItemStack stack = ItemStorageConnector.stackFor(item, changed);
        assertNotNull(stack.stackTagCompound);
        assertFalse(stack.stackTagCompound.hasKey("facing"));

        ConnectorState loaded = new ConnectorState();
        loaded.load(stack.stackTagCompound);
        assertEquals(ConnectorState.Flow.IMPORT, loaded.flow());
        assertEquals(7, loaded.priority());
        assertEquals(
            "!i:test:item",
            loaded.filter()
                .entry(2));
        assertTrue(loaded.filterReads());
        assertEquals(ConnectorState.NORTH, loaded.facing());
        assertFalse(ItemStack.areItemStacksEqual(new ItemStack(item, 1, 0), stack));
    }
}
