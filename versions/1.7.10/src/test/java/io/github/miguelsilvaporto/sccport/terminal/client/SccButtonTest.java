package io.github.miguelsilvaporto.sccport.terminal.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SccButtonTest {

    @Test
    void wideGlyphButtonsShowTheirLabelLikeTheOriginal() {
        assertTrue(SccButton.showsLabelBesideGlyph("sort", "State", 110));
        assertTrue(SccButton.showsLabelBesideGlyph("funnel", "All", 120));
        assertFalse(SccButton.showsLabelBesideGlyph("funnel", "", 110));
        assertFalse(SccButton.showsLabelBesideGlyph("sort", "State", 14));
        assertFalse(SccButton.showsLabelBesideGlyph("sort", "State", 39));
        assertFalse(SccButton.showsLabelBesideGlyph(null, "State", 110));
    }
}
