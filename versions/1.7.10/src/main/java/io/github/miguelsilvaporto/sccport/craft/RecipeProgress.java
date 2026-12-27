package io.github.miguelsilvaporto.sccport.craft;

/** How far the recipe scan of the server is; sent to the players for the bar in the corner. */
public final class RecipeProgress {

    public static final int NONE = 0;
    public static final int RUNNING = 1;
    public static final int DONE = 2;
    public static final int FAILED = 3;

    public final int state;
    public final int permille;
    public final int done;
    public final int total;

    public RecipeProgress(int state, int permille, int done, int total) {
        this.state = state < NONE || state > FAILED ? NONE : state;
        this.permille = Math.max(0, Math.min(1000, permille));
        this.total = Math.max(0, total);
        this.done = Math.max(0, Math.min(this.total, done));
    }

    /** Part of the bar between two marks that a step has filled. */
    static int between(int from, int to, int done, int total) {
        return total <= 0 ? from : from + (int) ((long) (to - from) * Math.min(done, total) / total);
    }

    @Override
    public boolean equals(Object other) {
        if (!(other instanceof RecipeProgress)) {
            return false;
        }
        RecipeProgress that = (RecipeProgress) other;
        return state == that.state && permille == that.permille && done == that.done && total == that.total;
    }

    @Override
    public int hashCode() {
        return ((state * 31 + permille) * 31 + done) * 31 + total;
    }
}
