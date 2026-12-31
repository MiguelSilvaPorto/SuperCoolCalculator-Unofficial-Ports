package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.Collections;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.cradle.CradleNetwork;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;
import io.github.miguelsilvaporto.sccport.vault.TileEntityItemVault;

/**
 * Timing test: eight cradles looking up one item among 5,000 kinds must cost only a small part of a
 * millisecond per server tick. It can fail on a loaded machine; run it alone when the machine is busy.
 */
class NetworkItemLookupPerformanceTest {

    @Test
    void eightCradlesFindingAndCountingAmongFiveThousandKindsStayCheapPerTick() {
        int kinds = 5000;
        TileEntityItemVault vault = new TileEntityItemVault(StorageTier.SINGULARITY);
        for (int i = 0; i < kinds; i++) {
            Item item = new Item().setMaxStackSize(64);
            assertTrue(vault.insertKey(ItemKey.of(new ItemStack(item, 1, 0)), 64L, false) > 0L);
        }
        FakeStorageWorld world = new FakeStorageWorld().tile(0, 0, 0, vault)
            .cable(-1, 0, 0);
        world.getCable(-1, 0, 0)
            .addPart(ForgeDirection.EAST.ordinal(), new ConnectorState());
        NetworkView view = NetworkScanner.scan(world, -1, 0, 0);
        List<NetworkView> views = Collections.singletonList(view);
        Item missing = new Item().setMaxStackSize(64);
        Object owner = new Object();
        for (int i = 0; i < 20; i++) {
            view.advanceRefresh(i);
            CradleNetwork.extractItems(views, missing, 20, owner);
            CradleNetwork.countItems(views, missing, owner);
        }
        assertEquals(
            kinds,
            view.list()
                .size());

        int ticks = 400;
        ThreadMXBean threads = ManagementFactory.getThreadMXBean();
        long start = threads.getCurrentThreadCpuTime();
        for (int tick = 0; tick < ticks; tick++) {
            view.advanceRefresh(100 + tick);
            for (int cradle = 0; cradle < 8; cradle++) {
                CradleNetwork.extractItems(views, missing, 20, owner);
                CradleNetwork.countItems(views, missing, owner);
            }
        }
        long nanos = threads.getCurrentThreadCpuTime() - start;
        double perTickMs = nanos / 1_000_000.0D / ticks;
        System.out.println(kinds + " kinds, 8 cradles extract+count: " + perTickMs + " ms CPU/tick");
        assertTrue(
            perTickMs < 0.25D,
            "8 cradles with " + kinds + " kinds cost " + perTickMs + " ms CPU/tick");
    }
}
