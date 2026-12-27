package io.github.miguelsilvaporto.sccport.forge;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.oredict.ShapedOreRecipe;
import net.minecraftforge.oredict.ShapelessOreRecipe;

import cpw.mods.fml.common.registry.GameRegistry;
import io.github.miguelsilvaporto.sccport.tier.SccRecipes;

/**
 * Crafting-table recipes of the Star Anvil / Star Forge package. Kept separate from
 * {@link SccRecipes} so the tier task's table and its tests stay unchanged; each recipe uses the
 * same {@code recipes} configuration category so servers can switch it off by recipe id.
 */
public final class ForgeCrafting {

    public enum Kind {
        SHAPED,
        SHAPELESS
    }

    public static final class Definition {

        private final String id;
        private final Kind kind;
        private final ItemStack output;
        private final List<String> pattern;
        private final Map<Character, ForgeIngredient> key;
        private final List<ForgeIngredient> ingredients;

        private Definition(String id, Kind kind, ItemStack output, List<String> pattern,
            Map<Character, ForgeIngredient> key, List<ForgeIngredient> ingredients) {
            this.id = id;
            this.kind = kind;
            this.output = output.copy();
            this.pattern = Collections.unmodifiableList(pattern);
            this.key = Collections.unmodifiableMap(key);
            this.ingredients = Collections.unmodifiableList(ingredients);
        }

        public String id() {
            return id;
        }

        public Kind kind() {
            return kind;
        }

        public ItemStack output() {
            return output.copy();
        }

        public Item outputItem() {
            return output.getItem();
        }

        public int outputCount() {
            return output.stackSize;
        }

        public List<String> pattern() {
            return pattern;
        }

        public Map<Character, ForgeIngredient> key() {
            return key;
        }

        public List<ForgeIngredient> ingredients() {
            return ingredients;
        }

        public ForgeIngredient ingredientAt(int row, int column) {
            if (kind != Kind.SHAPED) {
                throw new IllegalStateException("not shaped: " + id);
            }
            char symbol = pattern.get(row)
                .charAt(column);
            if (symbol == ' ') {
                return null;
            }
            ForgeIngredient ingredient = key.get(symbol);
            if (ingredient == null) {
                throw new IllegalStateException("missing key '" + symbol + "' in " + id);
            }
            return ingredient;
        }
    }

    private ForgeCrafting() {}

    public static Definition shaped(String id, ItemStack output, List<String> pattern,
        Map<Character, ForgeIngredient> key) {
        return new Definition(
            id,
            Kind.SHAPED,
            output,
            new ArrayList<String>(pattern),
            new LinkedHashMap<Character, ForgeIngredient>(key),
            Collections.<ForgeIngredient>emptyList());
    }

    public static Definition shapeless(String id, ItemStack output, List<ForgeIngredient> ingredients) {
        return new Definition(
            id,
            Kind.SHAPELESS,
            output,
            Collections.<String>emptyList(),
            Collections.<Character, ForgeIngredient>emptyMap(),
            new ArrayList<ForgeIngredient>(ingredients));
    }

    public static Definition byId(List<Definition> definitions, String id) {
        for (Definition definition : definitions) {
            if (definition.id.equals(id)) {
                return definition;
            }
        }
        return null;
    }

    public static List<Definition> enabled(Configuration config, List<Definition> definitions) {
        List<Definition> enabled = new ArrayList<Definition>();
        for (Definition definition : definitions) {
            boolean on = config == null || config
                .getBoolean(definition.id, SccRecipes.CATEGORY, true, "Enable crafting recipe " + definition.id);
            if (on) {
                enabled.add(definition);
            }
        }
        return enabled;
    }

    /**
     * Registers every enabled recipe whose ingredients resolve. Returns the number of recipes
     * actually given to Forge.
     */
    public static int register(Configuration config, List<Definition> definitions) {
        int registered = 0;
        for (Definition definition : enabled(config, definitions)) {
            if (registerDefinition(definition)) {
                registered++;
            }
        }
        return registered;
    }

    private static boolean registerDefinition(Definition definition) {
        if (definition.kind == Kind.SHAPED) {
            int pairs = definition.key.size();
            Object[] args = new Object[definition.pattern.size() + pairs * 2];
            int index = 0;
            for (String row : definition.pattern) {
                args[index++] = row;
            }
            for (Map.Entry<Character, ForgeIngredient> entry : definition.key.entrySet()) {
                Object value = entry.getValue()
                    .forgeValue();
                if (value == null) {
                    return false;
                }
                args[index++] = entry.getKey();
                args[index++] = value;
            }
            GameRegistry.addRecipe(new ShapedOreRecipe(definition.output(), args));
            return true;
        }
        Object[] args = new Object[definition.ingredients.size()];
        for (int i = 0; i < args.length; i++) {
            Object value = definition.ingredients.get(i)
                .forgeValue();
            if (value == null) {
                return false;
            }
            args[i] = value;
        }
        GameRegistry.addRecipe(new ShapelessOreRecipe(definition.output(), args));
        return true;
    }
}
