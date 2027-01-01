package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class OrderChoicesTest {

    private static final class MapCodec implements OrderChoicesData.KeyCodec {

        private final Map<ItemKey, String> byKey = new LinkedHashMap<ItemKey, String>();
        private final Map<String, ItemKey> byText = new LinkedHashMap<String, ItemKey>();
        private int next = 1;

        ItemKey register(ItemStack stack) {
            ItemKey key = ItemKey.of(stack);
            if (byKey.containsKey(key)) {
                return key;
            }
            String text = "k" + next++;
            byKey.put(key, text);
            byText.put(text, key);
            return key;
        }

        @Override
        public String encode(ItemKey key) {
            return key == null ? null : byKey.get(key);
        }

        @Override
        public ItemKey decode(String encoded) {
            return encoded == null ? null : byText.get(encoded);
        }
    }

    private static CraftRecipe recipe(ItemStack output, ItemStack ingredient, String id) {
        return CraftRecipe.of(output, java.util.Collections.singletonList(Ingredient.of(ingredient)), id);
    }

    @Test
    void choicesAreStoredPerPlayerAndSurviveNbtRoundTrip() {
        MapCodec codec = new MapCodec();
        ItemKey targetA = codec.register(OrderTestSupport.stack(new Item(), 1));
        ItemKey ingredientChoice = codec.register(OrderTestSupport.stack(new Item(), 1));
        ItemKey targetB = codec.register(OrderTestSupport.stack(new Item(), 1));
        OrderChoicesData data = new OrderChoicesData(OrderChoicesData.DATA_NAME, codec);
        data.setRecipe("player-a", targetA, "recipe-a");
        data.setIngredient("player-a", "ing-1", RecipeChoices.IngredientChoice.item(ingredientChoice));
        data.setIngredient("player-a", "ing-2", RecipeChoices.IngredientChoice.any());
        data.setRecipe("player-b", targetB, "recipe-b");

        NBTTagCompound tag = new NBTTagCompound();
        data.writeToNBT(tag);
        OrderChoicesData loaded = new OrderChoicesData(OrderChoicesData.DATA_NAME, codec);
        loaded.readFromNBT(tag);

        RecipeChoices a = loaded.choices("player-a");
        assertEquals("recipe-a", a.fixedRecipe(targetA));
        assertEquals(RecipeChoices.IngredientChoice.item(ingredientChoice), a.fixedIngredientKey("ing-1"));
        assertEquals(RecipeChoices.IngredientChoice.any(), a.fixedIngredientKey("ing-2"));
        assertEquals(
            "recipe-b",
            loaded.choices("player-b")
                .fixedRecipe(targetB));
        assertFalse(
            loaded.choices("player-b")
                .hasFixedIngredients());
        assertNull(
            loaded.choices("player-a")
                .fixedRecipe(targetB));
        assertNull(
            loaded.choices("nobody")
                .fixedRecipe(targetA));
        assertEquals(
            2,
            loaded.players()
                .size());

        // Clearing one choice removes only that entry and is saved.
        loaded.setRecipe("player-a", targetA, null);
        assertNull(
            loaded.choices("player-a")
                .fixedRecipe(targetA));
        assertTrue(
            loaded.choices("player-a")
                .hasFixedIngredients());
        NBTTagCompound again = new NBTTagCompound();
        loaded.writeToNBT(again);
        OrderChoicesData reloaded = new OrderChoicesData(OrderChoicesData.DATA_NAME, codec);
        reloaded.readFromNBT(again);
        assertNull(
            reloaded.choices("player-a")
                .fixedRecipe(targetA));
        assertEquals(
            2,
            reloaded.choices("player-a")
                .fixedIngredients()
                .size());
        loaded.setChoices("player-a", RecipeChoices.NONE);
        assertFalse(
            loaded.choices("player-a")
                .hasChoices());
        assertEquals(
            1,
            loaded.players()
                .size());
    }

    @Test
    void baseChoicesSurviveNbtRoundTripAndCountTowardTheLimit() {
        MapCodec codec = new MapCodec();
        ItemKey base = codec.register(OrderTestSupport.stack(new Item(), 1));
        OrderChoicesData data = new OrderChoicesData(OrderChoicesData.DATA_NAME, codec);
        data.setBase("player-a", base, true);
        assertTrue(
            data.choices("player-a")
                .isBase(base));
        NBTTagCompound tag = new NBTTagCompound();
        data.writeToNBT(tag);
        OrderChoicesData loaded = new OrderChoicesData(OrderChoicesData.DATA_NAME, codec);
        loaded.readFromNBT(tag);
        assertTrue(
            loaded.choices("player-a")
                .isBase(base));
        loaded.setBase("player-a", base, false);
        assertFalse(
            loaded.choices("player-a")
                .hasChoices());
        Map<ItemKey, String> many = new LinkedHashMap<ItemKey, String>();
        java.util.Set<ItemKey> bases = new java.util.LinkedHashSet<ItemKey>();
        for (int i = 0; i <= OrderChoicesData.MAX_CHOICES_PER_PLAYER; i++) {
            bases.add(ItemKey.of(OrderTestSupport.stack(new Item(), 1, i)));
        }
        RecipeChoices tooMany = new RecipeChoices(
            many,
            Collections.<String, RecipeChoices.IngredientChoice>emptyMap(),
            bases);
        data.setChoices("player", tooMany);
        assertFalse(
            data.choices("player")
                .hasChoices(),
            "base choices count toward the player limit");
    }

    @Test
    void malformedPersistedChoicesAreSkippedWithoutLosingTheValidOnes() {
        MapCodec codec = new MapCodec();
        ItemKey target = codec.register(OrderTestSupport.stack(new Item(), 1));
        String encoded = codec.encode(target);
        NBTTagCompound root = new NBTTagCompound();
        NBTTagList players = new NBTTagList();
        NBTTagCompound player = new NBTTagCompound();
        player.setString("who", "player-a");
        NBTTagList recipes = new NBTTagList();
        NBTTagCompound good = new NBTTagCompound();
        good.setString("k", encoded);
        good.setString("id", "recipe-good");
        recipes.appendTag(good);
        NBTTagCompound badKey = new NBTTagCompound();
        badKey.setString("k", "unknown");
        badKey.setString("id", "recipe-bad");
        recipes.appendTag(badKey);
        NBTTagCompound badId = new NBTTagCompound();
        badId.setString("k", encoded);
        badId.setString("id", "");
        recipes.appendTag(badId);
        NBTTagCompound emptyWho = new NBTTagCompound();
        emptyWho.setString("who", "");
        player.setTag("recipes", recipes);
        players.appendTag(player);
        players.appendTag(emptyWho);
        root.setTag("players", players);

        OrderChoicesData data = new OrderChoicesData(OrderChoicesData.DATA_NAME, codec);
        data.readFromNBT(root);
        RecipeChoices choices = data.choices("player-a");
        assertEquals("recipe-good", choices.fixedRecipe(target));
        assertEquals(
            1,
            choices.fixedRecipes()
                .size());
        assertEquals(
            1,
            data.players()
                .size());
        assertFalse(
            data.choices("")
                .hasChoices());
    }

    @Test
    void serverRefusesTooManyChoicesAndRecipeIdsOfAnotherOutput() {
        MapCodec codec = new MapCodec();
        OrderChoicesData data = new OrderChoicesData(OrderChoicesData.DATA_NAME, codec);
        Map<ItemKey, String> many = new LinkedHashMap<ItemKey, String>();
        for (int i = 0; i <= OrderChoicesData.MAX_CHOICES_PER_PLAYER; i++) {
            Item item = new Item();
            many.put(ItemKey.of(OrderTestSupport.stack(item, 1, i)), "recipe-" + i);
        }
        RecipeChoices tooMany = RecipeChoices.of(many, Collections.<String, RecipeChoices.IngredientChoice>emptyMap());
        assertFalse(OrderChoicesData.fitsLimit(tooMany));
        data.setChoices("player", tooMany);
        assertFalse(
            data.choices("player")
                .hasChoices(),
            "one entry over the limit must be refused completely");
        Map<ItemKey, String> allowed = new LinkedHashMap<ItemKey, String>();
        for (int i = 0; i < OrderChoicesData.MAX_CHOICES_PER_PLAYER; i++) {
            allowed.put(ItemKey.of(OrderTestSupport.stack(new Item(), 1, i)), "recipe-" + i);
        }
        data.setChoices(
            "player",
            RecipeChoices.of(allowed, Collections.<String, RecipeChoices.IngredientChoice>emptyMap()));
        assertEquals(
            OrderChoicesData.MAX_CHOICES_PER_PLAYER,
            data.choices("player")
                .fixedRecipes()
                .size());
        OrderChoicesData sized = new OrderChoicesData(OrderChoicesData.DATA_NAME, codec);
        RecipeChoices one = RecipeChoices.NONE.withRecipe(ItemKey.of(OrderTestSupport.stack(new Item(), 1)), "same-id");
        sized.setChoices("p", one);
        assertEquals(
            1,
            sized.choices("p")
                .fixedRecipes()
                .size());

        Item outputA = new Item();
        Item outputB = new Item();
        final ItemKey keyA = ItemKey.of(OrderTestSupport.stack(outputA, 1));
        final ItemKey keyB = ItemKey.of(OrderTestSupport.stack(outputB, 1));
        final CraftRecipe recipeA = recipe(
            OrderTestSupport.stack(outputA, 1),
            OrderTestSupport.stack(new Item(), 1),
            "same-id");
        RecipeSource source = new RecipeSource() {

            @Override
            public List<CraftRecipe> recipesFor(ItemKey output) {
                if (keyA.equals(output) || keyB.equals(output)) {
                    return Arrays.asList(recipeA);
                }
                return new ArrayList<CraftRecipe>();
            }
        };
        assertNotNull(OrderChoiceRules.findRecipe(source, keyA, "same-id"));
        assertNull(OrderChoiceRules.findRecipe(source, keyB, "same-id"), "a recipe of another output item is refused");
        RecipeChoices wrongOutput = RecipeChoices.NONE.withRecipe(keyA, "same-id")
            .withRecipe(keyB, "same-id");
        OrderChoiceRules.Pruned pruned = OrderChoiceRules.prune(wrongOutput, source);
        assertEquals("same-id", pruned.kept.fixedRecipe(keyA));
        assertNull(pruned.kept.fixedRecipe(keyB));
        assertEquals(1, pruned.dropped.size());
        assertEquals(
            keyB,
            pruned.dropped.get(0)
                .getItem());
    }

    @Test
    void pruningDropsOnlyRecipesThatNoLongerExistAndKeepsEverythingElse() {
        Item target = new Item();
        Item base = new Item();
        ItemKey targetKey = ItemKey.of(OrderTestSupport.stack(target, 1));
        ItemKey goneKey = ItemKey.of(OrderTestSupport.stack(new Item(), 1));
        CraftRecipe kept = recipe(OrderTestSupport.stack(target, 1), OrderTestSupport.stack(base, 1), "kept-recipe");
        CraftRecipe removedRecipe = recipe(OrderTestSupport.stack(target, 1), OrderTestSupport.stack(base, 1), "gone");
        RecipeSource source = new RecipeSource() {

            @Override
            public List<CraftRecipe> recipesFor(ItemKey output) {
                if (targetKey.equals(output)) {
                    return Arrays.asList(kept, removedRecipe);
                }
                return new ArrayList<CraftRecipe>();
            }
        };
        RecipeChoices choices = RecipeChoices.NONE.withRecipe(targetKey, "kept-recipe")
            .withRecipe(goneKey, "gone-recipe")
            .withIngredient("ing-1", RecipeChoices.IngredientChoice.any());
        OrderChoiceRules.Pruned pruned = OrderChoiceRules.prune(choices, source);
        assertEquals("kept-recipe", pruned.kept.fixedRecipe(targetKey));
        assertNull(pruned.kept.fixedRecipe(goneKey));
        assertEquals(RecipeChoices.IngredientChoice.any(), pruned.kept.fixedIngredientKey("ing-1"));
        assertEquals(1, pruned.dropped.size());
        assertEquals(
            goneKey,
            pruned.dropped.get(0)
                .getItem());
        assertEquals(
            "gone-recipe",
            pruned.dropped.get(0)
                .getRecipeId());
        assertEquals(
            2,
            choices.fixedRecipes()
                .size(),
            "pruning does not mutate the original choices");

        MapCodec codec = new MapCodec();
        codec.register(OrderTestSupport.stack(target, 1));
        OrderChoicesData data = new OrderChoicesData(OrderChoicesData.DATA_NAME, codec);
        ItemKey encodedTarget = ItemKey.of(OrderTestSupport.stack(target, 1));
        data.setRecipe("p", encodedTarget, "kept-recipe");
        data.setIngredient("p", "ing-1", RecipeChoices.IngredientChoice.any());
        OrderChoiceRules.Pruned fromData = data.prune("p", source);
        assertTrue(fromData.dropped.isEmpty());
        assertEquals(
            "kept-recipe",
            data.choices("p")
                .fixedRecipe(encodedTarget));
        assertNotNull(OrderKeys.CHOICE_DROPPED);
    }
}
