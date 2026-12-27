package io.github.miguelsilvaporto.sccport.gear;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

class GearRecipesTest {

    @Test
    void originalRecipesAreKeptAsDataWithReasonsAndAllModulesCovered() throws Exception {
        InputStream stream = GearRecipesTest.class.getClassLoader()
            .getResourceAsStream("assets/scc_unofficial/gear-recipes.json");
        assertNotNull(stream, "gear-recipes.json on classpath");
        JsonObject root;
        try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            root = new JsonParser().parse(reader)
                .getAsJsonObject();
        }
        assertTrue(root.has("source"));
        JsonArray recipes = root.getAsJsonArray("recipes");
        assertEquals(28, recipes.size());
        Set<String> results = new HashSet<String>();
        Map<String, JsonObject> byResult = new HashMap<String, JsonObject>();
        for (JsonElement element : recipes) {
            JsonObject recipe = element.getAsJsonObject();
            String result = recipe.get("result")
                .getAsString();
            assertTrue(results.add(result), "duplicate recipe result " + result);
            byResult.put(result, recipe);
            String reason = recipe.get("reason")
                .getAsString();
            assertFalse(
                reason.trim()
                    .isEmpty(),
                "reason for " + result);
        }
        for (String item : new String[] { "scc:stellar_drill", "scc:stellar_blade", "scc:stellar_bow",
            "scc:stellar_exo_helmet", "scc:stellar_exo_chestplate", "scc:stellar_exo_leggings", "scc:stellar_exo_boots",
            "scc:stellar_steel_ingot" }) {
            assertTrue(results.contains(item), item);
        }
        for (StellarModule module : StellarModule.values()) {
            String id = "scc:stellar_module_" + module.id;
            assertTrue(results.contains(id), id);
            JsonObject recipe = byResult.get(id);
            assertEquals(
                "scc:star_forging",
                recipe.get("type")
                    .getAsString());
            assertEquals(
                module.forgeTier == 1 ? 40000 : (module.forgeTier == 2 ? 120000 : 400000),
                recipe.get("energy")
                    .getAsInt(),
                id + " energy");
            assertEquals(
                module.forgeTier == 1 ? "red_dwarf" : (module.forgeTier == 2 ? "yellow_star" : "blue_giant"),
                recipe.get("tier")
                    .getAsString(),
                id + " tier");
            assertEquals(
                1,
                recipe.getAsJsonObject("input")
                    .get("count")
                    .getAsInt());
            assertEquals(
                2,
                recipe.getAsJsonObject("matter")
                    .get("count")
                    .getAsInt());
        }
        JsonArray drillIngredients = byResult.get("scc:stellar_drill")
            .getAsJsonArray("ingredients");
        assertEquals(5, drillIngredients.size());
        Set<String> drillSet = new HashSet<String>();
        for (JsonElement element : drillIngredients) {
            drillSet.add(element.getAsString());
        }
        assertTrue(drillSet.contains("minecraft:netherite_pickaxe"));
        assertTrue(drillSet.contains("minecraft:netherite_axe"));
        assertTrue(drillSet.contains("minecraft:netherite_shovel"));
        JsonObject steel = byResult.get("scc:stellar_steel_ingot");
        assertEquals(
            120000,
            steel.get("energy")
                .getAsInt());
        assertEquals(
            "red_dwarf",
            steel.get("tier")
                .getAsString());
        assertEquals(
            4,
            steel.getAsJsonObject("matter")
                .get("count")
                .getAsInt());
    }
}
