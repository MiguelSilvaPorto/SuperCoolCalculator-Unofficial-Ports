package io.github.miguelsilvaporto.sccport.forge;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;

import cpw.mods.fml.common.registry.GameRegistry;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/**
 * Star materials, seeds, prisms, Star Cores and Star Forge upgrades. Names, stack sizes, rarities
 * and textures follow Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), {@code SccRegistry.java},
 * {@code Cosmos.java} and {@code StellarGear.java}.
 *
 * <p>
 * None of these items is registered in the Ore Dictionary: GT5U already owns material names such
 * as {@code ingotNeutronium}, and SCC's sky matter is a different item.
 * </p>
 */
public final class ForgeMaterials {

    public static final Item STELLAR_STEEL_INGOT = item("stellar_steel_ingot", 64, EnumRarity.uncommon, null, false);
    public static final Item STAR_SHARD = item("star_shard", 64, EnumRarity.uncommon, "scc.star_shard.tip", false);

    public static final Item RED_DWARF_EMBER = item(
        "red_dwarf_ember",
        64,
        EnumRarity.uncommon,
        "scc.tip.red_dwarf_ember",
        false);
    public static final Item SUN_CORE = item("sun_core", 64, EnumRarity.uncommon, "scc.tip.sun_core", false);
    public static final Item BLUE_PLASMA = item("blue_plasma", 64, EnumRarity.uncommon, "scc.tip.blue_plasma", false);
    public static final Item NEUTRONIUM = item("neutronium", 64, EnumRarity.rare, "scc.tip.neutronium", false);
    public static final Item DARK_MATTER = item("dark_matter", 64, EnumRarity.epic, "scc.tip.dark_matter", false);
    public static final Item CHRONON = item("chronon", 64, EnumRarity.epic, "scc.tip.chronon", false);

    public static final Item PROTOSTAR_SHELL = item(
        "protostar_shell",
        16,
        EnumRarity.common,
        "scc.tip.protostar_shell",
        false);
    public static final Item RED_DWARF_SEED = item(
        "red_dwarf_seed",
        16,
        EnumRarity.uncommon,
        "scc.tip.red_dwarf_seed",
        false);
    public static final Item YELLOW_STAR_SEED = item(
        "yellow_star_seed",
        16,
        EnumRarity.uncommon,
        "scc.tip.yellow_star_seed",
        false);
    public static final Item BLUE_GIANT_SEED = item(
        "blue_giant_seed",
        16,
        EnumRarity.rare,
        "scc.tip.blue_giant_seed",
        false);

    public static final StarCoreItem STAR_CORE_RED_DWARF = new StarCoreItem(SccTier.RED_DWARF);
    public static final StarCoreItem STAR_CORE_YELLOW_STAR = new StarCoreItem(SccTier.YELLOW_STAR);
    public static final StarCoreItem STAR_CORE_BLUE_GIANT = new StarCoreItem(SccTier.BLUE_GIANT);
    public static final StarCoreItem STAR_CORE_NEUTRON_STAR = new StarCoreItem(SccTier.NEUTRON_STAR);
    public static final StarCoreItem STAR_CORE_SINGULARITY = new StarCoreItem(SccTier.SINGULARITY);

    public static final Item SOLAR_PRISM = item("solar_prism", 64, EnumRarity.uncommon, "scc.tip.solar_prism", false);
    public static final Item PLASMA_PRISM = item(
        "plasma_prism",
        64,
        EnumRarity.uncommon,
        "scc.tip.plasma_prism",
        false);
    public static final Item PULSAR_PRISM = item("pulsar_prism", 64, EnumRarity.rare, "scc.tip.pulsar_prism", false);
    public static final Item HORIZON_PRISM = item("horizon_prism", 64, EnumRarity.epic, "scc.tip.horizon_prism", false);

    public static final Item FORGE_OVERCLOCK = item(
        "forge_overclock",
        64,
        EnumRarity.common,
        "scc.tip.forge_overclock",
        false);
    public static final Item FORGE_REGULATOR = item(
        "forge_regulator",
        64,
        EnumRarity.common,
        "scc.tip.forge_regulator",
        false);

    private static final Map<String, Item> BY_NAME;
    private static final List<Item> ALL;

    static {
        Map<String, Item> byName = new LinkedHashMap<String, Item>();
        add(byName, "stellar_steel_ingot", STELLAR_STEEL_INGOT);
        add(byName, "star_shard", STAR_SHARD);
        add(byName, "red_dwarf_ember", RED_DWARF_EMBER);
        add(byName, "sun_core", SUN_CORE);
        add(byName, "blue_plasma", BLUE_PLASMA);
        add(byName, "neutronium", NEUTRONIUM);
        add(byName, "dark_matter", DARK_MATTER);
        add(byName, "chronon", CHRONON);
        add(byName, "protostar_shell", PROTOSTAR_SHELL);
        add(byName, "red_dwarf_seed", RED_DWARF_SEED);
        add(byName, "yellow_star_seed", YELLOW_STAR_SEED);
        add(byName, "blue_giant_seed", BLUE_GIANT_SEED);
        add(byName, "star_core_red_dwarf", STAR_CORE_RED_DWARF);
        add(byName, "star_core_yellow_star", STAR_CORE_YELLOW_STAR);
        add(byName, "star_core_blue_giant", STAR_CORE_BLUE_GIANT);
        add(byName, "star_core_neutron_star", STAR_CORE_NEUTRON_STAR);
        add(byName, "star_core_singularity", STAR_CORE_SINGULARITY);
        add(byName, "solar_prism", SOLAR_PRISM);
        add(byName, "plasma_prism", PLASMA_PRISM);
        add(byName, "pulsar_prism", PULSAR_PRISM);
        add(byName, "horizon_prism", HORIZON_PRISM);
        add(byName, "forge_overclock", FORGE_OVERCLOCK);
        add(byName, "forge_regulator", FORGE_REGULATOR);
        BY_NAME = Collections.unmodifiableMap(byName);
        ALL = Collections.unmodifiableList(
            Arrays.asList(
                byName.values()
                    .toArray(new Item[0])));
    }

    private ForgeMaterials() {}

    private static Item item(String id, int maxStack, EnumRarity rarity, String tooltipKey, boolean glowing) {
        return new ForgeItem(id, maxStack, rarity, tooltipKey, glowing);
    }

    private static void add(Map<String, Item> map, String id, Item item) {
        map.put(id, item);
    }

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

    /** No star material is put into the Ore Dictionary, so it can never clash with GT materials. */
    public static List<String> oreDictionaryNames() {
        return Collections.emptyList();
    }

    public static void register(CreativeTabs tab) {
        for (Map.Entry<String, Item> entry : BY_NAME.entrySet()) {
            Item item = entry.getValue();
            item.setCreativeTab(tab);
            GameRegistry.registerItem(item, entry.getKey());
        }
    }
}
