/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Crafting recipes of the cosmos package, from x/data/scc/recipe/*.json of 1.7.3 (MIT, XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.oredict.OreDictionary;
import net.minecraftforge.oredict.ShapedOreRecipe;

import cpw.mods.fml.common.registry.GameRegistry;
import io.github.miguelsilvaporto.sccport.forge.ForgeMaterials;

/** All crafting recipes of the cosmos package with the port's 1.7.10 substitutions. */
public final class CosmosRecipes {

    public static final String CATEGORY = "recipes";

    private CosmosRecipes() {}

    public static void register(Configuration config) {
        if (config == null) {
            return;
        }
        registerSkySensor(config);
        registerStarLogbook(config);
        registerChronoDial(config);
        registerObservatory(config);
        registerOrbit(config);
    }

    private static void registerOrbit(Configuration config) {
        if (ForgeMaterials.STELLAR_STEEL_INGOT == null) {
            return;
        }
        // Orbit Formation: GAG / ASA / GAG
        if (enabled(config, "orbit_formation")) {
            GameRegistry.addRecipe(
                new ShapedOreRecipe(
                    new ItemStack(CosmosContent.ORBIT_FORMATION, 1),
                    "GAG",
                    "ASA",
                    "GAG",
                    'G',
                    Items.gold_ingot,
                    'A',
                    amethyst(),
                    'S',
                    ForgeMaterials.STELLAR_STEEL_INGOT));
        }
        // Satellite pattern A / IXI / R with one central item per role.
        if (enabled(config, "orbit_satellites")) {
            Object[] centres = { Blocks.hopper, Blocks.dispenser, Items.speckled_melon, Blocks.glowstone, GearShield(),
                Blocks.anvil, Items.feather, Blocks.lapis_block };
            for (OrbitRole role : OrbitRole.values()) {
                GameRegistry.addRecipe(
                    new ShapedOreRecipe(
                        new ItemStack(CosmosContent.ORBIT_SATELLITES[role.ordinal()], 1),
                        " A ",
                        "IXI",
                        " R ",
                        'A',
                        amethyst(),
                        'I',
                        Items.iron_ingot,
                        'X',
                        centres[role.ordinal()],
                        'R',
                        Items.redstone));
            }
        }
        // Expansions: AEA / SCS / AEA
        if (enabled(config, "constellation_expansion_i") && ForgeMaterials.RED_DWARF_EMBER != null) {
            GameRegistry.addRecipe(
                new ShapedOreRecipe(
                    new ItemStack(CosmosContent.EXPANSION_I, 1),
                    "AEA",
                    "SCS",
                    "AEA",
                    'A',
                    amethyst(),
                    'E',
                    ForgeMaterials.RED_DWARF_EMBER,
                    'S',
                    ForgeMaterials.STELLAR_STEEL_INGOT,
                    'C',
                    Items.ender_eye));
        }
        if (enabled(config, "constellation_expansion_ii") && ForgeMaterials.BLUE_PLASMA != null) {
            Item crystal = null;
            if (Item.itemRegistry != null) {
                Object found = Item.itemRegistry.getObject("end_crystal");
                if (found instanceof Item) {
                    crystal = (Item) found;
                }
            }
            if (crystal == null) {
                crystal = Items.nether_star;
            }
            GameRegistry.addRecipe(
                new ShapedOreRecipe(
                    new ItemStack(CosmosContent.EXPANSION_II, 1),
                    "AEA",
                    "SCS",
                    "AEA",
                    'A',
                    amethyst(),
                    'E',
                    ForgeMaterials.BLUE_PLASMA,
                    'S',
                    ForgeMaterials.STELLAR_STEEL_INGOT,
                    'C',
                    crystal));
        }
        // Constellation Pedestal: GAG / QEQ / QQQ
        if (enabled(config, "constellation_pedestal")) {
            GameRegistry.addRecipe(
                new ShapedOreRecipe(
                    new ItemStack(CosmosContent.CONSTELLATION_PEDESTAL, 1),
                    "GAG",
                    "QEQ",
                    "QQQ",
                    'G',
                    Items.gold_ingot,
                    'A',
                    amethyst(),
                    'Q',
                    Blocks.quartz_block,
                    'E',
                    Items.ender_eye));
        }
        // Planetarium: GGG / SES / QQQ
        if (enabled(config, "planetarium")) {
            GameRegistry.addRecipe(
                new ShapedOreRecipe(
                    new ItemStack(CosmosContent.PLANETARIUM, 1),
                    "GGG",
                    "SES",
                    "QQQ",
                    'G',
                    Blocks.glass,
                    'S',
                    ForgeMaterials.STELLAR_STEEL_INGOT,
                    'E',
                    Items.ender_eye,
                    'Q',
                    Blocks.quartz_block));
        }
    }

    private static Object GearShield() {
        try {
            Item shield = io.github.miguelsilvaporto.sccport.gear.Gear.SHIELD;
            if (shield != null) {
                return shield;
            }
        } catch (Throwable ignored) {
            // Gear not yet initialized in headless tests.
        }
        return Blocks.iron_block;
    }

    private static void registerObservatory(Configuration config) {
        if (!enabled(config, "stellar_observatory") || ForgeMaterials.STAR_SHARD == null) {
            return;
        }
        Object spyglass = io.github.miguelsilvaporto.sccport.sky.Sky.LENSES[io.github.miguelsilvaporto.sccport.tier.SccTier.BASIC
            .ordinal()] != null
                ? io.github.miguelsilvaporto.sccport.sky.Sky.LENSES[io.github.miguelsilvaporto.sccport.tier.SccTier.BASIC
                    .ordinal()]
                : Items.comparator;
        Object terminal = io.github.miguelsilvaporto.sccport.SccPort.storageTerminal != null
            ? Item.getItemFromBlock(io.github.miguelsilvaporto.sccport.SccPort.storageTerminal)
            : Blocks.glass;
        GameRegistry.addRecipe(
            new ShapedOreRecipe(
                new ItemStack(CosmosContent.OBSERVATORY, 1),
                "GEG",
                "STS",
                "ICI",
                'G',
                Blocks.glass,
                'E',
                spyglass,
                'S',
                ForgeMaterials.STAR_SHARD,
                'T',
                terminal,
                'I',
                Items.gold_ingot,
                'C',
                Items.comparator));
    }

    private static void registerChronoDial(Configuration config) {
        if (!enabled(config, "chrono_dial") || ForgeMaterials.CHRONON == null) {
            return;
        }
        Item cable = io.github.miguelsilvaporto.sccport.SccPort.cable == null ? Items.redstone
            : Item.getItemFromBlock(io.github.miguelsilvaporto.sccport.SccPort.cable);
        GameRegistry.addRecipe(
            new ShapedOreRecipe(
                new ItemStack(CosmosContent.CHRONO_DIAL, 1),
                "CKC",
                "GBG",
                "III",
                'C',
                ForgeMaterials.CHRONON,
                'K',
                Items.clock,
                'G',
                Items.gold_ingot,
                'B',
                cable == null ? Items.redstone : cable,
                'I',
                Items.iron_ingot));
    }

    private static void registerStarLogbook(Configuration config) {
        if (!enabled(config, "star_logbook")) {
            return;
        }
        GameRegistry.addShapelessRecipe(
            new ItemStack(CosmosContent.STAR_LOGBOOK, 1),
            Items.book,
            Items.glowstone_dust,
            Items.gold_nugget);
    }

    /** Tab names that are craftable or otherwise obtainable in this package. */
    public static java.util.List<String> obtainableIds() {
        return java.util.Arrays.asList(
            "meteorite",
            "star_shard",
            "sky_sensor",
            "chrono_dial",
            "stellar_observatory",
            "orbit_formation",
            "orbit_satellite_collect",
            "orbit_satellite_shoot",
            "orbit_satellite_heal",
            "orbit_satellite_light",
            "orbit_satellite_shield",
            "orbit_satellite_repair",
            "orbit_satellite_comet",
            "orbit_satellite_magic",
            "constellation_expansion_i",
            "constellation_expansion_ii",
            "constellation_pedestal",
            "planetarium",
            "star_logbook");
    }

    public static boolean enabled(Configuration config, String name) {
        return config == null || config.getBoolean("recipe_" + name, CATEGORY, true, "Recipe " + name);
    }

    /** Amethyst shards did not exist in 1.7.10 vanilla; use the pack's gemAmethyst or quartz. */
    static Object amethyst() {
        try {
            if (!OreDictionary.getOres("gemAmethyst")
                .isEmpty()) {
                return "gemAmethyst";
            }
        } catch (Throwable ignored) {
            // Registry not ready in headless tests.
        }
        return Items.quartz != null ? Items.quartz : Blocks.glass;
    }

    static ItemStack starShard() {
        return ForgeMaterials.STAR_SHARD == null ? null : new ItemStack(ForgeMaterials.STAR_SHARD, 1);
    }

    private static void registerSkySensor(Configuration config) {
        if (!enabled(config, "sky_sensor")) {
            return;
        }
        ItemStack result = new ItemStack(CosmosContent.SKY_SENSOR, 1);
        Item shard = ForgeMaterials.STAR_SHARD;
        if (shard == null) {
            return;
        }
        // GSG / QDQ / IRI: glass, star shard, quartz, daylight detector, iron ingot, redstone.
        GameRegistry.addRecipe(
            new ShapedOreRecipe(
                result,
                "GSG",
                "QDQ",
                "IRI",
                'G',
                Blocks.glass,
                'S',
                shard,
                'Q',
                Items.quartz,
                'D',
                Blocks.daylight_detector,
                'I',
                Items.iron_ingot,
                'R',
                Items.redstone));
    }
}
