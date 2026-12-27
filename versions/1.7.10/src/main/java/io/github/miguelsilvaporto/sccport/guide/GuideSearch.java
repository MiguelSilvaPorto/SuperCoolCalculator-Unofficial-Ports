/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Search over the manual. The original 1.7.3 GuideScreen had no search; this port adds one
 * compact search field in the manual header and keeps the matching rules pure so they can be
 * tested without the client.
 */
package io.github.miguelsilvaporto.sccport.guide;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Word search across chapter titles and guide parts, independent of font and screen. */
public final class GuideSearch {

    private static final int SNIPPET_LENGTH = 150;

    public static final class Doc {

        public final int chapter;
        public final int part;
        public final String title;
        public final String text;

        public Doc(int chapter, int part, String title, String text) {
            this.chapter = chapter;
            this.part = part;
            this.title = title == null ? "" : title;
            this.text = text == null ? "" : text;
        }
    }

    public static final class Match {

        public final int chapter;
        public final int part;
        public final String title;
        public final String snippet;

        public Match(int chapter, int part, String title, String snippet) {
            this.chapter = chapter;
            this.part = part;
            this.title = title == null ? "" : title;
            this.snippet = snippet == null ? "" : snippet;
        }

        @Override
        public String toString() {
            return chapter + ":" + part + ":" + title + "|" + snippet;
        }
    }

    private GuideSearch() {}

    /** Builds the searchable documents from the manual content in the current language. */
    public static List<Doc> documents() {
        List<Doc> docs = new ArrayList<Doc>();
        List<Guide.Chapter> chapters = Guide.chapters();
        for (int chapterIndex = 0; chapterIndex < chapters.size(); chapterIndex++) {
            Guide.Chapter chapter = chapters.get(chapterIndex);
            String title = GuideText.chapterTitle(chapter);
            docs.add(new Doc(chapterIndex, -1, title, title));
            List<Guide.Part> parts = chapter.parts();
            for (int partIndex = 0; partIndex < parts.size(); partIndex++) {
                Guide.Part part = parts.get(partIndex);
                String text = searchableText(part);
                if (!text.isEmpty()) {
                    docs.add(new Doc(chapterIndex, partIndex, title, text));
                }
            }
        }
        return Collections.unmodifiableList(docs);
    }

    static String searchableText(Guide.Part part) {
        if (part == null) {
            return "";
        }
        switch (part.kind()) {
            case HEAD:
            case TEXT:
            case BULLET:
            case NOTE:
                return GuideText.tr(part.key());
            case ITEM: {
                String name = GuideText.itemName(part.icon());
                String description = GuideText.tr(part.key());
                return name.isEmpty() ? description : name + " " + description;
            }
            case HEADROW:
            case ROW:
                return GuideText.cells(part.cells());
            case LINK:
                return GuideText.tr("scc.guide.chapter." + part.key());
            case RECIPE:
                return GuideText.itemName(part.icon());
            default:
                return "";
        }
    }

    /**
     * All documents containing every word of the query, in chapter and part order. Case and
     * accents are ignored; words may appear in any order. A blank query gives an empty list.
     */
    public static List<Match> search(List<Doc> docs, String query) {
        if (docs == null || docs.isEmpty()) {
            return Collections.emptyList();
        }
        List<String> words = words(query);
        if (words.isEmpty()) {
            return Collections.emptyList();
        }
        List<Match> matches = new ArrayList<Match>();
        for (Doc doc : docs) {
            if (doc == null) {
                continue;
            }
            String folded = fold(doc.text);
            boolean all = true;
            for (String word : words) {
                if (folded.indexOf(word) < 0) {
                    all = false;
                    break;
                }
            }
            if (all) {
                matches.add(new Match(doc.chapter, doc.part, doc.title, snippet(doc.text, words.get(0))));
            }
        }
        return Collections.unmodifiableList(matches);
    }

    public static List<Match> search(String query) {
        return search(documents(), query);
    }

    private static List<String> words(String query) {
        if (query == null) {
            return Collections.emptyList();
        }
        String folded = fold(query.trim());
        if (folded.isEmpty()) {
            return Collections.emptyList();
        }
        String[] raw = folded.split("\\s+");
        List<String> words = new ArrayList<String>(raw.length);
        for (String word : raw) {
            if (!word.isEmpty()) {
                words.add(word);
            }
        }
        return words;
    }

    static String fold(String value) {
        if (value == null) {
            return "";
        }
        String normalized = Normalizer.normalize(value, Normalizer.Form.NFD)
            .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        return normalized.toLowerCase(Locale.ROOT);
    }

    private static String snippet(String text, String firstWord) {
        String compact = text == null ? ""
            : text.replaceAll("\\s+", " ")
                .trim();
        if (compact.length() <= SNIPPET_LENGTH) {
            return compact;
        }
        int at = compact.toLowerCase(Locale.ROOT)
            .indexOf(firstWord);
        int start = at > 50 ? at - 30 : 0;
        if (start + SNIPPET_LENGTH > compact.length()) {
            start = Math.max(0, compact.length() - SNIPPET_LENGTH);
        }
        int end = Math.min(compact.length(), start + SNIPPET_LENGTH);
        return (start > 0 ? "\u2026" : "") + compact.substring(start, end) + (end < compact.length() ? "\u2026" : "");
    }
}
