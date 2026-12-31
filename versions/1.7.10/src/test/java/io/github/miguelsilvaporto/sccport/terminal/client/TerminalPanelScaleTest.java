package io.github.miguelsilvaporto.sccport.terminal.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class TerminalPanelScaleTest {

    @Test
    void childPanelsKeepThePlayersScaleLikeTheOriginalPanels() {
        assertEquals(0, TerminalPanelScreen.wantedGuiScaleFor(854, 480, 380, 280, 2));
        assertEquals(0, TerminalPanelScreen.wantedGuiScaleFor(1280, 720, 380, 280, 3));
        assertEquals(0, TerminalPanelScreen.wantedGuiScaleFor(1920, 1080, 500, 400, 4));
        assertEquals(0, TerminalPanelScreen.wantedGuiScaleFor(854, 480, 380, 280, 1));
    }
}
