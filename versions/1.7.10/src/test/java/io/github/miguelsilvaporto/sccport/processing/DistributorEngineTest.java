package io.github.miguelsilvaporto.sccport.processing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.EnergyEndpoint;
import io.github.miguelsilvaporto.sccport.controller.EnergyPolicy;

/** User report #193, Stellar Distributor rules 8-12. */
class DistributorEngineTest {

    private static final class FakeEndpoint implements EnergyEndpoint {

        final String id;
        final Kind kind;
        long stored;
        long capacity;
        boolean allowInsert = true;
        boolean allowExtract = true;
        long maxInsertPerCall = Long.MAX_VALUE;
        long maxExtractPerCall = Long.MAX_VALUE;
        int insertCalls;
        int extractCalls;
        int extractActualCalls;
        int readCalls;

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
            readCalls++;
            return stored;
        }

        @Override
        public long capacity() {
            readCalls++;
            return capacity;
        }

        @Override
        public long insert(long amount, boolean simulate) {
            insertCalls++;
            if (!allowInsert || amount <= 0L) {
                return 0L;
            }
            long accepted = Math.min(Math.min(amount, maxInsertPerCall), Math.max(0L, capacity - stored));
            if (!simulate) {
                stored += accepted;
            }
            return accepted;
        }

        @Override
        public long extract(long amount, boolean simulate) {
            extractCalls++;
            if (!allowExtract || amount <= 0L) {
                return 0L;
            }
            long taken = Math.min(Math.min(amount, maxExtractPerCall), stored);
            if (!simulate) {
                stored -= taken;
                extractActualCalls++;
            }
            return taken;
        }
    }

    private static DistributorEndpoint endpoint(String blockKey, String typeKey, FakeEndpoint ep, EnergyInfo info,
        boolean linked) {
        return new DistributorEndpoint(blockKey, typeKey, ep, info, linked);
    }

    private static EnergyInfo machineInfo(String blockId, String typeId, String className, boolean items) {
        return EnergyInfo.builder(blockId, typeId, className)
            .receive(true)
            .extract(false)
            .sameSidesBothWays(false)
            .hasItemsOrFluids(items)
            .build();
    }

    private static EnergyInfo storageInfo(String blockId, String typeId, String className) {
        return EnergyInfo.builder(blockId, typeId, className)
            .receive(true)
            .extract(true)
            .sameSidesBothWays(false)
            .build();
    }

    // Rule 8: a machine with its own buffer is a consumer, never a battery, and is fed.
    @Test
    void machineWithItsOwnBufferIsNeverBatteryAndNeverLeftWithoutPower() {
        FakeEndpoint battery = new FakeEndpoint("cell", EnergyEndpoint.Kind.BATTERY, 100000L, 200000L);
        EnergyInfo batteryInfo = storageInfo("thermal:energy_cell", "thermal:energy_cell", "cofh.EnergyCell");
        FakeEndpoint machine = new FakeEndpoint("machine", EnergyEndpoint.Kind.MACHINE, 0L, 10000L);
        machine.allowExtract = true;
        EnergyInfo machineInfo = EnergyInfo.builder("industrialforegoing:machine", "industrial:machine", "TileMachine")
            .receive(true)
            .extract(true)
            .sameSidesBothWays(true)
            .hasItemsOrFluids(true)
            .build();
        List<DistributorEndpoint> list = Arrays.asList(
            endpoint("block:battery", "type:battery", battery, batteryInfo, false),
            endpoint("block:machine", "type:machine", machine, machineInfo, false));
        DistributorEngine engine = new DistributorEngine(new EnergyPolicy());

        long delivered = engine.tick(list, 500L);
        assertEquals(500L, delivered);
        assertEquals(
            500L,
            machine.stored,
            "the machine with its own buffer is fed, not treated as a battery/trash can");
        assertEquals(99500L, battery.stored, "the real battery pays");
        assertEquals(0, machine.extractActualCalls, "the machine buffer is never drained");

        DistributorEngine.View batteryView = engine.views()
            .get(0);
        DistributorEngine.View machineView = engine.views()
            .get(1);
        assertEquals(DistributorClassifier.Kind.BATTERY, batteryView.kind());
        assertTrue(batteryView.source());
        assertFalse(batteryView.feed());
        assertTrue(
            batteryView.reason()
                .contains("kept out of the loop"));
        assertEquals(DistributorClassifier.Kind.MACHINE, machineView.kind());
        assertFalse(machineView.source());
        assertTrue(machineView.feed());
        assertTrue(
            machineView.reason()
                .contains("not a battery"),
            machineView.reason());
        assertEquals(500L, machineView.delivered());
    }

    @Test
    void smallBufferBothWaysOnSameSidesIsAMachineAndItemsDoNotMakeABattery() {
        FakeEndpoint small = new FakeEndpoint("small", EnergyEndpoint.Kind.MACHINE, 0L, 25000L);
        EnergyInfo smallInfo = EnergyInfo.builder("unknown:buffer", "unknown:buffer", "unknown.Buffer")
            .receive(true)
            .extract(true)
            .sameSidesBothWays(true)
            .build();
        FakeEndpoint large = new FakeEndpoint("large", EnergyEndpoint.Kind.MACHINE, 0L, 25001L);
        EnergyInfo largeInfo = EnergyInfo.builder("unknown:large", "unknown:large", "unknown.Large")
            .receive(true)
            .extract(true)
            .sameSidesBothWays(true)
            .build();
        EnergyPolicy policy = new EnergyPolicy();
        DistributorEndpoint smallEp = endpoint("block:small", "type:small", small, smallInfo, false);
        DistributorEndpoint largeEp = endpoint("block:large", "type:large", large, largeInfo, false);
        assertEquals(DistributorClassifier.Kind.MACHINE, DistributorClassifier.classify(smallEp, policy));
        assertTrue(
            DistributorClassifier.reason(smallEp, policy, false, true)
                .contains("small buffer"));
        assertEquals(DistributorClassifier.Kind.MACHINE, DistributorClassifier.classify(largeEp, policy));

        FakeEndpoint machineWithItems = new FakeEndpoint("items", EnergyEndpoint.Kind.MACHINE, 0L, 100000L);
        EnergyInfo itemInfo = EnergyInfo.builder("unknown:machine", "unknown:machine", "unknown.Machine")
            .receive(true)
            .extract(true)
            .sameSidesBothWays(true)
            .hasItemsOrFluids(true)
            .build();
        DistributorEndpoint itemEp = endpoint("block:items", "type:items", machineWithItems, itemInfo, false);
        assertEquals(DistributorClassifier.Kind.MACHINE, DistributorClassifier.classify(itemEp, policy));
    }

    @Test
    void industrialForegoingGardenClocheAndMachineStorageClassesAreMachines() {
        EnergyPolicy policy = new EnergyPolicy();
        String[] classNames = { "com.hrznstudio.titanium.component.energy.EnergyStorageComponent",
            "com.direwolf20.justdirethings.common.capabilities.MachineEnergyStorage",
            "dev.ftb.mods.ftbstuffnthings.capabilities.EmittingEnergy",
            "com.example.industrialforegoing.TileMachineEnergyStorage", "agricraft.GardenClocheTile" };
        for (String className : classNames) {
            FakeEndpoint ep = new FakeEndpoint("m", EnergyEndpoint.Kind.MACHINE, 0L, 500000L);
            EnergyInfo info = EnergyInfo.builder("mod:energy_storage", "mod:machine", className)
                .receive(true)
                .extract(true)
                .sameSidesBothWays(true)
                .build();
            DistributorEndpoint entry = endpoint("block:mod:machine", "type:mod:machine", ep, info, false);
            assertEquals(DistributorClassifier.Kind.MACHINE, DistributorClassifier.classify(entry, policy), className);
            assertTrue(
                DistributorClassifier.reason(entry, policy, false, true)
                    .contains("machine with its own buffer"),
                className);
        }
    }

    // Rule 9: per-block and per-type choices with reasons.
    @Test
    void playerChoicesPerBlockAndTypeWinWithReasons() {
        EnergyPolicy policy = new EnergyPolicy();
        FakeEndpoint source = new FakeEndpoint("battery", EnergyEndpoint.Kind.BATTERY, 100000L, 200000L);
        EnergyInfo sourceInfo = storageInfo("thermal:energy_cell", "thermal:energy_cell", "ThermalCell");
        FakeEndpoint m1 = new FakeEndpoint("m1", EnergyEndpoint.Kind.MACHINE, 0L, 1000L);
        FakeEndpoint m2 = new FakeEndpoint("m2", EnergyEndpoint.Kind.MACHINE, 0L, 1000L);
        EnergyInfo minfo = machineInfo("mod:machine", "type:press", "mod.Machine", true);
        List<DistributorEndpoint> list = Arrays.asList(
            endpoint("block:battery", "type:battery", source, sourceInfo, false),
            endpoint("block:m1", "type:press", m1, minfo, false),
            endpoint("block:m2", "type:press", m2, minfo, false));
        DistributorEngine engine = new DistributorEngine(policy);

        policy.setFeedForType("type:press", EnergyPolicy.FeedMode.NEVER);
        engine.tick(list, 1000L);
        assertEquals(0L, m1.stored);
        assertEquals(0L, m2.stored);
        assertTrue(
            engine.views()
                .get(1)
                .reason()
                .contains("player chose never feed"));

        policy.setFeedForBlock("block:m1", EnergyPolicy.FeedMode.ALWAYS);
        engine.tick(list, 1000L);
        assertEquals(1000L, m1.stored, "per-block ALWAYS wins over per-type NEVER");
        assertEquals(0L, m2.stored);
        assertTrue(
            engine.views()
                .get(1)
                .reason()
                .contains("player chose always feed"));
        assertTrue(
            engine.views()
                .get(2)
                .reason()
                .contains("player chose never feed"));

        policy.setFeedForType("type:press", EnergyPolicy.FeedMode.DECIDE);
        policy.setFeedForBlock("block:m1", EnergyPolicy.FeedMode.NEVER);
        m1.stored = 0;
        m2.stored = 0;
        engine.tick(list, 1000L);
        assertEquals(0L, m1.stored);
        assertEquals(1000L, m2.stored);
        assertTrue(
            engine.views()
                .get(1)
                .reason()
                .contains("player chose never feed"));
        assertTrue(
            engine.views()
                .get(2)
                .reason()
                .contains("not a battery"));

        // A player can override the battery classification of a machine that can extract.
        FakeEndpoint machineBattery = new FakeEndpoint("mb", EnergyEndpoint.Kind.MACHINE, 5000L, 5000L);
        EnergyInfo mbInfo = EnergyInfo.builder("mod:machine", "type:press", "mod.Machine")
            .receive(true)
            .extract(true)
            .sameSidesBothWays(true)
            .hasItemsOrFluids(true)
            .build();
        FakeEndpoint consumer = new FakeEndpoint("consumer", EnergyEndpoint.Kind.MACHINE, 0L, 1000L);
        policy.setBatteryForBlock("block:mb", EnergyPolicy.BatteryChoice.YES);
        List<DistributorEndpoint> override = Arrays.asList(
            endpoint("block:mb", "type:press", machineBattery, mbInfo, false),
            endpoint("block:consumer", "type:consumer", consumer, minfo, false));
        DistributorEngine overrideEngine = new DistributorEngine(policy);
        overrideEngine.tick(override, 400L);
        assertEquals(4600L, machineBattery.stored, "player chose this machine as a battery source");
        assertEquals(400L, consumer.stored);
        assertTrue(
            overrideEngine.views()
                .get(0)
                .reason()
                .contains("player chose battery"));

        // A player can keep a real battery out of the battery role; it is then treated as a machine.
        policy = new EnergyPolicy();
        policy.setBatteryForBlock("block:battery2", EnergyPolicy.BatteryChoice.NO);
        FakeEndpoint realBattery = new FakeEndpoint("battery2", EnergyEndpoint.Kind.BATTERY, 0L, 1000L);
        List<DistributorEndpoint> keepOut = Collections.singletonList(
            endpoint(
                "block:battery2",
                "type:battery2",
                realBattery,
                storageInfo("thermal:energy_cell", "cell", "Cell"),
                false));
        DistributorEngine outEngine = new DistributorEngine(policy);
        outEngine.tick(keepOut, 100L);
        assertFalse(
            outEngine.views()
                .get(0)
                .source());
        assertTrue(
            outEngine.views()
                .get(0)
                .reason()
                .contains("player chose not battery"));
    }

    // Rule 10 + 11: linked blocks are always fed steadily; batteries feeding network stay out.
    @Test
    void linkedBlockIsFedSteadilyEvenWhenAlmostFullAndWhateverWeThinkItIs() {
        EnergyPolicy policy = new EnergyPolicy();
        FakeEndpoint source = new FakeEndpoint("source", EnergyEndpoint.Kind.BATTERY, 1000L, 1000L);
        EnergyInfo sourceInfo = storageInfo("thermal:energy_cell", "thermal:energy_cell", "Cell");
        FakeEndpoint linked = new FakeEndpoint("linked", EnergyEndpoint.Kind.MACHINE, 90L, 100L);
        EnergyInfo info = machineInfo("mod:machine", "mod:machine", "mod.Machine", true);
        List<DistributorEndpoint> list = Arrays.asList(
            endpoint("block:source", "type:source", source, sourceInfo, false),
            endpoint("block:linked", "mod:machine", linked, info, true));
        DistributorEngine engine = new DistributorEngine(policy);

        assertEquals(10L, engine.tick(list, 100L), "only the 10 free room is topped up while 90% full");
        assertEquals(100L, linked.stored);
        assertEquals(990L, source.stored);
        assertEquals(0L, engine.tick(list, 100L), "already full");
        linked.stored = 50L;
        assertEquals(40L, engine.tick(list, 40L), "limited budget fills part of the room");
        assertEquals(90L, linked.stored);
        assertEquals(10L, engine.tick(list, 40L), "next tick continues until full");
        assertEquals(100L, linked.stored);
        assertEquals(940L, source.stored);
        assertTrue(
            engine.views()
                .get(1)
                .reason()
                .contains("linked - always fed"));

        // A linked battery buffer is fed (rule 10), not drained, and is therefore not in the loop.
        FakeEndpoint linkedBattery = new FakeEndpoint("lb", EnergyEndpoint.Kind.BATTERY, 0L, 100L);
        linkedBattery.allowExtract = true;
        EnergyInfo batteryInfo = storageInfo(
            "gregtech:MTEBasicBatteryBuffer",
            "battery_buffer",
            "MTEBasicBatteryBuffer");
        FakeEndpoint source2 = new FakeEndpoint("source2", EnergyEndpoint.Kind.BATTERY, 500L, 500L);
        List<DistributorEndpoint> withLinkedBattery = Arrays.asList(
            endpoint("block:source2", "type:source2", source2, sourceInfo, false),
            endpoint("block:linkedbattery", "type:battery_buffer", linkedBattery, batteryInfo, true));
        DistributorEngine second = new DistributorEngine(new EnergyPolicy());
        assertEquals(100L, second.tick(withLinkedBattery, 1000L));
        assertEquals(100L, linkedBattery.stored, "linked battery buffer is kept full");
        assertEquals(0, linkedBattery.extractActualCalls, "linked battery buffer is not drained");
        assertEquals(400L, source2.stored);
        assertFalse(
            second.views()
                .get(1)
                .source());
        assertTrue(
            second.views()
                .get(1)
                .feed());
        assertEquals(
            0,
            second.views()
                .get(0)
                .delivered());
    }

    @Test
    void linkedTargetsGetPowerBeforeUnlinkedAndSourcesNeverReceivePowerBack() {
        FakeEndpoint source = new FakeEndpoint("source", EnergyEndpoint.Kind.BATTERY, 100L, 100L);
        EnergyInfo sourceInfo = storageInfo("thermal:energy_cell", "cell", "Cell");
        FakeEndpoint unlinked = new FakeEndpoint("unlinked", EnergyEndpoint.Kind.MACHINE, 0L, 100L);
        FakeEndpoint linked = new FakeEndpoint("linked", EnergyEndpoint.Kind.MACHINE, 0L, 100L);
        EnergyInfo info = machineInfo("mod:machine", "mod:machine", "mod.Machine", true);
        List<DistributorEndpoint> list = Arrays.asList(
            endpoint("block:source", "type:source", source, sourceInfo, false),
            endpoint("block:unlinked", "mod:machine", unlinked, info, false),
            endpoint("block:linked", "mod:machine", linked, info, true));
        DistributorEngine engine = new DistributorEngine(new EnergyPolicy());
        engine.tick(list, 5L);
        assertEquals(5L, linked.stored);
        assertEquals(0L, unlinked.stored);
        // The source battery is not a target and never receives power.
        assertEquals(95L, source.stored);
        assertEquals(0, source.insertCalls);
        int extractsAfterFeed = source.extractActualCalls;
        assertTrue(
            engine.views()
                .get(0)
                .source());
        assertFalse(
            engine.views()
                .get(0)
                .feed());
        // No target at all: the source battery is untouched.
        DistributorEngine idle = new DistributorEngine(new EnergyPolicy());
        idle.tick(Collections.singletonList(endpoint("block:source", "type:source", source, sourceInfo, false)), 50L);
        assertEquals(95L, source.stored);
        assertEquals(extractsAfterFeed, source.extractActualCalls);
    }

    @Test
    void ignoredAndNeverTagsAreNotTouched() {
        EnergyPolicy policy = new EnergyPolicy();
        FakeEndpoint ignored = new FakeEndpoint("ignored", EnergyEndpoint.Kind.MACHINE, 0L, 1000L);
        EnergyInfo ignoredInfo = EnergyInfo.builder("mod:ignored", "mod:ignored", "mod.Ignored")
            .receive(true)
            .extract(true)
            .tag(DistributorClassifier.TAG_IGNORED)
            .build();
        FakeEndpoint never = new FakeEndpoint("never", EnergyEndpoint.Kind.BATTERY, 500L, 1000L);
        EnergyInfo neverInfo = EnergyInfo.builder("mod:never", "mod:never", "mod.Never")
            .receive(true)
            .extract(true)
            .tag(DistributorClassifier.TAG_NEVER)
            .build();
        FakeEndpoint source = new FakeEndpoint("source", EnergyEndpoint.Kind.BATTERY, 1000L, 1000L);
        EnergyInfo sourceInfo = storageInfo("thermal:energy_cell", "cell", "Cell");
        List<DistributorEndpoint> list = Arrays.asList(
            endpoint("block:source", "type:source", source, sourceInfo, false),
            endpoint("block:ignored", "type:ignored", ignored, ignoredInfo, false),
            endpoint("block:never", "type:never", never, neverInfo, true));
        DistributorEngine engine = new DistributorEngine(policy);
        assertEquals(0L, engine.tick(list, 1000L));
        assertEquals(0L, ignored.stored);
        assertEquals(500L, never.stored, "never tag is not touched even when linked");
        assertEquals(1000L, source.stored);
        assertEquals(
            DistributorClassifier.Kind.IGNORED,
            engine.views()
                .get(1)
                .kind());
        assertEquals(
            DistributorClassifier.Kind.NEVER,
            engine.views()
                .get(2)
                .kind());
    }

    // Rule 12: RF machines of several mods, battery buffers and capacitor banks.
    public static final class ThermalFurnaceRf {

        int energy;
        final int capacity = 4000;

        public int receiveEnergy(ForgeDirection side, int amount, boolean simulate) {
            int accepted = Math.min(amount, capacity - energy);
            if (!simulate) {
                energy += accepted;
            }
            return accepted;
        }

        public int getEnergyStored(ForgeDirection side) {
            return energy;
        }

        public int getMaxEnergyStored(ForgeDirection side) {
            return capacity;
        }
    }

    public static final class EnderIoSagMillRf {

        int energy;
        final int capacity = 8000;

        public int receiveEnergy(ForgeDirection side, int amount, boolean simulate) {
            int accepted = Math.min(amount, capacity - energy);
            if (!simulate) {
                energy += accepted;
            }
            return accepted;
        }

        public int getEnergyStored(ForgeDirection side) {
            return energy;
        }

        public int getMaxEnergyStored(ForgeDirection side) {
            return capacity;
        }
    }

    public static final class ThermalEnergyCellRf {

        int energy;
        final int capacity = 10000;

        ThermalEnergyCellRf(int energy) {
            this.energy = energy;
        }

        public int receiveEnergy(ForgeDirection side, int amount, boolean simulate) {
            int accepted = Math.min(amount, capacity - energy);
            if (!simulate) {
                energy += accepted;
            }
            return accepted;
        }

        public int extractEnergy(ForgeDirection side, int amount, boolean simulate) {
            int taken = Math.min(amount, energy);
            if (!simulate) {
                energy -= taken;
            }
            return taken;
        }

        public int getEnergyStored(ForgeDirection side) {
            return energy;
        }

        public int getMaxEnergyStored(ForgeDirection side) {
            return capacity;
        }
    }

    public static final class EnderIoCapacitorBankRf {

        int energy;
        final int capacity = 3000;

        EnderIoCapacitorBankRf(int energy) {
            this.energy = Math.min(capacity, energy);
        }

        public int receiveEnergy(ForgeDirection side, int amount, boolean simulate) {
            int accepted = Math.min(amount, capacity - energy);
            if (!simulate) {
                energy += accepted;
            }
            return accepted;
        }

        public int extractEnergy(ForgeDirection side, int amount, boolean simulate) {
            int taken = Math.min(amount, energy);
            if (!simulate) {
                energy -= taken;
            }
            return taken;
        }

        public int getEnergyStored(ForgeDirection side) {
            return energy;
        }

        public int getMaxEnergyStored(ForgeDirection side) {
            return capacity;
        }
    }

    public static final class ExtraUtilitiesGeneratorRf {

        int energy = 5000;

        public int extractEnergy(ForgeDirection side, int amount, boolean simulate) {
            int taken = Math.min(amount, energy);
            if (!simulate) {
                energy -= taken;
            }
            return taken;
        }

        public int getEnergyStored(ForgeDirection side) {
            return energy;
        }

        public int getMaxEnergyStored(ForgeDirection side) {
            return 5000;
        }
    }

    @Test
    void rfMachinesOfSeveralModsAndBatteryBlocksAreFedAndConserved() {
        ThermalFurnaceRf thermal = new ThermalFurnaceRf();
        EnderIoSagMillRf sagMill = new EnderIoSagMillRf();
        ThermalEnergyCellRf cell = new ThermalEnergyCellRf(10000);
        EnderIoCapacitorBankRf capacitorBank = new EnderIoCapacitorBankRf(3000);
        ExtraUtilitiesGeneratorRf generator = new ExtraUtilitiesGeneratorRf();

        RfEnergyEndpoint thermalEp = RfEnergyEndpoint
            .wrap(thermal, ForgeDirection.UP, "thermal", EnergyEndpoint.Kind.MACHINE);
        RfEnergyEndpoint sagEp = RfEnergyEndpoint
            .wrap(sagMill, ForgeDirection.DOWN, "sag", EnergyEndpoint.Kind.MACHINE);
        RfEnergyEndpoint cellEp = RfEnergyEndpoint.wrap(cell, ForgeDirection.UP, "cell", EnergyEndpoint.Kind.BATTERY);
        RfEnergyEndpoint capEp = RfEnergyEndpoint
            .wrap(capacitorBank, ForgeDirection.UP, "cap", EnergyEndpoint.Kind.BATTERY);
        RfEnergyEndpoint genEp = RfEnergyEndpoint
            .wrap(generator, ForgeDirection.UP, "gen", EnergyEndpoint.Kind.BATTERY);
        assertNotNull(thermalEp);
        assertNotNull(cellEp);
        assertNotNull(genEp);

        EnergyInfo thermalInfo = RfEnergyEndpoint
            .info(thermal, "ThermalExpansion:Furnace", "thermal:furnace", true, null);
        EnergyInfo sagInfo = RfEnergyEndpoint.info(sagMill, "EnderIO:sagmill", "enderio:machine", true, null);
        EnergyInfo cellInfo = RfEnergyEndpoint
            .info(cell, "ThermalExpansion:energy_cell", "thermal:energy_cell", false, null);
        EnergyInfo capInfo = RfEnergyEndpoint
            .info(capacitorBank, "EnderIO:capacitorBank", "enderio:capacitorBank", false, null);
        EnergyInfo genInfo = RfEnergyEndpoint
            .info(generator, "ExtraUtilities:generator", "extrautils:generator", false, null);

        List<DistributorEndpoint> endpoints = Arrays.asList(
            new DistributorEndpoint("block:thermal", "type:thermal", thermalEp, thermalInfo, false),
            new DistributorEndpoint("block:sag", "type:sag", sagEp, sagInfo, false),
            new DistributorEndpoint("block:cell", "type:cell", cellEp, cellInfo, false),
            new DistributorEndpoint("block:cap", "type:cap", capEp, capInfo, false),
            new DistributorEndpoint("block:gen", "type:gen", genEp, genInfo, false));
        DistributorEngine engine = new DistributorEngine(new EnergyPolicy());
        long delivered = engine.tick(endpoints, 20000L);
        assertEquals(12000L, delivered, "both machines are filled to capacity");
        assertEquals(4000, thermal.energy);
        assertEquals(8000, sagMill.energy);
        assertEquals(0, cell.energy, "Thermal energy cell used as battery");
        assertEquals(1000, capacitorBank.energy, "EnderIO capacitor bank used as battery");
        assertEquals(5000, generator.energy, "generator is a source and stays out of the loop");
        long total = thermal.energy + sagMill.energy + cell.energy + capacitorBank.energy + generator.energy;
        assertEquals(18000L, total, "energy is conserved across all RF endpoints");

        // Classification: machines are machines, storage blocks are batteries, generator is a source.
        assertEquals(
            DistributorClassifier.Kind.MACHINE,
            engine.views()
                .get(0)
                .kind());
        assertTrue(
            engine.views()
                .get(0)
                .feed());
        assertFalse(
            engine.views()
                .get(0)
                .source());
        assertEquals(
            DistributorClassifier.Kind.MACHINE,
            engine.views()
                .get(1)
                .kind());
        assertEquals(
            DistributorClassifier.Kind.BATTERY,
            engine.views()
                .get(2)
                .kind());
        assertTrue(
            engine.views()
                .get(2)
                .source());
        assertEquals(
            DistributorClassifier.Kind.BATTERY,
            engine.views()
                .get(3)
                .kind());
        assertTrue(
            engine.views()
                .get(3)
                .source());
        assertEquals(
            DistributorClassifier.Kind.BATTERY,
            engine.views()
                .get(4)
                .kind());
        assertTrue(
            engine.views()
                .get(4)
                .source());
        assertFalse(
            engine.views()
                .get(4)
                .feed());

        // A player-forced RF machine with an internal buffer on the same sides is still a machine.
        RfEnergyEndpoint blocked = RfEnergyEndpoint
            .wrap(thermal, ForgeDirection.UP, "thermal2", EnergyEndpoint.Kind.MACHINE);
        EnergyInfo forcedMachineInfo = RfEnergyEndpoint.info(thermal, "mod:furnace", "mod:machine", true, null);
        DistributorEndpoint forced = new DistributorEndpoint(
            "block:thermal2",
            "type:thermal2",
            blocked,
            forcedMachineInfo,
            false);
        assertEquals(DistributorClassifier.Kind.MACHINE, DistributorClassifier.classify(forced, new EnergyPolicy()));
    }

    // Rule 12: GregTech EU voltage and amperage, never explode a machine, battery buffers/capacitors.
    static final class FakeEuMachine implements EuMachine {

        final long maxVoltage;
        final long maxAmperage;
        final long capacityEu;
        long storedEu;
        boolean exploded;
        long highestVoltage;
        long highestAmperage;
        int injectCalls;
        long acceptedThisTick;
        long burnPerTickEu;

        FakeEuMachine(long maxVoltage, long maxAmperage, long capacityEu, long storedEu) {
            this.maxVoltage = maxVoltage;
            this.maxAmperage = maxAmperage;
            this.capacityEu = capacityEu;
            this.storedEu = storedEu;
        }

        void burn() {
            long burn = burnPerTickEu;
            if (burn > 0L) {
                storedEu = Math.max(0L, storedEu - Math.min(burn, storedEu));
            }
            acceptedThisTick = 0L;
        }

        @Override
        public long storedEu() {
            return storedEu;
        }

        @Override
        public long capacityEu() {
            return capacityEu;
        }

        @Override
        public long maxVoltage() {
            return maxVoltage;
        }

        @Override
        public long maxAmperage() {
            return maxAmperage;
        }

        @Override
        public long injectAmperes(long voltage, long amperage) {
            injectCalls++;
            if (voltage <= 0L || amperage <= 0L || voltage > maxVoltage || amperage > maxAmperage) {
                exploded = true;
                throw new IllegalStateException("GT machine would explode: " + voltage + "V " + amperage + "A");
            }
            long availableAmps = Math.min(amperage, maxAmperage - acceptedThisTick);
            long roomAmps = Math.max(0L, capacityEu - storedEu) / voltage;
            long taken = Math.min(availableAmps, roomAmps);
            if (taken <= 0L) {
                return 0L;
            }
            highestVoltage = Math.max(highestVoltage, voltage);
            highestAmperage = Math.max(highestAmperage, taken);
            if (storedEu + voltage * taken > capacityEu) {
                exploded = true;
                throw new IllegalStateException("GT machine overfilled");
            }
            storedEu += voltage * taken;
            acceptedThisTick += taken;
            return taken;
        }
    }

    @Test
    void gregTechEuVoltageAndAmperageAreRespectedAndNeverExplode() {
        final long rate = 360L; // 1 EU = 3.6 FE in GTNH 2.9.3
        FakeEuMachine lv = new FakeEuMachine(32L, 1L, 10000L, 0L);
        FakeEuMachine mv = new FakeEuMachine(128L, 2L, 100000L, 0L);
        FakeEuMachine hv = new FakeEuMachine(512L, 4L, 1000000L, 0L);
        EuEnergyEndpoint lvEp = new EuEnergyEndpoint(lv, "gt:lv", rate);
        EuEnergyEndpoint mvEp = new EuEnergyEndpoint(mv, "gt:mv", rate);
        EuEnergyEndpoint hvEp = new EuEnergyEndpoint(hv, "gt:hv", rate);

        EuStorageEndpoint buffer = new EuStorageEndpoint(
            "gregtech:MTEBasicBatteryBuffer",
            500000L,
            1000000L,
            128L,
            4L,
            rate);
        EnergyInfo bufferInfo = EnergyInfo
            .builder(
                "gregtech:MTEBasicBatteryBuffer",
                "gregtech:battery_buffer",
                "gregtech.api.metatileentity.implementations.MTEBasicBatteryBuffer")
            .receive(true)
            .extract(true)
            .sameSidesBothWays(false)
            .build();
        EnergyInfo lvInfo = EnergyInfo
            .builder(
                "gregtech:MTEBasicMachineWithRecipe",
                "gregtech:basicmachine",
                "gregtech.api.metatileentity.implementations.MTEBasicMachineWithRecipe")
            .receive(true)
            .extract(false)
            .build();
        EnergyInfo mvInfo = lvInfo;
        EnergyInfo hvInfo = lvInfo;
        List<DistributorEndpoint> endpoints = Arrays.asList(
            new DistributorEndpoint("block:buffer", "type:battery_buffer", buffer, bufferInfo, false),
            new DistributorEndpoint("block:lv", "type:gt", lvEp, lvInfo, false),
            new DistributorEndpoint("block:mv", "type:gt", mvEp, mvInfo, false),
            new DistributorEndpoint("block:hv", "type:gt", hvEp, hvInfo, false));
        DistributorEngine engine = new DistributorEngine(new EnergyPolicy());
        long deliveredFe = engine.tick(endpoints, 1000L);
        long lvCost = (32L * rate + 99L) / 100L;
        long mvCost = (128L * rate + 99L) / 100L;
        assertFalse(lv.exploded || mv.exploded || hv.exploded);
        assertEquals(32L, lv.highestVoltage, "LV gets exactly its 32 V");
        assertEquals(1L, lv.highestAmperage, "LV gets 1 A");
        assertEquals(128L, mv.highestVoltage, "MV gets exactly its 128 V");
        assertEquals(1L, mv.highestAmperage, "MV takes the one amp the 1000 FE budget pays for");
        assertTrue(hv.highestVoltage == 0L, "nothing was spent on HV after the budget was used");
        assertEquals(32L, lv.storedEu);
        assertEquals(128L, mv.storedEu);
        assertEquals(0L, hv.storedEu);
        assertEquals(lvCost + mvCost, deliveredFe, "cost is rounded up at 3.6 FE per EU");
        assertEquals(32L + 128L, 500000L - buffer.storedEu(), "the battery buffer paid exactly what the machines got");
        assertEquals(lvCost + mvCost, engine.lastDrawn(), "the network pays what was received at the rate, rounded up");

        // Even a huge budget never pushes more than one voltage*amperage packet per tick per machine.
        lv.burn();
        mv.burn();
        hv.burn();
        long before = buffer.storedEu();
        long huge = engine.tick(endpoints, 100000L);
        assertFalse(lv.exploded || mv.exploded || hv.exploded);
        assertTrue(hv.highestVoltage <= 512L && hv.highestAmperage <= 4L);
        long expectedCost = lvCost + ((256L * rate + 99L) / 100L);
        assertEquals(
            expectedCost,
            huge,
            "LV 1 A + MV 2 A are paid at 3.6 FE/EU; the 128 V 4 A buffer has no 512 V amp left");
        assertEquals(32L + 256L, before - buffer.storedEu(), "the battery buffer paid exactly those 288 EU");
        assertTrue(before > buffer.storedEu());
        assertTrue(lv.storedEu <= lv.capacityEu);
        assertTrue(mv.storedEu <= mv.capacityEu);
        assertTrue(hv.storedEu <= hv.capacityEu);

        // Near full: only full amps that fit are sent, never beyond capacity, never explodes.
        FakeEuMachine tinyRoom = new FakeEuMachine(32L, 1L, 68L, 36L);
        EuEnergyEndpoint tinyEp = new EuEnergyEndpoint(tinyRoom, "gt:tiny", rate);
        EuStorageEndpoint bank = new EuStorageEndpoint(
            "gregtech:MTELapotronicSuperCapacitor",
            10000L,
            20000L,
            512L,
            4L,
            rate);
        EnergyInfo bankInfo = EnergyInfo
            .builder(
                "gregtech:MTELapotronicSuperCapacitor",
                "gregtech:lapotronic_super_capacitor",
                "kekztech.common.tileentities.MTELapotronicSuperCapacitor")
            .receive(true)
            .extract(true)
            .sameSidesBothWays(false)
            .build();
        EnergyInfo tinyInfo = EnergyInfo
            .builder("gregtech:MTEBasicMachineWithRecipe", "gregtech:basicmachine", "MTEBasicMachine")
            .receive(true)
            .extract(false)
            .build();
        DistributorEngine second = new DistributorEngine(new EnergyPolicy());
        long nearFull = second.tick(
            Arrays.asList(
                new DistributorEndpoint("block:bank", "type:lapotronic", bank, bankInfo, false),
                new DistributorEndpoint("block:tiny", "type:gt", tinyEp, tinyInfo, false)),
            100000L);
        assertFalse(tinyRoom.exploded);
        assertEquals(68L, tinyRoom.storedEu, "the 32 EU of room takes exactly one 32 V amp");
        assertEquals((32L * rate + 99L) / 100L, nearFull, "one LV amp at 3.6 FE/EU, rounded up");
        assertEquals(32L, 10000L - bank.storedEu());
        // A full machine receives nothing and the source is not asked.
        long fullAgain = second.tick(
            Arrays.asList(
                new DistributorEndpoint("block:bank", "type:lapotronic", bank, bankInfo, false),
                new DistributorEndpoint("block:tiny", "type:gt", tinyEp, tinyInfo, false)),
            100000L);
        assertEquals(0L, fullAgain);
        assertEquals(
            DistributorClassifier.Kind.BATTERY,
            second.views()
                .get(0)
                .kind());
        assertEquals(
            DistributorClassifier.Kind.MACHINE,
            second.views()
                .get(1)
                .kind());
    }

    public static final class FakeGtTile {

        long stored;
        final long capacity;
        final long voltage;
        final long amperage;
        boolean exploded;
        long lastVoltage;
        long lastAmperage;

        FakeGtTile(long stored, long capacity, long voltage, long amperage) {
            this.stored = stored;
            this.capacity = capacity;
            this.voltage = voltage;
            this.amperage = amperage;
        }

        public long getStoredEU() {
            return stored;
        }

        public long getEUCapacity() {
            return capacity;
        }

        public long getInputVoltage() {
            return voltage;
        }

        public long getInputAmperage() {
            return amperage;
        }

        public long injectEnergyUnits(ForgeDirection side, long v, long a) {
            if (v <= 0L || a <= 0L || v > voltage || a > amperage) {
                exploded = true;
                return 0L;
            }
            lastVoltage = v;
            lastAmperage = a;
            long roomAmps = Math.max(0L, capacity - stored) / v;
            long taken = Math.min(a, roomAmps);
            if (taken <= 0L) {
                return 0L;
            }
            stored += v * taken;
            return taken;
        }
    }

    @Test
    void reflectiveGregTechTileAdapterNeverExceedsVoltageOrAmperage() {
        FakeGtTile tile = new FakeGtTile(0L, 10000L, 128L, 2L);
        EuEnergyEndpoint endpoint = new EuEnergyEndpoint(
            new EuMachine.Reflective(tile, ForgeDirection.UP),
            "gt:real-shape",
            360L);
        long accepted = endpoint.insert(100000L, false);
        assertFalse(tile.exploded);
        assertEquals(128L, tile.lastVoltage, "exactly the machine's MV voltage");
        assertEquals(2L, tile.lastAmperage, "the machine's 2 A are taken");
        assertEquals((256L * 360L + 99L) / 100L, accepted, "one MV 256 EU packet = 921.6 -> 922 FE");
        assertEquals(256L, tile.stored);

        // Simulate must not change the tile or its accepted amperage: after a fresh tick it
        // reports the same packet, and the real insert that follows still takes the full 2 A.
        endpoint.beginTick();
        long simulated = endpoint.insert(1024L, true);
        assertEquals((256L * 360L + 99L) / 100L, simulated);
        assertEquals(256L, tile.stored);
        assertEquals(2L, tile.lastAmperage);
        long again = endpoint.insert(1024L, false);
        assertEquals((256L * 360L + 99L) / 100L, again);
        assertEquals(512L, tile.stored);
        assertEquals(0L, endpoint.insert(1024L, false), "only 2 A per tick for this machine");
    }

    @Test
    void batteryBufferAndCapacitorBankAreBatteriesNotTargets() {
        EnergyPolicy policy = new EnergyPolicy();
        EnergyInfo bufferInfo = EnergyInfo
            .builder(
                "gregtech:MTEBasicBatteryBuffer",
                "gregtech:battery_buffer",
                "gregtech.api.metatileentity.implementations.MTEBasicBatteryBuffer")
            .receive(true)
            .extract(true)
            .build();
        EnergyInfo bankInfo = EnergyInfo
            .builder(
                "gregtech:MTELapotronicSuperCapacitor",
                "gregtech:lapotronic_super_capacitor",
                "kekztech.common.tileentities.MTELapotronicSuperCapacitor")
            .receive(true)
            .extract(true)
            .build();
        FakeEndpoint buffer = new FakeEndpoint("buffer", EnergyEndpoint.Kind.BATTERY, 1000L, 2000L);
        FakeEndpoint bank = new FakeEndpoint("bank", EnergyEndpoint.Kind.BATTERY, 3000L, 5000L);
        DistributorEndpoint bufferEp = endpoint("block:buffer", "type:buffer", buffer, bufferInfo, false);
        DistributorEndpoint bankEp = endpoint("block:bank", "type:bank", bank, bankInfo, false);
        assertEquals(DistributorClassifier.Kind.BATTERY, DistributorClassifier.classify(bufferEp, policy));
        assertEquals(DistributorClassifier.Kind.BATTERY, DistributorClassifier.classify(bankEp, policy));

        FakeEndpoint machine = new FakeEndpoint("machine", EnergyEndpoint.Kind.MACHINE, 0L, 4000L);
        EnergyInfo machineInfo = machineInfo("mod:press", "mod:machine", "mod.Press", true);
        List<DistributorEndpoint> all = Arrays
            .asList(bufferEp, bankEp, endpoint("block:press", "mod:machine", machine, machineInfo, false));
        DistributorEngine engine = new DistributorEngine(policy);
        long delivered = engine.tick(all, 3500L);
        assertEquals(3500L, delivered);
        assertEquals(3500L, machine.stored);
        assertEquals(0L, buffer.stored, "first battery buffer used as source");
        assertEquals(500L, bank.stored, "capacitor bank continues as source");
        assertFalse(
            engine.views()
                .get(0)
                .feed());
        assertFalse(
            engine.views()
                .get(1)
                .feed());
        assertTrue(
            engine.views()
                .get(0)
                .source());
        assertTrue(
            engine.views()
                .get(1)
                .source());
    }

    // Loss is billed on top, rounded up so no power is created.
    @Test
    void lossIsBilledOnTopAndNeverCreatesPower() {
        FakeEndpoint source = new FakeEndpoint("loss-src", EnergyEndpoint.Kind.BATTERY, 10000L, 10000L);
        FakeEndpoint target = new FakeEndpoint("loss-machine", EnergyEndpoint.Kind.MACHINE, 0L, 10000L);
        EnergyInfo sourceInfo = storageInfo("thermal:energy_cell", "thermal:energy_cell", "Cell");
        EnergyInfo machineInfo = machineInfo("mod:machine", "mod:machine", "mod.Machine", true);
        DistributorEndpoint sourceEntry = new DistributorEndpoint(
            "block:loss-src",
            "type:loss-src",
            source,
            sourceInfo,
            false);
        DistributorEndpoint machineEntry = new DistributorEndpoint(
            "block:loss-machine",
            "type:mod:machine",
            target,
            machineInfo,
            false,
            10);
        DistributorEngine engine = new DistributorEngine(new EnergyPolicy());
        long delivered = engine.tick(Arrays.asList(sourceEntry, machineEntry), 1000L);
        assertEquals(900L, delivered, "10 % of the budget is lost on the way");
        assertEquals(900L, target.stored);
        assertEquals(9000L, source.stored);
        assertEquals(1000L, engine.lastDrawn());
        assertTrue(
            10000L - source.stored >= DistributorEngine.withLoss(target.stored, 10),
            "the network pays the received amount times the loss, never less");
        assertEquals(1000L, DistributorEngine.withLoss(900L, 10));
        assertEquals(900L, DistributorEngine.afterLoss(1000L, 10));

        // Small budget rounding: 4 FE at 25 % loss gives 3 FE and costs 4 FE.
        FakeEndpoint smallSource = new FakeEndpoint("loss-src-small", EnergyEndpoint.Kind.BATTERY, 100L, 100L);
        FakeEndpoint smallTarget = new FakeEndpoint("loss-target-small", EnergyEndpoint.Kind.MACHINE, 0L, 100L);
        DistributorEndpoint smallMachine = new DistributorEndpoint(
            "block:loss-target-small",
            "type:mod:machine",
            smallTarget,
            machineInfo,
            false,
            25);
        DistributorEngine small = new DistributorEngine(new EnergyPolicy());
        assertEquals(
            3L,
            small.tick(
                Arrays.asList(
                    new DistributorEndpoint("block:loss-src-small", "type:loss-src", smallSource, sourceInfo, false),
                    smallMachine),
                4L));
        assertEquals(96L, smallSource.stored);
        assertEquals(3L, smallTarget.stored);
        assertEquals(4L, small.lastDrawn());
        assertEquals(
            0L,
            small.tick(
                Arrays.asList(
                    new DistributorEndpoint("block:loss-src-small", "type:loss-src", smallSource, sourceInfo, false),
                    smallMachine),
                1L),
            "1 FE at 25 % loss rounds down to nothing");
    }

    @Test
    void sourceBatteryOnlyLosesAtEveryFillLevelAndWithIncludeBatteries() {
        EnergyInfo sourceInfo = storageInfo("thermal:energy_cell", "thermal:energy_cell", "Cell");
        EnergyInfo machineInfo = machineInfo("mod:press", "mod:press", "mod.Press", true);
        for (int percent = 0; percent <= 100; percent += 25) {
            FakeEndpoint source = new FakeEndpoint("level-src-" + percent, EnergyEndpoint.Kind.BATTERY, 1000L, 1000L);
            FakeEndpoint machine = new FakeEndpoint(
                "level-machine-" + percent,
                EnergyEndpoint.Kind.MACHINE,
                percent,
                100L);
            List<DistributorEndpoint> list = Arrays.asList(
                new DistributorEndpoint("block:level-src-" + percent, "type:src", source, sourceInfo, false),
                new DistributorEndpoint("block:level-machine-" + percent, "type:press", machine, machineInfo, false));
            DistributorEngine engine = new DistributorEngine(new EnergyPolicy());
            long delivered = engine.tick(list, 1000L);
            assertEquals(100L - percent, delivered, "partial fill at " + percent + "%");
            assertEquals(100L, machine.stored);
            assertEquals(1000L - delivered, source.stored, "the source battery only loses power");
            assertTrue(source.stored <= 1000L);
            assertEquals(0, machine.extractActualCalls, "the machine buffer is never drained");
        }

        // Include batteries without a network source keeps one battery as the source and
        // never feeds it back (no loop).
        FakeEndpoint source = new FakeEndpoint("inc-src", EnergyEndpoint.Kind.BATTERY, 1000L, 1000L);
        FakeEndpoint machine = new FakeEndpoint("inc-machine", EnergyEndpoint.Kind.MACHINE, 0L, 100L);
        List<DistributorEndpoint> list = Arrays.asList(
            new DistributorEndpoint("block:inc-src", "type:src", source, sourceInfo, false),
            new DistributorEndpoint("block:inc-machine", "type:press", machine, machineInfo, false));
        DistributorEngine engine = new DistributorEngine(new EnergyPolicy());
        engine.setIncludeBatteries(true);
        long delivered = engine.tick(list, 1000L);
        assertEquals(100L, delivered);
        assertEquals(100L, machine.stored);
        assertEquals(900L, source.stored, "the only battery stays the source and only loses power");
        assertTrue(
            engine.views()
                .get(0)
                .source());
        assertFalse(
            engine.views()
                .get(0)
                .feed());
    }

    @Test
    void linkedBlockIsConsumerWhateverItExposesAtEveryFillLevel() {
        EnergyInfo sourceInfo = storageInfo("thermal:energy_cell", "thermal:energy_cell", "Cell");
        EnergyInfo batteryInfo = storageInfo(
            "gregtech:MTEBasicBatteryBuffer",
            "battery_buffer",
            "MTEBasicBatteryBuffer");
        for (int percent = 0; percent <= 100; percent += 25) {
            FakeEndpoint source = new FakeEndpoint("link-src-" + percent, EnergyEndpoint.Kind.BATTERY, 1000L, 1000L);
            FakeEndpoint linkedBattery = new FakeEndpoint(
                "link-bat-" + percent,
                EnergyEndpoint.Kind.BATTERY,
                percent,
                100L);
            List<DistributorEndpoint> list = Arrays.asList(
                new DistributorEndpoint("block:link-src-" + percent, "type:src", source, sourceInfo, false),
                new DistributorEndpoint(
                    "block:link-bat-" + percent,
                    "type:battery_buffer",
                    linkedBattery,
                    batteryInfo,
                    true));
            DistributorEngine engine = new DistributorEngine(new EnergyPolicy());
            engine.setIncludeBatteries(true);
            long delivered = engine.tick(list, 1000L);
            assertEquals(100L - percent, delivered, "linked battery filled at " + percent + "%");
            assertEquals(100L, linkedBattery.stored);
            assertEquals(1000L - delivered, source.stored, "the source battery only loses power");
            assertEquals(0, linkedBattery.extractActualCalls, "a linked block is never drained");
            assertFalse(
                engine.views()
                    .get(1)
                    .source());
            assertTrue(
                engine.views()
                    .get(1)
                    .feed());
            assertEquals(
                DistributorClassifier.Kind.BATTERY,
                engine.views()
                    .get(1)
                    .kind());
            assertTrue(
                engine.views()
                    .get(1)
                    .reason()
                    .contains("linked - always fed"));
        }
    }

    @Test
    void kindNeverDependsOnFillLevelAndTwoWayBufferMachineIsFedWithoutLoop() {
        EnergyPolicy policy = new EnergyPolicy();
        EnergyInfo twoWayMachine = EnergyInfo.builder("unknown:buffer", "unknown:buffer", "unknown.Buffer")
            .receive(true)
            .extract(true)
            .sameSidesBothWays(true)
            .build();
        EnergyInfo cell = storageInfo("thermal:energy_cell", "thermal:energy_cell", "Cell");
        for (int percent = 0; percent <= 100; percent += 25) {
            FakeEndpoint machine = new FakeEndpoint(
                "fill-machine-" + percent,
                EnergyEndpoint.Kind.MACHINE,
                percent,
                100000L);
            DistributorEndpoint machineEntry = endpoint(
                "block:fill-machine-" + percent,
                "type:buffer",
                machine,
                twoWayMachine,
                false);
            assertEquals(
                DistributorClassifier.Kind.MACHINE,
                DistributorClassifier.classify(machineEntry, policy),
                "machine kind at " + percent + "% fill");
            FakeEndpoint battery = new FakeEndpoint(
                "fill-battery-" + percent,
                EnergyEndpoint.Kind.BATTERY,
                percent,
                100000L);
            DistributorEndpoint batteryEntry = endpoint(
                "block:fill-battery-" + percent,
                "type:cell",
                battery,
                cell,
                false);
            assertEquals(
                DistributorClassifier.Kind.BATTERY,
                DistributorClassifier.classify(batteryEntry, policy),
                "battery kind at " + percent + "% fill");
        }

        // Fault (a): a machine whose buffer also gives power out is fed, never used as a battery;
        // switching Include batteries on must not create a loop with the source battery.
        for (int percent = 0; percent <= 100; percent += 25) {
            FakeEndpoint source = new FakeEndpoint("loop-src-" + percent, EnergyEndpoint.Kind.BATTERY, 10000L, 10000L);
            long beforeMachine = percent * 1000L;
            FakeEndpoint machine = new FakeEndpoint(
                "loop-machine-" + percent,
                EnergyEndpoint.Kind.MACHINE,
                beforeMachine,
                100000L);
            List<DistributorEndpoint> list = Arrays.asList(
                new DistributorEndpoint("block:loop-src-" + percent, "type:src", source, cell, false),
                new DistributorEndpoint("block:loop-machine-" + percent, "type:buffer", machine, twoWayMachine, false));
            DistributorEngine engine = new DistributorEngine(new EnergyPolicy());
            engine.setIncludeBatteries(true);
            long expected = Math.min(5000L, 100000L - beforeMachine);
            long delivered = engine.tick(list, 5000L);
            assertEquals(expected, delivered, "machine room at " + percent + "%");
            assertEquals(beforeMachine + expected, machine.stored, "the two-way buffer machine is fed");
            assertEquals(10000L - delivered, source.stored, "the source battery only loses power");
            assertEquals(0, machine.extractActualCalls, "the machine buffer is never drained");
            assertFalse(
                engine.views()
                    .get(1)
                    .source());
            assertTrue(
                engine.views()
                    .get(1)
                    .feed());
        }
    }

    @Test
    void fedMachineIsToppedUpEveryTickItAcceptsPower() {
        EnergyInfo sourceInfo = storageInfo("thermal:energy_cell", "thermal:energy_cell", "Cell");
        EnergyInfo machineInfo = machineInfo("mod:press", "mod:press", "mod.Press", true);
        FakeEndpoint source = new FakeEndpoint("top-src", EnergyEndpoint.Kind.BATTERY, 10000L, 10000L);
        FakeEndpoint linked = new FakeEndpoint("top-linked", EnergyEndpoint.Kind.MACHINE, 90L, 100L);
        List<DistributorEndpoint> list = Arrays.asList(
            new DistributorEndpoint("block:top-src", "type:src", source, sourceInfo, false),
            new DistributorEndpoint("block:top-linked", "type:press", linked, machineInfo, true));
        DistributorEngine engine = new DistributorEngine(new EnergyPolicy());
        assertEquals(10L, engine.tick(list, 100L));
        assertEquals(100L, linked.stored);
        linked.stored = 99L;
        assertEquals(1L, engine.tick(list, 100L), "linked machine is topped up the very next tick");
        assertEquals(100L, linked.stored);
        linked.stored = 50L;
        assertEquals(50L, engine.tick(list, 100L));
        assertEquals(100L, linked.stored);
        assertEquals(10000L - 61L, source.stored, "the source battery only loses power");

        // An unlinked machine with room is also topped up every tick (small target count).
        FakeEndpoint free = new FakeEndpoint("top-free", EnergyEndpoint.Kind.MACHINE, 0L, 100L);
        List<DistributorEndpoint> freeList = Arrays.asList(
            new DistributorEndpoint("block:top-src", "type:src", source, sourceInfo, false),
            new DistributorEndpoint("block:top-free", "type:press", free, machineInfo, false));
        DistributorEngine freeEngine = new DistributorEngine(new EnergyPolicy());
        freeEngine.tick(freeList, 10L);
        free.stored = 95L;
        assertEquals(5L, freeEngine.tick(freeList, 100L));
        assertEquals(100L, free.stored);
    }

    // Every GT voltage from ULV to MAX and 1, 2, 4, 16 amperes: exact voltage, all amps,
    // payment at 3.6 FE/EU plus loss and never less.
    @Test
    void everyGregTechVoltageAndAmperageGetsItsVoltageAndPaysAtLeastTheRatePlusLoss() {
        long[] voltages = { 8L, 32L, 128L, 512L, 2048L, 8192L, 32768L, 131072L, 524288L, 2097152L, 8388608L, 33554432L,
            134217728L, 536870912L, 2147483648L };
        long[] amperages = { 1L, 2L, 4L, 16L };
        int[] losses = { 0, 10, 25 };
        EnergyInfo sourceInfo = storageInfo("thermal:energy_cell", "thermal:energy_cell", "Cell");
        EnergyInfo machineInfo = EnergyInfo
            .builder(
                "gregtech:MTEHatchEnergy",
                "gregtech:energy_hatch",
                "gregtech.api.metatileentity.implementations.MTEHatchEnergy")
            .receive(true)
            .extract(false)
            .build();
        for (long voltage : voltages) {
            for (long amps : amperages) {
                for (int loss : losses) {
                    long euPacket = voltage * amps;
                    long capacity = euPacket * 4L;
                    FakeEuMachine machine = new FakeEuMachine(voltage, amps, capacity, 0L);
                    EuEnergyEndpoint endpoint = new EuEnergyEndpoint(machine, "gt:" + voltage + ":" + amps, 360L);
                    long onePacket = endpoint.feForEu(euPacket);
                    long sourceStored = onePacket * 4L + 1000L;
                    FakeEndpoint source = new FakeEndpoint(
                        "v-src-" + voltage + "-" + amps + "-" + loss,
                        EnergyEndpoint.Kind.BATTERY,
                        sourceStored,
                        sourceStored);
                    DistributorEndpoint machineEntry = new DistributorEndpoint(
                        "block:v-machine-" + voltage + "-" + amps + "-" + loss,
                        "type:gt",
                        endpoint,
                        machineInfo,
                        false,
                        loss);
                    List<DistributorEndpoint> list = Arrays.asList(
                        new DistributorEndpoint(
                            "block:v-src-" + voltage + "-" + amps + "-" + loss,
                            "type:src",
                            source,
                            sourceInfo,
                            false),
                        machineEntry);
                    DistributorEngine engine = new DistributorEngine(new EnergyPolicy());
                    long delivered = engine.tick(list, onePacket * 2L + 100L);
                    assertFalse(machine.exploded, voltage + "V " + amps + "A loss " + loss);
                    assertEquals(voltage, machine.highestVoltage, "exact machine voltage");
                    assertEquals(amps, machine.highestAmperage, "all its amperes are offered");
                    assertEquals(euPacket, machine.storedEu, "one full packet per tick");
                    assertEquals(onePacket, delivered);
                    long receivedFe = endpoint.feForEu(euPacket);
                    long taken = sourceStored - source.stored;
                    long minimum = DistributorEngine.withLoss(receivedFe, loss);
                    assertTrue(
                        taken >= minimum,
                        voltage + "V " + amps + "A loss " + loss + ": took " + taken + " < " + minimum);
                    assertTrue(engine.lastDrawn() >= minimum, "lastDrawn " + engine.lastDrawn() + " < " + minimum);
                }
            }
        }

        // A budget for only three of four amps pays for three and takes three, never four.
        FakeEuMachine partial = new FakeEuMachine(128L, 4L, 128L * 4L * 4L, 0L);
        EuEnergyEndpoint partialEndpoint = new EuEnergyEndpoint(partial, "gt:partial", 360L);
        long threeAmps = partialEndpoint.feForEu(128L * 3L);
        FakeEndpoint partialSource = new FakeEndpoint("partial-src", EnergyEndpoint.Kind.BATTERY, 100000L, 100000L);
        DistributorEndpoint partialMachine = new DistributorEndpoint(
            "block:partial-machine",
            "type:gt",
            partialEndpoint,
            machineInfo,
            false);
        DistributorEngine partialEngine = new DistributorEngine(new EnergyPolicy());
        long partialDelivered = partialEngine.tick(
            Arrays.asList(
                new DistributorEndpoint("block:partial-src", "type:src", partialSource, sourceInfo, false),
                partialMachine),
            threeAmps);
        assertEquals(threeAmps, partialDelivered);
        assertEquals(128L * 3L, partial.storedEu, "the machine took exactly the three paid amperes");
        assertEquals(3L, partial.highestAmperage);
        assertEquals(128L, partial.highestVoltage);
        assertEquals(threeAmps, 100000L - partialSource.stored);
    }

    @Test
    void machineBufferStaysFullThroughStrongestRecipeWithOverclocks() {
        long[][] specs = { { 32L, 1L }, { 128L, 2L }, { 512L, 4L }, { 2048L, 16L } };
        EnergyInfo sourceInfo = storageInfo("thermal:energy_cell", "thermal:energy_cell", "Cell");
        EnergyInfo machineInfo = machineInfo(
            "gregtech:MTEBasicMachine",
            "gregtech:basicmachine",
            "MTEBasicMachine",
            true);
        for (long[] spec : specs) {
            long voltage = spec[0];
            long amps = spec[1];
            long burn = voltage * amps;
            long capacity = burn * 8L;
            FakeEuMachine machine = new FakeEuMachine(voltage, amps, capacity, capacity);
            machine.burnPerTickEu = burn;
            EuEnergyEndpoint endpoint = new EuEnergyEndpoint(machine, "gt:burn-" + voltage, 360L);
            long costPerTick = endpoint.feForEu(burn);
            long sourceStore = costPerTick * 200L;
            FakeEndpoint source = new FakeEndpoint(
                "burn-src-" + voltage,
                EnergyEndpoint.Kind.BATTERY,
                sourceStore,
                sourceStore);
            List<DistributorEndpoint> list = Arrays.asList(
                new DistributorEndpoint("block:burn-src-" + voltage, "type:src", source, sourceInfo, false),
                new DistributorEndpoint("block:burn-" + voltage, "type:gt", endpoint, machineInfo, false));
            DistributorEngine engine = new DistributorEngine(new EnergyPolicy());
            for (int tick = 0; tick < 100; tick++) {
                machine.burn();
                engine.tick(list, costPerTick * 2L);
                assertEquals(capacity, machine.storedEu, voltage + "V " + amps + "A tick " + tick + " stays full");
                assertFalse(machine.exploded);
            }
            assertEquals(sourceStore - costPerTick * 100L, source.stored, "paid exactly the energy burned");
        }
    }

    @Test
    void fiveHundredFullMachinesStayCheapAndAreSpreadOverTicks() {
        EnergyInfo sourceInfo = storageInfo("thermal:energy_cell", "thermal:energy_cell", "Cell");
        EnergyInfo machineInfo = machineInfo("mod:press", "mod:press", "mod.Press", true);
        FakeEndpoint source = new FakeEndpoint("many-src", EnergyEndpoint.Kind.BATTERY, 1000000L, 1000000L);
        List<DistributorEndpoint> list = new ArrayList<DistributorEndpoint>();
        list.add(new DistributorEndpoint("block:many-src", "type:src", source, sourceInfo, false));
        FakeEndpoint[] machines = new FakeEndpoint[500];
        for (int i = 0; i < 500; i++) {
            machines[i] = new FakeEndpoint("many-" + i, EnergyEndpoint.Kind.MACHINE, 1000L, 1000L);
            list.add(new DistributorEndpoint("block:many-" + i, "type:press", machines[i], machineInfo, false));
        }
        DistributorEngine engine = new DistributorEngine(new EnergyPolicy());
        long totalCalls = 0L;
        long maxAfterFirst = 0L;
        for (int tick = 0; tick < 30; tick++) {
            long before = calls(machines);
            engine.tick(list, 1000000L);
            long delta = calls(machines) - before;
            totalCalls += delta;
            if (tick > 0) {
                maxAfterFirst = Math.max(maxAfterFirst, delta);
            }
            assertEquals(0L, engine.lastDelivered(), "all 500 are already full");
        }
        assertEquals(1000000L, source.stored, "a full network of targets draws nothing");
        assertTrue(
            totalCalls < 1000L + 29L * 250L,
            "500 full machines must not be asked every tick, calls=" + totalCalls);
        assertTrue(maxAfterFirst <= 300L, "full targets are spread over ticks, worst tick=" + maxAfterFirst);
    }

    @Test
    void packClassNamesAndBlockAndModRulesClassifyAsDocumented() {
        EnergyPolicy policy = new EnergyPolicy();
        FakeEndpoint ep = new FakeEndpoint("pack", EnergyEndpoint.Kind.MACHINE, 0L, 100000L);
        String[][] batteries = {
            { "gregtech:MTEBasicBatteryBuffer", "gregtech:battery_buffer",
                "gregtech.api.metatileentity.implementations.MTEBasicBatteryBuffer" },
            { "gregtech:MTETransformer", "gregtech:transformer",
                "gregtech.api.metatileentity.implementations.MTETransformer" },
            { "gregtech:MTECable", "gregtech:cable", "gregtech.api.metatileentity.implementations.MTECable" },
            { "gregtech:MTEHatchDynamo", "gregtech:hatch_dynamo",
                "gregtech.api.metatileentity.implementations.MTEHatchDynamo" },
            { "gregtech:MTELapotronicSuperCapacitor", "gregtech:lapotronic_super_capacitor",
                "kekztech.common.tileentities.MTELapotronicSuperCapacitor" },
            { "EnderIO:capacitorBank", "enderio:capacitorBank", "crazypants.enderio.machine.capbank.TileCapBank" },
            { "IC2:batbox", "ic2:batbox", "ic2.core.block.wiring.TileEntityElectricBatBox" },
            { "IC2:cesu", "ic2:cesu", "ic2.core.block.wiring.TileEntityElectricCESU" },
            { "IC2:mfe", "ic2:mfe", "ic2.core.block.wiring.TileEntityElectricMFE" },
            { "IC2:mfsu", "ic2:mfsu", "ic2.core.block.wiring.TileEntityElectricMFSU" },
            { "Railcraft:engine_iron", "railcraft:engine_iron",
                "mods.railcraft.common.blocks.machine.beta.TileEngineIron" },
            { "BuildCraft|Energy:engineWood", "buildcraft:engineWood", "buildcraft.energy.TileEngineWood" },
            { "ThermalExpansion:Cell", "thermalexpansion:cell", "cofh.thermalexpansion.block.cell.TileCell" } };
        for (String[] each : batteries) {
            EnergyInfo info = EnergyInfo.builder(each[0], each[1], each[2])
                .receive(true)
                .extract(true)
                .build();
            DistributorEndpoint entry = endpoint("block:battery-pack", "type:battery-pack", ep, info, false);
            assertEquals(DistributorClassifier.Kind.BATTERY, DistributorClassifier.classify(entry, policy), each[2]);
        }

        String[][] machines = {
            { "gregtech:MTEHatchEnergy", "gregtech:hatch_energy",
                "gregtech.api.metatileentity.implementations.MTEHatchEnergy", "false" },
            { "gregtech:MTEBasicMachineWithRecipe", "gregtech:basicmachine",
                "gregtech.api.metatileentity.implementations.MTEBasicMachineWithRecipe", "false" },
            { "EnderIO:sagmill", "enderio:sagmill", "crazypants.enderio.machine.sagmill.TileSagMill", "true" },
            { "EnderIO:farm", "enderio:farm", "crazypants.enderio.machine.farm.TileFarmStation", "true" },
            { "IC2:machine", "ic2:machine", "ic2.core.block.TileEntityMachine", "true" },
            { "ThermalExpansion:Furnace", "thermalexpansion:furnace", "cofh.thermalexpansion.block.machine.TileFurnace",
                "true" },
            { "ThermalExpansion:Machine", "thermalexpansion:machine", "cofh.thermalexpansion.block.machine.TileMachine",
                "true" } };
        for (String[] each : machines) {
            boolean items = Boolean.parseBoolean(each[3]);
            EnergyInfo info = EnergyInfo.builder(each[0], each[1], each[2])
                .receive(true)
                .extract(each[0].contains("HatchEnergy"))
                .sameSidesBothWays(each[0].contains("HatchEnergy"))
                .hasItemsOrFluids(items)
                .build();
            DistributorEndpoint entry = endpoint("block:machine-pack", "type:machine-pack", ep, info, false);
            assertEquals(DistributorClassifier.Kind.MACHINE, DistributorClassifier.classify(entry, policy), each[2]);
        }

        EnergyInfo ignored = EnergyInfo
            .builder(
                "fluxnetworks:fluxplug",
                "fluxnetworks:fluxplug",
                "sonar.fluxnetworks.common.tileentity.TileFluxPlug")
            .receive(true)
            .extract(true)
            .build();
        assertEquals(
            DistributorClassifier.Kind.IGNORED,
            DistributorClassifier.classify(endpoint("block:flux", "type:flux", ep, ignored, false), policy));
        EnergyInfo wireless = EnergyInfo
            .builder(
                "gregtech:MTEWirelessEnergy",
                "gregtech:wireless_energy",
                "gregtech.common.tileentities.hatch.MTEWirelessEnergy")
            .receive(true)
            .extract(true)
            .build();
        assertEquals(
            DistributorClassifier.Kind.IGNORED,
            DistributorClassifier.classify(endpoint("block:wireless", "type:wireless", ep, wireless, true), policy),
            "wireless hatches are left alone even when linked");

        // Per mod rule applies to every block; a per block rule overrides it; NEVER beats links.
        EnergyInfo press = machineInfo("gregtech:press", "gregtech:press", "gregtech.Press", true);
        policy.setClassRuleForMod("gregtech", EnergyPolicy.ClassRule.BATTERY);
        DistributorEndpoint modEntry = endpoint("block:press", "type:press", ep, press, false);
        assertEquals(DistributorClassifier.Kind.BATTERY, DistributorClassifier.classify(modEntry, policy));
        policy.setClassRuleForBlock("block:press", EnergyPolicy.ClassRule.MACHINE);
        assertEquals(DistributorClassifier.Kind.MACHINE, DistributorClassifier.classify(modEntry, policy));
        policy.setClassRuleForBlock("block:press", EnergyPolicy.ClassRule.NEVER);
        assertEquals(DistributorClassifier.Kind.NEVER, DistributorClassifier.classify(modEntry, policy));
        DistributorEndpoint linkedNever = endpoint("block:press", "type:press", ep, press, true);
        DistributorEngine engine = new DistributorEngine(policy);
        FakeEndpoint source = new FakeEndpoint("rules-src", EnergyEndpoint.Kind.BATTERY, 1000L, 1000L);
        FakeEndpoint target = new FakeEndpoint("rules-target", EnergyEndpoint.Kind.MACHINE, 0L, 1000L);
        List<DistributorEndpoint> list = Arrays.asList(
            new DistributorEndpoint(
                "block:rules-src",
                "type:src",
                source,
                storageInfo("thermal:energy_cell", "cell", "Cell"),
                false),
            linkedNever,
            new DistributorEndpoint("block:rules-target", "type:press", target, press, false));
        assertEquals(0L, engine.tick(list, 1000L), "a never rule wins even for a linked block");
        assertEquals(1000L, source.stored);
        assertEquals(0L, target.stored);
        policy.clearClassRules();
        assertEquals(DistributorClassifier.Kind.MACHINE, DistributorClassifier.classify(modEntry, policy));
    }

    @Test
    void networkSourceFeedsIncludedBatteriesAndNeverReceivesTheirPower() {
        EnergyPolicy policy = new EnergyPolicy();
        FakeEndpoint network = new FakeEndpoint("network", EnergyEndpoint.Kind.BATTERY, 1000L, 1000L);
        EnergyInfo networkInfo = storageInfo("scc:network", "scc:network", "NetworkSource");
        DistributorEndpoint networkEntry = new DistributorEndpoint(
            "network:source",
            "network:source",
            "scc",
            network,
            networkInfo,
            false,
            0,
            true);
        FakeEndpoint battery = new FakeEndpoint("included-battery", EnergyEndpoint.Kind.BATTERY, 0L, 500L);
        battery.allowExtract = true;
        DistributorEndpoint batteryEntry = endpoint(
            "block:included-battery",
            "type:battery",
            battery,
            storageInfo("gregtech:MTEBasicBatteryBuffer", "gregtech:battery_buffer", "MTEBasicBatteryBuffer"),
            false);
        FakeEndpoint machine = new FakeEndpoint("included-machine", EnergyEndpoint.Kind.MACHINE, 0L, 500L);
        DistributorEndpoint machineEntry = endpoint(
            "block:included-machine",
            "type:machine",
            machine,
            machineInfo("mod:machine", "mod:machine", "mod.Machine", true),
            false);
        DistributorEngine engine = new DistributorEngine(policy);
        assertEquals(
            0L,
            engine.tick(Arrays.asList(networkEntry, batteryEntry, machineEntry), 0L),
            "with batteries off the battery entry is a source, not a consumer");
        assertEquals(1000L, network.stored);
        assertEquals(0L, battery.stored);
        assertEquals(0L, machine.stored);
        assertTrue(
            engine.views()
                .get(1)
                .source());
        assertFalse(
            engine.views()
                .get(1)
                .feed());

        engine.setIncludeBatteries(true);
        assertEquals(1000L, engine.tick(Arrays.asList(networkEntry, batteryEntry, machineEntry), 1000L));
        assertEquals(500L, battery.stored, "include batteries feeds the battery buffer");
        assertEquals(500L, machine.stored);
        assertEquals(0L, network.stored, "the network source paid for both");
        assertEquals(0, battery.extractActualCalls, "the fed battery is never drained in the same tick");
        assertFalse(
            engine.views()
                .get(0)
                .feed(),
            "the network source itself is never a target");
        assertTrue(
            engine.views()
                .get(0)
                .source());
        assertTrue(
            engine.views()
                .get(1)
                .feed());
        assertFalse(
            engine.views()
                .get(1)
                .source());
    }

    private static long calls(FakeEndpoint[] machines) {
        long total = 0L;
        for (FakeEndpoint each : machines) {
            total += each.readCalls + each.insertCalls;
        }
        return total;
    }
}
