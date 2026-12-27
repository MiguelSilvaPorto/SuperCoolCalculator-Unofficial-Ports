package io.github.miguelsilvaporto.sccport.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ConnectorStatus;

class StageFillTest {

    @Test
    void vesselShowsContainerFillAndStartsWithoutStar() {
        StageFill fill = new StageFill();
        fill.update(ConnectorStatus.Reason.OK, 432L, 1728L, 1000L);
        assertTrue(fill.hasContainer());
        assertFalse(fill.endless());
        assertEquals(0.25F, fill.shownFill(), 1.0E-5F);
        assertFalse(fill.moved(1000L));
        assertEquals(0, fill.movedDir());
    }

    @Test
    void contentChangeMovesForTwoAndAHalfSeconds() {
        StageFill fill = new StageFill();
        fill.update(ConnectorStatus.Reason.OK, 432L, 1728L, 1000L);
        fill.update(ConnectorStatus.Reason.OK, 864L, 1728L, 5000L);
        assertEquals(1, fill.movedDir());
        assertTrue(fill.moved(5000L));
        assertTrue(fill.moved(7499L));
        assertFalse(fill.moved(7500L));
        assertEquals(0.28F, fill.shownFill(), 1.0E-5F);

        fill.update(ConnectorStatus.Reason.OK, 100L, 1728L, 8000L);
        assertEquals(-1, fill.movedDir());
        assertTrue(fill.moved(8000L));
        assertTrue(fill.moved(10499L));
        assertFalse(fill.moved(10500L));
    }

    @Test
    void noContainerOrRefusedShowsEmptyVesselAndNoStar() {
        StageFill fill = new StageFill();
        fill.update(ConnectorStatus.Reason.OK, 432L, 1728L, 1000L);
        float before = fill.shownFill();
        fill.update(ConnectorStatus.Reason.NO_CONTAINER, 432L, 1728L, 2000L);
        assertFalse(fill.hasContainer());
        assertFalse(fill.endless());
        assertFalse(fill.moved(2000L));
        assertTrue(fill.shownFill() < before);

        float beforeRefused = fill.shownFill();
        fill.update(ConnectorStatus.Reason.REFUSED, 10L, 100L, 3000L);
        assertFalse(fill.hasContainer());
        assertTrue(fill.shownFill() < beforeRefused);

        // Losing and regaining the container must not count the old amount as a content change.
        fill.update(ConnectorStatus.Reason.UNLOADED, 10L, 100L, 4000L);
        fill.update(ConnectorStatus.Reason.OK, 10L, 100L, 5000L);
        assertFalse(fill.moved(5000L));
    }

    @Test
    void capacityWithoutLimitShowsEndlessFill() {
        StageFill fill = new StageFill();
        fill.update(ConnectorStatus.Reason.OK, 5L, 0L, 1000L);
        assertTrue(fill.endless());
        assertEquals(0.55F, fill.shownFill(), 1.0E-5F);

        StageFill emptyEndless = new StageFill();
        emptyEndless.update(ConnectorStatus.Reason.OK, 0L, 0L, 1000L);
        assertTrue(emptyEndless.endless());
        assertEquals(0.0F, emptyEndless.shownFill(), 1.0E-5F);
    }

    @Test
    void easingApproachesTheRealLevel() {
        StageFill fill = new StageFill();
        fill.update(ConnectorStatus.Reason.OK, 0L, 100L, 1000L);
        fill.update(ConnectorStatus.Reason.OK, 100L, 100L, 2000L);
        float mid = fill.shownFill();
        assertTrue(mid > 0.0F && mid < 1.0F);
        for (int i = 0; i < 200; i++) {
            fill.update(ConnectorStatus.Reason.OK, 100L, 100L, 3000L + i);
        }
        assertEquals(1.0F, fill.shownFill(), 1.0E-4F);
    }
}
