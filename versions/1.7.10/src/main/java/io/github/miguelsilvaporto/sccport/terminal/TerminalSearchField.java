/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Focus, hint, caret, key and search-history rules adapted from Super Cool Calculator 1.7.3 by
 * XxRonaldxX (MIT), file client/screen/SearchBox.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;

/**
 * Focus, hint, caret and key rules of the terminal search field, as in the original 1.7.3
 * SearchBox. The field starts unfocused; a click or typing focuses it, and the inventory key
 * closes the window while it has no focus.
 */
public final class TerminalSearchField {

    public enum Result {
        /** The key changed the search text. */
        CHANGED,
        /** The key was consumed without changing the search text. */
        HANDLED,
        /** The field has no focus and the key means closing the window (Escape or E). */
        CLOSE_WINDOW,
        /** The key does not belong to the search field. */
        UNHANDLED
    }

    // LWJGL keyboard key codes, kept here so the key rules can be tested without the game.
    public static final int KEY_ESCAPE = 1;
    public static final int KEY_BACK = 14;
    public static final int KEY_E = 18;
    public static final int KEY_RETURN = 28;
    public static final int KEY_A = 30;
    public static final int KEY_V = 47;
    public static final int KEY_UP = 200;
    public static final int KEY_DOWN = 208;
    public static final int KEY_DELETE = 211;

    public static final int HISTORY_MAX = 20;
    public static final long HISTORY_SETTLE_MILLIS = 1500L;

    private final TerminalSearchInput input;
    private final LongSupplier clock;
    private final List<String> history = new ArrayList<String>();
    private Runnable historyListener = new Runnable() {

        @Override
        public void run() {}
    };
    private boolean focused;
    private boolean historyEnabled;
    private int historyAt = -1;
    private String typed = "";
    private long changedAt;
    private boolean settled = true;
    private boolean recalling;

    public TerminalSearchField(int maxLength) {
        this(maxLength, new LongSupplier() {

            @Override
            public long getAsLong() {
                return System.currentTimeMillis();
            }
        });
    }

    public TerminalSearchField(int maxLength, LongSupplier clock) {
        if (clock == null) {
            throw new IllegalArgumentException("clock");
        }
        this.input = new TerminalSearchInput(maxLength);
        this.clock = clock;
    }

    public TerminalSearchInput getInput() {
        return input;
    }

    public String getText() {
        return input.getText();
    }

    public void setText(String text) {
        input.setText(text);
        if (!recalling) {
            noteTyping();
        }
    }

    /** Enables history recall and the settle timer, as {@code SearchBox.history()} in 1.7.3. */
    public void enableHistory() {
        historyEnabled = true;
    }

    public boolean isHistoryEnabled() {
        return historyEnabled;
    }

    public void setHistory(List<String> values) {
        history.clear();
        if (values == null) {
            return;
        }
        for (String value : values) {
            if (value == null) {
                continue;
            }
            String trimmed = value.trim();
            if (!trimmed.isEmpty() && !history.contains(trimmed)) {
                history.add(trimmed);
                if (history.size() >= HISTORY_MAX) {
                    break;
                }
            }
        }
    }

    public List<String> getHistory() {
        return new ArrayList<String>(history);
    }

    public void setHistoryListener(Runnable listener) {
        this.historyListener = listener == null ? new Runnable() {

            @Override
            public void run() {}
        } : listener;
    }

    public boolean isFocused() {
        return focused;
    }

    public void focus() {
        focused = true;
    }

    public void blur() {
        if (focused && !settled) {
            remember();
        }
        focused = false;
    }

    public void click() {
        focus();
    }

    public void clickOutside() {
        blur();
    }

    /** The grey hint is shown only while the field is empty and unfocused. */
    public boolean showsHint() {
        return !focused && input.getText()
            .isEmpty();
    }

    /** Only a focused field draws the bright accent border. */
    public boolean drawsAccentBorder() {
        return focused;
    }

    /** The caret blinks only while focused and without a selection. */
    public boolean showsCaret(long nowMillis) {
        return focused && !input.hasSelection() && (nowMillis / 500L) % 2L == 0L;
    }

    public boolean hasSelection() {
        return input.hasSelection();
    }

    public int getSelectionStart() {
        return input.getSelectionStart();
    }

    public int getSelectionEnd() {
        return input.getSelectionEnd();
    }

    public int getCaret() {
        return input.getCaret();
    }

    public boolean clear() {
        boolean changed = input.clear();
        if (changed) {
            noteTyping();
        }
        return changed;
    }

    private void noteTyping() {
        if (!historyEnabled || recalling) {
            return;
        }
        historyAt = -1;
        changedAt = clock.getAsLong();
        settled = false;
    }

    /**
     * Applies one key press to the field. When unfocused, Escape and the inventory key E close
     * the window; other printable keys focus the field and start typing.
     */
    public Result pressKey(int keyCode, char typedChar, boolean ctrlDown, String clipboard) {
        if (keyCode == KEY_ESCAPE) {
            if (focused) {
                blur();
                return Result.HANDLED;
            }
            return Result.CLOSE_WINDOW;
        }
        if (keyCode == KEY_UP || keyCode == KEY_DOWN) {
            if (historyEnabled && focused) {
                recall(keyCode == KEY_UP ? 1 : -1);
                return Result.HANDLED;
            }
            return Result.UNHANDLED;
        }
        if (keyCode == KEY_RETURN) {
            if (focused) {
                blur();
                return Result.HANDLED;
            }
            return Result.UNHANDLED;
        }
        if (ctrlDown) {
            if (keyCode == KEY_A) {
                focus();
                input.selectAll();
                return Result.HANDLED;
            }
            if (keyCode == KEY_V || typedChar == 22) {
                focus();
                boolean changed = input.paste(clipboard);
                if (changed) {
                    noteTyping();
                }
                return changed ? Result.CHANGED : Result.HANDLED;
            }
            if (keyCode == KEY_BACK) {
                focus();
                boolean changed = input.deleteWordBack();
                if (changed) {
                    noteTyping();
                }
                return changed ? Result.CHANGED : Result.HANDLED;
            }
            return Result.UNHANDLED;
        }
        if (keyCode == KEY_BACK) {
            focus();
            boolean changed = input.backspace();
            if (changed) {
                noteTyping();
            }
            return changed ? Result.CHANGED : Result.HANDLED;
        }
        if (keyCode == KEY_DELETE) {
            focus();
            boolean changed = input.delete();
            if (changed) {
                noteTyping();
            }
            return changed ? Result.CHANGED : Result.HANDLED;
        }
        if (typedChar >= 32 && typedChar != 127) {
            if (!focused && (keyCode == KEY_E || typedChar == 'e' || typedChar == 'E')) {
                return Result.CLOSE_WINDOW;
            }
            focus();
            boolean changed = input.typeChar(typedChar);
            if (changed) {
                noteTyping();
            }
            return changed ? Result.CHANGED : Result.HANDLED;
        }
        return Result.UNHANDLED;
    }

    private void recall(int direction) {
        if (history.isEmpty()) {
            return;
        }
        if (historyAt == -1) {
            remember();
            typed = getText();
        }
        int next = historyAt + direction;
        if (historyAt == -1 && direction > 0
            && next < history.size()
            && history.get(next)
                .equals(getText())) {
            next++;
        }
        if (next < history.size() && next >= -1) {
            historyAt = next;
            recalling = true;
            try {
                input.setText(next == -1 ? typed : history.get(next));
            } finally {
                recalling = false;
            }
            settled = true;
        }
    }

    /**
     * Stores the trimmed search text once, newest first, without doubles and up to 20 entries.
     * Returns whether the history changed.
     */
    public boolean remember() {
        if (!historyEnabled) {
            return false;
        }
        settled = true;
        String value = getText().trim();
        if (value.isEmpty()) {
            return false;
        }
        if (!history.isEmpty() && history.get(0)
            .equals(value)) {
            return false;
        }
        history.remove(value);
        history.add(0, value);
        while (history.size() > HISTORY_MAX) {
            history.remove(history.size() - 1);
        }
        historyListener.run();
        return true;
    }

    /** Remembers the text once 1500 ms passed without typing; returns whether it remembered. */
    public boolean settle(long nowMillis) {
        if (historyEnabled && !settled && nowMillis - changedAt >= HISTORY_SETTLE_MILLIS) {
            return remember();
        }
        return false;
    }
}
