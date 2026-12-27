package io.github.miguelsilvaporto.sccport.terminal;

/** Single-line search field model with selection and the clipboard key behaviour. */
public final class TerminalSearchInput {

    private final int maxLength;
    private String text = "";
    private int selectionStart;
    private int selectionEnd;

    public TerminalSearchInput(int maxLength) {
        this.maxLength = Math.max(0, maxLength);
    }

    public String getText() {
        return text;
    }

    public int getSelectionStart() {
        return selectionStart;
    }

    public int getSelectionEnd() {
        return selectionEnd;
    }

    public boolean hasSelection() {
        return selectionEnd > selectionStart;
    }

    /** Returns the caret position at the end of the current text or selection. */
    public int getCaret() {
        return selectionEnd;
    }

    public void setText(String value) {
        text = sanitize(value, maxLength);
        clearSelection();
    }

    public boolean typeChar(char value) {
        if (value < 32 || value == 127) {
            return false;
        }
        return insert(String.valueOf(value));
    }

    public boolean paste(String clipboard) {
        if (clipboard == null || clipboard.isEmpty()) {
            return false;
        }
        return insert(sanitize(clipboard, maxLength));
    }

    public boolean backspace() {
        if (hasSelection()) {
            return replaceSelection("");
        }
        if (text.isEmpty()) {
            return false;
        }
        text = text.substring(0, text.length() - 1);
        clearSelection();
        return true;
    }

    public boolean delete() {
        if (hasSelection()) {
            return replaceSelection("");
        }
        return false;
    }

    public boolean deleteWordBack() {
        if (hasSelection()) {
            return replaceSelection("");
        }
        if (text.isEmpty()) {
            return false;
        }
        int start = text.length();
        while (start > 0 && Character.isWhitespace(text.charAt(start - 1))) {
            start--;
        }
        while (start > 0 && !Character.isWhitespace(text.charAt(start - 1))) {
            start--;
        }
        if (start == text.length()) {
            return false;
        }
        text = text.substring(0, start);
        clearSelection();
        return true;
    }

    public boolean selectAll() {
        if (text.isEmpty()) {
            clearSelection();
            return false;
        }
        selectionStart = 0;
        selectionEnd = text.length();
        return true;
    }

    public boolean clear() {
        if (text.isEmpty()) {
            clearSelection();
            return false;
        }
        text = "";
        clearSelection();
        return true;
    }

    private boolean insert(String addition) {
        if (addition == null || addition.isEmpty()) {
            return false;
        }
        if (!hasSelection() && text.length() >= maxLength) {
            return false;
        }
        return replaceSelection(addition);
    }

    private boolean replaceSelection(String replacement) {
        int start = selectionStart;
        int end = selectionEnd;
        if (!hasSelection()) {
            start = text.length();
            end = start;
        }
        String before = text.substring(0, start);
        String after = text.substring(end);
        int room = maxLength - before.length() - after.length();
        if (room < 0) {
            room = 0;
        }
        String added = replacement.length() > room ? replacement.substring(0, room) : replacement;
        String next = before + added + after;
        if (next.equals(text) && !hasSelection()) {
            return false;
        }
        text = next;
        clearSelection();
        return true;
    }

    private void clearSelection() {
        selectionStart = text.length();
        selectionEnd = text.length();
    }

    public static String sanitize(String value, int maxLength) {
        if (value == null || value.isEmpty() || maxLength <= 0) {
            return "";
        }
        StringBuilder builder = new StringBuilder(Math.min(value.length(), maxLength));
        for (int i = 0; i < value.length() && builder.length() < maxLength; i++) {
            char c = value.charAt(i);
            if (c == '\n' || c == '\r' || c == '\t') {
                builder.append(' ');
            } else if (c >= 32 && c != 127) {
                builder.append(c);
            }
        }
        return builder.toString();
    }
}
