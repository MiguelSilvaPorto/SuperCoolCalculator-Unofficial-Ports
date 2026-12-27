package io.github.miguelsilvaporto.sccport.block;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Parts that the client shows at once, before the server has answered. The server always answers a
 * successful placement with the data of the block, which confirms the guess. Without an answer the
 * placement was refused (protected ground, another player was faster) and the part disappears again.
 * Used by the client thread only.
 */
public final class PlacementGuess {

    public static final long WAIT_MILLIS = 3000L;

    private static final class Guess {

        final Object world;
        final int x;
        final int y;
        final int z;
        final long deadline;
        final Runnable undo;

        Guess(Object world, int x, int y, int z, long deadline, Runnable undo) {
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
            this.deadline = deadline;
            this.undo = undo;
        }
    }

    private static final List<Guess> OPEN = new ArrayList<Guess>();

    private PlacementGuess() {}

    public static void add(Object world, int x, int y, int z, long now, Runnable undo) {
        OPEN.add(new Guess(world, x, y, z, now + WAIT_MILLIS, undo));
    }

    /** The server has sent the block, what it says is right from here on. */
    public static void confirm(Object world, int x, int y, int z) {
        for (Iterator<Guess> it = OPEN.iterator(); it.hasNext();) {
            Guess guess = it.next();
            if (guess.world == world && guess.x == x && guess.y == y && guess.z == z) {
                it.remove();
            }
        }
    }

    /** Takes back what was never confirmed; guesses of a world that was left are only forgotten. */
    public static void tick(Object world, long now) {
        if (OPEN.isEmpty()) {
            return;
        }
        List<Guess> refused = new ArrayList<Guess>();
        for (Iterator<Guess> it = OPEN.iterator(); it.hasNext();) {
            Guess guess = it.next();
            if (guess.world != world) {
                it.remove();
            } else if (now - guess.deadline >= 0L) {
                it.remove();
                refused.add(guess);
            }
        }
        for (Guess guess : refused) {
            guess.undo.run();
        }
    }

    static int open() {
        return OPEN.size();
    }
}
