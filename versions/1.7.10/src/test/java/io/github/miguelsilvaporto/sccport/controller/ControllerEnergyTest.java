package io.github.miguelsilvaporto.sccport.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ControllerEnergyTest {

    private static final class FakeEndpoint implements EnergyEndpoint {

        final String id;
        final Kind kind;
        long stored;
        final long capacity;
        long insertCalls;
        long extractCalls;
        int extractCallsCount;

        FakeEndpoint(String id, Kind kind, long stored, long capacity) {
            this.id = id;
            this.kind = kind;
            this.stored = stored;
            this.capacity = capacity;
        }

        @Override
        public String id() {
            return id;
        }

        @Override
        public Kind kind() {
            return kind;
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
        public long insert(long amount, boolean simulate) {
            insertCalls++;
            long accepted = Math.max(0L, Math.min(amount, capacity - stored));
            if (!simulate) {
                stored += accepted;
            }
            return accepted;
        }

        @Override
        public long extract(long amount, boolean simulate) {
            extractCalls++;
            extractCallsCount++;
            long taken = Math.max(0L, Math.min(amount, stored));
            if (!simulate) {
                stored -= taken;
            }
            return taken;
        }
    }

    private static ControllerConfig smallConfig() {
        ControllerConfig config = new ControllerConfig();
        config.setControllerCapacity(1000);
        config.setControllerTransfer(1000);
        config.setPowerFactor(100);
        return config;
    }

    @Test
    void defaultsMatchTheOriginal() {
        ControllerConfig config = new ControllerConfig();
        assertTrue(config.power());
        assertTrue(config.requireController());
        assertEquals(4000000, config.controllerCapacity());
        assertEquals(100000, config.controllerTransfer());
        assertEquals(100, config.powerFactor());
        assertEquals(0, config.orderTimeout());
        assertEquals(0, config.orderTimeoutMax());

        ControllerEnergy energy = new ControllerEnergy();
        assertTrue(energy.powerEnabled());
        assertTrue(energy.isOnline());
        assertEquals(4000000, energy.capacity());
        assertEquals(100000, energy.transfer());
        assertEquals(0L, energy.stored());
    }

    @Test
    void rfComesInOneToOneClampedByTransferAndRoom() {
        ControllerEnergy energy = new ControllerEnergy(smallConfig());
        ControllerEnergy defaults = new ControllerEnergy();
        assertEquals(100000, defaults.receiveEnergy(150000, true));
        assertEquals(0L, defaults.stored(), "simulate does not change the buffer");

        assertEquals(1000, energy.receiveEnergy(1500, false));
        assertEquals(1000L, energy.stored());
        assertEquals(0, energy.receiveEnergy(500, false), "buffer full");
        assertEquals(0, energy.receiveEnergy(0, false));
        assertEquals(0, energy.extractEnergy(100, false), "buffer never outputs by extraction");
        assertEquals(1000L, energy.stored());
        assertEquals(0, energy.receiveInternal(500, false));
        energy.consume(400);
        assertEquals(600L, energy.stored());
        assertEquals(400, energy.receiveInternal(500, false));
        assertEquals(1000L, energy.stored());

        ControllerConfig config = new ControllerConfig();
        config.setControllerTransfer(100);
        ControllerEnergy limited = new ControllerEnergy(config);
        assertEquals(100, limited.receiveEnergy(1000, false));
        assertEquals(100L, limited.stored());
        assertEquals(500L, limited.refill(500));
        assertEquals(600L, limited.stored());
    }

    @Test
    void costUsesPowerFactor() {
        assertEquals(100L, ControllerEnergy.costOf(100, 100));
        assertEquals(200L, ControllerEnergy.costOf(100, 200));
        assertEquals(50L, ControllerEnergy.costOf(100, 50));
        assertEquals(0L, ControllerEnergy.costOf(100, 0));
        assertEquals(0L, ControllerEnergy.costOf(0, 100));
        assertEquals(0L, ControllerEnergy.costOf(-5, 100));
        assertEquals(15L, ControllerEnergy.costOf(10, 150));
    }

    @Test
    void billDrawsBufferAndThreeMissesTakeTheControllerOffline() {
        ControllerConfig config = smallConfig();
        ControllerEnergy energy = new ControllerEnergy(config);
        energy.setStored(1000);
        // 10 hundredths per tick = 0.10 FE/t -> 2 FE per 20-tick bill.
        ControllerEnergy.BillResult first = energy.bill(10, null, null);
        assertEquals(2L, first.charge());
        assertEquals(2L, first.paid());
        assertTrue(first.online());
        assertEquals(998L, energy.stored());
        assertEquals(0, energy.misses());

        energy.setStored(0);
        // 100 hundredths per tick = 1 FE/t -> 20 FE per bill, nothing to pay it with.
        ControllerEnergy.BillResult miss1 = energy.bill(100, null, null);
        assertEquals(20L, miss1.charge());
        assertEquals(0L, miss1.paid());
        assertEquals(1, miss1.misses());
        assertTrue(miss1.online());
        assertFalse(miss1.offlineNow());

        energy.bill(100, null, null);
        ControllerEnergy.BillResult miss3 = energy.bill(100, null, null);
        assertEquals(3, miss3.misses());
        assertFalse(miss3.online());
        assertTrue(miss3.offlineNow());
        assertFalse(energy.isOnline());
        assertTrue(energy.isPowerOffline());

        ControllerEnergy.BillResult miss4 = energy.bill(100, null, null);
        assertFalse(miss4.online());
        assertEquals(4, miss4.misses());

        // Power returns: the accrued debt (capped at three seconds of draw) is charged too and
        // the next paid bill brings it back online and clears the misses.
        energy.setStored(500);
        ControllerEnergy.BillResult recovered = energy.bill(100, null, null);
        assertEquals(80L, recovered.paid(), "20 new FE plus 3 s debt of 20 FE capped at 3 s = 60 FE");
        assertTrue(recovered.online());
        assertEquals(0, recovered.misses());
        assertTrue(energy.isOnline());
    }

    @Test
    void batteryPoolPowersTheBillAndRefillsTheBuffer() {
        ControllerConfig config = smallConfig();
        ControllerEnergy energy = new ControllerEnergy(config);
        FakeEndpoint battery = new FakeEndpoint("battery", EnergyEndpoint.Kind.BATTERY, 1000000L, 2000000L);
        List<BatteryPool.Entry> entries = new ArrayList<BatteryPool.Entry>();
        entries.add(new BatteryPool.Entry(battery, "b1", "type:battery"));
        BatteryPool pool = new BatteryPool(entries, new EnergyPolicy());

        // 1000 hundredths/tick = 10 FE/t -> 200 FE for the bill.
        ControllerEnergy.BillResult result = energy.bill(1000, pool, null);
        assertEquals(200L, result.charge());
        assertEquals(200L, result.paid());
        assertEquals(200L, result.fromSupply());
        assertEquals(0L, result.fromBuffer());
        // After paying, the controller refills its buffer up to transfer * 20 (room-limited).
        assertEquals(1000L, result.refilled());
        assertEquals(1000000L - 200L - 1000L, battery.stored, "drawn 200 for the bill and 1000 to refill");
        assertEquals(1000L, energy.stored());

        // Next bill is paid from the buffer; only the 200 emptied is refilled from the battery.
        long batteryBefore = battery.stored;
        ControllerEnergy.BillResult second = energy.bill(1000, pool, null);
        assertEquals(200L, second.fromBuffer());
        assertEquals(0L, second.fromSupply());
        assertEquals(200L, second.refilled());
        assertEquals(1000L, energy.stored());
        assertEquals(batteryBefore - 200L, battery.stored);
    }

    @Test
    void otherControllerBufferHelpsTheLeadAndSpareKeepsReserve() {
        ControllerEnergy lead = new ControllerEnergy(smallConfig());
        lead.setStored(0);
        ControllerEnergy rest = new ControllerEnergy(smallConfig());
        rest.setStored(500);
        List<ControllerEnergy> others = new ArrayList<ControllerEnergy>();
        others.add(rest);
        ControllerEnergy.BillResult result = lead.bill(1000, null, others);
        assertEquals(200L, result.charge());
        assertEquals(200L, result.fromControllers());
        assertEquals(300L, rest.stored());
        assertTrue(result.online());

        ControllerEnergy energy = new ControllerEnergy(smallConfig());
        energy.bill(1000, null, null); // records rate: reserve max(100, 200) = 200
        energy.setStored(500);
        assertEquals(300L, energy.spareEnergy(500, true));
        assertEquals(500L, energy.stored(), "simulate keeps the buffer");
        assertEquals(300L, energy.spareEnergy(500, false));
        assertEquals(200L, energy.stored());
        assertEquals(0L, energy.spareEnergy(100, false), "reserve kept");
    }

    @Test
    void powerModeOffIsFreeOnlineAndNeverDrainsBatteries() {
        ControllerEnergy energy = new ControllerEnergy(smallConfig());
        FakeEndpoint battery = new FakeEndpoint("battery", EnergyEndpoint.Kind.BATTERY, 1000L, 2000L);
        List<BatteryPool.Entry> entries = new ArrayList<BatteryPool.Entry>();
        entries.add(new BatteryPool.Entry(battery, "b", "type:b"));
        BatteryPool pool = new BatteryPool(entries, new EnergyPolicy());

        energy.setPowerEnabled(false);
        ControllerEnergy.BillResult result = energy.bill(100000, pool, null);
        assertEquals(0L, result.charge());
        assertEquals(0L, result.paid());
        assertTrue(result.online());
        assertTrue(energy.isOnline());
        assertFalse(result.powerEnabled());
        assertEquals(1000L, battery.stored);
        assertEquals(0, battery.extractCallsCount);

        energy.setPowerEnabled(true);
        assertTrue(energy.powerEnabled());
        assertTrue(energy.isOnline());
    }

    @Test
    void machineWithItsOwnBufferIsNeverTakenForABatteryUnlessThePlayerChooses() {
        ControllerEnergy energy = new ControllerEnergy(smallConfig());
        FakeEndpoint machine = new FakeEndpoint("machine", EnergyEndpoint.Kind.MACHINE, 10000L, 10000L);
        FakeEndpoint battery = new FakeEndpoint("battery", EnergyEndpoint.Kind.BATTERY, 1000L, 5000L);
        EnergyPolicy policy = new EnergyPolicy();
        List<BatteryPool.Entry> entries = new ArrayList<BatteryPool.Entry>();
        entries.add(new BatteryPool.Entry(machine, "block:machine", "type:machine"));
        entries.add(new BatteryPool.Entry(battery, "block:battery", "type:battery"));
        BatteryPool pool = new BatteryPool(entries, policy);

        ControllerEnergy.BillResult result = energy.bill(500, pool, null);
        assertEquals(100L, result.paid());
        assertEquals(100L, result.fromSupply());
        assertEquals(0, machine.extractCallsCount, "machine buffer is never drained by default");
        assertEquals(10000L, machine.stored);
        assertTrue(battery.stored < 1000L, "the real battery pays");
        assertTrue(policy.isBattery(battery, "block:battery", "type:battery"));
        assertFalse(policy.isBattery(machine, "block:machine", "type:machine"));
        assertTrue(
            policy.reasonFor(machine, "block:machine", "type:machine")
                .contains("machine"));

        // The player explicitly says this machine counts as a battery.
        policy.setBatteryForType("type:machine", EnergyPolicy.BatteryChoice.YES);
        assertTrue(policy.isBattery(machine, "block:machine", "type:machine"));
        energy.setStored(0);
        ControllerEnergy.BillResult chosen = energy.bill(500, pool, null);
        assertEquals(100L, chosen.paid());
        assertTrue(machine.extractCallsCount > 0, "player choice lets the machine act as battery");
        assertTrue(machine.stored < 10000L);

        // The player can also keep a real battery out of the loop.
        policy.setBatteryForBlock("block:battery", EnergyPolicy.BatteryChoice.NO);
        assertFalse(policy.isBattery(battery, "block:battery", "type:battery"));
        assertFalse(policy.shouldFeed(battery, "block:battery", "type:battery"));
    }

    @Test
    void feedingAMachineNeedsAnExplicitChoiceOrALink() {
        EnergyPolicy policy = new EnergyPolicy();
        FakeEndpoint machine = new FakeEndpoint("m", EnergyEndpoint.Kind.MACHINE, 0L, 1000L);
        assertFalse(policy.shouldFeed(machine, "block:m", "type:m"), "decide leaves it alone by default");
        policy.setFeedForType("type:m", EnergyPolicy.FeedMode.ALWAYS);
        assertTrue(policy.shouldFeed(machine, "block:m", "type:m"));
        assertTrue(
            policy.reasonFor(machine, "block:m", "type:m")
                .contains("always feed"));
        policy.setFeedForType("type:m", EnergyPolicy.FeedMode.NEVER);
        assertFalse(policy.shouldFeed(machine, "block:m", "type:m"));
        policy.setLinked("block:m", true);
        assertTrue(policy.shouldFeed(machine, "block:m", "type:m"), "a linked block is always fed");
    }

    @Test
    void commandIsOperatorOnlyAndChangesSettings() {
        ControllerConfig config = new ControllerConfig();
        ControllerCommandLogic.Result denied = ControllerCommandLogic
            .handle(config, new String[] { "power", "off" }, false);
        assertTrue(denied.handled());
        assertFalse(denied.ok());
        assertTrue(config.power());

        ControllerCommandLogic.Result off = ControllerCommandLogic
            .handle(config, new String[] { "power", "off" }, true);
        assertTrue(off.ok());
        assertFalse(config.power());
        assertEquals("power = off", off.message());
        assertEquals(
            "power = off",
            ControllerCommandLogic.handle(config, new String[] { "power" }, true)
                .message());

        ControllerCommandLogic.Result factor = ControllerCommandLogic
            .handle(config, new String[] { "powerFactor", "50" }, true);
        assertTrue(factor.ok());
        assertEquals(50, config.powerFactor());

        ControllerCommandLogic.Result badRange = ControllerCommandLogic
            .handle(config, new String[] { "controllerCapacity", "5" }, true);
        assertFalse(badRange.ok());
        assertEquals(4000000, config.controllerCapacity());

        ControllerCommandLogic.Result ignored = ControllerCommandLogic.handle(config, new String[] { "network" }, true);
        assertFalse(ignored.handled(), "other /scc subcommands are left alone");

        ControllerCommandLogic.Result badBool = ControllerCommandLogic
            .handle(config, new String[] { "requireController", "maybe" }, true);
        assertFalse(badBool.ok());
        assertTrue(config.requireController());
    }

    @Test
    void configFileRoundTripAndOldDefaultsMigrate(@TempDir File dir) {
        ControllerConfig config = new ControllerConfig();
        config.setPower(false);
        config.setPowerFactor(250);
        config.setControllerTransfer(12345);
        config.setControllerCapacity(987654);
        File file = new File(dir, "controller.cfg");
        ControllerConfigFile.save(file, config);
        assertTrue(file.isFile());
        ControllerConfig loaded = ControllerConfigFile.load(file);
        assertFalse(loaded.power());
        assertEquals(250, loaded.powerFactor());
        assertEquals(12345, loaded.controllerTransfer());
        assertEquals(987654, loaded.controllerCapacity());

        Properties old = new Properties();
        old.setProperty("controllerCapacity", "200000");
        old.setProperty("controllerTransfer", "5000");
        ControllerConfig migrated = ControllerConfig.load(old);
        assertEquals(4000000, migrated.controllerCapacity());
        assertEquals(100000, migrated.controllerTransfer());
        // The migration also fixes the loaded properties so a save keeps the new values.
        assertEquals("4000000", old.getProperty("controllerCapacity"));

        ControllerConfig missing = ControllerConfigFile.load(new File(dir, "nope.cfg"));
        assertNotNull(missing);
        assertTrue(missing.power());
    }
}
