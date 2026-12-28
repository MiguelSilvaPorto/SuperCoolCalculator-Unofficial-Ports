/*
 * Part of Super Cool Calculator (Unofficial Port).
 */
package io.github.miguelsilvaporto.sccport.tools;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.item.Item;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.forge.ForgeMaterials;

class ToolsContentTest {

    private static final Item CABLE = ToolsTestSupport.register(new Item(), "scc_tools_test:cable");
    private static final Item SOCKET = ToolsTestSupport.register(new Item(), "scc_tools_test:socket");
    private static final Item SCANNER = ToolsTestSupport.register(new Item(), "scc_tools_test:scanner");
    private static final Item STEEL = ToolsTestSupport.register(ForgeMaterials.STELLAR_STEEL_INGOT, "test:steel");
    private static final Item SHARD = ToolsTestSupport.register(ForgeMaterials.STAR_SHARD, "test:shard");

    private static String grid(ToolsRecipes.Definition recipe) {
        StringBuilder text = new StringBuilder();
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) {
                ToolsRecipes.Ingredient one = recipe.ingredientAt(row, column);
                text.append(one == null ? "-" : one.label())
                    .append(column == 2 ? "/" : " ");
            }
        }
        return text.toString();
    }

    @Test
    void recipesAreThoseOfTheOriginal() {
        List<ToolsRecipes.Definition> recipes = ToolsRecipes.definitions(
            new ToolsRecipes.GameItems(
                ToolsTestSupport.POCKET,
                SCANNER,
                ToolsTestSupport.BRUSH,
                SOCKET,
                CABLE,
                STEEL,
                SHARD));
        List<String> ids = new ArrayList<String>();
        for (ToolsRecipes.Definition recipe : recipes) {
            ids.add(recipe.id());
            assertEquals(1, recipe.outputCount());
        }
        assertEquals(ToolsRecipes.recipeIds(), ids);
        String leather = "minecraft:leather";
        String iron = "minecraft:iron_ingot";
        String steel = "test:steel";
        assertEquals(
            leather + " "
                + steel
                + " "
                + leather
                + "/"
                + leather
                + " test:shard "
                + leather
                + "/"
                + leather
                + " "
                + leather
                + " "
                + leather
                + "/",
            grid(recipes.get(0)));
        assertEquals(
            "- minecraft:glass_pane -/" + iron
                + " minecraft:comparator "
                + iron
                + "/"
                + iron
                + " minecraft:redstone "
                + iron
                + "/",
            grid(recipes.get(1)));
        assertEquals("- - minecraft:wool/- ore:nuggetIron -/minecraft:stick - -/", grid(recipes.get(2)));
        assertEquals(
            steel + " minecraft:redstone_block "
                + steel
                + "/"
                + iron
                + " scc_tools_test:cable "
                + iron
                + "/"
                + iron
                + " "
                + iron
                + " "
                + iron
                + "/",
            grid(recipes.get(3)));
    }

    @Test
    void everythingHasItsPicture() {
        for (String name : Arrays.asList("stellar_pocket", "portable_scanner", "design_brush")) {
            assertNotNull(getClass().getResource("/assets/scc_tools/textures/items/" + name + ".png"), name);
        }
        for (String side : Arrays.asList("side", "top", "bottom", "pillar", "floor")) {
            assertNotNull(
                getClass().getResource("/assets/scc_tools/textures/blocks/energizing_socket_" + side + ".png"),
                side);
        }
        for (String name : Arrays.asList("portable_scanner", "design_brush")) {
            assertNotNull(getClass().getResource("/assets/scc_unofficial/models/item/" + name + ".json"), name);
            assertNotNull(getClass().getResource("/assets/scc_unofficial/textures/items/" + name + ".png"), name);
        }
    }
}
