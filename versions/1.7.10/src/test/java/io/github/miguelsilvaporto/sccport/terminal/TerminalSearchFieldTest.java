package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TerminalSearchFieldTest {

    @Test
    void opensUnfocusedWithHintAndDarkBorderThenClickFocuses() {
        TerminalSearchField field = new TerminalSearchField(64);
        assertFalse(field.isFocused());
        assertTrue(field.showsHint());
        assertFalse(field.drawsAccentBorder());
        assertFalse(field.showsCaret(0L));

        field.click();
        assertTrue(field.isFocused());
        assertFalse(field.showsHint());
        assertTrue(field.drawsAccentBorder());
        assertTrue(field.showsCaret(0L));
        assertFalse(field.showsCaret(500L));

        field.clickOutside();
        assertFalse(field.isFocused());
        assertTrue(field.showsHint());
        assertFalse(field.drawsAccentBorder());
    }

    @Test
    void onlyAClickedFieldTakesLettersSoThatTheRecipeKeysStayFree() {
        TerminalSearchField field = new TerminalSearchField(64);
        assertEquals(
            TerminalSearchField.Result.CLOSE_WINDOW,
            field.pressKey(TerminalSearchField.KEY_E, 'e', false, ""));
        assertEquals("", field.getText());
        assertFalse(field.isFocused());

        assertEquals(TerminalSearchField.Result.UNHANDLED, field.pressKey(19, 'r', false, ""));
        assertEquals(
            TerminalSearchField.Result.UNHANDLED,
            field.pressKey(TerminalSearchField.KEY_BACK, '\b', false, ""));
        assertFalse(field.isFocused());
        assertEquals("", field.getText());

        field.click();
        assertEquals(TerminalSearchField.Result.CHANGED, field.pressKey(0, 'i', false, ""));
        assertTrue(field.isFocused());
        assertEquals("i", field.getText());
        assertTrue(field.drawsAccentBorder());
        assertTrue(field.showsCaret(0L));

        assertEquals(TerminalSearchField.Result.CHANGED, field.pressKey(TerminalSearchField.KEY_E, 'e', false, ""));
        assertEquals("ie", field.getText());
    }

    @Test
    void escapeBlursFocusedFieldAndClosesUnfocusedField() {
        TerminalSearchField field = new TerminalSearchField(64);
        assertEquals(
            TerminalSearchField.Result.CLOSE_WINDOW,
            field.pressKey(TerminalSearchField.KEY_ESCAPE, '\0', false, ""));
        field.click();
        assertEquals(
            TerminalSearchField.Result.HANDLED,
            field.pressKey(TerminalSearchField.KEY_ESCAPE, '\0', false, ""));
        assertFalse(field.isFocused());
        assertEquals(
            TerminalSearchField.Result.CLOSE_WINDOW,
            field.pressKey(TerminalSearchField.KEY_ESCAPE, '\0', false, ""));
    }

    @Test
    void ctrlShortcutsEditingAndReturnWorkLikeTheOriginalBox() {
        TerminalSearchField field = new TerminalSearchField(16);
        field.setText("iron block");
        field.click();
        assertEquals(TerminalSearchField.Result.HANDLED, field.pressKey(TerminalSearchField.KEY_A, '\1', true, ""));
        assertTrue(field.hasSelection());
        assertFalse(field.showsCaret(0L));
        assertEquals(TerminalSearchField.Result.CHANGED, field.pressKey(0, 'g', false, ""));
        assertEquals("g", field.getText());

        assertEquals(TerminalSearchField.Result.HANDLED, field.pressKey(TerminalSearchField.KEY_A, '\1', true, ""));
        assertEquals(
            TerminalSearchField.Result.CHANGED,
            field.pressKey(TerminalSearchField.KEY_V, (char) 22, true, "gold\nblock"));
        assertEquals("gold block", field.getText());
        assertEquals(
            TerminalSearchField.Result.CHANGED,
            field.pressKey(TerminalSearchField.KEY_BACK, (char) 8, true, ""));
        assertEquals("gold ", field.getText());
        assertEquals(TerminalSearchField.Result.CHANGED, field.pressKey(TerminalSearchField.KEY_BACK, '\b', false, ""));
        assertEquals("gold", field.getText());
        assertEquals(TerminalSearchField.Result.CHANGED, field.pressKey(0, 'x', false, ""));
        assertEquals("goldx", field.getText());
        assertEquals(
            TerminalSearchField.Result.HANDLED,
            field.pressKey(TerminalSearchField.KEY_RETURN, '\r', false, ""));
        assertFalse(field.isFocused());
    }
}
