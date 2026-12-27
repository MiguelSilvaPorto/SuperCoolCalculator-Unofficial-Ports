package io.github.miguelsilvaporto.sccport.gear;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The low-charge warning fires once per threshold and re-arms only above 25 %. */
class GearChargeWarningTest {

    @Test
    void ratioUsesEnergyOverCapacityAndClamps() {
        assertEquals(0.0F, GearChargeRules.ratio(0, 0), 1.0E-6F);
        assertEquals(0.5F, GearChargeRules.ratio(500, 1000), 1.0E-6F);
        assertEquals(1.0F, GearChargeRules.ratio(2000, 1000), 1.0E-6F);
        assertEquals(0.0F, GearChargeRules.ratio(-5, 1000), 1.0E-6F);
    }

    @Test
    void thresholdsAreStrictlyBelowTenPercentAndResetAtTwentyFivePercent() {
        assertTrue(GearChargeRules.shouldWarn(0.0999F));
        assertFalse(GearChargeRules.shouldWarn(0.1F));
        assertFalse(GearChargeRules.shouldWarn(0.2F));
        assertFalse(GearChargeRules.shouldReset(0.2499F));
        assertTrue(GearChargeRules.shouldReset(0.25F));
    }

    @Test
    void warningComesOncePerThresholdAndRearmsAfterReset() {
        GearChargeRules rules = new GearChargeRules();
        String key = GearChargeRules.key("mainhand", "scc_unofficial:stellar_drill");
        assertTrue(rules.update(key, 0.05F), "first drop below 10 % warns");
        assertFalse(rules.update(key, 0.04F), "staying below 10 % does not warn again");
        assertFalse(rules.update(key, 0.09F), "still warned");
        assertFalse(rules.update(key, 0.15F), "between 10 % and 25 % keeps the warning state");
        assertFalse(rules.update(key, 0.05F), "no second warning before reaching 25 %");
        assertFalse(rules.update(key, 0.24F), "24 % is not enough to reset");
        assertFalse(rules.update(key, 0.25F), "reaching 25 % resets silently");
        assertTrue(rules.update(key, 0.09F), "dropping below 10 % again warns once");
        assertFalse(rules.update(key, 0.02F));

        String otherSlot = GearChargeRules.key("chest", "scc_unofficial:stellar_drill");
        assertTrue(rules.update(otherSlot, 0.01F), "each slot and item warns independently");
        String sword = GearChargeRules.key("mainhand", "scc_unofficial:stellar_blade");
        assertTrue(rules.update(sword, 0.01F), "a different item in the same slot warns independently");

        rules.clear();
        assertFalse(rules.isWarned(key));
        assertTrue(rules.update(key, 0.01F), "clear re-arms every key");
    }
}
