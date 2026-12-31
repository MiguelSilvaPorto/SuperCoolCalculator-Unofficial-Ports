package io.github.miguelsilvaporto.sccport.terminal.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import net.minecraft.client.resources.I18n;
import net.minecraft.client.resources.Locale;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.github.miguelsilvaporto.sccport.jobs.JobCatalog;
import io.github.miguelsilvaporto.sccport.jobs.JobDetailRequestMessage;
import io.github.miguelsilvaporto.sccport.jobs.JobDetailResponseMessage;
import io.github.miguelsilvaporto.sccport.jobs.JobsPanelLayout;
import io.github.miguelsilvaporto.sccport.order.OrderQueue;
import io.github.miguelsilvaporto.sccport.order.OrderQueueTestSupport;
import io.github.miguelsilvaporto.sccport.order.OrderServer;

/** Client strip, jobs window and server job-listing together, tick by tick. */
class JobListSyncTest {

    private static final int X = 2;
    private static final int Y = 64;
    private static final int Z = 0;
    private static final int SCREEN_W = 854;
    private static final int SCREEN_H = 480;
    private static final int PANEL_W = JobsPanelLayout.panelWidth(SCREEN_W);
    private static final int PANEL_H = JobsPanelLayout.panelHeight(SCREEN_H);
    private static final int PANEL_X = Math.max(2, Math.min(SCREEN_W - PANEL_W - 2, SCREEN_W / 2 - PANEL_W / 2));
    private static final int PANEL_Y = Math.max(2, Math.min(SCREEN_H - PANEL_H - 2, SCREEN_H / 2 - PANEL_H / 2));

    @BeforeAll
    static void installI18n() throws Exception {
        Locale locale = new Locale();
        Field mapField = Locale.class.getDeclaredField("field_135032_a");
        mapField.setAccessible(true);
        Map<String, String> messages = new HashMap<String, String>();
        InputStream stream = JobListSyncTest.class.getClassLoader()
            .getResourceAsStream("assets/scc_unofficial/lang/en_US.lang");
        assertNotNull(stream, "en_US language resource");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int read;
        while ((read = stream.read(buffer)) >= 0) {
            out.write(buffer, 0, read);
        }
        stream.close();
        for (String line : new String(out.toByteArray(), StandardCharsets.UTF_8).replace("\r\n", "\n")
            .split("\n")) {
            int equals = line.indexOf('=');
            if (equals > 0) {
                messages.put(line.substring(0, equals), line.substring(equals + 1));
            }
        }
        mapField.set(locale, messages);
        Field unicodeField = Locale.class.getDeclaredField("field_135029_d");
        unicodeField.setAccessible(true);
        unicodeField.setBoolean(locale, false);
        Field i18nField = I18n.class.getDeclaredField("i18nLocale");
        i18nField.setAccessible(true);
        i18nField.set(null, locale);
    }

    private static final class Sim {

        final OrderQueueTestSupport support;
        final JobStrip strip = new JobStrip();
        final JobsPanel panel = new JobsPanel();
        final JobPolling polling = new JobPolling();
        final List<JobDetailRequestMessage> outbox = new ArrayList<JobDetailRequestMessage>();
        final Deque<JobDetailResponseMessage> inbox = new ArrayDeque<JobDetailResponseMessage>();
        long now = 1000000L;

        Sim(OrderQueueTestSupport support) {
            this.support = support;
            support.capture.sent.clear();
            JobsPanel.setNowForTests(now);
            JobDetailsClient.setSinkForTests(new JobDetailsClient.Sink() {

                @Override
                public void send(JobDetailRequestMessage message) {
                    outbox.add(message);
                }
            });
            panel.setSource(JobDetailRequestMessage.VIA_TERMINAL, X, Y, Z);
            panel.setOnClose(null);
        }

        void close() {
            panel.close();
            JobDetailsClient.setSinkForTests(null);
            JobsPanel.setNowForTests(Long.MIN_VALUE);
        }

        static void threeOrders(OrderQueueTestSupport support) throws Exception {
            support.requestOrder(support.chestItem, 20);
            support.requestOrder(support.table, 16);
            support.requestOrder(support.stick, 64);
        }

        void requestTerminalOverview() {
            JobDetailsClient.requestOverview(X, Y, Z);
        }

        void processOutbox() {
            List<JobDetailRequestMessage> batch = new ArrayList<JobDetailRequestMessage>(outbox);
            outbox.clear();
            for (JobDetailRequestMessage message : batch) {
                OrderServer.enqueueJobRequest(support.player, message);
            }
            support.tickWorld(1);
            for (Iterator<IMessage> it = support.capture.sent.iterator(); it.hasNext();) {
                IMessage message = it.next();
                if (message instanceof JobDetailResponseMessage) {
                    JobDetailResponseMessage response = (JobDetailResponseMessage) message;
                    if (response.isValid()) {
                        inbox.add(response);
                    }
                    it.remove();
                }
            }
        }

        void deliverInbox() {
            while (!inbox.isEmpty()) {
                JobDetailResponseMessage response = inbox.poll();
                String overview = response.decodeOverview();
                String detail = response.decodeDetail();
                strip.update(overview);
                if (panel.isOpen()) {
                    panel.accept(response, overview, detail);
                }
            }
        }

        int countAsks(List<JobDetailRequestMessage> messages) {
            int count = 0;
            for (JobDetailRequestMessage message : messages) {
                if (message.getOp() == JobDetailRequestMessage.OP_ASK) {
                    count++;
                }
            }
            return count;
        }

        void clientTick() {
            now += 50L;
            JobsPanel.setNowForTests(now);
            deliverInbox();
            if (polling.tick(panel)) {
                requestTerminalOverview();
            }
        }

        /** One client tick and the following server tick; returns asks sent by the client. */
        int fullTick() {
            now += 50L;
            JobsPanel.setNowForTests(now);
            deliverInbox();
            int before = countAsks(outbox);
            if (polling.tick(panel)) {
                requestTerminalOverview();
            }
            int sent = countAsks(outbox) - before;
            processOutbox();
            return sent;
        }

        void pollOnce() {
            now += 1000L;
            JobsPanel.setNowForTests(now);
            deliverInbox();
            if (polling.tick(panel)) {
                requestTerminalOverview();
            }
        }

        void nextClientTick() {
            now += 50L;
            JobsPanel.setNowForTests(now);
            deliverInbox();
            if (polling.tick(panel)) {
                requestTerminalOverview();
            }
        }

        void openPanel() {
            panel.setSource(JobDetailRequestMessage.VIA_TERMINAL, X, Y, Z);
            panel.open(SCREEN_W / 2, SCREEN_H / 2, new Runnable() {

                @Override
                public void run() {
                    JobDetailsClient.stopAll(X, Y, Z);
                }
            }, strip.knownReport(), SCREEN_W, SCREEN_H);
            panel.refresh(true);
        }

        void clickRowOp(long id, int op) {
            int index = panel.shownIndexOf(id);
            assertTrue(index >= 0, "job " + id + " is shown");
            int rowY = PANEL_Y + JobsPanelLayout.TOP + index * JobsPanelLayout.ROW_H;
            int buttonsX = PANEL_X + PANEL_W - 14 - 4 * 14;
            int slot = op == 3 ? 0 : (op == 4 ? 1 : (op == 2 ? 2 : 3));
            int clickX = buttonsX + slot * 14 + 6;
            int clickY = rowY + 12 + 6;
            assertTrue(panel.mouseClicked(clickX, clickY, 0), "click on op " + op + " of job " + id);
        }
    }

    private Sim setupThreeOrders() throws Exception {
        OrderQueueTestSupport support = new OrderQueueTestSupport().start();
        Sim sim = new Sim(support);
        try {
            Sim.threeOrders(support);
            return sim;
        } catch (Throwable e) {
            sim.close();
            support.close();
            if (e instanceof Exception) {
                throw (Exception) e;
            }
            throw new RuntimeException(e);
        }
    }

    private static void close(Sim sim, OrderQueueTestSupport support) throws Exception {
        try {
            sim.close();
        } finally {
            support.close();
        }
    }

    @Test
    void windowShowsStripOrdersAtOnceAtEveryOffset() throws Exception {
        for (int offset = 0; offset <= 20; offset++) {
            Sim sim = setupThreeOrders();
            try {
                OrderQueueTestSupport support = sim.support;
                sim.requestTerminalOverview();
                sim.processOutbox();
                sim.deliverInbox();
                assertEquals(3, sim.strip.size(), "strip knows three orders at offset " + offset);
                for (int t = 0; t < offset; t++) {
                    sim.fullTick();
                }
                sim.openPanel();
                assertEquals(3, sim.panel.shownCount(), "window opens with strip orders at offset " + offset);
                assertEquals(3, sim.panel.jobCount(), "window keeps three jobs at offset " + offset);
                sim.fullTick();
                sim.fullTick();
                assertEquals(3, sim.panel.shownCount(), "window still shows three orders at offset " + offset);
                assertFalse(
                    "scc.gui.jobs.loading".equals(sim.panel.emptyListKey()),
                    "window is not loading when strip knows the orders at offset " + offset);
                assertNotNull(support.player);
            } finally {
                close(sim, sim.support);
            }
        }
    }

    @Test
    void reopenedWindowShowsLoadingThenAnswersAtEveryOffset() throws Exception {
        for (int offset = 0; offset <= 20; offset++) {
            Sim sim = setupThreeOrders();
            try {
                OrderQueueTestSupport support = sim.support;
                sim.requestTerminalOverview();
                sim.processOutbox();
                sim.deliverInbox();
                assertEquals(3, sim.strip.size(), "old session knew three orders at offset " + offset);
                sim.strip.clear();
                sim.polling.reset();
                support.world.time += offset;
                sim.requestTerminalOverview();
                sim.openPanel();
                assertEquals(0, sim.panel.shownCount(), "window starts empty at offset " + offset);
                assertEquals(
                    "scc.gui.jobs.loading",
                    sim.panel.emptyListKey(),
                    "window says loading, never no orders, before the first answer at offset " + offset);
                int waited = 0;
                while (sim.panel.shownCount() < 3 && waited < 30) {
                    sim.fullTick();
                    waited++;
                }
                assertEquals(3, sim.panel.shownCount(), "orders arrive at offset " + offset + " after " + waited);
                assertTrue(waited <= 12, "orders arrive quickly at offset " + offset + " (waited " + waited + ")");
            } finally {
                close(sim, sim.support);
            }
        }
    }

    @Test
    void onlyTheOpenPanelAsksWhileOpen() throws Exception {
        Sim sim = setupThreeOrders();
        try {
            sim.requestTerminalOverview();
            sim.processOutbox();
            sim.deliverInbox();
            sim.openPanel();
            int asks = sim.countAsks(sim.outbox);
            for (int t = 0; t < 60; t++) {
                asks += sim.fullTick();
            }
            assertTrue(asks >= 2, "the open panel still polls the server");
            assertTrue(asks <= 5, "only one place asks while the window is open, got " + asks + " asks");
        } finally {
            close(sim, sim.support);
        }
    }

    @Test
    void clickActionsShowTheirResultOnTheNextTick() throws Exception {
        Sim sim = setupThreeOrders();
        try {
            OrderQueueTestSupport support = sim.support;
            sim.requestTerminalOverview();
            sim.processOutbox();
            sim.deliverInbox();
            sim.openPanel();
            sim.fullTick();
            sim.fullTick();
            assertEquals(3, sim.panel.shownCount());
            List<OrderQueue.Entry> queued = OrderQueue.queued(support.world);
            assertEquals(2, queued.size());
            long tableId = queued.get(0)
                .id();
            long stickId = queued.get(1)
                .id();
            assertTrue(
                sim.panel.shownStatuses()
                    .get(sim.panel.shownIndexOf(tableId))
                    .contains("#1"),
                "table starts at queue place 1");
            assertTrue(
                sim.panel.shownStatuses()
                    .get(sim.panel.shownIndexOf(stickId))
                    .contains("#2"),
                "stick starts at queue place 2");

            // Move stick up. A poll goes to the server in the same tick before the click, so a stale overview cache
            // must not hide the result.
            sim.pollOnce();
            sim.clickRowOp(stickId, JobDetailRequestMessage.OP_UP);
            sim.processOutbox();
            sim.nextClientTick();
            assertEquals(
                stickId,
                OrderQueue.queued(support.world)
                    .get(0)
                    .id(),
                "server moved the stick before the table");
            assertTrue(
                sim.panel.shownStatuses()
                    .get(sim.panel.shownIndexOf(stickId))
                    .contains("#1"),
                "panel shows the move on the next tick");
            sim.nextClientTick();

            // Pause the queued stick; the next tick shows it paused without waiting for a poll.
            sim.pollOnce();
            sim.clickRowOp(stickId, JobDetailRequestMessage.OP_PAUSE);
            sim.processOutbox();
            sim.nextClientTick();
            assertTrue(
                OrderQueue.find(support.world, stickId)
                    .paused(),
                "server paused the stick");
            assertEquals(
                "Paused",
                sim.panel.shownStatuses()
                    .get(sim.panel.shownIndexOf(stickId)));
            sim.nextClientTick();

            // Cancel the queued table; the next tick removes it from server, panel and leaves items untouched.
            long logsBefore = support.count(support.log);
            sim.pollOnce();
            sim.clickRowOp(tableId, JobDetailRequestMessage.OP_CANCEL);
            sim.processOutbox();
            sim.nextClientTick();
            assertEquals(null, OrderQueue.find(support.world, tableId), "server cancelled the table");
            assertEquals(-1, sim.panel.shownIndexOf(tableId), "panel removed the cancelled table");
            assertEquals(2, sim.panel.shownCount(), "panel shows two remaining orders");
            assertEquals(logsBefore, support.count(support.log), "cancelling a queued order touches no items");
        } finally {
            close(sim, sim.support);
        }
    }

    private static void assertPlace(Sim sim, long id, int place) {
        int index = sim.panel.shownIndexOf(id);
        assertTrue(index >= 0, "job " + id + " is shown");
        String status = sim.panel.shownStatuses()
            .get(index);
        assertTrue(status.contains("#" + place), "job " + id + " is at queue place " + place + ": " + status);
    }

    private static void resetJobsView() throws Exception {
        Field sort = JobsPanel.class.getDeclaredField("sort");
        sort.setAccessible(true);
        sort.setInt(null, 0);
        Field onlyWaiting = JobsPanel.class.getDeclaredField("onlyWaiting");
        onlyWaiting.setAccessible(true);
        onlyWaiting.setBoolean(null, false);
    }

    @Test
    void queuePlaceComesFromTheServerWhateverTheSortingAndFilterAndMove() throws Exception {
        Sim sim = setupThreeOrders();
        try {
            sim.requestTerminalOverview();
            sim.processOutbox();
            sim.deliverInbox();
            sim.openPanel();
            sim.fullTick();
            sim.fullTick();
            assertEquals(3, sim.panel.shownCount());
            List<OrderQueue.Entry> queued = OrderQueue.queued(sim.support.world);
            long tableId = queued.get(0)
                .id();
            long stickId = queued.get(1)
                .id();
            assertPlace(sim, tableId, 1);
            assertPlace(sim, stickId, 2);

            for (int s = 0; s < 3; s++) {
                assertTrue(sim.panel.mouseClicked(PANEL_X + 8 + 68, PANEL_Y + 19 + 7, 0), "sort button");
                assertPlace(sim, tableId, 1);
                assertPlace(sim, stickId, 2);
            }
            assertTrue(sim.panel.mouseClicked(PANEL_X + 148 + 68, PANEL_Y + 19 + 7, 0), "filter button");
            assertPlace(sim, tableId, 1);
            assertPlace(sim, stickId, 2);

            sim.pollOnce();
            sim.clickRowOp(stickId, JobDetailRequestMessage.OP_UP);
            sim.processOutbox();
            sim.nextClientTick();
            assertPlace(sim, stickId, 1);
            assertPlace(sim, tableId, 2);

            sim.pollOnce();
            sim.clickRowOp(stickId, JobDetailRequestMessage.OP_DOWN);
            sim.processOutbox();
            sim.nextClientTick();
            assertPlace(sim, tableId, 1);
            assertPlace(sim, stickId, 2);
        } finally {
            resetJobsView();
            close(sim, sim.support);
        }
    }

    @Test
    void cancelAllFromButtonClearsServerItemsWindowAndStrip() throws Exception {
        OrderQueueTestSupport support = new OrderQueueTestSupport().start();
        Sim sim = new Sim(support);
        try {
            support.requestOrder(support.chestItem, 20);
            support.requestOrder(support.table, 16);
            assertEquals(
                1,
                OrderQueue.queued(support.world)
                    .size(),
                "one order waits");
            assertEquals(
                2,
                JobCatalog.list(support.world, support.view(), false)
                    .size(),
                "one runs and one waits");
            sim.requestTerminalOverview();
            sim.processOutbox();
            sim.deliverInbox();
            assertEquals(2, sim.strip.size(), "strip shows both orders");
            sim.openPanel();
            sim.fullTick();
            sim.fullTick();
            assertEquals(2, sim.panel.shownCount(), "window shows both orders before cancel all");

            int clickX = PANEL_X + 8 + 65;
            int clickY = PANEL_Y + PANEL_H - 22 + 8;
            assertTrue(sim.panel.mouseClicked(clickX, clickY, 0), "cancel all button clicked");
            boolean stopRequested = false;
            for (JobDetailRequestMessage message : sim.outbox) {
                if (message.getOp() == JobDetailRequestMessage.OP_STOP_ALL) {
                    stopRequested = true;
                }
            }
            assertTrue(stopRequested, "button sends cancel all to the server");
            sim.processOutbox();
            sim.nextClientTick();

            assertTrue(
                JobCatalog.list(support.world, support.view(), false)
                    .isEmpty(),
                "both orders gone");
            assertTrue(
                OrderQueue.entries(support.world)
                    .isEmpty(),
                "queue empty");
            assertEquals(256L, support.count(support.log), "all logs back");
            assertEquals(0L, support.count(support.chestItem));
            assertEquals(0L, support.count(support.table));
            assertEquals(0, sim.panel.shownCount());
            assertEquals(0, sim.panel.jobCount());
            assertTrue(sim.panel.hasAnswer(), "window accepted the empty server answer");
            assertEquals(0, sim.strip.size());
            assertTrue(sim.strip.isEmpty(), "strip empty");
        } finally {
            close(sim, support);
        }
    }

    @Test
    void emptyOverviewAnsweredEvenWhenTheHashIsZero() throws Exception {
        OrderQueueTestSupport support = new OrderQueueTestSupport().start();
        Sim sim = new Sim(support);
        try {
            sim.requestTerminalOverview();
            sim.openPanel();
            sim.processOutbox();
            sim.nextClientTick();
            assertTrue(sim.panel.hasAnswer(), "an empty answer is still an answer and stops loading");
            assertEquals("scc.gui.jobs.none", sim.panel.emptyListKey(), "an empty server answer stops loading");
            assertEquals(0, sim.panel.shownCount());
        } finally {
            close(sim, support);
        }
    }
}
