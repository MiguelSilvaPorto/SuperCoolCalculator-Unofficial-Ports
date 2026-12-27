package io.github.miguelsilvaporto.sccport.tier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TierValuesTest {

    @Test
    void tierLadderMatchesSuperCoolCalculator173() {
        assertTier(SccTier.BASIC, "basic", 40, 1, 1000L, 0, 0x8a95a8);
        assertTier(SccTier.RED_DWARF, "red_dwarf", 20, 2, 8000L, 16, 0xd2483a);
        assertTier(SccTier.YELLOW_STAR, "yellow_star", 10, 4, 64000L, 32, 0xf0be2c);
        assertTier(SccTier.BLUE_GIANT, "blue_giant", 5, 8, 512000L, 64, 0x3f7df2);
        assertTier(SccTier.NEUTRON_STAR, "neutron_star", 2, 16, 0L, 128, 0xd8eaf6);
        assertTier(SccTier.SINGULARITY, "singularity", 1, 64, 0L, 256, 0xffae58);
        assertEquals(6, SccTier.values().length);
        for (int i = 0; i < SccTier.values().length; i++) {
            SccTier tier = SccTier.values()[i];
            assertEquals(i / 5.0F, tier.step(), 0.0001F);
            if (i + 1 < SccTier.values().length) {
                assertSame(SccTier.values()[i + 1], tier.next());
            } else {
                assertNull(tier.next());
            }
        }
        assertTrue(SccTier.SINGULARITY.isSingularity());
        assertFalse(SccTier.NEUTRON_STAR.isSingularity());
    }

    private static void assertTier(SccTier tier, String id, int ticks, int parallel, long energy, int rangeBonus,
        int color) {
        assertEquals(id, tier.id());
        assertEquals(ticks, tier.ticksPerOperation());
        assertEquals(parallel, tier.parallelJobs());
        assertEquals(energy, tier.energyPerTick());
        assertEquals(rangeBonus, tier.rangeBonus());
        assertEquals(color, tier.color());
    }

    @Test
    void energyZeroMeansUnlimitedRate() {
        assertEquals(1000L, SccTier.BASIC.energyRate());
        assertEquals(8000L, SccTier.RED_DWARF.energyRate());
        assertEquals(64000L, SccTier.YELLOW_STAR.energyRate());
        assertEquals(512000L, SccTier.BLUE_GIANT.energyRate());
        assertEquals(0L, SccTier.NEUTRON_STAR.energyPerTick());
        assertEquals(SccTier.UNLIMITED_ENERGY_RATE, SccTier.NEUTRON_STAR.energyRate());
        assertEquals(0L, SccTier.SINGULARITY.energyPerTick());
        assertEquals(SccTier.UNLIMITED_ENERGY_RATE, SccTier.SINGULARITY.energyRate());
    }

    @Test
    void tierAliasesFromOldBalanceNamesResolve() {
        assertEquals(SccTier.BASIC, SccTier.byId("basic"));
        assertEquals(SccTier.RED_DWARF, SccTier.byId("iron"));
        assertEquals(SccTier.YELLOW_STAR, SccTier.byId("gold"));
        assertEquals(SccTier.BLUE_GIANT, SccTier.byId("diamond"));
        assertEquals(SccTier.NEUTRON_STAR, SccTier.byId("netherite"));
        assertEquals(SccTier.SINGULARITY, SccTier.byId("infinite"));
        assertEquals(SccTier.SINGULARITY, SccTier.byId("allthemodium"));
        assertEquals(SccTier.SINGULARITY, SccTier.byId("vibranium"));
        assertEquals(SccTier.SINGULARITY, SccTier.byId("unobtainium"));
        assertEquals(SccTier.BLUE_GIANT, SccTier.byId("BLUE_GIANT"));
        assertNull(SccTier.byId("unknown"));
        assertNull(SccTier.byId(""));
        assertNull(SccTier.byId(null));
    }

    @Test
    void storageTiersMatchBuiltInValues() {
        long[][] expected = { { 4000L, 4, 4000, 1000000L, 64000L, 40000L, 5000L },
            { 16000L, 6, 8000, 4000000L, 256000L, 160000L, 20000L },
            { 64000L, 8, 16000, 16000000L, 1000000L, 640000L, 80000L },
            { 256000L, 10, 32000, 64000000L, 4000000L, 2560000L, 320000L },
            { 1000000L, 12, 64000, 256000000L, 16000000L, 10240000L, 1280000L }, { -1L, -1, -1, -1L, -1L, -1L, -1L } };
        for (int i = 0; i < expected.length; i++) {
            StorageTier tier = StorageTier.values()[i];
            long[] row = expected[i];
            assertEquals(SccTier.values()[i], tier.tier());
            assertEquals(row[0], tier.items());
            assertEquals((int) row[1], tier.tanks());
            assertEquals((int) row[2], tier.perTank());
            assertEquals(row[3], tier.energy());
            assertEquals(row[4], tier.perChemicalTank());
            assertEquals(row[5], tier.source());
            assertEquals(row[6], tier.souls());
        }
        assertEquals("storage", StorageTier.BASIC.blockName("storage"));
        assertEquals("storage_red_dwarf", StorageTier.RED_DWARF.blockName("storage"));
        assertEquals("storage_singularity", StorageTier.SINGULARITY.blockName("storage"));
        assertSame(StorageTier.YELLOW_STAR, StorageTier.matching(SccTier.YELLOW_STAR));
        assertNull(StorageTier.matching(null));

        assertEquals(4000L, StorageTier.BASIC.total(StorageTier.Kind.ITEM));
        assertEquals(16000L, StorageTier.BASIC.total(StorageTier.Kind.FLUID));
        assertEquals(256000L, StorageTier.BASIC.total(StorageTier.Kind.CHEMICAL));
        assertEquals(1000000L, StorageTier.BASIC.total(StorageTier.Kind.ENERGY));
        assertEquals(40000L, StorageTier.BASIC.total(StorageTier.Kind.SOURCE));
        assertEquals(5000L, StorageTier.BASIC.total(StorageTier.Kind.SOUL));
        for (StorageTier.Kind kind : StorageTier.Kind.values()) {
            assertTrue(StorageTier.SINGULARITY.unlimited(kind));
            assertEquals(StorageTier.UNLIMITED, StorageTier.SINGULARITY.total(kind));
            assertFalse(StorageTier.BASIC.unlimited(kind));
        }
    }

    @Test
    void breakingGradesMatchBuiltInValues() {
        int[][] expected = { { 1, 0, 40 }, { 1, 1, 20 }, { 1, 2, 10 }, { 4, 3, 10 }, { 8, 5, 10 }, { 16, 7, 10 } };
        for (int i = 0; i < expected.length; i++) {
            BreakingGrade grade = BreakingGrade.values()[i];
            assertEquals(expected[i][0], grade.blocks());
            assertEquals(expected[i][1], grade.bonusFortune());
            assertEquals(expected[i][2], grade.ticksPerOperation());
            assertEquals(SccTier.values()[i], grade.tier());
            assertEquals(SccTier.values()[i].color(), grade.color());
            assertEquals(grade, BreakingGrade.of(SccTier.values()[i]));
        }
        assertEquals("breaking_calculator", BreakingGrade.BASIC.blockName());
        assertEquals("breaking_calculator_blue_giant", BreakingGrade.BLUE_GIANT.blockName());
        assertEquals(0.5D, BreakingGrade.BASIC.blocksPerSecond(), 0.0001D);
        assertEquals(8.0D, BreakingGrade.BLUE_GIANT.blocksPerSecond(), 0.0001D);
        assertEquals(32.0D, BreakingGrade.SINGULARITY.blocksPerSecond(), 0.0001D);
        assertNull(BreakingGrade.of(null));
    }

    @Test
    void networkUpgradeConstantsMatchOriginalRules() {
        assertEquals(32, NetworkUpgradeItem.BASE_ANTENNA_RANGE);
        assertEquals(32, NetworkUpgradeItem.RANGE_PER_UPGRADE);
        assertEquals(8, NetworkUpgradeItem.MAX_RANGE_UPGRADES);
        assertEquals(16, NetworkUpgradeItem.BASE_DISTRIBUTOR_RANGE);
        assertEquals(256, NetworkUpgradeItem.MAX_DISTRIBUTOR_RANGE);

        assertEquals(32, NetworkUpgradeItem.antennaRange(0));
        assertEquals(64, NetworkUpgradeItem.antennaRange(1));
        assertEquals(288, NetworkUpgradeItem.antennaRange(8));
        assertEquals(288, NetworkUpgradeItem.antennaRange(9));
        assertEquals(32, NetworkUpgradeItem.antennaRange(-1));
        assertEquals(16, NetworkUpgradeItem.distributorRange(0));
        assertEquals(32, NetworkUpgradeItem.distributorRange(1));
        assertEquals(256, NetworkUpgradeItem.distributorRange(8));
        assertEquals(256, NetworkUpgradeItem.distributorRange(99));

        assertEquals(64, NetworkUpgradeItem.Kind.RANGE.maxStackSize());
        assertEquals(1, NetworkUpgradeItem.Kind.INFINITE.maxStackSize());
        assertEquals(1, NetworkUpgradeItem.Kind.DIMENSIONAL.maxStackSize());
        assertEquals(4, NetworkUpgradeItem.Kind.RANGE.powerFePerTick());
        assertEquals(40, NetworkUpgradeItem.Kind.INFINITE.powerFePerTick());
        assertEquals(96, NetworkUpgradeItem.Kind.DIMENSIONAL.powerFePerTick());
        assertEquals(-1, NetworkUpgradeItem.Kind.INFINITE.reachSpecial());
        assertEquals(-2, NetworkUpgradeItem.Kind.DIMENSIONAL.reachSpecial());
        assertNotNull(TierItems.RANGE_UPGRADE.kind());
    }
}
