package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.terminal.client.TerminalBar;

class TerminalBarRadioTest {

    @Test
    void radioEntriesLiveInTheirOwnGroupButtonAfterThePinnedEntries() throws Exception {
        TerminalBar bar = new TerminalBar();
        List<TerminalBar.Entry> entries = new ArrayList<TerminalBar.Entry>();
        entries.add(TerminalBar.entry("sort", "sort", "Sorting", noop()));
        for (int i = 0; i < 10; i++) {
            entries.add(TerminalBar.entry("more" + i, "more", "More " + i, noop()));
        }
        entries.add(
            TerminalBar.entry("pick", "mouse", "Pick", noop())
                .radio());
        entries.add(
            TerminalBar.entry("pickorder", "mouse", "Pick order", noop())
                .radio());
        List<String> pinned = new ArrayList<String>();
        pinned.add("sort");
        bar.layout(entries, null, -13, 32, 228, 400, 300, noop(), pin(pinned));

        @SuppressWarnings("unchecked")
        java.util.Map<String, Object> buttons = (java.util.Map<String, Object>) field(bar, "buttonOf");
        assertEquals(-13, field(buttons.get("sort"), "x"));
        assertEquals(32, field(buttons.get("sort"), "y"));
        assertTrue(buttons.containsKey("radio"));
        assertTrue(buttons.containsKey("more"));
        assertEquals(47, field(buttons.get("radio"), "y"));
        assertEquals(62, field(buttons.get("more"), "y"));
        assertEquals(14, field(buttons.get("radio"), "width"));
        assertEquals(14, field(buttons.get("radio"), "height"));

        List<?> radio = (List<?>) field(bar, "radioMenu");
        List<?> more = (List<?>) field(bar, "moreMenu");
        assertEquals(2, radio.size());
        assertEquals("pick", field(radio.get(0), "id"));
        assertEquals("pickorder", field(radio.get(1), "id"));
        for (Object entry : more) {
            assertFalse("pick".equals(field(entry, "id")));
            assertFalse("pickorder".equals(field(entry, "id")));
        }
    }

    @Test
    void radioGroupDisappearsWhenAllOfThemArePinned() throws Exception {
        TerminalBar bar = new TerminalBar();
        List<TerminalBar.Entry> entries = new ArrayList<TerminalBar.Entry>();
        entries.add(TerminalBar.entry("sort", "sort", "Sorting", noop()));
        entries.add(
            TerminalBar.entry("pick", "mouse", "Pick", noop())
                .radio());
        entries.add(TerminalBar.entry("moreEntry", "more", "More", noop()));
        List<String> pinned = new ArrayList<String>();
        pinned.add("sort");
        pinned.add("pick");
        bar.layout(entries, null, -13, 32, 228, 400, 300, noop(), pin(pinned));

        @SuppressWarnings("unchecked")
        java.util.Map<String, Object> buttons = (java.util.Map<String, Object>) field(bar, "buttonOf");
        assertTrue(buttons.containsKey("pick"));
        assertFalse(buttons.containsKey("radio"));
        assertTrue(((List<?>) field(bar, "radioMenu")).isEmpty());
        assertTrue(((List<?>) field(bar, "moreMenu")).size() == 1);
    }

    @Test
    void radioGroupWithoutMoreEntriesStillAppears() throws Exception {
        TerminalBar bar = new TerminalBar();
        List<TerminalBar.Entry> entries = new ArrayList<TerminalBar.Entry>();
        entries.add(TerminalBar.entry("sort", "sort", "Sorting", noop()));
        entries.add(
            TerminalBar.entry("pick", "mouse", "Pick", noop())
                .radio());
        List<String> pinned = new ArrayList<String>();
        pinned.add("sort");
        bar.layout(entries, null, -13, 32, 228, 400, 300, noop(), pin(pinned));

        @SuppressWarnings("unchecked")
        java.util.Map<String, Object> buttons = (java.util.Map<String, Object>) field(bar, "buttonOf");
        assertEquals(47, field(buttons.get("radio"), "y"));
        assertNull(buttons.get("more"));
    }

    @Test
    void overlongRailMovesPinnedRadioEntriesIntoTheRadioGroup() throws Exception {
        TerminalBar bar = new TerminalBar();
        List<TerminalBar.Entry> entries = new ArrayList<TerminalBar.Entry>();
        entries.add(TerminalBar.entry("sort", "sort", "Sorting", noop()));
        entries.add(
            TerminalBar.entry("pick", "mouse", "Pick", noop())
                .radio());
        entries.add(TerminalBar.entry("other", "more", "Other", noop()));
        List<String> pinned = new ArrayList<String>();
        pinned.add("sort");
        pinned.add("pick");
        // Two slots: one pinned stays on the rail and both groups fit beside it.
        bar.layout(entries, null, -13, 32, 62, 400, 300, noop(), pin(pinned));
        @SuppressWarnings("unchecked")
        java.util.Map<String, Object> buttons = (java.util.Map<String, Object>) field(bar, "buttonOf");
        assertTrue(buttons.containsKey("sort"));
        assertTrue(buttons.containsKey("radio"));
        assertTrue(buttons.containsKey("more"));
        assertFalse(buttons.containsKey("pick"));
        List<?> radio = (List<?>) field(bar, "radioMenu");
        assertEquals(1, radio.size());
        assertEquals("pick", field(radio.get(0), "id"));
        assertEquals(1, ((List<?>) field(bar, "moreMenu")).size());
        java.util.Set<?> overflow = (java.util.Set<?>) field(bar, "overflow");
        assertTrue(overflow.contains("pick"));
    }

    @Test
    void radioEntryMarkerIsRecordedOnTheEntry() throws Exception {
        TerminalBar.Entry entry = TerminalBar.entry("pick", "mouse", "Pick", noop());
        assertFalse((Boolean) field(entry, "radio"));
        assertEquals(entry, entry.radio());
        assertTrue((Boolean) field(entry, "radio"));
    }

    private static Runnable noop() {
        return new Runnable() {

            @Override
            public void run() {}
        };
    }

    private static TerminalBar.PinHandler pin(final List<String> pinned) {
        return new TerminalBar.PinHandler() {

            @Override
            public List<String> pinnedIds() {
                return pinned;
            }

            @Override
            public void togglePinned(String id) {}
        };
    }

    private static Object field(Object target, String name) throws Exception {
        Field field = target.getClass()
            .getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target);
    }
}
