/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Tests of the Item Collector, Constructor and Destructor: filters, limits, NBT, settings
 * hooks, tool wear and item conservation helpers.
 */
package io.github.miguelsilvaporto.sccport.parts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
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
import io.github.miguelsilvaporto.sccport.storage.ConductiveNode;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;

public class MachinePartsTest {

    private static final AtomicInteger NEXT_ID = new AtomicInteger(27000);

    static {
        map(TileEntityItemCollector.class);
        map(TileEntityConstructor.class);
        map(TileEntityDestructor.class);
    }

    private static void map(Class<? extends TileEntity> type) {
        try {
            TileEntity.addMapping(type, "scc_test_" + type.getSimpleName());
        } catch (IllegalArgumentException alreadyThere) {
            // Another test mapped it first.
        }
    }

    private static Item item() {
        Item item = new Item().setMaxStackSize(64);
        int id = NEXT_ID.getAndIncrement();
        try {
            RegistryNamespaced registry = Item.itemRegistry;
            Field objectsField = RegistrySimple.class.getDeclaredField("registryObjects");
            objectsField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<String, Item> objects = (Map<String, Item>) objectsField.get(registry);
            String name = "scc_parts_machine_test:" + id;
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

    private static String registryName(Item item) {
        return Item.itemRegistry.getNameForObject(item);
    }

    @Test
    public void itemFilterHandlesWhitelistBlacklistAndDenyEntries() {
        Item a = item();
        Item b = item();
        ItemFilter filter = new ItemFilter();
        assertTrue(filter.isEmpty());
        assertTrue(filter.accepts(new ItemStack(a, 1, 0)));
        filter.set(0, "i:" + registryName(a));
        assertFalse(filter.isEmpty());
        assertTrue(filter.accepts(new ItemStack(a, 1, 0)));
        assertFalse(filter.accepts(new ItemStack(b, 1, 0)));
        filter.setBlacklist(true);
        assertFalse(filter.accepts(new ItemStack(a, 1, 0)));
        assertTrue(filter.accepts(new ItemStack(b, 1, 0)));
        filter.setBlacklist(false);
        filter.set(1, "!i:" + registryName(b));
        assertTrue(filter.accepts(new ItemStack(a, 1, 0)));
        assertFalse(filter.accepts(new ItemStack(b, 1, 0)));
        assertEquals(
            1,
            filter.positiveEntries()
                .size());
        filter.set(0, null);
        filter.set(1, null);
        assertTrue(filter.isEmpty());
        filter.set(0, "i:" + registryName(a));
        NBTTagCompound tag = new NBTTagCompound();
        filter.save(tag);
        ItemFilter loaded = new ItemFilter();
        loaded.load(tag);
        assertEquals("i:" + registryName(a), loaded.entry(0));
        assertFalse(loaded.blacklist());
        assertEquals("i:" + registryName(a), ItemFilter.entryFor(new ItemStack(a, 1, 0)));
        assertNotNull(ItemFilter.stackOfEntry("i:" + registryName(a)));
        assertNull(ItemFilter.stackOfEntry("not-an-item"));
        assertNull(ItemFilter.itemOfEntry("i:missing:item"));
    }

    @Test
    public void itemFilterRespectsDamageOfSubtypeItemsAndOldEntriesStillMatch() {
        Item variant = item();
        variant.setHasSubtypes(true);
        String legacy = "i:" + registryName(variant);
        ItemFilter filter = new ItemFilter();
        filter.set(0, legacy);
        assertTrue(filter.accepts(new ItemStack(variant, 1, 0)));
        assertTrue(filter.accepts(new ItemStack(variant, 1, 7)), "old damage-less entries keep matching all sub types");
        assertEquals(
            0,
            ItemFilter.stackOfEntry(legacy)
                .getItemDamage());

        String entry = ItemFilter.entryFor(new ItemStack(variant, 1, 7));
        assertEquals(legacy + "|7", entry);
        assertEquals(
            7,
            ItemFilter.stackOfEntry(entry)
                .getItemDamage());
        assertEquals(
            7,
            ItemFilter.keyOfEntry(entry)
                .getDamage());
        filter.set(0, entry);
        assertFalse(filter.accepts(new ItemStack(variant, 1, 3)));
        assertTrue(filter.accepts(new ItemStack(variant, 1, 7)));
        filter.set(0, null);
        filter.set(1, "!" + entry);
        assertFalse(filter.accepts(new ItemStack(variant, 1, 7)));
        assertTrue(filter.accepts(new ItemStack(variant, 1, 3)), "a denied sub type does not veto other variants");

        NBTTagCompound tag = new NBTTagCompound();
        filter.save(tag);
        ItemFilter loaded = new ItemFilter();
        loaded.load(tag);
        assertEquals("!" + entry, loaded.entry(1));
        assertTrue(loaded.accepts(new ItemStack(variant, 1, 3)));
    }

    @Test
    public void failedConstructorPlacementsReturnItemsToStoreOrSink() {
        Item a = item();
        ItemKey key = ItemKey.of(new ItemStack(a, 1, 0));
        assertNotNull(key);
        TestStore store = new TestStore(100L);
        store.add(key, 3L);
        final boolean[] useCalled = new boolean[1];
        boolean used = PartMachineLogic.takeAndUse(store, key, new PartMachineLogic.Use() {

            @Override
            public boolean use(ItemStack stack) {
                useCalled[0] = true;
                return false;
            }
        }, new PartMachineLogic.Sink() {

            @Override
            public void drop(ItemStack stack) {}
        });
        assertTrue(useCalled[0]);
        assertFalse(used);
        assertEquals(3L, store.count(key));

        // A one-way store cannot take the item back: it must reach the sink, never vanish.
        TestStore oneWay = new TestStore(100L);
        oneWay.refuseInsert = true;
        oneWay.add(key, 1L);
        final long[] sunk = new long[1];
        boolean usedOneWay = PartMachineLogic.takeAndUse(oneWay, key, new PartMachineLogic.Use() {

            @Override
            public boolean use(ItemStack stack) {
                return false;
            }
        }, new PartMachineLogic.Sink() {

            @Override
            public void drop(ItemStack stack) {
                sunk[0] += stack.stackSize;
            }
        });
        assertFalse(usedOneWay);
        assertEquals(0L, oneWay.count(key));
        assertEquals(1L, sunk[0]);
        assertEquals(1L, oneWay.total() + sunk[0]);
        assertFalse(PartMachineLogic.takeAndUse(null, key, null, null));
    }

    @Test
    public void failedSuccessSinksPreserveCountsForCollectorAndDestructor() {
        Item a = item();
        Item b = item();
        ItemKey keyA = ItemKey.of(new ItemStack(a, 1, 0));
        ItemKey keyB = ItemKey.of(new ItemStack(b, 1, 0));
        TestStore store = new TestStore(10L);
        store.add(keyA, 2L);
        assertNull(PartMachineLogic.collectIntoStore(store, new ItemStack(a, 5, 0)));
        assertEquals(7L, store.count(keyA));
        TestStore partial = new TestStore(5L);
        partial.add(keyA, 2L);
        ItemStack remainder = PartMachineLogic.collectIntoStore(partial, new ItemStack(a, 5, 0));
        assertNotNull(remainder);
        assertEquals(2, remainder.stackSize);
        assertEquals(5L, partial.count(keyA));
        assertEquals(7L, partial.count(keyA) + remainder.stackSize);
        TestStore full = new TestStore(2L);
        full.add(keyA, 2L);
        ItemStack none = PartMachineLogic.collectIntoStore(full, new ItemStack(a, 5, 0));
        assertNotNull(none);
        assertEquals(5, none.stackSize);
        assertEquals(2L, full.total());
        assertEquals(7L, full.total() + none.stackSize);

        TestStore target = new TestStore(100L);
        assertTrue(PartMachineLogic.canFit(target, java.util.Arrays.asList(new ItemStack(a, 3, 0))));
        assertEquals(0L, target.total());
        assertTrue(PartMachineLogic.deliverDrops(target, java.util.Arrays.asList(new ItemStack(a, 3, 0)), null));
        assertEquals(3L, target.count(keyA));
        assertTrue(PartMachineLogic.deliverDrops(target, java.util.Arrays.asList(new ItemStack(b, 2, 0)), null));
        assertEquals(2L, target.count(keyB));

        TestStore small = new TestStore(4L);
        small.add(keyA, 2L);
        final java.util.ArrayList<ItemStack> sunk = new java.util.ArrayList<ItemStack>();
        boolean delivered = PartMachineLogic
            .deliverDrops(small, java.util.Arrays.asList(new ItemStack(a, 3, 0)), new PartMachineLogic.Sink() {

                @Override
                public void drop(ItemStack stack) {
                    sunk.add(stack.copy());
                }
            });
        // Two of the three fit, the third falls to the ground.
        assertFalse(delivered);
        assertEquals(4L, small.count(keyA));
        assertEquals(0L, small.count(keyB));
        assertEquals(4L, small.total());
        int sunkCount = 0;
        for (ItemStack stack : sunk) {
            sunkCount += stack.stackSize;
        }
        assertEquals(1, sunkCount);
        assertEquals(5L, small.count(keyA) + sunkCount);
    }

    @Test
    public void toolWearAndDurabilityStopRulesHold() {
        Item tool = item().setMaxStackSize(1)
            .setMaxDamage(3);
        ItemStack stack = new ItemStack(tool, 1, 0);
        assertFalse(PartMachineLogic.toolSpent(stack));
        ItemStack worn1 = PartMachineLogic.damageTool(stack);
        assertEquals(1, worn1.getItemDamage());
        ItemStack worn2 = PartMachineLogic.damageTool(worn1);
        assertEquals(2, worn2.getItemDamage());
        assertTrue(PartMachineLogic.toolSpent(worn2));
        assertEquals(
            2,
            PartMachineLogic.damageTool(worn2)
                .getItemDamage());
        ItemStack plain = new ItemStack(item(), 1, 0);
        assertFalse(PartMachineLogic.toolSpent(plain));
        assertNull(PartMachineLogic.damageTool(null));
        assertFalse(PartMachineLogic.toolSpent(null));
    }

    @Test
    public void collectorDefaultsClampNbtAndSettingsKeepTheCounter() {
        TileEntityItemCollector tile = new TileEntityItemCollector();
        assertEquals(3, tile.range());
        assertEquals(10, tile.every());
        tile.setRange(-5);
        assertEquals(1, tile.range());
        tile.setRange(99);
        assertEquals(8, tile.range());
        tile.setEvery(0);
        assertEquals(1, tile.every());
        tile.setEvery(500);
        assertEquals(100, tile.every());
        Item a = item();
        tile.setFilterEntry(0, "i:" + registryName(a));
        tile.setFilterBlacklist(true);
        NBTTagCompound tag = new NBTTagCompound();
        tile.writeToNBT(tag);
        TileEntityItemCollector loaded = new TileEntityItemCollector();
        loaded.readFromNBT(tag);
        assertEquals(8, loaded.range());
        assertEquals(100, loaded.every());
        assertTrue(
            loaded.filter()
                .blacklist());
        assertEquals(
            "i:" + registryName(a),
            loaded.filter()
                .entry(0));

        NBTTagCompound settings = tile.copySettings();
        TileEntityItemCollector other = new TileEntityItemCollector();
        other.readFromNBT(tag);
        assertTrue(other.pasteSettings(settings));
        assertEquals(8, other.range());
        assertEquals(100, other.every());
        assertTrue(
            other.filter()
                .blacklist());
    }

    @Test
    public void constructorDefaultsCycleSettingsAndNbt() {
        TileEntityConstructor tile = new TileEntityConstructor();
        assertEquals(TileEntityConstructor.MODE_PLACE, tile.mode());
        assertEquals(TileEntityConstructor.ORDER_FIRST, tile.order());
        assertEquals(10, tile.every());
        tile.cycleMode();
        assertEquals(TileEntityConstructor.MODE_DROP, tile.mode());
        tile.cycleOrder();
        assertEquals(TileEntityConstructor.ORDER_ROUND, tile.order());
        tile.cycleOrder();
        assertEquals(TileEntityConstructor.ORDER_RANDOM, tile.order());
        tile.cycleOrder();
        assertEquals(TileEntityConstructor.ORDER_FIRST, tile.order());
        tile.setEvery(0);
        assertEquals(1, tile.every());
        tile.setEvery(1000);
        assertEquals(100, tile.every());
        Item a = item();
        tile.setFilterEntry(2, "i:" + registryName(a));
        tile.cycleMode();
        NBTTagCompound tag = new NBTTagCompound();
        tile.writeToNBT(tag);
        TileEntityConstructor loaded = new TileEntityConstructor();
        loaded.readFromNBT(tag);
        assertEquals(TileEntityConstructor.MODE_PLACE, loaded.mode());
        assertEquals(TileEntityConstructor.ORDER_FIRST, loaded.order());
        assertEquals(100, loaded.every());
        assertEquals(
            "i:" + registryName(a),
            loaded.filter()
                .entry(2));

        NBTTagCompound settings = loaded.copySettings();
        TileEntityConstructor other = new TileEntityConstructor();
        assertTrue(other.pasteSettings(settings));
        assertEquals(
            "i:" + registryName(a),
            other.filter()
                .entry(2));
        assertEquals(100, other.every());
        assertFalse(other.pasteSettings(null));
    }

    @Test
    public void destructorInventoryNbtAndSettingsPreserveTheTool() {
        TileEntityDestructor tile = new TileEntityDestructor();
        assertEquals(10, tile.every());
        assertEquals(1, tile.getSizeInventory());
        assertNull(tile.getStackInSlot(0));
        Item tool = item().setMaxStackSize(1)
            .setMaxDamage(32);
        ItemStack toolStack = new ItemStack(tool, 1, 4);
        tile.setInventorySlotContents(0, new ItemStack(tool, 5, 4));
        assertNotNull(tile.getStackInSlot(0));
        assertEquals(1, tile.getStackInSlot(0).stackSize);
        assertEquals(
            4,
            tile.getStackInSlot(0)
                .getItemDamage());
        tile.setEvery(500);
        assertEquals(100, tile.every());
        Item a = item();
        assertTrue(tile.addFilter(new ItemStack(a, 3, 0)));
        assertEquals(
            "i:" + registryName(a),
            tile.filter()
                .entry(0));
        tile.setBlacklist(true);
        NBTTagCompound tag = new NBTTagCompound();
        tile.writeToNBT(tag);
        TileEntityDestructor loaded = new TileEntityDestructor();
        loaded.readFromNBT(tag);
        assertEquals(100, loaded.every());
        assertTrue(
            loaded.filter()
                .blacklist());
        assertEquals(
            "i:" + registryName(a),
            loaded.filter()
                .entry(0));
        assertNotNull(loaded.tool());
        assertEquals(
            4,
            loaded.tool()
                .getItemDamage());
        NBTTagCompound settings = tile.copySettings();
        assertFalse(settings.hasKey("tool"));
        TileEntityDestructor other = new TileEntityDestructor();
        ItemStack otherTool = new ItemStack(tool, 1, 1);
        other.setInventorySlotContents(0, otherTool);
        assertTrue(other.pasteSettings(settings));
        assertEquals(100, other.every());
        assertTrue(
            other.filter()
                .blacklist());
        assertNotNull(other.tool());
        assertEquals(
            1,
            other.tool()
                .getItemDamage());
        ItemStack cut = loaded.decrStackSize(0, 1);
        assertNotNull(cut);
        assertNull(loaded.tool());
        assertNull(tile.decrStackSize(1, 1));
    }

    @Test
    public void destructorAndConstructorRememberTheirOwnerForProtection() {
        UUID owner = UUID.fromString("12345678-1234-5678-9abc-def012345678");
        TileEntityDestructor destructor = new TileEntityDestructor();
        destructor.setOwner(owner, "Alice");
        NBTTagCompound saved = new NBTTagCompound();
        destructor.writeToNBT(saved);
        TileEntityDestructor loadedDestructor = new TileEntityDestructor();
        loadedDestructor.readFromNBT(saved);
        assertEquals(owner, loadedDestructor.owner());
        assertEquals("Alice", loadedDestructor.ownerName());

        TileEntityConstructor constructor = new TileEntityConstructor();
        constructor.setOwner(owner, "Bob");
        NBTTagCompound savedConstructor = new NBTTagCompound();
        constructor.writeToNBT(savedConstructor);
        TileEntityConstructor loadedConstructor = new TileEntityConstructor();
        loadedConstructor.readFromNBT(savedConstructor);
        assertEquals(owner, loadedConstructor.owner());
        assertEquals("Bob", loadedConstructor.ownerName());

        assertEquals(
            owner,
            PartProtection.profileFor(owner, "Bob")
                .getId());
        assertEquals(
            "Bob",
            PartProtection.profileFor(owner, "Bob")
                .getName());
        assertEquals(
            "[SCC]",
            PartProtection.profileFor(owner, "")
                .getName());
        assertNotNull(
            PartProtection.profileFor(null, null)
                .getId());
    }

    @Test
    public void wrenchAndFacingRulesCoverTheThreeMachines() {
        BlockItemCollector collector = new BlockItemCollector();
        BlockConstructor constructor = new BlockConstructor();
        BlockDestructor destructor = new BlockDestructor();
        assertTrue(PartWrenchLogic.isPartBlock(collector));
        assertTrue(PartWrenchLogic.isPartBlock(constructor));
        assertTrue(PartWrenchLogic.isPartBlock(destructor));
        assertFalse(PartWrenchLogic.canTurn(collector));
        assertTrue(PartWrenchLogic.canTurn(constructor));
        assertTrue(PartWrenchLogic.canTurn(destructor));
        assertEquals(1, PartFrontTurn.next(0, false));
        assertEquals(5, PartFrontTurn.next(0, true));
        assertEquals(0, PartFrontTurn.next(5, false));
        assertEquals(4, PartFrontTurn.facingOf(4 | 8));
        assertEquals(1, PartWrenchLogic.turnedMeta(constructor, 0));
        assertEquals(0, PartWrenchLogic.turnedMeta(constructor, 5));
        assertEquals(3, PartWrenchLogic.facingOf(destructor, 3));
        assertEquals(3, PartFrontTurn.facingOf(3 | 8));
    }

    @Test
    public void holdsItemsDetectsInventoriesAndOwnNetworkDetectionUsesConduction() {
        SimpleInventory inventory = new SimpleInventory();
        assertFalse(PartMachineLogic.holdsItems(null));
        assertFalse(PartMachineLogic.holdsItems(inventory));
        inventory.stack = new ItemStack(item(), 1, 0);
        assertTrue(PartMachineLogic.holdsItems(inventory));

        TileEntityConstructor ownTile = new TileEntityConstructor();
        assertTrue(PartMachineLogic.isOwnNetworkBlock(new BlockConstructor(), ownTile));
        TileEntity openTile = new OpenTile();
        assertFalse(PartMachineLogic.isOwnNetworkBlock(new BlockConstructor(), openTile));
        assertFalse(PartMachineLogic.isOwnNetworkBlock(net.minecraft.init.Blocks.stone, null));
    }

    private static final class OpenTile extends TileEntity implements ConductiveNode {

        @Override
        public boolean conducts() {
            return false;
        }
    }

    private static final class SimpleInventory extends TileEntity implements IInventory {

        ItemStack stack;

        @Override
        public int getSizeInventory() {
            return 1;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return slot == 0 ? stack : null;
        }

        @Override
        public ItemStack decrStackSize(int slot, int amount) {
            return null;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int slot) {
            return null;
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack value) {
            stack = value;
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
        public boolean isItemValidForSlot(int slot, ItemStack value) {
            return true;
        }
    }

    private static final class TestStore implements ItemStore {

        private final Map<ItemKey, Long> items = new HashMap<ItemKey, Long>();
        private final long capacity;
        boolean refuseInsert;

        TestStore(long capacity) {
            this.capacity = capacity;
        }

        void add(ItemKey key, long amount) {
            Long current = items.get(key);
            items.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + amount));
        }

        long total() {
            long sum = 0L;
            for (Long value : items.values()) {
                sum += value == null ? 0L : value.longValue();
            }
            return sum;
        }

        @Override
        public Map<ItemKey, Long> list() {
            return new HashMap<ItemKey, Long>(items);
        }

        @Override
        public long count(ItemKey key) {
            Long value = items.get(key);
            return value == null ? 0L : value.longValue();
        }

        @Override
        public ItemStack insert(ItemStack input, boolean simulate) {
            if (input == null || input.stackSize <= 0 || input.getItem() == null) {
                return input;
            }
            if (refuseInsert) {
                return input.copy();
            }
            ItemKey key = ItemKey.of(input);
            if (key == null) {
                return input.copy();
            }
            long space = Math.max(0L, capacity - total());
            int add = (int) Math.min((long) input.stackSize, space);
            if (!simulate && add > 0) {
                add(key, add);
            }
            if (add >= input.stackSize) {
                return null;
            }
            ItemStack remainder = input.copy();
            remainder.stackSize -= add;
            return remainder;
        }

        @Override
        public ItemStack extract(ItemKey key, int amount, boolean simulate) {
            if (key == null || amount <= 0) {
                return null;
            }
            long have = count(key);
            int take = (int) Math.min(have, (long) amount);
            if (take <= 0) {
                return null;
            }
            if (!simulate) {
                long left = have - take;
                if (left <= 0L) {
                    items.remove(key);
                } else {
                    items.put(key, Long.valueOf(left));
                }
            }
            return key.toStack(take);
        }
    }
}
