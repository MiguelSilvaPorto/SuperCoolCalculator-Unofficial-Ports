package io.github.miguelsilvaporto.sccport.terminal.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Field;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodNode;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakePlayer;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakeWorld;
import io.github.miguelsilvaporto.sccport.terminal.ContainerNetworkAntenna;
import io.github.miguelsilvaporto.sccport.terminal.ContainerRestock;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPreferences;
import io.github.miguelsilvaporto.sccport.wireless.WirelessItems;
import sun.misc.Unsafe;

/**
 * The game translates a container foreground layer by the window corner before calling it.
 * These tests compute the screen position the way the game does (window corner plus the drawn
 * position) and check every container window's foreground stays inside its frame, plus the
 * tooltips, click boxes, text field and pattern box of the two wireless windows.
 */
class ContainerWindowForegroundTest {

    private static final Unsafe UNSAFE = unsafe();
    private static final int SCREEN_WIDTH = 800;
    private static final int SCREEN_HEIGHT = 600;

    private TerminalPreferences savedPreferences;

    private static Unsafe unsafe() {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            return (Unsafe) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @BeforeEach
    void cleanPreferences() throws Exception {
        Field field = TerminalClientConfig.class.getDeclaredField("preferences");
        field.setAccessible(true);
        savedPreferences = (TerminalPreferences) field.get(null);
        field.set(null, new TerminalPreferences());
    }

    @AfterEach
    void restorePreferences() throws Exception {
        Field field = TerminalClientConfig.class.getDeclaredField("preferences");
        field.setAccessible(true);
        field.set(null, savedPreferences);
    }

    private static final class Draw {

        final String text;
        final int x;
        final int y;

        Draw(String text, int x, int y) {
            this.text = text;
            this.x = x;
            this.y = y;
        }
    }

    /** Headless font: reports a width of one per character and records every drawn string. */
    private static final class RecordingFont extends FontRenderer {

        private static final List<Draw> DRAWS = new ArrayList<Draw>();

        private RecordingFont() {
            super(null, null, null, false);
        }

        static void reset() {
            DRAWS.clear();
        }

        static Draw find(String text) {
            for (Draw draw : DRAWS) {
                if (draw.text != null && draw.text.equals(text)) {
                    return draw;
                }
            }
            throw new AssertionError("text not drawn: '" + text + "' in " + texts());
        }

        static List<Draw> all() {
            return new ArrayList<Draw>(DRAWS);
        }

        private static String texts() {
            StringBuilder out = new StringBuilder();
            for (Draw draw : DRAWS) {
                out.append('[')
                    .append(draw.text)
                    .append(']');
            }
            return out.toString();
        }

        @Override
        public int getStringWidth(String text) {
            return text == null ? 0 : text.length();
        }

        @Override
        public int drawStringWithShadow(String text, int x, int y, int color) {
            DRAWS.add(new Draw(text, x, y));
            return 0;
        }

        @Override
        public int drawString(String text, int x, int y, int color) {
            DRAWS.add(new Draw(text, x, y));
            return 0;
        }

        @Override
        public int drawString(String text, int x, int y, int color, boolean dropShadow) {
            DRAWS.add(new Draw(text, x, y));
            return 0;
        }
    }

    private static final class Prepared<T extends SccContainerScreen<?>> {

        final T screen;
        final int left;
        final int top;
        final int width;
        final int height;

        Prepared(T screen, int left, int top, int width, int height) {
            this.screen = screen;
            this.left = left;
            this.top = top;
            this.width = width;
            this.height = height;
        }

        int screenX(int localX) {
            return left + localX;
        }

        int screenY(int localY) {
            return top + localY;
        }
    }

    private static Minecraft fakeMinecraft() throws Exception {
        Minecraft mc = (Minecraft) UNSAFE.allocateInstance(Minecraft.class);
        FakeWorld world = FakeWorld.create();
        FakePlayer player = FakePlayer.create(world, "Layout", "70000000-0000-0000-0000-000000000001", false);
        Field field = Minecraft.class.getDeclaredField("thePlayer");
        field.setAccessible(true);
        UNSAFE.putObject(mc, UNSAFE.objectFieldOffset(field), player);
        return mc;
    }

    private static void setField(Object target, Class<?> owner, String name, Object value) throws Exception {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static int intField(Object target, Class<?> owner, String name) throws Exception {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field.getInt(target);
    }

    private static <T extends SccContainerScreen<?>> Prepared<T> prepare(T screen) throws Exception {
        Minecraft mc = fakeMinecraft();
        RecordingFont font = (RecordingFont) UNSAFE.allocateInstance(RecordingFont.class);
        screen.mc = mc;
        screen.width = SCREEN_WIDTH;
        screen.height = SCREEN_HEIGHT;
        setField(screen, GuiScreen.class, "fontRendererObj", font);
        screen.initGui();
        int left = intField(screen, GuiContainer.class, "guiLeft");
        int top = intField(screen, GuiContainer.class, "guiTop");
        int width = intField(screen, GuiContainer.class, "xSize");
        int height = intField(screen, GuiContainer.class, "ySize");
        RecordingFont.reset();
        screen.drawWindowForeground(0, 0);
        return new Prepared<T>(screen, left, top, width, height);
    }

    private static void insideWindow(Prepared<?> prepared, Draw draw) {
        int x = prepared.screenX(draw.x);
        int y = prepared.screenY(draw.y);
        assertTrue(
            x >= prepared.left && x < prepared.left + prepared.width,
            "text '" + draw.text
                + "' starts outside the window horizontally at "
                + x
                + " (window "
                + prepared.left
                + ".."
                + (prepared.left + prepared.width)
                + ")");
        assertTrue(
            y >= prepared.top && y < prepared.top + prepared.height,
            "text '" + draw.text
                + "' starts outside the window vertically at "
                + y
                + " (window "
                + prepared.top
                + ".."
                + (prepared.top + prepared.height)
                + ")");
    }

    @Test
    void restockForegroundAndItsFieldAndClickAreasUseTheSameScreenPlace() throws Exception {
        ContainerRestock container = new ContainerRestock(new InventoryPlayer(null));
        RestockScreen screen = new RestockScreen(container, null);
        Prepared<RestockScreen> prepared = prepare(screen);

        for (Draw draw : RecordingFont.all()) {
            insideWindow(prepared, draw);
        }

        String title = "scc.gui.restock.title";
        String hint = "scc.gui.restock.hint";
        String magnet = "scc.gui.restock.magnet.row";
        String patternHint = "scc.gui.restock.pattern";
        String feed = "scc.gui.restock.feed.row";

        Draw titleDraw = RecordingFont.find(title);
        Draw hintDraw = RecordingFont.find(hint);
        Draw magnetDraw = RecordingFont.find(magnet);
        Draw patternDraw = RecordingFont.find(patternHint);
        Draw feedDraw = RecordingFont.find(feed);
        assertEquals(prepared.screenX(8), prepared.screenX(titleDraw.x), "title x");
        assertEquals(prepared.screenY(4), prepared.screenY(titleDraw.y), "title y");
        assertEquals(prepared.screenX(4), prepared.screenX(hintDraw.x), "hint x");
        assertEquals(prepared.screenY(20), prepared.screenY(hintDraw.y), "hint y");
        assertEquals(prepared.screenX(8), prepared.screenX(magnetDraw.x), "magnet row x");
        assertEquals(prepared.screenY(58), prepared.screenY(magnetDraw.y), "magnet row y");
        assertEquals(prepared.screenX(62), prepared.screenX(patternDraw.x), "pattern placeholder x");
        assertEquals(prepared.screenY(58), prepared.screenY(patternDraw.y), "pattern placeholder y");
        assertEquals(prepared.screenX(8), prepared.screenX(feedDraw.x), "feed row x");
        assertEquals(prepared.screenY(96), prepared.screenY(feedDraw.y), "feed row y");

        // The text field and the pattern box sit where the placeholder is drawn.
        Field patternField = RestockScreen.class.getDeclaredField("pattern");
        patternField.setAccessible(true);
        GuiTextField pattern = (GuiTextField) patternField.get(screen);
        assertNotNull(pattern, "pattern text field");
        assertEquals(prepared.screenX(61), pattern.xPosition, "pattern field x");
        assertEquals(prepared.screenY(58), pattern.yPosition, "pattern field y");
        int textX = prepared.screenX(patternDraw.x);
        int textY = prepared.screenY(patternDraw.y);
        assertTrue(
            textX >= pattern.xPosition && textX < pattern.xPosition + pattern.width,
            "pattern text is outside its field horizontally");
        assertTrue(
            textY >= pattern.yPosition && textY < pattern.yPosition + pattern.height,
            "pattern text is outside its field vertically");
        // The drawn box is SccGui.inset(guiLeft + 60, guiTop + 56, xSize - 68, 12).
        assertTrue(textX >= prepared.screenX(60) && textX < prepared.screenX(60) + prepared.width - 68);
        assertTrue(textY >= prepared.screenY(56) && textY < prepared.screenY(56) + 12);

        // Click areas are screen coordinates and must cover the screen place of the text.
        java.lang.reflect.Method overPattern = RestockScreen.class
            .getDeclaredMethod("overPattern", double.class, double.class);
        overPattern.setAccessible(true);
        assertTrue(
            ((Boolean) overPattern.invoke(screen, Double.valueOf(textX), Double.valueOf(textY))).booleanValue(),
            "pattern click area is not under the pattern text");
        assertFalse(
            ((Boolean) overPattern
                .invoke(screen, Double.valueOf(prepared.screenX(prepared.screenX(62))), Double.valueOf(textY)))
                    .booleanValue(),
            "pattern click area covers the old double-translated place");
        java.lang.reflect.Method rowSlotAt = RestockScreen.class
            .getDeclaredMethod("rowSlotAt", double.class, double.class, int.class);
        rowSlotAt.setAccessible(true);
        java.lang.reflect.Method keepSlotAt = RestockScreen.class
            .getDeclaredMethod("keepSlotAt", double.class, double.class);
        keepSlotAt.setAccessible(true);
        Object magnetSlot = rowSlotAt.invoke(
            screen,
            Double.valueOf(prepared.screenX(8)),
            Double.valueOf(prepared.screenY(72)),
            Integer.valueOf(72));
        assertEquals(Integer.valueOf(0), magnetSlot, "magnet row click area at screen coordinates");
        Object feedSlot = rowSlotAt.invoke(
            screen,
            Double.valueOf(prepared.screenX(8)),
            Double.valueOf(prepared.screenY(106)),
            Integer.valueOf(106));
        assertEquals(Integer.valueOf(0), feedSlot, "feed row click area at screen coordinates");
        Object keepSlot = keepSlotAt
            .invoke(screen, Double.valueOf(prepared.screenX(8)), Double.valueOf(prepared.screenY(34)));
        assertEquals(Integer.valueOf(0), keepSlot, "keep row click area at screen coordinates");
        assertEquals(
            Integer.valueOf(-1),
            rowSlotAt.invoke(
                screen,
                Double.valueOf(prepared.screenX(prepared.screenX(8))),
                Double.valueOf(prepared.screenY(72)),
                Integer.valueOf(72)),
            "magnet click area must not be mirrored at the old double-translated place");
    }

    @Test
    void antennaForegroundAndItsClickAreasUseTheSameScreenPlace() throws Exception {
        ContainerNetworkAntenna container = new ContainerNetworkAntenna(new InventoryPlayer(null), null, 0, 64, 0);
        Field linkSlotField = ContainerNetworkAntenna.class.getDeclaredField("linkSlot");
        linkSlotField.setAccessible(true);
        InventoryBasic linkSlot = (InventoryBasic) linkSlotField.get(container);
        linkSlot.setInventorySlotContents(0, new ItemStack(WirelessItems.WIRELESS_TERMINAL, 1, 0));
        NetworkAntennaScreen screen = new NetworkAntennaScreen(container, new InventoryPlayer(null));
        Prepared<NetworkAntennaScreen> prepared = prepare(screen);

        for (Draw draw : RecordingFont.all()) {
            insideWindow(prepared, draw);
        }

        String title = "scc.gui.antenna.title";
        String range = "scc.gui.antenna.range";
        String hint = "scc.gui.antenna.ready";
        String power = "scc.gui.antenna.power";
        Draw titleDraw = RecordingFont.find(title);
        Draw rangeDraw = RecordingFont.find(range);
        Draw hintDraw = RecordingFont.find(hint);
        Draw powerDraw = RecordingFont.find(power);

        assertEquals(prepared.screenX(8), prepared.screenX(titleDraw.x), "title x");
        assertEquals(prepared.screenY(4), prepared.screenY(titleDraw.y), "title y");
        int rangeWidth = range.length();
        assertEquals(
            prepared.screenX(176 - 10 - rangeWidth),
            prepared.screenX(rangeDraw.x),
            "range is right aligned inside the stage");
        assertEquals(prepared.screenY(22), prepared.screenY(rangeDraw.y), "range y");
        assertEquals(prepared.screenX(8), prepared.screenX(hintDraw.x), "hint x");
        assertEquals(prepared.screenY(82), prepared.screenY(hintDraw.y), "hint y");
        assertEquals(prepared.screenX(8), prepared.screenX(powerDraw.x), "power x");
        assertEquals(prepared.screenY(93), prepared.screenY(powerDraw.y), "power y");

        java.lang.reflect.Method upgradeAt = NetworkAntennaScreen.class
            .getDeclaredMethod("upgradeAt", double.class, double.class);
        upgradeAt.setAccessible(true);
        assertEquals(
            Integer.valueOf(0),
            upgradeAt.invoke(screen, Double.valueOf(prepared.screenX(116)), Double.valueOf(prepared.screenY(34))),
            "upgrade click area at screen coordinates");
        assertEquals(
            Integer.valueOf(-1),
            upgradeAt.invoke(
                screen,
                Double.valueOf(prepared.screenX(prepared.screenX(116))),
                Double.valueOf(prepared.screenY(34))),
            "upgrade click area must not be mirrored at the old double-translated place");

        Field linkButtonField = NetworkAntennaScreen.class.getDeclaredField("linkButton");
        linkButtonField.setAccessible(true);
        SccButton linkButton = (SccButton) linkButtonField.get(screen);
        assertNotNull(linkButton);
        assertTrue(
            linkButton.isOver(prepared.screenX(NetworkAntennaScreen.BUTTON_X1), prepared.screenY(62)),
            "link button click area at screen coordinates");
        assertFalse(
            linkButton.isOver(prepared.screenX(prepared.screenX(NetworkAntennaScreen.BUTTON_X1)), prepared.screenY(62)),
            "link button click area must not be mirrored at the old double-translated place");
    }

    /**
     * Every container window of the mod draws its foreground in window-local coordinates because
     * GuiContainer has already translated by guiLeft/guiTop. Reads that subtract the corner from
     * a mouse or button coordinate are fine; adding the corner to a draw position is the fault.
     */
    @Test
    void everyContainerWindowForegroundDrawsInLocalCoordinates() throws IOException, URISyntaxException {
        Path root = Paths.get(
            SccPort.class.getProtectionDomain()
                .getCodeSource()
                .getLocation()
                .toURI());
        String ours = "io/github/miguelsilvaporto/sccport/";
        List<Path> files;
        try (Stream<Path> all = Files.walk(root.resolve(ours))) {
            files = all.filter(
                file -> file.toString()
                    .endsWith(".class"))
                .collect(Collectors.toList());
        }
        java.util.Map<String, ClassNode> classes = new java.util.HashMap<String, ClassNode>();
        for (Path file : files) {
            ClassNode node = new ClassNode();
            new ClassReader(Files.readAllBytes(file)).accept(node, ClassReader.SKIP_DEBUG);
            classes.put(node.name, node);
        }
        List<String> faults = new ArrayList<String>();
        int windows = 0;
        for (ClassNode node : classes.values()) {
            if (!isContainerWindow(node, classes)) {
                continue;
            }
            windows++;
            for (Object each : node.methods) {
                MethodNode method = (MethodNode) each;
                if (!"drawWindowForeground".equals(method.name)
                    && !"drawGuiContainerForegroundLayer".equals(method.name)) {
                    continue;
                }
                if (addsCornerToDrawPosition(method)) {
                    faults.add(node.name.substring(ours.length()) + "." + method.name);
                }
            }
        }
        assertTrue(windows >= 20, "only " + windows + " container windows scanned");
        assertTrue(
            faults.isEmpty(),
            "foreground of these container windows adds guiLeft/guiTop again (GuiContainer already translated): "
                + faults);
    }

    private static boolean isContainerWindow(ClassNode node, java.util.Map<String, ClassNode> classes) {
        ClassNode at = node;
        while (at != null) {
            if ("net/minecraft/client/gui/inventory/GuiContainer".equals(at.superName)) {
                return true;
            }
            at = at.superName == null ? null : classes.get(at.superName);
        }
        return false;
    }

    private static boolean addsCornerToDrawPosition(MethodNode method) {
        List<AbstractInsnNode> code = new ArrayList<AbstractInsnNode>();
        for (AbstractInsnNode step = method.instructions.getFirst(); step != null; step = step.getNext()) {
            if (step.getOpcode() >= 0) {
                code.add(step);
            }
        }
        for (int i = 0; i < code.size(); i++) {
            AbstractInsnNode step = code.get(i);
            if (step.getOpcode() != Opcodes.GETFIELD) {
                continue;
            }
            FieldInsnNode field = (FieldInsnNode) step;
            if (!"guiLeft".equals(field.name) && !"guiTop".equals(field.name)) {
                continue;
            }
            for (int j = i + 1; j < code.size() && j <= i + 8; j++) {
                int opcode = code.get(j)
                    .getOpcode();
                if (opcode == Opcodes.ISUB) {
                    break;
                }
                if (opcode == Opcodes.IADD) {
                    return true;
                }
                if (opcode == Opcodes.ISTORE || opcode == Opcodes.PUTFIELD || opcode == Opcodes.PUTSTATIC) {
                    break;
                }
            }
        }
        return false;
    }
}
