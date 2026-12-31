package io.github.miguelsilvaporto.sccport.gravity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.forge.ForgeCrafting;

class GravityRecipesTest {

    private static String line(ForgeCrafting.Definition recipe) {
        StringBuilder text = new StringBuilder(recipe.id()).append(' ')
            .append(recipe.outputCount());
        for (int row = 0; row < 3; row++) {
            text.append(' ')
                .append(
                    recipe.pattern()
                        .get(row));
            for (int column = 0; column < 3; column++) {
                recipe.ingredientAt(row, column);
            }
        }
        for (Character symbol : recipe.key()
            .keySet()) {
            text.append(' ')
                .append(symbol)
                .append('=')
                .append(
                    recipe.key()
                        .get(symbol)
                        .label());
        }
        return text.toString();
    }

    @Test
    void theRecipesAreThoseOfTheOriginal() {
        List<ForgeCrafting.Definition> all = GravityRecipes.definitions(GravityRecipes.GameItems.dummy());
        String[] expected = {
            "gravity_lift 2 IFI IPI ICI I=minecraft:iron_ingot F=minecraft:feather P=minecraft:ender_pearl C=scc:cable",
            "gravity_gauntlet 1 IEI ISI  L  I=minecraft:iron_ingot E=minecraft:ender_eye S=scc:stellar_steel_ingot L=minecraft:leather",
            "star_lasso 1 SGS GPG SGL S=minecraft:string G=minecraft:gold_ingot P=minecraft:ender_pearl L=minecraft:lead",
            "star_bubble 4 GAG APA GAG G=minecraft:glass A=minecraft:amethyst_shard P=minecraft:ender_pearl",
            "gravity_grenade 4 AIA IPI AIA A=minecraft:amethyst_shard I=minecraft:iron_ingot P=minecraft:ender_pearl",
            "little_star 1 SDS DCD SDS S=scc:star_shard D=minecraft:glowstone_dust C=scc:sun_core" };
        assertEquals(expected.length, all.size());
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], line(all.get(i)));
        }
    }

    @Test
    void thePictureOfEveryItemIsThere() {
        String[] files = { "blocks/gravity_lift_top.png", "blocks/gravity_lift_top.png.mcmeta",
            "blocks/gravity_lift_side.png", "blocks/gravity_lift_bottom.png", "items/gravity_gauntlet.png",
            "items/gravity_grenade.png", "items/star_lasso.png", "items/star_bubble.png",
            "items/star_bubble_passive.png", "items/star_bubble_small.png", "items/star_bubble_hostile.png",
            "items/little_star.png", "entity/voxel.png" };
        for (String file : files) {
            assertTrue(getClass().getResource("/assets/scc_gravity/textures/" + file) != null, file);
        }
    }
}
