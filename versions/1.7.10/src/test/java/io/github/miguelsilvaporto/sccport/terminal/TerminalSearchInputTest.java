package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TerminalSearchInputTest {

    @Test
    void typesBackspacesAndRespectsTheLimit() {
        TerminalSearchInput input = new TerminalSearchInput(5);
        assertTrue(input.typeChar('a'));
        assertTrue(input.typeChar('b'));
        assertTrue(input.typeChar('c'));
        assertTrue(input.backspace());
        assertEquals("ab", input.getText());
        assertFalse(input.typeChar('\n'));
        assertFalse(input.typeChar((char) 127));
        assertTrue(input.typeChar('d'));
        assertTrue(input.typeChar('e'));
        assertTrue(input.typeChar('f'));
        assertFalse(input.typeChar('g'));
        assertEquals("abdef", input.getText());
        assertTrue(input.backspace());
        assertEquals("abde", input.getText());
        assertTrue(input.clear());
        assertFalse(input.clear());
        assertEquals("", input.getText());
    }

    @Test
    void ctrlABackspaceAndPasteReplaceTheSelection() {
        TerminalSearchInput input = new TerminalSearchInput(64);
        input.setText("iron block");
        assertTrue(input.selectAll());
        assertTrue(input.hasSelection());
        assertEquals(0, input.getSelectionStart());
        assertEquals(10, input.getSelectionEnd());
        assertTrue(input.typeChar('g'));
        assertEquals("g", input.getText());
        assertFalse(input.hasSelection());

        input.setText("iron block");
        assertTrue(input.selectAll());
        assertTrue(input.paste("gold ingot"));
        assertEquals("gold ingot", input.getText());
        assertFalse(input.hasSelection());

        input.setText("iron block");
        assertTrue(input.deleteWordBack());
        assertEquals("iron ", input.getText());
        assertTrue(input.deleteWordBack());
        assertEquals("", input.getText());

        input.setText("one two  three");
        input.backspace();
        input.backspace();
        input.backspace();
        input.backspace();
        input.backspace();
        assertEquals("one two  ", input.getText());
        input.backspace();
        input.backspace();
        assertEquals("one two", input.getText());
        input.setText("alpha beta");
        assertTrue(input.selectAll());
        assertTrue(input.deleteWordBack());
        assertEquals("", input.getText());
    }

    @Test
    void pasteSanitizesControlCharactersAndTruncatesToTheFieldLimit() {
        TerminalSearchInput input = new TerminalSearchInput(8);
        assertFalse(input.paste(""));
        assertFalse(input.paste(null));
        assertTrue(input.paste("iron\nblock\t!"));
        assertEquals("iron blo", input.getText());
        assertTrue(input.clear());
        input.setText("hello");
        assertTrue(input.selectAll());
        assertFalse(input.paste(null));
        assertEquals("hello", input.getText());
        assertTrue(input.paste("xy"));
        assertEquals("xy", input.getText());
        input.setText("01234567");
        assertFalse(input.typeChar('x'));
        assertFalse(input.paste("abc"));
    }
}
