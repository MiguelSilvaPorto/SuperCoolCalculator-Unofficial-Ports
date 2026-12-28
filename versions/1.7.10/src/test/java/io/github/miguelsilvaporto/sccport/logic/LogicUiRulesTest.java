package io.github.miguelsilvaporto.sccport.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.List;

import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.logic.client.LogicEditorRules;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGuiScale;

class LogicUiRulesTest {

    @Test
    void editorConstantsKeepOriginalSizesColorsAndZoom() {
        assertEquals(120, LogicEditorRules.PAL_W);
        assertEquals(168, LogicEditorRules.INS_W);
        assertEquals(12, LogicEditorRules.RAIL);
        assertEquals(13, LogicEditorRules.STATUS_H);
        assertEquals(112, LogicEditorRules.NODE_W);
        assertEquals(14, LogicEditorRules.HEAD);
        assertEquals(11, LogicEditorRules.ROW);
        assertEquals(21, LogicEditorRules.ITEM_H);
        assertEquals(18, LogicEditorRules.BIG_H);
        assertEquals(24, LogicEditorRules.GRID);
        assertEquals(15, LogicEditorRules.PAL_ROW);
        assertEquals(30, LogicEditorRules.TPL_ROW);
        assertEquals(24, LogicEditorRules.LIB_ROW);
        assertEquals(84, LogicEditorRules.CHAIN_CELL);
        assertEquals(52, LogicEditorRules.CHAIN_H);
        assertEquals(0.3D, LogicEditorRules.MIN_ZOOM);
        assertEquals(2.0D, LogicEditorRules.MAX_ZOOM);
        assertEquals(1.15D, LogicEditorRules.ZOOM_IN);
        assertEquals(450L, LogicEditorRules.SAVE_DELAY_MS);
        assertEquals(6281464, LogicEditorRules.kindRgb(LogicPlan.Kind.SOURCE));
        assertEquals(11832575, LogicEditorRules.kindRgb(LogicPlan.Kind.LOGIC));
        assertEquals(15909198, LogicEditorRules.kindRgb(LogicPlan.Kind.ACTION));
        assertEquals(8118415, LogicEditorRules.kindRgb(LogicPlan.Kind.ROUTE));
        assertEquals(13220234, LogicEditorRules.kindRgb(LogicPlan.Kind.NOTE));
    }

    @Test
    void nodeGeometrySnapsClampsAndFits() {
        LogicPlan plan = new LogicPlan();
        LogicPlan.Node stock = new LogicPlan.Node(1, "stock", 3, 5);
        LogicPlan.Node compare = new LogicPlan.Node(2, "compare", 40, 40);
        LogicPlan.Node note = new LogicPlan.Node(3, "note", -20, -30);
        LogicPlan.Node display = new LogicPlan.Node(4, "display", 90, 60);
        plan.nodes.add(stock);
        plan.nodes.add(compare);
        plan.nodes.add(note);
        plan.nodes.add(display);
        assertTrue(LogicEditorRules.hasItem(stock));
        assertTrue(LogicEditorRules.hasSummary(compare));
        assertTrue(LogicEditorRules.hasSummary(note) == false);
        assertEquals(17 + LogicEditorRules.ITEM_H, LogicEditorRules.bodyTop(stock));
        assertEquals(17 + LogicEditorRules.BIG_H, LogicEditorRules.bodyTop(display));
        assertEquals(LogicEditorRules.NODE_W, LogicEditorRules.nodeWidth(compare));
        assertEquals(17 + LogicEditorRules.BIG_H + 11 + 3, LogicEditorRules.nodeHeight(display, 0));
        assertTrue(LogicEditorRules.nodeHeight(note, 3) > LogicEditorRules.nodeHeight(note, 1));
        assertEquals(LogicEditorRules.noteHeight(1), LogicEditorRules.nodeHeight(note, 1));
        assertEquals(compare.y + LogicEditorRules.bodyTop(compare) + 5, LogicEditorRules.portY(compare, 0));
        assertEquals(compare.y + LogicEditorRules.bodyTop(compare) + 11 + 5, LogicEditorRules.portY(compare, 1));
        assertEquals(stock.y + LogicEditorRules.bodyTop(stock) + 5, LogicEditorRules.portY(stock, 0));

        assertEquals(8, LogicEditorRules.snap(6.0D));
        assertEquals(-4, LogicEditorRules.snap(-6.0D));
        assertEquals(20000, LogicEditorRules.clampCoord(50000));
        assertEquals(-20000, LogicEditorRules.clampCoord(-50000));
        assertEquals(0, LogicEditorRules.clampCoord(0));
        assertEquals(LogicEditorRules.MIN_ZOOM, LogicEditorRules.clampZoom(0.01D));
        assertEquals(LogicEditorRules.MAX_ZOOM, LogicEditorRules.clampZoom(99D));
        assertEquals(LogicEditorRules.ZOOM_IN, LogicEditorRules.zoomStep(1.0D, 1D));
        assertEquals(1.0D / 1.15D, LogicEditorRules.zoomStep(1.0D, -1D), 1.0E-9D);
        assertEquals(LogicEditorRules.MAX_ZOOM, LogicEditorRules.zoomStep(LogicEditorRules.MAX_ZOOM, 1D));
        assertEquals(LogicEditorRules.MIN_ZOOM, LogicEditorRules.zoomStep(LogicEditorRules.MIN_ZOOM, -1D));
        assertEquals(6.0D, LogicEditorRules.portHitRadius(1.0D));
        assertEquals(12.0D, LogicEditorRules.portHitRadius(0.5D));

        java.util.function.ToIntFunction<LogicPlan.Node> oneLine = new java.util.function.ToIntFunction<LogicPlan.Node>() {

            @Override
            public int applyAsInt(LogicPlan.Node node) {
                return 1;
            }
        };
        int[] port = LogicEditorRules
            .portAt(plan.nodes, compare.x + 2, LogicEditorRules.portY(compare, 0), 1.0D, oneLine);
        assertNotNull(port);
        assertEquals(2, port[0]);
        assertEquals(0, port[1]);
        assertEquals(0, port[2]);
        int[] out = LogicEditorRules.portAt(
            plan.nodes,
            compare.x + LogicEditorRules.NODE_W - 2,
            LogicEditorRules.portY(compare, 0),
            1.0D,
            oneLine);
        assertNotNull(out);
        assertEquals(1, out[2]);
        assertEquals(compare, LogicEditorRules.nodeAt(plan.nodes, 45, 45, oneLine));
        assertNull(LogicEditorRules.nodeAt(plan.nodes, 500, 500, oneLine));
        assertTrue(LogicEditorRules.intersects(0, 0, 10, 10, 5, 5, 10, 10));
        assertFalse(LogicEditorRules.intersects(0, 0, 10, 10, 20, 20, 5, 5));

        double[] fitted = LogicEditorRules.fit(plan.nodes, 300, 180, 2.0D, oneLine);
        assertTrue(fitted[0] >= LogicEditorRules.MIN_ZOOM && fitted[0] <= 2.0D);
        double[] idle = LogicEditorRules.zoomAround(1.0D, 10.0D, 20.0D, 150.0D, 90.0D, 200.0D, 100.0D, 1D);
        assertTrue(idle[0] > 1.0D);
        double worldX = (200.0D - 150.0D - 10.0D) / 1.0D;
        double worldY = (100.0D - 90.0D - 20.0D) / 1.0D;
        assertEquals(worldX, (200.0D - 150.0D - idle[1]) / idle[0], 1.0E-6D);
        assertEquals(worldY, (100.0D - 90.0D - idle[2]) / idle[0], 1.0E-6D);
    }

    @Test
    void linkValidationCoversRouteMismatchReplacementAndCycles() {
        LogicPlan plan = new LogicPlan();
        LogicPlan.Node stock = new LogicPlan.Node(1, "stock", 0, 0);
        LogicPlan.Node compare = new LogicPlan.Node(2, "compare", 0, 0);
        LogicPlan.Node not = new LogicPlan.Node(3, "not", 0, 0);
        LogicPlan.Node route = new LogicPlan.Node(4, "route", 0, 0);
        LogicPlan.Node order = new LogicPlan.Node(5, "order", 0, 0);
        plan.nodes.add(stock);
        plan.nodes.add(compare);
        plan.nodes.add(not);
        plan.nodes.add(route);
        plan.nodes.add(order);
        assertNull(LogicEditorRules.linkError(plan, stock, 0, compare, 0));
        assertEquals("link", LogicEditorRules.linkError(plan, stock, 0, stock, 0));
        assertEquals("link", LogicEditorRules.linkError(plan, stock, 9, compare, 0));
        assertEquals("link", LogicEditorRules.linkError(plan, stock, 0, compare, 9));
        assertEquals("routelink", LogicEditorRules.linkError(plan, route, 0, compare, 0));
        assertEquals("routelink", LogicEditorRules.linkError(plan, stock, 0, order, 2));
        assertNull(LogicEditorRules.linkError(plan, route, 0, order, 2));
        plan.links.add(new LogicPlan.Link(1, 0, 2, 0));
        // A second link into the same input replaces the first one.
        assertNull(LogicEditorRules.linkError(plan, stock, 0, compare, 0));
        plan.links.clear();
        plan.links.add(new LogicPlan.Link(2, 0, 3, 0));
        assertEquals("cycle", LogicEditorRules.linkError(plan, not, 0, compare, 0));
    }

    @Test
    void logicItemKeyEncodesItemsDamageNbtAndFluids() {
        ItemKey plain = ItemKey.of(LogicTestSupport.stack(LogicTestSupport.RUBY, 1));
        assertEquals("logic_test:ruby", LogicItemKey.encodeItem(plain));
        LogicItemKey decoded = LogicItemKey.decode("logic_test:ruby");
        assertNotNull(decoded);
        assertTrue(decoded.isItem());
        assertEquals(plain, decoded.item());
        assertEquals("logic_test:ruby", decoded.registryName());
        assertEquals("logic_test", decoded.namespace());
        assertEquals("logic_test:ruby", decoded.encode());
        LogicItemKey damaged = LogicItemKey.decode("logic_test:ruby|7");
        assertNotNull(damaged);
        assertEquals(
            7,
            damaged.item()
                .getDamage());
        LogicItemKey bad = LogicItemKey.decode("bad");
        assertNull(bad);
        assertNull(LogicItemKey.decode(""));
        assertNull(LogicItemKey.decode("|1"));
        assertNull(LogicItemKey.decode("logic_test:ruby||badbase64!!"));
        LogicItemKey withNbt = LogicItemKey.decode("logic_test:ruby|2|" + encodeNbt());
        assertNotNull(withNbt);
        assertNotNull(withNbt.item());
        assertEquals(
            2,
            withNbt.item()
                .getDamage());
        assertNotNull(
            withNbt.item()
                .getTag());
        assertTrue(
            withNbt.item()
                .getTag()
                .hasKey("k"));
        // display helpers never throw for missing keys
        assertNotNull(decoded.display());
        assertNotNull(decoded.displayName());
        assertNull(LogicItemKey.decode("missingmod:item"));
        assertNull(LogicItemKey.decode("fluid:not_a_real_fluid"));
        assertNull(LogicItemKey.ofStack(null));
        assertNull(LogicItemKey.decode("logic_test:ruby|notanumber"));
    }

    private static String encodeBase64(String text) {
        return java.util.Base64.getEncoder()
            .encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }

    private static String encodeNbt() {
        try {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("k", "v");
            java.io.ByteArrayOutputStream array = new java.io.ByteArrayOutputStream();
            net.minecraft.nbt.CompressedStreamTools.write(tag, new java.io.DataOutputStream(array));
            return java.util.Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(array.toByteArray());
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void logicPayloadChunksLargeTextsAndRejectsOversize() {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 1200; i++) {
            text.append("SCCLOGIC1 line ")
                .append(i)
                .append('\n');
        }
        String body = text.toString();
        String extra = "live\nmachines minecraft:furnace";
        List<LogicPayload> chunks = LogicPayload.createChunks(1, 2, 3, LogicPayload.LIVE, body, extra, 77);
        assertTrue(chunks.size() > 1);
        StringBuilder data = new StringBuilder();
        for (LogicPayload chunk : chunks) {
            assertEquals(77, chunk.id());
            assertEquals(LogicPayload.LIVE, chunk.mode());
            assertEquals(1, chunk.x());
            assertEquals(2, chunk.y());
            assertEquals(3, chunk.z());
            assertTrue(chunk.isValid());
            data.append(chunk.data());
        }
        String[] decoded = LogicPayload.decodeBody(data.toString());
        assertNotNull(decoded);
        assertEquals(body, decoded[0]);
        assertEquals(extra, decoded[1]);
        assertNull(LogicPayload.decodeBodyTextOnly(data.toString()));
        assertEquals(body, LogicPayload.decodeBodyTextOnly(base64(LogicPayload.serializeBody(body, ""))));
        assertNull(LogicPayload.decodeBody(null));
        assertNull(LogicPayload.decodeBody("not base64 !!"));
        assertNull(LogicPayload.decodeBody(base64(LogicPayload.serializeBody(new String(new char[98305]), ""))));
        assertNull(LogicPayload.decodeBody(base64(LogicPayload.serializeBody("text", new String(new char[140001])))));
        List<LogicPayload> clamped = LogicPayload
            .createChunks(0, 0, 0, LogicPayload.OPEN, new String(new char[98305]), "x", 5);
        assertTrue(clamped.size() > 1);
        assertTrue(
            clamped.get(0)
                .isValid());
        assertEquals(
            LogicPayload.OPEN,
            clamped.get(0)
                .mode());
        assertTrue(LogicPayload.nextId() > 0);

        List<LogicEditPayload> edit = LogicEditPayload.createChunks(4, 5, 6, LogicEditPayload.SAVE, body, 99);
        assertTrue(edit.size() > 1);
        StringBuilder editData = new StringBuilder();
        for (LogicEditPayload chunk : edit) {
            assertEquals(4, chunk.x());
            assertEquals(5, chunk.y());
            assertEquals(6, chunk.z());
            assertEquals(LogicEditPayload.SAVE, chunk.mode());
            assertEquals(99, chunk.id());
            assertTrue(chunk.isValid());
            editData.append(chunk.data());
        }
        assertEquals(body, LogicEditPayload.decodeTextOnly(editData.toString()));
        assertNull(LogicEditPayload.decodeTextOnly("not base64!!"));
        assertNull(
            LogicEditPayload.decodeTextOnly(base64(LogicEditPayload.serializeText(new String(new char[98305])))));
        for (int mode = 0; mode <= 3; mode++) {
            assertEquals(
                1,
                LogicEditPayload.createChunks(0, 0, 0, mode, "x", 1)
                    .size());
        }
        assertNotNull(LogicPayload.createChunks(0, 0, 0, 0, null, null, 1));
        assertNotNull(LogicEditPayload.createChunks(0, 0, 0, 0, null, 1));
    }

    private static String base64(byte[] data) {
        return java.util.Base64.getEncoder()
            .encodeToString(data);
    }

    @Test
    void sccGuiScaleFitsEveryDisplayAndScaleCombination() {
        int[][] displays = { { 854, 480 }, { 1280, 720 }, { 1366, 768 }, { 1920, 1080 }, { 2560, 1440 }, { 3840, 2160 },
            { 1024, 768 } };
        for (int[] display : displays) {
            for (int gui = 1; gui <= 4; gui++) {
                int fit = SccGuiScale
                    .fittingFor(display[0], display[1], 336, 216, SccGuiScale.maxFor(display[0], display[1]));
                assertTrue(fit >= 1 && fit <= SccGuiScale.maxFor(display[0], display[1]));
                int wanted = SccGuiScale.wantedFor(display[0], display[1], 336, 216, gui);
                assertTrue(wanted == 0 || wanted <= gui);
            }
        }
        assertEquals(1, SccGuiScale.maxFor(300, 200));
        assertEquals(2, SccGuiScale.maxFor(640, 480));
    }
}
