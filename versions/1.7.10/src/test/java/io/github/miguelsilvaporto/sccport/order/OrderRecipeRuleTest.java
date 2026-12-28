package io.github.miguelsilvaporto.sccport.order;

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
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipeRules;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

/** Recipe page rule metadata, codec, rule request and rule-aware craft tree. */
class OrderRecipeRuleTest {

    private final OrderTestSupport.TestResolver resolver = new OrderTestSupport.TestResolver();

    private static final class FakeCodec implements RecipeRules.KeyCodec {

        private final Map<ItemKey, String> forward = new HashMap<ItemKey, String>();
        private final Map<String, ItemKey> backward = new HashMap<String, ItemKey>();
        private int next = 1;

        @Override
        public String encode(ItemKey key) {
            String encoded = forward.get(key);
            if (encoded == null) {
                encoded = "key" + (next++);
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

    private static RecipeSource source(final Map<ItemKey, List<CraftRecipe>> recipes) {
        return new RecipeSource() {

            @Override
            public Set<ItemKey> outputKeys() {
                return recipes.keySet();
            }

            @Override
            public List<CraftRecipe> recipesFor(ItemKey output) {
                List<CraftRecipe> list = recipes.get(output);
                return list == null ? Collections.<CraftRecipe>emptyList() : list;
            }
        };
    }

    private static void addRecipe(Map<ItemKey, List<CraftRecipe>> recipes, CraftRecipe recipe) {
        ItemKey key = recipe.getOutputKey();
        List<CraftRecipe> list = recipes.get(key);
        if (list == null) {
            list = new ArrayList<CraftRecipe>();
            recipes.put(key, list);
        }
        list.add(recipe);
    }

    @Test
    void recipePageCarriesForbiddenRankFixedAndMachineMetadata() {
        Item target = resolver.item();
        Item baseA = resolver.item();
        Item baseB = resolver.item();
        ItemStack targetStack = OrderTestSupport.stack(target, 1);
        ItemStack baseAStack = OrderTestSupport.stack(baseA, 1);
        ItemStack baseBStack = OrderTestSupport.stack(baseB, 1);
        ItemKey targetKey = ItemKey.of(targetStack);
        CraftRecipe craft = OrderTestSupport.recipe(targetStack, baseAStack);
        CraftRecipe furnace = CraftRecipe.machine(
            targetStack,
            "test:furnace",
            Collections.<Ingredient>emptyList(),
            Collections.singletonList(Ingredient.of(baseBStack)));
        Map<ItemKey, List<CraftRecipe>> map = new LinkedHashMap<ItemKey, List<CraftRecipe>>();
        addRecipe(map, craft);
        addRecipe(map, furnace);
        RecipeSource source = source(map);
        Map<ItemKey, Long> stock = OrderTestSupport.stock(baseAStack, baseBStack);
        FakeCodec codec = new FakeCodec();
        RecipeRules rules = new RecipeRules(codec, null);
        String ruleKey = codec.encode(targetKey);
        Set<String> machines = Collections.singleton("test:furnace");

        OrderRecipeData plain = OrderRecipeBuilder
            .build(1, targetStack, 0, 6, source, RecipeChoices.NONE, stock, rules, machines);
        assertFalse(plain.hasRule());
        assertEquals(
            2,
            plain.getCards()
                .size());
        OrderRecipeData.Card plainCraft = plain.getCards()
            .get(0);
        OrderRecipeData.Card plainFurnace = plain.getCards()
            .get(1);
        assertFalse(plainCraft.isForbidden());
        assertFalse(plainFurnace.isForbidden());
        assertEquals(0, plainCraft.getRank());
        assertFalse(plainCraft.isMachineChoosable());
        assertTrue(plainCraft.isMachineRunnable());
        assertTrue(plainFurnace.isMachineChoosable());
        assertTrue(plainFurnace.isMachineRunnable());
        assertEquals(Collections.singletonList("test:furnace"), plainFurnace.getMachineChoices());

        // Never type, never recipe, ranked order and a preferred recipe that is itself forbidden.
        assertNull(rules.apply("never\t" + ruleKey + "\t" + RecipeRules.CRAFTING_TYPE + "\t1", "x", 1L));
        assertNull(rules.apply("never\t" + ruleKey + "\t=" + furnace.getId() + "\t1", "x", 1L));
        assertNull(rules.apply("front\t" + ruleKey + "\ttest:furnace", "x", 1L));
        assertNull(rules.apply("pick\t" + ruleKey + "\t" + craft.getId(), "x", 1L));
        OrderRecipeData blocked = OrderRecipeBuilder
            .build(2, targetStack, 0, 6, source, RecipeChoices.NONE, stock, rules, machines);
        assertTrue(blocked.hasRule());
        assertEquals(craft.getId(), blocked.getPreferredRecipe());
        assertEquals(Collections.singletonList("test:furnace"), blocked.getRuleOrder());
        assertTrue(
            blocked.getRuleNever()
                .contains(RecipeRules.CRAFTING_TYPE));
        assertTrue(
            blocked.getRuleNever()
                .contains(RecipeRules.recipeEntry(furnace.getId())));
        OrderRecipeData.Card blockedCraft = blocked.getCards()
            .get(0);
        OrderRecipeData.Card blockedFurnace = blocked.getCards()
            .get(1);
        assertTrue(blockedCraft.isForbiddenType());
        assertFalse(blockedCraft.isForbiddenRecipe());
        assertTrue(blockedFurnace.isForbiddenRecipe());
        assertFalse(blockedFurnace.isForbiddenType());
        assertEquals(1, blockedFurnace.getRank());
        assertFalse(blockedFurnace.isFixed(), "forbidden cards are never fixed");
        assertFalse(blockedCraft.isFixed(), "a forbidden preferred recipe is not the fixed recipe");

        // Clearing the recipe never and choosing the furnace preferred recipe fixes it over the player's craft choice.
        assertNull(rules.apply("never\t" + ruleKey + "\t=" + furnace.getId() + "\t0", "x", 1L));
        assertNull(rules.apply("pick\t" + ruleKey + "\t" + furnace.getId(), "x", 1L));
        RecipeChoices playerFixedCraft = RecipeChoices.NONE.withRecipe(targetKey, craft.getId());
        OrderRecipeData preferred = OrderRecipeBuilder
            .build(3, targetStack, 0, 6, source, playerFixedCraft, stock, rules, machines);
        assertTrue(
            preferred.getCards()
                .get(1)
                .isFixed());
        assertFalse(
            preferred.getCards()
                .get(0)
                .isFixed());

        // The preferred recipe is forbidden by its type: the player's allowed craft recipe is used.
        assertNull(rules.apply("never\t" + ruleKey + "\t" + RecipeRules.CRAFTING_TYPE + "\t0", "x", 1L));
        assertNull(rules.apply("never\t" + ruleKey + "\ttest:furnace\t1", "x", 1L));
        OrderRecipeData fallback = OrderRecipeBuilder
            .build(4, targetStack, 0, 6, source, playerFixedCraft, stock, rules, machines);
        assertEquals(furnace.getId(), fallback.getPreferredRecipe());
        assertTrue(
            fallback.getCards()
                .get(1)
                .isForbiddenType());
        assertFalse(
            fallback.getCards()
                .get(1)
                .isFixed());
        assertTrue(
            fallback.getCards()
                .get(0)
                .isFixed());
        assertEquals(
            craft.getId(),
            fallback.getCards()
                .get(0)
                .getRecipeId());

        // Machine never makes the machine slot not runnable; picking it clears that never.
        assertNull(rules.apply("del\t" + ruleKey, "x", 1L));
        assertNull(rules.apply("never\t@test:furnace\ttest:furnace\t1", "x", 1L));
        OrderRecipeData machineNever = OrderRecipeBuilder
            .build(5, targetStack, 0, 6, source, RecipeChoices.NONE, stock, rules, machines);
        assertFalse(
            machineNever.getCards()
                .get(1)
                .isMachineRunnable());
        assertNull(
            machineNever.getCards()
                .get(1)
                .getMachinePick());
        assertNull(rules.apply("pick\t@" + "test:furnace\ttest:furnace", "x", 1L));
        OrderRecipeData machineRule = OrderRecipeBuilder
            .build(6, targetStack, 0, 6, source, RecipeChoices.NONE, stock, rules, machines);
        OrderRecipeData.Card machineCard = machineRule.getCards()
            .get(1);
        assertTrue(machineCard.isMachineRunnable());
        assertEquals("test:furnace", machineCard.getMachinePick());

        // Without a machine on the network a machine recipe is not runnable.
        assertNull(rules.apply("del\t@test:furnace", "x", 1L));
        OrderRecipeData noMachine = OrderRecipeBuilder
            .build(7, targetStack, 0, 6, source, RecipeChoices.NONE, stock, rules, Collections.<String>emptySet());
        assertFalse(
            noMachine.getCards()
                .get(1)
                .isMachineRunnable());
        assertTrue(
            noMachine.getCards()
                .get(0)
                .isMachineRunnable());
    }

    @Test
    void codecRoundTripsNewCardAndPageRuleFields() {
        Item target = resolver.item();
        Item ingredient = resolver.item();
        ItemStack targetStack = OrderTestSupport.stack(target, 1);
        ItemStack ingredientStack = OrderTestSupport.stack(ingredient, 1);
        OrderRecipeData.Slot slot = new OrderRecipeData.Slot(
            "ingredient",
            false,
            Collections.singletonList(new OrderIngredientData.Option(ItemKey.of(ingredientStack), 2L)),
            0);
        OrderRecipeData.Card card = new OrderRecipeData.Card(
            "recipe:one",
            2,
            "test:furnace",
            true,
            Collections.singletonList(slot),
            true,
            false,
            3,
            true,
            false,
            "test:furnace",
            Arrays.asList("test:furnace", "test:other"));
        RecipeRules.Rule rule = new RecipeRules.Rule(
            "key",
            "recipe:one",
            Arrays.asList("test:furnace", "minecraft:crafting"),
            Arrays.asList("test:other", "=recipe:two"),
            "alice",
            10L,
            null);
        OrderRecipeData page = OrderRecipeData
            .page(8, ItemKey.of(targetStack), 0, 2, 2, Collections.singletonList(card), rule);
        OrderRecipeData decoded = OrderRecipeCodec.decode(OrderRecipeCodec.encode(page, resolver), resolver);
        assertTrue(decoded.hasRule());
        assertEquals("recipe:one", decoded.getPreferredRecipe());
        assertEquals(Arrays.asList("test:furnace", "minecraft:crafting"), decoded.getRuleOrder());
        assertEquals(Arrays.asList("test:other", "=recipe:two"), decoded.getRuleNever());
        OrderRecipeData.Card roundtrip = decoded.getCards()
            .get(0);
        assertEquals("recipe:one", roundtrip.getRecipeId());
        assertEquals(2, roundtrip.getOutputCount());
        assertEquals("test:furnace", roundtrip.getMachineType());
        assertTrue(roundtrip.isFixed());
        assertTrue(roundtrip.isForbiddenType());
        assertFalse(roundtrip.isForbiddenRecipe());
        assertEquals(3, roundtrip.getRank());
        assertTrue(roundtrip.isMachineChoosable());
        assertFalse(roundtrip.isMachineRunnable());
        assertEquals("test:furnace", roundtrip.getMachinePick());
        assertEquals(Arrays.asList("test:furnace", "test:other"), roundtrip.getMachineChoices());
        OrderRecipeData limited = page.withAcceptedLimit(1);
        assertEquals(
            1,
            limited.getCards()
                .get(0)
                .getSlots()
                .get(0)
                .getOptions()
                .size());
        assertTrue(limited.hasRule());
        assertEquals("recipe:one", limited.getPreferredRecipe());
        assertEquals(
            3,
            limited.getCards()
                .get(0)
                .getRank());
        assertTrue(
            limited.getCards()
                .get(0)
                .isForbiddenType());
    }

    @Test
    void ruleRequestMessageRoundTripsAndRejectsBadInput() {
        Item target = OrderTestSupport.registeredItem();
        ItemStack stack = OrderTestSupport.stack(target, 1);
        OrderTreeRequestMessage out = OrderTreeRequestMessage
            .rule(12, 64, -3, 55, stack, 2, OrderLimits.MAX_RECIPE_PAGE, "front\tkey\ttest:furnace");
        assertTrue(out.isValid());
        ByteBuf buf = Unpooled.buffer();
        out.toBytes(buf);
        OrderTreeRequestMessage in = new OrderTreeRequestMessage();
        in.fromBytes(buf);
        assertTrue(in.isValid());
        assertEquals(12, in.getX());
        assertEquals(64, in.getY());
        assertEquals(-3, in.getZ());
        assertEquals(55, in.getNonce());
        assertEquals(OrderTreeRequestMessage.OP_RULE, in.getOperation());
        assertEquals(2, in.getPage());
        assertEquals(OrderLimits.MAX_RECIPE_PAGE, in.getPageSize());
        assertEquals("front\tkey\ttest:furnace", in.getRuleOp());
        assertNotNull(in.getItemStack());
        assertEquals(ItemKey.of(stack), ItemKey.of(in.getItemStack()));
        assertEquals(0, buf.readableBytes());

        assertFalse(
            OrderTreeRequestMessage.rule(0, 0, 0, 1, stack, 0, 6, "")
                .isValid());
        assertFalse(
            OrderTreeRequestMessage.rule(0, 0, 0, 1, stack, 0, 6, null)
                .isValid());
        char[] tooLong = new char[OrderTreeRequestMessage.MAX_RULE_OP_CHARS + 1];
        Arrays.fill(tooLong, 'x');
        assertFalse(
            OrderTreeRequestMessage.rule(0, 0, 0, 1, stack, 0, 6, new String(tooLong))
                .isValid());
        assertFalse(
            OrderTreeRequestMessage.rule(0, 0, 0, 1, stack, -1, 6, "front\tk\tt")
                .isValid());
        assertFalse(
            OrderTreeRequestMessage.rule(0, 0, 0, 1, stack, 0, OrderLimits.MAX_RECIPE_PAGE + 1, "front\tk\tt")
                .isValid());
    }

    @Test
    void craftTreeUsesNetworkPreferredAndFilteredWishRecipe() {
        Item target = resolver.item();
        Item baseA = resolver.item();
        Item baseB = resolver.item();
        ItemStack targetStack = OrderTestSupport.stack(target, 1);
        ItemStack baseAStack = OrderTestSupport.stack(baseA, 1);
        ItemStack baseBStack = OrderTestSupport.stack(baseB, 1);
        ItemKey targetKey = ItemKey.of(targetStack);
        CraftRecipe craft = OrderTestSupport.recipe(targetStack, baseAStack);
        CraftRecipe furnace = CraftRecipe.machine(
            targetStack,
            "test:furnace",
            Collections.<Ingredient>emptyList(),
            Collections.singletonList(Ingredient.of(baseBStack)));
        Map<ItemKey, List<CraftRecipe>> map = new LinkedHashMap<ItemKey, List<CraftRecipe>>();
        addRecipe(map, craft);
        addRecipe(map, furnace);
        RecipeSource source = source(map);
        FakeCodec codec = new FakeCodec();
        RecipeRules rules = new RecipeRules(codec, null);
        String ruleKey = codec.encode(targetKey);
        Map<ItemKey, Long> stock = OrderTestSupport.stock(baseAStack, baseBStack);
        assertNull(rules.apply("pick\t" + ruleKey + "\t" + furnace.getId(), "x", 1L));
        OrderTreeData tree = OrderTreePlanner.planAndBuild(
            1,
            targetStack,
            1,
            stock,
            source,
            FluidStore.empty(),
            stock,
            Collections.<ItemKey>emptySet(),
            RecipeChoices.NONE,
            rules);
        assertEquals(OrderTreeData.Kind.TREE, tree.getKind());
        assertNotNull(tree.getRoot());
        assertEquals(
            furnace.getId(),
            tree.getRoot()
                .getRecipeId());
        assertTrue(
            tree.getRoot()
                .isFixedRecipe());

        // Forbid the preferred recipe: the tree falls back to the allowed craft recipe.
        assertNull(rules.apply("never\t" + ruleKey + "\t=" + furnace.getId() + "\t1", "x", 1L));
        OrderTreeData fallback = OrderTreePlanner.planAndBuild(
            2,
            targetStack,
            1,
            stock,
            source,
            FluidStore.empty(),
            stock,
            Collections.<ItemKey>emptySet(),
            RecipeChoices.NONE,
            rules);
        assertNotNull(fallback.getRoot());
        assertEquals(
            craft.getId(),
            fallback.getRoot()
                .getRecipeId());
    }
}
