package io.github.miguelsilvaporto.sccport.tools;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class BlockDesignsTest {

    @Test
    void acceptsKnownOrEmptyDesigns() {
        assertTrue(BlockDesigns.validDesign(null));
        assertTrue(BlockDesigns.validDesign(""));
        assertTrue(BlockDesigns.validDesign("dark"));
        assertTrue(BlockDesigns.validDesign("royal_blue"));
        assertFalse(BlockDesigns.validDesign("no_such_design"));
    }
}
