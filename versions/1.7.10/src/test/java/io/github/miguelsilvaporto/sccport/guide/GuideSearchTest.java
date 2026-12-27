package io.github.miguelsilvaporto.sccport.guide;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

class GuideSearchTest {

    @Test
    void searchIgnoresCaseAccentsAndWordOrder() {
        List<GuideSearch.Doc> docs = Arrays.asList(
            new GuideSearch.Doc(0, 1, "Energy", "Água e Ferro fazem a liga."),
            new GuideSearch.Doc(0, 2, "Energy", "Ferro puro não precisa de água."),
            new GuideSearch.Doc(1, 1, "Storage", "Baú com ferro e pedra."));
        List<GuideSearch.Match> matches = GuideSearch.search(docs, "AGUA ferro");
        assertEquals(2, matches.size());
        assertEquals(1, matches.get(0).part);
        assertEquals(2, matches.get(1).part);
        assertEquals("Energy", matches.get(0).title);
        assertTrue(
            matches.get(0).snippet.toLowerCase()
                .contains("água"));
        assertTrue(
            matches.get(1).snippet.toLowerCase()
                .contains("ferro"));
        // The text in doc 0 contains all words, so a query with only a missing word yields nothing.
        assertTrue(
            GuideSearch.search(docs, "agua titânio")
                .isEmpty());
        assertEquals("agua", GuideSearch.fold("ÁGUA"));
        assertTrue(
            GuideSearch.search(docs, "  ")
                .isEmpty());
        assertTrue(
            GuideSearch.search(docs, null)
                .isEmpty());
        assertTrue(
            GuideSearch.search(Collections.<GuideSearch.Doc>emptyList(), "ferro")
                .isEmpty());
        assertTrue(
            GuideSearch.search((List<GuideSearch.Doc>) null, "ferro")
                .isEmpty());
    }

    @Test
    void searchPreservesDocumentOrderAndBuildsShortSnippets() {
        StringBuilder longText = new StringBuilder();
        for (int i = 0; i < 40; i++) {
            longText.append("palavra")
                .append(i)
                .append(' ');
        }
        longText.append("alvo importante");
        List<GuideSearch.Doc> docs = Arrays.asList(
            new GuideSearch.Doc(2, 5, "Later", "alvo primeiro"),
            new GuideSearch.Doc(0, 4, "Earlier", longText.toString()),
            new GuideSearch.Doc(1, 2, "Middle", "outro texto"));
        List<GuideSearch.Match> matches = GuideSearch.search(docs, "alvo");
        assertEquals(2, matches.size());
        assertEquals(2, matches.get(0).chapter);
        assertEquals(5, matches.get(0).part);
        assertEquals(0, matches.get(1).chapter);
        assertEquals(4, matches.get(1).part);
        assertTrue(matches.get(1).snippet.length() <= 152, "snippet too long: " + matches.get(1).snippet.length());
        assertTrue(matches.get(1).snippet.contains("alvo"));
    }

    @Test
    void runtimeDocumentsHaveValidIndicesAndNeverFailOnEmptyItems() {
        Guide.invalidate();
        List<GuideSearch.Doc> docs = GuideSearch.documents();
        assertFalse(docs.isEmpty());
        List<Guide.Chapter> chapters = Guide.chapters();
        for (GuideSearch.Doc doc : docs) {
            assertNotNull(doc.title);
            assertNotNull(doc.text);
            assertFalse(
                doc.text.trim()
                    .isEmpty(),
                "empty searchable document");
            assertTrue(doc.chapter >= 0 && doc.chapter < chapters.size(), "doc chapter " + doc.chapter);
            if (doc.part >= 0) {
                assertTrue(
                    doc.part < chapters.get(doc.chapter)
                        .parts()
                        .size(),
                    "doc part " + doc.part);
            }
        }
        List<Guide.Part> parts = new ArrayList<Guide.Part>(
            chapters.get(0)
                .parts());
        assertFalse(parts.isEmpty());
        assertTrue(
            GuideSearch.searchableText(null)
                .isEmpty());
    }
}
