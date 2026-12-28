package io.github.miguelsilvaporto.sccport.craft;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Network recipe rules: every op, limit, wire format, query and planner precedence. */
class RecipeRulesTest {

    private static final class FakeCodec implements RecipeRules.KeyCodec {

        private final Map<ItemKey, String> forward = new HashMap<ItemKey, String>();
        private final Map<String, ItemKey> backward = new HashMap<String, ItemKey>();
        private int next = 1;

        @Override
        public String encode(ItemKey key) {
            String encoded = forward.get(key);
            if (encoded == null) {
                encoded = "item" + (next++);
                forward.put(key, encoded);
                backward.put(encoded, key);
            }
            return encoded;
        }

        @Override
        public ItemKey decode(String encoded) {
            return backward.get(encoded);
        }
    }

    private static ItemKey key(Item item) {
        return ItemKey.of(TestItems.stack(item, 1));
    }

    private static CraftRecipe recipe(ItemStack output, ItemStack... ingredients) {
        List<Ingredient> slots = new ArrayList<Ingredient>();
        for (ItemStack ingredient : ingredients) {
            slots.add(Ingredient.of(ingredient));
        }
        return CraftRecipe.of(output, slots);
    }

    private static CraftRecipe machine(ItemStack output, String type, ItemStack... ingredients) {
        List<Ingredient> slots = new ArrayList<Ingredient>();
        for (ItemStack ingredient : ingredients) {
            slots.add(Ingredient.of(ingredient));
        }
        return CraftRecipe.machine(output, type, Collections.<Ingredient>emptyList(), slots);
    }

    @Test
    void everyOperationRespectsOriginalSemanticsAndLimits() {
        FakeCodec codec = new FakeCodec();
        RecipeRules rules = new RecipeRules(codec, new RecipeRules.TagMatcher() {

            @Override
            public boolean matches(ItemKey item, String tag) {
                return false;
            }
        });
        Item out = TestItems.item();
        String outKey = codec.encode(key(out));
        assertEquals("bad", rules.apply("", "bob", 1L));
        assertEquals("bad", rules.apply("pick\t", "bob", 1L));
        assertEquals("bad", rules.apply("nonsense\t" + outKey + "\tx", "bob", 1L));

        assertNull(rules.apply("pick\t" + outKey + "\trecipe-a", "bob", 10L));
        assertEquals(
            "recipe-a",
            rules.get(outKey)
                .pick());
        assertEquals(
            "bob",
            rules.get(outKey)
                .by());
        assertEquals(
            10L,
            rules.get(outKey)
                .at());

        assertNull(rules.apply("front\t" + outKey + "\ttype-b", "alice", 20L));
        assertNull(rules.apply("front\t" + outKey + "\ttype-a", "alice", 21L));
        assertEquals(
            Arrays.asList("type-a", "type-b"),
            rules.get(outKey)
                .order());
        assertNull(rules.apply("move\t" + outKey + "\ttype-a\t1", "alice", 22L));
        assertEquals(
            Arrays.asList("type-b", "type-a"),
            rules.get(outKey)
                .order());
        assertNull(rules.apply("move\t" + outKey + "\ttype-c\t-1", "alice", 23L));
        assertEquals(
            Arrays.asList("type-b", "type-a", "type-c"),
            rules.get(outKey)
                .order());
        assertNull(rules.apply("unrank\t" + outKey + "\ttype-b", "alice", 24L));
        assertEquals(
            Arrays.asList("type-a", "type-c"),
            rules.get(outKey)
                .order());

        // never removes an order entry and clears a matching preferred recipe.
        assertNull(rules.apply("never\t" + outKey + "\ttype-c\t1", "alice", 25L));
        assertEquals(
            Arrays.asList("type-a"),
            rules.get(outKey)
                .order());
        assertTrue(rules.forbidsRecipe(key(out), "type-c"));
        assertNull(rules.apply("never\t" + outKey + "\ttype-c\t0", "alice", 26L));
        assertFalse(rules.forbidsRecipe(key(out), "type-c"));
        assertNull(rules.apply("never\t" + outKey + "\t" + RecipeRules.recipeEntry("r:one") + "\t1", "alice", 27L));
        assertTrue(rules.forbidsRecipeId(key(out), "r:one"));
        assertEquals("=r:one", RecipeRules.recipeEntry("r:one"));
        assertEquals("=a%2Cb", RecipeRules.recipeEntry("a,b"));

        // pick clears a forbidden single recipe entry.
        assertNull(rules.apply("pick\t" + outKey + "\trecipe-b", "alice", 28L));
        assertFalse(rules.forbidsRecipeId(key(out), "recipe-b"));
        assertNull(rules.apply("never\t" + outKey + "\t=recipe-b\t1", "alice", 29L));
        assertTrue(rules.forbidsRecipeId(key(out), "recipe-b"));
        assertNull(rules.apply("pick\t" + outKey + "\trecipe-b", "alice", 30L));
        assertFalse(rules.forbidsRecipeId(key(out), "recipe-b"));
        assertEquals(
            "recipe-b",
            rules.get(outKey)
                .pick());

        // machine rule and clearing a pick removes the empty rule.
        String machineKey = RecipeRules.CAT + "test:smelter";
        assertNull(rules.apply("pick\t" + machineKey + "\ttest:smelter", "alice", 31L));
        assertEquals("test:smelter", rules.machinePick("test:smelter"));
        assertNull(rules.apply("never\t" + machineKey + "\ttest:other\t1", "alice", 31L));
        assertTrue(rules.forbidsMachine("test:smelter", "test:other"));
        assertNull(rules.apply("pick\t" + machineKey + "\t", "alice", 32L));
        assertNotNull(rules.get(machineKey));
        assertNull(rules.apply("never\t" + machineKey + "\ttest:other\t0", "alice", 32L));
        assertNull(rules.get(machineKey));

        assertNull(rules.apply("never\t" + outKey + "\ttype-a\t1", "alice", 33L));
        assertNull(rules.apply("never\t" + outKey + "\t=recipe-b\t1", "alice", 34L));
        assertEquals(
            "",
            rules.get(outKey)
                .pick(),
            "never on the preferred recipe clears it");
        assertNull(rules.apply("never\t" + outKey + "\t=recipe-b\t1", "alice", 35L));
        assertTrue(rules.forbidsRecipeId(key(out), "recipe-b"));
        assertNull(rules.apply("never\t" + outKey + "\ttype-a\t1", "alice", 36L)); // idempotent
        assertNull(rules.apply("del\t" + outKey, "alice", 37L));
        assertNull(rules.get(outKey));

        // Comma in a recipe id is escaped in wire entries.
        assertTrue(
            RecipeRules.recipeEntry("a:b,c")
                .contains("%2C"));
        assertEquals("b", RecipeRules.recipeEntryName(RecipeRules.recipeEntry("a:b")));
        assertEquals("b,c", RecipeRules.recipeEntryName(RecipeRules.recipeEntry("a:b,c")));

        // Limits: 24 ordered types, 128 never entries and 1000 rules.
        RecipeRules limited = new RecipeRules(codec, null);
        String limitKey = codec.encode(key(TestItems.item()));
        for (int i = 0; i < RecipeRules.MAX_ENTRIES; i++) {
            assertNull(limited.apply("move\t" + limitKey + "\tt" + i + "\t1", "x", 1L));
        }
        assertEquals(
            RecipeRules.MAX_ENTRIES,
            limited.get(limitKey)
                .order()
                .size());
        assertEquals("full", limited.apply("move\t" + limitKey + "\tt-extra\t1", "x", 1L));
        RecipeRules limitedNever = new RecipeRules(codec, null);
        for (int i = 0; i < RecipeRules.MAX_NEVER; i++) {
            assertNull(limitedNever.apply("never\t" + limitKey + "\tn" + i + "\t1", "x", 1L));
        }
        assertEquals("full", limitedNever.apply("never\t" + limitKey + "\tn-extra\t1", "x", 1L));
        assertEquals("bad", limitedNever.apply("front\t" + limitKey + "\ta,b\t-1", "x", 1L));
        RecipeRules many = new RecipeRules(codec, null);
        for (int i = 0; i < RecipeRules.MAX_RULES; i++) {
            assertNull(many.apply("pick\tk" + i + "\tr", "x", 1L));
        }
        assertEquals("full", many.apply("pick\tk-extra\tr", "x", 1L));
    }

    @Test
    void encodeDecodeWireMarksAndOneTimeImportRoundTrip() {
        Item a = TestItems.item();
        Item b = TestItems.item();
        FakeCodec codec = new FakeCodec();
        RecipeRules rules = new RecipeRules(codec, null);
        String keyA = codec.encode(key(a));
        String keyB = codec.encode(key(b));
        assertNull(rules.apply("pick\t" + keyA + "\ta:b,c", "alice", 100L));
        assertNull(rules.apply("front\t" + keyA + "\ttype-b", "alice", 101L));
        assertNull(rules.apply("never\t" + keyA + "\t=only-this\t1", "alice", 102L));
        assertNull(rules.apply("pick\t" + RecipeRules.CAT + "test:oven\ttest:oven", "bob", 103L));
        assertNull(rules.apply("move\t" + RecipeRules.MAT_ALL + "\t" + keyB + "\t1", "bob", 104L));

        String encoded = rules.encode();
        RecipeRules decoded = RecipeRules.decode(encoded, codec, null);
        assertEquals(encoded, decoded.encode());
        assertEquals(
            "a:b,c",
            decoded.get(keyA)
                .pick());
        assertEquals(
            "alice",
            decoded.get(keyA)
                .by());
        assertEquals(
            102L,
            decoded.get(keyA)
                .at());
        assertTrue(decoded.forbidsRecipeId(key(a), "only-this"));
        assertEquals("test:oven", decoded.machinePick("test:oven"));
        assertEquals(Collections.singletonList(key(b)), decoded.preferredMaterials(Arrays.asList(key(b), key(a))));

        StringBuilder marks = new StringBuilder();
        decoded.wireMarks(marks);
        String[] parts = marks.toString()
            .split(" ");
        assertEquals(3, parts.length);
        RecipeRules marksRules = new RecipeRules(codec, null);
        for (String part : parts) {
            marksRules.readMark(part);
        }
        assertEquals(
            "a:b,c",
            marksRules.get(keyA)
                .pick());
        assertEquals(
            "test:oven",
            marksRules.get(RecipeRules.CAT + "test:oven")
                .pick());
        assertEquals(Collections.singletonList(key(b)), marksRules.preferredMaterials(Arrays.asList(key(b), key(a))));

        RecipeRules copy = decoded.copy();
        assertNull(copy.apply("del\t" + keyA, "x", 1L));
        assertNotNull(decoded.get(keyA), "copy must be independent");

        UUID importer = UUID.randomUUID();
        RecipeRules importerRules = new RecipeRules(codec, null);
        assertEquals(
            2,
            importerRules.importFrom(
                importer,
                "pick\t" + keyA + "\timported\npick\t" + RecipeRules.CAT + "test:oven\ttest:oven",
                "migrator",
                200L));
        assertEquals(-1, importerRules.importFrom(importer, "pick\t" + keyB + "\tother", "migrator", 201L));
        assertEquals(
            "imported",
            importerRules.get(keyA)
                .pick());
        assertTrue(
            importerRules.importedText()
                .contains(importer.toString()));
        RecipeRules withImported = RecipeRules.decode(importerRules.encode(), codec, null);
        withImported.readImported(importerRules.importedText());
        assertEquals(-1, withImported.importFrom(importer, "pick\t" + keyB + "\tx", "m", 202L));
    }

    @Test
    void queriesMaterialTagsAndMachineRulesWork() {
        Item plank = TestItems.item();
        Item log = TestItems.item();
        Item stone = TestItems.item();
        ItemKey plankKey = key(plank);
        ItemKey logKey = key(log);
        ItemKey stoneKey = key(stone);
        FakeCodec codec = new FakeCodec();
        Map<ItemKey, String> tags = new LinkedHashMap<ItemKey, String>();
        tags.put(plankKey, "planks");
        tags.put(logKey, "logs");
        RecipeRules rules = new RecipeRules(codec, new RecipeRules.TagMatcher() {

            @Override
            public boolean matches(ItemKey item, String tag) {
                return tag.equals(tags.get(item));
            }
        });
        assertFalse(rules.hasMaterialRules());
        assertTrue(
            rules.preferredMaterials(Arrays.asList(plankKey, stoneKey))
                .isEmpty());
        String materialTag = RecipeRules.MAT + "#planks";
        String materialAll = RecipeRules.MAT_ALL;
        assertNull(rules.apply("move\t" + materialTag + "\t" + codec.encode(stoneKey) + "\t1", "x", 1L));
        assertNull(rules.apply("move\t" + materialAll + "\t" + codec.encode(logKey) + "\t1", "x", 1L));
        assertNull(rules.apply("move\t" + materialAll + "\t" + codec.encode(plankKey) + "\t1", "x", 1L));
        assertTrue(rules.hasMaterialRules());
        assertEquals(
            2,
            rules.materialRules()
                .size());
        assertTrue(
            rules.materialRules()
                .get(0)
                .materialTag()
                .equals("planks"));
        assertTrue(
            rules.materialRules()
                .get(1)
                .materialTag()
                .isEmpty());
        // The tag list only covers option lists where at least half of the options are in the tag.
        assertEquals(Arrays.asList(stoneKey, plankKey), rules.preferredMaterials(Arrays.asList(plankKey, stoneKey)));
        // One of three options is in the tag: the tag rule is skipped and the all rule applies.
        assertEquals(
            Arrays.asList(logKey, plankKey),
            rules.preferredMaterials(Arrays.asList(plankKey, stoneKey, logKey)));
        assertEquals(Arrays.asList(logKey, plankKey), rules.preferredMaterials(Arrays.asList(plankKey, logKey)));
        assertTrue(
            rules.preferredMaterials(Collections.singletonList(plankKey))
                .isEmpty());
    }

    @Test
    void applyToEnforcesNeverPreferredOrderAndMachines() {
        Item out = TestItems.item();
        Item baseA = TestItems.item();
        Item baseB = TestItems.item();
        Item baseC = TestItems.item();
        ItemKey outKey = key(out);
        FakeCodec codec = new FakeCodec();
        RecipeRules rules = new RecipeRules(codec, null);
        String outRuleKey = codec.encode(outKey);
        CraftRecipe craft = recipe(TestItems.stack(out, 1), TestItems.stack(baseA, 1));
        CraftRecipe furnace = machine(TestItems.stack(out, 1), "test:furnace", TestItems.stack(baseB, 1));
        CraftRecipe crusher = machine(TestItems.stack(out, 1), "test:crusher", TestItems.stack(baseC, 1));
        List<CraftRecipe> recipes = Arrays.asList(craft, furnace, crusher);

        assertEquals(
            3,
            rules.applyTo(outKey, recipes)
                .size());
        assertNull(rules.apply("never\t" + outRuleKey + "\t" + RecipeRules.CRAFTING_TYPE + "\t1", "x", 1L));
        assertEquals(Arrays.asList(furnace, crusher), rules.applyTo(outKey, recipes));
        assertNull(rules.apply("never\t" + outRuleKey + "\t=" + furnace.getId() + "\t1", "x", 1L));
        assertTrue(rules.forbidsRecipe(outKey, RecipeRules.CRAFTING_TYPE));
        assertTrue(rules.forbidsRecipeId(outKey, furnace.getId()));
        assertEquals(Collections.singletonList(crusher), rules.applyTo(outKey, recipes));

        assertNull(rules.apply("pick\t" + outRuleKey + "\t" + furnace.getId(), "x", 1L));
        assertEquals(
            Collections.singletonList(furnace),
            rules.applyTo(outKey, recipes),
            "a preferred recipe picks exactly that recipe when allowed");
        assertNull(rules.apply("never\t" + outRuleKey + "\ttest:furnace\t1", "x", 1L));
        assertTrue(rules.forbidsRecipe(outKey, "test:furnace"));
        assertEquals(
            Collections.singletonList(crusher),
            rules.applyTo(outKey, recipes),
            "a preferred recipe forbidden by type falls back to the allowed list");
        assertNull(rules.apply("del\t" + outRuleKey, "x", 1L));
        assertNull(rules.apply("pick\t" + outRuleKey + "\t" + furnace.getId(), "x", 1L));
        assertEquals(Collections.singletonList(furnace), rules.applyTo(outKey, recipes));

        assertNull(rules.apply("del\t" + outRuleKey, "x", 1L));
        assertNull(rules.apply("front\t" + outRuleKey + "\ttest:crusher", "x", 1L));
        assertEquals(Arrays.asList(crusher, craft, furnace), rules.applyTo(outKey, recipes));
        assertTrue(rules.categoryRank(outKey, "test:crusher") < rules.categoryRank(outKey, "test:furnace"));
        assertEquals(0, rules.recipeRank(outKey, crusher));
        assertEquals(Integer.MAX_VALUE, rules.categoryRank(outKey, "unknown"));

        // Machine never rule removes that machine kind.
        assertNull(rules.apply("never\t@" + "test:crusher\t" + "test:crusher\t1", "x", 1L));
        assertTrue(rules.forbidsMachine("test:crusher", "test:crusher"));
        assertEquals(Arrays.asList(craft, furnace), rules.applyTo(outKey, recipes));
        // Machine pick pins the matching machine recipe and lowers its rank.
        assertNull(rules.apply("pick\t@" + "test:furnace\t" + "test:furnace", "x", 1L));
        assertEquals("test:furnace", rules.machinePick("test:furnace"));
        assertTrue(rules.recipeRank(outKey, furnace) < rules.recipeRank(outKey, craft));
    }

    @Test
    void plannerAndAvailabilityHonorEveryRuleKind() {
        Item out = TestItems.item();
        Item baseA = TestItems.item();
        Item baseB = TestItems.item();
        Item baseC = TestItems.item();
        ItemKey outKey = key(out);
        ItemKey baseAKey = key(baseA);
        ItemKey baseBKey = key(baseB);
        ItemKey baseCKey = key(baseC);
        CraftRecipe craft = recipe(TestItems.stack(out, 1), TestItems.stack(baseA, 1));
        CraftRecipe furnace = machine(TestItems.stack(out, 1), "test:furnace", TestItems.stack(baseB, 1));
        CraftRecipe crusher = machine(TestItems.stack(out, 1), "test:crusher", TestItems.stack(baseC, 1));
        TestRecipeSource source = new TestRecipeSource().add(craft)
            .add(furnace)
            .add(crusher);
        FakeCodec codec = new FakeCodec();
        RecipeRules rules = new RecipeRules(codec, null);
        String outRule = codec.encode(outKey);
        Map<ItemKey, Long> allStock = CraftTestUtil
            .stock(TestItems.stack(baseA, 10), TestItems.stack(baseB, 10), TestItems.stack(baseC, 10));

        // Never a recipe kind.
        assertNull(rules.apply("never\t" + outRule + "\t" + RecipeRules.CRAFTING_TYPE + "\t1", "x", 1L));
        CraftPlan plan = CraftPlanner.plan(
            TestItems.stack(out, 1),
            1L,
            allStock,
            source,
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet(),
            Collections.<String>emptySet(),
            RecipeChoices.NONE,
            rules);
        assertTrue(plan.isPossible());
        assertTrue(
            plan.getSteps()
                .get(0)
                .getRecipe()
                .getMachineType() != null);
        assertFalse(
            plan.getSteps()
                .get(0)
                .getRecipe()
                .getId()
                .equals(craft.getId()));

        // Never a single recipe.
        rules.apply("del\t" + outRule, "x", 1L);
        rules.apply("never\t" + outRule + "\t=" + furnace.getId() + "\t1", "x", 1L);
        plan = CraftPlanner.plan(
            TestItems.stack(out, 1),
            1L,
            allStock,
            source,
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet(),
            Collections.<String>emptySet(),
            RecipeChoices.NONE,
            rules);
        assertTrue(plan.isPossible());
        assertFalse(
            plan.getSteps()
                .get(0)
                .getRecipe()
                .getId()
                .equals(furnace.getId()));

        // Order tries the ranked kind first even if another recipe is cheaper.
        rules.apply("del\t" + outRule, "x", 1L);
        rules.apply("front\t" + outRule + "\ttest:crusher", "x", 1L);
        plan = CraftPlanner.plan(
            TestItems.stack(out, 1),
            1L,
            allStock,
            source,
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet(),
            Collections.<String>emptySet(),
            RecipeChoices.NONE,
            rules);
        assertTrue(plan.isPossible());
        assertEquals(
            crusher.getId(),
            plan.getSteps()
                .get(0)
                .getRecipe()
                .getId());

        // Preferred recipe beats the player's fixed recipe, and network never beats a player's fixed recipe.
        rules.apply("del\t" + outRule, "x", 1L);
        rules.apply("pick\t" + outRule + "\t" + crusher.getId(), "x", 1L);
        RecipeChoices fixedCraft = RecipeChoices.NONE.withRecipe(outKey, craft.getId());
        plan = CraftPlanner.plan(
            TestItems.stack(out, 1),
            1L,
            allStock,
            source,
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet(),
            Collections.<String>emptySet(),
            fixedCraft,
            rules);
        assertTrue(plan.isPossible());
        assertEquals(
            crusher.getId(),
            plan.getSteps()
                .get(0)
                .getRecipe()
                .getId());
        rules.apply("del\t" + outRule, "x", 1L);
        rules.apply("never\t" + outRule + "\t" + RecipeRules.CRAFTING_TYPE + "\t1", "x", 1L);
        plan = CraftPlanner.plan(
            TestItems.stack(out, 1),
            1L,
            allStock,
            source,
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet(),
            Collections.<String>emptySet(),
            fixedCraft,
            rules);
        assertTrue(plan.isPossible(), "network never wins over the player's fixed recipe");
        assertFalse(
            plan.getSteps()
                .get(0)
                .getRecipe()
                .getId()
                .equals(craft.getId()));

        // A forbidden preferred recipe falls back to the allowed recipes.
        rules.apply("del\t" + outRule, "x", 1L);
        rules.apply("pick\t" + outRule + "\t" + furnace.getId(), "x", 1L);
        rules.apply("never\t" + outRule + "\t=" + furnace.getId() + "\t1", "x", 1L);
        plan = CraftPlanner.plan(
            TestItems.stack(out, 1),
            1L,
            allStock,
            source,
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet(),
            Collections.<String>emptySet(),
            RecipeChoices.NONE,
            rules);
        assertTrue(plan.isPossible());
        assertFalse(
            plan.getSteps()
                .get(0)
                .getRecipe()
                .getId()
                .equals(furnace.getId()));

        // Machine rule forbids the furnace category; machine pick ranks it.
        rules.apply("del\t" + outRule, "x", 1L);
        rules.apply("never\t@test:furnace\ttest:furnace\t1", "x", 1L);
        plan = CraftPlanner.plan(
            TestItems.stack(out, 1),
            1L,
            allStock,
            source,
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet(),
            Collections.<String>emptySet(),
            RecipeChoices.NONE,
            rules);
        assertTrue(plan.isPossible());
        assertFalse(
            plan.getSteps()
                .get(0)
                .getRecipe()
                .getId()
                .equals(furnace.getId()));

        // Preferred material rule chooses the first listed kind before the cheaper kind.
        rules.apply("del\t@test:furnace", "x", 1L);
        Item optionA = TestItems.item();
        Item optionB = TestItems.item();
        ItemKey optionBKey = key(optionB);
        CraftRecipe mixed = CraftRecipe.of(
            TestItems.stack(out, 1),
            Arrays.asList(Ingredient.of(TestItems.stack(optionA, 1), TestItems.stack(optionB, 1))));
        TestRecipeSource optionalSource = new TestRecipeSource().add(mixed);
        RecipeRules materialRules = new RecipeRules(codec, null);
        materialRules.apply("move\t" + RecipeRules.MAT_ALL + "\t" + codec.encode(optionBKey) + "\t1", "x", 1L);
        plan = CraftPlanner.plan(
            TestItems.stack(out, 1),
            1L,
            CraftTestUtil.stock(TestItems.stack(optionA, 5), TestItems.stack(optionB, 5)),
            optionalSource,
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet(),
            Collections.<String>emptySet(),
            RecipeChoices.NONE,
            materialRules);
        assertTrue(plan.isPossible());
        assertEquals(1L, CraftTestUtil.count(plan.getItemsTaken(), TestItems.stack(optionB, 1)));
        assertEquals(0L, CraftTestUtil.count(plan.getItemsTaken(), TestItems.stack(optionA, 1)));

        // Availability honours the same rules and the cache notices rule changes.
        rules.apply("del\t" + outRule, "x", 1L);
        rules.apply("never\t" + outRule + "\ttest:crusher\t1", "x", 1L);
        rules.apply("never\t" + outRule + "\t" + RecipeRules.CRAFTING_TYPE + "\t1", "x", 1L);
        rules.apply("never\t" + outRule + "\t=" + furnace.getId() + "\t1", "x", 1L);
        rules.apply("del\t@test:furnace", "x", 1L);
        rules.apply("never\t@test:furnace\ttest:furnace\t1", "x", 1L);
        AvailabilityRecipes graph = AvailabilityRecipes.of(source);
        AvailabilityChecker.Cache cache = new AvailabilityChecker.Cache();
        Set<ItemKey> craftable = new LinkedHashSet<ItemKey>(Arrays.asList(outKey, baseAKey, baseBKey, baseCKey));
        AvailabilityChecker.Result unavailable = AvailabilityChecker.compute(
            graph,
            allStock,
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet(),
            Collections.<String>emptySet(),
            craftable,
            rules,
            Long.MAX_VALUE,
            null,
            cache);
        assertFalse(
            unavailable.getAvailable()
                .contains(outKey));
        rules.apply("del\t@test:furnace", "x", 1L);
        rules.apply("del\t" + outRule, "x", 1L);
        AvailabilityChecker.Result available = AvailabilityChecker.compute(
            graph,
            allStock,
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet(),
            Collections.<String>emptySet(),
            craftable,
            rules,
            Long.MAX_VALUE,
            null,
            cache);
        assertTrue(
            available.getAvailable()
                .contains(outKey));
        assertEquals(
            AvailabilityChecker.Verdict.YES,
            AvailabilityChecker.canMake(
                graph,
                TestItems.stack(out, 1),
                1L,
                allStock,
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet(),
                Collections.<String>emptySet(),
                rules));
    }
}
