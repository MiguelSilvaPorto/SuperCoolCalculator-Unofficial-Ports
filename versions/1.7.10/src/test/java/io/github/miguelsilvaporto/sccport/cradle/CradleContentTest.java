package io.github.miguelsilvaporto.sccport.cradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.SccTab;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.breaking.BreakingChronon;
import io.github.miguelsilvaporto.sccport.forge.ForgeCrafting;
import io.github.miguelsilvaporto.sccport.forge.ForgeMaterials;
import io.github.miguelsilvaporto.sccport.forge.ForgeRecipe;
import io.github.miguelsilvaporto.sccport.forge.ForgeRecipes;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

/** Crafting, Star Forging, creative tab, NEI ids, network list and Chronon availability of the cradle content. */
class CradleContentTest {

    private static ForgeRecipes.GameItems dummyItems() {
        Item item = new Item();
        return new ForgeRecipes.GameItems(item, item, item, item, item, item, item, item, item, item, item, item);
    }

    @Test
    void craftingDefinitionsMatchTheOriginalPatternsAndOutputs() {
        List<ForgeCrafting.Definition> defs = ForgeRecipes.crafting(dummyItems());
        ForgeCrafting.Definition cradle = ForgeCrafting.byId(defs, "stellar_cradle");
        assertNotNull(cradle);
        assertEquals(ForgeCrafting.Kind.SHAPED, cradle.kind());
        assertEquals(1, cradle.outputCount());
        assertEquals(
            3,
            cradle.pattern()
                .size());
        assertEquals(
            "GAG",
            cradle.pattern()
                .get(0));
        assertEquals(
            "DLD",
            cradle.pattern()
                .get(1));
        assertEquals(
            "OCO",
            cradle.pattern()
                .get(2));
        assertEquals(
            6,
            cradle.key()
                .size());
        for (String row : cradle.pattern()) {
            for (char symbol : row.toCharArray()) {
                assertTrue(
                    cradle.key()
                        .containsKey(Character.valueOf(symbol)));
                assertNotNull(
                    cradle.key()
                        .get(Character.valueOf(symbol))
                        .label());
            }
        }

        ForgeCrafting.Definition coil = ForgeCrafting.byId(defs, "confinement_coil");
        assertNotNull(coil);
        assertEquals(1, coil.outputCount());
        assertEquals(
            "ILI",
            coil.pattern()
                .get(0));
        assertEquals(
            "CRC",
            coil.pattern()
                .get(1));
        assertEquals(
            "IGI",
            coil.pattern()
                .get(2));

        ForgeCrafting.Definition deck = ForgeCrafting.byId(defs, "cradle_deck");
        assertNotNull(deck);
        assertEquals(2, deck.outputCount());
        assertEquals(
            "GFG",
            deck.pattern()
                .get(0));
        assertEquals(
            "FQF",
            deck.pattern()
                .get(1));
        assertEquals(
            "GFG",
            deck.pattern()
                .get(2));
        assertTrue(
            deck.key()
                .get(Character.valueOf('F'))
                .label()
                .contains("star_forge_frame"));

        ForgeCrafting.Definition obelisk = ForgeCrafting.byId(defs, "cradle_obelisk");
        assertNotNull(obelisk);
        assertEquals(2, obelisk.outputCount());
        assertEquals(
            "A",
            obelisk.pattern()
                .get(0));
        assertEquals(
            "C",
            obelisk.pattern()
                .get(1));
        assertEquals(
            "F",
            obelisk.pattern()
                .get(2));
        assertTrue(
            obelisk.key()
                .get(Character.valueOf('C'))
                .label()
                .contains("confinement_coil"));

        ForgeCrafting.Definition sun = ForgeCrafting.byId(defs, "mini_sun");
        assertNotNull(sun);
        assertEquals(1, sun.outputCount());
        assertEquals(
            "GLG",
            sun.pattern()
                .get(0));
        assertEquals(
            "LCL",
            sun.pattern()
                .get(1));
        assertEquals(
            "GLG",
            sun.pattern()
                .get(2));
        assertTrue(
            sun.key()
                .get(Character.valueOf('C'))
                .label()
                .contains("sun_core"));

        // Documented 1.7.3 material fallbacks keep recipes craftable in packs without those mods.
        assertNotNull(
            cradle.key()
                .get(Character.valueOf('A')));
        assertNotNull(
            cradle.key()
                .get(Character.valueOf('L')));
        assertNotNull(
            coil.key()
                .get(Character.valueOf('L')));
        assertNotNull(
            coil.key()
                .get(Character.valueOf('C')));
    }

    @Test
    void forgingRecipesAddTheTwoGreatCradleTiers() {
        ForgeRecipe big = ForgeRecipes.byId("big_stellar_cradle");
        assertNotNull(big);
        assertEquals(1, big.inputCount());
        assertEquals(8, big.matterCount());
        assertEquals(2_000_000L, big.energy());
        assertEquals(SccTier.NEUTRON_STAR, big.tier());
        assertEquals(ForgeRecipe.Event.NORMAL, big.event());
        assertEquals(1, big.result().stackSize);
        assertTrue(
            big.input()
                .label()
                .contains("stellar_cradle"));
        assertTrue(
            big.matter()
                .label()
                .contains("neutronium"));

        ForgeRecipe huge = ForgeRecipes.byId("huge_stellar_cradle");
        assertNotNull(huge);
        assertEquals(1, huge.inputCount());
        assertEquals(4, huge.matterCount());
        assertEquals(8_000_000L, huge.energy());
        assertEquals(SccTier.SINGULARITY, huge.tier());
        assertEquals(1, huge.result().stackSize);
        assertTrue(
            huge.input()
                .label()
                .contains("big_stellar_cradle"));
        assertTrue(
            huge.matter()
                .label()
                .contains("dark_matter"));
        assertEquals(
            100,
            ForgeRecipes.forging()
                .size());
    }

    @Test
    void creativeTabListsCradleContentInTheRightGroups() {
        String[] order = tabOrder();
        assertEquals(258, order.length);
        int pylon = indexOf(order, "focus_pylon");
        int cradle = indexOf(order, "stellar_cradle");
        int coil = indexOf(order, "confinement_coil");
        int deck = indexOf(order, "cradle_deck");
        int obelisk = indexOf(order, "cradle_obelisk");
        int big = indexOf(order, "big_stellar_cradle");
        int huge = indexOf(order, "huge_stellar_cradle");
        int chronon = indexOf(order, "chronon");
        assertTrue(
            pylon < cradle && cradle < coil
                && coil < deck
                && deck < obelisk
                && obelisk < big
                && big < huge
                && huge < chronon);
        int grenade = indexOf(order, "gravity_grenade");
        int miniSun = indexOf(order, "mini_sun");
        int shield = indexOf(order, "star_shield");
        assertTrue(grenade < miniSun && miniSun < shield);
        assertEquals("mini_sun", order[miniSun]);
    }

    private static String[] tabOrder() {
        try {
            java.lang.reflect.Field field = SccTab.class.getDeclaredField("ORDER");
            field.setAccessible(true);
            return (String[]) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static int indexOf(String[] order, String name) {
        for (int i = 0; i < order.length; i++) {
            if (name.equals(order[i])) {
                return i;
            }
        }
        throw new AssertionError("missing from tab: " + name);
    }

    @Test
    void miniSunIsANetworkBlockAndChrononIsUnlockedByTheCradleSource() {
        assertTrue(NetworkBlocks.isNetworkBlock(Cradle.MINI_SUN));
        assertFalse(NetworkBlocks.isNetworkBlock(Cradle.STELLAR_CRADLE));
        assertFalse(NetworkBlocks.isNetworkBlock(Cradle.CONFINEMENT_COIL));

        BreakingChronon.clearSources();
        try {
            assertNotNull(ForgeMaterials.CHRONON);
            assertFalse(BreakingChronon.hasSource("stellar_cradle"));
            BreakingChronon.registerSource("stellar_cradle");
            assertTrue(BreakingChronon.hasSource("stellar_cradle"));
            assertTrue(BreakingChronon.obtainable(), "machine source makes Chronon obtainable without a recipe");
            BreakingChronon.reset();
            assertTrue(BreakingChronon.obtainable(), "reset only drops the cache");
            BreakingChronon.clearSources();
            assertFalse(BreakingChronon.hasSource("stellar_cradle"));
            BreakingChronon.reset();
            assertFalse(BreakingChronon.obtainable(), "without recipe or source the overdrive switch stays hidden");
        } finally {
            BreakingChronon.clearSources();
        }
    }

    @Test
    void actionMessageRoundTripsCoordinatesActionAndUnicodeText() {
        CradleActionMessage message = new CradleActionMessage(
            12,
            64,
            -300,
            CradleActions.ACTION_FILTER,
            4,
            "scc:dark_matter_é");
        ByteBuf buf = Unpooled.buffer();
        message.toBytes(buf);
        CradleActionMessage copy = new CradleActionMessage();
        copy.fromBytes(buf);
        assertEquals(12, copy.x());
        assertEquals(64, copy.y());
        assertEquals(-300, copy.z());
        assertEquals(CradleActions.ACTION_FILTER, copy.action());
        assertEquals(4, copy.arg());
        assertEquals("scc:dark_matter_é", copy.text());
        CradleActionMessage empty = new CradleActionMessage(1, 2, 3, CradleActions.ACTION_KEEP, 0, null);
        ByteBuf buf2 = Unpooled.buffer();
        empty.toBytes(buf2);
        CradleActionMessage copy2 = new CradleActionMessage();
        copy2.fromBytes(buf2);
        assertEquals("", copy2.text());
        assertEquals(CradleActions.ACTION_KEEP, copy2.action());
    }

    @Test
    void itemIdsAndLanguageResourcesLoadInBothLocales() {
        assertEquals("", CradleItems.id(null));
        assertNull(CradleItems.byId(null));
        assertNull(CradleItems.byId(""));
        CradleLang.register();
        assertTrue(
            cpw.mods.fml.common.registry.LanguageRegistry.instance()
                .getStringLocalization("scc.gui.cradle.title", "en_US")
                .contains("Stellar Cradle"));
        assertTrue(
            cpw.mods.fml.common.registry.LanguageRegistry.instance()
                .getStringLocalization("scc.gui.cradle.title", "pt_BR")
                .length() > 3);
        assertEquals("fallback", CradleText.tr("scc.missing.test.key", "fallback"));
        assertEquals("fallback: 7", CradleText.trf("scc.missing.test.key", "fallback: %s", "7"));
        assertNotNull(new ItemStack(ForgeMaterials.CHRONON).getItem());
    }
}
