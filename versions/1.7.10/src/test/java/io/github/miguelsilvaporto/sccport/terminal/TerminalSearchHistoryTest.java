package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;

class TerminalSearchHistoryTest {

    private static final class ChangingClock implements java.util.function.LongSupplier {

        private final AtomicLong now = new AtomicLong();

        @Override
        public long getAsLong() {
            return now.get();
        }

        void set(long value) {
            now.set(value);
        }
    }

    private static TerminalSearchField field(ChangingClock clock, final int[] saves) {
        TerminalSearchField field = new TerminalSearchField(64, clock);
        field.setHistoryListener(new Runnable() {

            @Override
            public void run() {
                saves[0]++;
            }
        });
        return field;
    }

    @Test
    void upAndDownWalkHistoryAndRestoreTypedText() {
        ChangingClock clock = new ChangingClock();
        int[] saves = new int[1];
        TerminalSearchField field = field(clock, saves);
        field.enableHistory();
        field.setHistory(Arrays.asList("iron", "gold"));
        field.click();

        assertEquals(TerminalSearchField.Result.HANDLED, field.pressKey(TerminalSearchField.KEY_UP, '\0', false, ""));
        assertEquals("iron", field.getText());
        assertEquals(TerminalSearchField.Result.HANDLED, field.pressKey(TerminalSearchField.KEY_UP, '\0', false, ""));
        assertEquals("gold", field.getText());
        assertEquals(TerminalSearchField.Result.HANDLED, field.pressKey(TerminalSearchField.KEY_UP, '\0', false, ""));
        assertEquals("gold", field.getText(), "older than the oldest entry stays there");
        assertEquals(TerminalSearchField.Result.HANDLED, field.pressKey(TerminalSearchField.KEY_DOWN, '\0', false, ""));
        assertEquals("iron", field.getText());
        assertEquals(TerminalSearchField.Result.HANDLED, field.pressKey(TerminalSearchField.KEY_DOWN, '\0', false, ""));
        assertEquals("", field.getText(), "down returns to what was typed");
        assertEquals(TerminalSearchField.Result.HANDLED, field.pressKey(TerminalSearchField.KEY_DOWN, '\0', false, ""));
        assertEquals("", field.getText());
    }

    @Test
    void recallRemembersTypedTextFirstAndSkipsTheSameEntry() {
        ChangingClock clock = new ChangingClock();
        int[] saves = new int[1];
        TerminalSearchField field = field(clock, saves);
        field.enableHistory();
        field.setHistory(Arrays.asList("iron", "gold"));
        field.click();
        field.setText("copper");

        assertEquals(TerminalSearchField.Result.HANDLED, field.pressKey(TerminalSearchField.KEY_UP, '\0', false, ""));
        assertEquals(
            Arrays.asList("copper", "iron", "gold"),
            field.getHistory(),
            "starting to browse remembers the typed text and skips it");
        assertEquals("iron", field.getText());
        assertEquals(1, saves[0]);

        assertEquals(TerminalSearchField.Result.HANDLED, field.pressKey(TerminalSearchField.KEY_DOWN, '\0', false, ""));
        assertEquals("copper", field.getText());
        assertEquals(TerminalSearchField.Result.HANDLED, field.pressKey(TerminalSearchField.KEY_DOWN, '\0', false, ""));
        assertEquals("copper", field.getText(), "restored typed text stays");
    }

    @Test
    void settleWaits1500MsAndRemembersTrimmedWithoutDoublesOrOver20() {
        ChangingClock clock = new ChangingClock();
        int[] saves = new int[1];
        TerminalSearchField field = field(clock, saves);
        field.enableHistory();
        field.click();

        clock.set(1000L);
        field.setText("  iron  ");
        clock.set(2499L);
        assertFalse(field.settle(2499L));
        assertTrue(
            field.getHistory()
                .isEmpty());
        clock.set(2500L);
        assertTrue(field.settle(2500L));
        assertEquals(Arrays.asList("iron"), field.getHistory());
        assertEquals(1, saves[0]);
        assertFalse(field.settle(3000L));

        clock.set(3000L);
        field.setText(" gold ");
        clock.set(4499L);
        assertFalse(field.settle(4499L));
        clock.set(4500L);
        assertTrue(field.settle(4500L));
        assertEquals(Arrays.asList("gold", "iron"), field.getHistory());

        clock.set(5000L);
        field.setText("iron");
        assertTrue(field.remember());
        assertEquals(Arrays.asList("iron", "gold"), field.getHistory());
        assertFalse(field.remember(), "no doubles at the front");
        assertEquals(Arrays.asList("iron", "gold"), field.getHistory());

        clock.set(6000L);
        field.setText("   ");
        assertFalse(field.remember());
        assertEquals(Arrays.asList("iron", "gold"), field.getHistory());

        for (int i = 0; i < 25; i++) {
            field.setText("search " + i);
            field.remember();
        }
        List<String> history = field.getHistory();
        assertEquals(TerminalSearchField.HISTORY_MAX, history.size());
        assertEquals("search 24", history.get(0));
        assertEquals("search 5", history.get(19));
    }

    @Test
    void blurReturnEscapeAndClosingRememberBeforeTheTimer() {
        ChangingClock clock = new ChangingClock();
        int[] saves = new int[1];
        TerminalSearchField field = field(clock, saves);
        field.enableHistory();
        field.click();
        clock.set(100L);
        field.setText("a");
        clock.set(200L);
        assertEquals(
            TerminalSearchField.Result.HANDLED,
            field.pressKey(TerminalSearchField.KEY_RETURN, '\r', false, ""));
        assertFalse(field.isFocused());
        assertEquals(Arrays.asList("a"), field.getHistory());

        clock.set(300L);
        field.click();
        assertEquals(
            TerminalSearchField.Result.CHANGED,
            field.pressKey(0, 'b', false, ""),
            "typing goes on after a click on the field");
        assertEquals("ab", field.getText());
        assertTrue(field.isFocused());
        clock.set(400L);
        field.clickOutside();
        assertFalse(field.isFocused());
        assertEquals(Arrays.asList("ab", "a"), field.getHistory());

        clock.set(500L);
        field.click();
        field.setText("c");
        assertEquals(
            TerminalSearchField.Result.HANDLED,
            field.pressKey(TerminalSearchField.KEY_ESCAPE, '\0', false, ""));
        assertEquals(Arrays.asList("c", "ab", "a"), field.getHistory());

        field.click();
        clock.set(600L);
        field.setText("d");
        assertFalse(field.settle(2099L));
        clock.set(2100L);
        assertTrue(field.settle(2100L));
        assertEquals(Arrays.asList("d", "c", "ab", "a"), field.getHistory());
        assertEquals(4, saves[0]);

        field.setText("closed");
        assertTrue(field.remember());
        assertEquals(
            "closed",
            field.getHistory()
                .get(0));
    }

    @Test
    void recallKeysOnlyApplyWhileHistoryIsEnabledAndFocused() {
        ChangingClock clock = new ChangingClock();
        int[] saves = new int[1];
        TerminalSearchField field = field(clock, saves);
        field.setHistory(Arrays.asList("iron"));
        field.click();
        assertEquals(TerminalSearchField.Result.UNHANDLED, field.pressKey(TerminalSearchField.KEY_UP, '\0', false, ""));
        assertEquals("", field.getText());

        field.enableHistory();
        field.pressKey(TerminalSearchField.KEY_ESCAPE, '\0', false, "");
        assertEquals(TerminalSearchField.Result.UNHANDLED, field.pressKey(TerminalSearchField.KEY_UP, '\0', false, ""));
        assertEquals("", field.getText());

        field.click();
        assertEquals(TerminalSearchField.Result.HANDLED, field.pressKey(TerminalSearchField.KEY_UP, '\0', false, ""));
        assertEquals("iron", field.getText());
    }

    @Test
    void historyIsRememberedOnlyWhenEnabled() {
        ChangingClock clock = new ChangingClock();
        TerminalSearchField field = new TerminalSearchField(64, clock);
        field.click();
        field.setText("iron");
        assertFalse(field.remember());
        assertTrue(
            field.getHistory()
                .isEmpty());
        assertEquals(TerminalSearchField.Result.UNHANDLED, field.pressKey(TerminalSearchField.KEY_UP, '\0', false, ""));
    }

    @Test
    void historyFromPreferencesKeepsOrderWithoutDoublesAndLimit() {
        List<String> values = new ArrayList<String>();
        values.add(null);
        values.add("  ");
        values.add(" one ");
        values.add("two");
        values.add("one");
        for (int i = 0; i < 30; i++) {
            values.add("n" + i);
        }
        TerminalSearchField field = new TerminalSearchField(64);
        field.setHistory(values);
        List<String> history = field.getHistory();
        assertEquals(TerminalSearchField.HISTORY_MAX, history.size());
        assertEquals("one", history.get(0));
        assertEquals("two", history.get(1));
        assertEquals("n17", history.get(19));
    }
}
