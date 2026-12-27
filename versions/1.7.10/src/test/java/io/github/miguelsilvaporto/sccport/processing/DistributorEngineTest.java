package io.github.miguelsilvaporto.sccport.processing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

        FakeEuMachine(long maxVoltage, long maxAmperage, long capacityEu, long storedEu) {
            this.maxVoltage = maxVoltage;
            this.maxAmperage = maxAmperage;
            this.capacityEu = capacityEu;
            this.storedEu = storedEu;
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
        public long injectEu(long voltage, long amperage) {
            injectCalls++;
            if (voltage <= 0L || amperage <= 0L || voltage > maxVoltage || amperage > maxAmperage) {
                exploded = true;
                throw new IllegalStateException("GT machine would explode: " + voltage + "V " + amperage + "A");
            }
            highestVoltage = Math.max(highestVoltage, voltage);
            highestAmperage = Math.max(highestAmperage, amperage);
            long offered = voltage * amperage;
            if (storedEu + offered > capacityEu) {
                exploded = true;
                throw new IllegalStateException("GT machine overfilled");
            }
            long accepted = Math.min(offered, capacityEu - storedEu);
            storedEu += accepted;
            return accepted;
        }
    }

    @Test
    void gregTechEuVoltageAndAmperageAreRespectedAndNeverExplode() {
        FakeEuMachine lv = new FakeEuMachine(32L, 1L, 10000L, 0L);
        FakeEuMachine mv = new FakeEuMachine(128L, 2L, 100000L, 0L);
        FakeEuMachine hv = new FakeEuMachine(512L, 4L, 1000000L, 0L);
        EuEnergyEndpoint lvEp = new EuEnergyEndpoint(lv, "gt:lv");
        EuEnergyEndpoint mvEp = new EuEnergyEndpoint(mv, "gt:mv");
        EuEnergyEndpoint hvEp = new EuEnergyEndpoint(hv, "gt:hv");

        EuStorageEndpoint buffer = new EuStorageEndpoint("gregtech:MTEBasicBatteryBuffer", 500000L, 1000000L, 128L, 4L);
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
        EnergyInfo mvInfo = EnergyInfo
            .builder(
                "gregtech:MTEBasicMachineWithRecipe",
                "gregtech:basicmachine",
                "gregtech.api.metatileentity.implementations.MTEBasicMachineWithRecipe")
            .receive(true)
            .extract(false)
            .build();
        EnergyInfo hvInfo = EnergyInfo
            .builder(
                "gregtech:MTEBasicMachineWithRecipe",
                "gregtech:basicmachine",
                "gregtech.api.metatileentity.implementations.MTEBasicMachineWithRecipe")
            .receive(true)
            .extract(false)
            .build();
        List<DistributorEndpoint> endpoints = Arrays.asList(
            new DistributorEndpoint("block:buffer", "type:battery_buffer", buffer, bufferInfo, false),
            new DistributorEndpoint("block:lv", "type:gt", lvEp, lvInfo, false),
            new DistributorEndpoint("block:mv", "type:gt", mvEp, mvInfo, false),
            new DistributorEndpoint("block:hv", "type:gt", hvEp, hvInfo, false));
        DistributorEngine engine = new DistributorEngine(new EnergyPolicy());
        long deliveredFe = engine.tick(endpoints, 1000L);
        assertEquals(1000L, deliveredFe, "4 FE = 1 EU; budget split exactly");
        assertFalse(lv.exploded || mv.exploded || hv.exploded);
        assertTrue(lv.highestVoltage <= 32L && lv.highestAmperage <= 1L, "LV caps 32V 1A");
        assertTrue(mv.highestVoltage <= 128L && mv.highestAmperage <= 2L, "MV caps 128V 2A");
        assertTrue(hv.highestVoltage <= 512L && hv.highestAmperage <= 4L, "HV caps 512V 4A");
        assertEquals(32L, lv.storedEu);
        assertEquals(128L, mv.storedEu);
        assertEquals(90L, hv.storedEu);
        assertEquals(250L, 500000L - buffer.storedEu(), "the battery buffer paid exactly 250 EU");

        // Even a huge budget never pushes more than one voltage*amperage packet per tick per machine.
        long before = buffer.storedEu();
        long huge = engine.tick(endpoints, 100000L);
        assertFalse(lv.exploded || mv.exploded || hv.exploded);
        assertEquals(
            128L * 4L,
            huge / EuEnergyEndpoint.FE_PER_EU,
            "battery buffer outputs at most 128V * 4A per tick and each machine is capped");
        assertTrue(before > buffer.storedEu());
        assertTrue(lv.storedEu <= lv.capacityEu);
        assertTrue(mv.storedEu <= mv.capacityEu);
        assertTrue(hv.storedEu <= hv.capacityEu);

        // Near full: only the remaining room is filled, never beyond capacity, never explodes.
        FakeEuMachine tinyRoom = new FakeEuMachine(32L, 1L, 100L, 90L);
        EuEnergyEndpoint tinyEp = new EuEnergyEndpoint(tinyRoom, "gt:tiny");
        EuStorageEndpoint bank = new EuStorageEndpoint(
            "gregtech:MTELapotronicSuperCapacitor",
            10000L,
            20000L,
            512L,
            4L);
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
        assertEquals(100L, tinyRoom.storedEu, "room of 10 EU is filled exactly and no more");
        assertEquals(40L, nearFull, "10 EU * 4 FE");
        assertEquals(10L, 10000L - bank.storedEu());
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
            long room = capacity - stored;
            long accepted = Math.min(room, v * a);
            if (accepted < 0L) {
                accepted = 0L;
            }
            stored += accepted;
            return accepted;
        }
    }

    @Test
    void reflectiveGregTechTileAdapterNeverExceedsVoltageOrAmperage() {
        FakeGtTile tile = new FakeGtTile(0L, 10000L, 128L, 2L);
        EuEnergyEndpoint endpoint = new EuEnergyEndpoint(
            new EuMachine.Reflective(tile, ForgeDirection.UP),
            "gt:real-shape");
        long accepted = endpoint.insert(100000L, false);
        assertFalse(tile.exploded);
        assertTrue(tile.lastVoltage <= 128L);
        assertTrue(tile.lastAmperage <= 2L);
        assertEquals(128L * 2L * 4L, accepted, "one MV 128V 2A packet = 256 EU = 1024 FE");
        assertEquals(256L, tile.stored);

        // Simulate must not change the tile.
        long simulated = endpoint.insert(1024L, true);
        assertTrue(simulated > 0L);
        assertEquals(256L, tile.stored);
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
}
