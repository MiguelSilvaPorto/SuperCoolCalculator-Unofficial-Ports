package io.github.miguelsilvaporto.sccport.guide;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.InputStreamReader;
import java.util.Properties;

import org.junit.jupiter.api.Test;

class BlockTipsTest {

    @Test
    void allStepsOfABlockShareOneText() {
        assertEquals("scc.tip.block.item_storage", BlockTips.key("scc_vault:item_storage_red_dwarf"));
        assertEquals("scc.tip.block.huge_stellar_cradle", BlockTips.key("scc_cradle:huge_stellar_cradle"));
        assertNull(BlockTips.key("minecraft:stone"));
        assertNull(BlockTips.key(null));
    }

    @Test
    void onlyTheFirstSentenceOfALongText() {
        String text = "Mines a whole area. The drops go into the network, or into a chest.";
        assertEquals("Mines a whole area.", text.substring(0, BlockTips.firstSentence(text)));
        assertEquals(-1, BlockTips.firstSentence("Only one sentence is here."));
    }

    @Test
    void theCradlesAndTheirPartsAreExplained() throws Exception {
        for (String language : new String[] { "en_US", "pt_BR" }) {
            Properties texts = new Properties();
            try (InputStreamReader in = new InputStreamReader(
                BlockTipsTest.class.getResourceAsStream("/assets/scc_guide/lang/" + language + ".lang"),
                "UTF-8")) {
                texts.load(in);
            }
            for (String id : new String[] { "stellar_cradle", "big_stellar_cradle", "huge_stellar_cradle",
                "confinement_coil", "cradle_deck", "cradle_obelisk", "sky_harvester", "star_quarry", "item_storage",
                "calculation_crafter", "wireless_transmitter", "storage_terminal", "shift" }) {
                assertNotNull(texts.getProperty("scc.tip.block." + id), language + " " + id);
            }
        }
    }
}
