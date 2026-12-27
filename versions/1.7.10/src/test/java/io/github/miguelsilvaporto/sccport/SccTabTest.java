package io.github.miguelsilvaporto.sccport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.HashSet;

import org.junit.jupiter.api.Test;

class SccTabTest {

    @Test
    void orderFollowsTheOriginal() {
        assertEquals(SccTab.ORDER.length, new HashSet<String>(Arrays.asList(SccTab.ORDER)).size());
        assertEquals(0, SccTab.place("scc_unofficial:cable"));
        String[] some = { "scc_unofficial:storage_terminal", "scc_unofficial:stellar_drill",
            "scc_deco:starlight_lamp_red_dwarf", "scc_unofficial:processing_calculator",
            "scc_processing:routing_module", "scc_crafters:calculation_crafter", "scc_unofficial:item_storage",
            "scc_terminals:network_antenna", "scc_parts:interface", "scc_unofficial:star_quarry",
            "scc_unofficial:star_forge", "scc_terminals:wireless_terminal", "scc_parts:wrench" };
        for (int i = 1; i < some.length; i++) {
            assertTrue(SccTab.place(some[i - 1]) < SccTab.place(some[i]), some[i]);
        }
        assertEquals(SccTab.ORDER.length, SccTab.place("scc_parts:something_new"));
    }
}
