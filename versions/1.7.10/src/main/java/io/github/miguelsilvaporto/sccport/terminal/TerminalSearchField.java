/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Focus, hint, caret and key rules adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file client/screen/SearchBox.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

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

    // LWJGL Keyboard key codes, kept here so the key rules can be tested without the game.
    public static final int KEY_ESCAPE = 1;
    public static final int KEY_BACK = 14;
    public static final int KEY_E = 18;
    public static final int KEY_RETURN = 28;
    public static final int KEY_A = 30;
    public static final int KEY_DELETE = 211;
    public static final int KEY_V = 47;

    private final TerminalSearchInput input;
    private boolean focused;

    public TerminalSearchField(int maxLength) {
        this.input = new TerminalSearchInput(maxLength);
    }

    public TerminalSearchInput getInput() {
        return input;
    }

    public String getText() {
        return input.getText();
    }

    public void setText(String text) {
        input.setText(text);
    }

    public boolean isFocused() {
        return focused;
    }

    public void focus() {
        focused = true;
    }

    public void blur() {
        focused = false;
    }

    public void click() {
        focused = true;
    }

    public void clickOutside() {
        focused = false;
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

    public boolean clear() {
        boolean changed = input.clear();
        return changed;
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
                return input.paste(clipboard) ? Result.CHANGED : Result.HANDLED;
            }
            if (keyCode == KEY_BACK) {
                focus();
                return input.deleteWordBack() ? Result.CHANGED : Result.HANDLED;
            }
            return Result.UNHANDLED;
        }
        if (keyCode == KEY_BACK) {
            focus();
            return input.backspace() ? Result.CHANGED : Result.HANDLED;
        }
        if (keyCode == KEY_DELETE) {
            focus();
            return input.delete() ? Result.CHANGED : Result.HANDLED;
        }
        if (typedChar >= 32 && typedChar != 127) {
            if (!focused && (keyCode == KEY_E || typedChar == 'e' || typedChar == 'E')) {
                return Result.CLOSE_WINDOW;
            }
            focus();
            return input.typeChar(typedChar) ? Result.CHANGED : Result.HANDLED;
        }
        return Result.UNHANDLED;
    }
}
