package io.github.miguelsilvaporto.sccport.orbit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.forge.ForgeCrafting;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;

class OrbitRecipesTest {

    @AfterEach
    void resetMagicFlag() {
        OrbitMagic.testLoaded = null;
    }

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
    void theTwelveRecipesAreThoseOfTheOriginal() {
        List<ForgeCrafting.Definition> all = OrbitRecipes.definitions(OrbitRecipes.GameItems.dummy());
        String[] expected = {
            "orbit_formation 1 GAG ASA GAG G=minecraft:gold_ingot A=minecraft:amethyst_shard S=scc:stellar_steel_ingot",
            "orbit_satellite_collect 1  A  IXI  R  A=minecraft:amethyst_shard I=minecraft:iron_ingot X=minecraft:hopper R=minecraft:redstone",
            "orbit_satellite_shoot 1  A  IXI  R  A=minecraft:amethyst_shard I=minecraft:iron_ingot X=minecraft:dispenser R=minecraft:redstone",
            "orbit_satellite_heal 1  A  IXI  R  A=minecraft:amethyst_shard I=minecraft:iron_ingot X=minecraft:glistering_melon_slice R=minecraft:redstone",
            "orbit_satellite_light 1  A  IXI  R  A=minecraft:amethyst_shard I=minecraft:iron_ingot X=minecraft:glowstone R=minecraft:redstone",
            "orbit_satellite_shield 1  A  IXI  R  A=minecraft:amethyst_shard I=minecraft:iron_ingot X=minecraft:shield R=minecraft:redstone",
            "orbit_satellite_repair 1  A  IXI  R  A=minecraft:amethyst_shard I=minecraft:iron_ingot X=minecraft:anvil R=minecraft:redstone",
            "orbit_satellite_comet 1  A  IXI  R  A=minecraft:amethyst_shard I=minecraft:iron_ingot X=minecraft:feather R=minecraft:redstone",
            "orbit_satellite_magic 1  A  IXI  R  A=minecraft:amethyst_shard I=minecraft:iron_ingot X=minecraft:lapis_block R=minecraft:redstone",
            "constellation_expansion_i 1 AEA SCS AEA A=minecraft:amethyst_shard E=scc:red_dwarf_ember S=scc:stellar_steel_ingot C=minecraft:ender_eye",
            "constellation_expansion_ii 1 AEA SCS AEA A=minecraft:amethyst_shard E=scc:blue_plasma S=scc:stellar_steel_ingot C=minecraft:end_crystal",
            "constellation_pedestal 1 GAG QEQ QQQ G=minecraft:gold_ingot A=minecraft:amethyst_shard E=minecraft:ender_eye Q=minecraft:quartz_block" };
        assertEquals(expected.length, all.size());
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], line(all.get(i)));
        }
    }

    @Test
    void magicSatelliteRecipeIsOnlyVisibleWithAMagicMod() {
        OrbitRecipes.GameItems items = OrbitRecipes.GameItems.dummy();
        List<ForgeCrafting.Definition> withoutMagic = OrbitRecipes.visibleDefinitions(items, false);
        List<ForgeCrafting.Definition> withMagic = OrbitRecipes.visibleDefinitions(items, true);
        assertEquals(11, withoutMagic.size());
        assertEquals(12, withMagic.size());
        for (ForgeCrafting.Definition definition : withoutMagic) {
            assertFalse("orbit_satellite_magic".equals(definition.id()));
        }
        ForgeCrafting.Definition magic = ForgeCrafting.byId(withMagic, "orbit_satellite_magic");
        assertNotNull(magic);
        assertEquals(items.satellite(OrbitRole.MAGIC), magic.outputItem());

        OrbitMagic.testLoaded = Boolean.TRUE;
        assertTrue(OrbitMagic.anyLoaded());
        OrbitMagic.testLoaded = Boolean.FALSE;
        assertFalse(OrbitMagic.anyLoaded());
    }

    @Test
    void everyItemAndBlockPictureIsThere() {
        String[] files = { "items/orbit_formation.png", "items/orbit_satellite_collect.png",
            "items/orbit_satellite_shoot.png", "items/orbit_satellite_heal.png", "items/orbit_satellite_light.png",
            "items/orbit_satellite_shield.png", "items/orbit_satellite_repair.png", "items/orbit_satellite_comet.png",
            "items/orbit_satellite_magic.png", "items/constellation_expansion_i.png",
            "items/constellation_expansion_ii.png", "blocks/constellation_pedestal_top.png",
            "blocks/constellation_pedestal_side.png", "blocks/constellation_pedestal_bottom.png" };
        for (String file : files) {
            assertNotNull(getClass().getResource("/assets/scc_orbit/textures/" + file), file);
        }
    }

    @Test
    void outputsPointAtTheRegisteredOrbitItems() {
        OrbitTestWorld.create();
        OrbitRecipes.GameItems items = new OrbitRecipes.GameItems(
            OrbitTestWorld.FORMATION,
            new Item[] { OrbitTestWorld.SATELLITES[0], OrbitTestWorld.SATELLITES[1], OrbitTestWorld.SATELLITES[2],
                OrbitTestWorld.SATELLITES[3], OrbitTestWorld.SATELLITES[4], OrbitTestWorld.SATELLITES[5],
                OrbitTestWorld.SATELLITES[6], OrbitTestWorld.SATELLITES[7] },
            OrbitTestWorld.EXPANSION_I,
            OrbitTestWorld.EXPANSION_II,
            OrbitTestWorld.PEDESTAL_ITEM);
        for (ForgeCrafting.Definition definition : OrbitRecipes.definitions(items)) {
            assertNotNull(definition.outputItem(), definition.id());
            assertEquals(1, definition.outputCount(), definition.id());
        }
    }

    @Test
    void creativeFormationStackCarriesTheFourStarterRoles() {
        OrbitTestWorld.create();
        ItemStack stack = new ItemStack(OrbitTestWorld.FORMATION);
        @SuppressWarnings("unchecked")
        List<ItemStack> list = new ArrayList<ItemStack>();
        ((OrbitFormationItem) stack.getItem()).getSubItems(OrbitTestWorld.FORMATION, null, list);
        assertEquals(2, list.size());
        assertEquals(250000, StellarGear.energy(list.get(1)));
        assertEquals(java.util.Arrays.asList(0, 1, 2, 3), OrbitFormationItem.ring(list.get(1)));
    }
}
