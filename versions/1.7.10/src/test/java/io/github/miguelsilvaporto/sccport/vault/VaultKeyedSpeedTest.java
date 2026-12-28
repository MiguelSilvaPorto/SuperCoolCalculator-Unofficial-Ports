package io.github.miguelsilvaporto.sccport.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.ConnectorInventory;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkScanner;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;

/** Keyed vault path: operation counts, snapshot sharing and the 50,000-kind linear rules. */
class VaultKeyedSpeedTest {

    private static final int MANY = 50_000;

    @BeforeAll
    static void mappings() {
        VaultTestSupport.ensureTileMappings();
    }

    /** A vault that counts slot-prototype reads; the keyed path must never ask for one. */
    static final class CountingVault extends TileEntityItemVault {

        int prototypes;

        CountingVault(StorageTier tier) {
            super(tier);
        }

        @Override
        public ItemStack getPrototype(int slot) {
            prototypes++;
            return super.getPrototype(slot);
        }
    }

    static final class CountingTag extends NBTTagCompound {

        int hashCalls;
        int equalsCalls;

        CountingTag(int value) {
            setInteger("v", value);
        }

        @Override
        public int hashCode() {
            hashCalls++;
            return super.hashCode();
        }

        @Override
        public boolean equals(Object other) {
            equalsCalls++;
            return super.equals(other);
        }
    }

    private static ItemStack stack(Item item, int damage, int tag) {
        ItemStack stack = new ItemStack(item, 1, damage);
        if (tag >= 0) {
            NBTTagCompound compound = new NBTTagCompound();
            compound.setInteger("k", tag);
            stack.stackTagCompound = compound;
        }
        return stack;
    }

    private static List<ItemKey> fill(VaultItemStore store, int count) {
        Item[] items = new Item[50];
        for (int i = 0; i < items.length; i++) {
            items[i] = VaultTestSupport.item(64);
        }
        List<ItemKey> keys = new ArrayList<ItemKey>(count);
        for (int i = 0; i < count; i++) {
            ItemStack stack = stack(items[i % items.length], (i / items.length) % 1000, i);
            ItemKey key = ItemKey.of(stack);
            assertNotNull(key);
            assertEquals(1000L, store.insertKey(key, 1000L, false));
            keys.add(key);
        }
        return keys;
    }

    @Test
    void keyedCountExtractListAndInsertDoNotReadSlotPrototypesAtFiftyThousandKinds() {
        VaultTestSupport.FakeWorld world = new VaultTestSupport.FakeWorld();
        world.putCable(0, 0, 0);
        CountingVault vault = new CountingVault(StorageTier.SINGULARITY);
        vault.setTierHint(StorageTier.SINGULARITY);
        List<ItemKey> keys = fill(vault.itemStore(), MANY);
        world.putBlock(1, 0, 0, VaultStorage.block(VaultKind.ITEM, StorageTier.SINGULARITY), vault);

        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        assertEquals(
            1,
            view.storages()
                .size());
        ItemKey last = keys.get(MANY - 1);
        vault.prototypes = 0;

        assertEquals(1000L, view.count(last));
        assertEquals(0, vault.prototypes, "keyed count must use the index only");

        ItemStack taken = view.extract(last, 17, false);
        assertNotNull(taken);
        assertEquals(17, taken.stackSize);
        assertEquals(983L, vault.countOf(last));
        assertEquals(0, vault.prototypes, "keyed extract must use the index only");

        Map<ItemKey, Long> snapshot = view.list();
        assertEquals(MANY, snapshot.size());
        assertEquals(0, vault.prototypes, "keyed list builds the snapshot without prototypes");
        long version = view.version();
        for (int reader = 0; reader < 10; reader++) {
            assertSame(snapshot, view.list(), "all readers share one snapshot at version " + version);
        }
        assertEquals(version, view.version());
        assertThrows(UnsupportedOperationException.class, () -> snapshot.put(last, Long.valueOf(1L)));

        ItemStack fresh = stack(VaultTestSupport.item(64), 0, -1);
        ItemKey freshKey = ItemKey.of(fresh);
        assertNull(view.insert(fresh, false));
        assertEquals(1L, view.count(freshKey));
        assertSame(snapshot, view.list(), "the snapshot object is updated in place, not replaced");
        assertTrue(view.version() > version, "version rises on every change");
        assertEquals(0, vault.prototypes);
    }

    @Test
    void itemKeyHashesOnceSharesLiveInstancesAndRejectsQuicklyBeforeNbt() {
        Item item = VaultTestSupport.item(64);
        CountingTag tag = new CountingTag(42);
        ItemKey key = ItemKey.adopt(item, 3, tag);
        int hashCalls = tag.hashCalls;
        assertEquals(hashCalls, tag.hashCalls);
        int hash = key.hashCode();
        assertEquals(hash, key.hashCode());
        assertEquals(hashCalls, tag.hashCalls, "the hash is kept, not recomputed from NBT");

        CountingTag otherTag = new CountingTag(7);
        ItemKey other = ItemKey.adopt(item, 4, otherTag);
        assertFalse(key.equals(other));
        assertEquals(0, otherTag.equalsCalls, "different damage answers before comparing NBT");

        ItemStack first = stack(item, 5, 99);
        ItemKey shared = ItemKey.of(first);
        ItemKey same = ItemKey.of(first.copy());
        assertSame(shared, same, "one live instance per kind");
        assertEquals(shared, same);
        assertEquals(shared.hashCode(), same.hashCode());
    }

    @Test
    void removingAMiddleKindSwapsSlotsAndNobodyDependsOnOrder() {
        VaultItemStore store = new VaultItemStore(-1L, null);
        Item item = VaultTestSupport.item(64);
        ItemKey a = ItemKey.of(stack(item, 0, 1));
        ItemKey b = ItemKey.of(stack(item, 1, 2));
        ItemKey c = ItemKey.of(stack(item, 2, 3));
        store.insertKey(a, 10L, false);
        store.insertKey(b, 20L, false);
        store.insertKey(c, 30L, false);
        assertEquals(20L, store.extractKey(b, 20L, false));
        assertEquals(
            2,
            store.entries()
                .size());
        // Constant-time removal swaps the last entry into the freed slot; nobody may rely on order.
        assertEquals(
            a,
            store.entries()
                .get(0)
                .key());
        assertEquals(
            c,
            store.entries()
                .get(1)
                .key());
        assertEquals(10L, store.countOf(a));
        assertEquals(0L, store.countOf(b));
        assertEquals(30L, store.countOf(c));
        assertEquals(a, ItemKey.of(store.getPrototype(0)));
        assertEquals(c, ItemKey.of(store.getPrototype(1)));

        NBTTagCompound saved = new NBTTagCompound();
        store.save(saved);
        VaultItemStore loaded = new VaultItemStore(-1L, null);
        loaded.load(saved);
        assertEquals(10L, loaded.countOf(a));
        assertEquals(0L, loaded.countOf(b));
        assertEquals(30L, loaded.countOf(c));
    }

    @Test
    void randomTrafficMatchesSlowModelAndKeepsSnapshotInStep() {
        VaultTestSupport.FakeWorld world = new VaultTestSupport.FakeWorld();
        TileEntityItemVault vault = world.putVault(0, 0, 0, VaultKind.ITEM, StorageTier.BASIC);
        vault.setTierHint(StorageTier.BASIC);
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        Item[] items = new Item[4];
        for (int i = 0; i < items.length; i++) {
            items[i] = VaultTestSupport.item(64);
        }
        Map<ItemKey, Long> model = new LinkedHashMap<ItemKey, Long>();
        Map<ItemKey, Long> snapshot = view.list();
        Random random = new Random(0x5CC5EED1L);
        long version = view.version();
        for (int step = 0; step < 400; step++) {
            ItemKey key = ItemKey.of(stack(items[random.nextInt(items.length)], random.nextInt(3), random.nextInt(4)));
            int amount = 1 + random.nextInt(50);
            boolean insert = random.nextBoolean();
            boolean simulate = random.nextInt(5) == 0;
            if (insert) {
                ItemStack input = key.toStack(amount);
                ItemStack remainder = view.insert(input, simulate);
                int moved = amount - (remainder == null ? 0 : remainder.stackSize);
                if (!simulate && moved > 0) {
                    Long old = model.get(key);
                    model.put(key, Long.valueOf((old == null ? 0L : old.longValue()) + moved));
                }
            } else {
                ItemStack got = view.extract(key, amount, simulate);
                int moved = got == null ? 0 : got.stackSize;
                if (!simulate && moved > 0) {
                    long left = model.get(key) - moved;
                    if (left <= 0L) {
                        model.remove(key);
                    } else {
                        model.put(key, Long.valueOf(left));
                    }
                }
            }
            Map<ItemKey, Long> listed = view.list();
            assertSame(snapshot, listed);
            assertEquals(model, listed, "snapshot diverged from model at step " + step);
            assertEquals(model, slowModel(vault.itemStore()), "items lost or doubled at step " + step);
            long now = view.version();
            assertTrue(now >= version, "version went backwards");
            version = now;
        }
        // A change made directly in the vault is picked up from its content version.
        ItemKey direct = ItemKey.of(stack(items[0], 0, 42));
        vault.itemStore()
            .insertKey(direct, 7L, false);
        long before = view.version();
        assertEquals(
            Long.valueOf(7L),
            view.list()
                .get(direct));
        assertTrue(view.version() > before);
    }

    private static Map<ItemKey, Long> slowModel(VaultItemStore store) {
        Map<ItemKey, Long> totals = new LinkedHashMap<ItemKey, Long>();
        for (VaultItemStore.Entry entry : store.entries()) {
            if (entry.count() > 0L) {
                totals.put(entry.key(), Long.valueOf(entry.count()));
            }
        }
        return totals;
    }

    @Test
    void saveLoadAndSplitOfFiftyThousandNbtKindsAreLinearAndLossless() throws Exception {
        VaultItemStore store = new VaultItemStore(-1L, null);
        List<ItemKey> keys = fill(store, MANY);
        long started = System.nanoTime();
        NBTTagCompound saved = new NBTTagCompound();
        store.save(saved);
        VaultItemStore loaded = new VaultItemStore(-1L, null);
        loaded.load(saved);
        long loadAndSaveMs = (System.nanoTime() - started) / 1_000_000L;
        assertEquals(MANY, loaded.types());
        assertEquals(store.stored(), loaded.stored());
        for (int i = 0; i < 20; i++) {
            ItemKey key = keys.get((i * 2499) % MANY);
            assertEquals(1000L, loaded.countOf(key));
        }
        System.out.println("50,000 NBT kinds save+load=" + loadAndSaveMs + "ms");

        started = System.nanoTime();
        List<NBTTagCompound> parts = store.splitStore(28_000);
        long splitMs = (System.nanoTime() - started) / 1_000_000L;
        System.out.println("50,000 NBT kinds splitStore parts=" + parts.size() + " time=" + splitMs + "ms");
        assertTrue(parts.size() > 1);
        long total = 0L;
        for (NBTTagCompound part : parts) {
            total += VaultItemStore.storedInTag(part);
            NBTTagCompound wrapper = new NBTTagCompound();
            wrapper.setTag("BlockEntityTag", part);
            assertTrue(
                net.minecraft.nbt.CompressedStreamTools.compress(wrapper).length <= 28_000,
                "split part exceeded packet size");
        }
        assertEquals(store.stored(), total);
        assertTrue(loadAndSaveMs < 30_000L, "50,000 kind save/load took " + loadAndSaveMs + "ms");
        assertTrue(splitMs < 30_000L, "50,000 kind splitStore took " + splitMs + "ms");
    }

    @Test
    void keyedConnectorAppliesDifferenceByKeyRatherThanSlot() {
        VaultTestSupport.FakeWorld world = new VaultTestSupport.FakeWorld();
        TileEntityItemVault vault = world.putVault(0, 0, 0, VaultKind.ITEM, StorageTier.SINGULARITY);
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        Item itemA = VaultTestSupport.item(64);
        Item itemB = VaultTestSupport.item(64);
        ItemKey a = ItemKey.of(stack(itemA, 0, 1));
        ItemKey b = ItemKey.of(stack(itemB, 0, 2));
        view.insert(a.toStack(120), false);
        view.insert(b.toStack(50), false);
        ConnectorInventory inventory = new ConnectorInventory(
            view.storages()
                .get(0));
        inventory.applyDifference(-1, b.toStack(50), b.toStack(75));
        assertEquals(75L, vault.countOf(b));
        inventory.undoDifference(-1, b.toStack(50), b.toStack(75));
        assertEquals(50L, vault.countOf(b));
        // Removing the first kind must not move the other kind's count anywhere else.
        inventory.applyDifference(-1, a.toStack(120), null);
        assertEquals(0L, vault.countOf(a));
        assertEquals(50L, vault.countOf(b));
        assertEquals(50L, view.count(b));
    }

    @Test
    void keyedNetworkFilterFlowAndPriorityKeepTheirExactBehaviour() {
        VaultTestSupport.FakeWorld world = new VaultTestSupport.FakeWorld();
        TileEntityItemVault preferred = world.putVault(0, 0, 0, VaultKind.ITEM, StorageTier.SINGULARITY);
        TileEntityItemVault second = world.putVault(1, 0, 0, VaultKind.ITEM, StorageTier.SINGULARITY);
        preferred.state()
            .setPriority(10);
        second.state()
            .setFlow(io.github.miguelsilvaporto.sccport.storage.ConnectorState.Flow.IMPORT);
        Item item = VaultTestSupport.item(64);
        Item other = VaultTestSupport.item(64);
        ItemStack stack = VaultTestSupport.stack(item, 32);
        ItemKey key = ItemKey.of(stack);
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        assertNull(view.insert(stack, false));
        assertEquals(32L, preferred.countOf(key));
        assertEquals(0L, second.countOf(key));

        // Hidden kind: filterReads hides it from count/list/extract until it is shown again.
        preferred.state()
            .filter()
            .set(0, "!" + io.github.miguelsilvaporto.sccport.storage.ItemFilter.itemEntry(item));
        preferred.state()
            .setFilterReads(true);
        assertEquals(0L, view.count(key));
        assertTrue(
            view.list()
                .isEmpty());
        assertNull(view.extract(key, 4, false));
        preferred.state()
            .filter()
            .set(0, null);
        assertEquals(32L, view.count(key));

        // Export-only connector accepts writes and hides reads; import-only the other way around.
        preferred.state()
            .setFlow(io.github.miguelsilvaporto.sccport.storage.ConnectorState.Flow.EXPORT);
        NetworkView exportView = NetworkScanner.scan(world, 0, 0, 0);
        assertEquals(0L, exportView.count(key));
        assertNull(exportView.insert(VaultTestSupport.stack(other, 5), false));
        assertEquals(5L, preferred.countOf(ItemKey.of(VaultTestSupport.stack(other, 1))));
        preferred.state()
            .setFlow(io.github.miguelsilvaporto.sccport.storage.ConnectorState.Flow.IMPORT);
        NetworkView importView = NetworkScanner.scan(world, 0, 0, 0);
        assertEquals(5L, importView.count(ItemKey.of(VaultTestSupport.stack(other, 1))));
        ItemStack refused = importView.insert(VaultTestSupport.stack(other, 3), false);
        assertNotNull(refused);
        assertEquals(3, refused.stackSize);
        preferred.state()
            .setFlow(io.github.miguelsilvaporto.sccport.storage.ConnectorState.Flow.BOTH);
    }

}
