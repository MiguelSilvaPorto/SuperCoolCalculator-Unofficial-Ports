package io.github.miguelsilvaporto.sccport.gear;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.item.EnumAction;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BladeAbilitiesTest {

    private UUID player;

    @BeforeEach
    void setUp() {
        player = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
        BladeAbilities.resetCooldowns(player);
    }

    @AfterEach
    void tearDown() {
        BladeAbilities.resetCooldowns(player);
        TimeStop.clear();
    }

    @Test
    void holdTwentyTicksIsTimeStopShorterIsSunFlashAndChimeOnCharge() {
        for (int held = 0; held < StellarGear.TIMESTOP_CHARGE; held++) {
            assertEquals(BladeAbilities.RELEASE_FLASH, BladeAbilities.releaseAction(held), "held " + held);
            assertFalse(BladeAbilities.chargeChime(held), "chime " + held);
        }
        assertEquals(BladeAbilities.RELEASE_TIMESTOP, BladeAbilities.releaseAction(20));
        assertEquals(BladeAbilities.RELEASE_TIMESTOP, BladeAbilities.releaseAction(21));
        assertEquals(BladeAbilities.RELEASE_TIMESTOP, BladeAbilities.releaseAction(100));
        assertTrue(BladeAbilities.chargeChime(20));
        assertFalse(BladeAbilities.chargeChime(21));
    }

    @Test
    void bladeUsesLongUseDurationAndBowLikeAction() {
        StellarBladeItem blade = new StellarBladeItem();
        ItemStack stack = new ItemStack(blade, 1, 5);
        assertEquals(72000, blade.getMaxItemUseDuration(stack));
        assertEquals(EnumAction.bow, blade.getItemUseAction(stack));
    }

    @Test
    void cooldownsBlockUntilTimePassesAndCreativeClampsLongOnes() {
        long now = 1000L;
        assertTrue(BladeAbilities.ready(player, BladeAbilities.FLASH, now));
        BladeAbilities.setCooldown(player, BladeAbilities.FLASH, now, StellarGear.CD_FLASH, false);
        assertFalse(BladeAbilities.ready(player, BladeAbilities.FLASH, now));
        assertFalse(BladeAbilities.ready(player, BladeAbilities.FLASH, now + 159L));
        assertTrue(BladeAbilities.ready(player, BladeAbilities.FLASH, now + 160L));
        assertEquals(8L, BladeAbilities.remainingSeconds(player, BladeAbilities.FLASH, now));
        assertEquals(1L, BladeAbilities.remainingSeconds(player, BladeAbilities.FLASH, now + 159L));
        assertEquals(0L, BladeAbilities.remainingSeconds(player, BladeAbilities.FLASH, now + 160L));
        assertTrue(BladeAbilities.ready(player, BladeAbilities.SICKLE, now));

        BladeAbilities.setCooldown(player, BladeAbilities.TIMESTOP, now, StellarGear.CD_TIMESTOP, true);
        assertFalse(BladeAbilities.ready(player, BladeAbilities.TIMESTOP, now + 39L));
        assertTrue(BladeAbilities.ready(player, BladeAbilities.TIMESTOP, now + 40L));
        BladeAbilities.setCooldown(player, BladeAbilities.SICKLE, now, StellarGear.CD_SICKLE, true);
        assertFalse(BladeAbilities.ready(player, BladeAbilities.SICKLE, now + 11L));
        assertTrue(BladeAbilities.ready(player, BladeAbilities.SICKLE, now + 12L));

        BladeAbilities.resetCooldowns(player);
        assertTrue(BladeAbilities.ready(player, BladeAbilities.TIMESTOP, now + 1L));
    }

    @Test
    void bladeHitSpendsHundredFeAndZeroesWhenItCannotPay() {
        ItemStack stack = new ItemStack(new StellarBladeItem(), 1, 0);
        StellarGear.setTier(stack, 0);
        StellarGear.setEnergy(stack, 150);
        assertTrue(StellarBladeItem.spendHit(stack, null));
        assertEquals(50, StellarGear.energy(stack));
        assertTrue(StellarBladeItem.spendHit(stack, null));
        assertEquals(0, StellarGear.energy(stack));
        assertFalse(StellarBladeItem.spendHit(stack, null));
        assertEquals(0, StellarGear.energy(stack));
        assertEquals(100, StellarGear.FE_HIT);
    }

    @Test
    void sickleDamageIncludesSharpnessAndBounceBonus() {
        StellarBladeItem blade = new StellarBladeItem();
        ItemStack stack = new ItemStack(blade, 1, 5);
        StellarGear.setTier(stack, 5);
        StellarGear.setEnergy(stack, StellarGear.CAPACITY[5]);
        assertEquals((float) (StellarGear.BLADE_DAMAGE[5] * 0.85D), BladeAbilities.sickleDamage(stack), 1.0E-4F);
        assertTrue(GearModules.install(stack, StellarModule.SHARPNESS));
        assertEquals(1, GearModules.level(stack, StellarModule.SHARPNESS));
        assertEquals(
            (float) ((StellarGear.BLADE_DAMAGE[5] + 2.5D) * 0.85D),
            BladeAbilities.sickleDamage(stack),
            1.0E-4F);
        assertEquals(10.0F, PlasmaSickleEntity.damageWithBounces(10.0F, 0), 1.0E-6F);
        assertEquals(11.5F, PlasmaSickleEntity.damageWithBounces(10.0F, 1), 1.0E-6F);
        assertEquals(17.5F, PlasmaSickleEntity.damageWithBounces(10.0F, 5), 1.0E-6F);
        assertEquals(14, PlasmaSickleEntity.LIFE);
        assertEquals(5, PlasmaSickleEntity.MAX_HITS);
        assertEquals(1.8D, PlasmaSickleEntity.SPEED, 0.0D);
    }

    @Test
    void gravityPullMatchesOriginalVectorAndClamp() {
        double[] pull = BladeAbilities.gravityPull(0.4D, 0.0D, 0.0D, 0.5D);
        assertEquals(0.41D, pull[0], 1.0E-9D);
        assertEquals(-0.4D, pull[1], 1.0E-9D);
        assertEquals(0.0D, pull[2], 0.0D);
        double[] down = BladeAbilities.gravityPull(0.0D, 0.0D, -2.0D, -0.7D);
        assertEquals(0.0D, down[0], 0.0D);
        assertEquals(-0.65D, down[2], 1.0E-9D);
        assertEquals(-1.1D, down[1], 1.0E-9D);
        double[] far = BladeAbilities.gravityPull(10.0D, 0.0D, 0.0D, 2.0D);
        assertEquals(1.1D, far[0], 1.0E-9D);
        assertEquals(-0.4D, far[1], 1.0E-9D);
        double[] tiny = BladeAbilities.gravityPull(0.0D, 0.05D, 0.0D, 0.0D);
        assertEquals(0.0D, tiny[0], 0.0D);
        assertEquals(-0.4D, tiny[1], 1.0E-9D);
        assertEquals(0.0D, tiny[2], 0.0D);
    }

    @Test
    void timeStopFreezesUntilExpiryAndOnlyLivingTargets() {
        EntityArrow arrow = new EntityArrow(null);
        TimeStop.freeze(arrow, 100L);
        assertTrue(TimeStop.frozen(arrow));
        assertEquals(1, TimeStop.activeCount());
        assertTrue(TimeStop.shouldFreeze(true, 99L, 100L));
        assertFalse(TimeStop.shouldFreeze(true, 100L, 100L));
        assertFalse(TimeStop.shouldFreeze(false, 0L, 100L));
        TimeStop.expire(arrow);
        assertFalse(TimeStop.frozen(arrow));
        assertEquals(0, TimeStop.activeCount());
    }

    @Test
    void nullAndClientRequestsAreRejected() {
        assertFalse(BladeAbilities.flash(null, null));
        assertFalse(BladeAbilities.timeStop(null, null));
        assertFalse(BladeAbilities.sickle(null, null, null));
        assertFalse(BladeAbilities.gravity(null, null, null));
        assertFalse(GearSwingMessage.handle(null));
        assertFalse(BladeAbilities.isFoe(null, null));
        assertFalse(BladeAbilities.isSickleTarget(null, null));
        assertFalse(BladeAbilities.isFoe(null, new EntityArrow(null)));
        assertFalse(GearActionMessage.apply(null, 0, 0));
    }
}
