package io.github.miguelsilvaporto.sccport.transfer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.inventory.IInventory;

import org.junit.jupiter.api.Test;

class TransferEnergyTest {

    private static final class FakeNode implements TransferEnergy.Node {

        long stored;
        long capacity;
        boolean extractable = true;
        boolean receivable = true;
        long receiveLimit = Long.MAX_VALUE;
        long actualReceiveCap = Long.MAX_VALUE;
        boolean online = true;

        FakeNode(long stored, long capacity) {
            this.stored = stored;
            this.capacity = capacity;
        }

        @Override
        public boolean canExtract() {
            return extractable;
        }

        @Override
        public boolean canReceive() {
            return receivable;
        }

        @Override
        public long stored() {
            return stored;
        }

        @Override
        public long capacity() {
            return capacity;
        }

        @Override
        public long extract(long amount, boolean simulate) {
            if (!extractable || amount <= 0L || stored <= 0L) {
                return 0L;
            }
            long taken = Math.min(amount, stored);
            if (!simulate) {
                stored -= taken;
            }
            return taken;
        }

        @Override
        public long receive(long amount, boolean simulate) {
            if (!receivable || amount <= 0L) {
                return 0L;
            }
            long space = Math.max(0L, capacity - stored);
            long accepted = Math.min(amount, Math.min(space, receiveLimit));
            if (simulate) {
                return accepted;
            }
            accepted = Math.min(accepted, actualReceiveCap);
            if (accepted > 0L) {
                stored += accepted;
            }
            return accepted;
        }

        @Override
        public boolean isOnline() {
            return online;
        }
    }

    @Test
    void importMovesAtTierRateAndNeedsEnergyMode() {
        TransferSettings settings = new TransferSettings();
        FakeNode target = new FakeNode(5000L, 10000L);
        FakeNode network = new FakeNode(0L, 100000L);
        TransferEnergy off = new TransferEnergy(settings, TransferTier.BASIC);
        TransferEnergy.Result disabled = off.work(target, network, false);
        assertFalse(disabled.worked());
        assertEquals(5000L, target.stored);
        assertEquals(0L, network.stored);

        settings.setEnergyMode(true);
        TransferEnergy.Result basic = new TransferEnergy(settings, TransferTier.BASIC).work(target, network, false);
        assertTrue(basic.worked());
        assertEquals(1000L, basic.moved());
        assertEquals(4000L, target.stored);
        assertEquals(1000L, network.stored);

        FakeNode bigTarget = new FakeNode(100000L, 200000L);
        FakeNode bigNetwork = new FakeNode(0L, 200000L);
        TransferEnergy.Result yellow = new TransferEnergy(settings, TransferTier.YELLOW_STAR)
            .work(bigTarget, bigNetwork, false);
        assertEquals(64000L, yellow.moved());
        assertEquals(64000L, bigNetwork.stored);

        FakeNode single = new FakeNode(10L, 100L);
        FakeNode oneNetwork = new FakeNode(0L, 100L);
        assertEquals(
            10L,
            new TransferEnergy(settings, TransferTier.BASIC).work(single, oneNetwork, false)
                .moved());
    }

    @Test
    void exportMovesFromNetworkAndFedTicksBlockIt() {
        TransferSettings settings = new TransferSettings();
        settings.setEnergyMode(true);
        settings.setMode(TransferMode.EXPORT);
        FakeNode target = new FakeNode(0L, 5000L);
        FakeNode network = new FakeNode(5000L, 10000L);
        TransferEnergy.Result exported = new TransferEnergy(settings, TransferTier.BASIC).work(target, network, false);
        assertTrue(exported.worked());
        assertEquals(1000L, exported.moved());
        assertEquals(1000L, target.stored);
        assertEquals(4000L, network.stored);

        FakeNode blockedTarget = new FakeNode(0L, 5000L);
        FakeNode blockedNetwork = new FakeNode(5000L, 10000L);
        TransferEnergy.Result blocked = new TransferEnergy(settings, TransferTier.BASIC)
            .work(blockedTarget, blockedNetwork, true);
        assertFalse(blocked.worked());
        assertTrue(blocked.moved() == 0L);
        assertEquals(0L, blockedTarget.stored);
        assertEquals(5000L, blockedNetwork.stored);
    }

    @Test
    void refusedFlagsLeadToNoEnergyStatuses() {
        TransferSettings settings = new TransferSettings();
        settings.setEnergyMode(true);
        settings.setMode(TransferMode.IMPORT);
        FakeNode onlyReceives = new FakeNode(0L, 1000L);
        onlyReceives.extractable = false;
        FakeNode network = new FakeNode(0L, 1000L);
        TransferEnergy.Result wantsExport = new TransferEnergy(settings, TransferTier.BASIC)
            .work(onlyReceives, network, false);
        assertFalse(wantsExport.worked());
        assertTrue(wantsExport.refused());
        assertTrue(wantsExport.wantsExport());

        FakeNode neither = new FakeNode(0L, 1000L);
        neither.extractable = false;
        neither.receivable = false;
        TransferEnergy.Result noEnergy = new TransferEnergy(settings, TransferTier.BASIC).work(neither, network, false);
        assertTrue(noEnergy.refused());
        assertFalse(noEnergy.wantsExport());

        settings.setMode(TransferMode.EXPORT);
        FakeNode noReceive = new FakeNode(0L, 1000L);
        noReceive.receivable = false;
        TransferEnergy.Result refusedExport = new TransferEnergy(settings, TransferTier.BASIC)
            .work(noReceive, network, false);
        assertTrue(refusedExport.refused());
        assertFalse(refusedExport.wantsExport());

        settings.setMode(TransferMode.BOTH);
        FakeNode both = new FakeNode(100L, 1000L);
        both.receivable = false;
        FakeNode bothNetwork = new FakeNode(0L, 1000L);
        TransferEnergy.Result bothResult = new TransferEnergy(settings, TransferTier.BASIC)
            .work(both, bothNetwork, false);
        assertTrue(bothResult.worked());
        assertFalse(bothResult.refused(), "one direction succeeded in Both mode");
    }

    @Test
    void shortfallsAreReturnedToTheSideTheyCameFrom() {
        TransferSettings settings = new TransferSettings();
        settings.setEnergyMode(true);
        FakeNode target = new FakeNode(1000L, 5000L);
        FakeNode network = new FakeNode(0L, 1000L);
        network.actualReceiveCap = 300L;
        TransferEnergy.Result imported = new TransferEnergy(settings, TransferTier.BASIC).work(target, network, false);
        assertEquals(300L, imported.moved(), "simulation accepted 1000, network actually took 300");
        assertEquals(300L, network.stored);
        assertEquals(700L, target.stored, "the 700 not accepted by the network went back");

        settings.setMode(TransferMode.EXPORT);
        FakeNode outTarget = new FakeNode(0L, 5000L);
        outTarget.actualReceiveCap = 300L;
        FakeNode outNetwork = new FakeNode(1000L, 1000L);
        TransferEnergy.Result exported = new TransferEnergy(settings, TransferTier.BASIC)
            .work(outTarget, outNetwork, false);
        assertEquals(300L, exported.moved());
        assertEquals(300L, outTarget.stored);
        assertEquals(700L, outNetwork.stored, "the 700 not accepted by the target went back");
    }

    @Test
    void inletBudgetResetsEachTickAndFedTicksLastForty() {
        TransferSettings settings = new TransferSettings();
        TransferEnergyInlet inlet = new TransferEnergyInlet(settings, TransferTier.BASIC);
        FakeNode network = new FakeNode(0L, 1000000L);
        inlet.beginTick();
        assertEquals(0, inlet.receive(network, 1000, false), "energy mode is off");
        settings.setEnergyMode(true);
        inlet.beginTick();
        assertEquals(1000, inlet.receive(network, 1500, true), "simulation is capped by the tier budget");
        assertEquals(0L, network.stored);
        assertEquals(0, inlet.fedTicks(), "simulation still does not feed");
        assertEquals(1000, inlet.receive(network, 1500, false));
        assertEquals(1000L, network.stored);
        assertEquals(40, inlet.fedTicks());
        assertEquals(0, inlet.receive(network, 500, false), "the tick budget is spent");
        assertTrue(inlet.fedRecently());
        for (int i = 0; i < 39; i++) {
            inlet.beginTick();
        }
        assertEquals(1, inlet.fedTicks());
        assertTrue(inlet.fedRecently());
        inlet.beginTick();
        assertEquals(0, inlet.fedTicks());
        assertFalse(inlet.fedRecently());
        assertEquals(500, inlet.receive(network, 500, false), "a new tick has a fresh budget");
        assertEquals(500L, inlet.budget());
        inlet.setTier(TransferTier.RED_DWARF);
        inlet.beginTick();
        assertEquals(8000, inlet.receive(network, 9000, false));
    }

    @Test
    void workerReportsWorkingNoEnergyNoEnergyInAndOffline() {
        TransferSettings settings = new TransferSettings();
        settings.setEnergyMode(true);
        settings.setMode(TransferMode.IMPORT);
        final FakeNode target = new FakeNode(500L, 1000L);
        final FakeNode network = new FakeNode(0L, 10000L);
        final List<String> statuses = new ArrayList<String>();
        final int[] energyTargetCalls = { 0 };
        TransferWorker.Host host = new TransferWorker.Host() {

            @Override
            public int touchedFace() {
                return 2;
            }

            @Override
            public boolean powered() {
                return true;
            }

            @Override
            public IInventory containerInFront() {
                return null;
            }

            @Override
            public List<IInventory> networkInventories() {
                return new ArrayList<IInventory>();
            }

            @Override
            public boolean hasNetworkSystem() {
                return true;
            }

            @Override
            public TransferEnergy.Node energyTarget() {
                energyTargetCalls[0]++;
                return target;
            }

            @Override
            public TransferEnergy.Node networkEnergy() {
                return network;
            }

            @Override
            public void statusChanged(String status) {
                statuses.add(status);
            }

            @Override
            public void activeChanged(boolean active) {}
        };

        TransferWorker worker = new TransferWorker(settings, TransferTier.BASIC);
        worker.tick(host);
        assertEquals("working", worker.status());
        assertEquals(500L, network.stored);
        assertEquals(0L, target.stored);

        // Only-receives target in Import mode reports noenergyin.
        target.stored = 0L;
        target.extractable = false;
        target.receivable = true;
        TransferWorker noEnergyInWorker = new TransferWorker(settings, TransferTier.BASIC);
        noEnergyInWorker.tick(host);
        assertEquals("noenergyin", noEnergyInWorker.status());

        // Neither direction: noenergy.
        target.receivable = false;
        TransferWorker noEnergyWorker = new TransferWorker(settings, TransferTier.BASIC);
        noEnergyWorker.tick(host);
        assertEquals("noenergy", noEnergyWorker.status());

        // Offline controller state wins when nothing could move.
        target.receivable = true;
        network.online = false;
        TransferWorker offlineWorker = new TransferWorker(settings, TransferTier.BASIC);
        offlineWorker.tick(host);
        assertEquals("offline", offlineWorker.status());

        // Energy mode off never asks for an energy target.
        settings.setEnergyMode(false);
        int callsBefore = energyTargetCalls[0];
        TransferWorker disabledWorker = new TransferWorker(settings, TransferTier.BASIC);
        disabledWorker.tick(host);
        assertEquals("notarget", disabledWorker.status());
        assertEquals(callsBefore, energyTargetCalls[0]);
    }
}
