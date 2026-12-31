package io.github.miguelsilvaporto.sccport.calculator.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.lwjgl.input.Keyboard;

import io.github.miguelsilvaporto.sccport.client.gear.ModuleHud;
import io.github.miguelsilvaporto.sccport.guide.client.GuideKeys;
import io.github.miguelsilvaporto.sccport.tools.ToolsClientKeys;

/** Defaults of the calculator key bindings do not fight the other SCC keys or common pack keys. */
class CalculatorKeysTest {

    @Test
    void calculatorOpensOnApostropheAndSearchStartsUnbound() {
        assertEquals(Keyboard.KEY_APOSTROPHE, CalculatorKeys.openKeyCode());
        assertEquals(Keyboard.KEY_NONE, CalculatorKeys.searchKeyCode());
        assertTrue(CalculatorKeys.openBound());
        assertFalse(CalculatorKeys.searchBound());
        assertNotEquals(ToolsClientKeys.POCKET.getKeyCode(), CalculatorKeys.openKeyCode());
        assertNotEquals(GuideKeys.OPEN.getKeyCode(), CalculatorKeys.openKeyCode());
        assertNotEquals(ModuleHud.MODULE_MENU.getKeyCode(), CalculatorKeys.openKeyCode());
    }
}
