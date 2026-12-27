package io.github.miguelsilvaporto.sccport.block;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PlacementGuessTest {

    private final Object world = new Object();
    private int undone;

    private void add(int x) {
        PlacementGuess.add(world, x, 5, 0, 1000L, () -> undone++);
    }

    @Test
    void takesBackOnlyWhatTheServerNeverConfirmed() {
        add(1);
        add(2);
        PlacementGuess.confirm(world, 1, 5, 0);
        PlacementGuess.confirm(new Object(), 2, 5, 0);
        PlacementGuess.tick(world, 1000L + PlacementGuess.WAIT_MILLIS - 1L);
        assertEquals(0, undone);
        PlacementGuess.tick(world, 1000L + PlacementGuess.WAIT_MILLIS);
        assertEquals(1, undone);
        PlacementGuess.tick(world, 1000L + 2L * PlacementGuess.WAIT_MILLIS);
        assertEquals(1, undone);
        assertEquals(0, PlacementGuess.open());
    }

    @Test
    void forgetsGuessesOfAWorldThatWasLeft() {
        add(3);
        PlacementGuess.tick(new Object(), 1L);
        assertEquals(0, PlacementGuess.open());
        PlacementGuess.tick(world, 1000L + PlacementGuess.WAIT_MILLIS);
        assertEquals(0, undone);
    }
}
