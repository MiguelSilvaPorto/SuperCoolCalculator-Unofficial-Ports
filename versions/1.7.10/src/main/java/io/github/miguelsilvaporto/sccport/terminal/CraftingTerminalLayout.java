/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Crafting Terminal window coordinates adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/CraftingTerminalMenu.java and client/screen/CraftingTerminalScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

/** Pure layout of the 3x3 crafting grid, result and Clear button below the storage grid. */
public final class CraftingTerminalLayout {

    public static final int EXTRA_HEIGHT = 58;
    public static final int DEFAULT_ROWS = 3;
    public static final int GRID_SIZE = 3;
    public static final int GRID_PIXELS = GRID_SIZE * TerminalLayout.CELL;
    public static final int RESULT_OFFSET_X = 90;
    public static final int RESULT_OFFSET_Y = 18;
    public static final int CLEAR_SIZE = 12;
    public static final int CLEAR_OFFSET_X = GRID_PIXELS + 3;
    public static final int CLEAR_OFFSET_Y = -1;

    private CraftingTerminalLayout() {}

    public static int gridX(int columns) {
        int clamped = TerminalLayout.clampColumns(columns);
        return 26 + (clamped - TerminalLayout.MIN_COLUMNS) * TerminalLayout.CELL / 2;
    }

    public static int gridY(int rows) {
        return TerminalLayout.GRID_Y + TerminalLayout.clampRows(rows) * TerminalLayout.CELL + 4;
    }

    /** Nine pixels above the first slot; the line itself is drawn four pixels lower. */
    public static int sectionY(int rows) {
        return gridY(rows) + 1 - 9;
    }

    public static int resultX(int columns) {
        return gridX(columns) + RESULT_OFFSET_X;
    }

    public static int resultY(int rows) {
        return gridY(rows) + RESULT_OFFSET_Y;
    }

    public static int clearX(int columns) {
        return gridX(columns) + CLEAR_OFFSET_X;
    }

    public static int clearY(int rows) {
        return gridY(rows) + CLEAR_OFFSET_Y;
    }

    public static int windowHeight(int rows) {
        return TerminalLayout.windowHeight(rows) + EXTRA_HEIGHT;
    }

    public static int playerMainY(int rows) {
        return TerminalLayout.playerMainY(rows) + EXTRA_HEIGHT;
    }

    public static int playerHotbarY(int rows) {
        return TerminalLayout.playerHotbarY(rows) + EXTRA_HEIGHT;
    }

    public static int slotAt(int localX, int localY, int columns, int rows) {
        int left = gridX(columns);
        int top = gridY(rows);
        if (localX < left || localY < top || localX >= left + GRID_PIXELS || localY >= top + GRID_PIXELS) {
            return -1;
        }
        int col = (localX - left) / TerminalLayout.CELL;
        int row = (localY - top) / TerminalLayout.CELL;
        if (col < 0 || col >= GRID_SIZE || row < 0 || row >= GRID_SIZE) {
            return -1;
        }
        return row * GRID_SIZE + col;
    }

    /** The small box below the result where another result is picked. */
    public static boolean overChoice(int localX, int localY, int columns, int rows) {
        int left = resultX(columns) - 4;
        int top = resultY(rows) + 21;
        return localX >= left && localY >= top && localX < left + 26 && localY < top + 11;
    }

    public static boolean overResult(int localX, int localY, int columns, int rows) {
        int left = resultX(columns);
        int top = resultY(rows);
        return localX >= left && localY >= top
            && localX < left + TerminalLayout.CELL
            && localY < top + TerminalLayout.CELL;
    }

    public static boolean overClear(int localX, int localY, int columns, int rows) {
        int left = clearX(columns);
        int top = clearY(rows);
        return localX >= left && localY >= top && localX < left + CLEAR_SIZE && localY < top + CLEAR_SIZE;
    }

    public static boolean insideWindow(int localX, int localY, int columns, int rows) {
        int width = TerminalLayout.windowWidth(columns);
        int height = windowHeight(rows);
        return localX >= 0 && localY >= 0 && localX < width && localY < height;
    }
}
