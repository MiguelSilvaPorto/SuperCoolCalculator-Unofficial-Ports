package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.fluid.NetworkFluids;
import io.github.miguelsilvaporto.sccport.terminal.TerminalDeltaTracker;

/** Measures a network of 300 chests and the work one open terminal repeats per poll. */
class NetworkPerformanceTest {

    @Test
    void terminalPollOnThreeHundredChestsStaysCheap() {
        Item item = TestItems.item(64);
        ItemStack stack = TestItems.stack(item, 10);
        FakeStorageWorld world = new FakeStorageWorld();
        int columns = 20;
        int rows = 15;
        int chestCount = columns * rows;
        for (int x = 0; x < columns; x++) {
            for (int z = 0; z < rows; z++) {
                TileEntityChest chest = new TileEntityChest();
                chest.setInventorySlotContents(0, stack.copy());
                world.cable(x, 0, z);
                world.getCable(x, 0, z)
                    .addPart(ForgeDirection.UP.ordinal(), new ConnectorState());
                world.chest(x, 1, z, (x + z) & 1, chest);
            }
        }

        long scanStart = System.nanoTime();
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        long scanNanos = System.nanoTime() - scanStart;
        assertEquals(chestCount, view.nodeCount());
        assertEquals(
            chestCount,
            view.storages()
                .size());
        assertEquals(chestCount * 27L, view.slotUsage()[1]);
        assertEquals(Long.valueOf(chestCount * 10L), view.count(ItemKey.of(stack)));
        Map<ItemKey, Long> initial = view.list();
        assertEquals(Long.valueOf(chestCount * 10L), initial.get(ItemKey.of(stack)));

        TerminalDeltaTracker tracker = new TerminalDeltaTracker();
        tracker.next(initial, true);
        int polls = 100;
        long pollStart = System.nanoTime();
        for (int i = 0; i < polls; i++) {
            NetworkFluids fluids = new NetworkFluids(view);
            fluids.list();
            Map<ItemKey, Long> current = view.list();
            assertTrue(tracker.matches(current));
        }
        long pollNanos = System.nanoTime() - pollStart;
        double scanMs = scanNanos / 1_000_000.0D;
        double pollMs = pollNanos / 1_000_000.0D / polls;
        double perTickMs = pollMs / 10.0D;
        System.out.println(
            "300 chests (" + (chestCount * 27)
                + " slots): scan="
                + scanMs
                + "ms poll="
                + pollMs
                + "ms perTick(1/10 poll)="
                + perTickMs
                + "ms");
        assertTrue(scanNanos < 5_000_000_000L);
        assertTrue(pollNanos < 5_000_000_000L);
    }

    @Test
    void denseNetworkWithSixConnectorPartsPerCableScansWithoutQuadraticInsertion() {
        FakeStorageWorld world = new FakeStorageWorld();
        int side = 64;
        for (int x = 0; x < side; x++) {
            for (int z = 0; z < side; z++) {
                world.cable(x, 0, z);
                TileEntityCableHolder.addParts(world.getCable(x, 0, z));
            }
        }
        long start = System.nanoTime();
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        long nanos = System.nanoTime() - start;
        assertEquals(side * side, view.nodeCount());
        assertEquals(
            side * side * 6,
            view.storages()
                .size());
        System.out.println("dense 4096 cables x6 parts: scan=" + (nanos / 1_000_000.0D) + "ms");
        assertTrue(nanos < 2_000_000_000L, "dense scan took " + (nanos / 1_000_000.0D) + "ms");
    }

    private static final class TileEntityCableHolder {

        static void addParts(io.github.miguelsilvaporto.sccport.block.TileEntityCable cable) {
            for (int part = 0; part < 6; part++) {
                cable.addPart(part, new ConnectorState());
            }
        }
    }
}
