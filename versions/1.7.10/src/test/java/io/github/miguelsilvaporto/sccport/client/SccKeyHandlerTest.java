package io.github.miguelsilvaporto.sccport.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.terminal.TerminalPreferences;

class SccKeyHandlerTest {

    @Test
    void toggleAnimationsFlipsPreference() {
        TerminalPreferences prefs = new TerminalPreferences();
        boolean before = prefs.isStarAnimations();
        boolean after = SccKeyHandler.toggleAnimations(prefs);
        assertEquals(!before, after);
        assertEquals(after, prefs.isStarAnimations());
        boolean afterAgain = SccKeyHandler.toggleAnimations(prefs);
        assertEquals(before, afterAgain);
        assertEquals(before, prefs.isStarAnimations());
    }

    @Test
    void toggleSoundsFlipsPreference() {
        TerminalPreferences prefs = new TerminalPreferences();
        boolean before = prefs.isSounds();
        boolean after = SccKeyHandler.toggleSounds(prefs);
        assertEquals(!before, after);
        assertEquals(after, prefs.isSounds());
        boolean afterAgain = SccKeyHandler.toggleSounds(prefs);
        assertEquals(before, afterAgain);
        assertEquals(before, prefs.isSounds());
    }

    @Test
    void toggleHandlesNull() {
        assertFalse(SccKeyHandler.toggleAnimations(null));
        assertFalse(SccKeyHandler.toggleSounds(null));
    }

}
