package io.github.miguelsilvaporto.sccport.craft;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Immutable fixed choices that the planner and the craft tree obey. Recipes are fixed by output
 * item and stable recipe identity; ingredients are fixed by their stable option-list key and can
 * either select one accepted item or explicitly allow any accepted item. {@link #NONE} keeps the
 * automatic planner behaviour.
 */
public final class RecipeChoices {

    public static final RecipeChoices NONE = new RecipeChoices(
        Collections.<ItemKey, String>emptyMap(),
        Collections.<String, IngredientChoice>emptyMap(),
        Collections.<ItemKey>emptySet());

    /** Marker written by persistence for an explicit "use any accepted item" choice. */
    public static final String ANY_MARK = "*";

    public static final class IngredientChoice {

        private final ItemKey item;
        private final boolean any;

        private IngredientChoice(ItemKey item, boolean any) {
            this.item = item;
            this.any = any;
        }

        public static IngredientChoice item(ItemKey item) {
            if (item == null) {
                throw new IllegalArgumentException("item");
            }
            return new IngredientChoice(item, false);
        }

        public static IngredientChoice any() {
            return new IngredientChoice(null, true);
        }

        public boolean isItem() {
            return !any;
        }

        public boolean isAny() {
            return any;
        }

        public ItemKey getItem() {
            return item;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (!(obj instanceof IngredientChoice)) {
                return false;
            }
            IngredientChoice other = (IngredientChoice) obj;
            if (any != other.any) {
                return false;
            }
            return any || item == null ? other.item == null : item.equals(other.item);
        }

        @Override
        public int hashCode() {
            return any ? 31 : 31 * (item == null ? 0 : item.hashCode());
        }

        @Override
        public String toString() {
            return any ? "ANY" : "ITEM(" + item + ")";
        }
    }

    private final Map<ItemKey, String> recipes;
    private final Map<String, IngredientChoice> ingredients;
    private final Set<ItemKey> bases;
    private final boolean enchanted;

    public RecipeChoices(Map<ItemKey, String> fixedRecipes, Map<String, IngredientChoice> fixedIngredients) {
        this(fixedRecipes, fixedIngredients, Collections.<ItemKey>emptySet());
    }

    public RecipeChoices(Map<ItemKey, String> fixedRecipes, Map<String, IngredientChoice> fixedIngredients,
        Set<ItemKey> fixedBases) {
        this(fixedRecipes, fixedIngredients, fixedBases, false);
    }

    private RecipeChoices(Map<ItemKey, String> fixedRecipes, Map<String, IngredientChoice> fixedIngredients,
        Set<ItemKey> fixedBases, boolean enchanted) {
        Map<ItemKey, String> recipeCopy = new LinkedHashMap<ItemKey, String>();
        if (fixedRecipes != null) {
            for (Map.Entry<ItemKey, String> entry : fixedRecipes.entrySet()) {
                if (entry.getKey() == null) {
                    continue;
                }
                String id = RecipeIdentity.normalizeId(entry.getValue());
                if (id != null) {
                    recipeCopy.put(entry.getKey(), id);
                }
            }
        }
        Map<String, IngredientChoice> ingredientCopy = new LinkedHashMap<String, IngredientChoice>();
        if (fixedIngredients != null) {
            for (Map.Entry<String, IngredientChoice> entry : fixedIngredients.entrySet()) {
                if (entry.getKey() == null || entry.getKey()
                    .isEmpty() || entry.getValue() == null) {
                    continue;
                }
                ingredientCopy.put(entry.getKey(), entry.getValue());
            }
        }
        Set<ItemKey> baseCopy = new LinkedHashSet<ItemKey>();
        if (fixedBases != null) {
            for (ItemKey item : fixedBases) {
                if (item != null) {
                    baseCopy.add(item);
                }
            }
        }
        this.recipes = Collections.unmodifiableMap(recipeCopy);
        this.ingredients = Collections.unmodifiableMap(ingredientCopy);
        this.bases = Collections.unmodifiableSet(baseCopy);
        this.enchanted = enchanted;
    }

    public static RecipeChoices of(Map<ItemKey, String> fixedRecipes, Map<String, IngredientChoice> fixedIngredients) {
        return new RecipeChoices(fixedRecipes, fixedIngredients);
    }

    /** Whether orders may also use enchanted copies of an ingredient. */
    public RecipeChoices withEnchanted(boolean allowed) {
        return allowed == enchanted ? this : new RecipeChoices(recipes, ingredients, bases, allowed);
    }

    public boolean usesEnchanted() {
        return enchanted;
    }

    /** Returns a new object with a recipe fixed (id null or empty clears it). */
    public RecipeChoices withRecipe(ItemKey item, String recipeId) {
        if (item == null) {
            return this;
        }
        Map<ItemKey, String> next = new LinkedHashMap<ItemKey, String>(recipes);
        String id = RecipeIdentity.normalizeId(recipeId);
        if (id == null) {
            next.remove(item);
        } else {
            next.put(item, id);
        }
        return new RecipeChoices(next, ingredients, bases, enchanted);
    }

    /** Returns a new object with an item treated as a base resource (not crafted). */
    public RecipeChoices withBase(ItemKey item, boolean base) {
        if (item == null) {
            return this;
        }
        Set<ItemKey> next = new LinkedHashSet<ItemKey>(bases);
        if (base) {
            next.add(item);
        } else {
            next.remove(item);
        }
        return new RecipeChoices(recipes, ingredients, next, enchanted);
    }

    /** Returns a new object with an ingredient choice set (null clears it). */
    public RecipeChoices withIngredient(String ingredientKey, IngredientChoice choice) {
        if (ingredientKey == null || ingredientKey.isEmpty()) {
            return this;
        }
        Map<String, IngredientChoice> next = new LinkedHashMap<String, IngredientChoice>(ingredients);
        if (choice == null) {
            next.remove(ingredientKey);
        } else {
            next.put(ingredientKey, choice);
        }
        return new RecipeChoices(recipes, next, bases, enchanted);
    }

    public String fixedRecipe(ItemKey item) {
        return item == null ? null : recipes.get(item);
    }

    public IngredientChoice fixedIngredient(Ingredient ingredient) {
        if (ingredient == null || ingredients.isEmpty()) {
            return null;
        }
        return fixedIngredientKey(RecipeIdentity.ingredientKey(ingredient));
    }

    public IngredientChoice fixedIngredientKey(String ingredientKey) {
        return ingredientKey == null ? null : ingredients.get(ingredientKey);
    }

    public boolean hasFixedRecipes() {
        return !recipes.isEmpty();
    }

    public boolean hasFixedIngredients() {
        return !ingredients.isEmpty();
    }

    public boolean hasChoices() {
        return !recipes.isEmpty() || !ingredients.isEmpty() || !bases.isEmpty();
    }

    public Map<ItemKey, String> fixedRecipes() {
        return recipes;
    }

    public Map<String, IngredientChoice> fixedIngredients() {
        return ingredients;
    }

    public boolean isBase(ItemKey item) {
        return item != null && bases.contains(item);
    }

    public Set<ItemKey> baseItems() {
        return bases;
    }
}
