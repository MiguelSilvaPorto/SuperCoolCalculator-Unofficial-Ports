/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Module HUD layout, colours and effect numbers adapted from Super Cool Calculator 1.7.3 by
 * XxRonaldxX (MIT), client/gear/ModuleHud.java. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client.gear;

/**
 * Pure layout and effect rules of the Module HUD. Positions match the original formulas for
 * every screen size, including all four corners from moduleHudPos.
 */
public final class ModuleHudRules {

    public static final int CELL_W = 13;
    public static final int CELL_H = 16;
    public static final int BOX_PAD_X = 2;
    public static final int BOX_BORDER = 3;
    public static final int EDGE_MARGIN = 4;
    public static final int BOTTOM_LEFT_GAP = 52;

    public static final int HUD_BG = 1879443986;
    public static final int HUD_TOP_LINE = 1090519039;
    public static final float UNDERLINE_POWERED_ALPHA = 0.9F;
    public static final int UNDERLINE_OFF_RGB = 5923443;
    public static final float UNDERLINE_OFF_ALPHA = 0.5F;
    public static final int OFF_OVERLAY = -1609558752;
    public static final int ROMAN_POWERED = -1;
    public static final int ROMAN_OFF = -7497813;
    public static final float ICON_SCALE = 0.6875F;

    public static final int SPEED_TRAIL_MAX = 3;
    public static final float SPEED_TRAIL_DUST_SIZE = 0.55F;
    public static final double SPEED_TRAIL_PUSH = 0.3D;
    public static final int JUMP_RING_COUNT = 14;
    public static final double JUMP_RING_RADIUS = 0.55D;
    public static final double JUMP_RING_Y = 0.05D;
    public static final double JUMP_RING_SPEED = 0.06D;
    public static final float JUMP_RING_DUST_SIZE = 0.7F;
    public static final double JUMP_MIN_VELOCITY = 0.3D;
    public static final int GLINT_CHANCE = 40;
    public static final float GLINT_DUST_SIZE = 0.45F;
    /** Head, chest, legs, feet heights, matching the armorInventory indices {3,2,1,0}. */
    public static final double[] GLINT_HEIGHT = { 1.65D, 1.15D, 0.65D, 0.15D };
    public static final int[] GLINT_ARMOR_INDEX = { 3, 2, 1, 0 };

    private ModuleHudRules() {}

    public static boolean isRight(String position) {
        return position != null && position.endsWith("right");
    }

    public static boolean isBottom(String position) {
        return position != null && position.startsWith("bottom");
    }

    public static Layout layout(int count, int guiWidth, int guiHeight, String position) {
        if (count <= 0) {
            return new Layout(0, 0, 0, 0, 0, 0);
        }
        boolean right = isRight(position);
        boolean bottom = isBottom(position);
        int available = bottom ? guiWidth / 2 - 91 - 12 : guiWidth - 8;
        int cols = Math.max(1, Math.min(count, (available - 3) / CELL_W));
        int rows = (count + cols - 1) / cols;
        int width = cols * CELL_W + 3;
        int height = rows * CELL_H;
        int x = right ? guiWidth - width - EDGE_MARGIN : EDGE_MARGIN;
        int y = bottom ? guiHeight - height - (right ? EDGE_MARGIN : BOTTOM_LEFT_GAP) : EDGE_MARGIN;
        return new Layout(cols, rows, x, y, width, height);
    }

    public static int speedTrailCount(int level) {
        if (level <= 0) {
            return 0;
        }
        return Math.min(SPEED_TRAIL_MAX, level);
    }

    public static double glintHeight(int pick, double entityHeight) {
        int index = Math.max(0, Math.min(GLINT_HEIGHT.length - 1, pick));
        return GLINT_HEIGHT[index] * Math.max(0.3D, entityHeight / 1.8D);
    }

    public static final class Layout {

        public final int cols;
        public final int rows;
        public final int x;
        public final int y;
        public final int width;
        public final int height;

        Layout(int cols, int rows, int x, int y, int width, int height) {
            this.cols = cols;
            this.rows = rows;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }

        public int cellX(int index) {
            return x + BOX_PAD_X + (index % Math.max(1, cols)) * CELL_W;
        }

        public int cellY(int index) {
            return y + (index / Math.max(1, cols)) * CELL_H;
        }
    }
}
