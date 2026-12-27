package io.github.miguelsilvaporto.sccport.craft;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.client.RecipeProgressState;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

class RecipeProgressTest {

    @Test
    void messageKeepsAllValuesAndIgnoresTooFewBytes() {
        RecipeProgress progress = new RecipeProgress(RecipeProgress.RUNNING, 437, 26000, 60802);
        ByteBuf buf = Unpooled.buffer();
        new RecipeProgressMessage(progress).toBytes(buf);
        RecipeProgressMessage read = new RecipeProgressMessage();
        read.fromBytes(buf);
        assertEquals(progress, read.progress());
        assertEquals(0, buf.readableBytes());
        read = new RecipeProgressMessage();
        read.fromBytes(Unpooled.wrappedBuffer(new byte[] { 1, 2 }));
        assertEquals(RecipeProgress.NONE, read.progress().state);
    }

    @Test
    void valuesStayInRange() {
        RecipeProgress wild = new RecipeProgress(99, 5000, 70, 10);
        assertEquals(RecipeProgress.NONE, wild.state);
        assertEquals(1000, wild.permille);
        assertEquals(10, wild.done);
        assertEquals(225, RecipeProgress.between(50, 400, 30000, 60000));
        assertEquals(50, RecipeProgress.between(50, 400, 0, 0));
    }

    @Test
    void sendsOnlyChangesAndAStateAtOnce() {
        RecipeProgressSender sender = new RecipeProgressSender();
        assertTrue(sender.due(running(10)));
        assertFalse(sender.due(running(10)));
        assertFalse(sender.due(running(11)));
        assertTrue(sender.due(new RecipeProgress(RecipeProgress.DONE, 1000, 5, 5)));
        assertFalse(sender.due(new RecipeProgress(RecipeProgress.DONE, 1000, 5, 5)));
        assertTrue(sender.due(running(0)));
        int sent = 0;
        for (int i = 1; i <= 50; i++) {
            sent += sender.due(running(i)) ? 1 : 0;
        }
        assertEquals(10, sent);
    }

    @Test
    void noticeCountsFromTheFirstDrawing() {
        RecipeProgressState state = new RecipeProgressState();
        assertNull(state.visible(0L));
        state.accept(running(500));
        assertNotNull(state.visible(100000L));
        state.accept(new RecipeProgress(RecipeProgress.DONE, 1000, 5, 5));
        assertNotNull(state.visible(200000L));
        assertNotNull(state.visible(203999L));
        assertNull(state.visible(204000L));
        state.accept(running(1));
        assertNotNull(state.visible(300000L));
        state.clear();
        assertNull(state.visible(300001L));
    }

    private static RecipeProgress running(int permille) {
        return new RecipeProgress(RecipeProgress.RUNNING, permille, 0, 0);
    }
}
