/*
 * Part of Super Cool Calculator (Unofficial Port).
 * One creative tab in the order of Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), network/SccRegistry.java
 * (registration order and tabOrder) and star/StellarGear.java (creativeStacks).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.gear.Gear;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;

/** The numbers of items differ in every world, so the vanilla order by number mixes everything up. */
public final class SccTab extends CreativeTabs {

    static final String[] ORDER = { "guide", "cable", "storage_connector", "storage_terminal", "crafting_terminal",
        "wall_terminal", "wall_crafting_terminal", "security_terminal", "stellar_steel_ingot", "star_core_red_dwarf",
        "star_core_yellow_star", "star_core_blue_giant", "star_core_neutron_star", "star_core_singularity",
        "omni_mining_upgrade", "stellar_drill", "stellar_blade", "stellar_bow", "stellar_exo_helmet",
        "stellar_exo_chestplate", "stellar_exo_leggings", "stellar_exo_boots", "star_anvil", "gravity_gauntlet",
        "star_lasso", "star_bubble", "gravity_grenade", "mini_sun", "orbit_formation", "orbit_satellite_collect",
        "orbit_satellite_shoot", "orbit_satellite_heal", "orbit_satellite_light", "orbit_satellite_shield",
        "orbit_satellite_repair", "orbit_satellite_comet", "orbit_satellite_magic", "constellation_expansion_i",
        "constellation_expansion_ii", "constellation_pedestal", "star_shield", "little_star", "planetarium",
        "stellar_pocket", "stellar_module_clarity", "stellar_module_detox", "stellar_module_water_breathing",
        "stellar_module_star_sight", "stellar_module_vitality", "stellar_module_regeneration", "stellar_module_speed",
        "stellar_module_jump", "stellar_module_step_assist", "stellar_module_water_walk", "stellar_module_sharpness",
        "stellar_module_armor_breaker", "stellar_module_critical", "stellar_module_looting", "stellar_module_fortune",
        "stellar_module_efficiency", "stellar_module_trash_filter", "stellar_module_light", "stellar_module_power",
        "stellar_module_quick_draw", "meteorite", "star_shard", "gravity_lift", "sky_sensor", "starlight",
        "starlight_lamp_red_dwarf", "starlight_lamp_yellow_star", "starlight_lamp_blue_giant",
        "starlight_lamp_neutron_star", "starlight_lamp_singularity", "starlight_glass_red_dwarf",
        "starlight_glass_yellow_star", "starlight_glass_blue_giant", "starlight_glass_neutron_star",
        "starlight_glass_singularity", "starlight_path_red_dwarf", "starlight_path_yellow_star",
        "starlight_path_blue_giant", "starlight_path_neutron_star", "starlight_path_singularity", "energizing_socket",
        "processing_calculator", "routing_module", "supply_module", "pattern_module", "calculation_crafter",
        "transfer_calculator", "wall_processing_calculator", "wall_transfer_calculator",
        "processing_calculator_red_dwarf", "calculation_crafter_red_dwarf", "transfer_calculator_red_dwarf",
        "wall_processing_calculator_red_dwarf", "wall_transfer_calculator_red_dwarf",
        "processing_calculator_yellow_star", "calculation_crafter_yellow_star", "transfer_calculator_yellow_star",
        "wall_processing_calculator_yellow_star", "wall_transfer_calculator_yellow_star",
        "processing_calculator_blue_giant", "calculation_crafter_blue_giant", "transfer_calculator_blue_giant",
        "wall_processing_calculator_blue_giant", "wall_transfer_calculator_blue_giant",
        "processing_calculator_neutron_star", "calculation_crafter_neutron_star", "transfer_calculator_neutron_star",
        "wall_processing_calculator_neutron_star", "wall_transfer_calculator_neutron_star",
        "processing_calculator_singularity", "calculation_crafter_singularity", "transfer_calculator_singularity",
        "wall_processing_calculator_singularity", "wall_transfer_calculator_singularity", "breaking_calculator",
        "breaking_calculator_red_dwarf", "breaking_calculator_yellow_star", "breaking_calculator_blue_giant",
        "breaking_calculator_neutron_star", "breaking_calculator_singularity", "growth_calculator",
        "growth_calculator_red_dwarf", "growth_calculator_yellow_star", "growth_calculator_blue_giant",
        "growth_calculator_neutron_star", "growth_calculator_singularity", "item_storage", "fluid_storage",
        "energy_storage", "item_storage_red_dwarf", "fluid_storage_red_dwarf", "energy_storage_red_dwarf",
        "item_storage_yellow_star", "fluid_storage_yellow_star", "energy_storage_yellow_star",
        "item_storage_blue_giant", "fluid_storage_blue_giant", "energy_storage_blue_giant", "item_storage_neutron_star",
        "fluid_storage_neutron_star", "energy_storage_neutron_star", "item_storage_singularity",
        "fluid_storage_singularity", "energy_storage_singularity", "stellar_distributor",
        "stellar_distributor_red_dwarf", "stellar_distributor_yellow_star", "stellar_distributor_blue_giant",
        "stellar_distributor_neutron_star", "stellar_distributor_singularity", "fe_module", "charging_module",
        "network_antenna", "wireless_transmitter", "wireless_receiver", "wormhole_gate", "wormhole_remote",
        "calculator_controller", "item_collector", "chrono_dial", "stellar_observatory", "toggle_bus",
        "job_accelerator", "constructor", "destructor", "requester", "logic_calculator", "interface",
        "redstone_emitter", "wall_redstone_emitter", "calculator_monitor", "storage_monitor", "crafting_monitor",
        "star_quarry", "star_quarry_red_dwarf", "star_quarry_yellow_star", "star_quarry_blue_giant",
        "star_quarry_neutron_star", "star_quarry_singularity", "quarry_survey_tool", "quarry_card_void",
        "quarry_card_silk", "quarry_card_fortune", "quarry_card_ores", "quarry_card_fluids", "quarry_card_fill",
        "quarry_card_orbital", "quarry_card_filter", "sky_harvester", "big_sky_harvester", "huge_sky_harvester",
        "harvester_mast", "harvester_mirror", "lens_basic", "lens_red_dwarf", "lens_yellow_star", "lens_blue_giant",
        "lens_neutron_star", "lens_singularity", "solar_prism", "plasma_prism", "pulsar_prism", "horizon_prism",
        "star_chart", "red_dwarf_ember", "sun_core", "blue_plasma", "neutronium", "dark_matter", "crafter_lattice",
        "crafter_spire", "big_calculation_crafter", "big_calculation_crafter_red_dwarf",
        "big_calculation_crafter_yellow_star", "big_calculation_crafter_blue_giant",
        "big_calculation_crafter_neutron_star", "big_calculation_crafter_singularity", "huge_calculation_crafter",
        "huge_calculation_crafter_red_dwarf", "huge_calculation_crafter_yellow_star",
        "huge_calculation_crafter_blue_giant", "huge_calculation_crafter_neutron_star",
        "huge_calculation_crafter_singularity", "star_forge", "star_forge_frame", "focus_pylon", "stellar_cradle",
        "confinement_coil", "cradle_deck", "cradle_obelisk", "big_stellar_cradle", "huge_stellar_cradle", "chronon",
        "protostar_shell", "red_dwarf_seed", "yellow_star_seed", "blue_giant_seed", "upgrade_basic_to_red_dwarf",
        "upgrade_red_dwarf_to_yellow_star", "upgrade_yellow_star_to_blue_giant", "upgrade_blue_giant_to_neutron_star",
        "upgrade_neutron_star_to_singularity", "upgrade_basic_to_yellow_star", "upgrade_basic_to_blue_giant",
        "upgrade_basic_to_neutron_star", "upgrade_basic_to_singularity", "wireless_terminal",
        "wireless_crafting_terminal", "forge_overclock", "forge_regulator", "range_upgrade", "infinite_range_upgrade",
        "dimensional_upgrade", "settings_card", "wrench", "facade", "network_tool", "portable_scanner", "star_logbook",
        "design_brush" };

    private static final Map<String, Integer> PLACE = new HashMap<String, Integer>();

    static {
        for (int i = 0; i < ORDER.length; i++) {
            PLACE.put(ORDER[i], Integer.valueOf(i));
        }
    }

    SccTab() {
        super("scc_unofficial");
    }

    /** Place of an item name such as {@code scc_parts:wrench}; unknown items come last. */
    static int place(String name) {
        Integer place = name == null ? null : PLACE.get(name.substring(name.indexOf(':') + 1));
        return place == null ? ORDER.length : place.intValue();
    }

    @SideOnly(Side.CLIENT)
    @Override
    public Item getTabIconItem() {
        return Item.getItemFromBlock(SccPort.storageTerminal);
    }

    @SideOnly(Side.CLIENT)
    @SuppressWarnings({ "unchecked", "rawtypes" })
    @Override
    public void displayAllReleventItems(List list) {
        List<Item> items = new ArrayList<Item>();
        for (Object each : Item.itemRegistry) {
            Item item = (Item) each;
            if (item == null) {
                continue;
            }
            for (CreativeTabs tab : item.getCreativeTabs()) {
                if (tab == this) {
                    items.add(item);
                    break;
                }
            }
        }
        Collections.sort(items, new Comparator<Item>() {

            @Override
            public int compare(Item first, Item second) {
                String a = Item.itemRegistry.getNameForObject(first);
                String b = Item.itemRegistry.getNameForObject(second);
                int byPlace = Integer.compare(place(a), place(b));
                return byPlace != 0 ? byPlace
                    : String.valueOf(a)
                        .compareTo(String.valueOf(b));
            }
        });
        for (Item item : items) {
            if (StellarGear.isGear(new ItemStack(item))) {
                list.add(new ItemStack(item));
            } else {
                item.getSubItems(item, this, list);
            }
        }
        addCharged(list);
    }

    private static void addCharged(List<ItemStack> list) {
        Item[] gear = { Gear.DRILL, Gear.BLADE, Gear.BOW, Gear.SHIELD, Gear.EXO_HELMET, Gear.EXO_CHEST, Gear.EXO_LEGS,
            Gear.EXO_BOOTS };
        for (Item item : gear) {
            for (int tier = 1; tier <= StellarGear.MAX_TIER; tier++) {
                list.add(charged(item, tier));
            }
        }
        ItemStack omni = charged(Gear.DRILL, StellarGear.MAX_TIER);
        StellarGear.installOmni(omni);
        list.add(omni);
    }

    private static ItemStack charged(Item item, int tier) {
        ItemStack stack = new ItemStack(item);
        StellarGear.setTier(stack, tier);
        StellarGear.setEnergy(stack, Integer.MAX_VALUE);
        return stack;
    }
}
