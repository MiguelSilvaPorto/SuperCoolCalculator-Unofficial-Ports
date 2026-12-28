package io.github.miguelsilvaporto.sccport.guide;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

/** Deterministic random checks for the pure search and navigation rules. */
class GuideRandomTest {

    private static final String[] WORDS = { "ferro", "Água", "pedra", "energia", "cabo", "estrela", "baú", "cobre",
        "minério", "liga" };

    @Test
    void randomSearchResultsMatchTheSimpleReferenceRule() {
        Random random = new Random(20261227L);
        for (int round = 0; round < 50; round++) {
            int size = random.nextInt(40);
            List<GuideSearch.Doc> docs = new ArrayList<GuideSearch.Doc>();
            for (int i = 0; i < size; i++) {
                StringBuilder text = new StringBuilder();
                int words = random.nextInt(12);
                for (int w = 0; w < words; w++) {
                    if (w > 0) {
                        text.append(' ');
                    }
                    text.append(WORDS[random.nextInt(WORDS.length)]);
                }
                docs.add(new GuideSearch.Doc(random.nextInt(4), random.nextInt(6), "Chapter " + i, text.toString()));
            }
            StringBuilder query = new StringBuilder();
            int queryWords = 1 + random.nextInt(3);
            for (int q = 0; q < queryWords; q++) {
                if (q > 0) {
                    query.append(' ');
                }
                query.append(WORDS[random.nextInt(WORDS.length)]);
            }
            List<GuideSearch.Match> matches = GuideSearch.search(docs, query.toString());
            List<String> wanted = new ArrayList<String>();
            String[] parts = GuideSearch.fold(query.toString())
                .trim()
                .split("\\s+");
            for (GuideSearch.Doc doc : docs) {
                String folded = GuideSearch.fold(doc.text);
                boolean all = true;
                for (String word : parts) {
                    if (!word.isEmpty() && folded.indexOf(word) < 0) {
                        all = false;
                        break;
                    }
                }
                if (all) {
                    wanted.add(doc.chapter + ":" + doc.part);
                }
            }
            List<String> got = new ArrayList<String>();
            for (GuideSearch.Match match : matches) {
                got.add(match.chapter + ":" + match.part);
                assertTrue(match.title != null && match.snippet != null);
            }
            assertEquals(wanted, got, "round " + round + " query " + query);
        }
    }

    @Test
    void randomViewportOperationsAlwaysStayInBounds() {
        Random random = new Random(773311L);
        for (int round = 0; round < 100; round++) {
            int count = random.nextInt(30);
            int rows = 1 + random.nextInt(12);
            int total = random.nextInt(5000);
            int view = random.nextInt(500);
            GuideViewport viewport = new GuideViewport(count, rows, total, view);
            checkInvariants(viewport, count, rows);
            for (int step = 0; step < 500; step++) {
                switch (random.nextInt(10)) {
                    case 0:
                        viewport.select(random.nextInt(Math.max(1, count)) - (random.nextBoolean() ? 1 : 0));
                        break;
                    case 1:
                        viewport.go(random.nextInt(21) - 10);
                        break;
                    case 2:
                        viewport.scrollBy(random.nextInt(1001) - 500);
                        break;
                    case 3:
                        viewport.scrollTo(random.nextInt(10001) - 5000);
                        break;
                    case 4:
                        viewport.scrollSideBy(random.nextInt(41) - 20);
                        break;
                    case 5:
                        count = random.nextInt(30);
                        viewport.setChapterCount(count);
                        break;
                    case 6:
                        rows = 1 + random.nextInt(12);
                        viewport.setSideRows(rows);
                        break;
                    case 7:
                        total = random.nextInt(5000);
                        view = random.nextInt(500);
                        viewport.setContentHeight(total, view);
                        break;
                    case 8: {
                        int length = random.nextInt(30);
                        int[] tops = new int[length];
                        int offset = 0;
                        for (int i = 0; i < length; i++) {
                            tops[i] = offset;
                            offset += random.nextInt(60);
                        }
                        viewport.scrollToPart(random.nextInt(Math.max(1, length)) - 1, tops);
                        break;
                    }
                    case 9:
                        viewport.revealChapter();
                        break;
                    default:
                        break;
                }
                checkInvariants(viewport, count, rows);
            }
            viewport.setChapterCount(0);
            viewport.select(5);
            viewport.go(3);
            viewport.scrollToPart(2, new int[] { 10, 20, 30 });
            checkInvariants(viewport, 0, rows);
        }
    }

    private static void checkInvariants(GuideViewport viewport, int count, int rows) {
        assertTrue(viewport.chapter() >= 0);
        if (count <= 0) {
            assertEquals(0, viewport.chapter());
        } else {
            assertTrue(viewport.chapter() < count);
        }
        assertTrue(viewport.scroll() >= 0);
        assertTrue(viewport.scroll() <= viewport.maxScroll());
        assertTrue(viewport.sideScroll() >= 0);
        assertTrue(viewport.sideRows() == rows);
        assertTrue(viewport.maxSideScroll() >= 0);
        assertTrue(viewport.sideScroll() <= viewport.maxSideScroll());
    }
}
