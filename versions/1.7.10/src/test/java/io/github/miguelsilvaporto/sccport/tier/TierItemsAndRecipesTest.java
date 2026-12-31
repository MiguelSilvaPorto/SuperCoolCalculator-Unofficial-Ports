package io.github.miguelsilvaporto.sccport.tier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.Item;
import net.minecraftforge.common.config.Configuration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TierItemsAndRecipesTest {

    private static final Item CABLE_ITEM = new Item();
    private static final Item CONNECTOR_ITEM = new Item();

    @Test
    void everyTierItemHasACraftingRecipeOrAWrittenReason() {
        assertEquals(
            13,
            TierItems.all()
                .size());
        assertEquals(
            13,
            TierItems.byName()
                .size());
        List<SccRecipes.Definition> definitions = SccRecipes.definitions(CABLE_ITEM, CONNECTOR_ITEM);
        assertEquals(9, definitions.size());

        Set<Item> outputs = new HashSet<Item>();
        for (SccRecipes.Definition definition : definitions) {
            outputs.add(definition.outputItem());
        }
        assertTrue(outputs.contains(CABLE_ITEM));
        assertTrue(outputs.contains(CONNECTOR_ITEM));

        int withRecipe = 0;
        int withReason = 0;
        for (Map.Entry<String, Item> entry : TierItems.byName()
            .entrySet()) {
            Item item = entry.getValue();
            String reason = TierItems.noCraftingTableReason(item);
            if (outputs.contains(item)) {
                assertNull(reason, entry.getKey() + " has a recipe and must not carry a missing-recipe reason");
                withRecipe++;
            } else {
                assertNotNull(reason, entry.getKey() + " has neither a crafting recipe nor a reason");
                assertFalse(
                    reason.trim()
                        .isEmpty(),
                    entry.getKey() + " reason must not be blank");
                withReason++;
            }
        }
        assertEquals(7, withRecipe);
        assertEquals(6, withReason);

        // Step stones and Omni Mining are the six Star Forge / future-machine items.
        for (SccTier tier = SccTier.BASIC; tier != SccTier.SINGULARITY; tier = tier.next()) {
            Item step = TierUpgrades.stepStone(tier);
            assertFalse(outputs.contains(step));
            assertNotNull(TierItems.noCraftingTableReason(step));
        }
        assertFalse(outputs.contains(TierItems.OMNI_MINING_UPGRADE));
        assertNotNull(TierItems.noCraftingTableReason(TierItems.OMNI_MINING_UPGRADE));
    }

    @Test
    void everyNameAndMessageKeyExistsInBothLanguages() throws IOException {
        Map<String, String> en = readLang("/assets/scc_unofficial/lang/en_US.lang");
        Map<String, String> pt = readLang("/assets/scc_unofficial/lang/pt_BR.lang");
        for (String name : TierItems.byName()
            .keySet()) {
            assertTranslated(en, "item." + name + ".name");
            assertTranslated(pt, "item." + name + ".name");
        }
        assertEquals("Calculator Controller", en.get("tile.calculator_controller.name"));
        assertEquals("Controlador de Rede", pt.get("tile.calculator_controller.name"));

        for (SccTier tier : SccTier.values()) {
            assertTranslated(en, "scc.tier." + tier.id());
            assertTranslated(pt, "scc.tier." + tier.id());
            assertTranslated(en, "scc.tier.short." + tier.id());
            assertTranslated(pt, "scc.tier.short." + tier.id());
        }
        String[] keys = { "scc.tip.upgrade", "scc.tip.upgrade.keeps", "scc.tip.range_upgrade",
            "scc.tip.infinite_range_upgrade", "scc.tip.dimensional_upgrade", "scc.tip.range.distributor",
            "scc.gear.omni.tip", "scc.gear.omni.tip2", "scc.gear.omni.tip3", "scc.msg.upgrade.wrongblock",
            "scc.msg.upgrade.above", "scc.msg.upgrade.already", "scc.msg.upgrade.wrongtier", "scc.msg.upgrade.needmany",
            "scc.msg.upgrade.failed", "scc.msg.upgrade.done" };
        for (String key : keys) {
            assertTranslated(en, key);
            assertTranslated(pt, key);
        }
        String dimensional = en.get("scc.tip.dimensional_upgrade");
        assertTrue(dimensional.contains("Network Antenna") && dimensional.contains("works across dimensions"));
        assertTrue(
            dimensional.contains("Wireless Transmitter") && dimensional.contains("own dimension"),
            "wireless transmitter does not bridge dimensions in this port: " + dimensional);
        assertFalse(dimensional.contains("wireless transmitter: no range limit, works across dimensions"));
    }

    private static Map<String, String> readLang(String resource) throws IOException {
        MapsHolder holder = new MapsHolder();
        InputStream stream = TierItemsAndRecipesTest.class.getResourceAsStream(resource);
        assertNotNull(stream, "missing language resource " + resource);
        try {
            BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }
                int split = trimmed.indexOf('=');
                assertTrue(split > 0, "malformed line in " + resource + ": " + line);
                String key = trimmed.substring(0, split);
                String value = trimmed.substring(split + 1);
                // The port already carries one duplicate legacy key (scc.gui.connector.none);
                // keep the last value, as Forge does when it loads this file.
                holder.map.put(key, value);
            }
        } finally {
            stream.close();
        }
        return holder.map;
    }

    private static final class MapsHolder {

        private final Map<String, String> map = new HashMap<String, String>();
    }

    private static void assertTranslated(Map<String, String> lang, String key) {
        String value = lang.get(key);
        assertNotNull(value, "missing language key " + key);
        assertFalse(
            value.trim()
                .isEmpty(),
            "empty language value for " + key);
    }

    @Test
    void recipeTableIsStructurallyValidWithUniqueIdsAndOutputs() {
        List<SccRecipes.Definition> definitions = SccRecipes.definitions(CABLE_ITEM, CONNECTOR_ITEM);
        Set<String> ids = new HashSet<String>();
        Set<Item> outputs = new HashSet<Item>();
        Set<Item> knownItems = new HashSet<Item>(TierItems.all());
        knownItems.add(CABLE_ITEM);
        knownItems.add(CONNECTOR_ITEM);
        for (SccRecipes.Definition definition : definitions) {
            assertTrue(ids.add(definition.id()), "duplicate recipe id " + definition.id());
            assertNotNull(definition.outputItem());
            assertTrue(definition.outputCount() > 0, definition.id());
            assertTrue(knownItems.contains(definition.outputItem()), "unknown output " + definition.id());
            assertTrue(outputs.add(definition.outputItem()), "duplicate output item in " + definition.id());
            if (definition.kind() == SccRecipes.Kind.SHAPED) {
                assertFalse(
                    definition.pattern()
                        .isEmpty());
                int width = definition.pattern()
                    .get(0)
                    .length();
                assertTrue(width >= 1 && width <= 3, definition.id());
                assertTrue(
                    definition.pattern()
                        .size() <= 3,
                    definition.id());
                for (String row : definition.pattern()) {
                    assertEquals(width, row.length(), definition.id());
                    for (int column = 0; column < row.length(); column++) {
                        char symbol = row.charAt(column);
                        if (symbol != ' ') {
                            assertNotNull(
                                definition.ingredientAt(
                                    definition.pattern()
                                        .indexOf(row),
                                    column));
                        }
                    }
                }
                Set<Character> used = new HashSet<Character>();
                for (String row : definition.pattern()) {
                    for (int column = 0; column < row.length(); column++) {
                        if (row.charAt(column) != ' ') {
                            used.add(Character.valueOf(row.charAt(column)));
                        }
                    }
                }
                assertEquals(
                    used,
                    definition.key()
                        .keySet(),
                    definition.id());
                assertTrue(
                    definition.ingredients()
                        .isEmpty());
            } else {
                assertTrue(
                    definition.pattern()
                        .isEmpty());
                assertTrue(
                    definition.key()
                        .isEmpty());
                assertFalse(
                    definition.ingredients()
                        .isEmpty());
                for (SccRecipes.Ingredient ingredient : definition.ingredients()) {
                    assertValidIngredient(ingredient, definition.id());
                }
            }
        }
    }

    private static void assertValidIngredient(SccRecipes.Ingredient ingredient, String id) {
        int kinds = 0;
        if (ingredient.item() != null) {
            kinds++;
        }
        if (ingredient.vanilla() != null) {
            kinds++;
        }
        if (ingredient.oreName() != null) {
            kinds++;
            assertFalse(
                ingredient.oreName()
                    .isEmpty(),
                id);
        }
        assertEquals(1, kinds, id + " ingredient must have exactly one source: " + ingredient);
    }

    @Test
    void recipeGraphHasNoItemCreatingCycle() {
        List<SccRecipes.Definition> definitions = SccRecipes.definitions(CABLE_ITEM, CONNECTOR_ITEM);
        Map<Item, Set<Item>> edges = new LinkedHashMap<Item, Set<Item>>();
        for (SccRecipes.Definition definition : definitions) {
            Item output = definition.outputItem();
            for (SccRecipes.Ingredient ingredient : allIngredients(definition)) {
                if (ingredient.item() == null) {
                    continue;
                }
                Set<Item> next = edges.get(ingredient.item());
                if (next == null) {
                    next = new HashSet<Item>();
                    edges.put(ingredient.item(), next);
                }
                next.add(output);
            }
        }
        // 0 unseen, 1 on stack, 2 done. A back edge would let an item recipe recreate itself.
        Map<Item, Integer> color = new HashMap<Item, Integer>();
        for (Item node : edges.keySet()) {
            visit(node, edges, color, new ArrayList<Item>());
        }
        // Item graph cycle check also catches a direct self-loop even if not visited above.
        for (Map.Entry<Item, Set<Item>> entry : edges.entrySet()) {
            assertFalse(
                entry.getValue()
                    .contains(entry.getKey()),
                "self-creating recipe for " + entry.getKey());
        }
    }

    private static void visit(Item node, Map<Item, Set<Item>> edges, Map<Item, Integer> color, List<Item> stack) {
        Integer state = color.get(node);
        if (state != null) {
            if (state.intValue() == 1) {
                fail("item-creating cycle: " + stack + " -> " + node);
            }
            return;
        }
        color.put(node, Integer.valueOf(1));
        stack.add(node);
        Set<Item> next = edges.get(node);
        if (next != null) {
            for (Item target : next) {
                visit(target, edges, color, stack);
            }
        }
        stack.remove(stack.size() - 1);
        color.put(node, Integer.valueOf(2));
    }

    private static List<SccRecipes.Ingredient> allIngredients(SccRecipes.Definition definition) {
        List<SccRecipes.Ingredient> result = new ArrayList<SccRecipes.Ingredient>();
        if (definition.kind() == SccRecipes.Kind.SHAPED) {
            for (int row = 0; row < definition.pattern()
                .size(); row++) {
                String line = definition.pattern()
                    .get(row);
                for (int column = 0; column < line.length(); column++) {
                    if (line.charAt(column) != ' ') {
                        result.add(definition.ingredientAt(row, column));
                    }
                }
            }
        } else {
            result.addAll(definition.ingredients());
        }
        return result;
    }

    @Test
    void onlyPortAndVanillaReachableItemsAreCraftableFromRawMaterials() {
        List<SccRecipes.Definition> definitions = SccRecipes.definitions(CABLE_ITEM, CONNECTOR_ITEM);
        Set<Item> reachable = new HashSet<Item>();
        boolean changed = true;
        while (changed) {
            changed = false;
            for (SccRecipes.Definition definition : definitions) {
                if (reachable.contains(definition.outputItem())) {
                    continue;
                }
                boolean ready = true;
                List<SccRecipes.Ingredient> ingredients = allIngredients(definition);
                for (SccRecipes.Ingredient ingredient : ingredients) {
                    if (ingredient.item() != null && !reachable.contains(ingredient.item())) {
                        ready = false;
                        break;
                    }
                }
                if (ready) {
                    reachable.add(definition.outputItem());
                    changed = true;
                }
            }
        }
        assertTrue(reachable.contains(CABLE_ITEM));
        assertTrue(reachable.contains(CONNECTOR_ITEM));
        assertTrue(reachable.contains(TierItems.RANGE_UPGRADE));
        assertTrue(reachable.contains(TierItems.INFINITE_RANGE_UPGRADE));
        assertTrue(reachable.contains(TierItems.DIMENSIONAL_UPGRADE));

        for (SccTier tier = SccTier.BASIC; tier != SccTier.SINGULARITY; tier = tier.next()) {
            assertFalse(
                reachable.contains(TierUpgrades.stepStone(tier)),
                tier + " step stone must stay behind the Star Forge");
        }
        assertFalse(reachable.contains(TierItems.OMNI_MINING_UPGRADE));
        for (SccTier target : new SccTier[] { SccTier.YELLOW_STAR, SccTier.BLUE_GIANT, SccTier.NEUTRON_STAR,
            SccTier.SINGULARITY }) {
            Item direct = TierUpgrades.directStone(SccTier.BASIC, target);
            assertNotNull(direct);
            assertFalse(
                reachable.contains(direct),
                "direct shortcut " + direct + " must not bypass the Star Forge step stones");
        }
        // None of the tier-item outputs is a Star Anvil / Star Forge gated item.
        for (Item reachableItem : reachable) {
            String name = TierItems.name(reachableItem);
            if (name != null) {
                assertFalse(
                    StarAnvilUpgrade.starGatedItemIds()
                        .contains(name),
                    "reachable item is gated by Star Anvil/Star Forge: " + name);
            }
        }
    }

    @Test
    void directShortcutRecipesConsumeExactlyOneOfEachStepStone() {
        List<SccRecipes.Definition> definitions = SccRecipes.definitions(CABLE_ITEM, CONNECTOR_ITEM);
        SccTier[] targets = { SccTier.YELLOW_STAR, SccTier.BLUE_GIANT, SccTier.NEUTRON_STAR, SccTier.SINGULARITY };
        for (SccTier target : targets) {
            Item direct = TierUpgrades.directStone(SccTier.BASIC, target);
            SccRecipes.Definition definition = SccRecipes.byId(definitions, "upgrade_basic_to_" + target.id());
            assertNotNull(definition);
            assertSame(direct, definition.outputItem());
            assertEquals(1, definition.outputCount());
            assertEquals(SccRecipes.Kind.SHAPELESS, definition.kind());
            List<Item> expected = new ArrayList<Item>();
            for (SccTier tier = SccTier.BASIC; tier.ordinal() < target.ordinal(); tier = tier.next()) {
                expected.add(TierUpgrades.stepStone(tier));
            }
            assertEquals(
                expected.size(),
                definition.ingredients()
                    .size());
            for (SccRecipes.Ingredient ingredient : definition.ingredients()) {
                assertTrue(expected.contains(ingredient.item()), "unexpected step " + ingredient);
            }
            Map<Item, Integer> stones = TierUpgrades.stones(SccTier.BASIC, target, 1);
            assertEquals(1, stones.size());
            assertEquals(Integer.valueOf(1), stones.get(direct));
            // Multiplying a multiblock by N requests N direct stones, which is the same total
            // as summing N copies of every step stone consumed by the direct recipe.
            Map<Item, Integer> scaled = TierUpgrades.stones(SccTier.BASIC, target, 9);
            assertEquals(Integer.valueOf(9), scaled.get(direct));
            assertEquals(
                9 * expected.size(),
                expected.size() * scaled.get(direct)
                    .intValue());
        }
    }

    @Test
    void recipesAreSwitchedOnIndividuallyInForgeConfig(@TempDir Path tempDir) throws Exception {
        List<SccRecipes.Definition> definitions = SccRecipes.definitions(CABLE_ITEM, CONNECTOR_ITEM);
        assertEquals(
            9,
            SccRecipes.enabled(null, definitions)
                .size());

        // Configuration's path normalisation reads FMLInjectionData.minecraftHome, which is
        // normally set by the FML launcher; provide a temporary one for this test and restore it.
        java.lang.reflect.Field homeField = cpw.mods.fml.relauncher.FMLInjectionData.class
            .getDeclaredField("minecraftHome");
        homeField.setAccessible(true);
        Object oldHome = homeField.get(null);
        homeField.set(null, tempDir.toFile());
        try {
            for (SccRecipes.Definition disabled : definitions) {
                Path file = tempDir.resolve(disabled.id() + ".cfg");
                String content = "recipes {\n B:" + disabled.id() + "=false\n}\n";
                Files.write(file, content.getBytes(StandardCharsets.UTF_8));
                Configuration config = new Configuration(file.toFile());
                config.load();
                List<SccRecipes.Definition> enabled = SccRecipes.enabled(config, definitions);
                assertEquals(definitions.size() - 1, enabled.size(), disabled.id());
                for (SccRecipes.Definition definition : definitions) {
                    if (definition == disabled) {
                        assertFalse(enabled.contains(definition), configKeyMessage(disabled));
                    } else {
                        assertTrue(
                            enabled.contains(definition),
                            disabled.id() + " should not disable " + definition.id());
                    }
                }
                config.save();
            }
            Configuration missingFile = new Configuration(
                tempDir.resolve("missing.cfg")
                    .toFile());
            missingFile.load();
            assertEquals(
                definitions.size(),
                SccRecipes.enabled(missingFile, definitions)
                    .size());
            missingFile.save();
            File saved = tempDir.resolve("missing.cfg")
                .toFile();
            assertTrue(saved.isFile());
            String savedText = new String(Files.readAllBytes(saved.toPath()), StandardCharsets.UTF_8);
            for (SccRecipes.Definition definition : definitions) {
                assertTrue(savedText.contains(definition.id()), "config did not write key " + definition.id());
            }
        } finally {
            homeField.set(null, oldHome);
        }
    }

    private static String configKeyMessage(SccRecipes.Definition definition) {
        return "recipe switch should disable only " + definition.id();
    }

    /**
     * Pure-Java recipe collision check. 1.7.10's CraftingManager cannot be initialised in a plain
     * unit test because FML's GameData requires the LaunchClassLoader, so this fixture lists the
     * vanilla 1.7.10 recipes whose ingredients are expressible with the vocabulary in
     * {@link SccRecipes.Ingredient} (plus a worst-case {@code minecraft:gold_nugget} stand-in for
     * the {@code nuggetIron} OreDictionary entry). Recipes containing one of our items cannot
     * match a vanilla recipe because vanilla recipes only know vanilla items.
     */
    @Test
    void recipesDoNotCollideWithVanillaCraftingTableRecipes() {
        List<SccRecipes.Definition> definitions = SccRecipes.definitions(CABLE_ITEM, CONNECTOR_ITEM);
        List<VanillaRecipe> vanillaRecipes = vanillaFixture();
        assertTrue(vanillaRecipes.size() >= 20);
        // Prove the matcher is live: a compass grid and a chest grid must match their fixtures.
        VanillaRecipe compass = fixtureByName(vanillaRecipes, "compass");
        assertNotNull(compass);
        assertTrue(
            compass.matches(
                new String[] { null, "minecraft:iron_ingot", null, "minecraft:iron_ingot", "minecraft:redstone",
                    "minecraft:iron_ingot", null, "minecraft:iron_ingot", null }));
        VanillaRecipe chest = fixtureByName(vanillaRecipes, "chest");
        assertNotNull(chest);
        assertTrue(
            chest.matches(
                new String[] { "minecraft:planks", "minecraft:planks", "minecraft:planks", "minecraft:planks", null,
                    "minecraft:planks", "minecraft:planks", "minecraft:planks", "minecraft:planks" }));

        for (SccRecipes.Definition definition : definitions) {
            String[] grid = gridTokens(definition);
            for (VanillaRecipe vanilla : vanillaRecipes) {
                assertFalse(
                    vanilla.matches(grid),
                    "recipe " + definition.id() + " collides with vanilla recipe " + vanilla.name);
            }
        }
    }

    private static String[] gridTokens(SccRecipes.Definition definition) {
        String[] grid = new String[9];
        if (definition.kind() == SccRecipes.Kind.SHAPED) {
            assertEquals(
                3,
                definition.pattern()
                    .size(),
                definition.id());
            for (int row = 0; row < 3; row++) {
                String line = definition.pattern()
                    .get(row);
                assertEquals(3, line.length(), definition.id());
                for (int column = 0; column < 3; column++) {
                    if (line.charAt(column) != ' ') {
                        grid[row * 3 + column] = token(definition.ingredientAt(row, column));
                    }
                }
            }
        } else {
            for (int i = 0; i < definition.ingredients()
                .size(); i++) {
                grid[i] = token(
                    definition.ingredients()
                        .get(i));
            }
        }
        return grid;
    }

    private static String token(SccRecipes.Ingredient ingredient) {
        if (ingredient.item() != null) {
            Item item = ingredient.item();
            String name = TierItems.name(item);
            if (name != null) {
                return "port:" + name;
            }
            if (item == CABLE_ITEM) {
                return "port:cable";
            }
            if (item == CONNECTOR_ITEM) {
                return "port:storage_connector";
            }
            return "port:other@" + System.identityHashCode(item);
        }
        if (ingredient.vanilla() != null) {
            return "minecraft:" + ingredient.vanilla()
                .id();
        }
        if ("nuggetIron".equals(ingredient.oreName())) {
            // 1.7.10 has only gold nuggets; using one as the worst-case stand-in still must not
            // match any vanilla recipe with this shape.
            return "minecraft:gold_nugget";
        }
        return "ore:" + ingredient.oreName();
    }

    private static VanillaRecipe fixtureByName(List<VanillaRecipe> recipes, String name) {
        for (VanillaRecipe recipe : recipes) {
            if (recipe.name.equals(name)) {
                return recipe;
            }
        }
        return null;
    }

    private static List<VanillaRecipe> vanillaFixture() {
        List<VanillaRecipe> list = new ArrayList<VanillaRecipe>();
        // CraftingManager + RecipesIngots / RecipesCrafting.
        addVanillaShaped(list, "iron_block", rows("###", "###", "###"), '#', "minecraft:iron_ingot");
        addVanillaShaped(list, "gold_block", rows("###", "###", "###"), '#', "minecraft:gold_ingot");
        addVanillaShaped(list, "redstone_block", rows("###", "###", "###"), '#', "minecraft:redstone");
        addVanillaShaped(list, "gold_ingot", rows("###", "###", "###"), '#', "minecraft:gold_nugget");
        addVanillaShaped(list, "gold_nugget", rows("#"), '#', "minecraft:gold_ingot");
        addVanillaShaped(list, "chest", rows("###", "# #", "###"), '#', "minecraft:planks");
        addVanillaShaped(
            list,
            "compass",
            rows(" # ", "#X#", " # "),
            '#',
            "minecraft:iron_ingot",
            'X',
            "minecraft:redstone");
        addVanillaShaped(
            list,
            "clock",
            rows(" # ", "#X#", " # "),
            '#',
            "minecraft:gold_ingot",
            'X',
            "minecraft:redstone");
        addVanillaShaped(
            list,
            "hopper",
            rows("I I", "ICI", " I "),
            'I',
            "minecraft:iron_ingot",
            'C',
            "minecraft:chest");
        addVanillaShaped(list, "iron_bars", rows("###", "###"), '#', "minecraft:iron_ingot");
        addVanillaShaped(list, "glass_pane", rows("###", "###"), '#', "minecraft:glass");
        addVanillaShaped(list, "iron_door", rows("##", "##", "##"), '#', "minecraft:iron_ingot");
        addVanillaShaped(list, "iron_bucket", rows("# #", " # "), '#', "minecraft:iron_ingot");
        addVanillaShaped(list, "glass_bottle", rows("# #", " # "), '#', "minecraft:glass");
        addVanillaShaped(list, "shears", rows(" #", "# "), '#', "minecraft:iron_ingot");
        addVanillaShaped(list, "minecart", rows("# #", "###"), '#', "minecraft:iron_ingot");
        addVanillaShaped(list, "cauldron", rows("# #", "# #", "###"), '#', "minecraft:iron_ingot");
        addVanillaShaped(list, "heavy_weighted_pressure_plate", rows("##"), '#', "minecraft:iron_ingot");
        addVanillaShaped(list, "iron_helmet", rows("XXX", "X X"), 'X', "minecraft:iron_ingot");
        addVanillaShaped(list, "iron_chestplate", rows("X X", "XXX", "XXX"), 'X', "minecraft:iron_ingot");
        addVanillaShaped(list, "iron_leggings", rows("XXX", "X X", "X X"), 'X', "minecraft:iron_ingot");
        addVanillaShaped(list, "iron_boots", rows("X X", "X X"), 'X', "minecraft:iron_ingot");
        addVanillaShaped(
            list,
            "beacon",
            rows("GGG", "GSG", "OOO"),
            'G',
            "minecraft:glass",
            'S',
            "minecraft:nether_star",
            'O',
            "minecraft:obsidian");
        addVanillaShaped(
            list,
            "ender_chest",
            rows("###", "#E#", "###"),
            '#',
            "minecraft:obsidian",
            'E',
            "minecraft:ender_eye");
        // Shapeless recipes from CraftingManager/RecipesIngots.
        addVanillaShapeless(list, "ender_eye", "minecraft:ender_pearl", "minecraft:blaze_powder");
        addVanillaShapeless(list, "flint_and_steel", "minecraft:iron_ingot", "minecraft:flint");
        return list;
    }

    private static String[] rows(String... rows) {
        return rows;
    }

    private static void addVanillaShaped(List<VanillaRecipe> list, String name, String[] pattern, Object... keyPairs) {
        Map<Character, String> key = new HashMap<Character, String>();
        for (int i = 0; i < keyPairs.length; i += 2) {
            key.put((Character) keyPairs[i], (String) keyPairs[i + 1]);
        }
        list.add(VanillaRecipe.shaped(name, pattern, key));
    }

    private static void addVanillaShapeless(List<VanillaRecipe> list, String name, String... ingredients) {
        list.add(VanillaRecipe.shapeless(name, ingredients));
    }

    private static final class VanillaRecipe {

        private final String name;
        private final String[] pattern;
        private final Map<Character, String> key;
        private final List<String> shapeless;

        private VanillaRecipe(String name, String[] pattern, Map<Character, String> key, List<String> shapeless) {
            this.name = name;
            this.pattern = pattern;
            this.key = key;
            this.shapeless = shapeless;
        }

        private static VanillaRecipe shaped(String name, String[] pattern, Map<Character, String> key) {
            return new VanillaRecipe(name, pattern, key, Collections.<String>emptyList());
        }

        private static VanillaRecipe shapeless(String name, String[] ingredients) {
            return new VanillaRecipe(
                name,
                new String[0],
                Collections.<Character, String>emptyMap(),
                Arrays.asList(ingredients));
        }

        private boolean matches(String[] grid) {
            if (pattern.length == 0) {
                List<String> actual = new ArrayList<String>();
                for (String token : grid) {
                    if (token != null) {
                        actual.add(token);
                    }
                }
                List<String> expected = new ArrayList<String>(shapeless);
                Collections.sort(actual);
                Collections.sort(expected);
                return actual.equals(expected);
            }
            int height = pattern.length;
            int width = 0;
            for (String row : pattern) {
                width = Math.max(width, row.length());
            }
            for (int mirror = 0; mirror < 2; mirror++) {
                for (int offsetRow = 0; offsetRow <= 3 - height; offsetRow++) {
                    for (int offsetColumn = 0; offsetColumn <= 3 - width; offsetColumn++) {
                        boolean matches = true;
                        for (int row = 0; row < 3 && matches; row++) {
                            for (int column = 0; column < 3 && matches; column++) {
                                int patternRow = row - offsetRow;
                                int patternColumn = mirror == 0 ? column - offsetColumn
                                    : width - 1 - (column - offsetColumn);
                                String expected = null;
                                if (patternRow >= 0 && patternRow < height
                                    && patternColumn >= 0
                                    && patternColumn < width) {
                                    char symbol = pattern[patternRow].charAt(patternColumn);
                                    if (symbol != ' ') {
                                        expected = key.get(symbol);
                                    }
                                }
                                String actual = grid[row * 3 + column];
                                if (expected == null ? actual != null : !expected.equals(actual)) {
                                    matches = false;
                                }
                            }
                        }
                        if (matches) {
                            return true;
                        }
                    }
                }
            }
            return false;
        }
    }

    @Test
    void starAnvilCatalogueHasFortyTwoTransformationsAndChrononRules() {
        List<StarAnvilUpgrade.Entry> entries = StarAnvilUpgrade.all();
        assertEquals(42, entries.size());
        assertEquals(
            8,
            StarAnvilUpgrade.gearIds()
                .size());
        assertEquals(5, StarAnvilUpgrade.STAR_CORE_IDS.length);
        int tierUpgrades = 0;
        int wings = 0;
        int omni = 0;
        for (StarAnvilUpgrade.Entry entry : entries) {
            assertNotNull(entry.id());
            assertNotNull(entry.inputItemId());
            assertNotNull(entry.catalystItemId());
            assertNotNull(entry.outputItemId());
            if (entry.kind() == StarAnvilUpgrade.Kind.TIER_UPGRADE) {
                tierUpgrades++;
                assertEquals(entry.inputItemId(), entry.outputItemId());
                assertTrue(entry.inputTier() >= 0 && entry.inputTier() < 5);
                assertEquals(entry.inputTier() + 1, entry.outputTier());
                assertEquals("scc:star_core_" + SccTier.values()[entry.outputTier()].id(), entry.catalystItemId());
            } else if (entry.kind() == StarAnvilUpgrade.Kind.STAR_WINGS) {
                wings++;
                assertEquals(StarAnvilUpgrade.STELLAR_CHESTPLATE_ID, entry.inputItemId());
                assertEquals(StarAnvilUpgrade.ELYTRA_ID, entry.catalystItemId());
                assertEquals(5, entry.inputTier());
            } else if (entry.kind() == StarAnvilUpgrade.Kind.OMNI_MINING) {
                omni++;
                assertEquals(StarAnvilUpgrade.STELLAR_DRILL_ID, entry.inputItemId());
                assertEquals(StarAnvilUpgrade.OMNI_MINING_UPGRADE_ID, entry.catalystItemId());
            }
        }
        assertEquals(40, tierUpgrades);
        assertEquals(1, wings);
        assertEquals(1, omni);
        assertTrue(
            StarAnvilUpgrade.starGatedItemIds()
                .contains("scc:star_shield"));
        assertTrue(
            StarAnvilUpgrade.starGatedItemIds()
                .contains("scc:stellar_steel_ingot"));
        for (String core : StarAnvilUpgrade.STAR_CORE_IDS) {
            assertTrue(
                StarAnvilUpgrade.starGatedItemIds()
                    .contains(core));
        }
        assertEquals(50, StarAnvilUpgrade.DEFAULT_RESONANCE_CAP);
        assertTrue(StarAnvilUpgrade.canResonate(0, 50));
        assertTrue(StarAnvilUpgrade.canResonate(49, 50));
        assertFalse(StarAnvilUpgrade.canResonate(50, 50));
        assertTrue(StarAnvilUpgrade.canResonate(500, -1));
        assertFalse(StarAnvilUpgrade.canResonate(0, 0));
        assertEquals(1, StarAnvilUpgrade.resonanceCost(0));
        assertEquals(8, StarAnvilUpgrade.resonanceCost(7));
        assertEquals("scc:chronon", StarAnvilUpgrade.resonanceCatalystId());
    }

    @Test
    void recipesAreBuiltFromOriginalPatterns() {
        List<SccRecipes.Definition> defs = SccRecipes.definitions(CABLE_ITEM, CONNECTOR_ITEM);
        SccRecipes.Definition cable = SccRecipes.byId(defs, "cable");
        assertNotNull(cable);
        assertEquals(SccRecipes.Kind.SHAPED, cable.kind());
        assertEquals(Arrays.asList("III", "RGR", "III"), cable.pattern());
        assertEquals(8, cable.outputCount());
        assertEquals(
            "nuggetIron",
            cable.key()
                .get('I')
                .oreName());
        assertEquals(
            SccRecipes.Vanilla.REDSTONE,
            cable.key()
                .get('R')
                .vanilla());
        assertEquals(
            SccRecipes.Vanilla.GLASS,
            cable.key()
                .get('G')
                .vanilla());

        SccRecipes.Definition connector = SccRecipes.byId(defs, "storage_connector");
        assertEquals(Arrays.asList("IRI", "ICI", "III"), connector.pattern());
        assertEquals(1, connector.outputCount());
        assertEquals(
            SccRecipes.Vanilla.CHEST,
            connector.key()
                .get('C')
                .vanilla());

        SccRecipes.Definition range = SccRecipes.byId(defs, "range_upgrade");
        assertEquals(Arrays.asList("IRI", "RER", "IRI"), range.pattern());
        assertEquals(2, range.outputCount());
        assertEquals(
            SccRecipes.Vanilla.ENDER_PEARL,
            range.key()
                .get('E')
                .vanilla());

        SccRecipes.Definition infinite = SccRecipes.byId(defs, "infinite_range_upgrade");
        assertEquals(Arrays.asList("RRR", "RER", "RRR"), infinite.pattern());
        assertSame(
            TierItems.RANGE_UPGRADE,
            infinite.key()
                .get('R')
                .item());
        assertEquals(
            SccRecipes.Vanilla.ENDER_EYE,
            infinite.key()
                .get('E')
                .vanilla());

        SccRecipes.Definition dimensional = SccRecipes.byId(defs, "dimensional_upgrade");
        assertEquals(Arrays.asList("RER", "EIE", "RDR"), dimensional.pattern());
        assertSame(
            TierItems.INFINITE_RANGE_UPGRADE,
            dimensional.key()
                .get('I')
                .item());
        assertEquals(
            SccRecipes.Vanilla.NETHER_STAR,
            dimensional.key()
                .get('D')
                .vanilla());
        assertEquals(
            SccRecipes.Vanilla.REDSTONE,
            dimensional.key()
                .get('R')
                .vanilla());
        assertEquals(
            SccRecipes.Vanilla.ENDER_EYE,
            dimensional.key()
                .get('E')
                .vanilla());

        assertNull(SccRecipes.byId(defs, "no_such_recipe"));
        assertThrowsIllegalArgument(() -> SccRecipes.definitions(null, CONNECTOR_ITEM));
    }

    private static void assertThrowsIllegalArgument(Runnable runnable) {
        try {
            runnable.run();
            fail("expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            // expected
        }
    }
}
