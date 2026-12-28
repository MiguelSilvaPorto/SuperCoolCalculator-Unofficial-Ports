package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityChest;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.AutoCompress;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;

/** Reversible 9x/4x auto-compress tables and atomic pack/unpack conservation. */
class AutoCompressTest {

    private static final class Source implements RecipeSource {

        private final Map<ItemKey, List<CraftRecipe>> recipes = new LinkedHashMap<ItemKey, List<CraftRecipe>>();

        Source add(CraftRecipe recipe) {
            ItemKey key = recipe.getOutputKey();
            List<CraftRecipe> list = recipes.get(key);
            if (list == null) {
                list = new ArrayList<CraftRecipe>();
                recipes.put(key, list);
            }
            list.add(recipe);
            return this;
        }

        @Override
        public Set<ItemKey> outputKeys() {
            return recipes.keySet();
        }

        @Override
        public List<CraftRecipe> recipesFor(ItemKey output) {
            List<CraftRecipe> list = recipes.get(output);
            return list == null ? Collections.<CraftRecipe>emptyList() : list;
        }
    }

    private static ItemStack stack(Item item, int count) {
        return TestItems.stack(item, count);
    }

    private static ItemKey key(ItemStack stack) {
        return ItemKey.of(stack);
    }

    private static void addPair(Source source, Item lower, Item upper, int count) {
        List<Ingredient> compress = new ArrayList<Ingredient>();
        for (int i = 0; i < count; i++) {
            compress.add(Ingredient.of(stack(lower, 1)));
        }
        source.add(CraftRecipe.of(stack(upper, 1), compress));
        source.add(CraftRecipe.of(stack(lower, count), Ingredient.of(stack(upper, 1))));
    }

    private static NetworkView viewWith(int[] counts, Item... items) {
        TileEntityChest chest = new TileEntityChest();
        int slot = 0;
        for (int i = 0; i < items.length; i++) {
            int left = counts[i];
            while (left > 0 && slot < 27) {
                int chunk = Math.min(64, left);
                chest.setInventorySlotContents(slot++, stack(items[i], chunk));
                left -= chunk;
            }
        }
        FakeStorageWorld world = new FakeStorageWorld().chest(1, 0, 0, 0, chest);
        return world.connected();
    }

    @Test
    void tableFindsChainsAndBuildsDepthOrderedPairs() {
        Item nugget = TestItems.item(64);
        Item ingot = TestItems.item(64);
        Item block = TestItems.item(64);
        Item gemA = TestItems.item(64);
        Item gemB = TestItems.item(64);
        Source source = new Source();
        addPair(source, nugget, ingot, 9);
        addPair(source, ingot, block, 9);
        addPair(source, gemA, gemB, 4);
        AutoCompress.Table table = AutoCompress.build(source);
        assertNotNull(table);
        assertEquals(3, table.pairs().size());
        AutoCompress.Pair first = table.pairFor(key(stack(nugget, 1)));
        assertNotNull(first);
        assertEquals(9, first.count());
        assertEquals(key(stack(ingot, 1)), first.upper());
        assertEquals(4, table.pairFor(key(stack(gemA, 1))).count());
        assertEquals(key(stack(gemB, 1)), table.pairFor(key(stack(gemA, 1))).upper());
        AutoCompress.Pair blockPair = table.pairProducing(key(stack(block, 1)));
        assertNotNull(blockPair);
        assertEquals(key(stack(ingot, 1)), blockPair.lower());
    }

    @Test
    void packModesKeepRequestedLowerTiersAndConserveValue() {
        Item nugget = TestItems.item(64);
        Item ingot = TestItems.item(64);
        Item block = TestItems.item(64);
        Source source = new Source();
        addPair(source, nugget, ingot, 9);
        addPair(source, ingot, block, 9);
        AutoCompress.Table table = AutoCompress.build(source);
        ItemKey nuggetKey = key(stack(nugget, 1));
        ItemKey ingotKey = key(stack(ingot, 1));
        ItemKey blockKey = key(stack(block, 1));

        // Off does nothing.
        NetworkView off = viewWith(new int[] { 100 }, nugget);
        assertEquals(0, AutoCompress.pack(off, table, 0, 100));
        assertEquals(100L, off.count(nuggetKey));

        // Mode 1 packs everything up to blocks.
        NetworkView max = viewWith(new int[] { 81 }, ingot);
        assertEquals(9, AutoCompress.pack(max, table, AutoCompress.MAX, 100));
        assertEquals(0L, max.count(ingotKey));
        assertEquals(9L, max.count(blockKey));

        // Mode 2 keeps 64 of the lower tier.
        NetworkView keep64 = viewWith(new int[] { 100 }, nugget);
        AutoCompress.pack(keep64, table, AutoCompress.KEEP_64, 100);
        assertEquals(64L, keep64.count(nuggetKey));
        assertEquals(4L, keep64.count(ingotKey));

        // Mode 3 keeps 256: 100 is left alone.
        NetworkView keep256 = viewWith(new int[] { 100 }, nugget);
        assertEquals(0, AutoCompress.pack(keep256, table, AutoCompress.KEEP_256, 100));
        assertEquals(100L, keep256.count(nuggetKey));

        // Unpack is the exact reverse.
        NetworkView unpack = viewWith(new int[] { 0, 2 }, ingot);
        assertEquals(2, AutoCompress.unpack(unpack, table, nuggetKey, 2));
        assertEquals(0L, unpack.count(ingotKey));
        assertEquals(18L, unpack.count(nuggetKey));
    }

    @Test
    void failedInsertRollsBackAndNeverLosesItems() {
        Item nugget = TestItems.item(64);
        Item ingot = TestItems.item(64);
        Source source = new Source();
        addPair(source, nugget, ingot, 9);
        AutoCompress.Table table = AutoCompress.build(source);
        TileEntityChest chest = new TileEntityChest();
        chest.setInventorySlotContents(0, stack(nugget, 9));
        FakeStorageWorld world = new FakeStorageWorld().chest(1, 0, 0, 0, chest);
        NetworkView view = world.connected();
        // Import-only connector: the network can read the chest but never store the result in it.
        view.storages()
            .get(0)
            .state()
            .setFlow(ConnectorState.Flow.IMPORT);
        assertFalse(AutoCompress.pack(view, table, AutoCompress.MAX, 1) > 0);
        assertEquals(9, chest.getStackInSlot(0).stackSize);
        assertEquals(9L, view.count(key(stack(nugget, 1))));
        assertEquals(0L, view.count(key(stack(ingot, 1))));
    }

    @Test
    void randomPackAndUnpackAlwaysConserveWeightedItemValue() {
        Item nugget = TestItems.item(64);
        Item ingot = TestItems.item(64);
        Item block = TestItems.item(64);
        Item gem = TestItems.item(64);
        Item gemBlock = TestItems.item(64);
        Source source = new Source();
        addPair(source, nugget, ingot, 9);
        addPair(source, ingot, block, 9);
        addPair(source, gem, gemBlock, 4);
        AutoCompress.Table table = AutoCompress.build(source);
        ItemKey nuggetKey = key(stack(nugget, 1));
        ItemKey ingotKey = key(stack(ingot, 1));
        ItemKey blockKey = key(stack(block, 1));
        ItemKey gemKey = key(stack(gem, 1));
        ItemKey gemBlockKey = key(stack(gemBlock, 1));
        Random random = new Random(20261227L);
        for (int round = 0; round < 120; round++) {
            int n = random.nextInt(180);
            int i = random.nextInt(20);
            int b = random.nextInt(4);
            int g = random.nextInt(15);
            int gb = random.nextInt(3);
            NetworkView view = viewWith(
                new int[] { n, i, b, g, gb },
                nugget,
                ingot,
                block,
                gem,
                gemBlock);
            long before = weighted(view, nuggetKey, ingotKey, blockKey, gemKey, gemBlockKey);
            for (int step = 0; step < 8; step++) {
                int op = random.nextInt(4);
                if (op == 0) {
                    AutoCompress.pack(view, table, AutoCompress.MAX, 1 + random.nextInt(5));
                } else if (op == 1) {
                    AutoCompress.pack(view, table, AutoCompress.KEEP_64, 1 + random.nextInt(5));
                } else if (op == 2) {
                    AutoCompress.unpack(view, table, random.nextBoolean() ? nuggetKey : ingotKey, 1 + random.nextInt(3));
                } else {
                    AutoCompress.unpack(view, table, gemKey, 1 + random.nextInt(2));
                }
                assertEquals(
                    before,
                    weighted(view, nuggetKey, ingotKey, blockKey, gemKey, gemBlockKey),
                    "value changed at round " + round + " step " + step);
            }
        }
    }

    private static long weighted(NetworkView view, ItemKey nugget, ItemKey ingot, ItemKey block, ItemKey gem,
        ItemKey gemBlock) {
        return view.count(nugget) + view.count(ingot) * 9L + view.count(block) * 81L + view.count(gem)
            + view.count(gemBlock) * 4L;
    }

    @Test
    void noCompressFlagIsFalseForOrdinaryTestItemsOutsideTheGame() {
        Item item = TestItems.item(64);
        assertFalse(AutoCompress.isNoCompress(key(stack(item, 1))));
    }
}
