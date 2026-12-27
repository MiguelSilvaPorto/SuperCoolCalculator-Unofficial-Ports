/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Window size rules adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * files client/screen/NetworkTerminalScreen.java and network/TerminalMenu.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

/**
 * Resizable terminal layout formulas of the original 1.7.3 terminal. All values are in GUI
 * pixels relative to the top left corner of the window.
 */
public final class TerminalLayout {

    public static final int DEFAULT_COLUMNS = 9;
    public static final int DEFAULT_ROWS = 6;
    public static final int MIN_COLUMNS = 9;
    public static final int MAX_COLUMNS = 18;
    public static final int MIN_ROWS = 3;
    public static final int MAX_ROWS = 18;

    public static final int GRID_X = 8;
    public static final int GRID_Y = 32;
    public static final int CELL = 18;
    public static final int SEARCH_X = 8;
    public static final int SEARCH_Y = 16;
    public static final int SEARCH_H = 15;
    public static final int FILTER_W = 14;
    public static final int FILTER_H = 15;
    public static final int MAIN_INVENTORY_WIDTH = 9 * CELL;
    public static final int GRIP_SIZE = 6;
    public static final int WINDOW_SNAP = 7;

    private TerminalLayout() {}

    public static int clampColumns(int columns) {
        return Math.max(MIN_COLUMNS, Math.min(MAX_COLUMNS, columns));
    }

    public static int clampRows(int rows) {
        return Math.max(MIN_ROWS, Math.min(MAX_ROWS, rows));
    }

    public static int windowWidth(int columns) {
        return 8 + clampColumns(columns) * CELL + 24;
    }

    public static int windowHeight(int rows) {
        return 228 + (clampRows(rows) - DEFAULT_ROWS) * CELL;
    }

    public static int gridWidth(int columns) {
        return clampColumns(columns) * CELL;
    }

    public static int gridHeight(int rows) {
        return clampRows(rows) * CELL;
    }

    public static int visibleSlots(int columns, int rows) {
        return clampColumns(columns) * clampRows(rows);
    }

    /** Player inventory stays centred under the storage grid, as in the original. */
    public static int inventoryX(int columns) {
        return GRID_X + (clampColumns(columns) - MIN_COLUMNS) * CELL / 2;
    }

    public static int playerMainY(int rows) {
        return 146 + (clampRows(rows) - DEFAULT_ROWS) * CELL;
    }

    public static int playerHotbarY(int rows) {
        return playerMainY(rows) + 58;
    }

    public static int scrollX(int columns) {
        return GRID_X + clampColumns(columns) * CELL + 2;
    }

    public static int searchOuterWidth(int columns) {
        return clampColumns(columns) * CELL + 16;
    }

    public static int searchFieldWidth(int columns) {
        return searchOuterWidth(columns) - 14 - 14 - 2;
    }

    public static int filterX(int columns) {
        return 8 + searchOuterWidth(columns) - 14 - 14 - 1;
    }

    public static int filterAnchorX(int columns) {
        return 8 + searchOuterWidth(columns);
    }

    /** Largest row count whose window still fits on the current scaled screen. */
    public static int maxRowsForScreen(int screenHeight) {
        int extra = (screenHeight - windowHeight(DEFAULT_ROWS)) / CELL;
        return clampRows(DEFAULT_ROWS + extra);
    }

    /** Largest column count whose window still fits on the current scaled screen. */
    public static int maxColumnsForScreen(int screenWidth) {
        int extra = (screenWidth - windowWidth(DEFAULT_COLUMNS) - 4) / CELL;
        return clampColumns(DEFAULT_COLUMNS + extra);
    }

    /** Rows after dragging the grip: one row per 18 px, clamped to the rows that fit the screen. */
    public static int resizedRows(int fromRows, int deltaRows, int screenHeight) {
        return Math.max(MIN_ROWS, Math.min(maxRowsForScreen(screenHeight), fromRows + deltaRows));
    }

    /** Columns after dragging the grip: one column per 18 px, clamped to the columns that fit the screen. */
    public static int resizedColumns(int fromColumns, int deltaColumns, int screenWidth) {
        return Math.max(MIN_COLUMNS, Math.min(maxColumnsForScreen(screenWidth), fromColumns + deltaColumns));
    }

    /** Width of NEI's right item panel for a screen and a GUI window, as NEI 2.x lays it out. */
    public static int neiPanelWidth(int screenWidth, int windowWidth) {
        int maxWidth = (screenWidth - 176) / 2 - 4;
        int freeSpace = (screenWidth - windowWidth) / 2 - 4;
        int width = Math.max(0, Math.min(freeSpace, maxWidth));
        return Math.max(18, width / 18 * 18);
    }

    /** Width of NEI's left bookmark panel ([G] slice), as NEI 2.x lays it out. */
    public static int neiBookmarkWidth(int screenWidth, int windowWidth) {
        int maxWidth = (screenWidth - 176) / 2 - 4;
        int freeSpace = (screenWidth - windowWidth) / 2 - 4;
        int inner = Math.min(freeSpace, maxWidth) - 7;
        return Math.max(18, Math.max(0, inner) / 18 * 18) + 7;
    }

    /** True when a window overlaps the right NEI item panel. */
    public static boolean overlapsNeiRightPanel(int guiLeft, int guiTop, int windowWidth, int windowHeight,
        int screenWidth, int screenHeight) {
        int panel = neiPanelWidth(screenWidth, windowWidth);
        return overlaps(
            guiLeft,
            guiTop,
            windowWidth,
            windowHeight,
            screenWidth - panel - 2,
            2,
            panel,
            Math.max(1, screenHeight - 4));
    }

    /** True when a window overlaps the left NEI bookmark panel. */
    public static boolean overlapsNeiLeftPanel(int guiLeft, int guiTop, int windowWidth, int windowHeight,
        int screenWidth, int screenHeight) {
        int panel = neiBookmarkWidth(screenWidth, windowWidth);
        return overlaps(guiLeft, guiTop, windowWidth, windowHeight, 2, 2, panel, Math.max(1, screenHeight - 4));
    }

    /** Axis-aligned rectangle overlap; touching edges do not overlap. */
    public static boolean overlaps(int ax, int ay, int aw, int ah, int bx, int by, int bw, int bh) {
        if (aw <= 0 || ah <= 0 || bw <= 0 || bh <= 0) {
            return false;
        }
        return ax < bx + bw && ax + aw > bx && ay < by + bh && ay + ah > by;
    }

    /** Centred window position of the original layout. */
    public static int windowCenterX(int windowWidth, int screenWidth) {
        return (screenWidth - windowWidth) / 2;
    }

    public static int windowCenterY(int windowHeight, int screenHeight) {
        return (screenHeight - windowHeight) / 2;
    }

    /** Snaps a dragged window to the centre, left or right edge, as the original 7 px snap. */
    public static int snapWindow(int position, int centered, int maxPosition) {
        if (Math.abs(position - centered) <= WINDOW_SNAP) {
            return centered;
        }
        if (position <= WINDOW_SNAP) {
            return 0;
        }
        if (position >= maxPosition - WINDOW_SNAP) {
            return maxPosition;
        }
        return position;
    }

    /** Keeps the window, including its left gutter/rail, on the screen after size or scale changes. */
    public static int clampWindowX(int x, int windowWidth, int screenWidth, int leftGutter) {
        int min = Math.min(leftGutter, Math.max(0, screenWidth - windowWidth));
        int max = Math.max(min, screenWidth - windowWidth);
        return Math.max(min, Math.min(max, x));
    }

    public static int clampWindowY(int y, int windowHeight, int screenHeight) {
        int max = Math.max(0, screenHeight - windowHeight);
        return Math.max(0, Math.min(max, y));
    }

    /** Window title scale: shrink down to three quarters before falling back to an ellipsis. */
    public static float titleScale(int maxWidth, int titleWidth) {
        if (titleWidth <= 0 || maxWidth >= titleWidth) {
            return 1.0F;
        }
        return Math.max(0.75F, (float) maxWidth / titleWidth);
    }

    /** Width available after scaling the title by {@code scale}. */
    public static int titleTrimWidth(int maxWidth, float scale) {
        return scale <= 0.0F ? maxWidth : (int) (maxWidth / scale);
    }

    /** Three 2x2 dots of the lower-right resize grip, as in the original window. */
    public static int[][] gripDots(int gripX, int gripY) {
        int[][] dots = new int[3][2];
        int index = 0;
        for (int row = 0; row < 2; row++) {
            for (int col = 0; col <= row; col++) {
                dots[index][0] = gripX + GRIP_SIZE - 2 - col * 3;
                dots[index][1] = gripY + GRIP_SIZE - 2 - (row - col) * 3;
                index++;
            }
        }
        return dots;
    }
}
