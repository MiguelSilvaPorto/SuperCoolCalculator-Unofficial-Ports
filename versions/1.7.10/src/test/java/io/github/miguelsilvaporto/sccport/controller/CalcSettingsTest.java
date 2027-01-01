package io.github.miguelsilvaporto.sccport.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Properties;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.transfer.TransferTier;

class CalcSettingsTest {

    private static final String[] SUFFIXES = { "Basic", "RedDwarf", "YellowStar", "BlueGiant", "NeutronStar",
        "Singularity" };
    private static final String[] PREFIXES = { "calcTicksPerOperation", "calcParallelJobs", "calcEnergyPerTick",
        "calcRangeBonus" };

    private ControllerConfig previous;

    @BeforeEach
    void rememberGlobal() {
        previous = ControllerConfig.get();
    }

    @AfterEach
    void restoreGlobal() {
        ControllerConfig.setGlobal(previous == null ? new ControllerConfig() : previous);
    }

    @Test
    void allTwentyFourSettingsDefaultToBuiltInAndHaveOriginalRanges() {
        ControllerConfig config = new ControllerConfig();
        for (int tier = 0; tier < SUFFIXES.length; tier++) {
            assertEquals(-1L, config.calcTicksPerOperation(tier), "ticks " + tier);
            assertEquals(-1L, config.calcParallelJobs(tier), "parallel " + tier);
            assertEquals(-1L, config.calcEnergyPerTick(tier), "energy " + tier);
            assertEquals(-1L, config.calcRangeBonus(tier), "range " + tier);
            for (String prefix : PREFIXES) {
                String name = prefix + SUFFIXES[tier];
                assertEquals(name + " = -1", config.show(name), name);
            }
        }
        for (String name : new String[] { "calcTicksPerOperationBasic", "calcTicksPerOperationSingularity" }) {
            assertEquals("-1-72000", ControllerCommandLogic.range(name), name);
        }
        for (String name : new String[] { "calcParallelJobsBasic", "calcParallelJobsSingularity" }) {
            assertEquals("-1-4096", ControllerCommandLogic.range(name), name);
        }
        for (String name : new String[] { "calcEnergyPerTickBasic", "calcEnergyPerTickSingularity" }) {
            assertEquals("-1-9007199254740991", ControllerCommandLogic.range(name), name);
        }
        for (String name : new String[] { "calcRangeBonusBasic", "calcRangeBonusSingularity" }) {
            assertEquals("-1-1000000", ControllerCommandLogic.range(name), name);
        }
        for (String prefix : PREFIXES) {
            assertTrue(ControllerCommandLogic.isSetting(prefix + "Basic"), prefix);
            assertTrue(ControllerCommandLogic.isSetting(prefix + "Singularity"), prefix);
        }
    }

    @Test
    void applyAcceptsOriginalValuesAndRejectsOutOfRangeOnes() {
        ControllerConfig config = new ControllerConfig();
        assertTrue(config.apply("calcTicksPerOperationBasic", "7"));
        assertTrue(config.apply("calcParallelJobsRedDwarf", "3"));
        assertTrue(config.apply("calcEnergyPerTickYellowStar", "123456"));
        assertTrue(config.apply("calcRangeBonusBlueGiant", "9"));
        assertEquals(7L, config.calcTicksPerOperation(SccTier.BASIC));
        assertEquals(3L, config.calcParallelJobs(SccTier.RED_DWARF));
        assertEquals(123456L, config.calcEnergyPerTick(SccTier.YELLOW_STAR));
        assertEquals(9L, config.calcRangeBonus(SccTier.BLUE_GIANT));
        assertEquals("calcTicksPerOperationBasic = 7", config.show("calcTicksPerOperationBasic"));

        assertTrue(config.apply("calcTicksPerOperationBasic", "72000"));
        assertTrue(config.apply("calcParallelJobsRedDwarf", "4096"));
        assertTrue(config.apply("calcEnergyPerTickYellowStar", "9007199254740991"));
        assertTrue(config.apply("calcRangeBonusBlueGiant", "1000000"));
        assertFalse(config.apply("calcTicksPerOperationBasic", "-2"));
        assertFalse(config.apply("calcTicksPerOperationBasic", "72001"));
        assertFalse(config.apply("calcParallelJobsRedDwarf", "-2"));
        assertFalse(config.apply("calcParallelJobsRedDwarf", "4097"));
        assertFalse(config.apply("calcEnergyPerTickYellowStar", "-2"));
        assertFalse(config.apply("calcEnergyPerTickYellowStar", "9007199254740992"));
        assertFalse(config.apply("calcRangeBonusBlueGiant", "-2"));
        assertFalse(config.apply("calcRangeBonusBlueGiant", "1000001"));
        assertFalse(config.apply("calcTicksPerOperationBasic", "many"));
        assertEquals(72000L, config.calcTicksPerOperation(SccTier.BASIC));
        assertEquals(4096L, config.calcParallelJobs(SccTier.RED_DWARF));
        assertEquals(9007199254740991L, config.calcEnergyPerTick(SccTier.YELLOW_STAR));
        assertEquals(1000000L, config.calcRangeBonus(SccTier.BLUE_GIANT));
    }

    @Test
    void zeroAndMinusOneKeepTheirOriginalMeanings() {
        ControllerConfig config = new ControllerConfig();
        assertTrue(config.apply("calcTicksPerOperationBasic", "0"));
        assertTrue(config.apply("calcParallelJobsBasic", "0"));
        assertTrue(config.apply("calcEnergyPerTickBasic", "0"));
        assertTrue(config.apply("calcRangeBonusBasic", "0"));
        assertTrue(config.apply("calcTicksPerOperationRedDwarf", "-1"));
        assertTrue(config.apply("calcEnergyPerTickRedDwarf", "-1"));
        ControllerConfig.setGlobal(config);
        assertEquals(40, SccTier.BASIC.ticksPerOperation());
        assertEquals(1, SccTier.BASIC.parallelJobs());
        assertEquals(0L, SccTier.BASIC.energyPerTick());
        assertEquals(SccTier.UNLIMITED_ENERGY_RATE, SccTier.BASIC.energyRate());
        assertEquals(0, SccTier.BASIC.rangeBonus());
        assertEquals(20, SccTier.RED_DWARF.ticksPerOperation());
        assertEquals(8000L, SccTier.RED_DWARF.energyPerTick());
    }

    @Test
    void globalConfigChangesTiersTransfersAndControllerTiersAtOnce() {
        ControllerConfig config = new ControllerConfig();
        config.setCalcTicksPerOperation(SccTier.BASIC, 7);
        config.setCalcParallelJobs(SccTier.BASIC, 3);
        config.setCalcEnergyPerTick(SccTier.BASIC, 123);
        config.setCalcRangeBonus(SccTier.BASIC, 9);
        config.apply("calcEnergyPerTickRedDwarf", "0");
        ControllerConfig.setGlobal(config);

        assertEquals(7, SccTier.BASIC.ticksPerOperation());
        assertEquals(3, SccTier.BASIC.parallelJobs());
        assertEquals(123L, SccTier.BASIC.energyPerTick());
        assertEquals(123L, SccTier.BASIC.energyRate());
        assertEquals(9, SccTier.BASIC.rangeBonus());
        assertEquals(0L, SccTier.RED_DWARF.energyPerTick());
        assertEquals(SccTier.UNLIMITED_ENERGY_RATE, SccTier.RED_DWARF.energyRate());
        assertEquals(10, SccTier.YELLOW_STAR.ticksPerOperation(), "untouched tiers keep built-ins");

        assertEquals(7, TransferTier.BASIC.ticksPerOperation());
        assertEquals(3, TransferTier.BASIC.parallelJobs());
        assertEquals(123L, TransferTier.BASIC.energyPerTick());
        assertEquals(32 * 3, TransferTier.BASIC.itemsPerPass());
        assertEquals(TransferTier.UNLIMITED_ENERGY, TransferTier.RED_DWARF.energyPerTick());
        assertEquals(9, ControllerTier.BASIC.rangeBonus());

        ControllerConfig.setGlobal(new ControllerConfig());
        assertEquals(40, SccTier.BASIC.ticksPerOperation());
        assertEquals(1, SccTier.BASIC.parallelJobs());
        assertEquals(1000L, SccTier.BASIC.energyPerTick());
        assertEquals(0, SccTier.BASIC.rangeBonus());
        assertEquals(1000L, TransferTier.BASIC.energyPerTick());
        assertEquals(0, ControllerTier.BASIC.rangeBonus());
    }

    @Test
    void saveLoadAndCopyKeepEveryTierSetting() {
        ControllerConfig config = new ControllerConfig();
        for (int tier = 0; tier < SUFFIXES.length; tier++) {
            config.apply("calcTicksPerOperation" + SUFFIXES[tier], Long.toString(100 + tier));
            config.apply("calcParallelJobs" + SUFFIXES[tier], Long.toString(10 + tier));
            config.apply("calcEnergyPerTick" + SUFFIXES[tier], Long.toString(1000L + tier));
            config.apply("calcRangeBonus" + SUFFIXES[tier], Long.toString(20 + tier));
        }
        ControllerConfig copy = config.copy();
        for (int tier = 0; tier < SUFFIXES.length; tier++) {
            assertEquals(100L + tier, copy.calcTicksPerOperation(tier));
            assertEquals(10L + tier, copy.calcParallelJobs(tier));
            assertEquals(1000L + tier, copy.calcEnergyPerTick(tier));
            assertEquals(20L + tier, copy.calcRangeBonus(tier));
        }
        copy.apply("calcTicksPerOperationBasic", "555");
        assertEquals(100L, config.calcTicksPerOperation(SccTier.BASIC), "copy must be independent");

        Properties properties = new Properties();
        config.save(properties);
        ControllerConfig loaded = ControllerConfig.load(properties);
        for (int tier = 0; tier < SUFFIXES.length; tier++) {
            assertEquals(100L + tier, loaded.calcTicksPerOperation(tier));
            assertEquals(10L + tier, loaded.calcParallelJobs(tier));
            assertEquals(1000L + tier, loaded.calcEnergyPerTick(tier));
            assertEquals(20L + tier, loaded.calcRangeBonus(tier));
        }
    }

    @Test
    void commandChangesGlobalTiersImmediatelyForRunningMachines() {
        ControllerConfig config = new ControllerConfig();
        ControllerConfig.setGlobal(config);
        ControllerCommandLogic.Result result = ControllerCommandLogic
            .handle(config, new String[] { "calcTicksPerOperationBasic", "5" }, true);
        assertTrue(result.handled());
        assertTrue(result.ok());
        assertEquals("calcTicksPerOperationBasic = 5", result.message());
        assertEquals(5, SccTier.BASIC.ticksPerOperation());
        result = ControllerCommandLogic.handle(config, new String[] { "calcParallelJobsBasic", "6" }, true);
        assertTrue(result.ok());
        assertEquals(6, SccTier.BASIC.parallelJobs());
        assertEquals(6, TransferTier.BASIC.parallelJobs());
        result = ControllerCommandLogic.handle(config, new String[] { "calcEnergyPerTickBasic", "0" }, true);
        assertTrue(result.ok());
        assertEquals(SccTier.UNLIMITED_ENERGY_RATE, SccTier.BASIC.energyRate());
        result = ControllerCommandLogic.handle(config, new String[] { "calcRangeBonusBasic", "44" }, true);
        assertTrue(result.ok());
        assertEquals(44, ControllerTier.BASIC.rangeBonus());
        assertFalse(
            ControllerCommandLogic.handle(config, new String[] { "calcTicksPerOperationBasic", "0x10" }, true)
                .ok());
    }
}
