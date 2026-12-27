package io.github.miguelsilvaporto.sccport.guide;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

/**
 * Checks the generated manual against every chapter link, icon, heading and translation key.
 * The texts are loaded from the real resource files so a missing or English-only guide string
 * fails here even though most guide keys are built from chapter/part suffixes at runtime.
 */
class GuideContentTest {

    private static final Pattern CELL_KEY = Pattern.compile("^[A-Za-z0-9_]+\\.[A-Za-z0-9_.-]+$");

    @Test
    void chaptersAreUniqueNonEmptyAndEveryLinkResolves() {
        List<Guide.Chapter> chapters = Guide.chapters();
        assertTrue(chapters.size() >= 20, "expected the full manual, got " + chapters.size());
        Set<String> ids = new HashSet<String>();
        for (Guide.Chapter chapter : chapters) {
            assertNotNull(chapter.id(), "chapter id");
            assertFalse(
                chapter.id()
                    .isEmpty(),
                "empty chapter id");
            assertTrue(ids.add(chapter.id()), "duplicate chapter " + chapter.id());
            assertEquals(chapter, Guide.chapter(chapter.id()));
            assertEquals(ids.size() - 1, Guide.chapterIndex(chapter.id()));
            assertNotNull(chapter.icon(), chapter.id() + " icon");
            assertNotNull(
                chapter.icon()
                    .getItem(),
                chapter.id() + " icon item");
            assertFalse(
                chapter.parts()
                    .isEmpty(),
                chapter.id() + " has no parts");
            Set<String> heads = new HashSet<String>();
            for (Guide.Part part : chapter.parts()) {
                if (part.kind() == Guide.Kind.LINK) {
                    assertTrue(
                        ids.contains(part.key()) || chapterLinksToExisting(part.key()),
                        chapter.id() + " links to missing chapter " + part.key());
                    assertTrue(Guide.chapterIndex(part.key()) >= 0, "link target " + part.key());
                }
                if (part.kind() == Guide.Kind.HEAD) {
                    String suffix = suffix(part.key());
                    assertTrue(heads.add(suffix), chapter.id() + " duplicate head " + suffix);
                    assertTrue(Guide.hasHead(chapter.id(), suffix), chapter.id() + " head lookup " + suffix);
                }
                if (part.kind() == Guide.Kind.ITEM || part.kind() == Guide.Kind.RECIPE) {
                    assertNotNull(part.icon(), chapter.id() + " icon part");
                    assertNotNull(
                        part.icon()
                            .getItem(),
                        chapter.id() + " icon item part");
                }
                if (part.kind() == Guide.Kind.IMAGE) {
                    assertTrue(
                        GuideContentTest.class.getResource("/assets/scc_unofficial/" + part.key()) != null,
                        "missing image asset " + part.key());
                    assertTrue(part.imageWidth() > 0 && part.imageHeight() > 0, "image size");
                }
            }
            for (String head : Guide.headNames(chapter.id())) {
                assertTrue(Guide.hasHead(chapter.id(), head), chapter.id() + "/" + head);
            }
            assertFalse(Guide.matchesHead("scc.guide.tools.wrench", ""), "empty head must not match");
        }
        assertEquals(
            ids.size(),
            Guide.chapterIds()
                .size());
        assertFalse(Guide.hasHead("no_such_chapter", "x"));
    }

    private static boolean chapterLinksToExisting(String id) {
        return Guide.chapter(id) != null;
    }

    @Test
    void everyRuntimeGuideKeyExistsInBothLanguagesAndCellsAreWellFormed() throws IOException {
        Map<String, String> en = loadAllTexts("en_US");
        Map<String, String> pt = loadAllTexts("pt_BR");
        assertFalse(en.isEmpty());
        assertFalse(pt.isEmpty());

        require(en, pt, Guide.TITLE_KEY);
        require(en, pt, Guide.PREV_KEY);
        require(en, pt, Guide.NEXT_KEY);
        require(en, pt, "scc.guide.search.hint");
        require(en, pt, "scc.guide.search.none");
        require(en, pt, "scc.guide.item.tip");
        require(en, pt, "scc.guide.item.open_hint");
        require(en, pt, "scc.guide.item.recipe_hint");
        require(en, pt, "scc.guide.item.usage_hint");
        require(en, pt, "item.guide.name");
        require(en, pt, "key.scc.guide");

        for (Guide.Chapter chapter : Guide.chapters()) {
            require(en, pt, "scc.guide.chapter." + chapter.id());
            for (Guide.Part part : chapter.parts()) {
                switch (part.kind()) {
                    case HEAD:
                    case TEXT:
                    case BULLET:
                    case NOTE:
                        assertFalse(
                            part.key()
                                .isEmpty(),
                            "empty text key in " + chapter.id());
                        require(en, pt, part.key());
                        break;
                    case LINK:
                        require(en, pt, "scc.guide.chapter." + part.key());
                        break;
                    case HEADROW:
                    case ROW:
                        for (String cell : part.cells()) {
                            validateCell(en, pt, cell, chapter.id());
                        }
                        break;
                    case ITEM:
                        assertEquals("", part.key(), "ITEM descriptions are rendered from the item name");
                        break;
                    case RECIPE:
                    case GAP:
                    case IMAGE:
                        break;
                    default:
                        break;
                }
            }
        }
    }

    private static void validateCell(Map<String, String> en, Map<String, String> pt, String cell, String chapter) {
        assertNotNull(cell, "null cell in " + chapter);
        assertFalse(cell.isEmpty(), "empty cell in " + chapter);
        if (CELL_KEY.matcher(cell)
            .matches()
            && (cell.startsWith("scc.") || cell.startsWith("item.")
                || cell.startsWith("tile.")
                || cell.startsWith("container."))) {
            require(en, pt, cell);
        }
    }

    @Test
    void indexCoversChaptersAndPointsAtRealHeads() {
        GuideIndex.invalidate();
        GuideIndex.Location itemGuide = GuideIndex.location(new ItemStack(GuideMod.ITEM_GUIDE));
        assertNotNull(itemGuide, "Guide item must be indexed");
        assertEquals("tools", itemGuide.chapterId());
        assertEquals("guide", itemGuide.head());
        assertTrue(Guide.hasHead(itemGuide.chapterId(), itemGuide.head()));
        Map<Item, GuideIndex.Location> all = GuideIndex.all();
        assertFalse(all.isEmpty(), "GuideIndex must contain items");
        for (Map.Entry<Item, GuideIndex.Location> entry : all.entrySet()) {
            assertNotNull(entry.getKey());
            GuideIndex.Location location = entry.getValue();
            assertNotNull(Guide.chapter(location.chapterId()), "index chapter " + location);
            if (!location.head()
                .isEmpty()) {
                assertTrue(Guide.hasHead(location.chapterId(), location.head()), "index head " + location);
            }
        }
    }

    private static void require(Map<String, String> en, Map<String, String> pt, String key) {
        assertTrue(en.containsKey(key), "missing en_US key " + key);
        assertTrue(pt.containsKey(key), "missing pt_BR key " + key);
        assertFalse(
            en.get(key)
                .trim()
                .isEmpty(),
            "empty en_US text " + key);
        assertFalse(
            pt.get(key)
                .trim()
                .isEmpty(),
            "empty pt_BR text " + key);
        assertEquals(placeholders(en.get(key)), placeholders(pt.get(key)), "placeholder mismatch for " + key);
    }

    private static List<String> placeholders(String text) {
        List<String> found = new ArrayList<String>();
        Matcher matcher = Pattern.compile("%(?:\\d+\\$)?[sdif]|%%")
            .matcher(text);
        while (matcher.find()) {
            found.add(matcher.group());
        }
        return found;
    }

    private static String suffix(String key) {
        int dot = key.lastIndexOf('.');
        return dot < 0 ? key : key.substring(dot + 1);
    }

    private static Map<String, String> loadAllTexts(String lang) throws IOException {
        Map<String, String> texts = new HashMap<String, String>();
        Path root = resourcesRoot();
        try (Stream<Path> files = Files.walk(root)) {
            List<Path> paths = new ArrayList<Path>();
            files.filter(
                path -> path.getFileName()
                    .toString()
                    .equals(lang + ".lang"))
                .forEach(paths::add);
            for (Path path : paths) {
                for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
                    if (line.isEmpty() || line.startsWith("#")) {
                        continue;
                    }
                    int split = line.indexOf('=');
                    assertTrue(split > 0, "bad lang line " + path + ": " + line);
                    texts.put(line.substring(0, split), line.substring(split + 1));
                }
            }
        }
        return texts;
    }

    private static Path resourcesRoot() {
        Path current = Paths.get(System.getProperty("user.dir"))
            .toAbsolutePath();
        for (int i = 0; i < 6 && current != null; i++) {
            Path assets = current.resolve("src/main/resources/assets");
            if (Files.isDirectory(assets)) {
                return assets;
            }
            Path nested = current.resolve("versions/1.7.10/src/main/resources/assets");
            if (Files.isDirectory(nested)) {
                return nested;
            }
            current = current.getParent();
        }
        throw new AssertionError("assets folder not found from " + System.getProperty("user.dir"));
    }
}
