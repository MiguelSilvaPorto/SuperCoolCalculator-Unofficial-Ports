package io.github.miguelsilvaporto.sccport.wireless;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

class WirelessRangeTest {

    @Test
    void baseRangeAndEveryUpgradeMatchTheOriginal() {
        WirelessRange range = new WirelessRange();
        assertEquals(32, range.range());
        assertEquals(0, range.rangeUpgrades());
        assertEquals(200, range.powerCostHundredths());
        assertEquals(0, range.reachCostHundredths());
        for (int i = 1; i <= WirelessRange.MAX_RANGE_UPGRADES; i++) {
            assertTrue(range.addRangeUpgrade());
            assertEquals(32 + i * 32, range.range());
            assertEquals(i * 400, range.reachCostHundredths());
            assertEquals(200 + i * 400, range.powerCostHundredths());
        }
        assertFalse(range.addRangeUpgrade());
        assertEquals(8, range.rangeUpgrades());
        assertEquals(WirelessRange.MAX_RANGE_UPGRADES, range.rangeUpgrades());
        assertEquals(8, range.takeRangeUpgrades());
        assertEquals(0, range.rangeUpgrades());
        assertEquals(0, range.takeRangeUpgrades());
    }

    @Test
    void infiniteAndDimensionalAreOneShotAndOverrideCost() {
        WirelessRange range = new WirelessRange();
        assertTrue(range.addInfiniteUpgrade());
        assertFalse(range.addInfiniteUpgrade());
        assertTrue(range.infinite());
        assertEquals(WirelessRange.REACH_INFINITE, range.reachCostHundredths());
        assertEquals(200 + 4000, range.powerCostHundredths());
        assertTrue(range.addDimensionalUpgrade());
        assertFalse(range.addDimensionalUpgrade());
        assertTrue(range.dimensional());
        assertEquals(WirelessRange.REACH_DIMENSIONAL, range.reachCostHundredths());
        assertEquals(200 + 9600, range.powerCostHundredths());
        assertTrue(range.takeDimensionalUpgrade());
        assertFalse(range.takeDimensionalUpgrade());
        assertEquals(WirelessRange.REACH_INFINITE, range.reachCostHundredths());
        assertTrue(range.takeInfiniteUpgrade());
        assertFalse(range.takeInfiniteUpgrade());
        assertEquals(200, range.powerCostHundredths());
    }

    @Test
    void reachesRespectsRadiusDimensionInfiniteAndDimensional() {
        WirelessRange range = new WirelessRange();
        assertTrue(range.reaches(0, 0.5, 64.5, 0.5, 0, 32.5, 64.5, 0.5), "exactly 32 blocks is in range");
        assertFalse(range.reaches(0, 0.5, 64.5, 0.5, 0, 32.6, 64.5, 0.5), "past 32 blocks is out");
        assertFalse(range.reaches(0, 0.5, 64.5, 0.5, 1, 0.5, 64.5, 0.5), "other dimension without upgrade");
        assertFalse(range.reaches(0, 0.5, 64.5, 0.5, 0, 0.5, 100.5, 0.5), "3D distance");

        assertTrue(range.addInfiniteUpgrade());
        assertTrue(range.reaches(0, 0.5, 64.5, 0.5, 0, 5000.5, -3000.5, 1200.5));
        assertFalse(range.reaches(0, 0.5, 64.5, 0.5, -1, 0.5, 64.5, 0.5), "infinite stays in its dimension");

        assertTrue(range.addDimensionalUpgrade());
        assertTrue(range.reaches(0, 0.5, 64.5, 0.5, -1, 5000.5, -3000.5, 1200.5));
        assertTrue(range.reaches(7, 0, 0, 0, 42, 99999, -99999, 99999));
    }

    @Test
    void nbtUsesTheOriginalKeysAndClampsInvalidUpgradeCounts() {
        WirelessRange range = new WirelessRange();
        range.addRangeUpgrade();
        range.addInfiniteUpgrade();
        range.addDimensionalUpgrade();
        NBTTagCompound tag = new NBTTagCompound();
        range.writeToNBT(tag);
        assertEquals(1, tag.getInteger("range"));
        assertTrue(tag.getBoolean("infinite"));
        assertTrue(tag.getBoolean("dimensional"));

        WirelessRange loaded = new WirelessRange();
        loaded.readFromNBT(tag);
        assertEquals(1, loaded.rangeUpgrades());
        assertTrue(loaded.infinite());
        assertTrue(loaded.dimensional());

        NBTTagCompound absurd = new NBTTagCompound();
        absurd.setInteger("range", 99);
        loaded.readFromNBT(absurd);
        assertEquals(8, loaded.rangeUpgrades());
        assertFalse(loaded.infinite());
        assertFalse(loaded.dimensional());
        absurd.setInteger("range", -5);
        loaded.readFromNBT(absurd);
        assertEquals(0, loaded.rangeUpgrades());
    }
}
