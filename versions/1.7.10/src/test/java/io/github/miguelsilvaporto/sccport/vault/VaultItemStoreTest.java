package io.github.miguelsilvaporto.sccport.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.BulkStorage;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.StorageLogic;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;

class VaultItemStoreTest {

    @BeforeAll
    static void mappings() {
        VaultTestSupport.ensureTileMappings();
    }

    @Test
    void capacityIsCountedInItemsWithSimulationAndDirtyOnlyOnRealChange() {
        int[] dirty = { 0 };
        VaultItemStore store = new VaultItemStore(StorageTier.BASIC.items(), new Runnable() {

            @Override
            public void run() {
                dirty[0]++;
            }
        });
        Item item = VaultTestSupport.item(64);
        ItemStack stack = VaultTestSupport.stack(item, 1);
        ItemKey key = ItemKey.of(stack);

        assertEquals(4000L, store.insertKey(key, 4500L, true));
        assertEquals(0L, store.stored());
        assertEquals(0, dirty[0]);
        assertEquals(4000L, store.insertKey(key, 4500L, false));
        assertEquals(4000L, store.stored());
        assertEquals(4000L, store.countOf(stack));
        assertEquals(0L, store.room());
        assertEquals(1, dirty[0]);
        assertEquals(0L, store.insertKey(key, 1L, false));
        assertEquals(4000L, store.countOf(key));

        assertEquals(2500L, store.extractKey(key, 2500L, true));
        assertEquals(4000L, store.stored());
        assertEquals(1, dirty[0]);
        assertEquals(2500L, store.extractKey(key, 2500L, false));
        assertEquals(1500L, store.stored());
        assertEquals(2500L, store.room());
        assertEquals(2, dirty[0]);
        assertEquals(2, store.getSlotCount(), "one occupied kind slot plus the virtual overflow slot");
        assertEquals(1500L, store.extractKey(key, 9999L, false));
        assertEquals(0L, store.stored());
        assertEquals(1, store.getSlotCount(), "an empty vault keeps one virtual slot for hoppers");
        assertNull(store.getPrototype(0));
    }

    @Test
    void storageLogicReusesBulkLongCountsAboveIntegerMaxValue() {
        VaultItemStore store = new VaultItemStore(-1L, null);
        Item item = VaultTestSupport.item(64);
        ItemStack prototype = VaultTestSupport.stack(item, 1);
        long huge = 3_000_000_000L;
        assertEquals(huge, StorageLogic.insertBulk(bulk(store), prototype, huge, true));
        assertEquals(0L, store.stored());
        assertEquals(huge, StorageLogic.insertBulk(bulk(store), prototype, huge, false));
        assertEquals(huge, store.stored());
        Map<ItemKey, Long> listed = StorageLogic.list(bulk(store));
        assertEquals(Long.valueOf(huge), listed.get(ItemKey.of(prototype)));
        assertEquals(2_500_000_000L, StorageLogic.extractBulk(bulk(store), prototype, 2_500_000_000L, false));
        assertEquals(500_000_000L, store.stored());
        assertEquals(
            Long.valueOf(500_000_000L),
            StorageLogic.list(bulk(store))
                .get(ItemKey.of(prototype)));

        // Saturating near Long.MAX_VALUE: no negative overflow, only the remaining room is taken.
        long nearlyAll = Long.MAX_VALUE - 10L;
        assertEquals(Long.MAX_VALUE - 500_000_000L, store.insertKey(ItemKey.of(prototype), nearlyAll, false));
        assertEquals(Long.MAX_VALUE, store.stored());
        assertEquals(0L, store.insertKey(ItemKey.of(prototype), 100L, false));
        assertEquals(5L, store.extractKey(ItemKey.of(prototype), 5L, false));
        assertEquals(Long.MAX_VALUE - 5L, store.stored());
        assertEquals(5L, store.insertKey(ItemKey.of(prototype), 100L, false));
        assertEquals(Long.MAX_VALUE, store.stored());
    }

    @Test
    void itemDamageAndNbtAreSeparateKindsAndSurviveSaveLoad() {
        Item item = VaultTestSupport.item(64);
        ItemStack plain = VaultTestSupport.stack(item, 1);
        ItemStack damaged = VaultTestSupport.stack(item, 1, 3, null, 0);
        ItemStack tagged = VaultTestSupport.stack(item, 1, 0, "kind", 7);
        ItemStack taggedOther = VaultTestSupport.stack(item, 1, 0, "kind", 8);
        VaultItemStore store = new VaultItemStore(-1L, null);
        assertEquals(5L, store.insert(0, plain, 5L, false));
        assertEquals(4L, store.insert(0, plain, 4L, false));
        assertEquals(3L, store.insert(1, damaged, 3L, false));
        assertEquals(2L, store.insert(2, tagged, 2L, false));
        assertEquals(1L, store.insert(3, taggedOther, 1L, false));
        // Inserting into an empty overflow slot never duplicates an existing kind.
        assertEquals(0L, store.insert(4, plain, 1L, false));
        taggedOther.getTagCompound()
            .setInteger("kind", 99);
        assertEquals(1L, store.countOf(ItemKey.of(VaultTestSupport.stack(item, 1, 0, "kind", 8))));

        NBTTagCompound saved = new NBTTagCompound();
        store.save(saved);
        VaultItemStore loaded = new VaultItemStore(-1L, null);
        loaded.load(saved);
        assertEquals(store.stored(), loaded.stored());
        assertEquals(4, loaded.types());
        assertEquals(9L, loaded.countOf(ItemKey.of(plain)));
        assertEquals(3L, loaded.countOf(ItemKey.of(damaged)));
        assertEquals(2L, loaded.countOf(ItemKey.of(VaultTestSupport.stack(item, 1, 0, "kind", 7))));
        assertEquals(1L, loaded.countOf(ItemKey.of(VaultTestSupport.stack(item, 1, 0, "kind", 8))));
        NBTTagCompound loadedTag = loaded.getPrototype(2)
            .getTagCompound();
        assertNotNull(loadedTag);
        assertEquals(7, loadedTag.getInteger("kind"));
    }

    @Test
    void unreadableEntriesAreKeptInNbtAndCountAsNotEmpty() {
        Item item = VaultTestSupport.item(64);
        ItemStack stack = VaultTestSupport.stack(item, 1);
        NBTTagCompound storeTag = new NBTTagCompound();
        NBTTagList entries = new NBTTagList();
        NBTTagCompound valid = new NBTTagCompound();
        valid.setLong("n", 5L);
        NBTTagCompound itemTag = new NBTTagCompound();
        stack.writeToNBT(itemTag);
        valid.setTag("it", itemTag);
        entries.appendTag(valid);
        NBTTagCompound unknown = new NBTTagCompound();
        unknown.setLong("n", 7L);
        NBTTagCompound unknownItem = new NBTTagCompound();
        unknownItem.setString("id", "missingmod:lost_item");
        unknownItem.setByte("Count", (byte) 1);
        unknown.setTag("it", unknownItem);
        entries.appendTag(unknown);
        storeTag.setTag("entries", entries);

        VaultItemStore store = new VaultItemStore(-1L, null);
        store.load(storeTag);
        assertEquals(5L, store.stored());
        assertTrue(store.hasUnreadable());
        NBTTagCompound again = new NBTTagCompound();
        store.save(again);
        assertEquals(
            2,
            again.getTagList("entries", 10)
                .tagCount());

        TileEntityItemVault tile = new TileEntityItemVault(StorageTier.BASIC);
        tile.loadStoreFrom(storeTag);
        assertFalse(tile.emptyStore(), "unreadable entries must not be dropped with the item");
    }

    @Test
    void randomOperationsMatchSimpleModelThroughSaveLoad() {
        Item[] items = new Item[6];
        for (int i = 0; i < items.length; i++) {
            items[i] = VaultTestSupport.item(64);
        }
        Random random = new Random(0x5CC0B10CL);
        for (int run = 0; run < 4; run++) {
            long capacity = run == 0 ? 4000L : run == 1 ? 16000L : run == 2 ? -1L : 50L;
            VaultItemStore store = new VaultItemStore(capacity, null);
            Map<ItemKey, Long> model = new LinkedHashMap<ItemKey, Long>();
            long modelStored = 0L;
            for (int step = 0; step < 2500; step++) {
                Item item = items[random.nextInt(items.length)];
                ItemStack prototype = VaultTestSupport
                    .stack(item, 1, random.nextInt(5), random.nextBoolean() ? "kind" : null, random.nextInt(4));
                ItemKey key = ItemKey.of(prototype);
                long amount = 1L + random.nextInt(random.nextInt(10) == 0 ? 5000 : 80);
                boolean insert = random.nextInt(2) == 0;
                boolean simulate = random.nextInt(5) == 0;
                long expected;
                if (insert) {
                    long room = capacity < 0L ? Long.MAX_VALUE - modelStored : Math.max(0L, capacity - modelStored);
                    expected = Math.min(amount, room);
                } else {
                    Long held = model.get(key);
                    expected = held == null ? 0L : Math.min(amount, held.longValue());
                }
                long actual = insert ? store.insertKey(key, amount, simulate) : store.extractKey(key, amount, simulate);
                assertEquals(expected, actual, "accepted at step " + step + " run " + run);
                if (!simulate && actual > 0L) {
                    if (insert) {
                        Long old = model.get(key);
                        model.put(key, Long.valueOf((old == null ? 0L : old.longValue()) + actual));
                        modelStored += actual;
                    } else {
                        long left = model.get(key)
                            .longValue() - actual;
                        if (left <= 0L) {
                            model.remove(key);
                        } else {
                            model.put(key, Long.valueOf(left));
                        }
                        modelStored -= actual;
                    }
                }
                assertEquals(modelStored, store.stored(), "stored at step " + step + " run " + run);
                if (step % 50 == 0) {
                    Map<ItemKey, Long> expectedList = new LinkedHashMap<ItemKey, Long>(model);
                    Map<ItemKey, Long> actualList = StorageLogic.list(bulk(store));
                    assertEquals(expectedList, actualList, "list at step " + step + " run " + run);
                }
                if (step % 400 == 0 && step > 0) {
                    NBTTagCompound saved = new NBTTagCompound();
                    store.save(saved);
                    VaultItemStore loaded = new VaultItemStore(capacity, null);
                    loaded.load(saved);
                    store = loaded;
                    assertEquals(modelStored, store.stored(), "reload at step " + step);
                    assertTrue(
                        model.isEmpty() || !store.entries()
                            .isEmpty());
                }
            }
        }
    }

    @Test
    void manyKindsSaveLoadListAndSplitIntoSafeNbtParts() throws Exception {
        VaultItemStore store = new VaultItemStore(-1L, null);
        List<ItemStack> prototypes = new ArrayList<ItemStack>();
        for (int i = 0; i < 350; i++) {
            Item item = (i % 25 == 0) ? VaultTestSupport.item(16) : VaultTestSupport.item(64);
            ItemStack prototype = VaultTestSupport.stack(item, 1, i % 7, "slot", i);
            prototypes.add(prototype);
            assertEquals(1L + (i % 9), store.insertKey(ItemKey.of(prototype), 1L + (i % 9), false));
        }
        assertEquals(350, store.types());
        Map<ItemKey, Long> listed = StorageLogic.list(bulk(store));
        assertEquals(350, listed.size());

        NBTTagCompound saved = new NBTTagCompound();
        store.save(saved);
        VaultItemStore loaded = new VaultItemStore(-1L, null);
        loaded.load(saved);
        assertEquals(listed, StorageLogic.list(bulk(loaded)));

        List<NBTTagCompound> parts = store.splitStore(1200);
        assertTrue(parts.size() > 1, "splitStore should split many kinds into packet-safe pieces");
        long total = 0L;
        for (NBTTagCompound part : parts) {
            NBTTagCompound wrapper = new NBTTagCompound();
            wrapper.setTag("BlockEntityTag", part);
            byte[] compressed = CompressedStreamTools.compress(wrapper);
            assertTrue(compressed.length <= 1200, "part compressed size " + compressed.length);
            VaultItemStore piece = new VaultItemStore(-1L, null);
            piece.load(part);
            total += piece.stored();
        }
        assertEquals(store.stored(), total);
    }

    private static List<BulkStorage> bulk(VaultItemStore store) {
        return Collections.<BulkStorage>singletonList(store);
    }

    @Test
    void tileSavesStoreInNbtButNeverInDescriptionPacket() {
        VaultTestSupport.ensureTileMappings();
        Item item = VaultTestSupport.item(64);
        ItemStack stack = VaultTestSupport.stack(item, 1, 2, "owner", 42);
        ItemKey key = ItemKey.of(stack);
        TileEntityItemVault tile = new TileEntityItemVault(StorageTier.BASIC);
        tile.xCoord = 3;
        tile.yCoord = 64;
        tile.zCoord = -5;
        assertEquals(1234L, tile.insertKey(key, 1234L, false));
        tile.state()
            .setPriority(7);
        tile.state()
            .filter()
            .set(0, "t:ingot*");
        tile.state()
            .setFlow(io.github.miguelsilvaporto.sccport.storage.ConnectorState.Flow.IMPORT);
        tile.afterStoreLoaded();

        NBTTagCompound tag = new NBTTagCompound();
        tile.writeToNBT(tag);
        assertTrue(tag.hasKey("store"));
        assertTrue(
            tag.getCompoundTag("Connector")
                .hasKey("flow"));
        assertEquals(1234L, tag.getLong("fillUsed"));
        assertEquals(4000L, tag.getLong("fillTotal"));
        assertEquals(
            1234L,
            VaultStorage.storedInItem(
                VaultStorage
                    .withStore(VaultStorage.block(VaultKind.ITEM, StorageTier.BASIC), tag.getCompoundTag("store"))));

        S35PacketUpdateTileEntity packet = (S35PacketUpdateTileEntity) tile.getDescriptionPacket();
        NBTTagCompound sent = packet.func_148857_g();
        assertFalse(sent.hasKey("store"), "store must not travel in the client update packet");
        assertTrue(sent.hasKey("Connector"));
        assertEquals(1234L, sent.getLong("fillUsed"));
        assertEquals(4000L, sent.getLong("fillTotal"));

        TileEntityItemVault loaded = new TileEntityItemVault(StorageTier.RED_DWARF);
        loaded.readFromNBT(tag);
        assertEquals(1234L, loaded.stored());
        assertEquals(1234L, loaded.countOf(key));
        assertEquals(16000L, loaded.fillTotal());
        assertEquals(
            7,
            loaded.state()
                .priority());
        assertEquals(
            "t:ingot*",
            loaded.state()
                .filter()
                .entry(0));
        assertEquals(
            io.github.miguelsilvaporto.sccport.storage.ConnectorState.Flow.IMPORT,
            loaded.state()
                .flow());
        assertFalse(loaded.emptyStore());

        List<ItemStack> drops = VaultStorage
            .dropStacks(VaultStorage.block(VaultKind.ITEM, StorageTier.RED_DWARF), loaded);
        assertEquals(1, drops.size());
        TileEntityItemVault placed = new TileEntityItemVault(StorageTier.RED_DWARF);
        assertTrue(VaultStorage.applyItemStore(drops.get(0), placed));
        assertEquals(1234L, placed.stored());
        assertEquals(
            42,
            placed.itemStore()
                .getPrototype(0)
                .getTagCompound()
                .getInteger("owner"));

        TileEntityItemVault empty = new TileEntityItemVault(StorageTier.BASIC);
        List<ItemStack> plain = VaultStorage.dropStacks(VaultStorage.block(VaultKind.ITEM, StorageTier.BASIC), empty);
        assertEquals(1, plain.size());
        assertNull(plain.get(0).stackTagCompound);
    }
}
