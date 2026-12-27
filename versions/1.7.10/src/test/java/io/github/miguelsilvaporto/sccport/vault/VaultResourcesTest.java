package io.github.miguelsilvaporto.sccport.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.tier.SccRecipes;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;

class VaultResourcesTest {

    private static final Item CABLE = new Item();
    private static final Item CONNECTOR = new Item();
    private static final Item ITEM_STORAGE = new Item();
    private static final Item FLUID_STORAGE = new Item();
    private static final Item ENERGY_STORAGE = new Item();

    @Test
    void baseStorageRecipesExistInSccRecipesWithOriginalIngredients() {
        List<SccRecipes.Definition> oldTable = SccRecipes.definitions(CABLE, CONNECTOR);
        assertEquals(9, oldTable.size(), "the connector/tier table stays as before");
        List<SccRecipes.Definition> all = SccRecipes
            .definitions(CABLE, CONNECTOR, ITEM_STORAGE, FLUID_STORAGE, ENERGY_STORAGE);
        assertEquals(12, all.size());

        SccRecipes.Definition item = SccRecipes.byId(all, "item_storage");
        assertNotNull(item);
        assertEquals(SccRecipes.Kind.SHAPED, item.kind());
        assertEquals(
            ItemStack.class,
            item.output()
                .getClass());
        assertEquals(ITEM_STORAGE, item.outputItem());
        assertEquals(
            "IGI",
            item.pattern()
                .get(0));
        assertEquals(
            "GCG",
            item.pattern()
                .get(1));
        assertEquals(
            "IGI",
            item.pattern()
                .get(2));
        assertEquals(
            SccRecipes.Vanilla.IRON_INGOT,
            item.ingredientAt(0, 0)
                .vanilla());
        assertEquals(
            SccRecipes.Vanilla.GLASS,
            item.ingredientAt(0, 1)
                .vanilla());
        assertEquals(
            SccRecipes.Vanilla.CHEST,
            item.ingredientAt(1, 1)
                .vanilla());

        SccRecipes.Definition fluid = SccRecipes.byId(all, "fluid_storage");
        assertNotNull(fluid);
        assertEquals(
            "GBG",
            fluid.pattern()
                .get(1));
        assertEquals(
            SccRecipes.Vanilla.BUCKET,
            fluid.ingredientAt(1, 1)
                .vanilla());
        assertEquals(FLUID_STORAGE, fluid.outputItem());

        SccRecipes.Definition energy = SccRecipes.byId(all, "energy_storage");
        assertNotNull(energy);
        assertEquals(
            "GRG",
            energy.pattern()
                .get(1));
        assertEquals(
            SccRecipes.Vanilla.REDSTONE_BLOCK,
            energy.ingredientAt(1, 1)
                .vanilla());
        assertEquals(ENERGY_STORAGE, energy.outputItem());

        Set<String> ids = new HashSet<String>();
        for (SccRecipes.Definition definition : all) {
            assertTrue(ids.add(definition.id()), "duplicate recipe " + definition.id());
        }
        assertTrue(SccRecipes.byId(all, "item_storage_red_dwarf") == null, "Star Forge recipes are not craftable yet");
    }

    @Test
    void blockNamesLanguagesAndPlaceholdersMatchTheOriginal() throws IOException {
        Map<String, String> en = readLang("assets/scc_vault/lang/en_US.lang");
        Map<String, String> pt = readLang("assets/scc_vault/lang/pt_BR.lang");
        assertEquals("Item Storage", en.get("tile.item_storage.name"));
        assertEquals("Armazenamento de Itens", pt.get("tile.item_storage.name"));
        assertEquals("Energy Storage (Singularity)", en.get("tile.energy_storage_singularity.name"));
        assertEquals("Armazenamento de Energia (Singularidade)", pt.get("tile.energy_storage_singularity.name"));
        assertEquals("Fluid Storage (Neutron Star)", en.get("tile.fluid_storage_neutron_star.name"));
        assertEquals("Armazenamento de Fluidos (Estrela de Nêutrons)", pt.get("tile.fluid_storage_neutron_star.name"));
        for (BlockVaultStorage block : VaultStorage.blocks()) {
            String key = block.getUnlocalizedName() + ".name";
            assertTranslated(en, key);
            assertTranslated(pt, key);
        }

        String[] keys = { "scc.tip.storage.endless", "scc.tip.storage.filled", "scc.tip.storage.size",
            "scc.gui.connector.fill", "scc.gui.connector.fill.endless", "scc.gui.connector.fill.fe",
            "scc.gui.connector.fill.items", "scc.gui.connector.fill.mb", "scc.gui.connector.core.stored",
            "scc.gui.connector.core.capacity", "scc.gui.connector.core.free", "scc.gui.connector.drain",
            "scc.gui.connector.drain.tip", "scc.gui.connector.drain.fluid.tip", "scc.gui.connector.drain.other.tip",
            "scc.msg.storage.drained", "scc.msg.storage.drained.none", "scc.msg.storage.drained.fluid",
            "scc.msg.storage.drained.energy" };
        for (String key : keys) {
            assertTranslated(en, key);
            assertTranslated(pt, key);
            assertEquals(placeholders(en.get(key)), placeholders(pt.get(key)), "placeholders differ for " + key);
        }
        assertEquals("Empty out", en.get("scc.gui.connector.drain"));
        assertEquals("Esvaziar", pt.get("scc.gui.connector.drain"));
    }

    @Test
    void everyBlockHasItsSixTierTexturesAndSingularityAnimation() throws IOException {
        for (BlockVaultStorage block : VaultStorage.blocks()) {
            String name = block.storageTier()
                .blockName(
                    block.vaultKind()
                        .family());
            assertResource("assets/scc_vault/textures/blocks/" + name + ".png");
            assertResource("assets/scc_vault/textures/blocks/" + name + "_top.png");
            assertResource("assets/scc_vault/textures/blocks/" + name + "_bottom.png");
            for (int fill = 1; fill <= 4; fill++) {
                assertResource("assets/scc_vault/textures/blocks/" + name + "_fill" + fill + ".png");
            }
            if (block.storageTier() == StorageTier.SINGULARITY) {
                assertResource("assets/scc_vault/textures/blocks/" + name + ".png.mcmeta");
                assertResource("assets/scc_vault/textures/blocks/" + name + "_top.png.mcmeta");
                assertResource("assets/scc_vault/textures/blocks/" + name + "_bottom.png.mcmeta");
                for (int fill = 1; fill <= 4; fill++) {
                    assertResource("assets/scc_vault/textures/blocks/" + name + "_fill" + fill + ".png.mcmeta");
                }
            }
        }
    }

    @Test
    void capacitiesMatchTheOriginalTableForAllSixTiers() {
        assertEquals(4000L, StorageTier.BASIC.total(StorageTier.Kind.ITEM));
        assertEquals(16000L, StorageTier.RED_DWARF.total(StorageTier.Kind.ITEM));
        assertEquals(64000L, StorageTier.YELLOW_STAR.total(StorageTier.Kind.ITEM));
        assertEquals(256000L, StorageTier.BLUE_GIANT.total(StorageTier.Kind.ITEM));
        assertEquals(1000000L, StorageTier.NEUTRON_STAR.total(StorageTier.Kind.ITEM));
        assertEquals(-1L, StorageTier.SINGULARITY.total(StorageTier.Kind.ITEM));

        assertEquals(4 * 4000L, StorageTier.BASIC.total(StorageTier.Kind.FLUID));
        assertEquals(6 * 8000L, StorageTier.RED_DWARF.total(StorageTier.Kind.FLUID));
        assertEquals(8 * 16000L, StorageTier.YELLOW_STAR.total(StorageTier.Kind.FLUID));
        assertEquals(10 * 32000L, StorageTier.BLUE_GIANT.total(StorageTier.Kind.FLUID));
        assertEquals(12 * 64000L, StorageTier.NEUTRON_STAR.total(StorageTier.Kind.FLUID));
        assertEquals(-1L, StorageTier.SINGULARITY.total(StorageTier.Kind.FLUID));

        assertEquals(1000000L, StorageTier.BASIC.total(StorageTier.Kind.ENERGY));
        assertEquals(4000000L, StorageTier.RED_DWARF.total(StorageTier.Kind.ENERGY));
        assertEquals(16000000L, StorageTier.YELLOW_STAR.total(StorageTier.Kind.ENERGY));
        assertEquals(64000000L, StorageTier.BLUE_GIANT.total(StorageTier.Kind.ENERGY));
        assertEquals(256000000L, StorageTier.NEUTRON_STAR.total(StorageTier.Kind.ENERGY));
        assertEquals(-1L, StorageTier.SINGULARITY.total(StorageTier.Kind.ENERGY));

        assertEquals(0, BlockVaultStorage.fillLevel(0L, 4000L));
        assertEquals(1, BlockVaultStorage.fillLevel(1L, 4000L));
        assertEquals(1, BlockVaultStorage.fillLevel(1000L, 4000L));
        assertEquals(2, BlockVaultStorage.fillLevel(1001L, 4000L));
        assertEquals(2, BlockVaultStorage.fillLevel(2000L, 4000L));
        assertEquals(3, BlockVaultStorage.fillLevel(2001L, 4000L));
        assertEquals(4, BlockVaultStorage.fillLevel(3001L, 4000L));
        assertEquals(4, BlockVaultStorage.fillLevel(4000L, 4000L));
        assertEquals(1, BlockVaultStorage.fillLevel(10L, 0L));
        assertEquals(0, BlockVaultStorage.fillLevel(0L, 0L));
    }

    private static void assertResource(String path) throws IOException {
        InputStream stream = VaultResourcesTest.class.getClassLoader()
            .getResourceAsStream(path);
        assertNotNull(stream, "missing resource " + path);
        stream.close();
    }

    private static void assertTranslated(Map<String, String> lang, String key) {
        String value = lang.get(key);
        assertNotNull(value, "missing key " + key);
        assertFalse(
            value.trim()
                .isEmpty(),
            "empty key " + key);
    }

    private static int placeholders(String text) {
        int count = 0;
        if (text != null) {
            for (int i = 0; i + 1 < text.length(); i++) {
                if (text.charAt(i) == '%' && text.charAt(i + 1) == 's') {
                    count++;
                }
            }
        }
        return count;
    }

    private static Map<String, String> readLang(String resource) throws IOException {
        InputStream stream = VaultResourcesTest.class.getClassLoader()
            .getResourceAsStream(resource);
        assertNotNull(stream, "missing " + resource);
        Map<String, String> map = new HashMap<String, String>();
        BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
        try {
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }
                int split = trimmed.indexOf('=');
                assertTrue(split > 0, "malformed lang line: " + line);
                map.put(trimmed.substring(0, split), trimmed.substring(split + 1));
            }
        } finally {
            reader.close();
        }
        return map;
    }
}
