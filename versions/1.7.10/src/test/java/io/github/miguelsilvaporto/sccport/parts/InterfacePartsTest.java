package io.github.miguelsilvaporto.sccport.parts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;

import org.junit.jupiter.api.Test;

import cpw.mods.fml.common.registry.RegistryDelegate;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageConnector;
import io.github.miguelsilvaporto.sccport.iface.InterfaceEngine;
import io.github.miguelsilvaporto.sccport.storage.BulkStorage;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkScanner;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.storage.StorageAccess;
import io.github.miguelsilvaporto.sccport.storage.StorageWorld;

/** Tests of the Interface network glue, subnet view and NBT conservation. */
class InterfacePartsTest {

    private static final AtomicInteger NEXT_ID = new AtomicInteger(31000);

    static {
        try {
            TileEntity.addMapping(TileEntityInterface.class, "scc_test_interface");
        } catch (IllegalArgumentException alreadyThere) {
            // another test was faster
        }
    }

    private static Item item(int maxStack) {
        Item item = new Item().setMaxStackSize(maxStack);
        int id = NEXT_ID.getAndIncrement();
        try {
            RegistryNamespaced registry = Item.itemRegistry;
            Field objectsField = RegistrySimple.class.getDeclaredField("registryObjects");
            objectsField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<String, Item> objects = (Map<String, Item>) objectsField.get(registry);
            String name = "scc_parts_test:" + id;
            objects.put(name, item);
            Field idMapField = RegistryNamespaced.class.getDeclaredField("underlyingIntegerMap");
            idMapField.setAccessible(true);
            ObjectIntIdentityMap idMap = (ObjectIntIdentityMap) idMapField.get(registry);
            idMap.func_148746_a(item, id);
            Field delegateField = Item.class.getField("delegate");
            @SuppressWarnings("unchecked")
            RegistryDelegate.Delegate<Item> delegate = (RegistryDelegate.Delegate<Item>) delegateField.get(item);
            Field nameField = delegate.getClass()
                .getDeclaredField("name");
            nameField.setAccessible(true);
            nameField.set(delegate, name);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
        return item;
    }

    private static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count, 0);
    }

    private static ItemStack stack(Item item, int count, int damage) {
        return new ItemStack(item, count, damage);
    }

    /** A loaded, non-network inventory tile entity the scanner and connector can target. */
    private static final class TestChest extends TileEntity implements IInventory {

        private final ItemStack[] slots;

        TestChest(int size) {
            slots = new ItemStack[size];
        }

        void put(int slot, ItemStack stack) {
            slots[slot] = stack == null || stack.stackSize <= 0 ? null : stack.copy();
        }

        int totalItems() {
            int total = 0;
            for (ItemStack stack : slots) {
                if (stack != null) {
                    total += stack.stackSize;
                }
            }
            return total;
        }

        @Override
        public int getSizeInventory() {
            return slots.length;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return slots[slot] == null ? null : slots[slot].copy();
        }

        @Override
        public ItemStack decrStackSize(int slot, int count) {
            ItemStack stack = slots[slot];
            if (stack == null || count <= 0) {
                return null;
            }
            int take = Math.min(count, stack.stackSize);
            ItemStack out = stack.copy();
            out.stackSize = take;
            stack.stackSize -= take;
            if (stack.stackSize <= 0) {
                slots[slot] = null;
            }
            return out;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int slot) {
            return getStackInSlot(slot);
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            slots[slot] = stack == null || stack.stackSize <= 0 ? null : stack.copy();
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
        public boolean isItemValidForSlot(int slot, ItemStack stack) {
            return true;
        }
    }

    /** Loaded world cells for scanner/StorageAccess tests. */
    private static final class TestWorld implements StorageWorld {

        private final Map<String, TileEntity> tiles = new HashMap<String, TileEntity>();
        private final Set<String> nodes = new HashSet<String>();
        private final Object key = new Object();

        String at(int x, int y, int z) {
            return x + "," + y + "," + z;
        }

        void put(int x, int y, int z, TileEntity tile, boolean networkNode) {
            tiles.put(at(x, y, z), tile);
            if (networkNode) {
                nodes.add(at(x, y, z));
            }
        }

        @Override
        public boolean isLoaded(int x, int y, int z) {
            return tiles.containsKey(at(x, y, z));
        }

        @Override
        public TileEntity getTileEntity(int x, int y, int z) {
            if (!isLoaded(x, y, z)) {
                throw new AssertionError("unloaded read " + at(x, y, z));
            }
            return tiles.get(at(x, y, z));
        }

        @Override
        public Integer getChestType(int x, int y, int z) {
            return null;
        }

        @Override
        public boolean isNetworkNode(int x, int y, int z) {
            return nodes.contains(at(x, y, z));
        }

        @Override
        public boolean isCable(int x, int y, int z) {
            return false;
        }

        @Override
        public Object worldKey() {
            return key;
        }
    }

    @Test
    void interfaceNetworkRefillsGivesBackAndDropsNothingWhenFull() {
        Item a = item(64);
        TestWorld world = new TestWorld();
        TestChest chest = new TestChest(2);
        chest.put(0, stack(a, 50));
        world.put(3, 0, 0, chest, false);
        TileEntityStorageConnector connector = new TileEntityStorageConnector(5); // faces east to chest
        world.put(2, 0, 0, connector, true);

        NetworkView view = NetworkScanner.scan(world, 2, 0, 0);
        assertEquals(
            1,
            view.storages()
                .size());

        InterfaceEngine engine = new InterfaceEngine();
        assertTrue(engine.setTemplateItem(0, stack(a, 1)));
        engine.setAmount(0, 20);
        InterfaceNetwork.step(engine, view);
        assertEquals(20, engine.held(0));
        assertEquals(30, chest.totalItems());
        assertEquals(20, engine.held(0));

        // Change the target down: the excess returns to the chest.
        engine.setAmount(0, 7);
        InterfaceNetwork.step(engine, view);
        assertEquals(7, engine.held(0));
        assertEquals(43, chest.totalItems());

        // Outside insert goes straight to the chest and returns what does not fit.
        TestChest tiny = new TestChest(1);
        tiny.put(0, stack(a, 60));
        world.put(3, 0, 0, tiny, false);
        NetworkView view2 = NetworkScanner.scan(world, 2, 0, 0);
        List<IInventory> inventories = InterfaceNetwork.inventories(view2);
        engine.setNetwork(inventories);
        engine.clearTemplate(0);
        InterfaceEngine outside = new InterfaceEngine();
        outside.setNetwork(inventories);
        ItemStack remainder = outside.insertExternal(stack(a, 10), false);
        assertEquals(6, remainder.stackSize);
        assertEquals(64, tiny.totalItems());
        assertEquals(7, engine.held(0));

        // Breaking the block gives buffered items back into the network; when the network is
        // full the same 7 items are returned to drop, never lost or doubled.
        engine.setNetwork(inventories);
        List<ItemStack> spilled = InterfaceNetwork.emptyInto(engine, view2);
        assertEquals(1, spilled.size());
        assertEquals(7, spilled.get(0).stackSize);
        assertEquals(64, tiny.totalItems());
        assertEquals(0, engine.held(0));
    }

    /** Diamonds in piles of 16, 8 and 8 went into an Interface that keeps a stack: never more, never less. */
    @Test
    void pilesSentThroughAnInterfaceThatKeepsAStackAreNeverDoubled() {
        java.util.Random random = new java.util.Random(31L);
        for (int round = 0; round < 400; round++) {
            Item a = item(64);
            TestWorld world = new TestWorld();
            TestChest first = new TestChest(1 + random.nextInt(4));
            TestChest second = new TestChest(1 + random.nextInt(3));
            world.put(3, 0, 0, first, false);
            world.put(2, 0, 0, new TileEntityStorageConnector(5), true);
            world.put(2, 1, 0, new io.github.miguelsilvaporto.sccport.block.TileEntityCable(true), true);
            world.put(2, 2, 0, new TileEntityStorageConnector(5), true);
            world.put(3, 2, 0, second, false);
            NetworkView view = NetworkScanner.scan(world, 2, 0, 0);
            InterfaceEngine engine = new InterfaceEngine();
            assertTrue(engine.setTemplateItem(0, stack(a, 1)));
            engine.setAmount(0, random.nextBoolean() ? 64 : 1 + random.nextInt(200));
            int[] piles = { 16, 8, 8, random.nextInt(65) };
            int all = 32 + piles[3];
            for (int click = 0; click < 40; click++) {
                int pile = random.nextInt(piles.length);
                if (random.nextInt(3) == 0) {
                    InterfaceNetwork.step(engine, view);
                } else if (random.nextInt(6) == 0 && engine.held(0) > 0) {
                    ItemStack taken = engine.itemView()
                        .decrStackSize(0, 1 + random.nextInt(64));
                    piles[pile] += taken == null ? 0 : taken.stackSize;
                } else if (piles[pile] > 0) {
                    ItemStack rest = InterfaceNetwork.insert(engine, view, stack(a, piles[pile]), false);
                    piles[pile] = rest == null ? 0 : rest.stackSize;
                }
                int now = piles[0] + piles[1]
                    + piles[2]
                    + piles[3]
                    + engine.held(0)
                    + first.totalItems()
                    + second.totalItems();
                assertEquals(all, now, "round " + round + " click " + click);
            }
        }
    }

    @Test
    void interfacePutsNothingIntoANetworkThatIsStillBeingRead() {
        Item a = item(64);
        TestWorld world = new TestWorld();
        List<TestChest> chests = new ArrayList<TestChest>();
        for (int i = 0; i < 256; i++) {
            world.put(i, 0, 0, new io.github.miguelsilvaporto.sccport.block.TileEntityCable(true), true);
            world.put(i, 0, 1, new TileEntityStorageConnector(3), true);
            TestChest chest = new TestChest(27);
            chests.add(chest);
            world.put(i, 0, 2, chest, false);
        }
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        assertEquals(
            256,
            view.storages()
                .size());
        view.advanceRefresh(0L);
        assertTrue(view.isDiscovering(), "256 chests need more than one discovery turn");

        InterfaceEngine engine = new InterfaceEngine();
        assertEquals(7, engine.addToBufferDirect(0, stack(a, 7)));
        List<ItemStack> leftovers = InterfaceNetwork.emptyInto(engine, view);
        assertEquals(1, leftovers.size(), "the buffered stack must not go into a half-read network");
        assertEquals(7, leftovers.get(0).stackSize);
        int stored = 0;
        for (TestChest chest : chests) {
            stored += chest.totalItems();
        }
        assertEquals(0, stored, "no chest was written while the network was still being read");

        int tick = 1;
        while (view.isDiscovering() && tick < 100) {
            view.advanceRefresh(tick++);
        }
        assertFalse(view.isDiscovering(), "discovery finished");
        assertEquals(7, engine.addToBufferDirect(0, stack(a, 7)));
        assertTrue(
            InterfaceNetwork.emptyInto(engine, view)
                .isEmpty(),
            "once the reading is done the interface returns its buffer to the network");
        stored = 0;
        for (TestChest chest : chests) {
            stored += chest.totalItems();
        }
        assertEquals(7, stored);
    }

    @Test
    void subnetBulkStorageExposesRemoteStockAndSurvivesCircle() {
        Item a = item(64);
        TestChest remote = new TestChest(2);
        remote.put(0, stack(a, 25));
        final Object id = new Object();
        final List<IInventory> list = new ArrayList<IInventory>();
        list.add(remote);
        SubnetBulkStorage subnet = new SubnetBulkStorage(new SubnetBulkStorage.Remote() {

            @Override
            public List<IInventory> inventories() {
                return list;
            }

            @Override
            public Object identity() {
                return id;
            }
        });
        assertEquals(2, subnet.getSlotCount());
        assertEquals(25, subnet.getCount(0));
        assertTrue(subnet.isOccupied(0));
        assertEquals(ItemKey.of(stack(a, 1)), ItemKey.of(subnet.getPrototype(0)));
        assertNull(subnet.getPrototype(1));
        assertFalse(subnet.isOccupied(1));

        long extracted = subnet.extract(0, stack(a, 1), 9, false);
        assertEquals(9, extracted);
        assertEquals(16, remote.totalItems());
        assertEquals(16, subnet.getCount(0));

        long inserted = subnet.insert(1, stack(a, 5), 5, false);
        assertEquals(5, inserted);
        assertEquals(21, remote.totalItems());
        assertEquals(21, subnet.getCount(0));

        // Simulated calls do not move anything.
        assertEquals(21, remote.totalItems());
        long simulated = subnet.extract(0, stack(a, 1), 100, true);
        assertTrue(simulated > 0);
        assertEquals(21, remote.totalItems());

        // Two subnet views looking at each other stop instead of recursing forever.
        final SubnetBulkStorage[] views = new SubnetBulkStorage[2];
        final List<IInventory> listA = new ArrayList<IInventory>();
        final List<IInventory> listB = new ArrayList<IInventory>();
        final Object idA = new Object();
        final Object idB = new Object();
        views[0] = new SubnetBulkStorage(new SubnetBulkStorage.Remote() {

            @Override
            public List<IInventory> inventories() {
                return listA;
            }

            @Override
            public Object identity() {
                return idA;
            }
        });
        views[1] = new SubnetBulkStorage(new SubnetBulkStorage.Remote() {

            @Override
            public List<IInventory> inventories() {
                return listB;
            }

            @Override
            public Object identity() {
                return idB;
            }
        });
        TestChest chestA = new TestChest(1);
        chestA.put(0, stack(a, 3));
        listA.add(chestA);
        listA.add(new SubnetAsInventory(views[1]));
        listB.add(new SubnetAsInventory(views[0]));
        long count = views[0].getCount(0);
        assertEquals(3, count);
        assertEquals(2, views[0].getSlotCount());
    }

    /** Adapts a subnet bulk storage as an IInventory so a Remote list can contain the other side. */
    private static final class SubnetAsInventory implements IInventory {

        private final SubnetBulkStorage subnet;

        SubnetAsInventory(SubnetBulkStorage subnet) {
            this.subnet = subnet;
        }

        @Override
        public int getSizeInventory() {
            return subnet.getSlotCount();
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            ItemStack prototype = subnet.getPrototype(slot);
            if (prototype == null) {
                return null;
            }
            long count = subnet.getCount(slot);
            if (count <= 0) {
                return null;
            }
            prototype.stackSize = (int) Math.min(count, prototype.getMaxStackSize());
            return prototype;
        }

        @Override
        public ItemStack decrStackSize(int slot, int count) {
            ItemStack stack = getStackInSlot(slot);
            if (stack == null) {
                return null;
            }
            long taken = subnet.extract(slot, stack, count, false);
            if (taken <= 0) {
                return null;
            }
            stack.stackSize = (int) taken;
            return stack;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int slot) {
            return getStackInSlot(slot);
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            if (stack != null) {
                subnet.insert(slot, stack, stack.stackSize, false);
            }
        }

        @Override
        public String getInventoryName() {
            return "subnet";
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
        public boolean isItemValidForSlot(int slot, ItemStack stack) {
            return subnet.canInsert(slot, stack);
        }
    }

    @Test
    void interfaceTileEntityNbtKeepsBuffersAndTemplatesAndNeverLosesItems() {
        Item a = item(64);
        Item b = item(16);
        TileEntityInterface tile = new TileEntityInterface();
        tile.engine()
            .setTemplateItem(0, stack(a, 1));
        tile.engine()
            .setAmount(0, 33);
        tile.engine()
            .setTemplateExact(1, stack(a, 1, 2));
        tile.engine()
            .setTemplateOre(2, "ingot*", stack(b, 1));
        tile.engine()
            .setTemplateFluid(3, "water");
        tile.engine()
            .addToBufferDirect(0, stack(a, 70));
        tile.setPlacedBy(java.util.UUID.fromString("12345678-1234-5678-9abc-def012345678"));
        tile.returns()
            .add(stack(b, 3));

        NBTTagCompound saved = new NBTTagCompound();
        tile.writeToNBT(saved);
        TileEntityInterface loaded = new TileEntityInterface();
        loaded.readFromNBT(saved);
        assertEquals(
            70,
            loaded.engine()
                .held(0));
        assertEquals(
            33,
            loaded.engine()
                .amount(0));
        assertTrue(
            loaded.engine()
                .templateMatches(0, stack(a, 1, 5)));
        assertTrue(
            loaded.engine()
                .templateMatches(1, stack(a, 1, 2)));
        assertFalse(
            loaded.engine()
                .templateMatches(1, stack(a, 1, 3)));
        assertEquals(
            "ingot*",
            loaded.engine()
                .templateOrePattern(2));
        assertEquals(
            "water",
            loaded.engine()
                .templateFluidName(3));
        assertEquals(tile.placedBy(), loaded.placedBy());
        assertEquals(
            1,
            loaded.returns()
                .size());
        assertEquals(
            3,
            loaded.returns()
                .get(0).stackSize);
        assertEquals(
            70,
            loaded.bufferSnapshot()
                .get(0).stackSize);

        // The buffer drops as normal-stack chunks and never disappears when there is no storage.
        List<ItemStack> leftovers = io.github.miguelsilvaporto.sccport.parts.InterfaceNetwork
            .emptyInto(loaded.engine(), null);
        int total = 0;
        for (ItemStack leftover : leftovers) {
            total += leftover.stackSize;
            assertTrue(leftover.stackSize <= 64);
        }
        assertEquals(70, total);
        assertEquals(
            0,
            loaded.engine()
                .held(0));
    }

    @Test
    void storageAccessTreatsSubnetStorageAsRemoteStockAndCountsItOnce() {
        Item a = item(64);
        TestChest remote = new TestChest(1);
        remote.put(0, stack(a, 12));
        final List<IInventory> remoteList = Arrays.<IInventory>asList(remote);
        final Object id = new Object();
        final BulkStorage subnet = new SubnetBulkStorage(new SubnetBulkStorage.Remote() {

            @Override
            public List<IInventory> inventories() {
                return remoteList;
            }

            @Override
            public Object identity() {
                return id;
            }
        });
        final TileEntityInterface iface = new TileEntityInterface() {

            @Override
            public BulkStorage subnetStorage() {
                return subnet;
            }
        };
        TestWorld world = new TestWorld();
        world.put(5, 0, 0, iface, true);
        StorageAccess.Storage storage = StorageAccess.at(world, 5, 0, 0, 0);
        assertNotNull(storage);
        assertEquals(12L, storage.count(ItemKey.of(stack(a, 1))));
        Map<ItemKey, Long> listed = storage.list();
        assertEquals(12L, listed.get(ItemKey.of(stack(a, 1))));
        assertNotNull(StorageAccess.key(world, 5, 0, 0, 0));
    }
}
