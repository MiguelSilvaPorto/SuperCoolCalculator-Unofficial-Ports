package io.github.miguelsilvaporto.sccport.craft;

import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.assertCount;
import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.count;
import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.stock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.oredict.OreDictionary;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** GregTech-like oredict tools: no-NBT placeholders, material NBT wear and reusable tools. */
class CraftOreToolTest {

    private static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count, 0);
    }

    private static CraftRecipe recipe(ItemStack output, ItemStack... ingredients) {
        Ingredient[] slots = new Ingredient[ingredients.length];
        for (int i = 0; i < ingredients.length; i++) {
            slots[i] = Ingredient.of(ingredients[i]);
        }
        return CraftRecipe.of(output, slots);
    }

    /** Tool whose container call needs material NBT; a placeholder without NBT returns null. */
    private static final class MaterialToolItem extends Item {

        private final int toolDamage;
        private final int maxUses;

        MaterialToolItem(int toolDamage, int maxUses) {
            this.toolDamage = toolDamage;
            this.maxUses = maxUses;
            setMaxStackSize(1);
        }

        @Override
        public boolean hasContainerItem(ItemStack stack) {
            return true;
        }

        @Override
        public ItemStack getContainerItem(ItemStack stack) {
            NBTTagCompound tag = stack.stackTagCompound;
            if (tag == null || !tag.hasKey("material")) {
                return null;
            }
            int wear = tag.getInteger("wear");
            if (wear + 1 >= maxUses) {
                return null;
            }
            ItemStack next = stack.copy();
            next.stackSize = 1;
            NBTTagCompound copy = (NBTTagCompound) tag.copy();
            copy.setInteger("wear", wear + 1);
            next.stackTagCompound = copy;
            return next;
        }
    }

    private static ItemStack toolTemplate(Item tool, int toolDamage) {
        return new ItemStack(tool, 1, toolDamage);
    }

    private static ItemStack realTool(MaterialToolItem tool, int toolDamage, int material, int wear) {
        ItemStack stack = new ItemStack(tool, 1, toolDamage);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("material", material);
        tag.setInteger("wear", wear);
        stack.stackTagCompound = tag;
        return stack;
    }

    private static int toolDamage() {
        return 1;
    }

    private static void addSawRecipe(TestRecipeSource source, MaterialToolItem saw, Item material) {
        source.add(recipe(realTool(saw, toolDamage(), 1, 0), stack(material, 1)));
    }

    @Test
    void noNbtPlaceholderIsNotAOneUseTool() {
        MaterialToolItem saw = new MaterialToolItem(toolDamage(), 10);
        ItemStack template = toolTemplate(saw, toolDamage());
        assertNull(ToolLogic.describe(template), "an ingredient placeholder is not a breakable tool");
        assertNotNull(ToolLogic.describeKnown(realTool(saw, toolDamage(), 1, 0)));
    }

    @Test
    void sticksWithOnlyPlanksUseTheRecipeWithoutASaw() {
        Item planks = TestItems.item();
        Item stick = TestItems.item();
        MaterialToolItem saw = new MaterialToolItem(toolDamage(), 100);
        Item sawMaterial = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(stick, 4), stack(planks, 1), toolTemplate(saw, toolDamage())));
        source.add(recipe(stack(stick, 4), stack(planks, 1), stack(planks, 1)));
        addSawRecipe(source, saw, sawMaterial);

        CraftPlan plan = CraftPlanner.plan(stack(stick, 1), 8L, stock(stack(planks, 8)), source);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        assertEquals(
            1,
            plan.getSteps()
                .size());
        assertTrue(
            plan.getTools()
                .isEmpty(),
            "the no-saw recipe was chosen");
        assertCount(plan.getItemsTaken(), stack(planks, 1), 4L);
        assertTrue(
            plan.getMissingItems()
                .isEmpty());
    }

    @Test
    void sticksWithRealSawReuseOneSawAndReturnItWorn() {
        Item planks = TestItems.item();
        Item stick = TestItems.item();
        MaterialToolItem saw = new MaterialToolItem(toolDamage(), 100);
        Item sawMaterial = TestItems.item();
        ItemStack real = realTool(saw, toolDamage(), 7, 0);
        TestRecipeSource source = new TestRecipeSource();
        CraftRecipe sawRecipe = recipe(stack(stick, 4), stack(planks, 1), toolTemplate(saw, toolDamage()));
        CraftRecipe noSaw = recipe(stack(stick, 4), stack(planks, 1), stack(planks, 1));
        source.add(sawRecipe)
            .add(noSaw)
            .add(recipe(realTool(saw, toolDamage(), 7, 0), stack(sawMaterial, 1)));

        CraftPlan plan = CraftPlanner.plan(stack(stick, 1), 8L, stock(stack(planks, 8), real), source);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        assertEquals(
            sawRecipe,
            plan.getSteps()
                .get(0)
                .getRecipe());
        assertEquals(
            2L,
            plan.getSteps()
                .get(0)
                .getTimes());
        ToolSummary summary = plan.getTools()
            .get(0);
        assertEquals(2L, summary.getUsesNeeded());
        assertEquals(1L, summary.getToolsTaken());
        assertEquals(0L, summary.getToolsCrafted());
        assertEquals(0L, summary.getToolsBroken());
        assertEquals(1L, summary.getToolsReturned());
        assertCount(plan.getItemsTaken(), real, 1L);
        assertCount(plan.getItemsTaken(), stack(planks, 1), 2L);
        ItemStack worn = realTool(saw, toolDamage(), 7, 2);
        assertCount(plan.getItemsLeft(), worn, 1L);
    }

    @Test
    void sawCanBeCraftedFromWhatItNeedsAndIsReusedUntilBroken() {
        Item planks = TestItems.item();
        Item stick = TestItems.item();
        Item sawMaterial = TestItems.item();
        MaterialToolItem saw = new MaterialToolItem(toolDamage(), 10);
        TestRecipeSource source = new TestRecipeSource();
        CraftRecipe sawCraft = recipe(realTool(saw, toolDamage(), 1, 0), stack(sawMaterial, 1));
        CraftRecipe sticks = recipe(stack(stick, 4), stack(planks, 1), toolTemplate(saw, toolDamage()));
        source.add(sawCraft)
            .add(sticks);

        CraftPlan plan = CraftPlanner.plan(stack(stick, 1), 8L, stock(stack(planks, 8), stack(sawMaterial, 2)), source);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        ToolSummary summary = plan.getTools()
            .get(0);
        assertEquals(2L, summary.getUsesNeeded());
        assertEquals(0L, summary.getToolsTaken());
        assertEquals(1L, summary.getToolsCrafted());
        assertEquals(0L, summary.getToolsBroken());
        assertEquals(1L, summary.getToolsReturned());
        assertCount(plan.getItemsTaken(), stack(sawMaterial, 1), 1L);
        assertCount(plan.getItemsTaken(), stack(planks, 1), 2L);
        assertCount(plan.getItemsLeft(), realTool(saw, toolDamage(), 1, 2), 1L);
        assertCount(plan.getItemsLeft(), stack(stick, 1), 8L);
        // Two crafts need one saw, never two saws.
        long toolSteps = 0L;
        for (CraftStep step : plan.getSteps()) {
            if (step.getRecipe() == sawCraft) {
                toolSteps += step.getTimes();
            }
        }
        assertEquals(1L, toolSteps);
    }

    @Test
    void everythingMissingStillNamesRealMaterialsAndNeverThePlaceholderAsBreaking() {
        Item planks = TestItems.item();
        Item stick = TestItems.item();
        Item sawMaterial = TestItems.item();
        MaterialToolItem saw = new MaterialToolItem(toolDamage(), 10);
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(stick, 4), stack(planks, 1), toolTemplate(saw, toolDamage())))
            .add(recipe(realTool(saw, toolDamage(), 1, 0), stack(sawMaterial, 1)));

        CraftPlan plan = CraftPlanner.plan(stack(stick, 1), 8L, stock(), source);
        assertFalse(plan.isPossible());
        assertFalse(
            plan.getMissingItems()
                .containsKey(ItemKey.of(toolTemplate(saw, toolDamage()))),
            "the no-NBT placeholder must not be reported as a tool that breaks");
        assertCount(plan.getMissingItems(), stack(planks, 1), 2L);
        assertCount(plan.getMissingItems(), stack(sawMaterial, 1), 1L);
        assertNotNull(plan.getTools());
        assertEquals(
            1L,
            plan.getTools()
                .get(0)
                .getToolsCrafted());
        assertEquals(
            0L,
            plan.getTools()
                .get(0)
                .getToolsBroken());
    }

    @Test
    void missingRealToolAsksForOnePerDurability() {
        Item base = TestItems.item();
        Item out = TestItems.item();
        MaterialToolItem saw = new MaterialToolItem(toolDamage(), 10);
        ItemStack real = realTool(saw, toolDamage(), 5, 0);
        TestRecipeSource source = new TestRecipeSource();
        CraftRecipe target = recipe(stack(out, 1), stack(base, 1), real.copy());
        source.add(target);

        CraftPlan plan = CraftPlanner.plan(stack(out, 1), 25L, stock(), source);
        assertFalse(plan.isPossible());
        assertCount(plan.getMissingItems(), real, 3L);
        assertCount(plan.getMissingItems(), stack(base, 1), 25L);
        assertEquals(
            1,
            plan.getMissingItems()
                .size() - 1);
        ToolSummary summary = plan.getTools()
            .get(0);
        assertEquals(25L, summary.getUsesNeeded());
    }

    @Test
    void wildcardDamageToolTemplateFindsCraftableDamageVariant() {
        Item material = TestItems.item();
        Item base = TestItems.item();
        Item out = TestItems.item();
        Item tool = new TestItems.DamageToolItem(5);
        ItemStack outputTool = new ItemStack(tool, 1, 3);
        ItemStack wildcardTemplate = new ItemStack(tool, 1, OreDictionary.WILDCARD_VALUE);
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(outputTool, stack(material, 1)))
            .add(recipe(stack(out, 1), stack(base, 1), wildcardTemplate));

        CraftPlan plan = CraftPlanner.plan(stack(out, 1), 2L, stock(stack(material, 1), stack(base, 2)), source);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        ToolSummary summary = plan.getTools()
            .get(0);
        assertEquals(2L, summary.getUsesNeeded());
        assertEquals(1L, summary.getToolsCrafted());
        assertEquals(1L, summary.getToolsBroken());
        assertEquals(0L, summary.getToolsReturned());
        assertCount(plan.getItemsTaken(), stack(material, 1), 1L);
    }

    @Test
    void severalToolsInOneOredictListChooseTheCheaperRealTool() {
        Item cheapMaterial = TestItems.item();
        Item expensiveMaterial = TestItems.item();
        Item base = TestItems.item();
        Item out = TestItems.item();
        MaterialToolItem sawA = new MaterialToolItem(toolDamage(), 10);
        MaterialToolItem sawB = new MaterialToolItem(toolDamage(), 10);
        ItemStack realA = realTool(sawA, toolDamage(), 1, 0);
        ItemStack realB = realTool(sawB, toolDamage(), 2, 0);
        Ingredient anySaw = Ingredient.of(toolTemplate(sawA, toolDamage()), toolTemplate(sawB, toolDamage()));
        TestRecipeSource source = new TestRecipeSource();
        CraftRecipe recipeA = recipe(realA, stack(cheapMaterial, 1));
        CraftRecipe recipeB = recipe(realB, stack(expensiveMaterial, 1), stack(expensiveMaterial, 1));
        source.add(recipeA)
            .add(recipeB)
            .add(CraftRecipe.of(stack(out, 1), Ingredient.of(stack(base, 1)), anySaw));

        CraftPlan plan = CraftPlanner.plan(
            stack(out, 1),
            2L,
            stock(stack(cheapMaterial, 1), stack(expensiveMaterial, 2), stack(base, 2)),
            source);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        assertCount(plan.getItemsTaken(), stack(cheapMaterial, 1), 1L);
        assertCount(plan.getItemsTaken(), stack(expensiveMaterial, 1), 0L);
        assertCount(plan.getItemsLeft(), realTool(sawA, toolDamage(), 1, 2), 1L);
        for (CraftStep step : plan.getSteps()) {
            assertFalse(step.getRecipe() == recipeB, "the expensive tool recipe must not be used");
        }
    }

    @Test
    void machineKeptToolPlaceholderFindsRealCraftableTool() {
        Item out = TestItems.item();
        Item base = TestItems.item();
        Item material = TestItems.item();
        MaterialToolItem saw = new MaterialToolItem(toolDamage(), 10);
        ItemStack real = realTool(saw, toolDamage(), 3, 0);
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(real, stack(material, 1)));
        CraftRecipe machine = CraftRecipe.machine(
            stack(out, 1),
            "test:machine",
            java.util.Collections.singletonList(Ingredient.of(toolTemplate(saw, toolDamage()))),
            java.util.Collections.singletonList(Ingredient.of(stack(base, 1))));
        source.add(machine);

        CraftPlan plan = CraftPlanner.plan(stack(out, 1), 2L, stock(stack(base, 2), stack(material, 1)), source);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        assertCount(plan.getItemsTaken(), stack(material, 1), 1L);
        assertCount(plan.getItemsTaken(), stack(base, 1), 2L);
        assertCount(plan.getItemsLeft(), real, 1L);
        assertCount(plan.getItemsLeft(), stack(out, 1), 2L);
        assertEquals(
            2,
            plan.getSteps()
                .size());
        assertTrue(
            plan.getMissingItems()
                .isEmpty());
    }

    @Test
    void reusableElectricLikeToolNeedsNoWearAndReturnsUnchanged() {
        Item base = TestItems.item();
        Item out = TestItems.item();
        Item material = TestItems.item();
        Item electric = new Item() {

            @Override
            public boolean hasContainerItem(ItemStack stack) {
                return true;
            }

            @Override
            public ItemStack getContainerItem(ItemStack stack) {
                return stack.copy();
            }
        };
        electric.setMaxStackSize(1);
        ItemStack fresh = new ItemStack(electric, 1, 0);
        TestRecipeSource source = new TestRecipeSource();
        CraftRecipe toolRecipe = recipe(fresh, stack(material, 1));
        CraftRecipe target = recipe(stack(out, 1), stack(base, 1), fresh);
        source.add(toolRecipe)
            .add(target);

        CraftPlan fromStock = CraftPlanner.plan(stack(out, 1), 100L, stock(stack(base, 100), fresh), source);
        assertTrue(fromStock.isPossible(), "missing=" + fromStock.getMissingItems());
        ToolSummary summary = fromStock.getTools()
            .get(0);
        assertEquals(100L, summary.getUsesNeeded());
        assertEquals(1L, summary.getToolsTaken());
        assertEquals(0L, summary.getToolsBroken());
        assertEquals(1L, summary.getToolsReturned());
        assertCount(fromStock.getItemsLeft(), fresh, 1L);

        CraftPlan fromCraft = CraftPlanner
            .plan(stack(out, 1), 100L, stock(stack(base, 100), stack(material, 1)), source);
        assertTrue(fromCraft.isPossible(), "missing=" + fromCraft.getMissingItems());
        ToolSummary crafted = fromCraft.getTools()
            .get(0);
        assertEquals(1L, crafted.getToolsCrafted());
        assertEquals(0L, crafted.getToolsBroken());
        assertCount(fromCraft.getItemsTaken(), stack(material, 1), 1L);
        assertCount(fromCraft.getItemsLeft(), fresh, 1L);
    }
}
