package io.github.miguelsilvaporto.sccport.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.facade.FacadePositions;
import io.github.miguelsilvaporto.sccport.parts.ItemWrench;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakePlayer;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakeWorld;

class FacadeXrayTest {

    @Test
    void onlyAHeldWrenchHidesTheFacadeAndOnlyForItsHolder() {
        ItemWrench wrench = new ItemWrench();
        Item other = new Item();
        assertTrue(FacadeXray.hidesFacade(new ItemStack(wrench)));
        assertFalse(FacadeXray.hidesFacade(new ItemStack(other)));
        assertFalse(FacadeXray.hidesFacade((ItemStack) null));
        assertFalse(FacadeXray.hidesFacade((FakePlayer) null));

        FakeWorld world = FakeWorld.create();
        FakePlayer holder = FakePlayer.create(world, "Holder", "00000000-0000-0000-0000-000000000031", false);
        holder.inventory.mainInventory[0] = new ItemStack(wrench);
        holder.inventory.currentItem = 0;
        assertTrue(FacadeXray.hidesFacade(holder));

        FakePlayer observer = FakePlayer.create(world, "Observer", "00000000-0000-0000-0000-000000000032", false);
        observer.inventory.mainInventory[0] = new ItemStack(other);
        observer.inventory.currentItem = 0;
        assertFalse(FacadeXray.hidesFacade(observer), "another player's wrench must not change this player's view");
    }

    @Test
    void positionsAreMarkedForRedrawOnlyWhenTheHeldItemStateChanges() {
        List<Long> positions = Arrays.asList(Long.valueOf(1L), Long.valueOf(2L));
        assertTrue(
            FacadeXray.positionsToRedraw(false, false, positions)
                .isEmpty());
        assertTrue(
            FacadeXray.positionsToRedraw(true, true, positions)
                .isEmpty());
        assertEquals(positions, FacadeXray.positionsToRedraw(true, false, positions));
        assertEquals(positions, FacadeXray.positionsToRedraw(false, true, positions));
        assertTrue(
            FacadeXray.positionsToRedraw(true, false, Collections.<Long>emptyList())
                .isEmpty());
        assertTrue(
            FacadeXray.positionsToRedraw(true, false, null)
                .isEmpty());
    }

    @Test
    void facadePositionsRoundTripAndClear() {
        FacadePositions.clear();
        FacadePositions.set(-3000000, 255, 1234567, true);
        FacadePositions.set(15, 64, -2, true);
        List<Long> snapshot = FacadePositions.snapshot();
        assertEquals(2, snapshot.size());
        boolean found = false;
        for (Long key : snapshot) {
            long value = key.longValue();
            if (FacadePositions.x(value) == 15 && FacadePositions.y(value) == 64 && FacadePositions.z(value) == -2) {
                found = true;
            }
        }
        assertTrue(found, "coordinates must survive packing");
        FacadePositions.set(15, 64, -2, false);
        assertEquals(
            1,
            FacadePositions.snapshot()
                .size());
        FacadePositions.clear();
        assertTrue(
            FacadePositions.snapshot()
                .isEmpty());
    }
}
