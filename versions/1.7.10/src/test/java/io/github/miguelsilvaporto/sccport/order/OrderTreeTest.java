package io.github.miguelsilvaporto.sccport.order;

import static io.github.miguelsilvaporto.sccport.order.OrderTestSupport.recipe;
import static io.github.miguelsilvaporto.sccport.order.OrderTestSupport.stack;
import static io.github.miguelsilvaporto.sccport.order.OrderTestSupport.stock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipeIdentity;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class OrderTreeTest {

    private final OrderTestSupport.TestResolver resolver = new OrderTestSupport.TestResolver();

    private static CraftRecipe machine(ItemStack output, String machineType, ItemStack... ingredients) {
        List<Ingredient> slots = new ArrayList<Ingredient>();
        for (ItemStack ingredient : ingredients) {
            slots.add(Ingredient.of(ingredient));
        }
        return CraftRecipe.machine(output, machineType, Collections.<Ingredient>emptyList(), slots);
    }

    private static OrderTreeData planTree(ItemStack target, int amount, Map<ItemKey, Long> liveStock,
        RecipeSource source, RecipeChoices choices) {
        Map<ItemKey, Long> planning = OrderPlanning.planningStock(liveStock, ItemKey.of(target));
        CraftPlan plan = CraftPlanner.plan(
            target,
            amount,
            planning,
            source,
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            liveStock,
            Collections.<ItemKey>emptySet(),
            choices);
        return OrderTreeBuilder.build(1, target, amount, plan, planning, source, choices);
    }

    @Test
    void treeShowsEveryStepWithItemAmountRecipeMachineAndStorageOrCraftOrMissing() {
        Item out = resolver.item();
        Item gear = resolver.item();
        Item base = resolver.item();
        ItemStack target = stack(out, 1);
        OrderTestSupport.TestRecipeSource source = new OrderTestSupport.TestRecipeSource();
        CraftRecipe gearRecipe = recipe(stack(gear, 1), stack(base, 1));
        CraftRecipe outRecipe = recipe(stack(out, 1), stack(gear, 1));
        source.add(gearRecipe)
            .add(outRecipe);
        Map<ItemKey, Long> live = stock(stack(base, 50));

        OrderTreeData tree = planTree(target, 2, live, source, RecipeChoices.NONE);
        assertEquals(OrderTreeData.Kind.TREE, tree.getKind());
        assertNull(tree.getNoteKey());
        OrderTreeData.Node root = tree.getRoot();
        assertNotNull(root);
        assertEquals(ItemKey.of(target), root.getItem());
        assertEquals(2L, root.getAmount());
        assertEquals(OrderTreeData.NodeKind.TARGET, root.getKind());
        assertEquals(outRecipe.getId(), root.getRecipeId());
        assertEquals(2L, root.getRuns());
        assertEquals(
            1,
            root.getChildren()
                .size());
        OrderTreeData.Node gearNode = root.getChildren()
            .get(0);
        assertEquals(ItemKey.of(stack(gear, 1)), gearNode.getItem());
        assertEquals(2L, gearNode.getAmount());
        assertEquals(OrderTreeData.NodeKind.CRAFT, gearNode.getKind());
        assertEquals(gearRecipe.getId(), gearNode.getRecipeId());
        assertEquals(2L, gearNode.getRuns());
        OrderTreeData.Node baseNode = gearNode.getChildren()
            .get(0);
        assertEquals(ItemKey.of(stack(base, 1)), baseNode.getItem());
        assertEquals(2L, baseNode.getAmount());
        assertEquals(OrderTreeData.NodeKind.STORAGE, baseNode.getKind());
        assertNull(baseNode.getRecipeId());

        // The same plan with a machine recipe shows the machine type and keeps the recipe id.
        ItemStack furnaceOut = stack(out, 1);
        OrderTestSupport.TestRecipeSource machineSource = new OrderTestSupport.TestRecipeSource();
        CraftRecipe furnace = machine(furnaceOut, "minecraft:furnace", stack(base, 1));
        machineSource.add(furnace);
        OrderTreeData machineTree = planTree(furnaceOut, 3, live, machineSource, RecipeChoices.NONE);
        assertEquals(
            "minecraft:furnace",
            machineTree.getRoot()
                .getMachineType());
        assertEquals(
            furnace.getId(),
            machineTree.getRoot()
                .getRecipeId());
        assertEquals(
            3L,
            machineTree.getRoot()
                .getRuns());
        assertTrue(
            machineTree.getRoot()
                .getChildren()
                .size() == 1);
        assertEquals(
            OrderTreeData.NodeKind.STORAGE,
            machineTree.getRoot()
                .getChildren()
                .get(0)
                .getKind());
    }

    @Test
    void eightSlotsOfAnyPlanksAreOneRowThatShowsItsWood() {
        Item chest = resolver.item();
        Item planks = resolver.item();
        planks.setHasSubtypes(true);
        Item log = resolver.item();
        ItemStack any = OrderTestSupport.stack(planks, 1, 32767);
        OrderTestSupport.TestRecipeSource source = new OrderTestSupport.TestRecipeSource();
        source.add(recipe(OrderTestSupport.stack(planks, 4, 2), stack(log, 1)))
            .add(recipe(stack(chest, 1), any, any, any, any, any, any, any, any));

        OrderTreeData.Node root = planTree(stack(chest, 1), 1, stock(stack(log, 5)), source, RecipeChoices.NONE)
            .getRoot();
        assertEquals(
            1,
            root.getChildren()
                .size());
        OrderTreeData.Node made = root.getChildren()
            .get(0);
        assertEquals(ItemKey.of(OrderTestSupport.stack(planks, 1, 2)), made.getItem());
        assertEquals(8L, made.getAmount());
        assertEquals(OrderTreeData.NodeKind.CRAFT, made.getKind());
        assertEquals(2L, made.getRuns());
        assertEquals(
            ItemKey.of(stack(log, 1)),
            made.getChildren()
                .get(0)
                .getItem());
        assertEquals(
            2L,
            made.getChildren()
                .get(0)
                .getAmount());
        assertTrue(made.getAcceptedCount() >= 2, "the kind of wood can be chosen");

        // Two kinds from the storage: each has its own row with its own amount.
        root = planTree(
            stack(chest, 1),
            1,
            stock(OrderTestSupport.stack(planks, 5, 1), OrderTestSupport.stack(planks, 3, 3)),
            source,
            RecipeChoices.NONE).getRoot();
        assertEquals(
            2,
            root.getChildren()
                .size());
        assertEquals(
            8L,
            root.getChildren()
                .get(0)
                .getAmount()
                + root.getChildren()
                    .get(1)
                    .getAmount());
        assertEquals(
            OrderTreeData.NodeKind.STORAGE,
            root.getChildren()
                .get(0)
                .getKind());

        // A kind chosen by the player stays, also when there is none of it: made if possible, else missing.
        ItemKey birch = ItemKey.of(OrderTestSupport.stack(planks, 1, 2));
        RecipeChoices fixed = RecipeChoices.NONE
            .withIngredient(made.getIngredientKey(), RecipeChoices.IngredientChoice.item(birch));
        Map<ItemKey, Long> oakOnly = stock(OrderTestSupport.stack(planks, 64, 0));
        OrderTreeData.Node chosen = planTree(stack(chest, 1), 1, oakOnly, source, fixed).getRoot()
            .getChildren()
            .get(0);
        assertEquals(birch, chosen.getItem());
        assertEquals(8L, chosen.getAmount());
        assertTrue(chosen.isFixedIngredient());
        assertEquals(
            OrderTreeData.NodeKind.MISSING,
            chosen.getChildren()
                .get(0)
                .getKind(),
            "the log for it");

        // Nothing at all: red, not "comes out of storage".
        root = planTree(stack(chest, 1), 1, stock(stack(chest, 1)), source, RecipeChoices.NONE).getRoot();
        OrderTreeData.Node last = root.getChildren()
            .get(0);
        while (!last.getChildren()
            .isEmpty()) {
            last = last.getChildren()
                .get(0);
        }
        assertEquals(OrderTreeData.NodeKind.MISSING, last.getKind());
    }

    @Test
    void impossiblePlanStillBuildsARedWishTreeShowingWhereMaterialsAreMissing() {
        Item out = resolver.item();
        Item base = resolver.item();
        OrderTestSupport.TestRecipeSource source = new OrderTestSupport.TestRecipeSource();
        source.add(recipe(stack(out, 1), stack(base, 1)));
        OrderTreeData tree = planTree(stack(out, 1), 3, stock(stack(base, 1)), source, RecipeChoices.NONE);
        assertEquals(OrderTreeData.Kind.TREE, tree.getKind());
        assertEquals(OrderTreeBuilder.NOTE_WISH, tree.getNoteKey());
        OrderTreeData.Node root = tree.getRoot();
        assertNotNull(root);
        assertEquals(OrderTreeData.NodeKind.TARGET, root.getKind());
        assertEquals(
            1,
            root.getChildren()
                .size());
        OrderTreeData.Node baseNode = root.getChildren()
            .get(0);
        assertEquals(ItemKey.of(stack(base, 1)), baseNode.getItem());
        assertEquals(OrderTreeData.NodeKind.MISSING, baseNode.getKind());
        assertEquals(3L, baseNode.getAmount());
    }

    /** From play: a redstone block is pressed by a machine; the tree said that nobody knows a recipe. */
    @Test
    void aMissingThingTellsWhichMachineWouldMakeIt() throws Exception {
        Item out = resolver.item();
        final ItemKey block = ItemKey.of(stack(resolver.item(), 1));
        OrderTestSupport.TestRecipeSource source = new OrderTestSupport.TestRecipeSource() {

            @Override
            public String whyMissing(ItemKey key) {
                return key.equals(block) ? "machine:gregtech:gt.recipe.compressor" : super.whyMissing(key);
            }
        };
        source.add(recipe(stack(out, 1), block.toStack(1)));
        OrderTreeData tree = planTree(stack(out, 1), 1, stock(), source, RecipeChoices.NONE);
        OrderTreeData.Node missing = tree.getRoot()
            .getChildren()
            .get(0);
        assertEquals(OrderTreeData.NodeKind.MISSING, missing.getKind());
        assertEquals("machine:gregtech:gt.recipe.compressor", missing.getWhyMissing());
        assertNull(
            tree.getRoot()
                .getWhyMissing());
    }

    @Test
    void fixedRecipeAndIngredientAreMarkedAndNeverReplacedInTheTree() {
        Item out = resolver.item();
        Item baseA = resolver.item();
        Item baseB = resolver.item();
        ItemStack target = stack(out, 1);
        CraftRecipe fromA = recipe(target, stack(baseA, 1));
        CraftRecipe fromB = recipe(target, stack(baseB, 1));
        OrderTestSupport.TestRecipeSource source = new OrderTestSupport.TestRecipeSource();
        source.add(fromA)
            .add(fromB);
        RecipeChoices fixA = RecipeChoices.NONE.withRecipe(ItemKey.of(target), fromA.getId());
        OrderTreeData fixedTree = planTree(target, 1, stock(stack(baseB, 1)), source, fixA);
        assertTrue(fixedTree.hasFixedChoiceOnPath());
        assertEquals(OrderTreeBuilder.NOTE_PINNED, fixedTree.getNoteKey());
        OrderTreeData.Node root = fixedTree.getRoot();
        assertEquals(fromA.getId(), root.getRecipeId());
        assertTrue(root.isFixedRecipe());
        assertEquals(
            ItemKey.of(stack(baseA, 1)),
            root.getChildren()
                .get(0)
                .getItem());
        assertEquals(
            OrderTreeData.NodeKind.MISSING,
            root.getChildren()
                .get(0)
                .getKind());
        assertFalse(
            containsItem(root, ItemKey.of(stack(baseB, 1))),
            "the fixed recipe tree must not show the other recipe's material");

        Item altA = resolver.item();
        Item altB = resolver.item();
        Ingredient either = Ingredient.of(stack(altA, 1), stack(altB, 1));
        CraftRecipe eitherRecipe = CraftRecipe.of(target, either);
        OrderTestSupport.TestRecipeSource eitherSource = new OrderTestSupport.TestRecipeSource();
        eitherSource.add(eitherRecipe);
        String key = RecipeIdentity.ingredientKey(either);
        RecipeChoices fixIngredient = RecipeChoices.NONE
            .withIngredient(key, RecipeChoices.IngredientChoice.item(ItemKey.of(stack(altA, 1))));
        OrderTreeData ingredientTree = planTree(target, 1, stock(stack(altB, 1)), eitherSource, fixIngredient);
        assertEquals(OrderTreeBuilder.NOTE_PINNED, ingredientTree.getNoteKey());
        OrderTreeData.Node child = ingredientTree.getRoot()
            .getChildren()
            .get(0);
        assertEquals(ItemKey.of(stack(altA, 1)), child.getItem());
        assertEquals(OrderTreeData.NodeKind.MISSING, child.getKind());
        assertTrue(child.isFixedIngredient());
        assertFalse(child.isFixedAny());
        assertEquals(key, child.getIngredientKey());
        assertEquals(2, child.getAcceptedCount());

        RecipeChoices any = RecipeChoices.NONE.withIngredient(key, RecipeChoices.IngredientChoice.any());
        OrderTreeData anyTree = planTree(target, 1, stock(stack(altB, 1)), eitherSource, any);
        assertNull(anyTree.getNoteKey());
        OrderTreeData.Node anyChild = anyTree.getRoot()
            .getChildren()
            .get(0);
        assertEquals(ItemKey.of(stack(altB, 1)), anyChild.getItem());
        assertEquals(OrderTreeData.NodeKind.STORAGE, anyChild.getKind());
        assertTrue(anyChild.isFixedIngredient());
        assertTrue(anyChild.isFixedAny());
    }

    @Test
    void repeatAndLargePlansStayBoundedAndRoundTrip() {
        Item out = resolver.item();
        Item shared = resolver.item();
        Item a = resolver.item();
        Item b = resolver.item();
        Item base = resolver.item();
        OrderTestSupport.TestRecipeSource source = new OrderTestSupport.TestRecipeSource();
        CraftRecipe outRecipe = recipe(stack(out, 1), stack(a, 1), stack(b, 1));
        CraftRecipe aRecipe = recipe(stack(a, 1), stack(shared, 1));
        CraftRecipe bRecipe = recipe(stack(b, 1), stack(shared, 1));
        CraftRecipe sharedRecipe = recipe(stack(shared, 1), stack(base, 1));
        source.add(outRecipe)
            .add(aRecipe)
            .add(bRecipe)
            .add(sharedRecipe);
        OrderTreeData tree = planTree(stack(out, 1), 1, stock(stack(base, 1)), source, RecipeChoices.NONE);
        OrderTreeData.Node aNode = findChild(tree.getRoot(), ItemKey.of(stack(a, 1)));
        OrderTreeData.Node bNode = findChild(tree.getRoot(), ItemKey.of(stack(b, 1)));
        assertNotNull(aNode);
        assertNotNull(bNode);
        OrderTreeData.Node sharedA = aNode.getChildren()
            .get(0);
        OrderTreeData.Node sharedB = bNode.getChildren()
            .get(0);
        assertTrue(sharedA.expandable());
        assertTrue(sharedB.isRepeat());
        assertFalse(sharedB.expandable());

        // A plan with 500 crafting steps (500 intermediates from one stock base) builds and encodes
        // within the packet cap.
        Item flatOut = resolver.item();
        Item baseItem = resolver.item();
        List<Ingredient> flatIngredients = new ArrayList<Ingredient>();
        OrderTestSupport.TestRecipeSource flatSource = new OrderTestSupport.TestRecipeSource();
        for (int i = 0; i < 500; i++) {
            Item intermediate = resolver.item();
            flatSource.add(recipe(stack(intermediate, 1), stack(baseItem, 1)));
            flatIngredients.add(Ingredient.of(stack(intermediate, 1)));
        }
        flatSource.add(CraftRecipe.of(stack(flatOut, 1), flatIngredients));
        OrderTreeData chainTree = planTree(
            stack(flatOut, 1),
            1,
            stock(stack(baseItem, 500)),
            flatSource,
            RecipeChoices.NONE);
        assertTrue(chainTree.getNodeCount() >= 1000, "nodes=" + chainTree.getNodeCount());
        byte[] encoded = OrderTreeCodec.encodeBounded(chainTree, resolver, OrderLimits.MAX_TREE_BYTES);
        assertTrue(encoded.length <= OrderLimits.MAX_TREE_BYTES);
        OrderTreeData decoded = OrderTreeCodec.decode(encoded, resolver);
        assertEquals(
            chainTree.getRoot()
                .getItem(),
            decoded.getRoot()
                .getItem());
        assertTrue(decoded.getNodeCount() >= 500, "nodes=" + decoded.getNodeCount());
    }

    @Test
    void treeCodecRejectsMalformedDataAndBoundsSmallerLimits() {
        Item target = resolver.item();
        Item base = resolver.item();
        CraftRecipe recipe = recipe(stack(target, 1), stack(base, 1));
        OrderTreeData data = OrderTreeData.tree(
            7,
            ItemKey.of(stack(target, 1)),
            5,
            new OrderTreeData.Node(
                ItemKey.of(stack(target, 1)),
                5,
                OrderTreeData.NodeKind.TARGET,
                recipe.getId(),
                null,
                5,
                false,
                false,
                false,
                false,
                null,
                1,
                false,
                0,
                0,
                Arrays.asList(
                    new OrderTreeData.Node(
                        ItemKey.of(stack(base, 1)),
                        5,
                        OrderTreeData.NodeKind.STORAGE,
                        null,
                        null,
                        0,
                        false,
                        false,
                        false,
                        false,
                        null,
                        0,
                        false,
                        0,
                        0,
                        Collections.<OrderTreeData.Node>emptyList(),
                        0)),
                0),
            null);
        byte[] encoded = OrderTreeCodec.encode(data, resolver);
        OrderTreeData decoded = OrderTreeCodec.decode(encoded, resolver);
        assertEquals(7, decoded.getNonce());
        assertEquals(5, decoded.getAmount());
        assertEquals(
            data.getRoot()
                .getRecipeId(),
            decoded.getRoot()
                .getRecipeId());
        assertEquals(
            data.getRoot()
                .getChildren()
                .get(0)
                .getKind(),
            decoded.getRoot()
                .getChildren()
                .get(0)
                .getKind());

        byte[] tiny = OrderTreeCodec.encodeBounded(data, resolver, 120);
        OrderTreeData limited = OrderTreeCodec.decode(tiny, resolver);
        assertTrue(limited.isTruncated() || limited.getNodeCount() <= 2);
        assertThrows(IllegalArgumentException.class, () -> OrderTreeCodec.decode(new byte[] { 1, 2, 3 }, resolver));
        assertThrows(
            IllegalArgumentException.class,
            () -> OrderTreeCodec.decode(new byte[OrderLimits.MAX_TREE_BYTES + 1], resolver));
        assertNotNull(limited.getRoot());
        assertTrue(
            OrderTreeData.notReady(1, ItemKey.of(stack(target, 1)), 1, OrderKeys.STATE_PREPARING)
                .getKind() == OrderTreeData.Kind.NOT_READY);
        assertTrue(
            OrderTreeData.failed(1, ItemKey.of(stack(target, 1)), 1, OrderKeys.REASON_FAILED)
                .getKind() == OrderTreeData.Kind.FAILED);
    }

    @Test
    void recipePagesAreLimitedAndBoundedForItemsWithAThousandRecipes() {
        Item target = resolver.item();
        List<CraftRecipe> recipes = new ArrayList<CraftRecipe>();
        for (int i = 0; i < 1000; i++) {
            Item base = resolver.item();
            CraftRecipe crafted = recipe(stack(target, 1), stack(base, 1));
            recipes.add(crafted);
        }
        RecipeSource source = new RecipeSource() {

            @Override
            public List<CraftRecipe> recipesFor(ItemKey output) {
                return ItemKey.of(stack(target, 1))
                    .equals(output) ? recipes : Collections.<CraftRecipe>emptyList();
            }
        };
        ItemStack targetStack = stack(target, 1);
        RecipeChoices fixed = RecipeChoices.NONE.withRecipe(
            ItemKey.of(targetStack),
            recipes.get(0)
                .getId());
        OrderRecipeData first = OrderRecipeBuilder
            .build(1, targetStack, 0, OrderLimits.MAX_RECIPE_PAGE, source, fixed, stock());
        assertEquals(1000, first.getTotalCount());
        assertEquals(167, first.getTotalPages());
        assertEquals(
            OrderLimits.MAX_RECIPE_PAGE,
            first.getCards()
                .size());
        assertTrue(
            first.getCards()
                .get(0)
                .isFixed());
        assertFalse(
            first.getCards()
                .get(1)
                .isFixed());
        byte[] encoded = OrderRecipeCodec.encodeBounded(first, resolver, OrderLimits.MAX_RECIPES_BYTES);
        OrderRecipeData decoded = OrderRecipeCodec.decode(encoded, resolver);
        assertEquals(1000, decoded.getTotalCount());
        assertEquals(
            OrderLimits.MAX_RECIPE_PAGE,
            decoded.getCards()
                .size());
        assertEquals(
            first.getCards()
                .get(0)
                .getRecipeId(),
            decoded.getCards()
                .get(0)
                .getRecipeId());
        assertEquals(
            0L,
            decoded.getCards()
                .get(0)
                .getSlots()
                .get(0)
                .getOptions()
                .get(0)
                .getHave());

        OrderRecipeData last = OrderRecipeBuilder
            .build(2, targetStack, 166, OrderLimits.MAX_RECIPE_PAGE, source, fixed, stock());
        assertEquals(
            4,
            last.getCards()
                .size());
        assertTrue(
            OrderRecipeBuilder.build(3, targetStack, 167, OrderLimits.MAX_RECIPE_PAGE, source, fixed, stock())
                .getKind() == OrderRecipeData.Kind.FAILED);
        assertThrows(
            IllegalArgumentException.class,
            () -> OrderRecipeCodec.decode(new byte[OrderLimits.MAX_RECIPES_BYTES + 1], resolver));
    }

    @Test
    void largeAcceptedListsAreTrimmedToThePacketLimitAndIngredientOptionsAreSorted() {
        Item out = resolver.item();
        List<ItemStack> accepted = new ArrayList<ItemStack>();
        for (int i = 0; i < 200; i++) {
            accepted.add(stack(resolver.item(), 1));
        }
        Ingredient either = Ingredient.of(accepted);
        CraftRecipe recipe = CraftRecipe.of(stack(out, 1), either);
        RecipeSource source = new RecipeSource() {

            @Override
            public List<CraftRecipe> recipesFor(ItemKey output) {
                return ItemKey.of(stack(out, 1))
                    .equals(output) ? Collections.singletonList(recipe) : Collections.<CraftRecipe>emptyList();
            }
        };
        ItemStack outStack = stack(out, 1);
        OrderRecipeData page = OrderRecipeBuilder.build(5, outStack, 0, 1, source, RecipeChoices.NONE, stock());
        assertEquals(
            1,
            page.getCards()
                .size());
        assertTrue(
            page.getCards()
                .get(0)
                .getSlots()
                .get(0)
                .getOptions()
                .size() <= OrderLimits.MAX_ACCEPTED_ITEMS);
        byte[] encoded = OrderRecipeCodec.encodeBounded(page, resolver, 400);
        OrderRecipeData decoded = OrderRecipeCodec.decode(encoded, resolver);
        assertTrue(
            decoded.getCards()
                .get(0)
                .getSlots()
                .get(0)
                .getOptions()
                .size() <= OrderLimits.MAX_ACCEPTED_ITEMS);
        assertTrue(
            decoded.getCards()
                .get(0)
                .getSlots()
                .get(0)
                .getOptions()
                .size() >= 1);

        String ingKey = RecipeIdentity.ingredientKey(either);
        ItemKey fixedItem = ItemKey.of(accepted.get(150));
        RecipeChoices fixed = RecipeChoices.NONE.withIngredient(ingKey, RecipeChoices.IngredientChoice.item(fixedItem));
        ItemKey rich = ItemKey.of(accepted.get(3));
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(rich, Long.valueOf(99L));
        stock.put(fixedItem, Long.valueOf(1L));
        OrderIngredientData options = OrderIngredientBuilder.build(9, outStack, ingKey, source, fixed, stock);
        assertEquals(OrderIngredientData.Kind.OPTIONS, options.getKind());
        assertEquals(200, options.getTotalAccepted());
        assertEquals(
            200,
            options.getOptions()
                .size());
        assertEquals(
            fixedItem,
            options.getOptions()
                .get(0)
                .getItem(),
            "the fixed item is listed first");
        assertEquals(
            99L,
            options.getOptions()
                .get(1)
                .getHave());
        byte[] optionsBytes = OrderIngredientCodec.encodeBounded(options, resolver, OrderLimits.MAX_INGREDIENT_BYTES);
        OrderIngredientData optionsDecoded = OrderIngredientCodec.decode(optionsBytes, resolver);
        assertEquals(200, optionsDecoded.getTotalAccepted());
        assertEquals(
            fixedItem,
            optionsDecoded.getOptions()
                .get(0)
                .getItem());
        assertThrows(
            IllegalArgumentException.class,
            () -> OrderIngredientCodec.decode(new byte[OrderLimits.MAX_INGREDIENT_BYTES + 1], resolver));
    }

    @Test
    void previewMaxAndOrderPlanningObeyThePlayersFixedChoice() {
        Item out = resolver.item();
        Item baseA = resolver.item();
        Item baseB = resolver.item();
        ItemStack target = stack(out, 1);
        CraftRecipe fromA = recipe(target, stack(baseA, 1));
        CraftRecipe fromB = recipe(target, stack(baseB, 1));
        OrderTestSupport.TestRecipeSource source = new OrderTestSupport.TestRecipeSource();
        source.add(fromA)
            .add(fromB);
        Map<ItemKey, Long> live = stock(stack(baseA, 10), stack(baseB, 2));
        RecipeChoices chooseB = RecipeChoices.NONE.withRecipe(ItemKey.of(target), fromB.getId());

        OrderPlanData preview = OrderPlanning.planAnswer(
            1,
            target,
            1,
            live,
            source,
            FluidStore.empty(),
            FluidOption.AUTO,
            live,
            Collections.<ItemKey>emptySet(),
            chooseB);
        assertTrue(preview.isPossible());
        assertEquals(
            1L,
            preview.getTaken()
                .get(0)
                .getAmount(),
            "preview must consume baseB instead of baseA once");
        assertEquals(
            ItemKey.of(stack(baseB, 1)),
            preview.getTaken()
                .get(0)
                .getItem());

        OrderMaxPlanner.Result max = OrderMaxPlanner
            .evaluate(target, live, source, FluidStore.empty(), FluidOption.AUTO, chooseB);
        assertEquals(2, max.getMaxAmount(), "two baseB make two items");
        assertEquals(
            12,
            OrderMaxPlanner.evaluate(target, live, source, FluidStore.empty(), FluidOption.AUTO)
                .getMaxAmount(),
            "without the fixed choice both recipes can be mixed to make twelve");

        CraftPlan orderPlan = OrderPlanning.planCraft(
            target,
            1,
            live,
            source,
            FluidStore.empty(),
            FluidOption.AUTO,
            live,
            Collections.<ItemKey>emptySet(),
            chooseB);
        assertTrue(orderPlan.isPossible());
        assertEquals(
            fromB.getId(),
            orderPlan.getSteps()
                .get(0)
                .getRecipe()
                .getId());

        OrderPlanData impossible = OrderPlanning.planAnswer(
            2,
            target,
            1,
            stock(stack(baseA, 10)),
            source,
            FluidStore.empty(),
            FluidOption.AUTO,
            stock(stack(baseA, 10)),
            Collections.<ItemKey>emptySet(),
            chooseB);
        assertFalse(impossible.isPossible());
        assertTrue(impossible.isPinned(), "fixed missing previews carry the pinned hint");
        assertEquals(
            ItemKey.of(stack(baseB, 1)),
            impossible.getMissingItems()
                .get(0)
                .getItem());
        assertFalse(
            OrderPlanning
                .planAnswer(
                    3,
                    target,
                    1,
                    stock(stack(baseA, 10)),
                    source,
                    FluidStore.empty(),
                    FluidOption.AUTO,
                    stock(stack(baseA, 10)),
                    Collections.<ItemKey>emptySet())
                .isPinned());
    }

    private static boolean containsItem(OrderTreeData.Node node, ItemKey key) {
        if (node == null) {
            return false;
        }
        if (key.equals(node.getItem())) {
            return true;
        }
        for (OrderTreeData.Node child : node.getChildren()) {
            if (containsItem(child, key)) {
                return true;
            }
        }
        return false;
    }

    private static OrderTreeData.Node findChild(OrderTreeData.Node node, ItemKey key) {
        if (node == null) {
            return null;
        }
        for (OrderTreeData.Node child : node.getChildren()) {
            if (key.equals(child.getItem())) {
                return child;
            }
        }
        return null;
    }
}
