package io.github.miguelsilvaporto.sccport.sky;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.tier.SccTier;

class LensUpgradePlanTest {

    @Test
    void readyWhenLensInStock() {
        List<SccTier> targets = new ArrayList<SccTier>();
        targets.add(SccTier.YELLOW_STAR);
        Map<SccTier, Integer> stock = new HashMap<SccTier, Integer>();
        stock.put(SccTier.YELLOW_STAR, 1);
        List<LensUpgradePlan.Target> result = LensUpgradePlan
            .evaluate(SccTier.RED_DWARF, targets, LensUpgradePlan.ofMap(stock), null);
        assertEquals(1, result.size());
        assertEquals(LensUpgradePlan.State.READY, result.get(0).state);
    }

    @Test
    void missingWhenLensNotInStock() {
        List<SccTier> targets = new ArrayList<SccTier>();
        targets.add(SccTier.YELLOW_STAR);
        List<LensUpgradePlan.Target> result = LensUpgradePlan
            .evaluate(SccTier.RED_DWARF, targets, LensUpgradePlan.ofMap(new HashMap<SccTier, Integer>()), null);
        assertEquals(1, result.size());
        assertEquals(LensUpgradePlan.State.MISSING, result.get(0).state);
    }

    @Test
    void orderedWhenOnOrder() {
        List<SccTier> targets = new ArrayList<SccTier>();
        targets.add(SccTier.YELLOW_STAR);
        List<LensUpgradePlan.Target> result = LensUpgradePlan.evaluate(
            SccTier.RED_DWARF,
            targets,
            LensUpgradePlan.ofMap(new HashMap<SccTier, Integer>()),
            SccTier.YELLOW_STAR);
        assertEquals(1, result.size());
        assertEquals(LensUpgradePlan.State.ORDERED, result.get(0).state);
    }

    @Test
    void noTargetsForTopTier() {
        List<SccTier> targets = new ArrayList<SccTier>();
        List<LensUpgradePlan.Target> result = LensUpgradePlan
            .evaluate(SccTier.SINGULARITY, targets, LensUpgradePlan.ofMap(new HashMap<SccTier, Integer>()), null);
        assertTrue(result.isEmpty());
    }
}
