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
        registerPlanetarium(config);
    }

    private static void registerPlanetarium(Configuration config) {
        // Planetarium: GGG / SES / QQQ
        if (enabled(config, "planetarium") && ForgeMaterials.STELLAR_STEEL_INGOT != null) {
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
            "planetarium",
            "star_logbook");
    }

    public static boolean enabled(Configuration config, String name) {
        return config == null || config.getBoolean("recipe_" + name, CATEGORY, true, "Recipe " + name);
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
