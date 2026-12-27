package io.github.miguelsilvaporto.sccport.terminal;

import java.util.ArrayList;
import java.util.List;

/**
 * Shift and a held left button: every cell the mouse passes counts as one shift click. Only cells of the side where it
 * began count, otherwise items would travel back at once.
 */
public final class TerminalSweep {

    /** Smaller than a cell, so a fast mouse skips none. */
    private static final int STEP = 6;

    private int area = -1;
    private int cell = -1;
    private int lastX;
    private int lastY;

    public void begin(int area, int cell, int x, int y) {
        this.area = area;
        this.cell = cell;
        lastX = x;
        lastY = y;
    }

    public void end() {
        area = -1;
        cell = -1;
    }

    public boolean active() {
        return area >= 0;
    }

    public int area() {
        return area;
    }

    /** Points between the last mouse position and this one, the new one last. */
    public List<int[]> path(int x, int y) {
        int dx = x - lastX;
        int dy = y - lastY;
        int steps = Math.max(1, (Math.max(Math.abs(dx), Math.abs(dy)) + STEP - 1) / STEP);
        List<int[]> points = new ArrayList<int[]>(steps);
        for (int i = 1; i <= steps; i++) {
            points.add(new int[] { lastX + dx * i / steps, lastY + dy * i / steps });
        }
        lastX = x;
        lastY = y;
        return points;
    }

    /** True when the mouse has just come into this cell of the side where the sweep began; -1 is no cell. */
    public boolean enters(int overArea, int overCell) {
        int now = overArea == area ? overCell : -1;
        boolean entered = active() && now >= 0 && now != cell;
        cell = now;
        return entered;
    }
}
