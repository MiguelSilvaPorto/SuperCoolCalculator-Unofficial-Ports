package io.github.miguelsilvaporto.sccport.craft;

import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.assertCount;
import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.contents;
import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.count;
import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.stock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class CraftPlannerTest {

    private static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count, 0);
    }

    private static ItemStack stack(Item item, int count, int damage) {
        return new ItemStack(item, count, damage);
    }

    private static CraftRecipe recipe(ItemStack output, ItemStack... ingredientStacks) {
        Ingredient[] ingredients = new Ingredient[ingredientStacks.length];
        for (int i = 0; i < ingredientStacks.length; i++) {
            ingredients[i] = Ingredient.of(ingredientStacks[i]);
        }
        return CraftRecipe.of(output, ingredients);
    }

    /** A recipe that asks for a plain sword must never take the enchanted, the named or the filled one. */
    @Test
    void enchantedRenamedAndFilledItemsAreNeverUsedUp() {
        Item sword = TestItems.singleItem();
        Item result = TestItems.item();
        TestRecipeSource source = new TestRecipeSource().add(recipe(stack(result, 1), stack(sword, 1)));
        ItemStack enchanted = stack(sword, 1);
        enchanted.stackTagCompound = new NBTTagCompound();
        enchanted.stackTagCompound.setTag("ench", new net.minecraft.nbt.NBTTagList());
        ItemStack named = stack(sword, 1);
        NBTTagCompound display = new NBTTagCompound();
        display.setString("Name", "Mine");
        named.stackTagCompound = new NBTTagCompound();
        named.stackTagCompound.setTag("display", display);
        ItemStack filled = stack(sword, 1);
        net.minecraft.nbt.NBTTagList inside = new net.minecraft.nbt.NBTTagList();
        inside.appendTag(new NBTTagCompound());
        filled.stackTagCompound = new NBTTagCompound();
        filled.stackTagCompound.setTag("Items", inside);

        assertFalse(
            CraftPlanner.plan(stack(result, 1), 1L, stock(enchanted, named, filled), source)
                .isPossible());
        ItemStack charged = stack(sword, 1);
        charged.stackTagCompound = new NBTTagCompound();
        charged.stackTagCompound.setInteger("charge", 5);
        CraftPlan plan = CraftPlanner.plan(stack(result, 1), 1L, stock(enchanted, charged), source);
        assertTrue(plan.isPossible(), "other data, such as a charge, is still accepted");
        assertEquals(
            java.util.Collections.singleton(ItemKey.of(charged)),
            plan.getItemsTaken()
                .keySet());

        TestRecipeSource exact = new TestRecipeSource().add(recipe(stack(result, 1), enchanted));
        assertTrue(
            CraftPlanner.plan(stack(result, 1), 1L, stock(enchanted), exact)
                .isPossible(),
            "a recipe that names the enchantment may use it");
    }

    /** From a real game: seven logs and one stored stick, and the pickaxe asked for a rare root. */
    @Test
    void oneStoredPieceDoesNotHideTheWayToTheNextOne() {
        for (int kept = 0; kept < 3; kept++) {
            Item log = TestItems.item();
            Item planks = TestItems.item();
            Item stick = TestItems.item();
            Item tool = TestItems.singleItem();
            TestRecipeSource source = new TestRecipeSource().add(recipe(stack(planks, 1), stack(log, 1)))
                .add(recipe(stack(stick, 2), stack(planks, 1), stack(planks, 1)))
                .add(recipe(stack(tool, 1), stack(stick, 1), stack(stick, 1), stack(planks, 1)));
            Map<ItemKey, Long> stock = kept == 0 ? stock(stack(log, 7)) : stock(stack(log, 7), stack(stick, kept));
            CraftPlan plan = CraftPlanner.plan(stack(tool, 1), 1L, stock, source);
            assertTrue(plan.isPossible(), "stored sticks: " + kept);
        }
    }

    @Test
    void plansLogToPlanksToSticksToToolAndExecutesIt() {
        Item log = TestItems.item();
        Item planks = TestItems.item();
        Item stick = TestItems.item();
        Item tool = TestItems.singleItem();

        TestRecipeSource source = new TestRecipeSource();
        CraftRecipe planksRecipe = recipe(stack(planks, 4), stack(log, 1));
        CraftRecipe stickRecipe = recipe(stack(stick, 4), stack(planks, 1), stack(planks, 1));
        CraftRecipe toolRecipe = recipe(stack(tool, 1), stack(stick, 1), stack(stick, 1), stack(planks, 1));
        source.add(planksRecipe)
            .add(stickRecipe)
            .add(toolRecipe);

        TestInventory inventory = new TestInventory(10);
        inventory.put(0, stack(log, 1));

        CraftPlan plan = CraftPlanner.plan(stack(tool, 1), 1L, stock(stack(log, 1)), source);
        assertTrue(plan.isPossible());
        assertEquals(PlanProblem.NONE, plan.getProblem());
        assertEquals(
            3,
            plan.getSteps()
                .size());
        assertEquals(
            planksRecipe,
            plan.getSteps()
                .get(0)
                .getRecipe());
        assertEquals(
            stickRecipe,
            plan.getSteps()
                .get(1)
                .getRecipe());
        assertEquals(
            toolRecipe,
            plan.getSteps()
                .get(2)
                .getRecipe());
        assertEquals(
            Long.valueOf(1L),
            plan.getSteps()
                .get(0)
                .getItemsUsed()
                .get(ItemKey.of(stack(log, 1))));
        assertEquals(
            Long.valueOf(2L),
            plan.getSteps()
                .get(1)
                .getItemsUsed()
                .get(ItemKey.of(stack(planks, 1))));
        assertEquals(
            Long.valueOf(2L),
            plan.getSteps()
                .get(2)
                .getItemsUsed()
                .get(ItemKey.of(stack(stick, 1))));
        assertEquals(
            Long.valueOf(1L),
            plan.getSteps()
                .get(2)
                .getItemsUsed()
                .get(ItemKey.of(stack(planks, 1))));

        assertCount(plan.getItemsTaken(), stack(log, 1), 1L);
        assertEquals(
            1,
            plan.getItemsTaken()
                .size());
        assertCount(plan.getItemsLeft(), stack(tool, 1), 1L);
        assertCount(plan.getItemsLeft(), stack(stick, 1), 2L);
        assertCount(plan.getItemsLeft(), stack(planks, 1), 1L);
        assertEquals(0L, count(plan.getLeftovers(), stack(tool, 1)));
        assertCount(plan.getLeftovers(), stack(stick, 1), 2L);
        assertCount(plan.getLeftovers(), stack(planks, 1), 1L);

        ExecutionResult result = CraftExecutor.execute(plan, CraftTestUtil.inventories(inventory));
        assertTrue(result.isSuccess(), result.getReason());
        Map<ItemKey, Long> after = contents(inventory);
        assertCount(after, stack(log, 1), 0L);
        assertCount(after, stack(planks, 1), 1L);
        assertCount(after, stack(stick, 1), 2L);
        assertCount(after, stack(tool, 1), 1L);
    }

    @Test
    void reusesStepLeftoversForLaterSteps() {
        Item log = TestItems.item();
        Item planks = TestItems.item();
        Item chest = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(planks, 4), stack(log, 1)))
            .add(recipe(stack(chest, 1), stack(planks, 1), stack(planks, 1), stack(planks, 1)));

        CraftPlan plan = CraftPlanner.plan(stack(chest, 1), 1L, stock(stack(log, 1), stack(planks, 1)), source);
        assertTrue(plan.isPossible());
        assertEquals(
            2,
            plan.getSteps()
                .size());
        // One plank in stock + one log -> 4 more planks; only one craft of planks is needed.
        assertEquals(
            1L,
            plan.getSteps()
                .get(0)
                .getTimes());
        assertCount(plan.getItemsTaken(), stack(log, 1), 1L);
        assertCount(plan.getItemsTaken(), stack(planks, 1), 1L);
        assertCount(plan.getItemsLeft(), stack(chest, 1), 1L);
        assertCount(plan.getItemsLeft(), stack(planks, 1), 2L);
    }

    @Test
    void prefersPossibleRecipeAndThenRecipeWithLessMissing() {
        Item out = TestItems.item();
        Item base = TestItems.item();
        Item impossible = TestItems.item();
        Item rarer = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), stack(impossible, 1)))
            .add(recipe(stack(out, 1), stack(base, 1)));

        CraftPlan possible = CraftPlanner.plan(stack(out, 1), 1L, stock(stack(base, 1)), source);
        assertTrue(possible.isPossible());
        assertEquals(
            1,
            possible.getSteps()
                .size());
        assertCount(
            possible.getSteps()
                .get(0)
                .getItemsUsed(),
            stack(base, 1),
            1L);

        TestRecipeSource onlyImpossible = new TestRecipeSource();
        onlyImpossible.add(recipe(stack(out, 1), stack(impossible, 1)))
            .add(recipe(stack(out, 1), stack(rarer, 1), stack(rarer, 1), stack(rarer, 1)));
        CraftPlan missing = CraftPlanner.plan(stack(out, 1), 1L, stock(), onlyImpossible);
        assertFalse(missing.isPossible());
        assertCount(missing.getMissingItems(), stack(impossible, 1), 1L);
        assertEquals(0L, count(missing.getMissingItems(), stack(rarer, 1)));
        assertEquals(
            1,
            missing.getSteps()
                .size(),
            "the missing plan keeps the step it planned");
    }

    @Test
    void usesOreDictionaryAlternativesFromStockOrCraftsTheAvailableOne() {
        Item oreA = TestItems.item();
        Item oreB = TestItems.item();
        Item base = TestItems.item();
        Item out = TestItems.item();
        Ingredient anyOre = Ingredient.of(stack(oreA, 1), stack(oreB, 1));
        CraftRecipe recipe = CraftRecipe.of(stack(out, 1), anyOre);
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe)
            .add(recipe(stack(oreA, 1), stack(base, 1)));

        CraftPlan fromStock = CraftPlanner.plan(stack(out, 1), 1L, stock(stack(oreB, 1)), source);
        assertTrue(fromStock.isPossible());
        assertEquals(
            1,
            fromStock.getSteps()
                .size());
        assertCount(
            fromStock.getSteps()
                .get(0)
                .getItemsUsed(),
            stack(oreB, 1),
            1L);
        assertCount(fromStock.getItemsTaken(), stack(oreB, 1), 1L);

        CraftPlan fromCraft = CraftPlanner.plan(stack(out, 1), 1L, stock(stack(base, 1)), source);
        assertTrue(fromCraft.isPossible());
        assertEquals(
            2,
            fromCraft.getSteps()
                .size());
        assertCount(fromCraft.getItemsTaken(), stack(base, 1), 1L);
        assertCount(fromCraft.getItemsLeft(), stack(out, 1), 1L);
    }

    @Test
    void severalKindsTogetherAreEnoughWhenNoSingleOneIs() {
        Item oakLog = TestItems.item();
        Item birchLog = TestItems.item();
        Item oak = TestItems.item();
        Item birch = TestItems.item();
        Item chest = TestItems.item();
        Ingredient planks = Ingredient.of(stack(oak, 1), stack(birch, 1));
        TestRecipeSource source = new TestRecipeSource();
        source.add(CraftRecipe.of(stack(chest, 1), planks, planks, planks, planks, planks, planks, planks, planks))
            .add(recipe(stack(oak, 4), stack(oakLog, 1)))
            .add(recipe(stack(birch, 4), stack(birchLog, 1)));

        CraftPlan one = CraftPlanner.plan(stack(chest, 1), 1L, stock(stack(oakLog, 1), stack(birchLog, 1)), source);
        assertTrue(one.isPossible(), one.getProblemMessage());
        assertCount(one.getItemsTaken(), stack(oakLog, 1), 1L);
        assertCount(one.getItemsTaken(), stack(birchLog, 1), 1L);

        TestInventory inventory = new TestInventory(10);
        inventory.put(0, stack(oakLog, 1));
        inventory.put(1, stack(birchLog, 1));
        ExecutionResult result = CraftExecutor.execute(one, CraftTestUtil.inventories(inventory));
        assertTrue(result.isSuccess(), result.getReason());
        assertCount(contents(inventory), stack(chest, 1), 1L);

        CraftPlan many = CraftPlanner.plan(stack(chest, 1), 10L, stock(stack(oakLog, 5), stack(birchLog, 15)), source);
        assertTrue(many.isPossible(), many.getProblemMessage());
        assertCount(many.getItemsTaken(), stack(oakLog, 1), 5L);
        assertCount(many.getItemsTaken(), stack(birchLog, 1), 15L);

        assertFalse(
            CraftPlanner.plan(stack(chest, 1), 10L, stock(stack(oakLog, 5), stack(birchLog, 14)), source)
                .isPossible());
    }

    @Test
    void ingotAndBlockLoopTerminatesWithoutCreatingItems() {
        Item ingot = TestItems.item();
        Item block = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source
            .add(
                recipe(
                    stack(block, 1),
                    stack(ingot, 1),
                    stack(ingot, 1),
                    stack(ingot, 1),
                    stack(ingot, 1),
                    stack(ingot, 1),
                    stack(ingot, 1),
                    stack(ingot, 1),
                    stack(ingot, 1),
                    stack(ingot, 1)))
            .add(recipe(stack(ingot, 9), stack(block, 1)));

        CraftPlan noStockBlock = CraftPlanner.plan(stack(block, 1), 1L, stock(), source);
        assertFalse(noStockBlock.isPossible());
        assertCount(noStockBlock.getMissingItems(), stack(block, 1), 1L);
        assertTrue(
            noStockBlock.getSteps()
                .isEmpty(),
            "a loop-only recipe is not a step");

        CraftPlan noStockIngot = CraftPlanner.plan(stack(ingot, 9), 1L, stock(), source);
        assertFalse(noStockIngot.isPossible());
        assertCount(noStockIngot.getMissingItems(), stack(ingot, 1), 1L);

        CraftPlan stockBlockTooFew = CraftPlanner.plan(stack(block, 1), 2L, stock(stack(block, 1)), source);
        assertFalse(stockBlockTooFew.isPossible());
        assertTrue(
            stockBlockTooFew.getSteps()
                .isEmpty());

        CraftPlan stockIngots = CraftPlanner.plan(stack(block, 1), 1L, stock(stack(ingot, 9)), source);
        assertTrue(stockIngots.isPossible());
        assertEquals(
            1,
            stockIngots.getSteps()
                .size());
        assertCount(stockIngots.getItemsTaken(), stack(ingot, 1), 9L);
        assertCount(stockIngots.getItemsLeft(), stack(block, 1), 1L);

        CraftPlan stockBlockToIngots = CraftPlanner.plan(stack(ingot, 1), 9L, stock(stack(block, 1)), source);
        assertTrue(stockBlockToIngots.isPossible());
        assertCount(stockBlockToIngots.getItemsTaken(), stack(block, 1), 1L);
        assertCount(stockBlockToIngots.getItemsLeft(), stack(ingot, 1), 9L);
    }

    @Test
    void recipeThatNeedsItsOwnOutputDoesNotLoopOrCreateItems() {
        Item self = TestItems.item();
        Item base = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(self, 1), stack(self, 1), stack(base, 1)));

        CraftPlan missing = CraftPlanner.plan(stack(self, 1), 1L, stock(), source);
        assertFalse(missing.isPossible());
        assertTrue(
            missing.getSteps()
                .isEmpty());

        CraftPlan enoughStock = CraftPlanner.plan(stack(self, 1), 1L, stock(stack(self, 1)), source);
        assertTrue(enoughStock.isPossible());
        assertTrue(
            enoughStock.getSteps()
                .isEmpty());
        assertCount(enoughStock.getItemsTaken(), stack(self, 1), 1L);
        assertCount(enoughStock.getItemsLeft(), stack(self, 1), 1L);
    }

    @Test
    void returnsContainerItemsSuchAsEmptyBuckets() {
        Item filled = TestItems.item();
        Item empty = TestItems.item();
        filled.setContainerItem(empty);
        Item out = TestItems.item();
        CraftRecipe recipe = CraftRecipe.of(stack(out, 1), Ingredient.of(stack(filled, 1)));
        assertEquals(
            1,
            recipe.getLeftovers()
                .size());
        CraftTestUtil.assertStackEquals(
            stack(empty, 1),
            recipe.getLeftovers()
                .get(0));
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe);

        CraftPlan plan = CraftPlanner.plan(stack(out, 1), 1L, stock(stack(filled, 2)), source);
        assertTrue(plan.isPossible());
        assertCount(plan.getItemsTaken(), stack(filled, 1), 1L);
        assertCount(plan.getItemsLeft(), stack(out, 1), 1L);
        assertCount(plan.getItemsLeft(), stack(empty, 1), 1L);
        assertCount(plan.getLeftovers(), stack(empty, 1), 1L);
        assertCount(
            plan.getSteps()
                .get(0)
                .getItemsUsed(),
            stack(filled, 1),
            1L);
    }

    @Test
    void reportsAllMissingBaseMaterialsWithExactCounts() {
        Item out = TestItems.item();
        Item a = TestItems.item();
        Item b = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), stack(a, 1), stack(a, 1), stack(b, 1), stack(b, 1), stack(b, 1)));
        CraftPlan plan = CraftPlanner.plan(stack(out, 1), 1L, stock(stack(a, 1)), source);
        assertFalse(plan.isPossible());
        assertTrue(
            plan.getMissingFluids()
                .isEmpty());
        assertCount(plan.getMissingItems(), stack(a, 1), 1L);
        assertCount(plan.getMissingItems(), stack(b, 1), 3L);
        assertEquals(
            2,
            plan.getMissingItems()
                .size());
        assertEquals(
            1,
            plan.getSteps()
                .size());
        assertEquals(
            1L,
            plan.getSteps()
                .get(0)
                .getTimes());
        assertCount(plan.getItemsTaken(), stack(a, 1), 1L);
    }

    @Test
    void reportsExactMissingBaseMaterials() {
        Item log = TestItems.item();
        Item planks = TestItems.item();
        Item stick = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(planks, 4), stack(log, 1)))
            .add(recipe(stack(stick, 4), stack(planks, 1), stack(planks, 1)));

        CraftPlan plan = CraftPlanner.plan(stack(stick, 1), 10L, stock(), source);
        assertFalse(plan.isPossible());
        assertTrue(
            plan.getMissingFluids()
                .isEmpty());
        assertCount(plan.getMissingItems(), stack(log, 1), 2L);
        assertEquals(
            1,
            plan.getMissingItems()
                .size());
        assertEquals(
            2,
            plan.getSteps()
                .size(),
            "planks and sticks steps are kept for the missing logs");

        CraftPlan partial = CraftPlanner.plan(stack(stick, 1), 10L, stock(stack(log, 1)), source);
        assertFalse(partial.isPossible());
        assertCount(partial.getMissingItems(), stack(log, 1), 1L);

        CraftPlan enough = CraftPlanner.plan(stack(stick, 1), 10L, stock(stack(log, 2)), source);
        assertTrue(enough.isPossible());
        assertCount(enough.getItemsTaken(), stack(log, 1), 2L);
        assertCount(enough.getItemsLeft(), stack(stick, 1), 12L);
        assertCount(enough.getLeftovers(), stack(stick, 1), 2L);
    }

    @Test
    void keepsNbtAndDamageApartInRecipesAndStock() {
        Item part = TestItems.item();
        Item base = TestItems.item();
        ItemStack outputPlain = stack(part, 1, 1);
        ItemStack outputTagged = stack(part, 1, 1);
        outputTagged.stackTagCompound = new NBTTagCompound();
        outputTagged.stackTagCompound.setString("kind", "special");

        CraftRecipe plainRecipe = recipe(outputPlain, stack(base, 1));
        CraftRecipe taggedRecipe = recipe(outputTagged, stack(base, 1));
        TestRecipeSource source = new TestRecipeSource();
        source.add(plainRecipe)
            .add(taggedRecipe);

        ItemStack stockPlain = stack(part, 1, 1);
        ItemStack stockOtherDamage = stack(part, 1, 2);
        CraftPlan plan = CraftPlanner
            .plan(outputTagged, 1L, stock(stockPlain, stockOtherDamage, stack(base, 1)), source);
        assertTrue(plan.isPossible());
        assertEquals(
            1,
            plan.getSteps()
                .size());
        assertEquals(
            taggedRecipe,
            plan.getSteps()
                .get(0)
                .getRecipe());
        assertCount(plan.getItemsTaken(), stack(base, 1), 1L);
        assertCount(plan.getItemsLeft(), outputTagged, 1L);
        assertEquals(0L, count(plan.getItemsTaken(), stockPlain));
        assertEquals(0L, count(plan.getItemsLeft(), stockPlain));

        CraftPlan direct = CraftPlanner
            .plan(outputTagged, 1L, stock(stockPlain, stack(part, 1, 2), outputTagged), source);
        assertTrue(direct.isPossible());
        assertTrue(
            direct.getSteps()
                .isEmpty());
        assertCount(direct.getItemsTaken(), outputTagged, 1L);
        assertCount(direct.getItemsLeft(), outputTagged, 1L);
    }

    @Test
    void ingredientMatchingKeepsNbtAndDamageApart() {
        Item base = TestItems.item();
        Item out = TestItems.item();
        ItemStack taggedA = stack(base, 1);
        taggedA.stackTagCompound = new NBTTagCompound();
        taggedA.stackTagCompound.setInteger("stage", 1);
        ItemStack taggedB = stack(base, 1);
        taggedB.stackTagCompound = new NBTTagCompound();
        taggedB.stackTagCompound.setInteger("stage", 2);
        ItemStack damaged = stack(base, 1, 1);

        TestRecipeSource taggedSource = new TestRecipeSource();
        taggedSource.add(recipe(stack(out, 1), taggedA));
        CraftPlan wrongNbt = CraftPlanner.plan(stack(out, 1), 1L, stock(taggedB), taggedSource);
        assertFalse(wrongNbt.isPossible());
        assertCount(wrongNbt.getMissingItems(), taggedA, 1L);
        assertFalse(
            wrongNbt.getMissingItems()
                .containsKey(ItemKey.of(taggedB)));
        CraftPlan rightNbt = CraftPlanner.plan(stack(out, 1), 1L, stock(taggedA, taggedB), taggedSource);
        assertTrue(rightNbt.isPossible());
        assertCount(rightNbt.getItemsTaken(), taggedA, 1L);
        assertEquals(0L, count(rightNbt.getItemsTaken(), taggedB));

        TestRecipeSource damageSource = new TestRecipeSource();
        damageSource.add(recipe(stack(out, 1), damaged));
        CraftPlan wrongDamage = CraftPlanner.plan(stack(out, 1), 1L, stock(stack(base, 1, 0)), damageSource);
        assertFalse(wrongDamage.isPossible());
        assertCount(wrongDamage.getMissingItems(), damaged, 1L);
        CraftPlan rightDamage = CraftPlanner.plan(stack(out, 1), 1L, stock(damaged), damageSource);
        assertTrue(rightDamage.isPossible());
        assertCount(rightDamage.getItemsTaken(), damaged, 1L);
    }

    @Test
    void recipesAreImmutableAndCopyTheirStacks() {
        Item base = TestItems.item();
        Item out = TestItems.item();
        ItemStack output = stack(out, 2);
        output.stackTagCompound = new NBTTagCompound();
        output.stackTagCompound.setInteger("v", 1);
        ItemStack accepted = stack(base, 1);
        CraftRecipe recipe = CraftRecipe.of(output, Ingredient.of(accepted));

        output.stackSize = 9;
        output.stackTagCompound.setInteger("v", 2);
        accepted.stackSize = 7;
        assertEquals(2, recipe.getOutputCount());
        assertEquals(1, recipe.getOutput().stackTagCompound.getInteger("v"));
        assertEquals(
            1,
            recipe.getIngredients()
                .get(0)
                .getAccepted()
                .get(0).stackSize);

        ItemStack returnedOutput = recipe.getOutput();
        returnedOutput.stackSize = 5;
        returnedOutput.stackTagCompound.setInteger("v", 3);
        ItemStack returnedInput = recipe.getIngredients()
            .get(0)
            .getAccepted()
            .get(0);
        returnedInput.stackSize = 4;
        assertEquals(2, recipe.getOutputCount());
        assertEquals(1, recipe.getOutput().stackTagCompound.getInteger("v"));
        assertEquals(
            1,
            recipe.getIngredients()
                .get(0)
                .getAccepted()
                .get(0).stackSize);
    }

    @Test
    void aSearchThatIsTooLargeReportsTheLimitInsteadOfMissingMaterials() {
        TestRecipeSource source = new TestRecipeSource();
        Item flint = TestItems.item();
        Item[] level = new Item[30];
        for (int i = 0; i < level.length; i++) {
            level[i] = TestItems.item();
        }
        for (int i = 0; i + 1 < level.length; i++) {
            Item left = TestItems.item();
            Item right = TestItems.item();
            source.add(recipe(stack(level[i], 1), stack(left, 1), stack(right, 1)));
            source.add(recipe(stack(left, 1), stack(level[i + 1], 1)));
            source.add(recipe(stack(right, 1), stack(level[i + 1], 1)));
        }
        Item chest = TestItems.item();
        source.add(recipe(stack(chest, 1), stack(flint, 1), stack(level[0], 1)));

        CraftPlan plan = CraftPlanner.plan(stack(chest, 1), 1, stock(), source);
        assertFalse(plan.isPossible());
        assertTrue(plan.isLimitReached(), "a limit is never reported as missing materials");
        assertTrue(plan.getProblem() == PlanProblem.VISITED_LIMIT || plan.getProblem() == PlanProblem.DEPTH_LIMIT);
        assertFalse(plan.hasMissing());
        assertTrue(
            plan.getSteps()
                .isEmpty());
    }

    @Test
    void hugeAmountsDoNotOverflowSilentlyAndReasonableHugeOrdersPlan() {
        Item base = TestItems.item();
        Item out = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 3), stack(base, 1)));

        CraftPlan overflow = CraftPlanner.plan(stack(out, 1), Long.MAX_VALUE, stock(stack(base, 1)), source);
        assertFalse(overflow.isPossible());
        assertTrue(overflow.isLimitReached());
        assertEquals(PlanProblem.ARITHMETIC_OVERFLOW, overflow.getProblem());

        TestRecipeSource bigSource = new TestRecipeSource();
        bigSource.add(recipe(stack(out, 1), stack(base, 1)));
        CraftPlan big = CraftPlanner.plan(stack(out, 1), 1000000000L, stock(stack(base, 1000000000)), bigSource);
        assertTrue(big.isPossible());
        assertEquals(
            1,
            big.getSteps()
                .size());
        assertEquals(
            1000000000L,
            big.getSteps()
                .get(0)
                .getTimes());
        assertCount(big.getItemsTaken(), stack(base, 1), 1000000000L);
        assertCount(big.getItemsLeft(), stack(out, 1), 1000000000L);
    }

    @Test
    void visitedNodeLimitIsReportedInsteadOfHanging() {
        Item out = TestItems.item();
        Item raw = TestItems.item();
        Item other = TestItems.item();
        int ingredientCount = CraftPlanner.MAX_VISITED_NODES + 10;
        Ingredient[] ingredients = new Ingredient[ingredientCount];
        for (int i = 0; i < ingredients.length; i++) {
            ingredients[i] = Ingredient.of(stack(raw, 1), stack(other, 1, i));
        }
        TestRecipeSource source = new TestRecipeSource();
        source.add(CraftRecipe.of(stack(out, 1), ingredients));
        CraftPlan plan = CraftPlanner.plan(stack(out, 1), 1L, stock(stack(raw, ingredientCount)), source);
        assertFalse(plan.isPossible());
        assertEquals(PlanProblem.VISITED_LIMIT, plan.getProblem());
        assertTrue(plan.isLimitReached());
        assertTrue(
            plan.getSteps()
                .isEmpty());

        // Without the material no search is needed: the answer names it instead of a limit.
        Item repeatedOut = TestItems.item();
        Ingredient ingredient = Ingredient.of(stack(raw, 1));
        Ingredient[] repeated = new Ingredient[ingredientCount];
        for (int i = 0; i < repeated.length; i++) {
            repeated[i] = ingredient;
        }
        TestRecipeSource repeatedSource = new TestRecipeSource();
        repeatedSource.add(CraftRecipe.of(stack(repeatedOut, 1), repeated));
        CraftPlan without = CraftPlanner.plan(stack(repeatedOut, 1), 1L, stock(), repeatedSource);
        assertFalse(without.isPossible());
        assertEquals(PlanProblem.NONE, without.getProblem());
        assertCount(without.getMissingItems(), stack(raw, 1), ingredientCount);
    }

    @Test
    void aRecipeChainThatIsTooDeepNamesWhatIsMissingInsteadOfHanging() {
        Item[] items = new Item[CraftPlanner.MAX_DEPTH + 5];
        TestRecipeSource source = new TestRecipeSource();
        for (int i = 0; i < items.length; i++) {
            items[i] = TestItems.item();
        }
        for (int i = 0; i < items.length - 1; i++) {
            source.add(recipe(stack(items[i], 1), stack(items[i + 1], 1)));
        }
        CraftPlan plan = CraftPlanner.plan(stack(items[0], 1), 1L, stock(), source);
        assertFalse(plan.isPossible());
        assertFalse(plan.hasMissing(), "a depth limit is reported as a limit");
        assertTrue(plan.isLimitReached());
        assertEquals(PlanProblem.DEPTH_LIMIT, plan.getProblem());
        assertTrue(
            plan.getSteps()
                .isEmpty());
    }

    @Test
    void targetAlreadyInStockPlansWithoutCrafting() {
        Item item = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        CraftPlan plan = CraftPlanner.plan(stack(item, 1), 3L, stock(stack(item, 5)), source);
        assertTrue(plan.isPossible());
        assertTrue(
            plan.getSteps()
                .isEmpty());
        assertCount(plan.getItemsTaken(), stack(item, 1), 3L);
        assertCount(plan.getItemsLeft(), stack(item, 1), 3L);
        assertTrue(
            plan.getLeftovers()
                .isEmpty());
        assertTrue(
            plan.getTools()
                .isEmpty());
    }

    @Test
    void targetAmountZeroIsTriviallyPossible() {
        Item item = TestItems.item();
        CraftPlan plan = CraftPlanner.plan(stack(item, 1), 0L, stock(), new TestRecipeSource());
        assertTrue(plan.isPossible());
        assertTrue(
            plan.getSteps()
                .isEmpty());
        assertTrue(
            plan.getItemsTaken()
                .isEmpty());
        assertTrue(
            plan.getItemsLeft()
                .isEmpty());
    }

    @Test
    void itemWithoutContainerItemIsANormalConsumedIngredient() {
        Item ordinary = TestItems.item();
        Item out = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), stack(ordinary, 1)));
        CraftPlan plan = CraftPlanner.plan(stack(out, 1), 5L, stock(stack(ordinary, 5)), source);
        assertTrue(plan.isPossible());
        assertTrue(
            plan.getTools()
                .isEmpty());
        assertCount(plan.getItemsTaken(), stack(ordinary, 1), 5L);
        assertCount(
            plan.getSteps()
                .get(0)
                .getItemsUsed(),
            stack(ordinary, 1),
            5L);
    }

    @Test
    void missingPlanPrefersGatherableRawMaterialOverUnknownAndSymbol() {
        Item tube = TestItems.item();
        Item raw = TestItems.item();
        Item unknown = TestItems.item();
        Item symbol = TestItems.item();
        final RecipeSource recipes = new TestRecipeSource().add(recipe(stack(tube, 1), stack(unknown, 1)))
            .add(recipe(stack(tube, 1), stack(symbol, 1)))
            .add(recipe(stack(tube, 1), stack(raw, 1), stack(raw, 1)));
        RecipeSource source = new RecipeSource() {

            @Override
            public java.util.Set<ItemKey> outputKeys() {
                return recipes.outputKeys();
            }

            @Override
            public List<CraftRecipe> recipesFor(ItemKey output) {
                return recipes.recipesFor(output);
            }

            @Override
            public List<CraftRecipe> recipesMatchingOutput(ItemStack pattern) {
                return recipes.recipesMatchingOutput(pattern);
            }

            @Override
            public MissingKind missingKind(ItemKey key) {
                if (key.equals(ItemKey.of(stack(raw, 1)))) {
                    return MissingKind.RAW;
                }
                if (key.equals(ItemKey.of(stack(unknown, 1)))) {
                    return MissingKind.UNKNOWN;
                }
                if (key.equals(ItemKey.of(stack(symbol, 1)))) {
                    return MissingKind.SYMBOL;
                }
                return MissingKind.UNKNOWN;
            }
        };
        CraftPlan plan = CraftPlanner.plan(stack(tube, 1), 1L, stock(), source);
        assertFalse(plan.isPossible());
        assertEquals(
            Long.valueOf(2L),
            plan.getMissingItems()
                .get(ItemKey.of(stack(raw, 1))),
            "raw material is better than unknown or symbol items: " + plan.getMissingItems());
        assertEquals(
            1,
            plan.getMissingItems()
                .size());
    }

    @Test
    void missingPlanNeverTurnsACircuitIntoItselfAgain() {
        Item circuit = TestItems.item();
        Item programmed = TestItems.item();
        Item raw = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(circuit, 1), stack(programmed, 1)))
            .add(recipe(stack(programmed, 1), stack(circuit, 1)))
            .add(recipe(stack(circuit, 1), stack(raw, 1)));
        CraftPlan plan = CraftPlanner.plan(stack(circuit, 1), 1L, stock(), source);
        assertFalse(plan.isPossible());
        assertEquals(
            Long.valueOf(1L),
            plan.getMissingItems()
                .get(ItemKey.of(stack(raw, 1))),
            "the normal recipe must win over circuit -> programmed circuit -> circuit: " + plan.getMissingItems());
        assertEquals(
            1,
            plan.getMissingItems()
                .size());
        assertFalse(
            plan.getSteps()
                .stream()
                .anyMatch(
                    step -> ItemKey.of(stack(programmed, 1))
                        .equals(
                            step.getRecipe()
                                .getOutputKey())));
    }

    @Test
    void acceptedItemsArePreferredFromStockBeforeCrafting() {
        Item out = TestItems.item();
        Item altStock = TestItems.item();
        Item altCraft = TestItems.item();
        Item base = TestItems.item();
        Ingredient alternatives = Ingredient.of(stack(altCraft, 1), stack(altStock, 1));
        TestRecipeSource source = new TestRecipeSource();
        source.add(CraftRecipe.of(stack(out, 1), alternatives))
            .add(recipe(stack(altCraft, 1), stack(base, 1)));

        CraftPlan plan = CraftPlanner.plan(stack(out, 1), 1L, stock(stack(altStock, 1), stack(base, 1)), source);
        assertTrue(plan.isPossible());
        assertEquals(
            1,
            plan.getSteps()
                .size());
        assertCount(plan.getItemsTaken(), stack(altStock, 1), 1L);
        assertCount(plan.getItemsTaken(), stack(base, 1), 0L);
        assertNotNull(
            plan.getSteps()
                .get(0));
        assertNotEquals(
            0,
            plan.getItemsLeft()
                .size());
        List<CraftStep> steps = plan.getSteps();
        assertEquals(1, steps.size());
    }
}
