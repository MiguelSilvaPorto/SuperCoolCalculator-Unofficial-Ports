package io.github.miguelsilvaporto.sccport.transfer;

import static io.github.miguelsilvaporto.sccport.transfer.TransferTestSupport.counts;
import static io.github.miguelsilvaporto.sccport.transfer.TransferTestSupport.stack;
import static io.github.miguelsilvaporto.sccport.transfer.TransferTestSupport.stackable;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** The Advanced AE Import/Export Bus rules of Both mode and the stock-up-to-N export limit. */
class TransferEngineBothTest {

    private static List<IInventory> network(IInventory... inventories) {
        return new ArrayList<IInventory>(Arrays.asList(inventories));
    }

    @Test
    void bothModeActsLikeImportExportBusWithStoneFilterAndEmptyImportList() {
        Item stone = stackable();
        Item dirt = stackable();
        Item iron = stackable();
        ItemKey stoneKey = ItemKey.of(stack(stone, 1));
        ItemKey dirtKey = ItemKey.of(stack(dirt, 1));
        ItemKey ironKey = ItemKey.of(stack(iron, 1));
        TransferTestInventory container = new TransferTestInventory(9);
        TransferTestInventory net = new TransferTestInventory(9);
        container.put(0, stack(dirt, 5));
        container.put(1, stack(stone, 3));
        net.put(0, stack(stone, 4));
        net.put(1, stack(iron, 7));
        TransferSettings settings = new TransferSettings();
        settings.setMode(TransferMode.BOTH);
        settings.exportList()
            .setFilter(0, stack(stone, 1));
        // The import filter stays empty on purpose.

        TransferEngine engine = new TransferEngine(settings, TransferTier.BASIC);
        MoveResult result = engine.work(network(net), container, 0, false);

        assertEquals(9, result.getMoved());
        assertEquals(TransferStatus.WORKING, result.getStatus());
        assertEquals(
            Long.valueOf(7L),
            counts(container).get(stoneKey),
            "container keeps its stone, gets the network stone");
        assertNull(counts(container).get(dirtKey), "everything except stone goes into the network");
        assertEquals(Long.valueOf(5L), counts(net).get(dirtKey));
        assertNull(counts(net).get(stoneKey), "stone leaves the network into the container");
        assertEquals(Long.valueOf(7L), counts(net).get(ironKey), "unrelated network stock stays put");

        for (int i = 0; i < 5; i++) {
            engine.work(network(net), container, 0, false);
        }
        assertEquals(Long.valueOf(7L), counts(container).get(stoneKey), "no stone circles back to the network");
        assertEquals(Long.valueOf(5L), counts(net).get(dirtKey));
        assertEquals(Long.valueOf(7L), counts(net).get(ironKey));
    }

    @Test
    void bothModeKeepsPartOfEveryBatchForExportSoARefilledContainerCannotStarveIt() {
        Item stone = stackable();
        Item dirt = stackable();
        ItemKey stoneKey = ItemKey.of(stack(stone, 1));
        ItemKey dirtKey = ItemKey.of(stack(dirt, 1));
        TransferTestInventory container = new TransferTestInventory(9);
        TransferTestInventory net = new TransferTestInventory(9);
        container.put(0, stack(dirt, 64));
        net.put(0, stack(stone, 64));
        TransferSettings settings = new TransferSettings();
        settings.setMode(TransferMode.BOTH);
        settings.exportList()
            .setFilter(0, stack(stone, 1));
        TransferEngine engine = new TransferEngine(settings, TransferTier.BASIC);

        for (int cycle = 1; cycle <= 2; cycle++) {
            long dirtBefore = count(net, dirtKey);
            long stoneBefore = count(net, stoneKey);
            container.put(0, stack(dirt, 64));
            MoveResult result = engine.work(network(net), container, 0, false);
            assertTrue(result.getMoved() > 0);
            long dirtMoved = count(net, dirtKey) - dirtBefore;
            long stoneMoved = stoneBefore - count(net, stoneKey);
            assertTrue(dirtMoved > 0L, "cycle " + cycle + " must still import");
            assertTrue(stoneMoved > 0L, "cycle " + cycle + " must still export");
        }
    }

    private static long count(TransferTestInventory inventory, ItemKey key) {
        Long value = counts(inventory).get(key);
        return value == null ? 0L : value.longValue();
    }

    @Test
    void bothModeSingleDirectionStillUsesTheWholeBatchLikeTheOriginal() {
        Item stone = stackable();
        Item dirt = stackable();
        ItemKey dirtKey = ItemKey.of(stack(dirt, 1));
        ItemKey stoneKey = ItemKey.of(stack(stone, 1));

        TransferSettings settings = new TransferSettings();
        settings.setMode(TransferMode.BOTH);
        settings.exportList()
            .setFilter(0, stack(stone, 1));

        // Only import has work: the whole Basic batch (32) moves in one call.
        TransferTestInventory container = new TransferTestInventory(9);
        TransferTestInventory net = new TransferTestInventory(9);
        container.put(0, stack(dirt, 64));
        MoveResult imported = new TransferEngine(settings, TransferTier.BASIC).work(network(net), container, 0, false);
        assertEquals(32, imported.getMoved());
        assertEquals(Long.valueOf(32L), counts(net).get(dirtKey));

        // Only export has work: the whole Basic batch (32) moves in one call.
        container = new TransferTestInventory(9);
        net = new TransferTestInventory(9);
        net.put(0, stack(stone, 64));
        MoveResult exported = new TransferEngine(settings, TransferTier.BASIC).work(network(net), container, 0, false);
        assertEquals(32, exported.getMoved());
        assertEquals(Long.valueOf(32L), counts(container).get(stoneKey));
    }

    @Test
    void bothModeUnusedExportShareGoesToImport() {
        Item stone = stackable();
        Item dirt = stackable();
        ItemKey stoneKey = ItemKey.of(stack(stone, 1));
        ItemKey dirtKey = ItemKey.of(stack(dirt, 1));
        TransferTestInventory container = new TransferTestInventory(9);
        TransferTestInventory net = new TransferTestInventory(9);
        container.put(0, stack(dirt, 64));
        net.put(0, stack(stone, 5));
        TransferSettings settings = new TransferSettings();
        settings.setMode(TransferMode.BOTH);
        settings.exportList()
            .setFilter(0, stack(stone, 1));

        MoveResult result = new TransferEngine(settings, TransferTier.BASIC).work(network(net), container, 0, false);

        assertEquals(32, result.getMoved(), "the batch is still shared: 27 import + 5 export");
        assertEquals(Long.valueOf(27L), counts(net).get(dirtKey));
        assertEquals(Long.valueOf(5L), counts(container).get(stoneKey));
        assertNull(counts(net).get(stoneKey));
    }

    @Test
    void exportStockUpToNKeepsExactlyNInTheContainer() {
        Item stone = stackable();
        ItemKey stoneKey = ItemKey.of(stack(stone, 1));
        TransferSettings settings = new TransferSettings();
        settings.setMode(TransferMode.EXPORT);
        settings.exportList()
            .setFilter(0, stack(stone, 1));
        settings.exportList()
            .setKeep(0, 10);
        TransferTestInventory container = new TransferTestInventory(9);
        TransferTestInventory net = new TransferTestInventory(9);
        net.put(0, stack(stone, 25));
        TransferEngine engine = new TransferEngine(settings, TransferTier.BASIC);

        MoveResult first = engine.work(network(net), container, 0, false);
        assertEquals(10, first.getMoved());
        assertEquals(Long.valueOf(10L), counts(container).get(stoneKey));
        assertEquals(Long.valueOf(15L), counts(net).get(stoneKey));

        MoveResult full = engine.work(network(net), container, 0, false);
        assertEquals(0, full.getMoved(), "at the target amount nothing more is exported");
        assertEquals(Long.valueOf(10L), counts(container).get(stoneKey));
        assertEquals(Long.valueOf(15L), counts(net).get(stoneKey));

        // Taking some out lets the calculator top the container back up to exactly 10.
        ItemStack[] slots = container.snapshot();
        slots[0].stackSize = 7;
        container.put(0, slots[0]);
        MoveResult refill = engine.work(network(net), container, 0, false);
        assertEquals(3, refill.getMoved());
        assertEquals(Long.valueOf(10L), counts(container).get(stoneKey));
        assertEquals(Long.valueOf(12L), counts(net).get(stoneKey));

        // Less stock than the target: everything available goes in.
        TransferTestInventory smallContainer = new TransferTestInventory(9);
        TransferTestInventory smallNet = new TransferTestInventory(9);
        smallNet.put(0, stack(stone, 4));
        MoveResult all = new TransferEngine(settings, TransferTier.BASIC)
            .work(network(smallNet), smallContainer, 0, false);
        assertEquals(4, all.getMoved());
        assertEquals(Long.valueOf(4L), counts(smallContainer).get(stoneKey));
        assertEquals(0L, smallNet.snapshot()[0] == null ? 0L : smallNet.snapshot()[0].stackSize);
    }

    @Test
    void bothModeStockUpToNStillExportsStoneAndImportsEverythingElse() {
        Item stone = stackable();
        Item dirt = stackable();
        ItemKey stoneKey = ItemKey.of(stack(stone, 1));
        ItemKey dirtKey = ItemKey.of(stack(dirt, 1));
        TransferTestInventory container = new TransferTestInventory(9);
        TransferTestInventory net = new TransferTestInventory(9);
        container.put(0, stack(stone, 4));
        container.put(1, stack(dirt, 12));
        net.put(0, stack(stone, 20));
        TransferSettings settings = new TransferSettings();
        settings.setMode(TransferMode.BOTH);
        settings.exportList()
            .setFilter(0, stack(stone, 1));
        settings.exportList()
            .setKeep(0, 10);
        TransferEngine engine = new TransferEngine(settings, TransferTier.BASIC);

        MoveResult result = engine.work(network(net), container, 0, false);

        assertEquals(18, result.getMoved(), "6 stone exported to reach 10, 12 dirt imported");
        assertEquals(Long.valueOf(10L), counts(container).get(stoneKey));
        assertEquals(Long.valueOf(14L), counts(net).get(stoneKey));
        assertEquals(Long.valueOf(12L), counts(net).get(dirtKey));
        assertNull(counts(container).get(dirtKey));
    }
}
