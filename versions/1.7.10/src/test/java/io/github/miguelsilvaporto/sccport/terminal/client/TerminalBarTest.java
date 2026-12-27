package io.github.miguelsilvaporto.sccport.terminal.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.terminal.TerminalPreferences;

class TerminalBarTest {

    @Test
    void defaultRailLeavesTheUnimplementedPlacesFreeAndKeepsOriginalPositions() throws Exception {
        TerminalBar bar = new TerminalBar();
        List<TerminalBar.Entry> entries = entries();
        final List<String> pinned = new ArrayList<String>(TerminalPreferences.defaultPinnedBar());
        layout(bar, entries, pinned);

        Map<String, Object> buttons = buttons(bar);
        assertBounds(buttons.get("sort"), -13, 32, 14, 14);
        assertBounds(buttons.get("category"), -13, 47, 14, 14);
        assertBounds(buttons.get("jeisync"), -13, 92, 14, 14);
        assertBounds(buttons.get("more"), -13, 122, 14, 14);
        assertFalse(buttons.containsKey("craftable"));
        assertFalse(buttons.containsKey("available"));
        assertFalse(buttons.containsKey("jobs"));
        assertFalse(buttons.containsKey("remember"));

        List<?> more = (List<?>) field(bar, "moreMenu");
        assertEquals(2, more.size());
        assertEquals("remember", field(more.get(0), "id"));
        assertEquals("fade", field(more.get(1), "id"));
    }

    @Test
    void overflowPinnedEntriesMoveIntoMoreWithTheAccentMark() throws Exception {
        TerminalBar bar = new TerminalBar();
        List<String> pinned = new ArrayList<String>(TerminalPreferences.defaultPinnedBar());
        pinned.add("remember");
        pinned.add("fade");
        layout(bar, entries(), pinned, 6);

        Map<String, Object> buttons = buttons(bar);
        assertEquals(14, field(buttons.get("sort"), "height"));
        assertTrue(buttons.containsKey("more"));
        List<?> more = (List<?>) field(bar, "moreMenu");
        assertEquals(4, more.size());
        Set<?> overflow = (Set<?>) field(bar, "overflow");
        assertTrue(overflow.contains("remember"));
        assertTrue(overflow.contains("fade"));
    }

    @Test
    void pinningRememberAddsItAfterTheFreePlacesAndHidesTheEmptyMoreButton() throws Exception {
        TerminalBar bar = new TerminalBar();
        List<String> pinned = new ArrayList<String>(TerminalPreferences.defaultPinnedBar());
        pinned.add("remember");
        pinned.add("fade");
        layout(bar, entries(), pinned);

        Map<String, Object> buttons = buttons(bar);
        assertBounds(buttons.get("sort"), -13, 32, 14, 14);
        assertBounds(buttons.get("category"), -13, 47, 14, 14);
        assertBounds(buttons.get("jeisync"), -13, 92, 14, 14);
        assertBounds(buttons.get("remember"), -13, 122, 14, 14);
        assertNull(buttons.get("more"));
        assertTrue(((List<?>) field(bar, "moreMenu")).isEmpty());
    }

    private static void layout(TerminalBar bar, List<TerminalBar.Entry> entries, final List<String> pinned) {
        layout(bar, entries, pinned, 228);
    }

    private static void layout(TerminalBar bar, List<TerminalBar.Entry> entries, final List<String> pinned,
        int bottomY) {
        bar.layout(entries, null, -13, 32, bottomY, 400, 300, new Runnable() {

            @Override
            public void run() {}
        }, new TerminalBar.PinHandler() {

            @Override
            public List<String> pinnedIds() {
                return pinned;
            }

            @Override
            public void togglePinned(String id) {}
        });
    }

    private static List<TerminalBar.Entry> entries() {
        List<TerminalBar.Entry> entries = new ArrayList<TerminalBar.Entry>();
        Runnable noop = new Runnable() {

            @Override
            public void run() {}
        };
        entries.add(TerminalBar.entry("sort", "sort", "Sorting", noop));
        entries.add(TerminalBar.entry("category", "category", "Categories", noop));
        entries.add(TerminalBar.reserved("craftable"));
        entries.add(TerminalBar.reserved("available"));
        entries.add(TerminalBar.entry("jeisync", "search", "Search sync", noop));
        entries.add(TerminalBar.entry("remember", "pin", "Remember search", noop));
        entries.add(TerminalBar.entry("fade", "fade", "Windows fade in", noop));
        entries.add(TerminalBar.reserved("jobs"));
        return entries;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> buttons(TerminalBar bar) throws Exception {
        return (Map<String, Object>) field(bar, "buttonOf");
    }

    private static Object field(Object target, String name) throws Exception {
        Field field = target.getClass()
            .getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target);
    }

    private static void assertBounds(Object button, int x, int y, int width, int height) throws Exception {
        assertNotNull(button);
        assertEquals(x, field(button, "x"));
        assertEquals(y, field(button, "y"));
        assertEquals(width, field(button, "width"));
        assertEquals(height, field(button, "height"));
    }
}
