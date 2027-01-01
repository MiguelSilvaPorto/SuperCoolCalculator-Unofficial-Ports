package io.github.miguelsilvaporto.sccport.craft;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** The player's switch: enchanted things stay out of every recipe until it is on, and come last then. */
class EnchantedIngredientTest {

    private final Item plate = new Item();
    private final Item gem = new Item();
    private final RecipeSource source = new RecipeSource() {

        private final CraftRecipe recipe = CraftRecipe
            .of(new ItemStack(plate, 1), Ingredient.of(new ItemStack[] { new ItemStack(gem, 1) }));

        @Override
        public List<CraftRecipe> recipesFor(ItemKey output) {
            return output.getItem() == plate ? Collections.singletonList(recipe) : Collections.<CraftRecipe>emptyList();
        }
    };

    private ItemStack enchanted(String name) {
        ItemStack stack = new ItemStack(gem, 1);
        stack.stackTagCompound = new NBTTagCompound();
        NBTTagList list = new NBTTagList();
        list.appendTag(new NBTTagCompound());
        stack.stackTagCompound.setTag("ench", list);
        if (name != null) {
            NBTTagCompound display = new NBTTagCompound();
            display.setString("Name", name);
            stack.stackTagCompound.setTag("display", display);
        }
        return stack;
    }

    private CraftPlan plan(int amount, Map<ItemKey, Long> stock, boolean allowed) {
        return CraftPlanner.plan(
            new ItemStack(plate, 1),
            amount,
            stock,
            source,
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet(),
            Collections.<String>emptySet(),
            RecipeChoices.NONE.withEnchanted(allowed),
            PlanEnvironment.DEFAULT,
            RecipeRules.EMPTY,
            null,
            null);
    }

    @Test
    void enchantedThingsAreUsedOnlyWhenThePlayerAllowsIt() {
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        ItemKey special = ItemKey.of(enchanted(null));
        ItemKey plain = ItemKey.of(new ItemStack(gem, 1));
        stock.put(special, Long.valueOf(1L));
        stock.put(plain, Long.valueOf(1L));
        assertTrue(plan(1, stock, false).isPossible());
        assertFalse(plan(2, stock, false).isPossible());

        CraftPlan one = plan(1, stock, true);
        assertEquals(
            Collections.singleton(plain),
            one.getItemsTaken()
                .keySet(),
            "the plain one first");
        assertTrue(plan(2, stock, true).isPossible());
    }

    @Test
    void aNamedThingIsNeverUsed() {
        Map<ItemKey, Long> stock = Collections.singletonMap(ItemKey.of(enchanted("Mine")), Long.valueOf(1L));
        assertFalse(plan(1, stock, true).isPossible());
    }

    @Test
    void theSwitchSurvivesOtherChoices() {
        RecipeChoices choices = RecipeChoices.NONE.withEnchanted(true)
            .withBase(ItemKey.of(new ItemStack(gem, 1)), true);
        assertTrue(choices.usesEnchanted());
        assertFalse(
            RecipeChoices.NONE.withEnchanted(true)
                .hasChoices(),
            "no fixed choice, so no hint about one");
    }
}
