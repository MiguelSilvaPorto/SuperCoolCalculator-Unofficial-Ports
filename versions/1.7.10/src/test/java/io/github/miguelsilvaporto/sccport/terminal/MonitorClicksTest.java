package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.InventoryStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.StorageLogic;

class MonitorClicksTest {

    private final Item a = TerminalTestSupport.registeredItem(64);
    private final Item b = TerminalTestSupport.registeredItem(64);

    private static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count, 0);
    }

    private static long total(InventoryStore network, TestInventory player, MonitorClicks.Result result) {
        long sum = 0L;
        for (Long value : StorageLogic.list(Collections.singletonList(player))
            .values()) {
            sum += value.longValue();
        }
        for (Long value : network.list()
            .values()) {
            sum += value.longValue();
        }
        if (result != null && result.getOverflow() != null) {
            sum += result.getOverflow().stackSize;
        }
        return sum;
    }

    private static long countOf(long... values) {
        long sum = 0L;
        for (long value : values) {
            sum += value;
        }
        return sum;
    }

    @Test
    void storingHeldStackAdoptsWatchAndUpdatesCount() {
        TestInventory network = new TestInventory(27);
        TestInventory player = new TestInventory(36);
        player.put(0, stack(a, 10));
        InventoryStore store = new InventoryStore(
            Collections.<net.minecraft.inventory.IInventory>singletonList(network));
        StorageMonitorState state = new StorageMonitorState();
        MonitorClicks.Result result = MonitorClicks.withItem(store, state, player, 0, false);
        assertTrue(result.isChanged());
        assertEquals(MonitorClicks.Sound.STORED, result.getSound());
        assertNull(player.getStackInSlot(0));
        assertNotNull(state.watchedKey());
        assertEquals(10L, store.count(ItemKey.of(stack(a, 1))));
        assertEquals(10L, state.count());
        assertTrue(
            state.syncTracker()
                .isDirty());
        assertEquals(10L, total(store, player, result));
    }

    @Test
    void fullNetworkKeepsHeldStackAndNeverLosesOrDuplicates() {
        TestInventory network = new TestInventory(27);
        for (int slot = 0; slot < 27; slot++) {
            network.put(slot, stack(a, 64));
        }
        TestInventory player = new TestInventory(36);
        player.put(0, stack(a, 10));
        InventoryStore store = new InventoryStore(
            Collections.<net.minecraft.inventory.IInventory>singletonList(network));
        StorageMonitorState state = new StorageMonitorState();
        state.setWatched(stack(a, 1));
        long before = countOf(store.count(ItemKey.of(stack(a, 1))), 10L);
        MonitorClicks.Result result = MonitorClicks.withItem(store, state, player, 0, false);
        assertFalse(result.isChanged());
        assertEquals("scc.msg.monitor.full", result.getMessageKey());
        assertEquals(10, player.getStackInSlot(0).stackSize);
        assertEquals(before, total(store, player, result));
    }

    @Test
    void partialStoreLeavesTheRemainderInHand() {
        TestInventory network = new TestInventory(1);
        network.put(0, stack(a, 62));
        TestInventory player = new TestInventory(36);
        player.put(0, stack(a, 10));
        InventoryStore store = new InventoryStore(
            Collections.<net.minecraft.inventory.IInventory>singletonList(network));
        StorageMonitorState state = new StorageMonitorState();
        MonitorClicks.Result result = MonitorClicks.withItem(store, state, player, 0, false);
        assertTrue(result.isChanged());
        assertEquals("scc.msg.monitor.stored_part", result.getMessageKey());
        assertEquals(8, player.getStackInSlot(0).stackSize);
        assertEquals(64L, store.count(ItemKey.of(stack(a, 1))));
        assertEquals(72L, total(store, player, result));
    }

    @Test
    void emptyHandTakesOneAndLeftClickTakesAFullStack() {
        TestInventory network = new TestInventory(27);
        network.put(0, stack(a, 50));
        network.put(1, stack(a, 50));
        TestInventory player = new TestInventory(36);
        InventoryStore store = new InventoryStore(
            Collections.<net.minecraft.inventory.IInventory>singletonList(network));
        StorageMonitorState state = new StorageMonitorState();
        state.setWatched(stack(a, 1));
        state.setCount(100L);
        MonitorClicks.Result one = MonitorClicks.emptyHand(store, state, player, false);
        assertTrue(one.isChanged());
        assertEquals(99L, store.count(ItemKey.of(stack(a, 1))));
        assertEquals(99L, state.count());
        assertEquals(100L, total(store, player, one));
        long playerCount = 0L;
        for (Long value : StorageLogic.list(Collections.singletonList(player))
            .values()) {
            playerCount += value.longValue();
        }
        assertEquals(1L, playerCount);

        MonitorClicks.Result full = MonitorClicks.leftClick(store, state, player);
        assertTrue(full.isChanged());
        assertEquals(35L, store.count(ItemKey.of(stack(a, 1))));
        assertEquals(100L, total(store, player, full));
        assertEquals(35L, state.count());
    }

    @Test
    void fullPlayerInventoryReturnsOverflowInsteadOfDeletingIt() {
        TestInventory network = new TestInventory(27);
        network.put(0, stack(a, 10));
        TestInventory player = new TestInventory(36);
        for (int slot = 0; slot < 36; slot++) {
            player.put(slot, stack(b, 64));
        }
        InventoryStore store = new InventoryStore(
            Collections.<net.minecraft.inventory.IInventory>singletonList(network));
        StorageMonitorState state = new StorageMonitorState();
        state.setWatched(stack(a, 1));
        long before = total(store, player, null);
        MonitorClicks.Result result = MonitorClicks.emptyHand(store, state, player, false);
        assertTrue(result.isChanged());
        assertNotNull(result.getOverflow());
        assertEquals(1, result.getOverflow().stackSize);
        assertEquals(
            a,
            result.getOverflow()
                .getItem());
        assertEquals(9L, store.count(ItemKey.of(stack(a, 1))));
        assertEquals(before, total(store, player, result));
    }

    @Test
    void sneakStoresEveryMatchingStackAndLeavesOtherItemsAlone() {
        TestInventory network = new TestInventory(27);
        TestInventory player = new TestInventory(36);
        player.put(0, stack(a, 5));
        player.put(3, stack(a, 7));
        player.put(8, stack(a, 3));
        player.put(9, stack(b, 9));
        InventoryStore store = new InventoryStore(
            Collections.<net.minecraft.inventory.IInventory>singletonList(network));
        StorageMonitorState state = new StorageMonitorState();
        state.setWatched(stack(a, 1));
        monitorSneak(store, state, player, true);
        assertEquals(15L, store.count(ItemKey.of(stack(a, 1))));
        assertNull(player.getStackInSlot(0));
        assertNull(player.getStackInSlot(3));
        assertNull(player.getStackInSlot(8));
        assertEquals(9, player.getStackInSlot(9).stackSize);
        assertEquals(15L, state.count());
        assertEquals(24L, total(store, player, null));
    }

    private static MonitorClicks.Result monitorSneak(InventoryStore store, StorageMonitorState state,
        TestInventory player, boolean sneak) {
        return MonitorClicks.withItem(store, state, player, 0, sneak);
    }

    @Test
    void sneakWithADifferentItemDoesNothingAndEmptySneakClears() {
        TestInventory network = new TestInventory(27);
        TestInventory player = new TestInventory(36);
        player.put(0, stack(b, 4));
        InventoryStore store = new InventoryStore(
            Collections.<net.minecraft.inventory.IInventory>singletonList(network));
        StorageMonitorState state = new StorageMonitorState();
        state.setWatched(stack(a, 1));
        MonitorClicks.Result blocked = MonitorClicks.withItem(store, state, player, 0, true);
        assertFalse(blocked.isChanged());
        assertEquals(0L, store.count(ItemKey.of(stack(b, 1))));
        assertEquals(4, player.getStackInSlot(0).stackSize);

        MonitorClicks.Result cleared = MonitorClicks.emptyHand(store, state, player, true);
        assertTrue(cleared.isChanged());
        assertFalse(state.hasWatch());
        assertNull(state.watched());
        MonitorClicks.Result none = MonitorClicks.emptyHand(store, state, player, false);
        assertFalse(none.isChanged());
        assertEquals("scc.msg.monitor.no_watch", none.getMessageKey());
    }

    @Test
    void sneakStoringAnItemLeavesAFluidWatchAndStoresAllMatchingStacks() {
        TestInventory network = new TestInventory(27);
        TestInventory player = new TestInventory(36);
        player.put(0, stack(a, 3));
        player.put(4, stack(a, 6));
        InventoryStore store = new InventoryStore(
            Collections.<net.minecraft.inventory.IInventory>singletonList(network));
        StorageMonitorState state = new StorageMonitorState();
        state.setWatchedFluid(
            io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey
                .of(new net.minecraftforge.fluids.Fluid("water")));
        MonitorClicks.Result result = MonitorClicks.withItem(store, state, player, 0, true);
        assertTrue(result.isChanged());
        assertFalse(state.fluidMode());
        assertTrue(state.hasWatched());
        assertEquals(9L, store.count(ItemKey.of(stack(a, 1))));
        assertEquals(9L, state.count());
        assertNull(player.getStackInSlot(0));
        assertNull(player.getStackInSlot(4));
        assertEquals(9L, total(store, player, result));
    }

    @Test
    void watchedItemKeepsItsNbtVariant() {
        ItemStack tagged = stack(a, 4);
        tagged.stackTagCompound = new NBTTagCompound();
        tagged.stackTagCompound.setString("name", "special");
        TestInventory network = new TestInventory(27);
        TestInventory player = new TestInventory(36);
        player.put(0, tagged);
        InventoryStore store = new InventoryStore(
            Collections.<net.minecraft.inventory.IInventory>singletonList(network));
        StorageMonitorState state = new StorageMonitorState();
        assertTrue(
            MonitorClicks.withItem(store, state, player, 0, false)
                .isChanged());
        ItemKey key = ItemKey.of(tagged);
        assertEquals(4L, store.count(key));
        ItemStack simulated = store.extract(key, 1, true);
        assertNotNull(simulated);
        assertNotNull(simulated.stackTagCompound);
        assertEquals("special", simulated.stackTagCompound.getString("name"));
        assertEquals(4L, store.count(key));
    }
}
