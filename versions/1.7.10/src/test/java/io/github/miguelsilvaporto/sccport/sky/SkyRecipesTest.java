package io.github.miguelsilvaporto.sccport.sky;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.Item;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.forge.ForgeCrafting;
import io.github.miguelsilvaporto.sccport.forge.ForgeIngredient;
import io.github.miguelsilvaporto.sccport.forge.ForgeMaterials;
import io.github.miguelsilvaporto.sccport.forge.ForgeRecipe;
import io.github.miguelsilvaporto.sccport.forge.ForgeRecipes;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

class SkyRecipesTest {

    @BeforeAll
    static void bootstrapRegistries() {
        SkyTestSupport.init();
    }

    @Test
    void forgingHasAllTenSkyRecipesWithTheirChainsAndCosts() {
        List<ForgeRecipe> recipes = ForgeRecipes.forging();
        assertEquals(105, recipes.size());
        String[] lensIds = { "lens_red_dwarf", "lens_yellow_star", "lens_blue_giant", "lens_neutron_star",
            "lens_singularity" };
        SccTier[] lensTiers = { SccTier.RED_DWARF, SccTier.YELLOW_STAR, SccTier.BLUE_GIANT, SccTier.NEUTRON_STAR,
            SccTier.SINGULARITY };
        Item[] lensOutputs = { Sky.lens(SccTier.RED_DWARF), Sky.lens(SccTier.YELLOW_STAR), Sky.lens(SccTier.BLUE_GIANT),
            Sky.lens(SccTier.NEUTRON_STAR), Sky.lens(SccTier.SINGULARITY) };
        String[] lensInputs = { "scc:lens_basic", "scc:lens_red_dwarf", "scc:lens_yellow_star", "scc:lens_blue_giant",
            "scc:lens_neutron_star" };
        Item[] matters = { ForgeMaterials.RED_DWARF_EMBER, ForgeMaterials.SUN_CORE, ForgeMaterials.BLUE_PLASMA,
            ForgeMaterials.NEUTRONIUM, ForgeMaterials.DARK_MATTER };
        String[] matterLabels = { "scc:red_dwarf_ember", "scc:sun_core", "scc:blue_plasma", "scc:neutronium",
            "scc:dark_matter" };
        int[] lensMatter = { 2, 1, 1, 2, 4 };
        long[] energies = { 20000L, 80000L, 320000L, 1280000L, 5120000L };
        ForgeRecipe.Event[] events = { ForgeRecipe.Event.NORMAL, ForgeRecipe.Event.NORMAL, ForgeRecipe.Event.NORMAL,
            ForgeRecipe.Event.SUPERNOVA, ForgeRecipe.Event.COLLAPSE };
        for (int i = 0; i < lensIds.length; i++) {
            ForgeRecipe recipe = ForgeRecipes.byId(lensIds[i]);
            assertNotNull(recipe, lensIds[i]);
            assertSame(
                lensOutputs[i],
                recipe.result()
                    .getItem(),
                lensIds[i]);
            assertEquals(
                lensInputs[i],
                recipe.input()
                    .label(),
                lensIds[i]);
            assertSame(
                matters[i],
                recipe.matter()
                    .fixedItem(),
                lensIds[i]);
            assertEquals(
                matterLabels[i],
                recipe.matter()
                    .label(),
                lensIds[i]);
            assertEquals(lensMatter[i], recipe.matterCount(), lensIds[i]);
            assertEquals(energies[i], recipe.energy(), lensIds[i]);
            assertEquals(lensTiers[i], recipe.tier(), lensIds[i]);
            assertEquals(events[i], recipe.event(), lensIds[i]);
            assertEquals(1, recipe.inputCount(), lensIds[i]);
        }

        String[] quarryIds = { "star_quarry_red_dwarf", "star_quarry_yellow_star", "star_quarry_blue_giant",
            "star_quarry_neutron_star", "star_quarry_singularity" };
        String[] quarryInputs = { "scc:star_quarry", "scc:star_quarry_red_dwarf", "scc:star_quarry_yellow_star",
            "scc:star_quarry_blue_giant", "scc:star_quarry_neutron_star" };
        int[] quarryMatter = { 2, 3, 4, 4, 6 };
        SccTier[] quarryTiers = { SccTier.RED_DWARF, SccTier.YELLOW_STAR, SccTier.BLUE_GIANT, SccTier.NEUTRON_STAR,
            SccTier.SINGULARITY };
        for (int i = 0; i < quarryIds.length; i++) {
            ForgeRecipe recipe = ForgeRecipes.byId(quarryIds[i]);
            assertNotNull(recipe, quarryIds[i]);
            assertNotNull(
                recipe.result()
                    .getItem(),
                quarryIds[i]);
            assertEquals(
                quarryInputs[i],
                recipe.input()
                    .label(),
                quarryIds[i]);
            assertEquals(
                matterLabels[i],
                recipe.matter()
                    .label(),
                quarryIds[i]);
            assertSame(
                matters[i],
                recipe.matter()
                    .fixedItem(),
                quarryIds[i]);
            assertEquals(quarryMatter[i], recipe.matterCount(), quarryIds[i]);
            assertEquals(energies[i], recipe.energy(), quarryIds[i]);
            assertEquals(quarryTiers[i], recipe.tier(), quarryIds[i]);
            assertEquals(events[i], recipe.event(), quarryIds[i]);
            assertSame(
                Sky.blockItem(Sky.STAR_QUARRIES[quarryTiers[i].ordinal()]),
                recipe.result()
                    .getItem(),
                quarryIds[i]);
        }
        assertEquals(
            "scc:lens_basic",
            ForgeRecipes.byId("lens_red_dwarf")
                .input()
                .label());
        assertEquals(
            "scc:star_quarry",
            ForgeRecipes.byId("star_quarry_red_dwarf")
                .input()
                .label());
    }

    @Test
    void everyForgingRecipeHasItsOwnIngredientPair() {
        Map<String, String> seen = new HashMap<String, String>();
        for (ForgeRecipe recipe : ForgeRecipes.forging()) {
            String key = recipe.input()
                .label() + "#"
                + recipe.inputCount()
                + "+"
                + recipe.matter()
                    .label()
                + "#"
                + recipe.matterCount();
            String other = seen.put(key, recipe.id());
            assertTrue(other == null, recipe.id() + " shares ingredients with " + other);
            assertNotNull(
                recipe.input()
                    .label(),
                recipe.id() + " input label");
            assertNotNull(
                recipe.matter()
                    .label(),
                recipe.id() + " matter label");
        }
        assertEquals(105, seen.size());
    }

    @Test
    void craftingHasEveryNewSkyRecipeWithItsOwnIngredients() {
        Item cable = new Item();
        Item starForge = new Item();
        Item frame = new Item();
        Item pylon = new Item();
        Item anvil = new Item();
        Item drill = new Item();
        Item blade = new Item();
        Item bow = new Item();
        Item helmet = new Item();
        Item chest = new Item();
        Item legs = new Item();
        Item boots = new Item();
        ForgeRecipes.GameItems items = new ForgeRecipes.GameItems(
            cable,
            starForge,
            frame,
            pylon,
            anvil,
            drill,
            blade,
            bow,
            helmet,
            chest,
            legs,
            boots);
        items.lensBasic = Sky.lens(SccTier.BASIC);
        items.skyHarvester = Sky.blockItem(Sky.SKY_HARVESTER);
        items.bigSkyHarvester = Sky.blockItem(Sky.BIG_SKY_HARVESTER);
        items.hugeSkyHarvester = Sky.blockItem(Sky.HUGE_SKY_HARVESTER);
        items.harvesterMast = Sky.blockItem(Sky.HARVESTER_MAST);
        items.harvesterMirror = Sky.blockItem(Sky.HARVESTER_MIRROR);
        items.quarryBasic = Sky.blockItem(Sky.STAR_QUARRIES[SccTier.BASIC.ordinal()]);
        items.cardVoid = Sky.CARDS[QuarryCardItem.Kind.VOID.ordinal()];
        items.cardSilk = Sky.CARDS[QuarryCardItem.Kind.SILK.ordinal()];
        items.cardFortune = Sky.CARDS[QuarryCardItem.Kind.FORTUNE.ordinal()];
        items.cardOres = Sky.CARDS[QuarryCardItem.Kind.ORES.ordinal()];
        items.cardFluids = Sky.CARDS[QuarryCardItem.Kind.FLUIDS.ordinal()];
        items.cardFill = Sky.CARDS[QuarryCardItem.Kind.FILL.ordinal()];
        items.cardOrbital = Sky.CARDS[QuarryCardItem.Kind.ORBITAL.ordinal()];
        items.cardFilter = Sky.CARDS[QuarryCardItem.Kind.FILTER.ordinal()];
        items.starChart = Sky.STAR_CHART;
        items.surveyTool = Sky.QUARRY_SURVEY_TOOL;
        List<ForgeCrafting.Definition> defs = ForgeRecipes.crafting(items);
        assertEquals(41, defs.size());

        ForgeCrafting.Definition lens = ForgeCrafting.byId(defs, "lens_basic");
        assertNotNull(lens);
        assertEquals(Arrays.asList("AGA", "GIG", "AGA"), lens.pattern());
        assertSame(items.lensBasic, lens.outputItem());
        assertEquals(1, lens.outputCount());
        assertEquals(
            "minecraft:amethyst_shard",
            lens.key()
                .get('A')
                .label());
        assertEquals(
            "minecraft:glass",
            lens.key()
                .get('G')
                .label());
        assertEquals(
            "minecraft:gold_ingot",
            lens.key()
                .get('I')
                .label());

        ForgeCrafting.Definition harvester = ForgeCrafting.byId(defs, "sky_harvester");
        assertNotNull(harvester);
        assertEquals(Arrays.asList("GDG", "ICI", "III"), harvester.pattern());
        assertEquals(
            "minecraft:glass",
            harvester.key()
                .get('G')
                .label());
        assertEquals(
            "minecraft:daylight_detector",
            harvester.key()
                .get('D')
                .label());
        assertEquals(
            "minecraft:iron_ingot",
            harvester.key()
                .get('I')
                .label());
        assertEquals(
            "scc:cable",
            harvester.key()
                .get('C')
                .label());
        assertSame(items.skyHarvester, harvester.outputItem());

        ForgeCrafting.Definition mast = ForgeCrafting.byId(defs, "harvester_mast");
        assertNotNull(mast);
        assertEquals(Arrays.asList("B", "L", "B"), mast.pattern());
        assertEquals(
            "minecraft:iron_bars",
            mast.key()
                .get('B')
                .label());
        assertEquals(
            "minecraft:lightning_rod",
            mast.key()
                .get('L')
                .label());
        assertSame(items.harvesterMast, mast.outputItem());
        assertEquals(2, mast.outputCount());

        ForgeCrafting.Definition quarry = ForgeCrafting.byId(defs, "star_quarry");
        assertNotNull(quarry);
        assertEquals(Arrays.asList("GLG", "IDI", "RPR"), quarry.pattern());
        assertEquals(
            "minecraft:gold_ingot",
            quarry.key()
                .get('G')
                .label());
        assertEquals(
            "minecraft:glowstone",
            quarry.key()
                .get('L')
                .label());
        assertEquals(
            "minecraft:iron_ingot",
            quarry.key()
                .get('I')
                .label());
        assertEquals(
            "scc:destructor",
            quarry.key()
                .get('D')
                .label());
        assertEquals(
            "minecraft:redstone",
            quarry.key()
                .get('R')
                .label());
        assertEquals(
            "minecraft:iron_pickaxe",
            quarry.key()
                .get('P')
                .label());
        assertSame(items.quarryBasic, quarry.outputItem());

        assertShapeless(
            defs,
            "quarry_card_void",
            "minecraft:paper",
            "minecraft:redstone",
            "minecraft:ender_pearl",
            "minecraft:cactus");
        assertShapeless(
            defs,
            "quarry_card_silk",
            "minecraft:paper",
            "minecraft:redstone",
            "minecraft:emerald",
            "minecraft:string",
            "minecraft:string");
        assertShapeless(
            defs,
            "quarry_card_fortune",
            "minecraft:paper",
            "minecraft:redstone",
            "minecraft:diamond",
            "minecraft:lapis_block");
        assertShapeless(
            defs,
            "quarry_card_ores",
            "minecraft:paper",
            "minecraft:redstone",
            "minecraft:raw_iron",
            "minecraft:raw_gold");
        assertShapeless(
            defs,
            "quarry_card_fluids",
            "minecraft:paper",
            "minecraft:redstone",
            "minecraft:bucket",
            "minecraft:sponge");
        assertShapeless(
            defs,
            "quarry_card_fill",
            "minecraft:paper",
            "minecraft:redstone",
            "minecraft:dispenser",
            "minecraft:cobblestone");
        assertShapeless(
            defs,
            "quarry_card_orbital",
            "minecraft:paper",
            "minecraft:redstone",
            "scc:neutronium",
            "scc:neutronium",
            "minecraft:ender_eye",
            "minecraft:diamond_block");
        assertShapeless(
            defs,
            "quarry_card_filter",
            "minecraft:paper",
            "minecraft:redstone",
            "minecraft:comparator",
            "minecraft:hopper");

        ForgeCrafting.Definition chart = ForgeCrafting.byId(defs, "star_chart");
        assertNotNull(chart);
        assertEquals(Arrays.asList(" A ", "GMG", " A "), chart.pattern());
        assertEquals(
            "minecraft:amethyst_shard",
            chart.key()
                .get('A')
                .label());
        assertEquals(
            "minecraft:gold_nugget",
            chart.key()
                .get('G')
                .label());
        assertEquals(
            "minecraft:map",
            chart.key()
                .get('M')
                .label());
        assertSame(items.starChart, chart.outputItem());

        ForgeCrafting.Definition survey = ForgeCrafting.byId(defs, "quarry_survey_tool");
        assertNotNull(survey);
        assertEquals(Arrays.asList(" S ", "ICI", " R "), survey.pattern());
        assertEquals(
            "minecraft:spyglass",
            survey.key()
                .get('S')
                .label());
        assertEquals(
            "minecraft:iron_ingot",
            survey.key()
                .get('I')
                .label());
        assertEquals(
            "minecraft:compass",
            survey.key()
                .get('C')
                .label());
        assertEquals(
            "minecraft:redstone",
            survey.key()
                .get('R')
                .label());
        assertSame(items.surveyTool, survey.outputItem());

        // Every crafting definition uses a distinct multiset of ingredients.
        Map<String, String> signatures = new HashMap<String, String>();
        for (ForgeCrafting.Definition definition : defs) {
            List<String> labels = new ArrayList<String>();
            if (definition.kind() == ForgeCrafting.Kind.SHAPELESS) {
                for (ForgeIngredient ingredient : definition.ingredients()) {
                    assertNotNull(ingredient.label(), definition.id());
                    labels.add(ingredient.label());
                }
            } else {
                for (int row = 0; row < definition.pattern()
                    .size(); row++) {
                    for (int col = 0; col < definition.pattern()
                        .get(row)
                        .length(); col++) {
                        ForgeIngredient ingredient = definition.ingredientAt(row, col);
                        if (ingredient != null) {
                            assertNotNull(ingredient.label(), definition.id());
                            labels.add(ingredient.label());
                        }
                    }
                }
            }
            assertFalse(labels.isEmpty(), definition.id());
            Collections.sort(labels);
            String signature = labels.toString();
            String other = signatures.put(signature, definition.id());
            assertTrue(other == null, definition.id() + " shares ingredients with " + other);
        }
        assertEquals(41, signatures.size());

        // Each sky recipe also has a unique item multiset even when labels fall back.
        Set<Item> skyOutputs = new HashSet<Item>();
        for (String id : Arrays.asList(
            "lens_basic",
            "sky_harvester",
            "harvester_mast",
            "star_quarry",
            "quarry_card_void",
            "quarry_card_silk",
            "quarry_card_fortune",
            "quarry_card_ores",
            "quarry_card_fluids",
            "quarry_card_fill",
            "quarry_card_orbital",
            "quarry_card_filter",
            "star_chart",
            "quarry_survey_tool")) {
            ForgeCrafting.Definition definition = ForgeCrafting.byId(defs, id);
            assertNotNull(definition, id);
            assertTrue(skyOutputs.add(definition.outputItem()), id);
        }
        assertNotNull(Sky.blockItem(Sky.SKY_HARVESTER));
        assertNotNull(Sky.blockItem(Sky.STAR_QUARRIES[SccTier.BASIC.ordinal()]));
    }

    private static void assertShapeless(List<ForgeCrafting.Definition> defs, String id, String... expected) {
        ForgeCrafting.Definition definition = ForgeCrafting.byId(defs, id);
        assertNotNull(definition, id);
        assertEquals(ForgeCrafting.Kind.SHAPELESS, definition.kind(), id);
        List<String> actual = new ArrayList<String>();
        for (ForgeIngredient ingredient : definition.ingredients()) {
            actual.add(ingredient.label());
        }
        List<String> want = new ArrayList<String>(Arrays.asList(expected));
        Collections.sort(actual);
        Collections.sort(want);
        assertEquals(want, actual, id);
    }
}
