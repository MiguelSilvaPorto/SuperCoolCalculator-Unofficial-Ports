package io.github.miguelsilvaporto.sccport.terminal.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.resources.Locale;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;
import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;

/** Records every depth passed to the common item overlay helper, without a GL context. */
class SccGuiDepthTest {

    private static final class Call {

        final String kind;
        final float z;
        final int color;
        final int height;
        final String text;

        Call(String kind, float z, int color, int height, String text) {
            this.kind = kind;
            this.z = z;
            this.color = color;
            this.height = height;
            this.text = text;
        }
    }

    private static final class State {

        final float z;
        final boolean lighting;
        final boolean depth;

        State(float z, boolean lighting, boolean depth) {
            this.z = z;
            this.lighting = lighting;
            this.depth = depth;
        }
    }

    private static final class RecorderLayer implements SccGui.Layer {

        final List<Call> calls = new ArrayList<Call>();
        final Deque<State> states = new ArrayDeque<State>();
        final Deque<Float> zStack = new ArrayDeque<Float>();
        final Deque<Float> matrixZ = new ArrayDeque<Float>();
        float z;
        boolean lighting = true;
        boolean depth = true;
        int saves;
        int restores;
        int pushes;
        int pops;
        int matrixPushes;
        int matrixPops;
        int enableSaves;
        int enableRestores;

        void addRect(int color, int height) {
            calls.add(new Call("rect", z, color, height, ""));
        }

        void addText(String text) {
            calls.add(new Call("text", z, 0, 0, text));
        }

        @Override
        public void save() {
            saves++;
            states.push(new State(z, lighting, depth));
        }

        @Override
        public void restore() {
            restores++;
            State state = states.pop();
            z = state.z;
            lighting = state.lighting;
            depth = state.depth;
        }

        @Override
        public void push() {
            pushes++;
            zStack.push(Float.valueOf(z));
        }

        @Override
        public void translateZ(float amount) {
            z += amount;
        }

        @Override
        public void pop() {
            pops++;
            z = zStack.pop()
                .floatValue();
        }

        @Override
        public void lighting(boolean enabled) {
            lighting = enabled;
            calls.add(new Call("lighting", z, enabled ? 1 : 0, 0, ""));
        }

        @Override
        public void pushMatrix() {
            matrixPushes++;
            matrixZ.push(Float.valueOf(z));
        }

        @Override
        public void translate(float x, float y, float amount) {
            z += amount;
        }

        @Override
        public void scale(float x, float y, float amount) {}

        @Override
        public void popMatrix() {
            matrixPops++;
            z = matrixZ.pop()
                .floatValue();
        }

        @Override
        public void saveEnable() {
            enableSaves++;
        }

        @Override
        public void alphaTest(boolean enabled) {
            calls.add(new Call("alpha", z, enabled ? 1 : 0, 0, ""));
        }

        @Override
        public void restoreEnable() {
            enableRestores++;
        }

        @Override
        public void drawRect(int left, int top, int right, int bottom, int color) {
            addRect(color, bottom - top);
        }

        @Override
        public void standardLighting(boolean enabled) {
            lighting = enabled;
            calls.add(new Call("standardLighting", z, enabled ? 1 : 0, 0, ""));
        }

        @Override
        public void depthTest(boolean enabled) {
            depth = enabled;
            calls.add(new Call("depth", z, enabled ? 1 : 0, 0, ""));
        }

        @Override
        public void color(float r, float g, float b, float a) {
            calls.add(new Call("color", z, 0, 0, ""));
        }

        List<Call> rectsAt(float depthValue) {
            List<Call> result = new ArrayList<Call>();
            for (Call call : calls) {
                if ("rect".equals(call.kind) && call.z == depthValue) {
                    result.add(call);
                }
            }
            return result;
        }
    }

    private static final class RecordingFont extends FontRenderer {

        RecorderLayer layer;

        RecordingFont() {
            super(null, new ResourceLocation("textures/font/ascii.png"), null, false);
        }

        static RecordingFont create(RecorderLayer layer) throws Exception {
            RecordingFont font = (RecordingFont) SecurityTestSupport.UNSAFE.allocateInstance(RecordingFont.class);
            font.layer = layer;
            return font;
        }

        @Override
        public int getStringWidth(String text) {
            return text == null ? 0 : text.length() * 6;
        }

        @Override
        public String trimStringToWidth(String text, int width) {
            return text;
        }

        @Override
        public String trimStringToWidth(String text, int width, boolean reverse) {
            return text;
        }

        @Override
        public int drawString(String text, int x, int y, int color) {
            return drawString(text, x, y, color, false);
        }

        @Override
        public int drawString(String text, int x, int y, int color, boolean shadow) {
            layer.addText(text);
            return 0;
        }

        @Override
        public int drawStringWithShadow(String text, int x, int y, int color) {
            layer.addText(text);
            return 0;
        }
    }

    private static void assertBalanced(RecorderLayer layer) {
        assertEquals(0.0F, layer.z);
        assertTrue(layer.lighting, "lighting is restored to the state before the overlay");
        assertTrue(layer.depth, "depth test is restored to the state before the overlay");
        assertEquals(layer.saves, layer.restores, "save/restore pairs");
        assertEquals(layer.pushes, layer.pops, "matrix push/pop pairs");
        assertEquals(layer.matrixPushes, layer.matrixPops, "count matrix push/pop pairs");
        assertEquals(layer.enableSaves, layer.enableRestores, "alpha enable save/restore pairs");
    }

    @Test
    void helperDrawsAt260AboveAnItemAndRestoresAllState() {
        RecorderLayer layer = new RecorderLayer();
        SccGui.setLayerForTests(layer);
        try {
            final float[] drawnAt = new float[1];
            SccGui.aboveItem(new Runnable() {

                @Override
                public void run() {
                    drawnAt[0] = layer.z;
                    assertFalse(layer.lighting, "overlay is drawn with lighting off");
                }
            });
            assertEquals(SccGui.ITEM_OVERLAY_Z, drawnAt[0]);
            assertBalanced(layer);

            SccGui.aboveItem(SccGui.DIALOG_ITEM_Z, new Runnable() {

                @Override
                public void run() {
                    drawnAt[0] = layer.z;
                }
            });
            assertEquals(SccGui.DIALOG_ITEM_Z + 60.0F, drawnAt[0]);
            assertBalanced(layer);
        } finally {
            SccGui.setLayerForTests(null);
        }
    }

    @Test
    void countsAndCraftBadgesAreRecordedAboveTheirItems() throws Exception {
        RecorderLayer layer = new RecorderLayer();
        SccGui.setLayerForTests(layer);
        try {
            RecordingFont font = RecordingFont.create(layer);
            SccGui.count(font, 0, 0, "12", true);
            assertTrue(hasTextAt(layer, "12", 260.0F), "normal count is at 260: " + describe(layer, "text", "12"));
            assertBalanced(layer);

            layer.calls.clear();
            SccGui.countAt(font, 0, 0, "12", true, SccGui.COUNT_TEXT, SccGui.DIALOG_ITEM_Z);
            assertTrue(hasTextAt(layer, "12", 360.0F), "dialog count is at 360: " + describe(layer, "text", "12"));
            assertBalanced(layer);

            layer.calls.clear();
            SccGui.craftBadgeAt(5, 5);
            assertEquals(
                3,
                layer.rectsAt(260.0F)
                    .size(),
                "badge rects are at 260");
            assertTrue(
                layer.rectsAt(0.0F)
                    .isEmpty(),
                "badge is not drawn at the base depth");
            assertBalanced(layer);
        } finally {
            SccGui.setLayerForTests(null);
        }
    }

    @Test
    void theStripDrawsItsCountVeilAndBarsAboveTheItem() throws Exception {
        installI18n();
        RecorderLayer layer = new RecorderLayer();
        SccGui.setLayerForTests(layer);
        try {
            Item item = registeredItem("scc_depth_test:strip_item", 6100);
            String key = TerminalItemCodec.encodeKey(ItemKey.of(new ItemStack(item, 1)));
            assertTrue(key != null && !key.isEmpty(), "test item encodes");
            JobStrip strip = new JobStrip();
            String report = "job|" + key
                + "|4|1|2|start|alice|0|0|0||0|0|0|order\n"
                + "step|"
                + key
                + "|1|4|2|crafting\n";
            strip.update(report);
            assertEquals(1, strip.size());
            strip.render(RecordingFont.create(layer), null, null, 0, 0, 8, 15);
            assertTrue(hasTextAt(layer, "4", 260.0F), "stack count is drawn at 260");
            List<Call> rects = layer.rectsAt(260.0F);
            assertTrue(containsColor(rects, SccGui.ITEM_VEIL), "hover veil is drawn at 260");
            assertTrue(containsColor(rects, SccGui.PLATE_BG), "progress plate is drawn at 260");
            boolean bar = false;
            for (Call call : rects) {
                if (call.height == 1 || call.height == 2) {
                    bar = true;
                }
            }
            assertTrue(bar, "top/state bar is drawn at 260");
            assertBalanced(layer);
        } finally {
            SccGui.setLayerForTests(null);
        }
    }

    @Test
    void everyNewWindowRoutesItsOverlaysThroughTheCommonHelper() throws Exception {
        String[] files = new String[] { "terminal/client/JobStrip", "terminal/client/JobsPanel",
            "terminal/client/JobToast", "terminal/client/GuiTerminal", "order/client/OrderRecentRow",
            "terminal/client/TerminalPinRow", "order/client/OrderDialog", "order/client/OrderTreePanel" };
        for (String file : files) {
            String bytes = classBytes(file);
            assertTrue(
                bytes.contains("aboveItem") || bytes.contains("countAt"),
                file + " must call the common overlay helper");
        }
        assertTrue(classBytes("terminal/client/JobBoardScreen").contains("terminal/client/JobsPanel"));
    }

    private static boolean hasTextAt(RecorderLayer layer, String text, float z) {
        for (Call call : layer.calls) {
            if ("text".equals(call.kind) && call.z == z && text.equals(call.text)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsColor(List<Call> calls, int color) {
        for (Call call : calls) {
            if (call.color == color) {
                return true;
            }
        }
        return false;
    }

    private static String describe(RecorderLayer layer, String kind, String text) {
        StringBuilder out = new StringBuilder();
        for (Call call : layer.calls) {
            if (kind.equals(call.kind) && (text == null || text.equals(call.text))) {
                out.append(call.kind)
                    .append('@')
                    .append(call.z)
                    .append(':')
                    .append(call.text)
                    .append("; ");
            }
        }
        return out.toString();
    }

    private static String classBytes(String path) throws IOException {
        InputStream in = JobStrip.class.getResourceAsStream("/io/github/miguelsilvaporto/sccport/" + path + ".class");
        assertTrue(in != null, path + " class resource");
        try {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = in.read(buffer)) >= 0) {
                out.write(buffer, 0, read);
            }
            return new String(out.toByteArray(), StandardCharsets.ISO_8859_1);
        } finally {
            in.close();
        }
    }

    private static void installI18n() throws Exception {
        Locale locale = new Locale();
        Field mapField = Locale.class.getDeclaredField("field_135032_a");
        mapField.setAccessible(true);
        Map<String, String> messages = new HashMap<String, String>();
        messages.put("scc.gui.jobs.strip.title", "Jobs");
        mapField.set(locale, messages);
        Field unicodeField = Locale.class.getDeclaredField("field_135029_d");
        unicodeField.setAccessible(true);
        unicodeField.setBoolean(locale, false);
        Field i18nField = I18n.class.getDeclaredField("i18nLocale");
        i18nField.setAccessible(true);
        i18nField.set(null, locale);
    }

    private static Item registeredItem(String name, int id) throws Exception {
        Item item = new Item().setMaxStackSize(64);
        RegistryNamespaced registry = Item.itemRegistry;
        Field objectsField = RegistrySimple.class.getDeclaredField("registryObjects");
        objectsField.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<String, Item> objects = (Map<String, Item>) objectsField.get(registry);
        objects.put(name, item);
        Field idMapField = RegistryNamespaced.class.getDeclaredField("underlyingIntegerMap");
        idMapField.setAccessible(true);
        ObjectIntIdentityMap idMap = (ObjectIntIdentityMap) idMapField.get(registry);
        idMap.func_148746_a(item, id);
        return item;
    }

}
