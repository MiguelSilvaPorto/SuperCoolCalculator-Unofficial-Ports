package io.github.miguelsilvaporto.sccport.tier;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;

import cpw.mods.fml.common.registry.GameRegistry;

/**
 * Items of the tier package and their registration. Names, stack sizes and textures follow Super
 * Cool Calculator 1.7.3 (MIT, XxRonaldxX), {@code SccRegistry}, {@code TierUpgradeItem},
 * {@code OmniMiningUpgradeItem} and {@code x/assets/scc/textures/item}.
 */
public final class TierItems {

    public static final Item UPGRADE_BASIC_TO_RED_DWARF = new TierUpgradeItem(SccTier.BASIC, SccTier.RED_DWARF);
    public static final Item UPGRADE_RED_DWARF_TO_YELLOW_STAR = new TierUpgradeItem(
        SccTier.RED_DWARF,
        SccTier.YELLOW_STAR);
    public static final Item UPGRADE_YELLOW_STAR_TO_BLUE_GIANT = new TierUpgradeItem(
        SccTier.YELLOW_STAR,
        SccTier.BLUE_GIANT);
    public static final Item UPGRADE_BLUE_GIANT_TO_NEUTRON_STAR = new TierUpgradeItem(
        SccTier.BLUE_GIANT,
        SccTier.NEUTRON_STAR);
    public static final Item UPGRADE_NEUTRON_STAR_TO_SINGULARITY = new TierUpgradeItem(
        SccTier.NEUTRON_STAR,
        SccTier.SINGULARITY);

    public static final Item UPGRADE_BASIC_TO_YELLOW_STAR = new TierUpgradeItem(SccTier.BASIC, SccTier.YELLOW_STAR);
    public static final Item UPGRADE_BASIC_TO_BLUE_GIANT = new TierUpgradeItem(SccTier.BASIC, SccTier.BLUE_GIANT);
    public static final Item UPGRADE_BASIC_TO_NEUTRON_STAR = new TierUpgradeItem(SccTier.BASIC, SccTier.NEUTRON_STAR);
    public static final Item UPGRADE_BASIC_TO_SINGULARITY = new TierUpgradeItem(SccTier.BASIC, SccTier.SINGULARITY);

    public static final NetworkUpgradeItem RANGE_UPGRADE = new NetworkUpgradeItem(NetworkUpgradeItem.Kind.RANGE);
    public static final NetworkUpgradeItem INFINITE_RANGE_UPGRADE = new NetworkUpgradeItem(
        NetworkUpgradeItem.Kind.INFINITE);
    public static final NetworkUpgradeItem DIMENSIONAL_UPGRADE = new NetworkUpgradeItem(
        NetworkUpgradeItem.Kind.DIMENSIONAL);

    public static final Item OMNI_MINING_UPGRADE = new OmniMiningUpgradeItem();

    private static final Map<String, Item> BY_NAME;
    private static final List<Item> ALL;

    static {
        Map<String, Item> byName = new LinkedHashMap<String, Item>();
        byName.put("upgrade_basic_to_red_dwarf", UPGRADE_BASIC_TO_RED_DWARF);
        byName.put("upgrade_red_dwarf_to_yellow_star", UPGRADE_RED_DWARF_TO_YELLOW_STAR);
        byName.put("upgrade_yellow_star_to_blue_giant", UPGRADE_YELLOW_STAR_TO_BLUE_GIANT);
        byName.put("upgrade_blue_giant_to_neutron_star", UPGRADE_BLUE_GIANT_TO_NEUTRON_STAR);
        byName.put("upgrade_neutron_star_to_singularity", UPGRADE_NEUTRON_STAR_TO_SINGULARITY);
        byName.put("upgrade_basic_to_yellow_star", UPGRADE_BASIC_TO_YELLOW_STAR);
        byName.put("upgrade_basic_to_blue_giant", UPGRADE_BASIC_TO_BLUE_GIANT);
        byName.put("upgrade_basic_to_neutron_star", UPGRADE_BASIC_TO_NEUTRON_STAR);
        byName.put("upgrade_basic_to_singularity", UPGRADE_BASIC_TO_SINGULARITY);
        byName.put("range_upgrade", RANGE_UPGRADE);
        byName.put("infinite_range_upgrade", INFINITE_RANGE_UPGRADE);
        byName.put("dimensional_upgrade", DIMENSIONAL_UPGRADE);
        byName.put("omni_mining_upgrade", OMNI_MINING_UPGRADE);
        BY_NAME = Collections.unmodifiableMap(byName);
        ALL = Collections.unmodifiableList(
            Arrays.asList(
                byName.values()
                    .toArray(new Item[0])));
    }

    private TierItems() {}

    public static List<Item> all() {
        return ALL;
    }

    public static Map<String, Item> byName() {
        return BY_NAME;
    }

    public static String name(Item item) {
        for (Map.Entry<String, Item> entry : BY_NAME.entrySet()) {
            if (entry.getValue() == item) {
                return entry.getKey();
            }
        }
        return null;
    }

    public static void registerAll(CreativeTabs tab) {
        for (Map.Entry<String, Item> entry : BY_NAME.entrySet()) {
            Item item = entry.getValue();
            GameRegistry.registerItem(item, entry.getKey());
            item.setCreativeTab(tab);
        }
    }

    /**
     * Written reason for an item of this package that has no crafting-table recipe in
     * {@link SccRecipes}. Returns {@code null} when the crafting table recipe exists.
     */
    public static String noCraftingTableReason(Item item) {
        if (item == UPGRADE_BASIC_TO_RED_DWARF) {
            return "Star Forge: 1 redstone block + 2 Red Dwarf Ember, 20,000 FE (the Star Forge is not in this port yet)";
        }
        if (item == UPGRADE_RED_DWARF_TO_YELLOW_STAR) {
            return "Star Forge: 1 redstone block + 2 Sun Core, 80,000 FE (the Star Forge is not in this port yet)";
        }
        if (item == UPGRADE_YELLOW_STAR_TO_BLUE_GIANT) {
            return "Star Forge: 1 redstone block + 2 Blue Plasma, 320,000 FE (the Star Forge is not in this port yet)";
        }
        if (item == UPGRADE_BLUE_GIANT_TO_NEUTRON_STAR) {
            return "Star Forge: 1 redstone block + 2 Neutronium, 1,280,000 FE (the Star Forge is not in this port yet)";
        }
        if (item == UPGRADE_NEUTRON_STAR_TO_SINGULARITY) {
            return "Star Forge: 1 redstone block + 4 Dark Matter, 5,120,000 FE (the Star Forge is not in this port yet)";
        }
        if (item == OMNI_MINING_UPGRADE) {
            return "Crafting table recipe needs Stellar Steel, Neutronium and a Star Core (Neutron Star), all Star Forge products not in this port yet; installing it needs the Star Anvil";
        }
        return null;
    }
}
