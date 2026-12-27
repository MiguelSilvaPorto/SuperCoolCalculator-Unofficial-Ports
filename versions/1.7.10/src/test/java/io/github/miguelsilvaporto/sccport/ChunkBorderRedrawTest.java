package io.github.miguelsilvaporto.sccport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

class ChunkBorderRedrawTest {

    private static final class RecordingMark implements ChunkBorderRedraw.Mark {

        private final List<int[]> ranges = new ArrayList<int[]>();

        @Override
        public void markRange(int x1, int y1, int z1, int x2, int y2, int z2) {
            ranges.add(new int[] { x1, y1, z1, x2, y2, z2 });
        }
    }

    private static ChunkBorderRedraw.CableProbe cables(final Set<String> positions) {
        return (x, y, z) -> positions.contains(x + "," + y + "," + z);
    }

    @Test
    void noCableOnTheBorderMeansNoRedraw() {
        Set<String> cables = new HashSet<String>();
        cables.add("8,64,8");
        cables.add("5,3,9");
        RecordingMark mark = new RecordingMark();
        assertEquals(0, ChunkBorderRedraw.markCableBorders(cables(cables), mark, 0, 0));
        assertTrue(mark.ranges.isEmpty());
    }

    @Test
    void cableOnEachBorderOfTheChunkIsMarkedAtItsOwnHeight() {
        Set<String> cables = new HashSet<String>();
        cables.add("0,17,8");
        cables.add("15,64,8");
        cables.add("8,200,0");
        cables.add("8,31,15");
        RecordingMark mark = new RecordingMark();
        assertEquals(4, ChunkBorderRedraw.markCableBorders(cables(cables), mark, 0, 0));
        assertEquals(4, mark.ranges.size());
        Set<String> marked = new HashSet<String>();
        for (int[] range : mark.ranges) {
            assertEquals(range[0], range[3]);
            assertEquals(range[1], range[4]);
            assertEquals(range[2], range[5]);
            marked.add(range[0] + "," + range[1] + "," + range[2]);
        }
        assertEquals(cables, marked);
    }

    @Test
    void cablesJustOutsideTheChunkBorderAreMarkedButNotFurtherAway() {
        Set<String> cables = new HashSet<String>();
        cables.add("-1,64,8");
        cables.add("16,64,8");
        cables.add("8,64,-1");
        cables.add("8,64,16");
        cables.add("-2,64,8");
        cables.add("17,64,8");
        cables.add("8,64,-2");
        cables.add("8,64,17");
        RecordingMark mark = new RecordingMark();
        assertEquals(4, ChunkBorderRedraw.markCableBorders(cables(cables), mark, 0, 0));
        Set<String> marked = new HashSet<String>();
        for (int[] range : mark.ranges) {
            marked.add(range[0] + "," + range[1] + "," + range[2]);
        }
        assertTrue(marked.contains("-1,64,8"));
        assertTrue(marked.contains("16,64,8"));
        assertTrue(marked.contains("8,64,-1"));
        assertTrue(marked.contains("8,64,16"));
        assertEquals(4, marked.size());
    }

    @Test
    void borderCableInLoadedChunkOnlyMarkedOnce() {
        Set<String> cables = new HashSet<String>();
        cables.add("0,64,0");
        RecordingMark mark = new RecordingMark();
        assertEquals(1, ChunkBorderRedraw.markCableBorders(cables(cables), mark, 0, 0));
        assertEquals(1, mark.ranges.size());
    }
}
