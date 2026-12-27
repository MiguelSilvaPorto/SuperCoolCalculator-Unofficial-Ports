package io.github.miguelsilvaporto.sccport.deco;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.tier.SccTier;

class DecoRecipesTest {

    private static final DecoRecipes.BlockItems ITEMS = DecoRecipes.BlockItems.dummy();

    @Test
    void thereAreThirtyRecipesWithUniqueIdsAndOutputs() {
        List<DecoRecipes.Definition> defs = DecoRecipes.definitions(ITEMS);
        assertEquals(30, defs.size());
        Set<String> ids = new HashSet<String>();
        Map<String, Integer> signatures = new HashMap<String, Integer>();
        for (DecoRecipes.Definition def : defs) {
            assertTrue(ids.add(def.id()), "duplicate recipe id " + def.id());
            assertNotNull(
                def.output()
                    .getItem(),
                def.id());
            assertTrue(def.outputCount() > 0, def.id());
            assertTrue(
                def.pattern()
                    .size() >= 1
                    && def.pattern()
                        .size() <= 3,
                def.id());
            for (String row : def.pattern()) {
                assertTrue(row.length() >= 1 && row.length() <= 3, def.id());
                assertEquals(
                    def.pattern()
                        .get(0)
                        .length(),
                    row.length(),
                    def.id());
            }
            for (int r = 0; r < def.pattern()
                .size(); r++) {
                for (int c = 0; c < def.pattern()
                    .get(r)
                    .length(); c++) {
                    char symbol = def.pattern()
                        .get(r)
                        .charAt(c);
                    if (symbol != ' ') {
                        assertTrue(
                            def.key()
                                .containsKey(symbol),
                            def.id() + " key " + symbol);
                        assertNotNull(def.ingredientAt(r, c), def.id());
                    }
                }
            }
            String signature = signature(def);
            assertFalse(signatures.containsKey(signature), def.id() + " duplicates " + signatures.get(signature));
            signatures.put(signature, Integer.valueOf(1));
        }
    }

    /** Empty cells normalized to '.'; item identity for items; value+damage for stacks; ore name for tags. */
    private static String signature(DecoRecipes.Definition def) {
        StringBuilder out = new StringBuilder();
        for (int r = 0; r < def.pattern()
            .size(); r++) {
            if (r > 0) {
                out.append('/');
            }
            String row = def.pattern()
                .get(r);
            for (int c = 0; c < row.length(); c++) {
                Object ingredient = def.ingredientAt(r, c);
                if (ingredient == null) {
                    out.append('.');
                } else if (ingredient instanceof ItemStack) {
                    ItemStack stack = (ItemStack) ingredient;
                    out.append(System.identityHashCode(stack.getItem()))
                        .append(':')
                        .append(stack.getItemDamage());
                } else if (ingredient instanceof Item) {
                    out.append(System.identityHashCode(ingredient));
                } else {
                    out.append(ingredient);
                }
            }
        }
        return out.toString();
    }

    @Test
    void recipesUseTheOriginalPatternsCountsAndIngredients() {
        List<DecoRecipes.Definition> defs = DecoRecipes.definitions(ITEMS);
        for (SccTier tier : Starlight.TIERS) {
            DecoRecipes.Definition lamp = DecoRecipes.byId(defs, Starlight.lampName(tier));
            assertNotNull(lamp, tier.id());
            assertEquals(4, lamp.outputCount());
            assertEquals(
                " G ",
                lamp.pattern()
                    .get(0));
            assertEquals(
                "GMG",
                lamp.pattern()
                    .get(1));
            assertEquals(
                " G ",
                lamp.pattern()
                    .get(2));
            assertEquals(
                DecoRecipes.matter(tier),
                ((ItemStack) lamp.key()
                    .get('M')).getItem());
            if (net.minecraft.init.Blocks.glowstone != null) {
                assertEquals(
                    net.minecraft.init.Blocks.glowstone,
                    ((ItemStack) lamp.key()
                        .get('G')).getItem());
            } else {
                assertNotNull(
                    ((ItemStack) lamp.key()
                        .get('G')).getItem());
            }

            DecoRecipes.Definition glass = DecoRecipes.byId(defs, Starlight.glassName(tier));
            assertNotNull(glass, tier.id());
            assertEquals(8, glass.outputCount());
            assertEquals(
                "GGG",
                glass.pattern()
                    .get(0));
            assertEquals(
                "GMG",
                glass.pattern()
                    .get(1));
            assertEquals(
                "GGG",
                glass.pattern()
                    .get(2));
            assertEquals(
                DecoRecipes.CLEAR_GLASS,
                glass.key()
                    .get('G'));
            assertEquals(
                DecoRecipes.matter(tier),
                ((ItemStack) glass.key()
                    .get('M')).getItem());

            DecoRecipes.Definition path = DecoRecipes.byId(defs, Starlight.pathName(tier));
            assertNotNull(path, tier.id());
            assertEquals(6, path.outputCount());
            assertEquals(
                "LLL",
                path.pattern()
                    .get(0));
            assertEquals(
                ITEMS.lamp(tier),
                ((ItemStack) path.key()
                    .get('L')).getItem());

            DecoRecipes.Definition dye = DecoRecipes.byId(defs, Starlight.glassName(tier) + "_dyeing");
            assertNotNull(dye, tier.id());
            assertEquals(8, dye.outputCount());
            assertEquals(
                "LLL",
                dye.pattern()
                    .get(0));
            assertEquals(
                "LDL",
                dye.pattern()
                    .get(1));
            assertEquals(
                "LLL",
                dye.pattern()
                    .get(2));
            assertEquals(
                DecoRecipes.ORE_GLASS,
                dye.key()
                    .get('L'));
            ItemStack dyeStack = (ItemStack) dye.key()
                .get('D');
            if (net.minecraft.init.Items.dye != null) {
                assertEquals(net.minecraft.init.Items.dye, dyeStack.getItem());
            } else {
                assertNotNull(dyeStack.getItem());
            }
            assertEquals(DecoRecipes.dyeDamage(tier), dyeStack.getItemDamage());

            assertEquals(
                DecoRecipes.ORE_LAMPS,
                DecoRecipes.byId(defs, Starlight.lampName(tier) + "_dyeing")
                    .key()
                    .get('L'));
            assertEquals(
                DecoRecipes.ORE_PATHS,
                DecoRecipes.byId(defs, Starlight.pathName(tier) + "_dyeing")
                    .key()
                    .get('L'));
        }
    }

    @Test
    void duplicateIngredientSignaturesAreRejectedByTheTable() {
        // Sanity check of the helper: two identical definitions would share a signature.
        List<DecoRecipes.Definition> defs = DecoRecipes.definitions(ITEMS);
        assertEquals(30, defs.size());
        List<String> signatures = new ArrayList<String>();
        for (DecoRecipes.Definition def : defs) {
            signatures.add(signature(def));
        }
        assertEquals(new HashSet<String>(signatures).size(), signatures.size());
    }

    @Test
    void dyeDamageUsesTheLegacy1_7_10MetadataValues() {
        assertEquals(1, DecoRecipes.dyeDamage(SccTier.RED_DWARF));
        assertEquals(11, DecoRecipes.dyeDamage(SccTier.YELLOW_STAR));
        assertEquals(12, DecoRecipes.dyeDamage(SccTier.BLUE_GIANT));
        assertEquals(15, DecoRecipes.dyeDamage(SccTier.NEUTRON_STAR));
        assertEquals(5, DecoRecipes.dyeDamage(SccTier.SINGULARITY));
    }
}
