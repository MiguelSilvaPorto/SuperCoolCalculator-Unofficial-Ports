package io.github.miguelsilvaporto.sccport.forge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.config.Configuration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.miguelsilvaporto.sccport.gear.StellarModule;
import io.github.miguelsilvaporto.sccport.gear.StellarModuleItem;
import io.github.miguelsilvaporto.sccport.tier.SccRecipes;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tier.TierItems;

class ForgeRecipesTest {

    @Test
    void forgingTableHasEveryImplementedReaction() {
        List<ForgeRecipe> recipes = ForgeRecipes.forging();
        assertEquals(100, recipes.size());
        Set<String> ids = new HashSet<String>();
        for (ForgeRecipe recipe : recipes) {
            assertTrue(ids.add(recipe.id()), "duplicate id " + recipe.id());
            assertNotNull(recipe.input());
            assertNotNull(recipe.matter());
            assertNotNull(recipe.result());
            assertTrue(recipe.energy() > 0L);
            assertNotNull(recipe.tier());
            assertNotNull(recipe.event());
        }
        String[] steps = { "upgrade_basic_to_red_dwarf", "upgrade_red_dwarf_to_yellow_star",
            "upgrade_yellow_star_to_blue_giant", "upgrade_blue_giant_to_neutron_star",
            "upgrade_neutron_star_to_singularity" };
        Item[] stepOutputs = { TierItems.UPGRADE_BASIC_TO_RED_DWARF, TierItems.UPGRADE_RED_DWARF_TO_YELLOW_STAR,
            TierItems.UPGRADE_YELLOW_STAR_TO_BLUE_GIANT, TierItems.UPGRADE_BLUE_GIANT_TO_NEUTRON_STAR,
            TierItems.UPGRADE_NEUTRON_STAR_TO_SINGULARITY };
        Item[] matters = { ForgeMaterials.RED_DWARF_EMBER, ForgeMaterials.SUN_CORE, ForgeMaterials.BLUE_PLASMA,
            ForgeMaterials.NEUTRONIUM, ForgeMaterials.DARK_MATTER };
        String[] matterIds = { "scc:red_dwarf_ember", "scc:sun_core", "scc:blue_plasma", "scc:neutronium",
            "scc:dark_matter" };
        int[] matterCounts = { 2, 2, 2, 2, 4 };
        long[] energies = { 20000L, 80000L, 320000L, 1280000L, 5120000L };
        SccTier[] tiers = { SccTier.RED_DWARF, SccTier.YELLOW_STAR, SccTier.BLUE_GIANT, SccTier.NEUTRON_STAR,
            SccTier.SINGULARITY };
        ForgeRecipe.Event[] events = { ForgeRecipe.Event.NORMAL, ForgeRecipe.Event.NORMAL, ForgeRecipe.Event.NORMAL,
            ForgeRecipe.Event.SUPERNOVA, ForgeRecipe.Event.COLLAPSE };
        for (int i = 0; i < steps.length; i++) {
            ForgeRecipe recipe = ForgeRecipes.byId(steps[i]);
            assertNotNull(recipe, steps[i]);
            assertSame(
                stepOutputs[i],
                recipe.result()
                    .getItem(),
                steps[i]);
            assertEquals(1, recipe.inputCount());
            assertEquals(
                "minecraft:redstone_block",
                recipe.input()
                    .label(),
                steps[i]);
            assertSame(
                matters[i],
                recipe.matter()
                    .fixedItem(),
                steps[i]);
            assertEquals(
                matterIds[i],
                recipe.matter()
                    .label(),
                steps[i]);
            assertEquals(matterCounts[i], recipe.matterCount(), steps[i]);
            assertEquals(energies[i], recipe.energy(), steps[i]);
            assertEquals(tiers[i], recipe.tier(), steps[i]);
            assertEquals(events[i], recipe.event(), steps[i]);
        }

        ForgeRecipe steel = ForgeRecipes.byId("stellar_steel_ingot");
        assertNotNull(steel);
        assertEquals(
            "minecraft:netherite_ingot",
            steel.input()
                .label());
        assertEquals(1, steel.inputCount());
        assertSame(
            ForgeMaterials.RED_DWARF_EMBER,
            steel.matter()
                .fixedItem());
        assertEquals(4, steel.matterCount());
        assertSame(
            ForgeMaterials.STELLAR_STEEL_INGOT,
            steel.result()
                .getItem());
        assertEquals(120000L, steel.energy());
        assertEquals(SccTier.RED_DWARF, steel.tier());
        assertEquals(ForgeRecipe.Event.NORMAL, steel.event());

        assertSeed(
            "red_dwarf_seed",
            ForgeMaterials.PROTOSTAR_SHELL,
            ForgeMaterials.RED_DWARF_EMBER,
            4,
            ForgeMaterials.RED_DWARF_SEED,
            20000L,
            SccTier.RED_DWARF);
        assertSeed(
            "yellow_star_seed",
            ForgeMaterials.RED_DWARF_SEED,
            ForgeMaterials.SUN_CORE,
            4,
            ForgeMaterials.YELLOW_STAR_SEED,
            80000L,
            SccTier.YELLOW_STAR);
        assertSeed(
            "blue_giant_seed",
            ForgeMaterials.YELLOW_STAR_SEED,
            ForgeMaterials.BLUE_PLASMA,
            4,
            ForgeMaterials.BLUE_GIANT_SEED,
            320000L,
            SccTier.BLUE_GIANT);

        String[] coreIds = { "star_core_red_dwarf", "star_core_yellow_star", "star_core_blue_giant",
            "star_core_neutron_star", "star_core_singularity" };
        Item[] coreOutputs = { ForgeMaterials.STAR_CORE_RED_DWARF, ForgeMaterials.STAR_CORE_YELLOW_STAR,
            ForgeMaterials.STAR_CORE_BLUE_GIANT, ForgeMaterials.STAR_CORE_NEUTRON_STAR,
            ForgeMaterials.STAR_CORE_SINGULARITY };
        long[] coreEnergies = { 80000L, 240000L, 640000L, 1600000L, 4000000L };
        ForgeRecipe.Event[] coreEvents = { ForgeRecipe.Event.NORMAL, ForgeRecipe.Event.NORMAL, ForgeRecipe.Event.NORMAL,
            ForgeRecipe.Event.SUPERNOVA, ForgeRecipe.Event.COLLAPSE };
        for (int i = 0; i < coreIds.length; i++) {
            ForgeRecipe recipe = ForgeRecipes.byId(coreIds[i]);
            assertNotNull(recipe, coreIds[i]);
            assertSame(
                ForgeMaterials.STELLAR_STEEL_INGOT,
                recipe.input()
                    .fixedItem(),
                coreIds[i]);
            assertEquals(2, recipe.inputCount(), coreIds[i]);
            assertSame(
                matters[i],
                recipe.matter()
                    .fixedItem(),
                coreIds[i]);
            assertEquals(4, recipe.matterCount(), coreIds[i]);
            assertSame(
                coreOutputs[i],
                recipe.result()
                    .getItem(),
                coreIds[i]);
            assertEquals(coreEnergies[i], recipe.energy(), coreIds[i]);
            assertEquals(tiers[i], recipe.tier(), coreIds[i]);
            assertEquals(coreEvents[i], recipe.event(), coreIds[i]);
        }

        int moduleCount = 0;
        for (StellarModule module : StellarModule.values()) {
            ForgeRecipe recipe = ForgeRecipes.byId("stellar_module_" + module.id);
            assertNotNull(recipe, module.id);
            moduleCount++;
            assertEquals(1, recipe.inputCount(), module.id);
            assertEquals(2, recipe.matterCount(), module.id);
            assertTrue(
                recipe.result()
                    .getItem() instanceof StellarModuleItem,
                module.id);
            assertEquals(
                module,
                ((StellarModuleItem) recipe.result()
                    .getItem()).module(),
                module.id);
            assertEquals(1, recipe.result().stackSize);
            assertEquals(
                module.forgeTier == 1 ? 40000L : module.forgeTier == 2 ? 120000L : 400000L,
                recipe.energy(),
                module.id);
            assertEquals(ForgeRecipe.Event.NORMAL, recipe.event(), module.id);
            assertSame(
                module.forgeTier == 1 ? matters[0] : module.forgeTier == 2 ? matters[1] : matters[2],
                recipe.matter()
                    .fixedItem(),
                module.id);
        }
        assertEquals(20, moduleCount);
        assertEquals(
            ForgeMaterials.BLUE_PLASMA,
            ForgeRecipes.byId("stellar_module_armor_breaker")
                .matter()
                .fixedItem());
        assertEquals(
            "minecraft:netherite_scrap",
            ForgeRecipes.byId("stellar_module_armor_breaker")
                .input()
                .label());
        assertEquals(
            "minecraft:honey_bottle",
            ForgeRecipes.byId("stellar_module_detox")
                .input()
                .label());
        assertEquals(
            "minecraft:spyglass",
            ForgeRecipes.byId("stellar_module_star_sight")
                .input()
                .label());
        assertEquals(
            "minecraft:scaffolding",
            ForgeRecipes.byId("stellar_module_step_assist")
                .input()
                .label());
        assertEquals(
            "minecraft:nautilus_shell",
            ForgeRecipes.byId("stellar_module_water_breathing")
                .input()
                .label());
        assertEquals(
            "minecraft:lily_pad",
            ForgeRecipes.byId("stellar_module_water_walk")
                .input()
                .label());
    }

    private static void assertSeed(String id, Item workItem, Item matterItem, int matterCount, Item resultItem,
        long energy, SccTier tier) {
        ForgeRecipe recipe = ForgeRecipes.byId(id);
        assertNotNull(recipe, id);
        assertSame(
            workItem,
            recipe.input()
                .fixedItem(),
            id);
        assertEquals(1, recipe.inputCount(), id);
        assertSame(
            matterItem,
            recipe.matter()
                .fixedItem(),
            id);
        assertEquals(matterCount, recipe.matterCount(), id);
        assertSame(
            resultItem,
            recipe.result()
                .getItem(),
            id);
        assertEquals(energy, recipe.energy(), id);
        assertEquals(tier, recipe.tier(), id);
        assertEquals(ForgeRecipe.Event.NORMAL, recipe.event(), id);
    }

    @Test
    void matchingSetsRoutingAndAssemblyFollowTheOriginalRules() {
        ForgeRecipe seed = ForgeRecipes.byId("red_dwarf_seed");
        ItemStack work = new ItemStack(ForgeMaterials.PROTOSTAR_SHELL, 5);
        ItemStack matter = new ItemStack(ForgeMaterials.RED_DWARF_EMBER, 9);
        assertSame(seed, ForgeRecipes.find(work, matter));
        assertEquals(2, seed.sets(work, matter, 64));
        assertEquals(1, seed.sets(work, matter, 1));
        assertEquals(0, seed.sets(new ItemStack(ForgeMaterials.PROTOSTAR_SHELL, 0), matter, 64));
        assertEquals(0, seed.sets(work, new ItemStack(ForgeMaterials.SUN_CORE, 9), 64));
        assertNull(ForgeRecipes.find(work, new ItemStack(ForgeMaterials.SUN_CORE, 9)));
        assertNull(ForgeRecipes.find(null, matter));
        assertNull(ForgeRecipes.find(work, null));

        ItemStack steel = new ItemStack(ForgeMaterials.STELLAR_STEEL_INGOT, 5);
        ItemStack sun = new ItemStack(ForgeMaterials.SUN_CORE, 9);
        ForgeRecipe core = ForgeRecipes.find(steel, sun);
        assertNotNull(core);
        assertEquals("star_core_yellow_star", core.id());
        assertEquals(2, core.sets(steel, sun, 64));

        assertTrue(ForgeRecipes.isStarMatter(new ItemStack(ForgeMaterials.DARK_MATTER, 1)));
        assertFalse(ForgeRecipes.isStarMatter(new ItemStack(ForgeMaterials.STELLAR_STEEL_INGOT, 1)));
        assertTrue(ForgeRecipes.acceptsMatter(new ItemStack(ForgeMaterials.NEUTRONIUM, 1)));
        assertFalse(ForgeRecipes.acceptsMatter(new ItemStack(ForgeMaterials.STELLAR_STEEL_INGOT, 1)));
        assertTrue(ForgeRecipes.forgeable(new ItemStack(ForgeMaterials.PROTOSTAR_SHELL, 1)));
        assertTrue(ForgeRecipes.forgeable(new ItemStack(ForgeMaterials.STELLAR_STEEL_INGOT, 1)));
        assertFalse(ForgeRecipes.forgeable(new ItemStack(ForgeMaterials.DARK_MATTER, 1)));
        assertTrue(ForgeRecipes.pairs(work, matter));
        assertFalse(ForgeRecipes.pairs(work, new ItemStack(ForgeMaterials.SUN_CORE, 1)));
        assertFalse(ForgeRecipes.pairs(null, matter));

        ItemStack named = new ItemStack(ForgeMaterials.PROTOSTAR_SHELL, 1);
        named.setStackDisplayName("Named Shell");
        NBTTagCompound blockTag = new NBTTagCompound();
        blockTag.setInteger("Energy", 77);
        named.getTagCompound()
            .setTag("BlockEntityTag", blockTag);
        ItemStack assembled = seed.assemble(named);
        assertEquals(ForgeMaterials.RED_DWARF_SEED, assembled.getItem());
        assertEquals(1, assembled.stackSize);
        assertEquals(
            "Named Shell",
            assembled.getTagCompound()
                .getCompoundTag("display")
                .getString("Name"));
        assertEquals(
            77,
            assembled.getTagCompound()
                .getCompoundTag("BlockEntityTag")
                .getInteger("Energy"));
        blockTag.setInteger("Energy", 88);
        assertEquals(
            77,
            assembled.getTagCompound()
                .getCompoundTag("BlockEntityTag")
                .getInteger("Energy"));
        ItemStack plain = seed.assemble(new ItemStack(ForgeMaterials.PROTOSTAR_SHELL, 1));
        assertNull(plain.getTagCompound());
        ItemStack resultCopy = seed.result();
        resultCopy.stackSize = 9;
        assertEquals(1, seed.result().stackSize);
    }

    @Test
    void ingredientMatchingResolvesRegistryThenFallback() {
        ForgeIngredient fixed = ForgeIngredient.item("scc:shard", ForgeMaterials.STAR_SHARD);
        assertSame(ForgeMaterials.STAR_SHARD, fixed.sampleItem());
        assertTrue(fixed.matches(new ItemStack(ForgeMaterials.STAR_SHARD, 1)));
        assertFalse(fixed.matches(new ItemStack(ForgeMaterials.DARK_MATTER, 1)));
        assertFalse(fixed.matches(null));
        assertFalse(fixed.matches(new ItemStack(ForgeMaterials.STAR_SHARD, 0)));
        assertSame(ForgeMaterials.STAR_SHARD, fixed.forgeValue());

        Item fallback = ForgeMaterials.DARK_MATTER;
        ForgeIngredient fallbackOnly = ForgeIngredient.compat("test:fallback", null, fallback);
        assertTrue(fallbackOnly.matches(new ItemStack(fallback, 1)));
        assertEquals(fallback, fallbackOnly.forgeValue());

        Item modern = ForgeTestRegistry.register(new Item(), "scc_forge_test:modern_ingredient");
        ForgeIngredient compat = ForgeIngredient
            .compat("test:modern", null, fallback, "scc_forge_test:modern_ingredient");
        assertTrue(compat.matches(new ItemStack(modern, 1)));
        assertFalse(compat.matches(new ItemStack(fallback, 1)));
        assertSame(modern, compat.forgeValue());
        assertSame(modern, compat.sampleItem());

        assertThrows(IllegalArgumentException.class, () -> ForgeIngredient.item("bad", null));
        assertThrows(IllegalArgumentException.class, () -> ForgeIngredient.compat(null, null, fallback));
        assertEquals("scc:shard", fixed.label());
    }

    @Test
    void craftingTableRecipesMatchTheOriginalTable(@TempDir Path dir) {
        Item[] dummy = new Item[12];
        for (int i = 0; i < dummy.length; i++) {
            dummy[i] = new Item();
        }
        ForgeRecipes.GameItems items = new ForgeRecipes.GameItems(
            dummy[0],
            dummy[1],
            dummy[2],
            dummy[3],
            dummy[4],
            dummy[5],
            dummy[6],
            dummy[7],
            dummy[8],
            dummy[9],
            dummy[10],
            dummy[11]);
        List<ForgeCrafting.Definition> defs = ForgeRecipes.crafting(items);
        assertEquals(41, defs.size());
        Map<String, Integer> counts = new LinkedHashMap<String, Integer>();
        counts.put("stellar_cradle", 1);
        counts.put("confinement_coil", 1);
        counts.put("cradle_deck", 2);
        counts.put("cradle_obelisk", 2);
        counts.put("mini_sun", 1);
        counts.put("star_forge", 1);
        counts.put("star_forge_frame", 4);
        counts.put("focus_pylon", 1);
        counts.put("star_anvil", 1);
        counts.put("protostar_shell", 1);
        counts.put("forge_overclock", 1);
        counts.put("forge_regulator", 1);
        counts.put("red_dwarf_ember_from_star_shards", 1);
        counts.put("solar_prism", 1);
        counts.put("plasma_prism", 1);
        counts.put("pulsar_prism", 1);
        counts.put("horizon_prism", 1);
        counts.put("omni_mining_upgrade", 1);
        counts.put("stellar_drill", 1);
        counts.put("stellar_blade", 1);
        counts.put("stellar_bow", 1);
        counts.put("star_shield", 1);
        counts.put("stellar_exo_helmet", 1);
        counts.put("stellar_exo_chestplate", 1);
        counts.put("stellar_exo_leggings", 1);
        counts.put("stellar_exo_boots", 1);
        counts.put("lens_basic", 1);
        counts.put("sky_harvester", 1);
        counts.put("harvester_mast", 2);
        counts.put("harvester_mirror", 4);
        counts.put("star_quarry", 1);
        counts.put("quarry_card_void", 1);
        counts.put("quarry_card_silk", 1);
        counts.put("quarry_card_fortune", 1);
        counts.put("quarry_card_ores", 1);
        counts.put("quarry_card_fluids", 1);
        counts.put("quarry_card_fill", 1);
        counts.put("quarry_card_orbital", 1);
        counts.put("quarry_card_filter", 1);
        counts.put("star_chart", 1);
        counts.put("quarry_survey_tool", 1);
        Set<String> ids = new HashSet<String>();
        for (ForgeCrafting.Definition definition : defs) {
            assertTrue(ids.add(definition.id()), definition.id());
            assertTrue(counts.containsKey(definition.id()), definition.id());
            assertEquals(
                counts.get(definition.id())
                    .intValue(),
                definition.outputCount(),
                definition.id());
        }
        assertEquals(counts.keySet(), ids);
        assertEquals(
            ForgeCrafting.Kind.SHAPELESS,
            ForgeCrafting.byId(defs, "stellar_blade")
                .kind());
        ForgeCrafting.Definition shield = ForgeCrafting.byId(defs, "star_shield");
        assertNotNull(shield);
        assertEquals(Arrays.asList("GSG", "GHG", " S "), shield.pattern());
        assertEquals(
            "minecraft:shield",
            shield.key()
                .get('H')
                .label());
        assertEquals(
            "scc:stellar_steel_ingot",
            shield.key()
                .get('S')
                .label());
        assertEquals(
            "minecraft:gold_ingot",
            shield.key()
                .get('G')
                .label());

        ForgeCrafting.Definition forge = ForgeCrafting.byId(defs, "star_forge");
        assertEquals(Arrays.asList("OSO", "DBD", "OCO"), forge.pattern());
        assertEquals(
            "minecraft:obsidian",
            forge.key()
                .get('O')
                .label());
        assertEquals(
            "minecraft:nether_star",
            forge.key()
                .get('S')
                .label());
        assertEquals(
            "minecraft:diamond",
            forge.key()
                .get('D')
                .label());
        assertEquals(
            "minecraft:blast_furnace",
            forge.key()
                .get('B')
                .label());
        assertEquals(
            "scc:cable",
            forge.key()
                .get('C')
                .label());
        assertSame(
            forge.key()
                .get('O'),
            forge.ingredientAt(0, 0));

        ForgeCrafting.Definition frame = ForgeCrafting.byId(defs, "star_forge_frame");
        assertEquals(Arrays.asList("ISI", "S S", "ISI"), frame.pattern());
        assertEquals(
            "minecraft:smooth_stone",
            frame.key()
                .get('S')
                .label());
        assertEquals(
            "minecraft:iron_ingot",
            frame.key()
                .get('I')
                .label());
        assertNull(frame.ingredientAt(1, 1));

        ForgeCrafting.Definition pylon = ForgeCrafting.byId(defs, "focus_pylon");
        assertEquals(Arrays.asList(" A ", "GRG", " I "), pylon.pattern());
        assertEquals(
            "minecraft:amethyst_shard",
            pylon.key()
                .get('A')
                .label());
        assertEquals(
            "minecraft:glass",
            pylon.key()
                .get('G')
                .label());
        assertEquals(
            "minecraft:lightning_rod",
            pylon.key()
                .get('R')
                .label());
        assertEquals(
            "minecraft:iron_block",
            pylon.key()
                .get('I')
                .label());

        ForgeCrafting.Definition anvil = ForgeCrafting.byId(defs, "star_anvil");
        assertEquals(Arrays.asList("SSS", " A ", "OOO"), anvil.pattern());
        assertEquals(
            "scc:stellar_steel_ingot",
            anvil.key()
                .get('S')
                .label());
        assertEquals(
            "minecraft:anvil",
            anvil.key()
                .get('A')
                .label());
        assertEquals(
            "minecraft:obsidian",
            anvil.key()
                .get('O')
                .label());

        assertEquals(
            "minecraft:redstone_block",
            ForgeCrafting.byId(defs, "protostar_shell")
                .key()
                .get('R')
                .label());
        assertEquals(
            "scc:sun_core",
            ForgeCrafting.byId(defs, "forge_overclock")
                .key()
                .get('S')
                .label());
        assertEquals(
            "scc:blue_plasma",
            ForgeCrafting.byId(defs, "forge_regulator")
                .key()
                .get('B')
                .label());

        ForgeCrafting.Definition shards = ForgeCrafting.byId(defs, "red_dwarf_ember_from_star_shards");
        assertEquals(ForgeCrafting.Kind.SHAPELESS, shards.kind());
        assertEquals(
            9,
            shards.ingredients()
                .size());
        for (ForgeIngredient ingredient : shards.ingredients()) {
            assertEquals("scc:star_shard", ingredient.label());
        }

        assertShapeless(defs, "solar_prism", 8);
        assertShapeless(defs, "plasma_prism", 9);
        assertShapeless(defs, "pulsar_prism", 9);
        assertShapeless(defs, "horizon_prism", 9);
        Map<String, Integer> solar = labelCounts(ForgeCrafting.byId(defs, "solar_prism"));
        assertEquals(
            4,
            solar.get("scc:sun_core")
                .intValue());
        assertEquals(
            3,
            solar.get("minecraft:blaze_powder")
                .intValue());
        assertEquals(
            1,
            solar.get("minecraft:blaze_rod")
                .intValue());
        Map<String, Integer> plasma = labelCounts(ForgeCrafting.byId(defs, "plasma_prism"));
        assertEquals(
            8,
            plasma.get("scc:blue_plasma")
                .intValue());
        assertEquals(
            1,
            plasma.get("minecraft:dragon_breath")
                .intValue());
        Map<String, Integer> pulsar = labelCounts(ForgeCrafting.byId(defs, "pulsar_prism"));
        assertEquals(
            8,
            pulsar.get("scc:neutronium")
                .intValue());
        assertEquals(
            1,
            pulsar.get("minecraft:echo_shard")
                .intValue());
        Map<String, Integer> horizon = labelCounts(ForgeCrafting.byId(defs, "horizon_prism"));
        assertEquals(
            8,
            horizon.get("scc:dark_matter")
                .intValue());
        assertEquals(
            1,
            horizon.get("scc:chronon")
                .intValue());

        ForgeCrafting.Definition omni = ForgeCrafting.byId(defs, "omni_mining_upgrade");
        assertEquals(Arrays.asList("XSX", "NCN", "XSX"), omni.pattern());
        assertSame(TierItems.OMNI_MINING_UPGRADE, omni.outputItem());
        assertEquals(
            "minecraft:netherite_ingot",
            omni.key()
                .get('X')
                .label());
        assertEquals(
            "scc:stellar_steel_ingot",
            omni.key()
                .get('S')
                .label());
        assertEquals(
            "scc:neutronium",
            omni.key()
                .get('N')
                .label());
        assertEquals(
            "scc:star_core_neutron_star",
            omni.key()
                .get('C')
                .label());

        ForgeCrafting.Definition drill = ForgeCrafting.byId(defs, "stellar_drill");
        assertEquals(ForgeCrafting.Kind.SHAPELESS, drill.kind());
        assertEquals(
            5,
            drill.ingredients()
                .size());
        Map<String, Integer> drillLabels = labelCounts(drill);
        assertEquals(
            2,
            drillLabels.get("scc:stellar_steel_ingot")
                .intValue());
        assertEquals(
            1,
            drillLabels.get("minecraft:netherite_pickaxe")
                .intValue());
        assertEquals(
            1,
            drillLabels.get("minecraft:netherite_axe")
                .intValue());
        assertEquals(
            1,
            drillLabels.get("minecraft:netherite_shovel")
                .intValue());
        assertEquals(
            1,
            labelCounts(ForgeCrafting.byId(defs, "stellar_blade")).get("minecraft:netherite_sword")
                .intValue());
        assertEquals(
            1,
            labelCounts(ForgeCrafting.byId(defs, "stellar_bow")).get("minecraft:bow")
                .intValue());
        assertEquals(
            1,
            labelCounts(ForgeCrafting.byId(defs, "stellar_bow")).get("minecraft:netherite_ingot")
                .intValue());
        String[] exoLabels = { "minecraft:netherite_helmet", "minecraft:netherite_chestplate",
            "minecraft:netherite_leggings", "minecraft:netherite_boots" };
        String[] exoIds = { "stellar_exo_helmet", "stellar_exo_chestplate", "stellar_exo_leggings",
            "stellar_exo_boots" };
        for (int i = 0; i < exoIds.length; i++) {
            ForgeCrafting.Definition exo = ForgeCrafting.byId(defs, exoIds[i]);
            assertEquals(
                3,
                exo.ingredients()
                    .size());
            assertEquals(
                2,
                labelCounts(exo).get("scc:stellar_steel_ingot")
                    .intValue());
            assertEquals(
                1,
                labelCounts(exo).get(exoLabels[i])
                    .intValue());
        }

        try {
            java.lang.reflect.Field homeField = cpw.mods.fml.relauncher.FMLInjectionData.class
                .getDeclaredField("minecraftHome");
            homeField.setAccessible(true);
            Object oldHome = homeField.get(null);
            homeField.set(null, dir.toFile());
            try {
                Configuration config = new Configuration(
                    dir.resolve("forge.cfg")
                        .toFile());
                config.load();
                config.get(SccRecipes.CATEGORY, "star_forge", true)
                    .set(false);
                List<ForgeCrafting.Definition> enabled = ForgeCrafting.enabled(config, defs);
                assertEquals(40, enabled.size());
                assertNull(ForgeCrafting.byId(enabled, "star_forge"));
                assertEquals(
                    41,
                    ForgeCrafting.enabled(null, defs)
                        .size());
            } finally {
                homeField.set(null, oldHome);
            }
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    private static void assertShapeless(List<ForgeCrafting.Definition> defs, String id, int ingredients) {
        ForgeCrafting.Definition definition = ForgeCrafting.byId(defs, id);
        assertNotNull(definition, id);
        assertEquals(ForgeCrafting.Kind.SHAPELESS, definition.kind(), id);
        assertEquals(
            ingredients,
            definition.ingredients()
                .size(),
            id);
    }

    private static Map<String, Integer> labelCounts(ForgeCrafting.Definition definition) {
        Map<String, Integer> counts = new LinkedHashMap<String, Integer>();
        List<ForgeIngredient> list = new ArrayList<ForgeIngredient>();
        if (definition.kind() == ForgeCrafting.Kind.SHAPELESS) {
            list.addAll(definition.ingredients());
        } else {
            for (int row = 0; row < definition.pattern()
                .size(); row++) {
                for (int column = 0; column < definition.pattern()
                    .get(row)
                    .length(); column++) {
                    ForgeIngredient ingredient = definition.ingredientAt(row, column);
                    if (ingredient != null) {
                        list.add(ingredient);
                    }
                }
            }
        }
        for (ForgeIngredient ingredient : list) {
            String label = ingredient.label();
            Integer current = counts.get(label);
            counts.put(label, current == null ? 1 : current + 1);
        }
        return counts;
    }

    @Test
    void everyForgingRecipeIsFoundByItsOwnIngredients() {
        for (ForgeRecipe recipe : ForgeRecipes.forging()) {
            net.minecraft.item.ItemStack work = new net.minecraft.item.ItemStack(
                recipe.input()
                    .sampleItem(),
                recipe.inputCount());
            net.minecraft.item.ItemStack matter = new net.minecraft.item.ItemStack(
                recipe.matter()
                    .sampleItem(),
                recipe.matterCount());
            for (ForgeRecipe other : ForgeRecipes.forging()) {
                if (other != recipe && other.matches(work, matter)) {
                    throw new AssertionError(recipe.id() + " and " + other.id() + " are made of the same things");
                }
            }
        }
    }

    @Test
    void machineAndStorageTierForgingRowsAreRegisteredWithTheOriginalCosts() {
        String[] families = { "breaking_calculator", "processing_calculator", "transfer_calculator", "item_storage",
            "fluid_storage", "energy_storage" };
        SccTier[] tiers = { SccTier.RED_DWARF, SccTier.YELLOW_STAR, SccTier.BLUE_GIANT, SccTier.NEUTRON_STAR,
            SccTier.SINGULARITY };
        Item[] matters = { ForgeMaterials.RED_DWARF_EMBER, ForgeMaterials.SUN_CORE, ForgeMaterials.BLUE_PLASMA,
            ForgeMaterials.NEUTRONIUM, ForgeMaterials.DARK_MATTER };
        int[] matterCounts = { 2, 2, 2, 2, 4 };
        long[] energies = { 20000L, 80000L, 320000L, 1280000L, 5120000L };
        ForgeRecipe.Event[] events = { ForgeRecipe.Event.NORMAL, ForgeRecipe.Event.NORMAL, ForgeRecipe.Event.NORMAL,
            ForgeRecipe.Event.SUPERNOVA, ForgeRecipe.Event.COLLAPSE };
        for (String family : families) {
            String previous = family;
            for (int i = 0; i < tiers.length; i++) {
                String id = family + "_" + tiers[i].id();
                ForgeRecipe recipe = ForgeRecipes.byId(id);
                assertNotNull(recipe, id);
                assertEquals(
                    "scc:" + previous,
                    recipe.input()
                        .label(),
                    id);
                assertEquals(1, recipe.inputCount(), id);
                assertSame(
                    matters[i],
                    recipe.matter()
                        .fixedItem(),
                    id);
                assertEquals(matterCounts[i], recipe.matterCount(), id);
                assertEquals(energies[i], recipe.energy(), id);
                assertEquals(tiers[i], recipe.tier(), id);
                assertEquals(events[i], recipe.event(), id);
                assertNotNull(
                    recipe.result()
                        .getItem(),
                    id);
                previous = id;
            }
        }
    }

    @Test
    void crafterForgingRowsMatchTheOriginalTable() {
        String[] calcIds = { "calculation_crafter_red_dwarf", "calculation_crafter_yellow_star",
            "calculation_crafter_blue_giant", "calculation_crafter_neutron_star", "calculation_crafter_singularity" };
        SccTier[] calcTiers = { SccTier.RED_DWARF, SccTier.YELLOW_STAR, SccTier.BLUE_GIANT, SccTier.NEUTRON_STAR,
            SccTier.SINGULARITY };
        Item[] calcMatters = { ForgeMaterials.RED_DWARF_EMBER, ForgeMaterials.SUN_CORE, ForgeMaterials.BLUE_PLASMA,
            ForgeMaterials.NEUTRONIUM, ForgeMaterials.DARK_MATTER };
        int[] calcMatterCounts = { 2, 2, 2, 2, 4 };
        long[] calcEnergies = { 20000L, 80000L, 320000L, 1280000L, 5120000L };
        ForgeRecipe.Event[] calcEvents = { ForgeRecipe.Event.NORMAL, ForgeRecipe.Event.NORMAL, ForgeRecipe.Event.NORMAL,
            ForgeRecipe.Event.SUPERNOVA, ForgeRecipe.Event.COLLAPSE };
        Item previous = null;
        for (int i = 0; i < calcIds.length; i++) {
            ForgeRecipe recipe = ForgeRecipes.byId(calcIds[i]);
            assertNotNull(recipe, calcIds[i]);
            if (previous == null) {
                assertEquals(
                    "scc:calculation_crafter",
                    recipe.input()
                        .label(),
                    calcIds[i]);
            } else {
                assertSame(
                    previous,
                    recipe.input()
                        .sampleItem(),
                    calcIds[i] + " chains from the previous crafter");
            }
            assertSame(
                calcMatters[i],
                recipe.matter()
                    .fixedItem(),
                calcIds[i]);
            assertEquals(calcMatterCounts[i], recipe.matterCount(), calcIds[i]);
            assertEquals(calcEnergies[i], recipe.energy(), calcIds[i]);
            assertEquals(calcTiers[i], recipe.tier(), calcIds[i]);
            assertEquals(calcEvents[i], recipe.event(), calcIds[i]);
            assertEquals(1, recipe.result().stackSize, calcIds[i]);
            previous = recipe.result()
                .getItem();
        }

        ForgeRecipe bigBase = ForgeRecipes.byId("big_calculation_crafter");
        assertNotNull(bigBase);
        assertEquals(
            "scc:calculation_crafter",
            bigBase.input()
                .label());
        assertSame(
            ForgeMaterials.SUN_CORE,
            bigBase.matter()
                .fixedItem());
        assertEquals(8, bigBase.matterCount());
        assertEquals(100000L, bigBase.energy());
        assertEquals(SccTier.YELLOW_STAR, bigBase.tier());
        assertEquals(ForgeRecipe.Event.NORMAL, bigBase.event());
        String[] bigIds = { "big_calculation_crafter_red_dwarf", "big_calculation_crafter_yellow_star",
            "big_calculation_crafter_blue_giant", "big_calculation_crafter_neutron_star",
            "big_calculation_crafter_singularity" };
        int[] bigMatterCounts = { 18, 18, 18, 18, 36 };
        long[] bigEnergies = { 180000L, 720000L, 2880000L, 11520000L, 46080000L };
        previous = bigBase.result()
            .getItem();
        previous = assertLadder(bigIds, previous, calcMatters, calcTiers, bigMatterCounts, bigEnergies, null);

        ForgeRecipe hugeBase = ForgeRecipes.byId("huge_calculation_crafter");
        assertNotNull(hugeBase);
        assertEquals(
            "scc:big_calculation_crafter",
            hugeBase.input()
                .label());
        assertSame(
            ForgeMaterials.BLUE_PLASMA,
            hugeBase.matter()
                .fixedItem());
        assertEquals(8, hugeBase.matterCount());
        assertEquals(400000L, hugeBase.energy());
        assertEquals(SccTier.BLUE_GIANT, hugeBase.tier());
        assertEquals(ForgeRecipe.Event.NORMAL, hugeBase.event());
        String[] hugeIds = { "huge_calculation_crafter_red_dwarf", "huge_calculation_crafter_yellow_star",
            "huge_calculation_crafter_blue_giant", "huge_calculation_crafter_neutron_star",
            "huge_calculation_crafter_singularity" };
        int[] hugeMatterCounts = { 50, 50, 50, 50, 64 };
        long[] hugeEnergies = { 500000L, 2000000L, 8000000L, 32000000L, 128000000L };
        previous = hugeBase.result()
            .getItem();
        assertLadder(hugeIds, previous, calcMatters, calcTiers, hugeMatterCounts, hugeEnergies, null);
    }

    private static Item assertLadder(String[] ids, Item previous, Item[] matters, SccTier[] tiers, int[] counts,
        long[] energies, ForgeRecipe.Event[] events) {
        Item current = previous;
        for (int i = 0; i < ids.length; i++) {
            ForgeRecipe recipe = ForgeRecipes.byId(ids[i]);
            assertNotNull(recipe, ids[i]);
            assertSame(
                current,
                recipe.input()
                    .sampleItem(),
                ids[i] + " chains from the previous crafter");
            assertSame(
                matters[i],
                recipe.matter()
                    .fixedItem(),
                ids[i]);
            assertEquals(counts[i], recipe.matterCount(), ids[i]);
            assertEquals(energies[i], recipe.energy(), ids[i]);
            assertEquals(tiers[i], recipe.tier(), ids[i]);
            assertSame(ForgeRecipe.Event.NORMAL, events == null ? ForgeRecipe.Event.NORMAL : events[i], ids[i]);
            assertEquals(1, recipe.result().stackSize, ids[i]);
            current = recipe.result()
                .getItem();
        }
        return current;
    }
}
