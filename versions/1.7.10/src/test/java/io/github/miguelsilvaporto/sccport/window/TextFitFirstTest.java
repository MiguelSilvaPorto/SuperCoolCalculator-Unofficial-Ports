package io.github.miguelsilvaporto.sccport.window;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** The energy of the controller was shrunk until its digits could not be read; now a shorter text is taken. */
class TextFitFirstTest {

    private static final TextFit.Width SIX = text -> text.length() * 6;
    private static final String[] TEXTS = { "Controlador: 159.480 / 4.000.000 FE", "159.480 / 4.000.000 FE",
        "159K / 4M FE" };

    @Test
    void theLongestTextThatFitsUnshrunkIsTaken() {
        assertEquals(TEXTS[0], TextFit.firstFitting(TEXTS, TEXTS[0].length() * 6, SIX));
        assertEquals(TEXTS[1], TextFit.firstFitting(TEXTS, 148, SIX));
        assertEquals(TEXTS[2], TextFit.firstFitting(TEXTS, 100, SIX));
    }

    @Test
    void theShortestIsLeftWhenNoneFits() {
        assertEquals(TEXTS[2], TextFit.firstFitting(TEXTS, 10, SIX));
    }
}
