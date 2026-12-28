package io.github.miguelsilvaporto.sccport.client;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SccGuiGlyphTest {

    @Test
    void minusGlyphIsAThinLineAndNotASolidBox() {
        String[] rows = SccGui.glyphArt("minus");
        assertNotNull(rows, "minus glyph missing");
        int filledRows = 0;
        int widest = 0;
        for (String row : rows) {
            if (row.indexOf('#') >= 0) {
                filledRows++;
                int from = row.indexOf('#');
                int to = row.lastIndexOf('#');
                widest = Math.max(widest, to - from + 1);
            }
        }
        assertTrue(filledRows > 0 && filledRows <= 2, "minus is a box: " + filledRows + " filled rows");
        assertTrue(widest >= 4, "minus line too short: " + widest);
    }
}
