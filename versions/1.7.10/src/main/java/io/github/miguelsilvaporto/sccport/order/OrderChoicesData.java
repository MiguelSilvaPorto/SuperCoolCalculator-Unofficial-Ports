/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server side per-player fixed recipe and ingredient choices. The original 1.7.3 kept them in
 * the client config (CalcSettings.overrides.json); this port stores them on the server so they
 * apply to every later order of the player and survive restarts. Fixed recipes use stable recipe
 * identities, never list indexes.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.WorldSavedData;

import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipeIdentity;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;

/** World saved data holding each player's fixed recipe and ingredient choices. */
public final class OrderChoicesData extends WorldSavedData {

    public static final String DATA_NAME = "scc_unofficial_recipe_choices";
    public static final int MAX_CHOICES_PER_PLAYER = 4096;

    /** Persistent encoding of an item identity, injectable for tests. */
    public interface KeyCodec {

        String encode(ItemKey key);

        ItemKey decode(String encoded);
    }

    public static final KeyCodec REGISTRY = new KeyCodec() {

        @Override
        public String encode(ItemKey key) {
            return TerminalItemCodec.encodeKey(key);
        }

        @Override
        public ItemKey decode(String encoded) {
            return TerminalItemCodec.decodeKey(encoded);
        }
    };

    private final KeyCodec codec;
    private final Map<String, RecipeChoices> byPlayer = new LinkedHashMap<String, RecipeChoices>();

    public OrderChoicesData(String name) {
        this(name, REGISTRY);
    }

    public OrderChoicesData(String name, KeyCodec codec) {
        super(name);
        this.codec = codec == null ? REGISTRY : codec;
    }

    public RecipeChoices choices(String player) {
        if (player == null) {
            return RecipeChoices.NONE;
        }
        RecipeChoices choices = byPlayer.get(player);
        return choices == null ? RecipeChoices.NONE : choices;
    }

    public static boolean fitsLimit(RecipeChoices choices) {
        return choices == null || choices.fixedRecipes()
            .size()
            + choices.fixedIngredients()
                .size()
            + choices.baseItems()
                .size()
            <= MAX_CHOICES_PER_PLAYER;
    }

    public void setChoices(String player, RecipeChoices choices) {
        if (player == null) {
            return;
        }
        RecipeChoices safe = choices == null ? RecipeChoices.NONE : choices;
        if (!fitsLimit(safe)) {
            return;
        }
        RecipeChoices previous = byPlayer.get(player);
        if (!safe.hasChoices() && !safe.usesEnchanted()) {
            if (byPlayer.remove(player) != null) {
                markDirty();
            }
            return;
        }
        if (previous != null && previous.usesEnchanted() == safe.usesEnchanted()
            && previous.fixedRecipes()
                .equals(safe.fixedRecipes())
            && previous.fixedIngredients()
                .equals(safe.fixedIngredients())
            && previous.baseItems()
                .equals(safe.baseItems())) {
            return;
        }
        byPlayer.put(player, safe);
        markDirty();
    }

    public void setRecipe(String player, ItemKey item, String recipeId) {
        if (player == null || item == null) {
            return;
        }
        RecipeChoices current = choices(player);
        setChoices(player, current.withRecipe(item, recipeId));
    }

    public void setIngredient(String player, String ingredientKey, RecipeChoices.IngredientChoice choice) {
        if (player == null || ingredientKey == null) {
            return;
        }
        RecipeChoices current = choices(player);
        setChoices(player, current.withIngredient(ingredientKey, choice));
    }

    public void setBase(String player, ItemKey item, boolean base) {
        if (player == null || item == null) {
            return;
        }
        RecipeChoices current = choices(player);
        setChoices(player, current.withBase(item, base));
    }

    /** Removes fixed recipes that no longer exist in the current recipe source. */
    public OrderChoiceRules.Pruned prune(String player, io.github.miguelsilvaporto.sccport.craft.RecipeSource source) {
        if (player == null) {
            return new OrderChoiceRules.Pruned(RecipeChoices.NONE, Collections.<OrderChoiceRules.Dropped>emptyList());
        }
        RecipeChoices current = choices(player);
        OrderChoiceRules.Pruned pruned = OrderChoiceRules.prune(current, source);
        if (!pruned.dropped.isEmpty()) {
            setChoices(player, pruned.kept);
        }
        return pruned;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        byPlayer.clear();
        if (tag == null) {
            return;
        }
        NBTTagList players = tag.getTagList("players", 10);
        for (int i = 0; i < players.tagCount(); i++) {
            NBTTagCompound entry = players.getCompoundTagAt(i);
            String who = entry.getString("who");
            if (who == null || who.isEmpty()) {
                continue;
            }
            Map<ItemKey, String> recipes = new LinkedHashMap<ItemKey, String>();
            NBTTagList recipeList = entry.getTagList("recipes", 10);
            for (int j = 0; j < recipeList.tagCount() && recipes.size() < MAX_CHOICES_PER_PLAYER; j++) {
                NBTTagCompound row = recipeList.getCompoundTagAt(j);
                String encoded = row.getString("k");
                String id = RecipeIdentity.normalizeId(row.getString("id"));
                if (encoded == null || encoded.isEmpty() || encoded.length() > 65536 || id == null) {
                    continue;
                }
                try {
                    ItemKey key = codec.decode(encoded);
                    if (key != null) {
                        recipes.put(key, id);
                    }
                } catch (RuntimeException ignored) {
                    // Skip one malformed choice instead of losing every choice of the player.
                }
            }
            Map<String, RecipeChoices.IngredientChoice> ingredients = new LinkedHashMap<String, RecipeChoices.IngredientChoice>();
            NBTTagList ingredientList = entry.getTagList("ingredients", 10);
            for (int j = 0; j < ingredientList.tagCount()
                && recipes.size() + ingredients.size() < MAX_CHOICES_PER_PLAYER; j++) {
                NBTTagCompound row = ingredientList.getCompoundTagAt(j);
                String key = row.getString("k");
                if (key == null || key.isEmpty() || key.length() > RecipeIdentity.MAX_ID_LENGTH) {
                    continue;
                }
                String value = row.getString("v");
                if (RecipeChoices.ANY_MARK.equals(value)) {
                    ingredients.put(key, RecipeChoices.IngredientChoice.any());
                    continue;
                }
                if (value == null || value.isEmpty() || value.length() > 65536) {
                    continue;
                }
                try {
                    ItemKey item = codec.decode(value);
                    if (item != null) {
                        ingredients.put(key, RecipeChoices.IngredientChoice.item(item));
                    }
                } catch (RuntimeException ignored) {
                    // Skip one malformed choice.
                }
            }
            java.util.Set<ItemKey> bases = new java.util.LinkedHashSet<ItemKey>();
            NBTTagList baseList = entry.getTagList("bases", 10);
            for (int j = 0; j < baseList.tagCount()
                && recipes.size() + ingredients.size() + bases.size() < MAX_CHOICES_PER_PLAYER; j++) {
                NBTTagCompound row = baseList.getCompoundTagAt(j);
                String encoded = row.getString("k");
                if (encoded == null || encoded.isEmpty() || encoded.length() > 65536) {
                    continue;
                }
                try {
                    ItemKey key = codec.decode(encoded);
                    if (key != null) {
                        bases.add(key);
                    }
                } catch (RuntimeException ignored) {
                    // Skip one malformed base choice.
                }
            }
            RecipeChoices choices = new RecipeChoices(recipes, ingredients, bases)
                .withEnchanted(entry.getBoolean("enchanted"));
            if (choices.hasChoices() || choices.usesEnchanted()) {
                byPlayer.put(who, choices);
            }
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        NBTTagList players = new NBTTagList();
        if (tag == null) {
            return;
        }
        for (Map.Entry<String, RecipeChoices> entry : byPlayer.entrySet()) {
            String who = entry.getKey();
            RecipeChoices choices = entry.getValue();
            if (who == null || who.isEmpty() || choices == null || !choices.hasChoices() && !choices.usesEnchanted()) {
                continue;
            }
            NBTTagCompound playerTag = new NBTTagCompound();
            playerTag.setString("who", who);
            playerTag.setBoolean("enchanted", choices.usesEnchanted());
            NBTTagList recipes = new NBTTagList();
            for (Map.Entry<ItemKey, String> fixed : choices.fixedRecipes()
                .entrySet()) {
                String encoded = codec.encode(fixed.getKey());
                String id = RecipeIdentity.normalizeId(fixed.getValue());
                if (encoded == null || encoded.isEmpty() || encoded.length() > 65536 || id == null) {
                    continue;
                }
                NBTTagCompound row = new NBTTagCompound();
                row.setString("k", encoded);
                row.setString("id", id);
                recipes.appendTag(row);
                if (recipes.tagCount() >= MAX_CHOICES_PER_PLAYER) {
                    break;
                }
            }
            NBTTagList ingredients = new NBTTagList();
            for (Map.Entry<String, RecipeChoices.IngredientChoice> fixed : choices.fixedIngredients()
                .entrySet()) {
                String key = fixed.getKey();
                RecipeChoices.IngredientChoice choice = fixed.getValue();
                if (key == null || key.isEmpty() || key.length() > RecipeIdentity.MAX_ID_LENGTH || choice == null) {
                    continue;
                }
                String value;
                if (choice.isAny()) {
                    value = RecipeChoices.ANY_MARK;
                } else {
                    value = codec.encode(choice.getItem());
                    if (value == null || value.isEmpty() || value.length() > 65536) {
                        continue;
                    }
                }
                NBTTagCompound row = new NBTTagCompound();
                row.setString("k", key);
                row.setString("v", value);
                ingredients.appendTag(row);
                if (ingredients.tagCount() >= MAX_CHOICES_PER_PLAYER) {
                    break;
                }
            }
            NBTTagList bases = new NBTTagList();
            for (ItemKey item : choices.baseItems()) {
                String encoded = codec.encode(item);
                if (encoded == null || encoded.isEmpty() || encoded.length() > 65536) {
                    continue;
                }
                NBTTagCompound row = new NBTTagCompound();
                row.setString("k", encoded);
                bases.appendTag(row);
                if (bases.tagCount() >= MAX_CHOICES_PER_PLAYER) {
                    break;
                }
            }
            if (recipes.tagCount() > 0 || ingredients.tagCount() > 0 || bases.tagCount() > 0) {
                playerTag.setTag("recipes", recipes);
                playerTag.setTag("ingredients", ingredients);
                playerTag.setTag("bases", bases);
                players.appendTag(playerTag);
            }
        }
        tag.setTag("players", players);
    }

    /** Player keys currently holding at least one choice; used by tests and diagnostics. */
    public List<String> players() {
        return new ArrayList<String>(byPlayer.keySet());
    }
}
