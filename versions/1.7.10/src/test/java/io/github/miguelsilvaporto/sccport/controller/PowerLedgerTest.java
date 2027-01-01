/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Load shedding: shortage order and recovery, as the original.
 */
package io.github.miguelsilvaporto.sccport.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

/** The ledger sheds groups in order and brings them back without jumping. */
class PowerLedgerTest {

    @Test
    void shortageShedsFirstGroupsInOrderAndKeepsLaterGroupsRunning() {
        PowerLedger ledger = new PowerLedger();
        Map<String, Long> cost = costs("harvesters", 100, "machines", 100, "crafters", 100);

        // One second of overload: first in order (harvesters) is shed first.
        ledger.second(cost, 0L, 0L, 1000L, true, 0L, true);

        assertTrue(ledger.isShed("harvesters"), "first in order must be shed first");
        assertFalse(ledger.isShed("machines"), "later groups must keep running");
        assertFalse(ledger.isShed("crafters"), "end of order must keep running");
    }

    @Test
    void anUntouchedLedgerLeavesNothingOnTheDroppedController() {
        PowerLedger ledger = new PowerLedger();
        ledger.second(costs("harvesters", 100), 0L, 0L, 1000L, true, 0L, true);
        NBTTagCompound tag = new NBTTagCompound();
        ledger.saveSettings(tag);
        assertTrue(tag.hasNoTags(), "a fresh controller must stack with new ones");

        ledger.move("crafters", -1);
        ledger.setEnabled(false);
        ledger.saveSettings(tag);
        PowerLedger placed = new PowerLedger();
        placed.loadSettings(tag);
        assertFalse(placed.enabled());
        assertEquals(ledger.order(), placed.order());
        placed.loadSettings(new NBTTagCompound());
        assertTrue(placed.enabled());
        assertEquals(PowerGroups.defaultOrder(), placed.order());
    }

    @Test
    void powerTakenWhileWorkingCountsAsUseAndStartsTheShortageInTime() {
        PowerLedger ledger = new PowerLedger();
        Map<String, Long> cost = costs("machines", 100);
        long stored = 100000L;
        for (int i = 0; i < 3; i++) {
            stored -= 20000L;
            ledger.drew("distributor", 21000L);
            ledger.drew("distributor", -1000L);
            ledger.second(cost, 20L, stored, 1000000L, false, i * 20L, true);
        }
        assertEquals(
            100000L,
            ledger.drawnRate()
                .get("distributor")
                .longValue());
        assertTrue(ledger.isShed("distributor"), "the stock lasts seconds, so the distributors stop first");
        assertFalse(ledger.isShed("machines"));
    }

    @Test
    void continuedShortageShedsFurtherDownTheOrder() {
        PowerLedger ledger = new PowerLedger();
        Map<String, Long> cost = costs("harvesters", 100, "machines", 100, "crafters", 100);

        for (int i = 0; i < 20; i++) {
            ledger.second(cost, 0L, 0L, 1000L, true, i * 20L, true);
        }

        assertTrue(ledger.isShed("harvesters"));
        assertTrue(ledger.isShed("machines"));
        assertTrue(ledger.isShed("crafters"));
    }

    @Test
    void enoughPowerRestoresInReverseOrderWithoutJumping() {
        PowerLedger ledger = new PowerLedger();
        Map<String, Long> cost = costs("harvesters", 100, "machines", 100, "crafters", 100);

        for (int i = 0; i < 20; i++) {
            ledger.second(cost, 0L, 0L, 1000L, true, i * 20L, true);
        }
        assertTrue(ledger.isShed("harvesters"));
        assertTrue(ledger.isShed("machines"));
        assertTrue(ledger.isShed("crafters"));

        // Plenty of stored power and no overload: groups come back, last shed first.
        for (int i = 0; i < 60; i++) {
            ledger.second(cost, 0L, 100000L, 100000L, false, 1000L + i * 20L, true);
        }

        assertFalse(ledger.isShed("harvesters"), "all groups must be back");
        assertFalse(ledger.isShed("machines"), "all groups must be back");
        assertFalse(ledger.isShed("crafters"), "all groups must be back");
    }

    @Test
    void disabledSheddingClearsShedGroups() {
        PowerLedger ledger = new PowerLedger();
        Map<String, Long> cost = costs("harvesters", 100, "machines", 100, "crafters", 100);
        ledger.second(cost, 0L, 0L, 1000L, true, 0L, true);
        assertTrue(ledger.isShed("harvesters"));

        ledger.setEnabled(false);
        ledger.second(cost, 0L, 0L, 1000L, true, 20L, true);

        assertFalse(ledger.enabled());
        assertTrue(
            ledger.shed()
                .isEmpty(),
            "disabled shedding must not keep groups shed");
    }

    @Test
    void moveAndResetOrder() {
        PowerLedger ledger = new PowerLedger();
        assertEquals(PowerGroups.defaultOrder(), ledger.order());

        assertTrue(ledger.move("crafters", -1));
        int crafters = ledger.order()
            .indexOf("crafters");
        int machines = ledger.order()
            .indexOf("machines");
        assertTrue(crafters < machines, "crafters should have moved before machines");

        ledger.resetOrder();
        assertEquals(PowerGroups.defaultOrder(), ledger.order());
    }

    @Test
    void saveAndLoadRoundTrip() {
        PowerLedger ledger = new PowerLedger();
        ledger.setEnabled(false);
        ledger.move("crafters", -1);
        Map<String, Long> cost = costs("harvesters", 100, "machines", 100, "crafters", 100);
        ledger.second(cost, 0L, 0L, 1000L, true, 0L, true);

        net.minecraft.nbt.NBTTagCompound tag = new net.minecraft.nbt.NBTTagCompound();
        ledger.save(tag);

        PowerLedger loaded = new PowerLedger();
        loaded.load(tag);

        assertFalse(loaded.enabled());
        assertEquals(ledger.order(), loaded.order());
        assertEquals(ledger.shed(), loaded.shed());
    }

    @Test
    void viewRoundTripCarriesOrderShedAndHistory() {
        PowerLedger ledger = new PowerLedger();
        Map<String, Long> cost = costs("harvesters", 100, "machines", 100, "crafters", 100);
        ledger.setEnabled(true);
        ledger.second(cost, 0L, 0L, 1000L, true, 0L, true);
        // advance past one sample window so history is not empty
        for (int i = 1; i <= 20; i++) {
            ledger.second(cost, 0L, 0L, 1000L, true, i * 20L, true);
        }

        net.minecraft.nbt.NBTTagCompound tag = new net.minecraft.nbt.NBTTagCompound();
        Map<String, Integer> counts = new LinkedHashMap<String, Integer>();
        counts.put("harvesters", Integer.valueOf(2));
        counts.put("machines", Integer.valueOf(3));
        counts.put("crafters", Integer.valueOf(4));
        ledger.writeView(tag, cost, counts);

        PowerLedger.View view = PowerLedger.View.read(tag);
        assertTrue(view.enabled());
        assertEquals(ledger.order(), view.order());
        assertTrue(
            view.shed()
                .contains("harvesters"));
        assertEquals(
            2L,
            view.groups()
                .get("harvesters")[2]);
        assertTrue(view.histGen().length > 0, "history should be sampled");
    }

    private static Map<String, Long> costs(Object... pairs) {
        LinkedHashMap<String, Long> map = new LinkedHashMap<String, Long>();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            map.put((String) pairs[i], Long.valueOf(((Number) pairs[i + 1]).longValue()));
        }
        return map;
    }
}
