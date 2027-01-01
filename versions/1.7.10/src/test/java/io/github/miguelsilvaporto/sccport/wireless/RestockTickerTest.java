package io.github.miguelsilvaporto.sccport.wireless;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import cpw.mods.fml.common.gameevent.TickEvent;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakePlayer;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakeWorld;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;
import io.github.miguelsilvaporto.sccport.terminal.TerminalTestSupport;

class RestockTickerTest {

    private static final class Store implements ItemStore {

        final Map<ItemKey, Long> stock = new HashMap<ItemKey, Long>();
        boolean refuseInsert;

        @Override
        public Map<ItemKey, Long> list() {
            return stock;
        }

        @Override
        public long count(ItemKey key) {
            Long value = stock.get(key);
            return value == null ? 0L : value.longValue();
        }

        @Override
        public ItemStack insert(ItemStack input, boolean simulate) {
            if (input == null || input.stackSize <= 0) {
                return null;
            }
            if (refuseInsert) {
                return input.copy();
            }
            ItemKey key = ItemKey.of(input);
            long old = count(key);
            if (!simulate) {
                stock.put(key, Long.valueOf(old + input.stackSize));
            }
            return null;
        }

        @Override
        public ItemStack extract(ItemKey key, int amount, boolean simulate) {
            long have = count(key);
            int take = (int) Math.min(have, (long) amount);
            if (take <= 0) {
                return null;
            }
            if (!simulate) {
                long left = have - take;
                if (left <= 0L) {
                    stock.remove(key);
                } else {
                    stock.put(key, Long.valueOf(left));
                }
            }
            return key.toStack(take);
        }
    }

    private static final class Inventory implements IInventory {

        final ItemStack[] slots = new ItemStack[36];

        @Override
        public int getSizeInventory() {
            return slots.length;
        }

        @Override
        public ItemStack getStackInSlot(int index) {
            return slots[index];
        }

        @Override
        public ItemStack decrStackSize(int index, int count) {
            ItemStack stack = slots[index];
            if (stack == null) {
                return null;
            }
            if (stack.stackSize <= count) {
                slots[index] = null;
                return stack;
            }
            return stack.splitStack(count);
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int index) {
            ItemStack stack = slots[index];
            slots[index] = null;
            return stack;
        }

        @Override
        public void setInventorySlotContents(int index, ItemStack stack) {
            slots[index] = stack;
        }

        @Override
        public String getInventoryName() {
            return "test";
        }

        @Override
        public boolean hasCustomInventoryName() {
            return false;
        }

        @Override
        public int getInventoryStackLimit() {
            return 64;
        }

        @Override
        public void markDirty() {}

        @Override
        public boolean isUseableByPlayer(EntityPlayer player) {
            return true;
        }

        @Override
        public void openInventory() {}

        @Override
        public void closeInventory() {}

        @Override
        public boolean isItemValidForSlot(int index, ItemStack stack) {
            return true;
        }
    }

    private static final class CountingInventory extends InventoryPlayer {

        int reads;

        CountingInventory() {
            super(null);
        }

        @Override
        public int getSizeInventory() {
            return 36;
        }

        @Override
        public ItemStack getStackInSlot(int index) {
            reads++;
            return index >= mainInventory.length ? null : mainInventory[index];
        }
    }

    private static long total(Map<ItemKey, Long> network, Inventory inventory, List<ItemStack> dropped, ItemKey key) {
        long total = 0L;
        Long stock = network.get(key);
        if (stock != null) {
            total += stock.longValue();
        }
        for (ItemStack stack : inventory.slots) {
            if (stack != null && key.matches(stack)) {
                total += stack.stackSize;
            }
        }
        for (ItemStack stack : dropped) {
            if (stack != null && key.matches(stack)) {
                total += stack.stackSize;
            }
        }
        return total;
    }

    private static Map<ItemKey, Long> snapshot(Store store, Inventory inventory, List<ItemStack> dropped,
        List<ItemKey> keys) {
        Map<ItemKey, Long> result = new HashMap<ItemKey, Long>();
        for (ItemKey key : keys) {
            result.put(key, Long.valueOf(total(store.stock, inventory, dropped, key)));
        }
        return result;
    }

    @Test
    void randomRestocksNeverLoseOrDuplicateAnItem() {
        Item[] items = new Item[] { TerminalTestSupport.registeredItem(64), TerminalTestSupport.registeredItem(64),
            TerminalTestSupport.registeredItem(16), TerminalTestSupport.registeredItem(1) };
        List<ItemKey> keys = new ArrayList<ItemKey>();
        for (Item item : items) {
            keys.add(ItemKey.of(new ItemStack(item, 1, 0)));
        }
        Random random = new Random(20261231L);
        for (int round = 0; round < 150; round++) {
            Store store = new Store();
            store.refuseInsert = random.nextInt(5) == 0;
            Inventory inventory = new Inventory();
            for (ItemKey key : keys) {
                if (random.nextBoolean()) {
                    store.stock.put(key, Long.valueOf(1 + random.nextInt(180)));
                }
            }
            for (int slot = 0; slot < inventory.slots.length; slot++) {
                if (random.nextInt(4) == 0) {
                    ItemKey key = keys.get(random.nextInt(keys.size()));
                    ItemStack stack = key.toStack(1 + random.nextInt(Math.min(64, 1 + random.nextInt(64))));
                    inventory.slots[slot] = stack;
                }
            }
            List<RestockConfig.Entry> entries = new ArrayList<RestockConfig.Entry>();
            for (ItemKey key : keys) {
                if (random.nextInt(4) != 0) {
                    entries.add(new RestockConfig.Entry(key, 1 + random.nextInt(220)));
                }
            }
            RestockConfig config = new RestockConfig(entries, false, false, false, false);
            Map<ItemKey, Long> before = snapshot(store, inventory, new ArrayList<ItemStack>(), keys);
            FakeWorld world = FakeWorld.create();
            FakePlayer player = FakePlayer.create(world, "Tester", "30000000-0000-0000-0000-000000000001", false);
            player.inventory = new InventoryPlayer(player);
            System.arraycopy(inventory.slots, 0, player.inventory.mainInventory, 0, 36);
            RestockTicker.fillItems(player, store, config);
            for (int i = 0; i < player.inventory.mainInventory.length; i++) {
                inventory.slots[i] = player.inventory.mainInventory[i];
            }
            Map<ItemKey, Long> after = snapshot(store, inventory, player.dropped, keys);
            for (ItemKey key : keys) {
                assertEquals(
                    before.get(key),
                    after.get(key),
                    "round " + round + " lost or doubled " + key + " (network=" + store.stock + ")");
            }
            for (Long value : store.stock.values()) {
                assertTrue(value.longValue() > 0L);
            }
        }
    }

    @Test
    void atMostThreeKindsAreRestockedPerPassAndLooseToolsCountByItem() {
        Store store = new Store();
        List<ItemKey> keys = new ArrayList<ItemKey>();
        for (int i = 0; i < 6; i++) {
            Item item = TerminalTestSupport.registeredItem(i == 5 ? 1 : 64);
            ItemKey key = ItemKey.of(new ItemStack(item, 1, 0));
            keys.add(key);
            store.stock.put(key, Long.valueOf(10L));
        }
        Item tool = keys.get(5)
            .getItem();
        List<RestockConfig.Entry> entries = new ArrayList<RestockConfig.Entry>();
        for (ItemKey key : keys) {
            entries.add(new RestockConfig.Entry(key, 10));
        }
        FakeWorld world = FakeWorld.create();
        FakePlayer player = FakePlayer.create(world, "Tester", "30000000-0000-0000-0000-000000000002", false);
        RestockTicker.fillItems(player, store, new RestockConfig(entries, false, false, false, false));
        int changed = 0;
        for (ItemKey key : keys) {
            if (store.count(key) < 10L) {
                changed++;
            }
        }
        assertEquals(3, changed, "exactly three kinds leave the network in one pass");

        // A tool in the network with a different NBT tag still fills a plain tool keep request.
        Store tools = new Store();
        ItemStack tagged = new ItemStack(tool, 1, 0);
        tagged.stackTagCompound = new net.minecraft.nbt.NBTTagCompound();
        tagged.stackTagCompound.setInteger("level", 4);
        ItemKey taggedKey = ItemKey.of(tagged);
        tools.stock.put(taggedKey, Long.valueOf(1L));
        FakePlayer second = FakePlayer
            .create(FakeWorld.create(), "Tester", "30000000-0000-0000-0000-000000000003", false);
        List<RestockConfig.Entry> toolEntries = new ArrayList<RestockConfig.Entry>();
        toolEntries.add(new RestockConfig.Entry(ItemKey.of(new ItemStack(tool, 1, 0)), 1));
        RestockTicker.fillItems(second, tools, new RestockConfig(toolEntries, false, false, false, false));
        assertEquals(0L, tools.count(taggedKey));
        boolean found = false;
        for (ItemStack stack : second.inventory.mainInventory) {
            if (stack != null && stack.getItem() == tool
                && stack.stackTagCompound != null
                && stack.stackTagCompound.getInteger("level") == 4) {
                found = true;
            }
        }
        assertTrue(found, "the best matching tool variant came out of the network");
    }

    @Test
    void twentyPlayersCostOneInventoryScanEveryFifthTickOnly() {
        RestockTicker ticker = new RestockTicker();
        List<FakePlayer> players = new ArrayList<FakePlayer>();
        List<CountingInventory> inventories = new ArrayList<CountingInventory>();
        for (int i = 0; i < 20; i++) {
            FakeWorld world = FakeWorld.create();
            FakePlayer player = FakePlayer
                .create(world, "P" + i, "40000000-0000-0000-0000-" + String.format("%012d", i), false);
            player.setEntityId(0);
            CountingInventory inventory = new CountingInventory();
            player.inventory = inventory;
            players.add(player);
            inventories.add(inventory);
        }
        for (int t = 1; t <= 4; t++) {
            for (FakePlayer player : players) {
                player.ticksExisted = t;
                ticker.onPlayerTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, player));
                ticker.onPlayerTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.START, player));
            }
        }
        for (CountingInventory inventory : inventories) {
            assertEquals(0, inventory.reads, "nothing may be read on ticks that are not a fifth tick");
        }
        for (int t = 5; t <= 200; t++) {
            for (FakePlayer player : players) {
                player.ticksExisted = t;
                ticker.onPlayerTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, player));
            }
        }
        // 200 ticks: 40 fifth ticks (5..200) per player, 36 slots each, no active terminal.
        for (CountingInventory inventory : inventories) {
            assertEquals(40 * 36, inventory.reads, "the inventory is walked once per fifth tick without a terminal");
        }
    }
}
