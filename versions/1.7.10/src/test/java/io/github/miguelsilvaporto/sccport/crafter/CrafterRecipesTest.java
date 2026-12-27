package io.github.miguelsilvaporto.sccport.crafter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Scanner;
import java.util.Set;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.forge.ForgeCrafting;

class CrafterRecipesTest {

    @Test
    void threeCraftingTableRecipesUseTheOriginalPatternsAndCounts() {
        CrafterRecipes.GameItems items = CrafterRecipes.GameItems.dummy();
        List<ForgeCrafting.Definition> defs = CrafterRecipes.definitions(items);
        assertEquals(3, defs.size());
        Set<String> ids = new HashSet<String>();
        for (ForgeCrafting.Definition def : defs) {
            ids.add(def.id());
            assertNotNull(
                def.output()
                    .getItem());
            assertSame(ForgeCrafting.Kind.SHAPED, def.kind());
        }
        assertEquals(
            new HashSet<String>(Arrays.asList("calculation_crafter", "crafter_lattice", "crafter_spire")),
            ids);

        ForgeCrafting.Definition calc = ForgeCrafting.byId(defs, "calculation_crafter");
        assertEquals(Arrays.asList("IRI", "RTR", "IRI"), calc.pattern());
        assertEquals(1, calc.outputCount());
        assertSame(
            items.calculation,
            calc.output()
                .getItem());
        assertEquals(
            "minecraft:iron_ingot",
            calc.key()
                .get('I')
                .label());
        assertEquals(
            "minecraft:redstone",
            calc.key()
                .get('R')
                .label());
        assertEquals(
            "minecraft:crafting_table",
            calc.key()
                .get('T')
                .label());

        ForgeCrafting.Definition lattice = ForgeCrafting.byId(defs, "crafter_lattice");
        assertEquals(Arrays.asList("QIQ", "ICI", "QIQ"), lattice.pattern());
        assertSame(
            items.lattice,
            lattice.output()
                .getItem());
        assertEquals(
            "minecraft:quartz",
            lattice.key()
                .get('Q')
                .label());
        assertEquals(
            "minecraft:iron_ingot",
            lattice.key()
                .get('I')
                .label());
        assertEquals(
            "scc:calculation_crafter",
            lattice.key()
                .get('C')
                .label());
        assertSame(
            items.calculation,
            lattice.key()
                .get('C')
                .fixedItem());

        ForgeCrafting.Definition spire = ForgeCrafting.byId(defs, "crafter_spire");
        assertEquals(Arrays.asList(" A ", " L ", " B "), spire.pattern());
        assertEquals(2, spire.outputCount());
        assertSame(
            items.spire,
            spire.output()
                .getItem());
        assertEquals(
            "minecraft:amethyst_shard",
            spire.key()
                .get('A')
                .label());
        assertEquals(
            "minecraft:lightning_rod",
            spire.key()
                .get('L')
                .label());
        assertEquals(
            "minecraft:iron_block",
            spire.key()
                .get('B')
                .label());
    }

    @Test
    void englishAndPortugueseCrafterLanguageFilesHaveTheSameKeys() throws Exception {
        String en = resource("assets/scc_crafters/lang/en_US.lang");
        String pt = resource("assets/scc_crafters/lang/pt_BR.lang");
        Set<String> enKeys = keys(en);
        Set<String> ptKeys = keys(pt);
        assertEquals(enKeys, ptKeys);
        for (String key : Arrays.asList(
            "tile.calculation_crafter.name",
            "tile.big_calculation_crafter.name",
            "tile.huge_calculation_crafter.name",
            "tile.crafter_lattice.name",
            "tile.crafter_spire.name",
            "scc.gui.greatcrafter.title",
            "scc.job.status.start",
            "scc.msg.crafter.info")) {
            assertEquals(true, enKeys.contains(key), key);
        }
    }

    private static String resource(String path) throws Exception {
        InputStream in = CrafterRecipesTest.class.getClassLoader()
            .getResourceAsStream(path);
        assertNotNull(in, path);
        try (Scanner scanner = new Scanner(in, StandardCharsets.UTF_8.name())) {
            scanner.useDelimiter("\\A");
            return scanner.hasNext() ? scanner.next() : "";
        }
    }

    private static Set<String> keys(String text) {
        Set<String> keys = new HashSet<String>();
        for (String line : text.split("\\r?\\n")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            int eq = trimmed.indexOf('=');
            if (eq > 0) {
                keys.add(
                    trimmed.substring(0, eq)
                        .trim());
            }
        }
        return keys;
    }
}
