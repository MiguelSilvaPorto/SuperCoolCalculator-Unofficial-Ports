package io.github.miguelsilvaporto.sccport.tier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;

import org.junit.jupiter.api.Test;

class MachineTierPlanTest {

    @Test
    void readyWhenStockHasAllStones() {
        SccTier now = SccTier.BASIC;
        List<SccTier> targets = new ArrayList<SccTier>();
        targets.add(SccTier.RED_DWARF);
        Item stone = TierUpgrades.stepStone(SccTier.BASIC);
        assertNotNull(stone);
        Map<Item, Integer> stock = new HashMap<Item, Integer>();
        stock.put(stone, 1);
        List<MachineTierPlan.Target> result = MachineTierPlan.evaluate(
            now, targets, 1, MachineTierPlan.ofMap(stock), null);
        assertEquals(1, result.size());
        assertEquals(MachineTierPlan.State.READY, result.get(0).state);
        assertEquals(SccTier.RED_DWARF, result.get(0).tier);
    }

    @Test
    void missingWhenStockLacksStone() {
        SccTier now = SccTier.BASIC;
        List<SccTier> targets = new ArrayList<SccTier>();
        targets.add(SccTier.RED_DWARF);
        Item stone = TierUpgrades.stepStone(SccTier.BASIC);
        Map<Item, Integer> stock = new HashMap<Item, Integer>();
        List<MachineTierPlan.Target> result = MachineTierPlan.evaluate(
            now, targets, 1, MachineTierPlan.ofMap(stock), null);
        assertEquals(1, result.size());
        assertEquals(MachineTierPlan.State.MISSING, result.get(0).state);
    }

    @Test
    void orderedWhenTierOnOrder() {
        SccTier now = SccTier.BASIC;
        List<SccTier> targets = new ArrayList<SccTier>();
        targets.add(SccTier.RED_DWARF);
        Item stone = TierUpgrades.stepStone(SccTier.BASIC);
        Map<Item, Integer> stock = new HashMap<Item, Integer>();
        List<MachineTierPlan.Target> result = MachineTierPlan.evaluate(
            now, targets, 1, MachineTierPlan.ofMap(stock), SccTier.RED_DWARF);
        assertEquals(1, result.size());
        assertEquals(MachineTierPlan.State.ORDERED, result.get(0).state);
    }

    @Test
    void noTargetsForTopTier() {
        List<SccTier> targets = new ArrayList<SccTier>();
        List<MachineTierPlan.Target> result = MachineTierPlan.evaluate(
            SccTier.SINGULARITY, targets, 1, MachineTierPlan.ofMap(new HashMap<Item, Integer>()), null);
        assertTrue(result.isEmpty());
    }
}
