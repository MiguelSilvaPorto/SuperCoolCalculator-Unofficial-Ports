package io.github.miguelsilvaporto.sccport.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LogicLibraryTest {

    @TempDir
    Path temp;

    private boolean oldPalette;
    private boolean oldInspector;
    private boolean oldAuto;

    @BeforeEach
    void setUp() {
        oldPalette = LogicLibrary.paletteOpen;
        oldInspector = LogicLibrary.inspectorOpen;
        oldAuto = LogicLibrary.inspectorAuto;
        LogicLibrary.setConfigDirectory(temp.toFile());
        LogicLibrary.paletteOpen = true;
        LogicLibrary.inspectorOpen = true;
        LogicLibrary.inspectorAuto = true;
        LogicLibrary.loadPrefs();
    }

    @AfterEach
    void tearDown() {
        LogicLibrary.setConfigDirectory(new File("config"));
        LogicLibrary.paletteOpen = oldPalette;
        LogicLibrary.inspectorOpen = oldInspector;
        LogicLibrary.inspectorAuto = oldAuto;
    }

    @Test
    void savesListsReadsAndDeletesPlansInsideTheConfigFolder() throws Exception {
        LogicPlan plan = LogicPlan.decode("SCCLOGIC1\nN 1 const 0 0 value=5\n");
        assertNotNull(plan);
        assertNull(LogicLibrary.save("My Plan!", "A neat description", plan));
        assertTrue(
            LogicLibrary.dir()
                .getCanonicalPath()
                .startsWith(
                    temp.toFile()
                        .getCanonicalPath()));
        assertTrue(new File(LogicLibrary.dir(), "My Plan_.txt").isFile());
        assertTrue(LogicLibrary.exists("My Plan!"));
        List<LogicLibrary.Entry> list = LogicLibrary.list();
        assertEquals(1, list.size());
        LogicLibrary.Entry entry = list.get(0);
        assertEquals("My Plan!", entry.name());
        assertEquals("A neat description", entry.description());
        assertEquals(1, entry.nodes());
        assertNull(entry.error());
        assertNotNull(entry.text());
        assertTrue(
            entry.text()
                .contains("N 1 const"));
        assertTrue(LogicLibrary.delete(entry));
        assertFalse(LogicLibrary.exists("My Plan!"));
        assertTrue(
            LogicLibrary.list()
                .isEmpty());
    }

    @Test
    void deletesAPlanWhenTheConfigFolderIsWrittenInAnotherWay() throws Exception {
        LogicLibrary.setConfigDirectory(new File(new File(temp.toFile(), "x"), ".." + File.separator + "config"));
        assertTrue(new File(temp.toFile(), "x").mkdirs());
        assertNull(LogicLibrary.save("Other way", "", LogicPlan.decode("SCCLOGIC1\nN 1 const 0 0 value=5\n")));
        assertEquals(
            1,
            LogicLibrary.list()
                .size());
        assertTrue(
            LogicLibrary.delete(
                LogicLibrary.list()
                    .get(0)));
        assertTrue(
            LogicLibrary.list()
                .isEmpty());
    }

    @Test
    void refusesPathTraversalAndInvalidDeletionTargets() throws Exception {
        LogicPlan plan = new LogicPlan();
        assertNull(LogicLibrary.save("../escape", "x", plan));
        File escaped = new File(temp.toFile(), "escape.txt");
        assertFalse(escaped.exists());
        assertEquals("plan", LogicLibrary.fileName("...."));
        assertEquals("a___b", LogicLibrary.fileName("a/../b"));
        assertFalse(
            LogicLibrary.fileName("../escape")
                .contains("/"));
        assertFalse(
            LogicLibrary.fileName("..\\escape")
                .contains("\\"));
        StringBuilder longName = new StringBuilder();
        for (int i = 0; i < 100; i++) {
            longName.append('a');
        }
        assertEquals(
            48,
            LogicLibrary.fileName(longName.toString())
                .length());
        assertFalse(LogicLibrary.delete(null));
        File outside = new File(temp.toFile(), "outside.txt");
        Files.write(outside.toPath(), "SCCLOGIC1\n".getBytes(StandardCharsets.UTF_8));
        // forging an Entry is not possible directly; reading outside returns read error
        LogicLibrary.Entry bad = LogicLibrary.read(outside);
        assertNotNull(bad.error());
        assertFalse(LogicLibrary.delete(bad));
        assertTrue(outside.isFile());
    }

    @Test
    void readsShareCodeFilesBrokenFilesAndSizeLimit() throws Exception {
        LogicPlan plan = new LogicPlan();
        new LogicPlan.Node(1, "note", 0, 0);
        plan.nodes.add(new LogicPlan.Node(1, "note", 0, 0));
        String code = LogicPlan.shareCode(plan.encode());
        File file = new File(LogicLibrary.dir(), "code.txt");
        Files.write(
            file.toPath(),
            ("# name: Share\n# description: Desc\n# nodes: 1\n" + code).getBytes(StandardCharsets.UTF_8));
        LogicLibrary.Entry entry = LogicLibrary.read(file);
        assertNull(entry.error());
        assertEquals("Share", entry.name());
        assertEquals("Desc", entry.description());
        assertEquals(1, entry.nodes());
        File broken = new File(LogicLibrary.dir(), "broken.txt");
        Files.write(broken.toPath(), "not a plan".getBytes(StandardCharsets.UTF_8));
        assertNotNull(
            LogicLibrary.read(broken)
                .error());
        File big = new File(LogicLibrary.dir(), "big.txt");
        Files.write(big.toPath(), new byte[196609]);
        assertEquals(
            "toolarge",
            LogicLibrary.read(big)
                .error());
        // only .txt files are listed
        Files.write(new File(LogicLibrary.dir(), "note.md").toPath(), "x".getBytes(StandardCharsets.UTF_8));
        List<LogicLibrary.Entry> list = LogicLibrary.list();
        assertFalse(
            list.stream()
                .anyMatch(
                    e -> e.file()
                        .getName()
                        .equals("note.md")));
    }

    @Test
    void preferencesRoundTrip() {
        LogicLibrary.paletteOpen = false;
        LogicLibrary.inspectorOpen = true;
        LogicLibrary.inspectorAuto = false;
        LogicLibrary.savePrefs();
        LogicLibrary.paletteOpen = true;
        LogicLibrary.inspectorOpen = false;
        LogicLibrary.inspectorAuto = true;
        LogicLibrary.loadPrefs();
        LogicLibrary.setConfigDirectory(temp.toFile());
        LogicLibrary.loadPrefs();
        assertFalse(LogicLibrary.paletteOpen);
        assertTrue(LogicLibrary.inspectorOpen);
        assertFalse(LogicLibrary.inspectorAuto);
        assertEquals("noname", LogicLibrary.save("", "x", new LogicPlan()));
    }
}
