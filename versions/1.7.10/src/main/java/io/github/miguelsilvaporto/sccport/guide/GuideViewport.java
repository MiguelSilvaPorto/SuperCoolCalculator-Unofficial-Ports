/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Pure navigation state of the manual: chapter, content scroll and sidebar scroll. The original
 * GuideScreen uses the same clamping rules; keeping them here makes random navigation testable.
 */
package io.github.miguelsilvaporto.sccport.guide;

/** Clamped chapter and scroll state for the manual window. */
public final class GuideViewport {

    private int chapterCount;
    private int chapter;
    private int sideRows = 1;
    private int sideScroll;
    private int totalHeight;
    private int viewHeight;
    private int scroll;

    public GuideViewport() {}

    public GuideViewport(int chapterCount, int sideRows, int totalHeight, int viewHeight) {
        setChapterCount(chapterCount);
        setSideRows(sideRows);
        setContentHeight(totalHeight, viewHeight);
    }

    public void setChapterCount(int count) {
        chapterCount = Math.max(0, count);
        chapter = clamp(chapter, 0, Math.max(0, chapterCount - 1));
        sideScroll = clamp(sideScroll, 0, maxSideScroll());
    }

    public void setSideRows(int rows) {
        sideRows = Math.max(1, rows);
        revealChapter();
        sideScroll = clamp(sideScroll, 0, maxSideScroll());
    }

    public void setContentHeight(int total, int view) {
        totalHeight = Math.max(0, total);
        viewHeight = Math.max(0, view);
        scroll = clamp(scroll, 0, maxScroll());
    }

    public int chapter() {
        return chapter;
    }

    public int scroll() {
        return scroll;
    }

    public int sideScroll() {
        return sideScroll;
    }

    public int sideRows() {
        return sideRows;
    }

    public int maxScroll() {
        return Math.max(0, totalHeight - viewHeight);
    }

    public int maxSideScroll() {
        return Math.max(0, chapterCount - sideRows);
    }

    public void select(int index) {
        if (chapterCount <= 0) {
            chapter = 0;
            scroll = 0;
            sideScroll = 0;
            return;
        }
        chapter = clamp(index, 0, chapterCount - 1);
        scroll = 0;
        revealChapter();
    }

    /** Like GuideScreen.go: wraps around the chapter list. */
    public void go(int delta) {
        if (chapterCount <= 0) {
            return;
        }
        int next = ((chapter + delta) % chapterCount + chapterCount) % chapterCount;
        select(next);
    }

    public void scrollBy(int delta) {
        scroll = clamp(scroll + delta, 0, maxScroll());
    }

    public void scrollTo(int offset) {
        scroll = clamp(offset, 0, maxScroll());
    }

    public void scrollSideBy(int delta) {
        sideScroll = clamp(sideScroll + delta, 0, maxSideScroll());
    }

    public void scrollToPart(int partIndex, int[] partTops) {
        if (partTops == null || partTops.length == 0) {
            return;
        }
        int index = clamp(partIndex, 0, partTops.length - 1);
        scrollTo(partTops[index]);
    }

    public void revealChapter() {
        if (sideRows <= 0 || chapterCount <= 0) {
            return;
        }
        if (chapter < sideScroll) {
            sideScroll = chapter;
        }
        if (chapter >= sideScroll + sideRows) {
            sideScroll = chapter - sideRows + 1;
        }
        sideScroll = clamp(sideScroll, 0, maxSideScroll());
    }

    public void resetScroll() {
        scroll = 0;
    }

    private static int clamp(int value, int min, int max) {
        if (value < min) {
            return min;
        }
        if (value > max) {
            return max;
        }
        return value;
    }
}
