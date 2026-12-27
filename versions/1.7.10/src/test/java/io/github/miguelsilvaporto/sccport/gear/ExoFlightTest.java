package io.github.miguelsilvaporto.sccport.gear;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ExoFlightTest {

    @Test
    void flightNeedsFullSetActiveEffectAndFiftyFe() {
        assertFalse(ExoFlight.canFly(false, true, true));
        assertFalse(ExoFlight.canFly(true, false, true));
        assertFalse(ExoFlight.canFly(true, true, false));
        assertTrue(ExoFlight.canFly(true, true, true));
        assertEquals(50, StellarGear.FE_FLIGHT);
        assertEquals("scc_exo_flight", ExoEvents.TAG_FLIGHT);
    }

    @Test
    void grantsOnlyWhenNobodyElseGaveFlightAndRemembersIt() {
        ExoFlight.Plan grant = ExoFlight.plan(true, false, false, false, false);
        assertTrue(grant.grantAbility);
        assertTrue(grant.setFlag);
        assertFalse(grant.clearFlag);
        assertFalse(grant.revokeAbility);
        assertFalse(grant.charge);

        ExoFlight.Plan keep = ExoFlight.plan(true, false, true, true, true);
        assertFalse(keep.grantAbility);
        assertTrue(keep.setFlag);
        assertFalse(keep.clearFlag);
        assertFalse(keep.revokeAbility);
        assertTrue(keep.charge);

        ExoFlight.Plan reGrant = ExoFlight.plan(true, false, false, false, true);
        assertTrue(reGrant.grantAbility);
        assertTrue(reGrant.setFlag);
    }

    @Test
    void neverTakesFlightFromCreativeOrAnotherMod() {
        ExoFlight.Plan foreign = ExoFlight.plan(false, false, true, true, false);
        assertFalse(foreign.revokeAbility);
        assertFalse(foreign.clearFlag);
        assertFalse(foreign.charge);

        ExoFlight.Plan foreignFlying = ExoFlight.plan(false, true, true, true, false);
        assertFalse(foreignFlying.revokeAbility);
        assertFalse(foreignFlying.clearFlag);

        ExoFlight.Plan fromUs = ExoFlight.plan(false, false, true, true, true);
        assertTrue(fromUs.clearFlag);
        assertTrue(fromUs.revokeAbility);
        assertFalse(fromUs.charge);

        ExoFlight.Plan creativeAfterUs = ExoFlight.plan(false, true, true, true, true);
        assertTrue(creativeAfterUs.clearFlag);
        assertFalse(creativeAfterUs.revokeAbility);
    }

    @Test
    void externalFlightIsNotClaimedEvenWhenTheSuitCouldFly() {
        ExoFlight.Plan external = ExoFlight.plan(true, false, true, false, false);
        assertFalse(external.grantAbility);
        assertFalse(external.setFlag);
        assertFalse(external.clearFlag);
        assertFalse(external.revokeAbility);
        assertFalse(external.charge);
    }
}
