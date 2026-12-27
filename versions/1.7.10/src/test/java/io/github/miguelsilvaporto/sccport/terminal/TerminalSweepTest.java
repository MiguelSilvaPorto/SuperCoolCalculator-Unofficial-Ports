package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class TerminalSweepTest {

    @Test
    void fastMouseSkipsNoCell() {
        TerminalSweep sweep = new TerminalSweep();
        sweep.begin(1, 0, 5, 5);
        List<Integer> cells = new ArrayList<Integer>();
        List<int[]> path = sweep.path(5 + 8 * 18, 5);
        for (int[] point : path) {
            if (sweep.enters(1, point[0] / 18)) {
                cells.add(Integer.valueOf(point[0] / 18));
            }
        }
        assertEquals("[1, 2, 3, 4, 5, 6, 7, 8]", cells.toString());
        assertArrayEquals(new int[] { 149, 5 }, path.get(path.size() - 1));
    }

    @Test
    void onlyTheSideWhereItBeganCounts() {
        TerminalSweep sweep = new TerminalSweep();
        assertFalse(sweep.enters(1, 3));
        sweep.begin(1, 3, 0, 0);
        assertFalse(sweep.enters(1, 3));
        assertFalse(sweep.enters(0, 4));
        assertTrue(sweep.enters(1, 4));
        assertFalse(sweep.enters(1, -1));
        assertTrue(sweep.enters(1, 4));
        sweep.end();
        assertFalse(sweep.enters(1, 5));
    }
}
