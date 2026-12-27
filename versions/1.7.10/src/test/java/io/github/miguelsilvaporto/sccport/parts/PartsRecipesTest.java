/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Tests that the eleven network-part recipes match the original 1.7.3 recipe JSONs.
 */
package io.github.miguelsilvaporto.sccport.parts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.parts.PartsRecipes.Definition;
import io.github.miguelsilvaporto.sccport.parts.PartsRecipes.Kind;
import io.github.miguelsilvaporto.sccport.parts.PartsRecipes.Token;

class PartsRecipesTest {

    private static Definition byId(String id) {
        for (Definition definition : PartsRecipes.definitions()) {
            if (id.equals(definition.id())) {
                return definition;
            }
        }
        return null;
    }

    private static void assertShaped(String id, Token output, String[] rows, Object... symbolsAndTokens) {
        Definition recipe = byId(id);
        assertNotNull(recipe, id);
        assertEquals(Kind.SHAPED, recipe.kind());
        assertEquals(output, recipe.output());
        assertEquals(1, recipe.outputCount());
        assertEquals(Arrays.asList(rows), recipe.pattern());
        assertEquals(
            symbolsAndTokens.length / 2,
            recipe.key()
                .size());
        for (int i = 0; i < symbolsAndTokens.length; i += 2) {
            Character symbol = (Character) symbolsAndTokens[i];
            assertEquals(
                symbolsAndTokens[i + 1],
                recipe.key()
                    .get(symbol),
                id + " key " + symbol);
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                char c = rows[row].charAt(col);
                if (c == ' ') {
                    assertNull(recipe.at(row, col), id + " blank " + row + "," + col);
                } else {
                    assertNotNull(recipe.at(row, col), id + " cell " + row + "," + col);
                }
            }
        }
    }

    @Test
    void allElevenRecipesMatchTheOriginalPatternsAndIngredients() {
        List<Definition> definitions = PartsRecipes.definitions();
        assertEquals(11, definitions.size());
        Set<String> ids = new HashSet<String>();
        Set<Token> outputs = new HashSet<Token>();
        for (Definition definition : definitions) {
            assertTrue(ids.add(definition.id()), "duplicate recipe id " + definition.id());
            assertTrue(outputs.add(definition.output()), "duplicate output " + definition.output());
            assertTrue(definition.outputCount() == 1);
            if (definition.kind() == Kind.SHAPED) {
                assertEquals(
                    3,
                    definition.pattern()
                        .size());
                for (String row : definition.pattern()) {
                    assertEquals(3, row.length());
                }
            }
        }
        assertEquals(11, outputs.size());

        assertShaped(
            "interface",
            Token.INTERFACE,
            new String[] { "IHI", "HCH", "IHI" },
            'I',
            Token.IRON_INGOT,
            'H',
            Token.HOPPER,
            'C',
            Token.STORAGE_CONNECTOR);
        assertShaped(
            "requester",
            Token.REQUESTER,
            new String[] { "IPI", "RTR", "III" },
            'I',
            Token.IRON_INGOT,
            'P',
            Token.PAPER,
            'R',
            Token.REDSTONE,
            'T',
            Token.STORAGE_TERMINAL);
        assertShaped(
            "redstone_emitter",
            Token.REDSTONE_EMITTER,
            new String[] { "IRI", "RCR", "ITI" },
            'I',
            Token.IRON_INGOT,
            'R',
            Token.REDSTONE,
            'C',
            Token.COMPARATOR,
            'T',
            Token.STORAGE_TERMINAL);
        assertShaped(
            "toggle_bus",
            Token.TOGGLE_BUS,
            new String[] { " R ", "CLC", " R " },
            'R',
            Token.REDSTONE,
            'C',
            Token.CABLE,
            'L',
            Token.LEVER);
        assertShaped(
            "wrench",
            Token.WRENCH,
            new String[] { "I I", " R ", " I " },
            'I',
            Token.IRON_INGOT,
            'R',
            Token.REDSTONE);
        assertShaped(
            "network_tool",
            Token.NETWORK_TOOL,
            new String[] { " IR", " I ", " I " },
            'I',
            Token.IRON_INGOT,
            'R',
            Token.REDSTONE);
        assertShaped(
            "settings_card",
            Token.SETTINGS_CARD,
            new String[] { "PPP", "RCR", "PPP" },
            'P',
            Token.PAPER,
            'R',
            Token.REDSTONE,
            'C',
            Token.COMPARATOR);
        assertShaped(
            "item_collector",
            Token.ITEM_COLLECTOR,
            new String[] { "IHI", "RCR", "ICI" },
            'I',
            Token.IRON_INGOT,
            'H',
            Token.HOPPER,
            'R',
            Token.REDSTONE,
            'C',
            Token.CABLE);
        assertShaped(
            "constructor",
            Token.CONSTRUCTOR,
            new String[] { "IPI", "PCP", "IPI" },
            'I',
            Token.IRON_INGOT,
            'P',
            Token.PISTON,
            'C',
            Token.STORAGE_CONNECTOR);
        assertShaped(
            "destructor",
            Token.DESTRUCTOR,
            new String[] { "IPI", "KCK", "IPI" },
            'I',
            Token.IRON_INGOT,
            'P',
            Token.PISTON,
            'K',
            Token.IRON_PICKAXE,
            'C',
            Token.STORAGE_CONNECTOR);

        Definition wall = byId("wall_redstone_emitter");
        assertNotNull(wall);
        assertEquals(Kind.SHAPELESS, wall.kind());
        assertEquals(Token.WALL_REDSTONE_EMITTER, wall.output());
        assertEquals(Arrays.asList(Token.REDSTONE_EMITTER), wall.shapeless());
        assertTrue(
            wall.pattern()
                .isEmpty());
        assertTrue(
            wall.key()
                .isEmpty());
    }

    @Test
    void recipeOutputsAndGuiIdsAreDistinct() {
        Set<Token> expected = EnumSet.copyOf(
            Arrays.asList(
                Token.INTERFACE,
                Token.REQUESTER,
                Token.REDSTONE_EMITTER,
                Token.WALL_REDSTONE_EMITTER,
                Token.TOGGLE_BUS,
                Token.WRENCH,
                Token.NETWORK_TOOL,
                Token.SETTINGS_CARD,
                Token.ITEM_COLLECTOR,
                Token.CONSTRUCTOR,
                Token.DESTRUCTOR));
        Set<Token> actual = EnumSet.noneOf(Token.class);
        for (Definition definition : PartsRecipes.definitions()) {
            actual.add(definition.output());
        }
        assertEquals(expected, actual);
        int[] guiIds = { PartsMod.GUI_INTERFACE, PartsMod.GUI_REQUESTER, PartsMod.GUI_EMITTER, PartsMod.GUI_COLLECTOR,
            PartsMod.GUI_CONSTRUCTOR, PartsMod.GUI_DESTRUCTOR };
        Set<Integer> unique = new HashSet<Integer>();
        for (int id : guiIds) {
            assertTrue(unique.add(Integer.valueOf(id)), "duplicate GUI id " + id);
        }
    }
}
