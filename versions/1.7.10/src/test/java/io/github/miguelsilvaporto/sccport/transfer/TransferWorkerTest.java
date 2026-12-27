package io.github.miguelsilvaporto.sccport.transfer;

import static io.github.miguelsilvaporto.sccport.transfer.TransferTestSupport.counts;
import static io.github.miguelsilvaporto.sccport.transfer.TransferTestSupport.stack;
import static io.github.miguelsilvaporto.sccport.transfer.TransferTestSupport.stackable;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class TransferWorkerTest {

    private static final class Host implements TransferWorker.Host {

        TransferTestInventory container;
        List<IInventory> network = new ArrayList<IInventory>();
        boolean loaded = true;
        boolean powered;
        int face;
        int containerCalls;
        int networkCalls;
        final List<String> statuses = new ArrayList<String>();
        final List<Boolean> actives = new ArrayList<Boolean>();

        Host(TransferTestInventory container, TransferTestInventory... network) {
            this.container = container;
            this.network = new ArrayList<IInventory>(Arrays.asList(network));
        }

        @Override
        public int touchedFace() {
            return face;
        }

        @Override
        public boolean powered() {
            return powered;
        }

        @Override
        public IInventory containerInFront() {
            containerCalls++;
            return loaded ? container : null;
        }

        @Override
        public List<IInventory> networkInventories() {
            networkCalls++;
            return network;
        }

        @Override
        public void statusChanged(String status) {
            statuses.add(status);
        }

        @Override
        public void activeChanged(boolean active) {
            actives.add(Boolean.valueOf(active));
        }
    }

    private static void advanceToNextPass(TransferWorker worker, Host host) {
        int before = host.containerCalls;
        for (int i = 0; i < 64 && host.containerCalls == before; i++) {
            worker.tick(host);
        }
        assertTrue(host.containerCalls > before, "the worker should have run a pass");
    }

    @Test
    void redstoneRuleRunsBeforeTouchingTheTargetOrTheNetwork() {
        TransferSettings settings = new TransferSettings();
        settings.setRedstone(RedstoneMode.HIGH);
        TransferWorker worker = new TransferWorker(settings, TransferTier.BASIC);
        Host host = new Host(new TransferTestInventory(9), new TransferTestInventory(9));
        host.powered = false;

        worker.tick(host);

        assertEquals("redstone", worker.status());
        assertEquals(0, host.containerCalls);
        assertEquals(0, host.networkCalls);

        host.powered = true;
        assertEquals(40, worker.cooldown());
        assertTrue(worker.idleRuns() > 0);
        worker.wake();
        assertEquals(0, worker.idleRuns());
        assertEquals(0, worker.cooldown());
        worker.clearStatus();
        TransferWorker ready = new TransferWorker(settings, TransferTier.BASIC);
        ready.tick(host);
        assertEquals(1, host.containerCalls);
        assertTrue(host.statuses.contains("notarget") || host.statuses.contains("idle"));
    }

    @Test
    void loadedTargetIsCheckedBeforeTheNetworkAndAMissingTargetDoesNothing() {
        TransferTestInventory container = new TransferTestInventory(9);
        TransferTestInventory net = new TransferTestInventory(9);
        container.put(0, stack(stackable(), 5));
        TransferWorker worker = new TransferWorker(new TransferSettings(), TransferTier.BASIC);
        Host host = new Host(container, net);
        host.loaded = false;

        worker.tick(host);

        assertEquals("notarget", worker.status());
        assertEquals(1, host.containerCalls);
        assertEquals(0, host.networkCalls, "an unloaded/empty target must not even look at the network");
        assertNull(net.snapshot()[0]);
        assertEquals(5, container.snapshot()[0].stackSize);
    }

    @Test
    void importMovesItemsMarksWorkingAndTurnsActiveOffAfterTheGlow() {
        Item item = stackable();
        TransferTestInventory container = new TransferTestInventory(9);
        TransferTestInventory net = new TransferTestInventory(9);
        container.put(0, stack(item, 5));
        TransferSettings settings = new TransferSettings();
        TransferWorker worker = new TransferWorker(settings, TransferTier.BASIC);
        Host host = new Host(container, net);

        worker.tick(host);

        assertEquals("working", worker.status());
        assertEquals(40, worker.cooldown());
        assertEquals(25, worker.glow());
        assertTrue(worker.isActive());
        assertEquals(Boolean.TRUE, host.actives.get(host.actives.size() - 1));
        assertEquals(Long.valueOf(5L), counts(net).get(ItemKey.of(stack(item, 1))));

        // The container is empty now: the next pass is idle and the glow decays by the cooldown.
        int containerCalls = host.containerCalls;
        long ticks = 0L;
        while (host.containerCalls == containerCalls && ticks < 100L) {
            worker.tick(host);
            ticks++;
        }
        assertEquals(41L, ticks, "cooldown-- <= 0 keeps the original one-tick offset");
        assertEquals("idle", worker.status());
        assertEquals(0, worker.glow());
        assertFalse(worker.isActive());
        assertEquals(Boolean.FALSE, host.actives.get(host.actives.size() - 1));
    }

    @Test
    void idleBackoffReachesTwentyTicksAndWakeRunsAtOnce() {
        TransferSettings settings = new TransferSettings();
        TransferWorker worker = new TransferWorker(settings, TransferTier.SINGULARITY);
        Host host = new Host(new TransferTestInventory(9));
        host.loaded = false;

        worker.tick(host);
        assertEquals(1, worker.idleRuns());
        assertEquals(2, worker.cooldown());

        int[] expected = { 4, 8, 16, 20, 20, 20, 20 };
        for (int value : expected) {
            advanceToNextPass(worker, host);
            assertEquals(value, worker.cooldown(), "idleRuns " + worker.idleRuns());
        }
        assertEquals(8, worker.idleRuns());
        assertEquals("notarget", worker.status());

        worker.wake();
        assertEquals(0, worker.idleRuns());
        assertEquals(0, worker.cooldown());
    }

    @Test
    void workingPaceFollowsTheTier() {
        for (TransferTier tier : TransferTier.values()) {
            Item item = stackable();
            TransferTestInventory container = new TransferTestInventory(9);
            TransferTestInventory net = new TransferTestInventory(9);
            container.put(0, stack(item, 1));
            TransferWorker worker = new TransferWorker(new TransferSettings(), tier);
            Host host = new Host(container, net);
            worker.tick(host);
            assertEquals("working", worker.status(), tier.id());
            assertEquals(tier.ticksPerOperation(), worker.cooldown(), tier.id());
            assertEquals(tier.itemsPerPass(), worker.batch(), tier.id());
        }
    }

    @Test
    void twoHundredBlocksSpreadTheirPassesAndStayCheap() {
        Item item = stackable();
        int blocks = 200;
        TransferTestInventory net = new TransferTestInventory(64);
        TransferWorker[] workers = new TransferWorker[blocks];
        Host[] hosts = new Host[blocks];
        TransferTestInventory[] containers = new TransferTestInventory[blocks];
        for (int i = 0; i < blocks; i++) {
            containers[i] = new TransferTestInventory(9);
            containers[i].put(0, stack(item, 1));
            hosts[i] = new Host(containers[i], net);
            workers[i] = new TransferWorker(new TransferSettings(), TransferTier.BASIC);
            workers[i].staggerAt(i, 64, 0);
        }

        for (int i = 0; i < blocks; i++) {
            workers[i].tick(hosts[i]);
        }
        int workedFirstTick = 0;
        for (Host host : hosts) {
            if (host.containerCalls > 0) {
                workedFirstTick++;
            }
        }
        assertTrue(workedFirstTick > 0, "some blocks run on the first tick");
        assertTrue(workedFirstTick < blocks, "not every block scans on the same tick");

        long started = System.nanoTime();
        for (int tick = 0; tick < 55; tick++) {
            for (int i = 0; i < blocks; i++) {
                workers[i].tick(hosts[i]);
            }
        }
        long elapsedMillis = (System.nanoTime() - started) / 1000000L;

        long moved = 0L;
        for (int i = 0; i < blocks; i++) {
            assertNull(containers[i].snapshot()[0], "block " + i + " moved its item");
            assertTrue(workers[i].glow() >= 0 && workers[i].cooldown() >= 0);
        }
        Long netCount = counts(net).get(ItemKey.of(stack(item, 1)));
        moved = netCount == null ? 0L : netCount.longValue();
        assertEquals(200L, moved);

        long containerReads = 0L;
        for (TransferTestInventory container : containers) {
            containerReads += container.reads;
        }
        assertTrue(
            containerReads <= 200L * 4L * 9L,
            "each block reads its container only on its passes: " + containerReads);
        assertTrue(elapsedMillis < 5000L, "200 blocks for 56 ticks took " + elapsedMillis + " ms");
    }

    @Test
    void stateRoundTripsSettingsAndStatusWithoutSavingCooldown() {
        TransferSettings settings = new TransferSettings();
        settings.setMode(TransferMode.EXPORT);
        settings.setRedstone(RedstoneMode.LOW);
        settings.exportList()
            .setFilter(2, stack(stackable(), 1));
        settings.exportList()
            .setKeep(2, 12);
        TransferWorker worker = new TransferWorker(settings, TransferTier.BLUE_GIANT);
        Host host = new Host(new TransferTestInventory(9));
        host.loaded = false;
        worker.tick(host);
        assertEquals("notarget", worker.status());
        NBTTagCompound tag = new NBTTagCompound();
        worker.writeState(tag);

        TransferSettings loadedSettings = new TransferSettings();
        TransferWorker loaded = new TransferWorker(loadedSettings, TransferTier.BLUE_GIANT);
        loaded.readState(tag);
        assertEquals("notarget", loaded.status());
        assertEquals(TransferMode.EXPORT, loadedSettings.mode());
        assertEquals(RedstoneMode.LOW, loadedSettings.redstone());
        assertEquals(
            12,
            loadedSettings.exportList()
                .getKeep(2));
        assertEquals(0, loaded.cooldown());
        assertEquals(0, loaded.idleRuns());
        assertFalse(loaded.isActive());
    }
}
