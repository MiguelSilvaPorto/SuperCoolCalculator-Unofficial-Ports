package io.github.miguelsilvaporto.sccport.gear;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.entity.projectile.EntityArrow;

import org.junit.jupiter.api.Test;

class EventHorizonTest {

    @Test
    void hostileOwnerRulesMatchOriginal() {
        assertFalse(EventHorizon.hostile(true, false, false, true), "own projectile");
        assertFalse(EventHorizon.hostile(false, true, false, true), "own pet");
        assertFalse(EventHorizon.hostile(false, false, true, true), "same team");
        assertTrue(EventHorizon.hostile(false, false, false, false), "ownerless projectile");
        assertTrue(EventHorizon.hostile(false, false, false, true), "other owner");
        assertTrue(EventHorizon.hostile(false, false, true, false), "no owner ignores team flag");
    }

    @Test
    void approachingRequiresMotionAndIncomingDirection() {
        assertFalse(EventHorizon.approaching(0, 0, 0, 0, 0, 0, 1, 0, 0), "still");
        assertFalse(EventHorizon.approaching(0, 0, 0, 0.05D, 0, 0, 1, 0, 0), "too slow");
        assertTrue(EventHorizon.approaching(0, 0, 0, 1, 0, 0, 5, 0, 0), "heading to player");
        assertFalse(EventHorizon.approaching(0, 0, 0, -1, 0, 0, 5, 0, 0), "moving away");
        assertFalse(EventHorizon.approaching(0, 0, 0, 0, 1, 0, 5, 0, 0), "parallel");
        assertTrue(EventHorizon.approaching(10, 0, 0, -0.5D, 0.2D, 0, 0, 1, 0), "diagonal approach");
    }

    @Test
    void projectileHelpersRecogniseArrowsAndOwnerlessProjectiles() {
        EntityArrow arrow = new EntityArrow(null);
        assertTrue(ExoEvents.isProjectile(arrow));
        assertFalse(ExoEvents.isProjectile(null));
        assertNull(ExoEvents.projectileOwner(arrow));
        assertFalse(ExoEvents.hostileShot(null, arrow));
        assertFalse(ExoEvents.hostileShot(null, null));
        EntityArrow other = new EntityArrow(null);
        arrow.shootingEntity = other;
        assertSame(other, ExoEvents.projectileOwner(arrow));
        assertFalse(ExoEvents.hostileShot(null, arrow));
        assertEquals(500, StellarGear.FE_HORIZON);
        assertEquals(5.0D, StellarGear.HORIZON_RANGE, 0.0D);
    }
}
