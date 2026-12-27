package io.github.miguelsilvaporto.sccport.gear;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

class WaterWalkTest {

    @Test
    void standingOnWaterSurfaceStopsFallingSnapsAndCountsAsGround() {
        WaterWalk.Step step = WaterWalk.step(true, false, false, false, false, true, false, -0.4D, 63.8D, 64.0D);
        assertTrue(step.standing);
        assertTrue(step.onGround);
        assertTrue(step.snap);
        assertEquals(64.0D, step.snapY, 0.0D);
        assertEquals(0.0D, step.motionY, 0.0D);
        assertTrue(step.clearFall);

        WaterWalk.Step far = WaterWalk.step(true, false, false, false, false, true, false, -0.4D, 63.5D, 64.0D);
        assertTrue(far.standing);
        assertTrue(far.onGround);
        assertFalse(far.snap);
        assertEquals(0.0D, far.motionY, 0.0D);
        assertTrue(far.clearFall);

        WaterWalk.Step rising = WaterWalk.step(true, false, false, false, false, true, false, 0.2D, 64.0D, 64.0D);
        assertTrue(rising.standing);
        assertEquals(0.2D, rising.motionY, 0.0D);
    }

    @Test
    void submergedPlayerIsPushedUpButNotCountedAsStandingForUpkeep() {
        WaterWalk.Step bob = WaterWalk.step(true, false, false, false, false, false, true, -0.1D, 63.0D, 64.0D);
        assertFalse(bob.standing);
        assertFalse(bob.onGround);
        assertTrue(bob.snap == false);
        assertEquals(0.12D, bob.motionY, 0.0D);
        assertTrue(bob.clearFall);

        WaterWalk.Step fast = WaterWalk.step(true, false, false, false, false, false, true, 0.2D, 63.0D, 64.0D);
        assertFalse(fast.standing);
        assertEquals(0.2D, fast.motionY, 0.0D);
        assertFalse(fast.clearFall);

        WaterWalk.Step both = WaterWalk.step(true, false, false, false, false, true, true, -0.1D, 63.0D, 64.0D);
        assertFalse(both.standing, "above water wins over surface when both are true");
        assertEquals(0.12D, both.motionY, 0.0D);
    }

    @Test
    void sneakingFlyingRidingEyeInWaterOrNoModuleDisablesWaterWalk() {
        WaterWalk.Step noModule = WaterWalk.step(false, false, false, false, false, true, false, -0.5D, 63.8D, 64.0D);
        WaterWalk.Step sneaking = WaterWalk.step(true, true, false, false, false, true, false, -0.5D, 63.8D, 64.0D);
        WaterWalk.Step flying = WaterWalk.step(true, false, true, false, false, true, false, -0.5D, 63.8D, 64.0D);
        WaterWalk.Step riding = WaterWalk.step(true, false, false, true, false, true, false, -0.5D, 63.8D, 64.0D);
        WaterWalk.Step eye = WaterWalk.step(true, false, false, false, true, true, false, -0.5D, 63.8D, 64.0D);
        WaterWalk.Step[] disabled = { noModule, sneaking, flying, riding, eye };
        for (WaterWalk.Step step : disabled) {
            assertFalse(step.standing);
            assertFalse(step.onGround);
            assertFalse(step.snap);
            assertEquals(-0.5D, step.motionY, 0.0D);
            assertFalse(step.clearFall);
        }
    }

    @Test
    void upkeepIsFortyFeOncePerSecondOnServerOnly() {
        assertTrue(WaterWalk.payTick(true, false, 20));
        assertTrue(WaterWalk.payTick(true, false, 40));
        assertFalse(WaterWalk.payTick(true, false, 21));
        assertFalse(WaterWalk.payTick(true, true, 20));
        assertFalse(WaterWalk.payTick(false, false, 20));
        assertEquals(40, ModuleInfo.cost(StellarModule.WATER_WALK, 1));
        assertEquals(ModuleInfo.CostKind.WATER, ModuleInfo.costKind(StellarModule.WATER_WALK));
        assertEquals(2, GearModules.FE_WATER_WALK);

        StellarExoItem boots = new StellarExoItem(GearEffect.Kind.EXO_BOOTS);
        ItemStack stack = new ItemStack(boots, 1, 2);
        StellarGear.setTier(stack, 2);
        StellarGear.setEnergy(stack, StellarGear.CAPACITY[2]);
        assertTrue(GearModules.install(stack, StellarModule.WATER_WALK));
        assertEquals(1, GearModules.level(stack, StellarModule.WATER_WALK));
        assertFalse(GearModules.fits(stack, StellarModule.LIGHT));
    }
}
