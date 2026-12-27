package io.github.miguelsilvaporto.sccport.controller;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import net.minecraft.command.CommandBase;

import org.junit.jupiter.api.Test;

class CommandSuggestionsTest {

    @Test
    void tabCompletesWhatWasTyped() {
        String[] typed = { "pow" };
        assertEquals(
            Arrays.asList("power", "powerFactor"),
            CommandBase.getListOfStringsMatchingLastWord(typed, ControllerCommandLogic.suggestions(typed, true)));
        typed = new String[] { "power", "o" };
        assertEquals(
            Arrays.asList("on", "off"),
            CommandBase.getListOfStringsMatchingLastWord(typed, ControllerCommandLogic.suggestions(typed, true)));
    }

    @Test
    void playersWithoutRightsSeeOnlyTheirCommand() {
        assertArrayEquals(
            new String[] { "help", "network" },
            ControllerCommandLogic.suggestions(new String[] { "" }, false));
        assertEquals(0, ControllerCommandLogic.suggestions(new String[] { "power", "" }, false).length);
        assertFalse(
            ControllerCommandLogic.handle(new ControllerConfig(), new String[] { "list" }, false)
                .ok());
    }

    @Test
    void everySuggestedSettingWorksAndListShowsAll() {
        ControllerConfig config = new ControllerConfig();
        String all = ControllerCommandLogic.handle(config, new String[] { "list" }, true)
            .message();
        for (String word : ControllerCommandLogic.suggestions(new String[] { "" }, true)) {
            if (ControllerCommandLogic.isSetting(word)) {
                String[] status = { word, "status" };
                assertTrue(
                    ControllerCommandLogic.handle(config, status, true)
                        .ok());
                assertTrue(
                    all.contains(
                        ControllerCommandLogic.handle(config, status, true)
                            .message()));
            }
        }
    }
}
