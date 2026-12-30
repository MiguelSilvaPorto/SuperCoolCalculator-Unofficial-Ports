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
        assertEquals(0, SccTab.place("scc_guide:guide"));
        assertEquals(1, SccTab.place("scc_unofficial:cable"));
        String[] some = { "scc_unofficial:storage_terminal", "scc_unofficial:stellar_drill",
            "scc_deco:starlight_lamp_red_dwarf", "scc_unofficial:processing_calculator",
            "scc_processing:routing_module", "scc_crafters:calculation_crafter", "scc_unofficial:item_storage",
            "scc_terminals:network_antenna", "scc_parts:interface", "scc_unofficial:star_quarry",
            "scc_unofficial:star_forge", "scc_terminals:wireless_terminal", "scc_parts:wrench" };
        for (int i = 1; i < some.length; i++) {
            assertTrue(SccTab.place(some[i - 1]) < SccTab.place(some[i]), some[i]);
        }
        assertEquals(SccTab.ORDER.length, SccTab.place("scc_parts:something_new"));

        assertTrue(SccTab.place("scc_parts:requester") < SccTab.place("scc_logic:logic_calculator"));
        assertTrue(SccTab.place("scc_logic:logic_calculator") < SccTab.place("scc_parts:interface"));
        String[] breaking = { "scc_unofficial:wall_transfer_calculator_singularity", "scc_breaking:breaking_calculator",
            "scc_breaking:breaking_calculator_red_dwarf", "scc_breaking:breaking_calculator_yellow_star",
            "scc_breaking:breaking_calculator_blue_giant", "scc_breaking:breaking_calculator_neutron_star",
            "scc_breaking:breaking_calculator_singularity", "scc_unofficial:item_storage" };
        for (int i = 1; i < breaking.length; i++) {
            assertTrue(SccTab.place(breaking[i - 1]) < SccTab.place(breaking[i]), breaking[i]);
        }
        String[] gravity = { "scc_unofficial:star_anvil", "scc_gravity:gravity_gauntlet", "scc_gravity:star_lasso",
            "scc_gravity:star_bubble", "scc_gravity:gravity_grenade", "scc_unofficial:orbit_formation",
            "scc_unofficial:orbit_satellite_collect", "scc_unofficial:orbit_satellite_shoot",
            "scc_unofficial:orbit_satellite_heal", "scc_unofficial:orbit_satellite_light",
            "scc_unofficial:orbit_satellite_shield", "scc_unofficial:orbit_satellite_repair",
            "scc_unofficial:orbit_satellite_comet", "scc_unofficial:orbit_satellite_magic",
            "scc_unofficial:constellation_expansion_i", "scc_unofficial:constellation_expansion_ii",
            "scc_unofficial:constellation_pedestal", "scc_unofficial:star_shield", "scc_gravity:little_star",
            "scc_unofficial:star_shard", "scc_gravity:gravity_lift", "scc_unofficial:starlight" };
        for (int i = 1; i < gravity.length; i++) {
            assertTrue(SccTab.place(gravity[i - 1]) < SccTab.place(gravity[i]), gravity[i]);
        }
    }
}
