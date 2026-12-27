package io.github.miguelsilvaporto.sccport.craft;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Immutable crafting table recipe: one output count, ingredient slots and leftovers. */
public final class CraftRecipe {

    private final ItemStack output;
    private final List<Ingredient> ingredients;
    private final List<ItemStack> leftovers;

    private CraftRecipe(ItemStack output, List<Ingredient> ingredients) {
        this(output, ingredients, null);
    }

    private CraftRecipe(ItemStack output, List<Ingredient> ingredients, List<ItemStack> storedLeftovers) {
        if (!ToolLogic.isValid(output)) {
            throw new IllegalArgumentException("recipe output must be a non-empty item stack");
        }
        if (ingredients == null || ingredients.isEmpty()) {
            throw new IllegalArgumentException("recipe needs at least one ingredient");
        }
        List<Ingredient> ingredientCopies = new ArrayList<Ingredient>(ingredients.size());
        for (Ingredient ingredient : ingredients) {
            if (ingredient == null) {
                throw new IllegalArgumentException("recipe ingredient must not be null");
            }
            ingredientCopies.add(ingredient);
        }
        this.output = output.copy();
        this.ingredients = Collections.unmodifiableList(ingredientCopies);
        if (storedLeftovers == null) {
            this.leftovers = Collections.unmodifiableList(findLeftovers(ingredientCopies));
        } else {
            List<ItemStack> copies = new ArrayList<ItemStack>(storedLeftovers.size());
            for (ItemStack stack : storedLeftovers) {
                if (!ToolLogic.isValid(stack)) {
                    throw new IllegalArgumentException("leftover must be a non-empty item stack");
                }
                copies.add(stack.copy());
            }
            this.leftovers = Collections.unmodifiableList(copies);
        }
    }

    /** Rebuilds a cached recipe without recomputing its leftovers again. */
    static CraftRecipe restore(ItemStack output, List<Ingredient> ingredients, List<ItemStack> leftovers) {
        return new CraftRecipe(output, ingredients, leftovers == null ? Collections.<ItemStack>emptyList() : leftovers);
    }

    public static CraftRecipe of(ItemStack output, Ingredient... ingredients) {
        return new CraftRecipe(output, Arrays.asList(ingredients));
    }

    public static CraftRecipe of(ItemStack output, List<Ingredient> ingredients) {
        return new CraftRecipe(output, ingredients);
    }

    private static List<ItemStack> findLeftovers(List<Ingredient> ingredients) {
        Map<ItemKey, Long> counts = new LinkedHashMap<ItemKey, Long>();
        for (Ingredient ingredient : ingredients) {
            Set<ItemKey> seenInSlot = new LinkedHashSet<ItemKey>();
            for (ItemStack accepted : ingredient.getAccepted()) {
                FluidContainerInfo fluidInfo = FluidContainerInfo.of(accepted);
                ItemStack remainder;
                if (fluidInfo != null) {
                    if (!fluidInfo.recipeReturnsEmpty() || fluidInfo.getEmptyContainer() == null) {
                        continue;
                    }
                    remainder = fluidInfo.getEmptyContainer();
                } else {
                    if (ToolLogic.isToolStack(accepted)) {
                        continue;
                    }
                    remainder = ToolLogic.containerItem(accepted);
                }
                if (remainder == null) {
                    continue;
                }
                ItemKey key = ItemKey.of(remainder);
                if (key == null || !seenInSlot.add(key)) {
                    continue;
                }
                Long current = counts.get(key);
                counts.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + 1L));
            }
        }
        List<ItemStack> result = new ArrayList<ItemStack>(counts.size());
        for (Map.Entry<ItemKey, Long> entry : counts.entrySet()) {
            long count = entry.getValue()
                .longValue();
            while (count > 0) {
                int chunk = (int) Math.min(count, Integer.MAX_VALUE);
                result.add(
                    entry.getKey()
                        .toStack(chunk));
                count -= chunk;
            }
        }
        return result;
    }

    /** Returns a fresh copy of the output stack, including its count. */
    public ItemStack getOutput() {
        return output.copy();
    }

    public ItemKey getOutputKey() {
        return ItemKey.of(output);
    }

    public int getOutputCount() {
        return output.stackSize;
    }

    public List<Ingredient> getIngredients() {
        return ingredients;
    }

    /** Returns copies of the static non-tool leftovers, such as empty buckets, one per craft. */
    public List<ItemStack> getLeftovers() {
        List<ItemStack> copies = new ArrayList<ItemStack>(leftovers.size());
        for (ItemStack stack : leftovers) {
            copies.add(stack.copy());
        }
        return copies;
    }
}
