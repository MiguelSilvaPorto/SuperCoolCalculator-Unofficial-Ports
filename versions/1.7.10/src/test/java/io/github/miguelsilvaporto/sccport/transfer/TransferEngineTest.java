package io.github.miguelsilvaporto.sccport.transfer;

import static io.github.miguelsilvaporto.sccport.transfer.TransferTestSupport.assertStackEquals;
import static io.github.miguelsilvaporto.sccport.transfer.TransferTestSupport.counts;
import static io.github.miguelsilvaporto.sccport.transfer.TransferTestSupport.single;
import static io.github.miguelsilvaporto.sccport.transfer.TransferTestSupport.smallStackable;
import static io.github.miguelsilvaporto.sccport.transfer.TransferTestSupport.stack;
import static io.github.miguelsilvaporto.sccport.transfer.TransferTestSupport.stackable;
import static io.github.miguelsilvaporto.sccport.transfer.TransferTestSupport.tagged;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryLargeChest;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class TransferEngineTest {

    private static List<IInventory> network(IInventory... inventories) {
        return new ArrayList<IInventory>(Arrays.asList(inventories));
    }

    @Test
    void importMovesFromContainerToNetworkAndDefaultsToImport() {
        Item item = stackable();
        TransferTestInventory container = new TransferTestInventory(9);
        TransferTestInventory net = new TransferTestInventory(9);
        container.put(0, stack(item, 10));
        TransferSettings settings = new TransferSettings();
        assertEquals(TransferMode.IMPORT, settings.mode());
        TransferEngine engine = new TransferEngine(settings);

        MoveResult result = engine.work(network(net), container, 0, false);

        assertEquals(10, result.getMoved());
        assertEquals(TransferStatus.WORKING, result.getStatus());
        assertNull(container.snapshot()[0]);
        assertStackEquals(stack(item, 10), net.snapshot()[0]);
        assertEquals(
            0,
            engine.work(network(net), container, 0, false)
                .getMoved());
    }

    @Test
    void exportUsesTheExportListAndEmptyExportListExportsNothing() {
        Item item = stackable();
        TransferTestInventory container = new TransferTestInventory(9);
        TransferTestInventory net = new TransferTestInventory(9);
        net.put(0, stack(item, 12));
        TransferSettings settings = new TransferSettings();
        settings.setMode(TransferMode.EXPORT);
        TransferEngine engine = new TransferEngine(settings);

        MoveResult empty = engine.work(network(net), container, 0, false);
        assertEquals(0, empty.getMoved());
        assertNull(container.snapshot()[0]);
        assertStackEquals(stack(item, 12), net.snapshot()[0]);

        settings.exportList()
            .setFilter(0, stack(item, 1));
        MoveResult moved = engine.work(network(net), container, 0, false);
        assertEquals(12, moved.getMoved());
        assertStackEquals(stack(item, 12), container.snapshot()[0]);
        assertNull(net.snapshot()[0]);
    }

    @Test
    void bothModeNeverCirclesAnItemBetweenContainerAndNetwork() {
        Item exported = stackable();
        Item imported = stackable();
        TransferTestInventory container = new TransferTestInventory(9);
        TransferTestInventory net = new TransferTestInventory(9);
        container.put(0, stack(exported, 10));
        container.put(1, stack(imported, 10));
        net.put(0, stack(exported, 5));
        net.put(1, stack(imported, 5));
        TransferSettings settings = new TransferSettings();
        settings.setMode(TransferMode.BOTH);
        settings.exportList()
            .setFilter(0, stack(exported, 1));
        // The import list is empty on purpose: it accepts everything except what export sends out.
        TransferEngine engine = new TransferEngine(settings);

        for (int i = 0; i < 20; i++) {
            engine.work(network(net), container, 0, false);
        }

        // Export moves the network's exported kind into the container; import skips that kind even
        // though the empty import list would accept it. The other kind goes container -> network.
        assertEquals(Long.valueOf(15L), counts(container).get(ItemKey.of(stack(exported, 1))));
        assertEquals(Long.valueOf(15L), counts(net).get(ItemKey.of(stack(imported, 1))));
        assertNull(container.snapshot()[1]);
        assertNull(counts(net).get(ItemKey.of(stack(exported, 1))));

        // Even an import whitelist that explicitly names the exported item does not pull it back.
        container = new TransferTestInventory(9);
        net = new TransferTestInventory(9);
        container.put(0, stack(exported, 10));
        settings.importList()
            .setFilter(0, stack(exported, 1));
        engine = new TransferEngine(settings);
        for (int i = 0; i < 5; i++) {
            engine.work(network(net), container, 0, false);
        }
        assertEquals(Long.valueOf(10L), counts(container).get(ItemKey.of(stack(exported, 1))));
        assertNull(counts(net).get(ItemKey.of(stack(exported, 1))));
    }

    @Test
    void bothModeExportsMatchingItemsAndImportsOthersInSeparateSteps() {
        Item a = stackable();
        Item b = stackable();
        TransferTestInventory container = new TransferTestInventory(4, 64);
        TransferTestInventory net = new TransferTestInventory(4, 64);
        container.put(0, stack(a, 64));
        container.put(1, stack(b, 64));
        net.put(0, stack(a, 5));
        net.put(1, stack(b, 5));
        TransferSettings settings = new TransferSettings();
        settings.setMode(TransferMode.BOTH);
        settings.exportList()
            .setFilter(0, stack(a, 1));
        TransferEngine engine = new TransferEngine(settings, TransferTier.YELLOW_STAR);

        for (int i = 0; i < 10; i++) {
            engine.work(network(net), container, 0, false);
        }

        Map<ItemKey, Long> containerCounts = counts(container);
        Map<ItemKey, Long> netCounts = counts(net);
        assertEquals(Long.valueOf(69L), containerCounts.get(ItemKey.of(stack(a, 1))));
        assertNull(netCounts.get(ItemKey.of(stack(a, 1))));
        assertNull(containerCounts.get(ItemKey.of(stack(b, 1))));
        assertEquals(Long.valueOf(69L), netCounts.get(ItemKey.of(stack(b, 1))));
    }

    @Test
    void randomStepsConserveItemsInEachMode() {
        for (TransferMode mode : TransferMode.values()) {
            runRandomMode(mode);
        }
    }

    private void runRandomMode(TransferMode mode) {
        Random random = new Random(0x5CC0FFEEL + mode.id() * 7919L);
        Item itemA = stackable();
        Item itemB = stackable();
        Item itemC = smallStackable();
        Item itemSingle = single();
        List<ItemStack> prototypes = new ArrayList<ItemStack>();
        prototypes.add(stack(itemA, 1, 0));
        prototypes.add(stack(itemA, 1, 1));
        prototypes.add(tagged(stack(itemA, 1, 0), "kind", "tagged"));
        prototypes.add(stack(itemB, 1, 0));
        prototypes.add(stack(itemC, 1, 0));
        prototypes.add(stack(itemSingle, 1, 0));

        TransferTestInventory container = new TransferTestInventory(12, 64).refuse(5);
        TransferTestInventory net1 = new TransferTestInventory(8, 64);
        TransferTestInventory net2 = new TransferTestInventory(8, 16).refuse(2);
        TransferTestInventory net3 = new TransferTestInventory(6, 32);
        TransferTestInventory[] all = { container, net1, net2, net3 };
        List<IInventory> netList = network(net1, net2, net3);

        TransferSettings settings = new TransferSettings();
        settings.setMode(mode);
        if (mode.exports()) {
            settings.exportList()
                .setFilter(0, stack(itemA, 1));
            settings.exportList()
                .setFilter(1, stack(itemC, 1));
            settings.exportList()
                .setFilter(2, stack(itemSingle, 1));
        }
        TransferEngine engine = new TransferEngine(settings, TransferTier.BASIC);

        for (int i = 0; i < 8; i++) {
            seedRandom(random, all, prototypes);
        }

        for (int step = 0; step < 1500; step++) {
            if (random.nextInt(5) == 0) {
                seedRandom(random, all, prototypes);
            }
            Map<ItemKey, Long> before = counts(container, net1, net2, net3);
            Map<ItemKey, Long> containerBefore = counts(container);
            Map<ItemKey, Long> netBefore = counts(net1, net2, net3);
            int face = random.nextInt(6);
            boolean powered = random.nextBoolean();

            MoveResult result = engine.work(netList, container, face, powered);

            Map<ItemKey, Long> after = counts(container, net1, net2, net3);
            Map<ItemKey, Long> containerAfter = counts(container);
            Map<ItemKey, Long> netAfter = counts(net1, net2, net3);
            assertEquals(before, after, "items not conserved in mode " + mode + " at step " + step);
            assertTrue(
                result.getMoved() >= 0 && result.getMoved() <= engine.getTier()
                    .itemsPerPass(),
                "moved batch out of range at step " + step);
            if (result.getMoved() > 0) {
                assertEquals(TransferStatus.WORKING, result.getStatus());
            } else {
                assertFalse(result.getStatus() == TransferStatus.ERROR, "unexpected error at step " + step);
            }
            if (mode == TransferMode.IMPORT) {
                assertCountsDoNotIncrease(containerBefore, containerAfter, "container on import step " + step);
                assertCountsDoNotDecrease(netBefore, netAfter, "network on import step " + step);
            } else if (mode == TransferMode.EXPORT) {
                assertCountsDoNotDecrease(containerBefore, containerAfter, "container on export step " + step);
                assertCountsDoNotIncrease(netBefore, netAfter, "network on export step " + step);
            }
            for (TransferTestInventory inventory : all) {
                for (ItemStack stack : inventory.snapshot()) {
                    if (stack == null) {
                        continue;
                    }
                    assertTrue(stack.stackSize > 0, "empty stack stored at step " + step);
                    int limit = Math.min(inventory.stackLimit, stack.getMaxStackSize());
                    assertTrue(stack.stackSize <= limit, "stack over limit at step " + step);
                }
            }
        }
        long total = 0L;
        for (Long value : counts(container, net1, net2, net3).values()) {
            total += value.longValue();
        }
        assertTrue(total > 0L, "random test should have some items left");
    }

    private static void seedRandom(Random random, TransferTestInventory[] inventories, List<ItemStack> prototypes) {
        TransferTestInventory inventory = inventories[random.nextInt(inventories.length)];
        int slot = random.nextInt(inventory.slots.length);
        if (inventory.slots[slot] != null) {
            return;
        }
        ItemStack prototype = prototypes.get(random.nextInt(prototypes.size()));
        int max = Math.min(inventory.stackLimit, prototype.getMaxStackSize());
        if (max <= 0) {
            return;
        }
        ItemStack stack = prototype.copy();
        stack.stackSize = 1 + random.nextInt(Math.min(max, 20));
        inventory.put(slot, stack);
    }

    private static void assertCountsDoNotIncrease(Map<ItemKey, Long> before, Map<ItemKey, Long> after, String message) {
        for (Map.Entry<ItemKey, Long> entry : after.entrySet()) {
            long oldValue = before.containsKey(entry.getKey()) ? before.get(entry.getKey())
                .longValue() : 0L;
            assertTrue(
                entry.getValue()
                    .longValue() <= oldValue,
                message + " key " + entry.getKey());
        }
    }

    private static void assertCountsDoNotDecrease(Map<ItemKey, Long> before, Map<ItemKey, Long> after, String message) {
        for (Map.Entry<ItemKey, Long> entry : before.entrySet()) {
            long newValue = after.containsKey(entry.getKey()) ? after.get(entry.getKey())
                .longValue() : 0L;
            assertTrue(
                newValue >= entry.getValue()
                    .longValue(),
                message + " key " + entry.getKey());
        }
    }

    @Test
    void importWhitelistBlacklistAndDenyRulesMatchTheOriginal() {
        Item a = stackable();
        Item b = stackable();
        TransferSettings settings = new TransferSettings();
        settings.importList()
            .setFilter(0, stack(a, 1));

        TransferTestInventory container = new TransferTestInventory(4);
        TransferTestInventory net = new TransferTestInventory(4);
        container.put(0, stack(a, 5));
        container.put(1, stack(b, 5));
        new TransferEngine(settings).work(network(net), container, 0, false);
        assertEquals(Long.valueOf(5L), counts(net).get(ItemKey.of(stack(a, 1))));
        assertNull(counts(net).get(ItemKey.of(stack(b, 1))));

        settings.setImportBlacklist(true);
        container = new TransferTestInventory(4);
        net = new TransferTestInventory(4);
        container.put(0, stack(a, 5));
        container.put(1, stack(b, 5));
        new TransferEngine(settings).work(network(net), container, 0, false);
        assertEquals(Long.valueOf(5L), counts(net).get(ItemKey.of(stack(b, 1))));
        assertNull(counts(net).get(ItemKey.of(stack(a, 1))));

        // A deny entry is an exception in a blacklist.
        settings.importList()
            .setFilter(1, stack(a, 1, 1));
        settings.importList()
            .setDeny(1, true);
        container = new TransferTestInventory(4);
        net = new TransferTestInventory(4);
        container.put(0, stack(a, 5));
        container.put(1, stack(b, 5));
        new TransferEngine(settings).work(network(net), container, 0, false);
        assertEquals(Long.valueOf(5L), counts(net).get(ItemKey.of(stack(a, 1))));
        assertEquals(Long.valueOf(5L), counts(net).get(ItemKey.of(stack(b, 1))));

        // In a whitelist a deny entry excludes, even if a positive entry also matches.
        settings.setImportBlacklist(false);
        settings.importList()
            .clear();
        settings.importList()
            .setFilter(0, stack(a, 1));
        settings.importList()
            .setFilter(1, stack(b, 1));
        settings.importList()
            .setFilter(2, stack(a, 1, 1));
        settings.importList()
            .setDeny(2, true);
        container = new TransferTestInventory(4);
        net = new TransferTestInventory(4);
        container.put(0, stack(a, 5));
        container.put(1, stack(b, 5));
        new TransferEngine(settings).work(network(net), container, 0, false);
        assertNull(counts(net).get(ItemKey.of(stack(a, 1))));
        assertEquals(Long.valueOf(5L), counts(net).get(ItemKey.of(stack(b, 1))));

        // Only deny entries: everything else is accepted.
        settings.importList()
            .clear();
        settings.importList()
            .setFilter(0, stack(a, 1, 1));
        settings.importList()
            .setDeny(0, true);
        container = new TransferTestInventory(4);
        net = new TransferTestInventory(4);
        container.put(0, stack(a, 5));
        container.put(1, stack(b, 5));
        new TransferEngine(settings).work(network(net), container, 0, false);
        assertNull(counts(net).get(ItemKey.of(stack(a, 1))));
        assertEquals(Long.valueOf(5L), counts(net).get(ItemKey.of(stack(b, 1))));

        // Empty import list accepts everything.
        settings.reset();
        container = new TransferTestInventory(4);
        net = new TransferTestInventory(4);
        container.put(0, stack(a, 5));
        container.put(1, stack(b, 5));
        new TransferEngine(settings).work(network(net), container, 0, false);
        assertEquals(Long.valueOf(5L), counts(net).get(ItemKey.of(stack(a, 1))));
        assertEquals(Long.valueOf(5L), counts(net).get(ItemKey.of(stack(b, 1))));
    }

    @Test
    void nonExactFilterMatchesDamageOnlyForItemsWithSubtypes() {
        Item variant = stackable();
        variant.setHasSubtypes(true);
        Item plain = stackable();
        TransferSettings settings = new TransferSettings();
        settings.setMode(TransferMode.EXPORT);
        settings.exportList()
            .setFilter(0, stack(variant, 1, 2));
        TransferTestInventory container = new TransferTestInventory(6);
        TransferTestInventory net = new TransferTestInventory(6);
        net.put(0, stack(variant, 3, 1));
        net.put(1, stack(variant, 4, 2));
        net.put(2, stack(variant, 5, 3));
        new TransferEngine(settings).work(network(net), container, 0, false);
        assertStackEquals(stack(variant, 4, 2), container.snapshot()[0]);
        assertStackEquals(stack(variant, 3, 1), net.snapshot()[0]);
        assertStackEquals(stack(variant, 5, 3), net.snapshot()[2]);
        assertEquals(4, items(container));

        // Items without sub types keep the loose item match.
        settings.exportList()
            .clear();
        settings.exportList()
            .setFilter(0, stack(plain, 1, 2));
        container = new TransferTestInventory(6);
        net = new TransferTestInventory(6);
        net.put(0, stack(plain, 7, 5));
        new TransferEngine(settings).work(network(net), container, 0, false);
        assertEquals(7, items(container));
    }

    @Test
    void exportDenyExactAndOreDictionaryRules() {
        Item a = stackable();
        Item b = stackable();
        TransferSettings settings = new TransferSettings();
        settings.setMode(TransferMode.EXPORT);

        // Exact matches item, damage and NBT.
        TransferTestInventory container = new TransferTestInventory(6);
        TransferTestInventory net = new TransferTestInventory(6);
        ItemStack exact = tagged(stack(a, 1, 0), "kind", "one");
        net.put(0, exact.copy());
        net.put(1, stack(a, 5, 0));
        net.put(2, stack(a, 7, 1));
        net.put(3, tagged(stack(a, 9, 0), "kind", "two"));
        settings.exportList()
            .setFilter(0, exact);
        settings.exportList()
            .setExact(0, true);
        TransferEngine engine = new TransferEngine(settings);
        engine.work(network(net), container, 0, false);
        assertStackEquals(tagged(stack(a, 1, 0), "kind", "one"), container.snapshot()[0]);
        assertEquals(21, items(net));

        // Non-exact matches the item regardless of damage and NBT.
        settings.exportList()
            .clear();
        settings.exportList()
            .setFilter(0, stack(a, 1, 0));
        container = new TransferTestInventory(6);
        net = new TransferTestInventory(6);
        net.put(0, stack(a, 1, 0));
        net.put(1, stack(a, 5, 3));
        net.put(2, tagged(stack(a, 7, 0), "x", "y"));
        new TransferEngine(settings).work(network(net), container, 0, false);
        assertEquals(13, items(container));
        assertEquals(0, items(net));

        // A deny entry vetoes a positive match.
        settings.exportList()
            .clear();
        settings.exportList()
            .setFilter(0, stack(a, 1));
        settings.exportList()
            .setFilter(1, stack(a, 1, 2));
        settings.exportList()
            .setDeny(1, true);
        container = new TransferTestInventory(6);
        net = new TransferTestInventory(6);
        net.put(0, stack(a, 5));
        net.put(1, stack(b, 5));
        new TransferEngine(settings).work(network(net), container, 0, false);
        assertEquals(0, items(container));
        assertEquals(10, items(net));

        // Ore dictionary name and glob. Forge's OreDictionary static initializer needs the full
        // Minecraft bootstrap (CraftingManager), unavailable under plain JUnit, so the test injects
        // the same names the Ore Dictionary would return; the default lookup calls OreDictionary.
        String oreName = "sccTestTransferIngot";
        String oreSpecial = "sccTestTransferIngotSpecial";
        Item ingot = stackable();
        Item special = stackable();
        settings.exportList()
            .clear();
        settings.exportList()
            .setOreLookup(new FilterList.OreLookup() {

                @Override
                public List<String> namesOf(ItemStack stack) {
                    if (stack.getItem() == ingot) {
                        return Arrays.asList(oreName);
                    }
                    if (stack.getItem() == special) {
                        return Arrays.asList(oreSpecial);
                    }
                    return Arrays.asList();
                }
            });
        settings.exportList()
            .setFilter(0, stack(ingot, 1));
        settings.exportList()
            .setTag(0, oreName);
        container = new TransferTestInventory(6);
        net = new TransferTestInventory(6);
        net.put(0, stack(ingot, 4));
        net.put(1, stack(special, 6));
        new TransferEngine(settings).work(network(net), container, 0, false);
        assertEquals(4, items(container));
        assertEquals(6, items(net));

        settings.exportList()
            .setTag(0, "sccTestTransferIngot*");
        container = new TransferTestInventory(6);
        net = new TransferTestInventory(6);
        net.put(0, stack(ingot, 4));
        net.put(1, stack(special, 6));
        new TransferEngine(settings).work(network(net), container, 0, false);
        assertEquals(10, items(container));
        assertEquals(0, items(net));
    }

    private static int items(TransferTestInventory inventory) {
        int total = 0;
        for (ItemStack stack : inventory.snapshot()) {
            if (stack != null) {
                total += stack.stackSize;
            }
        }
        return total;
    }

    @Test
    void leaveOnImportAndKeepOnExportUseTheConfiguredAmount() {
        Item item = stackable();
        TransferSettings settings = new TransferSettings();
        settings.importList()
            .setFilter(0, stack(item, 1));
        settings.importList()
            .setKeep(0, 4);
        TransferTestInventory container = new TransferTestInventory(4);
        TransferTestInventory net = new TransferTestInventory(4);
        container.put(0, stack(item, 10));
        container.put(2, stack(item, 5));
        TransferEngine engine = new TransferEngine(settings);
        for (int i = 0; i < 5; i++) {
            engine.work(network(net), container, 0, false);
        }
        assertEquals(4, items(container));
        assertEquals(11, items(net));
        assertEquals(
            0,
            engine.work(network(net), container, 0, false)
                .getMoved());

        settings = new TransferSettings();
        settings.setMode(TransferMode.EXPORT);
        settings.exportList()
            .setFilter(0, stack(item, 1));
        settings.exportList()
            .setKeep(0, 8);
        container = new TransferTestInventory(4);
        net = new TransferTestInventory(4);
        container.put(0, stack(item, 2));
        net.put(0, stack(item, 12));
        net.put(1, stack(item, 8));
        engine = new TransferEngine(settings);
        for (int i = 0; i < 5; i++) {
            engine.work(network(net), container, 0, false);
        }
        assertEquals(8, items(container));
        assertEquals(14, items(net));
        assertEquals(
            0,
            engine.work(network(net), container, 0, false)
                .getMoved());

        // Keep 0 means no minimum: the container is filled (up to its space).
        settings.exportList()
            .setKeep(0, 0);
        container = new TransferTestInventory(2);
        net = new TransferTestInventory(2);
        net.put(0, stack(item, 9));
        new TransferEngine(settings).work(network(net), container, 0, false);
        assertEquals(9, items(container));
    }

    @Test
    void sidedInventoryRulesUseTheTouchedSide() {
        Item item = stackable();
        SidedTestInventory container = new SidedTestInventory(4);
        TransferTestInventory net = new TransferTestInventory(4);
        container.put(0, stack(item, 3));
        container.put(1, stack(item, 4));
        container.put(2, stack(item, 5));
        container.put(3, stack(item, 6));
        container.setAccessible(0, 0, 1);
        container.setAccessible(1, 2);
        container.blockExtract(0, 0);
        container.blockExtract(1, 2);

        TransferSettings settings = new TransferSettings();
        TransferEngine engine = new TransferEngine(settings);
        // Side 0 only exposes slots 0 and 1; slot 0 refuses extraction.
        MoveResult first = engine.work(network(net), container, 0, false);
        assertEquals(4, first.getMoved());
        assertStackEquals(stack(item, 3), container.snapshot()[0]);
        assertNull(container.snapshot()[1]);
        // Slot 1 (the other side) is not touched by side 0.
        assertStackEquals(stack(item, 5), container.snapshot()[2]);

        // Side 1 exposes slot 2, which refuses extraction.
        MoveResult second = engine.work(network(net), container, 1, false);
        assertEquals(0, second.getMoved());
        assertStackEquals(stack(item, 5), container.snapshot()[2]);

        // Export respects canInsertItem and isItemValidForSlot.
        settings.setMode(TransferMode.EXPORT);
        settings.exportList()
            .setFilter(0, stack(item, 1));
        SidedTestInventory sidedTarget = new SidedTestInventory(4);
        sidedTarget.setAccessible(0, 0, 1, 2);
        sidedTarget.blockInsert(0, 0);
        sidedTarget.refuse(1);
        TransferTestInventory source = new TransferTestInventory(4);
        source.put(0, stack(item, 9));
        MoveResult exported = new TransferEngine(settings).work(network(source), sidedTarget, 0, false);
        assertEquals(9, exported.getMoved());
        assertNull(sidedTarget.snapshot()[0]);
        assertNull(sidedTarget.snapshot()[1]);
        assertStackEquals(stack(item, 9), sidedTarget.snapshot()[2]);
    }

    @Test
    void exportFallsBackToAnotherFaceOnlyWhenTheTouchedFaceNeverAcceptsTheItem() {
        Item item = stackable();
        TransferSettings settings = new TransferSettings();
        settings.setMode(TransferMode.EXPORT);
        settings.exportList()
            .setFilter(0, stack(item, 1));
        SidedTestInventory target = new SidedTestInventory(3);
        target.setAccessible(0, 0, 1, 2);
        target.blockInsert(0, 0);
        target.blockInsert(0, 1);
        target.blockInsert(0, 2);
        target.blockInsert(1, 0);
        target.blockInsert(1, 1);
        TransferTestInventory source = new TransferTestInventory(3);
        source.put(0, stack(item, 9));
        assertEquals(9, TransferEngine.roomInContainer(target, 0, stack(item, 1), 9));

        MoveResult moved = new TransferEngine(settings).work(network(source), target, 0, false);
        assertEquals(9, moved.getMoved());
        assertEquals(TransferStatus.WORKING, moved.getStatus());
        assertNull(source.snapshot()[0]);
        assertStackEquals(stack(item, 9), target.snapshot()[2]);

        SidedTestInventory closed = new SidedTestInventory(2);
        for (int side = 0; side < 6; side++) {
            closed.setAccessible(side, 0, 1);
            closed.blockInsert(side, 0);
            closed.blockInsert(side, 1);
        }
        TransferTestInventory kept = new TransferTestInventory(2);
        kept.put(0, stack(item, 5));
        MoveResult refused = new TransferEngine(settings).work(network(kept), closed, 0, false);
        assertEquals(0, refused.getMoved());
        assertEquals(TransferStatus.TARGET_FULL, refused.getStatus());
        assertEquals(5, items(kept));
        assertEquals(0, items(closed));
        assertEquals(0, TransferEngine.roomInContainer(closed, 0, stack(item, 1), 64));

        // A touched side that accepts the item but is full does not silently use another face.
        SidedTestInventory fullTouched = new SidedTestInventory(2);
        fullTouched.setAccessible(0, 0);
        fullTouched.put(0, stack(item, 64));
        fullTouched.setAccessible(1, 1);
        assertEquals(0, TransferEngine.roomInContainer(fullTouched, 0, stack(item, 1), 64));
    }

    @Test
    void manualSideModesMapToImportExportAndOverrideTheMainMode() {
        Item item = stackable();
        TransferSettings settings = new TransferSettings();
        settings.setMode(TransferMode.EXPORT);
        settings.exportList()
            .setFilter(0, stack(item, 1));
        settings.sides()
            .set(SideModes.ITEMS, 2, SideModes.OUT);
        assertEquals(
            TransferMode.IMPORT,
            settings.sides()
                .effectiveMode(TransferMode.EXPORT, SideModes.ITEMS, 2));
        assertEquals(
            null,
            settings.sides()
                .effectiveMode(TransferMode.EXPORT, SideModes.ITEMS, 3));

        TransferTestInventory container = new TransferTestInventory(2);
        TransferTestInventory net = new TransferTestInventory(2);
        container.put(0, stack(item, 7));
        TransferEngine engine = new TransferEngine(settings);
        assertEquals(
            0,
            engine.work(network(net), container, 3, false)
                .getMoved());
        assertEquals(
            7,
            engine.work(network(net), container, 2, false)
                .getMoved());
        assertEquals(7, items(net));

        // IN means input to the machine: network fills it using the export list.
        settings.sides()
            .reset(SideModes.ITEMS);
        settings.sides()
            .set(SideModes.ITEMS, 4, SideModes.IN);
        assertEquals(
            TransferMode.EXPORT,
            settings.sides()
                .effectiveMode(TransferMode.IMPORT, SideModes.ITEMS, 4));
        net.put(0, stack(item, 5));
        assertEquals(
            5,
            engine.work(network(net), container, 4, false)
                .getMoved());

        // Normal cycle: OFF -> IN -> OUT -> BOTH -> OFF; right-click is backwards.
        SideModes modes = new SideModes();
        modes.cycle(SideModes.ITEMS, 0, false);
        assertEquals(SideModes.IN, modes.get(SideModes.ITEMS, 0));
        assertEquals(SideModes.OFF, modes.get(SideModes.ITEMS, 1));
        modes.cycle(SideModes.ITEMS, 0, false);
        assertEquals(SideModes.OUT, modes.get(SideModes.ITEMS, 0));
        modes.cycle(SideModes.ITEMS, 0, false);
        assertEquals(SideModes.BOTH, modes.get(SideModes.ITEMS, 0));
        modes.cycle(SideModes.ITEMS, 0, false);
        assertEquals(SideModes.OFF, modes.get(SideModes.ITEMS, 0));
        modes.cycle(SideModes.ITEMS, 0, true);
        assertEquals(SideModes.BOTH, modes.get(SideModes.ITEMS, 0));
    }

    @Test
    void fullTargetsLeaveWhatDoesNotFitInPlace() {
        Item item = stackable();
        TransferSettings settings = new TransferSettings();
        settings.setMode(TransferMode.EXPORT);
        settings.exportList()
            .setFilter(0, stack(item, 1));

        TransferTestInventory container = new TransferTestInventory(1);
        TransferTestInventory net = new TransferTestInventory(2);
        container.put(0, stack(item, 64));
        net.put(0, stack(item, 10));
        TransferEngine engine = new TransferEngine(settings);
        MoveResult full = engine.work(network(net), container, 0, false);
        assertEquals(0, full.getMoved());
        assertEquals(TransferStatus.TARGET_FULL, full.getStatus());
        assertEquals(64, items(container));
        assertEquals(10, items(net));

        container.put(0, stack(item, 60));
        MoveResult partial = engine.work(network(net), container, 0, false);
        assertEquals(4, partial.getMoved());
        assertEquals(TransferStatus.WORKING, partial.getStatus());
        assertEquals(64, items(container));
        assertEquals(6, items(net));
        assertEquals(
            0,
            engine.work(network(net), container, 0, false)
                .getMoved());

        // Import into a full network leaves the container's items where they are.
        TransferSettings importSettings = new TransferSettings();
        TransferTestInventory fullNet = new TransferTestInventory(1);
        fullNet.put(0, stack(item, 64));
        TransferTestInventory source = new TransferTestInventory(1);
        source.put(0, stack(item, 10));
        MoveResult storageFull = new TransferEngine(importSettings).work(network(fullNet), source, 0, false);
        assertEquals(0, storageFull.getMoved());
        assertEquals(TransferStatus.STORAGE_FULL, storageFull.getStatus());
        assertEquals(10, items(source));
        assertEquals(64, items(fullNet));

        fullNet.put(0, stack(item, 60));
        MoveResult importPartial = new TransferEngine(importSettings).work(network(fullNet), source, 0, false);
        assertEquals(4, importPartial.getMoved());
        assertEquals(6, items(source));
        assertEquals(64, items(fullNet));
    }

    @Test
    void targetFillingInTheMiddleKeepsTheRestInTheNetwork() {
        Item item = stackable();
        TransferSettings settings = new TransferSettings();
        settings.setMode(TransferMode.EXPORT);
        settings.exportList()
            .setFilter(0, stack(item, 1));
        TransferTestInventory container = new TransferTestInventory(1);
        container.put(0, stack(item, 62));
        TransferTestInventory net = new TransferTestInventory(2);
        net.put(0, stack(item, 5));
        net.put(1, stack(item, 5));
        MoveResult result = new TransferEngine(settings).work(network(net), container, 0, false);
        assertEquals(2, result.getMoved());
        assertEquals(64, items(container));
        assertEquals(8, items(net));
    }

    @Test
    void throwingInventoriesNeverLoseOrDoubleItems() {
        Item item = stackable();
        TransferSettings export = new TransferSettings();
        export.setMode(TransferMode.EXPORT);
        export.exportList()
            .setFilter(0, stack(item, 1));

        // Container throws on write while export commits into it.
        TransferTestInventory container = new TransferTestInventory(1);
        container.throwWriteAt = 0;
        TransferTestInventory net = new TransferTestInventory(2);
        net.put(0, stack(item, 10));
        MoveResult result = new TransferEngine(export).work(network(net), container, 0, false);
        assertEquals(TransferStatus.ERROR, result.getStatus());
        assertEquals(0, result.getMoved());
        assertEquals(0, items(container));
        assertEquals(10, items(net));

        // Network throws on write while import commits into it.
        TransferSettings imp = new TransferSettings();
        TransferTestInventory source = new TransferTestInventory(1);
        source.put(0, stack(item, 10));
        TransferTestInventory throwingNet = new TransferTestInventory(2);
        throwingNet.throwWriteAt = 0;
        result = new TransferEngine(imp).work(network(throwingNet), source, 0, false);
        assertEquals(TransferStatus.ERROR, result.getStatus());
        assertEquals(10, items(source));
        assertEquals(0, items(throwingNet));

        // Network throws on read while export scans it.
        TransferTestInventory readThrowing = new TransferTestInventory(2);
        readThrowing.put(0, stack(item, 10));
        readThrowing.throwReadAt = 0;
        container = new TransferTestInventory(1);
        result = new TransferEngine(export).work(network(readThrowing), container, 0, false);
        assertEquals(TransferStatus.ERROR, result.getStatus());
        assertEquals(10, items(readThrowing));
        assertEquals(0, items(container));

        // Container throws on read while it is being snapshotted.
        TransferTestInventory containerReadThrow = new TransferTestInventory(1);
        containerReadThrow.put(0, stack(item, 10));
        containerReadThrow.throwReadAt = 0;
        net = new TransferTestInventory(2);
        result = new TransferEngine(imp).work(network(net), containerReadThrow, 0, false);
        assertEquals(TransferStatus.ERROR, result.getStatus());
        assertEquals(10, items(containerReadThrow));
        assertEquals(0, items(net));

        // Container throws while checking slot validity during export planning.
        TransferTestInventory validityThrow = new TransferTestInventory(1);
        validityThrow.throwValidityAt = 0;
        net = new TransferTestInventory(1);
        net.put(0, stack(item, 10));
        result = new TransferEngine(export).work(network(net), validityThrow, 0, false);
        // the block is left out like a full one and logged; what counts is that nothing moved
        assertEquals(TransferStatus.TARGET_FULL, result.getStatus());
        assertEquals(10, items(net));
        assertEquals(0, items(validityThrow));

        // Failure after the first network slot was written rolls back the earlier slot too.
        TransferSettings yellow = new TransferSettings();
        TransferEngine big = new TransferEngine(yellow, TransferTier.YELLOW_STAR);
        TransferTestInventory twoStacks = new TransferTestInventory(2, 64);
        twoStacks.put(0, stack(item, 64));
        twoStacks.put(1, stack(item, 50));
        TransferTestInventory multiWriteNet = new TransferTestInventory(4, 64);
        multiWriteNet.throwWriteAt = 1;
        result = big.work(network(multiWriteNet), twoStacks, 0, false);
        assertEquals(TransferStatus.ERROR, result.getStatus());
        assertEquals(114, items(twoStacks));
        assertEquals(0, items(multiWriteNet));
    }

    @Test
    void sameChestOnBothSidesAndDoubleChestsMoveNothingIntoSelf() {
        Item item = stackable();
        TransferTestInventory chest = new TransferTestInventory(9);
        chest.put(0, stack(item, 10));
        TransferSettings settings = new TransferSettings();
        settings.setMode(TransferMode.BOTH);
        settings.exportList()
            .setFilter(0, stack(item, 1));
        TransferEngine engine = new TransferEngine(settings);

        MoveResult result = engine.work(network(chest), chest, 0, false);
        assertEquals(0, result.getMoved());
        assertEquals(10, items(chest));
        assertEquals(0, chest.writes);

        // Duplicate references in the network list are de-duplicated.
        result = engine.work(network(chest, chest), chest, 0, false);
        assertEquals(0, result.getMoved());
        assertEquals(10, items(chest));

        // The same chest plus another chest: import moves its item to the other chest, not back
        // into itself.
        TransferTestInventory other = new TransferTestInventory(9);
        MoveResult imported = new TransferEngine(new TransferSettings()).work(network(chest, other), chest, 0, false);
        assertEquals(10, imported.getMoved());
        assertEquals(0, items(chest));
        assertEquals(10, items(other));

        // Export from another chest into the container; the container's own item is never imported
        // back into the other chest in Both mode.
        chest = new TransferTestInventory(9);
        other = new TransferTestInventory(9);
        chest.put(0, stack(item, 10));
        other.put(0, stack(item, 5));
        engine = new TransferEngine(settings);
        for (int i = 0; i < 5; i++) {
            engine.work(network(chest, other), chest, 0, false);
        }
        assertEquals(15, items(chest));
        assertEquals(0, items(other));

        // A vanilla double chest that contains the container is also ignored as network storage.
        TransferTestInventory left = new TransferTestInventory(27);
        TransferTestInventory right = new TransferTestInventory(27);
        left.put(0, stack(item, 10));
        InventoryLargeChest wrapper = new InventoryLargeChest("container.chestDouble", left, right);
        TransferSettings importSettings = new TransferSettings();
        MoveResult wrapped = new TransferEngine(importSettings).work(network(wrapper), left, 0, false);
        assertEquals(0, wrapped.getMoved());
        assertEquals(10, items(left));
    }

    @Test
    void workPerCallIsBoundedWithAThousandKindsAndAFullContainer() {
        Item networkItem = stackable();
        Item filler = stackable();
        TransferTestInventory container = new TransferTestInventory(27);
        for (int slot = 0; slot < 27; slot++) {
            container.put(slot, stack(filler, 64));
        }
        TransferTestInventory net = new TransferTestInventory(1000);
        for (int slot = 0; slot < 1000; slot++) {
            net.put(slot, stack(networkItem, 1, slot));
        }
        TransferSettings settings = new TransferSettings();
        settings.setMode(TransferMode.EXPORT);
        settings.exportList()
            .setFilter(0, stack(networkItem, 1));
        TransferEngine engine = new TransferEngine(settings);
        net.resetCounters();
        container.resetCounters();

        MoveResult full = engine.work(network(net), container, 0, false);

        assertEquals(0, full.getMoved());
        assertEquals(TransferStatus.TARGET_FULL, full.getStatus());
        assertEquals(0, net.reads, "a full container must be detected without scanning 1000 kinds");
        assertTrue(container.reads <= 27, "container should be read once");
        assertEquals(1000, items(net));

        // Even when the container has a slot that refuses everything, one call must not scan the
        // entire network and certainly not several times.
        TransferTestInventory refusing = new TransferTestInventory(1).refuse(0);
        engine = new TransferEngine(settings);
        net.resetCounters();
        MoveResult refused = engine.work(network(net), refusing, 0, false);
        assertEquals(0, refused.getMoved());
        assertTrue(net.reads <= engine.getSlotReadBudget(), "network reads per call must be bounded, was " + net.reads);
        assertTrue(net.reads < 1000, "a call must not read all 1000 slots");
        assertEquals(1000, items(net));

        // Import into a full 1000-slot network is also bounded per call.
        TransferTestInventory fullNet = new TransferTestInventory(1000);
        for (int slot = 0; slot < 1000; slot++) {
            fullNet.put(slot, stack(filler, 64));
        }
        TransferTestInventory source = new TransferTestInventory(1);
        source.put(0, stack(networkItem, 10));
        engine = new TransferEngine(new TransferSettings());
        fullNet.resetCounters();
        MoveResult storageFull = engine.work(network(fullNet), source, 0, false);
        assertEquals(0, storageFull.getMoved());
        assertTrue(
            fullNet.reads <= engine.getSlotReadBudget(),
            "import network reads per call must be bounded, was " + fullNet.reads);
        assertTrue(fullNet.reads < 1000, "import must not read all 1000 slots");
        assertEquals(10, items(source));
    }

    @Test
    void batchPerPassFollowsTierAndSingularityWormholeCap() {
        Item item = stackable();
        TransferTestInventory container = new TransferTestInventory(2, 128);
        container.put(0, stack(item, 64));
        container.put(1, stack(item, 36));
        TransferTestInventory net = new TransferTestInventory(4, 128);
        TransferEngine basic = new TransferEngine(new TransferSettings(), TransferTier.BASIC);
        MoveResult result = basic.work(network(net), container, 0, false);
        assertEquals(32, result.getMoved());
        assertEquals(68, items(container));

        container = new TransferTestInventory(2, 128);
        container.put(0, stack(item, 64));
        container.put(1, stack(item, 36));
        net = new TransferTestInventory(4, 128);
        TransferEngine singularity = new TransferEngine(new TransferSettings(), TransferTier.SINGULARITY);
        singularity.setWormholeCap(128);
        result = singularity.work(network(net), container, 0, false);
        assertEquals(100, result.getMoved());
        assertEquals(0, items(container));
    }

    @Test
    void redstoneModesBlockOrAllowWorkBeforeTouchingInventories() {
        Item item = stackable();
        TransferSettings settings = new TransferSettings();
        settings.setRedstone(RedstoneMode.HIGH);
        TransferTestInventory container = new TransferTestInventory(1);
        TransferTestInventory net = new TransferTestInventory(1);
        container.put(0, stack(item, 5));
        TransferEngine engine = new TransferEngine(settings);
        container.resetCounters();
        net.resetCounters();
        MoveResult blocked = engine.work(network(net), container, 0, false);
        assertEquals(TransferStatus.REDSTONE, blocked.getStatus());
        assertEquals(0, blocked.getMoved());
        assertEquals(0, container.reads);
        assertEquals(0, net.reads);
        assertEquals(
            5,
            engine.work(network(net), container, 0, true)
                .getMoved());

        settings.setRedstone(RedstoneMode.LOW);
        container.put(0, stack(item, 5));
        assertEquals(
            5,
            engine.work(network(net), container, 0, false)
                .getMoved());
        assertEquals(
            0,
            engine.work(network(net), container, 0, true)
                .getMoved());

        settings.setRedstone(RedstoneMode.IGNORE);
        container.put(0, stack(item, 5));
        assertEquals(
            5,
            engine.work(network(net), container, 0, false)
                .getMoved());
    }

    @Test
    void settingsModeSwitchCopiesListsLikeTheOriginal() {
        Item item = stackable();
        TransferSettings settings = new TransferSettings();
        settings.importList()
            .setFilter(0, stack(item, 1));
        settings.importList()
            .setKeep(0, 7);
        settings.setMode(TransferMode.EXPORT);
        assertNotNull(
            settings.exportList()
                .getFilter(0));
        assertEquals(
            7,
            settings.exportList()
                .getKeep(0));

        settings = new TransferSettings();
        settings.exportList()
            .setFilter(0, stack(item, 1));
        settings.setMode(TransferMode.EXPORT);
        settings.setMode(TransferMode.IMPORT);
        assertNotNull(
            settings.importList()
                .getFilter(0));

        settings = new TransferSettings();
        settings.importList()
            .setFilter(0, stack(item, 1));
        settings.setImportBlacklist(true);
        settings.setMode(TransferMode.EXPORT);
        assertTrue(
            settings.exportList()
                .isEmpty());

        settings = new TransferSettings();
        assertEquals(TransferMode.EXPORT, settings.cycleMode());
        assertEquals(TransferMode.BOTH, settings.cycleMode());
        assertEquals(TransferMode.IMPORT, settings.cycleMode());
        assertEquals(RedstoneMode.IGNORE, settings.redstone());
        assertTrue(settings.quiet());
    }
}
