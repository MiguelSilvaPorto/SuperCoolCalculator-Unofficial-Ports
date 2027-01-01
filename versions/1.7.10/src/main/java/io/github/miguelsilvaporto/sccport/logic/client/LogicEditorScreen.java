/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Logic Calculator node editor window, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), client/screen/LogicEditorScreen.java and LogicPreview.java. Every feature of the
 * original editor is present: palette, canvas, zoom and pan, node dragging, linking, band
 * selection, undo/redo, copy/paste, share codes, templates, library, help, pickers, inspector
 * and the recipe route editor (server recipe catalogue via LogicPayload route queries).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.logic.client;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import net.minecraft.block.Block;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.ItemLight;
import io.github.miguelsilvaporto.sccport.logic.LogicEditPayload;
import io.github.miguelsilvaporto.sccport.logic.LogicItemKey;
import io.github.miguelsilvaporto.sccport.logic.LogicLibrary;
import io.github.miguelsilvaporto.sccport.logic.LogicNetwork;
import io.github.miguelsilvaporto.sccport.logic.LogicPayload;
import io.github.miguelsilvaporto.sccport.logic.LogicPlan;
import io.github.miguelsilvaporto.sccport.logic.LogicRouteInfo;
import io.github.miguelsilvaporto.sccport.logic.LogicTemplates;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGuiScale;
import io.github.miguelsilvaporto.sccport.terminal.client.SizedScreen;
import io.github.miguelsilvaporto.sccport.terminal.client.StarFx;

/** Full-screen node editor of the Logic Calculator. */
@SideOnly(Side.CLIENT)
public final class LogicEditorScreen extends SizedScreen {

    private static final LogicPlan.Kind[] KINDS = LogicPlan.Kind.values();
    private static final String[] HELP_KEYS = { "scc.logic.help.c1", "scc.logic.help.c2", "scc.logic.help.c3",
        "scc.logic.help.c4", "scc.logic.help.c5", "scc.logic.help.c6", "scc.logic.help.c7", "scc.logic.help.c8",
        "scc.logic.help.c9", "scc.logic.help.c10" };
    private static final String[] STEP_KEYS = { "scc.logic.inspector.step1", "scc.logic.inspector.step2",
        "scc.logic.inspector.step3", "scc.logic.inspector.step4" };
    private static final Set<String> TEXT_PARAMS = new HashSet<String>(
        Arrays.asList("text", "note", "channel", "name"));
    private static final Set<String> NUMERIC_PARAMS_SKIP = new HashSet<String>(
        Arrays.asList("item", "pos", "op", "mode", "what", "to", "style", "night", "side", "destroy", "color"));
    private static final String CLIPBOARD_KEY = "scc_logic_plan";

    private static LogicEditorScreen current;
    private static String internalClipboard = "";

    private enum Drag {
        NONE,
        PAN,
        MOVE,
        LINK,
        BAND,
        PALETTE
    }

    private enum Overlay {
        NONE,
        TEMPLATES,
        LIBRARY,
        HELP,
        PICK_CALC
    }

    private static final class Proc {

        final String pos;
        final String label;
        final String machine;

        Proc(String pos, String label, String machine) {
            this.pos = pos == null ? "" : pos;
            this.label = label == null ? "" : label;
            this.machine = machine == null ? "" : machine;
        }

        ItemStack icon() {
            if (!machine.isEmpty()) {
                try {
                    Block block = (Block) Block.blockRegistry.getObject(machine);
                    if (block != null) {
                        Item item = Item.getItemFromBlock(block);
                        if (item != null) {
                            return new ItemStack(item, 1, 0);
                        }
                    }
                    Item item = (Item) Item.itemRegistry.getObject(machine);
                    if (item != null) {
                        return new ItemStack(item, 1, 0);
                    }
                } catch (Throwable ignored) {
                    // fall through
                }
            }
            return new ItemStack(Blocks.furnace, 1, 0);
        }

        String name() {
            if (!label.isEmpty()) {
                return label;
            }
            return machine.isEmpty() ? tr("scc.logic.calc.nomachine") : icon().getDisplayName();
        }
    }

    private static final class PalRow {

        final LogicPlan.Kind kind;
        final String type;

        PalRow(LogicPlan.Kind kind, String type) {
            this.kind = kind;
            this.type = type;
        }
    }

    private static final class ItemSpot {

        final int x;
        final int y;
        final int w;
        final int h;
        final String param;

        ItemSpot(int x, int y, int w, int h, String param) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.param = param;
        }

        boolean over(int mx, int my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private static final class TipBox {

        final int x;
        final int y;
        final int w;
        final int h;
        final List<String> lines;

        TipBox(int x, int y, int w, int h, List<String> lines) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.lines = lines;
        }

        boolean over(int mx, int my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private final int posX;
    private final int posY;
    private final int posZ;
    LogicPlan plan;
    private final String title;
    private final List<String> machines;
    private final List<Proc> procs;
    private final Map<Integer, Long> live = new HashMap<Integer, Long>();
    private final Map<Integer, String> liveErr = new HashMap<Integer, String>();
    private final Set<Integer> liveBlink = new HashSet<Integer>();
    private int liveActive;
    private boolean liveSeen;

    // package visible for LogicRouteEditor
    int left;
    int top;
    int panelW;
    int panelH;
    int palX;
    int palY;
    int palW;
    int palH;
    int insX;
    int insY;
    int insW;
    int insH;
    int cx;
    int cy;
    int cw;
    int ch;
    int lastMouseX;
    int lastMouseY;

    private double panX;
    private double panY;
    private double zoom = 1.0D;
    private boolean viewSet;
    private boolean userView;

    private final LinkedHashSet<Integer> selected = new LinkedHashSet<Integer>();
    private boolean insAutoOpened;
    private Drag drag = Drag.NONE;
    private double dragX;
    private double dragY;
    private double dragStartX;
    private double dragStartY;
    private double lastDragX;
    private double lastDragY;
    private int linkFrom = -1;
    private int linkOut = -1;
    private String paletteType;
    private boolean movedSinceSnapshot;
    private final ArrayDeque<String> undoStack = new ArrayDeque<String>();
    private final ArrayDeque<String> redoStack = new ArrayDeque<String>();

    private boolean dirty;
    private long dirtyAt;
    private String saveState = "";
    private int pingTicks;
    private final Set<String> collapsed = new HashSet<String>();
    private int paletteScroll;
    private GuiTextField search;
    private final List<SccButton> headButtons = new ArrayList<SccButton>();
    private Overlay overlay = Overlay.NONE;
    private final List<SccButton> overlayButtons = new ArrayList<SccButton>();
    private int templateSel;
    private int overlayScroll;
    private long lastListClick;
    private int lastListIndex = -1;
    private int pickFor = -1;
    private List<LogicLibrary.Entry> library = Collections.emptyList();
    private int librarySel;
    private GuiTextField libName;
    private GuiTextField libDesc;
    private long deleteArmedUntil;
    private boolean deleteShownArmed;
    private SccButton libSaveButton;
    private SccButton libLoadButton;
    private SccButton libInsertButton;
    private SccButton libDeleteButton;
    private SccButton libFolderButton;
    private int ox;
    private int oy;
    private int ow;
    private int oh;

    private final List<SccButton> emptyButtons = new ArrayList<SccButton>();
    private final List<SccButton> railButtons = new ArrayList<SccButton>();
    private final List<GuiTextField> fields = new ArrayList<GuiTextField>();
    private final List<SccButton> insButtons = new ArrayList<SccButton>();
    private final List<ItemSpot> itemSpots = new ArrayList<ItemSpot>();
    private final List<TipBox> insTips = new ArrayList<TipBox>();
    private GuiTextField activeField;
    private LogicPlan.Node activeFieldNode;
    private String activeFieldParam;
    private boolean typingSnapshot;
    private int insBuiltFor = Integer.MIN_VALUE;
    private String insBuiltPlan = "";
    private String noteText = "";
    private int noteColor = SccGui.ACCENT;
    private long noteAt;
    private long noteMillis = 2500L;

    private LogicRouteEditor route;
    private final Map<String, List<LogicRouteInfo.Recipe>> recipeCache = new LinkedHashMap<String, List<LogicRouteInfo.Recipe>>();
    private final Map<String, LogicRouteInfo.Recipe> recipeById = new HashMap<String, LogicRouteInfo.Recipe>();
    private final Set<String> recipeRequests = new HashSet<String>();

    private LogicEditorScreen(int x, int y, int z, LogicPlan plan, List<String> machines, List<Proc> procs,
        String extraLive) {
        this.posX = x;
        this.posY = y;
        this.posZ = z;
        this.plan = plan == null ? new LogicPlan() : plan;
        String titleText = StatCollector.translateToLocal("block.scc.logic_calculator");
        if (titleText == null || titleText.isEmpty() || titleText.equals("block.scc.logic_calculator")) {
            titleText = StatCollector.translateToLocal("tile.logic_calculator.name");
        }
        this.title = titleText;
        this.machines = machines == null ? new ArrayList<String>() : new ArrayList<String>(machines);
        this.procs = procs == null ? new ArrayList<Proc>() : new ArrayList<Proc>(procs);
        if (extraLive != null && !extraLive.isEmpty()) {
            applyLive(extraLive);
        }
        LogicLibrary.loadPrefs();
    }

    public static void open(int x, int y, int z, String planText, String extra) {
        LogicPlan decoded = LogicPlan.decode(planText);
        if (decoded == null) {
            decoded = new LogicPlan();
        }
        String[] lines = (extra == null ? "" : extra).split("\n", 3);
        List<String> machines = new ArrayList<String>();
        if (lines.length > 0 && !lines[0].trim()
            .isEmpty()) {
            for (String machine : lines[0].trim()
                .split(" ")) {
                if (!machine.isEmpty() && !machines.contains(machine)) {
                    machines.add(machine);
                }
            }
        }
        List<Proc> procs = new ArrayList<Proc>();
        if (lines.length > 1 && !lines[1].isEmpty()) {
            for (String item : lines[1].split("\u0002")) {
                String[] parts = item.split("\u0001", -1);
                if (parts.length >= 3 && LogicPlan.parsePos(parts[0]) != null) {
                    procs.add(new Proc(parts[0], parts[1], parts[2]));
                }
            }
        }
        LogicEditorScreen screen = new LogicEditorScreen(
            x,
            y,
            z,
            decoded,
            machines,
            procs,
            lines.length > 2 ? lines[2] : "");
        current = screen;
        if (net.minecraft.client.Minecraft.getMinecraft() != null) {
            net.minecraft.client.Minecraft.getMinecraft()
                .displayGuiScreen(screen);
        }
    }

    public static void receive(int x, int y, int z, int mode, String text, String extra) {
        LogicEditorScreen screen = current;
        if (screen == null || screen.posX != x || screen.posY != y || screen.posZ != z) {
            return;
        }
        if (mode == LogicPayload.LIVE) {
            screen.applyLive(text);
        } else if (mode == LogicPayload.SAVED) {
            if (!screen.dirty) {
                screen.saveState = text == null ? "" : text;
            }
        } else if (mode == LogicPayload.ROUTE_RECIPES) {
            screen.receiveRouteRecipes(text, extra);
        }
    }

    public static void receiveRouteRecipes(int x, int y, int z, String queryKey, String recipes) {
        LogicEditorScreen screen = current;
        if (screen != null && screen.posX == x && screen.posY == y && screen.posZ == z) {
            screen.receiveRouteRecipes(queryKey, recipes);
        }
    }

    private void receiveRouteRecipes(String queryKey, String encoded) {
        if (queryKey == null || queryKey.isEmpty()) {
            return;
        }
        List<LogicRouteInfo.Recipe> list = LogicRouteInfo.decodeList(encoded);
        recipeCache.put(queryKey, list);
        for (LogicRouteInfo.Recipe recipe : list) {
            recipeById.put(recipe.id() + "\u0000" + queryKey, recipe);
            recipeById.put(recipe.id(), recipe);
        }
        if (route != null) {
            route.onRecipes(queryKey, list);
        }
    }

    private void applyLive(String text) {
        live.clear();
        liveErr.clear();
        liveBlink.clear();
        liveSeen = true;
        if (text == null) {
            return;
        }
        for (String line : text.split("\n")) {
            String[] parts = line.split("\t", 3);
            try {
                if ("S".equals(parts[0]) && parts.length >= 2) {
                    liveActive = Integer.parseInt(parts[1]);
                } else if ("V".equals(parts[0]) && parts.length >= 3) {
                    live.put(Integer.valueOf(Integer.parseInt(parts[1])), Long.valueOf(Long.parseLong(parts[2])));
                } else if ("E".equals(parts[0]) && parts.length >= 3) {
                    liveErr.put(Integer.valueOf(Integer.parseInt(parts[1])), parts[2]);
                } else if ("B".equals(parts[0]) && parts.length >= 2) {
                    liveBlink.add(Integer.valueOf(Integer.parseInt(parts[1])));
                }
            } catch (NumberFormatException ignored) {
                // bad line skipped
            }
        }
    }

    private static String tr(String key) {
        String value = StatCollector.translateToLocal(key);
        return value == null || value.isEmpty() ? key
            : io.github.miguelsilvaporto.sccport.lang.TextFormat.unescapedPercent(value);
    }

    private static String trf(String key, Object... args) {
        String value = StatCollector.translateToLocalFormatted(key, args);
        return value == null || value.isEmpty() ? key : value;
    }

    private static String errorText(String raw) {
        if (raw == null) {
            return "";
        }
        String[] parts = raw.split("\u0001");
        String key = "scc.logic.err." + parts[0];
        String pattern = tr(key);
        if (pattern.equals(key)) {
            return raw;
        }
        if (parts.length < 2) {
            return pattern;
        }
        StringBuilder arg = new StringBuilder();
        for (String piece : parts[1].split("\u0002")) {
            if (arg.length() > 0) {
                arg.append(", ");
            }
            int itemMark = piece.indexOf("i:");
            int fluidMark = piece.indexOf("f:");
            if (itemMark >= 0) {
                LogicItemKey keyItem = LogicItemKey.decode(piece.substring(itemMark + 2));
                arg.append(piece, 0, itemMark)
                    .append(keyItem == null ? piece.substring(itemMark + 2) : keyItem.displayName());
            } else if (fluidMark >= 0) {
                LogicItemKey keyFluid = LogicItemKey.decode(piece.substring(fluidMark + 2));
                arg.append(piece, 0, fluidMark)
                    .append(keyFluid == null ? piece.substring(fluidMark + 2) : keyFluid.displayName());
            } else {
                arg.append(piece);
            }
        }
        try {
            return String.format(Locale.ROOT, pattern, arg.toString());
        } catch (RuntimeException exception) {
            return pattern + " " + arg;
        }
    }

    private static String fixText(String raw) {
        if (raw == null) {
            return null;
        }
        String first = raw.split("\u0001", 2)[0];
        String key = "scc.logic.fix." + first;
        String value = tr(key);
        return value.equals(key) ? null : value;
    }

    // ------------------------------------------------------------------
    // Screen setup and lifecycle
    // ------------------------------------------------------------------

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public int[] windowBounds() {
        return new int[] { left, top, panelW, panelH };
    }

    @Override
    public int wantedGuiScale() {
        return SccGuiScale.wanted(chosenGuiScale(), 336, 216);
    }

    @Override
    public void initGui() {
        int wanted = wantedGuiScale();
        if (wanted > 0 && SccGuiScale.apply(wanted)) {
            return;
        }
        super.initGui();
        panelW = Math.max(320, width - 16);
        panelH = Math.max(200, height - 16);
        left = (width - panelW) / 2;
        top = (height - panelH) / 2;
        String oldSearch = search == null ? "" : search.getText();
        search = new GuiTextField(fontRendererObj, 0, 0, 114, 12);
        search.setMaxStringLength(40);
        search.setText(oldSearch);
        search.setEnableBackgroundDrawing(false);
        search.setVisible(LogicLibrary.paletteOpen);
        layoutPanels();
        if (!viewSet || !userView) {
            fit();
        }
        headButtons.clear();
        int hx = left + panelW - 6;
        hx = headButton(hx, "scc.logic.btn.help", new Runnable() {

            @Override
            public void run() {
                toggleOverlay(Overlay.HELP);
            }
        });
        hx = headButton(hx, "scc.logic.btn.fit", new Runnable() {

            @Override
            public void run() {
                fit();
            }
        });
        hx = headButton(hx, "scc.logic.btn.redo", new Runnable() {

            @Override
            public void run() {
                redoStep();
            }
        });
        hx = headButton(hx, "scc.logic.btn.undo", new Runnable() {

            @Override
            public void run() {
                undoStep();
            }
        });
        hx -= 4;
        hx = headButton(hx, "scc.logic.btn.import", new Runnable() {

            @Override
            public void run() {
                importCode();
            }
        });
        hx = headButton(hx, "scc.logic.btn.export", new Runnable() {

            @Override
            public void run() {
                exportCode();
            }
        });
        hx = headButton(hx, "scc.logic.btn.library", new Runnable() {

            @Override
            public void run() {
                toggleOverlay(Overlay.LIBRARY);
            }
        });
        headButton(hx, "scc.logic.btn.templates", new Runnable() {

            @Override
            public void run() {
                toggleOverlay(Overlay.TEMPLATES);
            }
        });
        insBuiltFor = Integer.MIN_VALUE;
        current = this;
        send(LogicEditPayload.PING, "");
        if (route != null) {
            route.layout();
        }
        if (overlay != Overlay.NONE) {
            layoutOverlay();
        }
    }

    private int headButton(int right, String key, Runnable action) {
        String label = tr(key);
        int w = fontRendererObj.getStringWidth(label) + 10;
        SccButton button = new SccButton(label, action).bounds(right - w, top + 2, w, 12)
            .tipLines(Collections.singletonList(tr(key + ".tip")));
        headButtons.add(button);
        return right - w - 3;
    }

    private void layoutPanels() {
        palW = LogicLibrary.paletteOpen ? LogicEditorRules.PAL_W : LogicEditorRules.RAIL;
        insW = LogicLibrary.inspectorOpen ? LogicEditorRules.INS_W : LogicEditorRules.RAIL;
        palX = left + 4;
        palY = top + 18;
        palH = panelH - 18 - LogicEditorRules.STATUS_H - 6;
        insX = left + panelW - 4 - insW;
        insY = palY;
        insH = palH;
        double oldCenterX = cx + cw / 2.0D;
        double oldCenterY = cy + ch / 2.0D;
        boolean had = cw > 0;
        cx = palX + palW + 4;
        cy = palY;
        cw = insX - 4 - cx;
        ch = palH;
        if (had) {
            panX += oldCenterX - (cx + cw / 2.0D);
            panY += oldCenterY - (cy + ch / 2.0D);
        }
        if (search != null) {
            search.setVisible(LogicLibrary.paletteOpen);
        }
        insBuiltFor = Integer.MIN_VALUE;
        railButtons.clear();
        String palTip = tr(LogicLibrary.paletteOpen ? "scc.logic.rail.palette.hide" : "scc.logic.rail.palette.show");
        String insTip = tr(
            LogicLibrary.inspectorOpen ? "scc.logic.rail.inspector.hide" : "scc.logic.rail.inspector.show");
        if (LogicLibrary.paletteOpen) {
            railButtons.add(new SccButton("\u2039", new Runnable() {

                @Override
                public void run() {
                    setPanels(false, LogicLibrary.inspectorOpen);
                }
            }).bounds(palX + palW - 11, palY + palH - 12, 10, 10)
                .tipLines(Collections.singletonList(palTip)));
        } else {
            railButtons.add(new SccButton("\u203A", new Runnable() {

                @Override
                public void run() {
                    setPanels(true, LogicLibrary.inspectorOpen);
                }
            }).bounds(palX + 1, palY + 2, 10, palH - 4)
                .tipLines(Collections.singletonList(palTip)));
        }
        if (LogicLibrary.inspectorOpen) {
            railButtons.add(new SccButton("\u203A", new Runnable() {

                @Override
                public void run() {
                    setPanels(LogicLibrary.paletteOpen, false);
                }
            }).bounds(insX + 1, insY + insH - 12, 10, 10)
                .tipLines(Collections.singletonList(insTip)));
        } else {
            railButtons.add(new SccButton("\u2039", new Runnable() {

                @Override
                public void run() {
                    setPanels(LogicLibrary.paletteOpen, true);
                }
            }).bounds(insX + 1, insY + 2, 10, insH - 4)
                .tipLines(Collections.singletonList(insTip)));
        }
    }

    private void setPanels(boolean palette, boolean inspector) {
        if (palette == LogicLibrary.paletteOpen && inspector == LogicLibrary.inspectorOpen) {
            return;
        }
        LogicLibrary.paletteOpen = palette;
        LogicLibrary.inspectorOpen = inspector;
        insAutoOpened = false;
        LogicLibrary.savePrefs();
        if (!palette && search != null) {
            search.setFocused(false);
        }
        layoutPanels();
    }

    private void togglePanels() {
        boolean open = LogicLibrary.paletteOpen || LogicLibrary.inspectorOpen;
        setPanels(!open, !open);
    }

    private void selectionChanged() {
        if (!LogicLibrary.inspectorAuto) {
            return;
        }
        if (selected.size() == 1 && !LogicLibrary.inspectorOpen) {
            LogicLibrary.inspectorOpen = true;
            insAutoOpened = true;
            layoutPanels();
        } else if (selected.isEmpty() && insAutoOpened && LogicLibrary.inspectorOpen) {
            LogicLibrary.inspectorOpen = false;
            insAutoOpened = false;
            layoutPanels();
        }
    }

    @Override
    public void onGuiClosed() {
        if (current == this) {
            if (dirty) {
                flushSave();
            }
            send(LogicEditPayload.CLOSE, "");
            current = null;
        }
        SccGuiScale.restore();
        super.onGuiClosed();
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        long now = System.currentTimeMillis();
        if (++pingTicks >= 40) {
            pingTicks = 0;
            send(LogicEditPayload.PING, "");
        }
        if (dirty && now - dirtyAt >= LogicEditorRules.SAVE_DELAY_MS && drag != Drag.MOVE) {
            flushSave();
        }
        if (search != null) {
            search.updateCursorCounter();
        }
        for (GuiTextField field : fields) {
            field.updateCursorCounter();
        }
        if (libName != null) {
            libName.updateCursorCounter();
        }
        if (libDesc != null) {
            libDesc.updateCursorCounter();
        }
    }

    private void send(int mode, String text) {
        LogicNetwork.sendEditToServer(posX, posY, posZ, mode, text == null ? "" : text);
    }

    private void flushSave() {
        if (!dirty) {
            return;
        }
        if (plan.encode()
            .length() > LogicPlan.MAX_TEXT) {
            saveState = "size";
            dirty = false;
            return;
        }
        dirty = false;
        saveState = "pending";
        send(LogicEditPayload.SAVE, plan.encode());
    }

    void snapshot() {
        String encoded = plan.encode();
        if (undoStack.isEmpty() || !undoStack.peek()
            .equals(encoded)) {
            undoStack.push(encoded);
            while (undoStack.size() > 60) {
                undoStack.removeLast();
            }
        }
        redoStack.clear();
    }

    void changed() {
        dirty = true;
        dirtyAt = System.currentTimeMillis();
        saveState = "pending";
        insBuiltFor = Integer.MIN_VALUE;
    }

    private void undoStep() {
        if (undoStack.isEmpty()) {
            return;
        }
        redoStack.push(plan.encode());
        restore(undoStack.pop());
    }

    private void redoStep() {
        if (redoStack.isEmpty()) {
            return;
        }
        undoStack.push(plan.encode());
        restore(redoStack.pop());
    }

    private void restore(String text) {
        LogicPlan decoded = LogicPlan.decode(text);
        if (decoded == null || decoded.validate() != null) {
            return;
        }
        plan = decoded;
        Set<Integer> ids = new HashSet<Integer>();
        for (LogicPlan.Node node : plan.nodes) {
            ids.add(Integer.valueOf(node.id));
        }
        selected.retainAll(ids);
        activeField = null;
        changed();
    }

    private void note(String text, int color) {
        noteText = text == null ? "" : text;
        noteColor = color;
        noteAt = System.currentTimeMillis();
        noteMillis = color == SccGui.BAD || color == SccGui.WARN ? 7000L : 3000L;
    }

    // ------------------------------------------------------------------
    // Plan manipulation
    // ------------------------------------------------------------------

    private LogicPlan selectionPart() {
        LogicPlan part = new LogicPlan();
        for (LogicPlan.Node node : plan.nodes) {
            if (selected.contains(Integer.valueOf(node.id))) {
                part.nodes.add(node.copy());
            }
        }
        for (LogicPlan.Link link : plan.links) {
            if (selected.contains(Integer.valueOf(link.from())) && selected.contains(Integer.valueOf(link.to()))) {
                part.links.add(link);
            }
        }
        return part;
    }

    private void deleteSelected() {
        if (selected.isEmpty()) {
            return;
        }
        snapshot();
        java.util.Iterator<LogicPlan.Node> nodes = plan.nodes.iterator();
        while (nodes.hasNext()) {
            LogicPlan.Node node = nodes.next();
            if (selected.contains(Integer.valueOf(node.id))) {
                nodes.remove();
            }
        }
        java.util.Iterator<LogicPlan.Link> links = plan.links.iterator();
        while (links.hasNext()) {
            LogicPlan.Link link = links.next();
            if (selected.contains(Integer.valueOf(link.from())) || selected.contains(Integer.valueOf(link.to()))) {
                links.remove();
            }
        }
        selected.clear();
        activeField = null;
        changed();
        selectionChanged();
    }

    private void copySelected() {
        if (selected.isEmpty()) {
            return;
        }
        LogicPlan part = selectionPart();
        internalClipboard = part.encode();
        String code = LogicPlan.shareCode(internalClipboard);
        GuiScreen.setClipboardString(code);
        note(trf("scc.logic.copied.nodes", Integer.valueOf(part.nodes.size())), SccGui.ACCENT);
    }

    private void exportCode() {
        LogicPlan part = selected.isEmpty() ? plan : selectionPart();
        if (part.nodes.isEmpty()) {
            note(tr("scc.logic.export.empty"), SccGui.WARN);
            return;
        }
        String code = LogicPlan.shareCode(part.encode());
        GuiScreen.setClipboardString(code);
        note(
            trf(
                selected.isEmpty() ? "scc.logic.export.plan" : "scc.logic.export.selection",
                Integer.valueOf(part.nodes.size()),
                Integer.valueOf(code.length())),
            SccGui.GOOD);
    }

    private void importCode() {
        String clipboard = "";
        try {
            clipboard = GuiScreen.getClipboardString();
        } catch (Throwable ignored) {
            clipboard = "";
        }
        importText(clipboard, null);
    }

    private boolean importText(String raw, double[] where) {
        LogicPlan.Unpacked unpacked = LogicPlan.unpack(raw);
        if (unpacked.error() != null) {
            note(tr("scc.logic.import." + unpacked.error()), SccGui.BAD);
            return false;
        }
        LogicPlan decoded = LogicPlan.decode(unpacked.text());
        if (decoded == null) {
            note(tr("scc.logic.import.format"), SccGui.BAD);
            return false;
        }
        TreeSet<String> unknown = new TreeSet<String>();
        for (LogicPlan.Node node : decoded.nodes) {
            if (node.kind() == null) {
                unknown.add(node.type);
            }
        }
        if (!unknown.isEmpty()) {
            note(trf("scc.logic.import.types", join(unknown, ", ")), SccGui.BAD);
            return false;
        }
        String invalid = decoded.validate();
        if (invalid != null) {
            note(trf("scc.logic.import.invalid", tr("scc.logic.err." + invalid)), SccGui.BAD);
            return false;
        }
        boolean inserted = where == null ? insertFree(decoded) : insertPart(decoded, where[0], where[1]);
        if (!inserted) {
            return false;
        }
        Map<String, Integer> missing = LogicPlan.missingMods(decoded);
        if (!missing.isEmpty()) {
            int count = 0;
            for (Integer each : missing.values()) {
                count += each.intValue();
            }
            note(
                trf(
                    "scc.logic.import.mods",
                    Integer.valueOf(decoded.nodes.size()),
                    Integer.valueOf(count),
                    join(missing.keySet(), ", ")),
                SccGui.WARN);
        } else {
            note(trf("scc.logic.import.ok", Integer.valueOf(decoded.nodes.size())), SccGui.GOOD);
        }
        return true;
    }

    private static String join(Iterable<String> values, String separator) {
        StringBuilder out = new StringBuilder();
        for (String value : values) {
            if (out.length() > 0) {
                out.append(separator);
            }
            out.append(value);
        }
        return out.toString();
    }

    private boolean insertPart(LogicPlan part, double targetX, double targetY) {
        if (part == null || part.nodes.isEmpty()) {
            return false;
        }
        if (plan.nodes.size() + part.nodes.size() > LogicPlan.MAX_NODES) {
            note(
                trf(
                    "scc.logic.import.full",
                    Integer.valueOf(part.nodes.size()),
                    Integer.valueOf(LogicPlan.MAX_NODES - plan.nodes.size())),
                SccGui.BAD);
            return false;
        }
        snapshot();
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        for (LogicPlan.Node node : part.nodes) {
            minX = Math.min(minX, node.x);
            minY = Math.min(minY, node.y);
        }
        Map<Integer, Integer> remap = new HashMap<Integer, Integer>();
        int nextId = plan.nextId();
        selected.clear();
        for (LogicPlan.Node source : part.nodes) {
            LogicPlan.Node copy = source.copy();
            copy.id = nextId++;
            copy.x = LogicEditorRules.clampCoord(LogicEditorRules.snap(targetX + source.x - minX));
            copy.y = LogicEditorRules.clampCoord(LogicEditorRules.snap(targetY + source.y - minY));
            remap.put(Integer.valueOf(source.id), Integer.valueOf(copy.id));
            plan.nodes.add(copy);
            selected.add(Integer.valueOf(copy.id));
        }
        for (LogicPlan.Link link : part.links) {
            Integer from = remap.get(Integer.valueOf(link.from()));
            Integer to = remap.get(Integer.valueOf(link.to()));
            if (from != null && to != null) {
                plan.links.add(new LogicPlan.Link(from.intValue(), link.out(), to.intValue(), link.in()));
            }
        }
        changed();
        selectionChanged();
        return true;
    }

    private boolean insertFree(LogicPlan part) {
        if (plan.nodes.isEmpty()) {
            boolean inserted = insertPart(part, 0.0D, 0.0D);
            if (inserted) {
                fit();
            }
            return inserted;
        }
        int maxX = Integer.MIN_VALUE;
        int minY = Integer.MAX_VALUE;
        for (LogicPlan.Node node : plan.nodes) {
            maxX = Math.max(maxX, node.x + LogicEditorRules.nodeWidth(node));
            minY = Math.min(minY, node.y);
        }
        boolean inserted = insertPart(part, maxX + 64.0D, minY);
        if (inserted) {
            fitSelected();
        }
        return inserted;
    }

    private void insertTemplate(String id) {
        overlay = Overlay.NONE;
        LogicPlan template = LogicTemplates.build(id, new java.util.function.Function<String, String>() {

            @Override
            public String apply(String key) {
                return tr(key);
            }
        });
        if (insertFree(template)) {
            note(trf("scc.logic.tpl.inserted", tr("scc.logic.tpl." + id)), SccGui.GOOD);
        }
        layoutOverlay();
    }

    private void fit() {
        viewSet = true;
        userView = false;
        if (plan.nodes.isEmpty()) {
            zoom = 1.0D;
            panX = 0.0D;
            panY = 0.0D;
            return;
        }
        fitTo(plan.nodes, 1.25D);
    }

    private void fitSelected() {
        List<LogicPlan.Node> list = new ArrayList<LogicPlan.Node>();
        for (LogicPlan.Node node : plan.nodes) {
            if (selected.contains(Integer.valueOf(node.id))) {
                list.add(node);
            }
        }
        if (!list.isEmpty()) {
            fitTo(list, 1.0D);
            userView = true;
        }
    }

    private void fitTo(List<LogicPlan.Node> nodes, double maxZoom) {
        viewSet = true;
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        for (LogicPlan.Node node : nodes) {
            minX = Math.min(minX, node.x);
            minY = Math.min(minY, node.y);
            maxX = Math.max(maxX, node.x + LogicEditorRules.nodeWidth(node));
            maxY = Math.max(maxY, node.y + LogicEditorRules.nodeHeight(node, noteLines(node)));
        }
        double width = Math.max(1.0D, maxX - minX + 40.0D);
        double height = Math.max(1.0D, maxY - minY + 40.0D);
        zoom = LogicEditorRules
            .clampZoom(Math.max(LogicEditorRules.MIN_ZOOM, Math.min(maxZoom, Math.min(cw / width, ch / height))));
        panX = -((minX + maxX) / 2.0D) * zoom;
        panY = -((minY + maxY) / 2.0D) * zoom;
    }

    private double sx(double worldX) {
        return cx + cw / 2.0D + panX + worldX * zoom;
    }

    private double sy(double worldY) {
        return cy + ch / 2.0D + panY + worldY * zoom;
    }

    private double[] toWorld(double screenX, double screenY) {
        return new double[] { (screenX - cx - cw / 2.0D - panX) / zoom, (screenY - cy - ch / 2.0D - panY) / zoom };
    }

    private boolean inCanvas(double x, double y) {
        return x >= cx && x < cx + cw && y >= cy && y < cy + ch;
    }

    private int noteLines(LogicPlan.Node node) {
        if (node == null || !"note".equals(node.type)) {
            return 1;
        }
        String text = node.param("note");
        if (text.trim()
            .isEmpty()) {
            text = tr("scc.logic.note.empty");
        }
        try {
            List<String> lines = fontRendererObj
                .listFormattedStringToWidth(text, Math.max(20, LogicEditorRules.nodeWidth(node) - 14));
            return Math.max(1, lines == null ? 1 : lines.size());
        } catch (RuntimeException exception) {
            return 1;
        }
    }

    private LogicPlan.Node nodeAt(double screenX, double screenY) {
        double[] world = toWorld(screenX, screenY);
        for (int i = plan.nodes.size() - 1; i >= 0; i--) {
            LogicPlan.Node node = plan.nodes.get(i);
            int width = LogicEditorRules.nodeWidth(node);
            int height = LogicEditorRules.nodeHeight(node, noteLines(node));
            if (world[0] >= node.x && world[0] < node.x + width && world[1] >= node.y && world[1] < node.y + height) {
                return node;
            }
        }
        return null;
    }

    private int[] portAt(double screenX, double screenY) {
        double[] world = toWorld(screenX, screenY);
        double radius = LogicEditorRules.portHitRadius(zoom);
        for (int i = plan.nodes.size() - 1; i >= 0; i--) {
            LogicPlan.Node node = plan.nodes.get(i);
            LogicPlan.Type type = node.kind();
            if (type == null) {
                continue;
            }
            for (int out = 0; out < type.outs().length; out++) {
                if (Math.abs(world[0] - (node.x + LogicEditorRules.nodeWidth(node))) <= radius
                    && Math.abs(world[1] - LogicEditorRules.portY(node, out)) <= radius) {
                    return new int[] { node.id, out, 1 };
                }
            }
            for (int in = 0; in < type.ins().length; in++) {
                if (Math.abs(world[0] - node.x) <= radius
                    && Math.abs(world[1] - LogicEditorRules.portY(node, in)) <= radius) {
                    return new int[] { node.id, in, 0 };
                }
            }
        }
        return null;
    }

    private boolean linkFits(LogicPlan.Node target, int input) {
        LogicPlan.Node from = plan.node(linkFrom);
        if (from == null || from.kind() == null || target == null || target.kind() == null || target.id == linkFrom) {
            return false;
        }
        boolean fromRoute = from.kind()
            .kind() == LogicPlan.Kind.ROUTE;
        boolean toRoute = "route".equals(
            target.kind()
                .ins()[input]);
        return fromRoute == toRoute;
    }

    private LogicPlan.Node addNode(String type, double worldX, double worldY) {
        LogicPlan.Type kind = LogicPlan.type(type);
        if (kind == null) {
            return null;
        }
        int id = plan.nextId();
        LogicPlan.Node node = new LogicPlan.Node(
            id,
            type,
            LogicEditorRules.clampCoord(LogicEditorRules.snap(worldX)),
            LogicEditorRules.clampCoord(LogicEditorRules.snap(worldY)));
        plan.nodes.add(node);
        selected.clear();
        selected.add(Integer.valueOf(id));
        selectionChanged();
        return node;
    }

    // ------------------------------------------------------------------
    // Drawing
    // ------------------------------------------------------------------

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        drawDefaultBackground();
        SccGui.panel(left, top, panelW, panelH, SccGui.BG);
        SccGui.header(left + 1, top + 1, panelW - 2, 14);
        StarFx.frame(left, top, panelW, panelH, LogicEditorRules.ACTION_RGB);
        int titleWidth = headButtons.isEmpty() ? panelW / 2
            : headButtons.get(headButtons.size() - 1)
                .getX() - left
                - 12;
        SccGui.clippedText(fontRendererObj, title, left + 8, top + 4, Math.max(20, titleWidth), SccGui.ACCENT);
        boolean modal = route != null || overlay != Overlay.NONE;
        int mx = modal ? -10000 : mouseX;
        int my = modal ? -10000 : mouseY;
        drawCanvas(mx, my);
        drawPalette(mx, my);
        drawInspector(mx, my);
        drawStatus();
        for (SccButton button : headButtons) {
            button.render(
                fontRendererObj,
                overlay != Overlay.NONE && route == null ? mouseX : mx,
                overlay != Overlay.NONE && route == null ? mouseY : my);
        }
        for (SccButton button : railButtons) {
            button.render(fontRendererObj, mx, my);
        }
        if (!LogicLibrary.paletteOpen) {
            for (int i = 0; i < KINDS.length; i++) {
                StarFx.disc(
                    palX + 6,
                    palY + palH / 2 + 14 + i * 9,
                    2,
                    StarFx.argb(LogicEditorRules.kindRgb(KINDS[i]), 1.0F));
            }
        }
        if (route != null) {
            route.draw(mouseX, mouseY);
        } else if (overlay != Overlay.NONE) {
            drawOverlay(mouseX, mouseY);
            List<String> tips = SccButton.tooltipAt(headButtons, mouseX, mouseY);
            if (tips != null) {
                SccGui.tooltip(fontRendererObj, tips, mouseX, mouseY, width, height);
            }
        } else if (drag == Drag.PALETTE && paletteType != null) {
            LogicPlan.Type type = LogicPlan.type(paletteType);
            if (type != null) {
                String name = tr("scc.logic.node." + type.id());
                int w = fontRendererObj.getStringWidth(name) + 26;
                SccGui.rect(mouseX + 6, mouseY + 2, mouseX + 6 + w, mouseY + 17, 0xE00E1219);
                SccGui.rect(
                    mouseX + 6,
                    mouseY + 2,
                    mouseX + 8,
                    mouseY + 17,
                    StarFx.argb(LogicEditorRules.kindRgb(type.kind()), 1.0F));
                drawNodeIcon(type.id(), mouseX + 10, mouseY + 3, 12);
                fontRendererObj.drawString(name, mouseX + 26, mouseY + 6, 0xFFFFFF);
            }
        } else {
            List<String> tips = SccButton.tooltipAt(headButtons, mouseX, mouseY);
            if (tips == null) {
                tips = SccButton.tooltipAt(railButtons, mouseX, mouseY);
            }
            if (tips == null) {
                tips = SccButton.tooltipAt(insButtons, mouseX, mouseY);
            }
            if (tips == null) {
                tips = SccButton.tooltipAt(emptyButtons, mouseX, mouseY);
            }
            if (tips != null) {
                SccGui.tooltip(fontRendererObj, tips, mouseX, mouseY, width, height);
            } else {
                drawTooltips(mouseX, mouseY);
            }
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private void drawCanvas(int mouseX, int mouseY) {
        StarFx.stage(
            cx,
            cy,
            cw,
            ch,
            LogicEditorRules.LOGIC_RGB,
            (long) posX * 73856093L ^ (long) posY * 19349663L ^ (long) posZ * 83492791L);
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_SCISSOR_BIT);
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        int scale = clientScale();
        GL11.glScissor(cx * scale, (height - cy - ch) * scale, cw * scale, ch * scale);
        try {
            double grid = LogicEditorRules.GRID * zoom;
            if (grid >= 8.0D) {
                double[] min = toWorld(cx, cy);
                int gx0 = (int) Math.floor(min[0] / LogicEditorRules.GRID);
                int gy0 = (int) Math.floor(min[1] / LogicEditorRules.GRID);
                int gxCount = (int) (cw / grid) + 2;
                int gyCount = (int) (ch / grid) + 2;
                for (int gx = 0; gx <= gxCount; gx++) {
                    for (int gy = 0; gy <= gyCount; gy++) {
                        int indexX = gx0 + gx;
                        int indexY = gy0 + gy;
                        int px = (int) Math.round(sx(indexX * LogicEditorRules.GRID));
                        int py = (int) Math.round(sy(indexY * LogicEditorRules.GRID));
                        boolean big = Math.floorMod(indexX, 4) == 0 && Math.floorMod(indexY, 4) == 0;
                        Gui.drawRect(px, py, px + 1, py + 1, big ? 0x50A0A8C0 : 0x202A3346);
                    }
                }
            }
            drawLinks();
            if (drag == Drag.LINK) {
                LogicPlan.Node from = plan.node(linkFrom);
                if (from != null) {
                    double x1 = sx(from.x + LogicEditorRules.nodeWidth(from));
                    double y1 = sy(LogicEditorRules.portY(from, linkOut));
                    drawBezier(
                        x1,
                        y1,
                        dragX,
                        dragY,
                        LogicEditorRules.kindRgb(
                            from.kind()
                                .kind()),
                        true,
                        0.0F);
                }
            }
            LogicPlan.Node hovered = nodeAt(mouseX, mouseY);
            int[] port = portAt(mouseX, mouseY);
            GL11.glPushMatrix();
            GL11.glTranslatef((float) (cx + cw / 2.0D + panX), (float) (cy + ch / 2.0D + panY), 0.0F);
            GL11.glScalef((float) zoom, (float) zoom, 1.0F);
            for (LogicPlan.Node node : plan.nodes) {
                drawNode(node, node == hovered, port);
            }
            GL11.glPopMatrix();
            if (drag == Drag.BAND) {
                int bx1 = (int) Math.min(dragStartX, dragX);
                int by1 = (int) Math.min(dragStartY, dragY);
                int bx2 = (int) Math.max(dragStartX, dragX);
                int by2 = (int) Math.max(dragStartY, dragY);
                SccGui.rect(bx1, by1, bx2, by2, 0x2263C8F0);
                SccGui.outline(bx1, by1, Math.max(1, bx2 - bx1), Math.max(1, by2 - by1), 0xC063C8F0);
            }
        } finally {
            GL11.glPopAttrib();
        }
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        drawEmpty(mouseX, mouseY);
    }

    int clientScale() {
        try {
            return Math.max(1, SccGuiScale.current());
        } catch (Throwable ignored) {
            return 1;
        }
    }

    private void drawEmpty(int mouseX, int mouseY) {
        emptyButtons.clear();
        if (!plan.nodes.isEmpty()) {
            return;
        }
        int cardW = Math.min(cw - 24, 300);
        if (cardW < 140) {
            return;
        }
        String body = tr("scc.logic.empty.body");
        List<String> bodyLines = wrapLines(body, cardW - 20, 6);
        int cardH = 58 + bodyLines.size() * 10 + 8 + 22;
        int cardX = cx + (cw - cardW) / 2;
        int cardY = cy + Math.max(8, (ch - cardH) / 2);
        SccGui.rect(cardX, cardY, cardX + cardW, cardY + cardH, 0xE00E1219);
        StarFx.frame(cardX, cardY, cardW, cardH, LogicEditorRules.ACTION_RGB);
        String heading = tr("scc.logic.empty.title");
        fontRendererObj
            .drawString(heading, cardX + (cardW - fontRendererObj.getStringWidth(heading)) / 2, cardY + 9, SccGui.WARN);
        int ex = cardX + 10;
        int ey = cardY + 24;
        String[] chips = { "stock", "compare", "order" };
        LogicPlan.Kind[] kinds = { LogicPlan.Kind.SOURCE, LogicPlan.Kind.LOGIC, LogicPlan.Kind.ACTION };
        int chipW = Math.min(78, (cardW - 40) / 3);
        int gap = (cardW - 20 - chipW * 3) / 2;
        for (int i = 0; i < 3; i++) {
            int px = ex + i * (chipW + gap);
            SccGui.rect(px, ey, px + chipW, ey + 16, StarFx.argb(LogicEditorRules.kindRgb(kinds[i]), 0.35F));
            SccGui.rect(px, ey, px + 2, ey + 16, StarFx.argb(LogicEditorRules.kindRgb(kinds[i]), 1.0F));
            drawNodeIcon(chips[i], px + 4, ey + 2, 11);
            String label = tr("scc.logic.node." + chips[i]);
            SccGui.clippedText(fontRendererObj, label, px + 18, ey + 4, chipW - 20, SccGui.TEXT);
            if (i < 2) {
                SccGui.arrow(px + chipW + 2, ey + 8, Math.max(4, gap - 4), SccGui.MUTED);
            }
        }
        int ty = cardY + 48;
        for (String line : bodyLines) {
            fontRendererObj.drawString(line, cardX + 10, ty, SccGui.MUTED);
            ty += 10;
        }
        int buttonY = cardY + cardH - 22;
        String tplLabel = tr("scc.logic.empty.templates");
        String libLabel = tr("scc.logic.empty.library");
        int tplW = Math.min(140, (cardW - 30) / 2);
        int libW = tplW;
        emptyButtons.add(new SccButton(tplLabel, new Runnable() {

            @Override
            public void run() {
                toggleOverlay(Overlay.TEMPLATES);
            }
        }).bounds(cardX + 10, buttonY, tplW, 14)
            .selected(true));
        emptyButtons.add(new SccButton(libLabel, new Runnable() {

            @Override
            public void run() {
                toggleOverlay(Overlay.LIBRARY);
            }
        }).bounds(cardX + 16 + tplW, buttonY, libW, 14));
        for (SccButton button : emptyButtons) {
            button.render(fontRendererObj, mouseX, mouseY);
        }
        String help = tr("scc.logic.empty.help");
        SccGui.clippedText(fontRendererObj, help, cardX + 10, buttonY - 12, cardW - 20, SccGui.MUTED);
    }

    private void drawPalette(int mouseX, int mouseY) {
        SccGui.panel(palX, palY, palW, palH, SccGui.PANEL);
        if (!LogicLibrary.paletteOpen) {
            return;
        }
        search.xPosition = palX + 3;
        search.yPosition = palY + 3;
        search.width = palW - 6;
        search.height = 12;
        SccGui.inset(palX + 2, palY + 2, palW - 4, 14);
        search.drawTextBox();
        if (search.getText()
            .isEmpty() && !search.isFocused()) {
            fontRendererObj.drawStringWithShadow(tr("scc.logic.search"), palX + 5, palY + 5, SccGui.HINT_TEXT);
        }
        List<PalRow> rows = paletteRows();
        int listTop = palY + LogicEditorRules.PAL_TOP + 2;
        int listBottom = palY + palH - 14;
        int visibleRows = Math.max(1, (listBottom - listTop) / LogicEditorRules.PAL_ROW);
        paletteScroll = Math.max(0, Math.min(paletteScroll, Math.max(0, rows.size() - visibleRows)));
        GL11.glPushAttrib(GL11.GL_SCISSOR_BIT | GL11.GL_ENABLE_BIT);
        int scale = clientScale();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(
            (palX + 1) * scale,
            (height - listBottom) * scale,
            Math.max(1, (palW - 2) * scale),
            Math.max(1, (listBottom - listTop) * scale));
        try {
            for (int i = paletteScroll; i < rows.size(); i++) {
                int rowY = listTop + (i - paletteScroll) * LogicEditorRules.PAL_ROW;
                if (rowY + LogicEditorRules.PAL_ROW > listBottom) {
                    break;
                }
                PalRow row = rows.get(i);
                int rgb = LogicEditorRules.kindRgb(row.kind);
                boolean hover = mouseX >= palX + 2 && mouseX < palX + palW - 2
                    && mouseY >= rowY
                    && mouseY < rowY + LogicEditorRules.PAL_ROW
                    && mouseY < listBottom;
                if (row.type == null) {
                    SccGui.rect(
                        palX + 2,
                        rowY,
                        palX + palW - 2,
                        rowY + LogicEditorRules.PAL_ROW - 1,
                        StarFx.argb(rgb, hover ? 0.24F : 0.13F));
                    SccGui.rect(palX + 2, rowY, palX + 4, rowY + LogicEditorRules.PAL_ROW - 1, StarFx.argb(rgb, 1.0F));
                    boolean expanded = !collapsed.contains(row.kind.name()) || !search.getText()
                        .isEmpty();
                    fontRendererObj
                        .drawString(expanded ? "\u25BE" : "\u25B8", palX + 7, rowY + 4, StarFx.argb(rgb, 1.0F));
                    String label = tr(
                        "scc.logic.cat." + row.kind.name()
                            .toLowerCase(Locale.ROOT));
                    SccGui.clippedText(fontRendererObj, label, palX + 16, rowY + 4, palW - 20, StarFx.argb(rgb, 1.0F));
                } else {
                    if (hover) {
                        SccGui.rect(
                            palX + 2,
                            rowY,
                            palX + palW - 2,
                            rowY + LogicEditorRules.PAL_ROW - 1,
                            SccGui.ROW_HOVER);
                    }
                    SccGui.rect(
                        palX + 4,
                        rowY + 1,
                        palX + 5,
                        rowY + LogicEditorRules.PAL_ROW - 2,
                        StarFx.argb(rgb, 0.6F));
                    drawNodeIcon(row.type, palX + 8, rowY + 1, 12);
                    SccGui.clippedText(
                        fontRendererObj,
                        tr("scc.logic.node." + row.type),
                        palX + 24,
                        rowY + 4,
                        palW - 28,
                        SccGui.TEXT);
                }
            }
        } finally {
            GL11.glPopAttrib();
        }
        if (rows.size() > visibleRows && visibleRows > 0) {
            int heightPx = listBottom - listTop;
            int thumb = Math.max(10, heightPx * visibleRows / rows.size());
            int thumbY = listTop + (heightPx - thumb) * paletteScroll / Math.max(1, rows.size() - visibleRows);
            SccGui.rect(palX + palW - 3, thumbY, palX + palW - 2, thumbY + thumb, 0x80A0A8C0);
        }
        SccGui.fittedText(
            fontRendererObj,
            trf(
                "scc.logic.inspector.stats",
                Integer.valueOf(plan.nodes.size()),
                Integer.valueOf(LogicPlan.MAX_NODES),
                Integer.valueOf(plan.links.size())),
            palX + 4,
            palY + palH - 11,
            palW - 18,
            SccGui.MUTED);
    }

    private List<PalRow> paletteRows() {
        String needle = search == null ? ""
            : search.getText()
                .trim()
                .toLowerCase(Locale.ROOT);
        List<PalRow> rows = new ArrayList<PalRow>();
        for (LogicPlan.Kind kind : KINDS) {
            List<PalRow> children = new ArrayList<PalRow>();
            for (LogicPlan.Type type : LogicPlan.types()) {
                if (type.kind() != kind) {
                    continue;
                }
                String name = tr("scc.logic.node." + type.id()).toLowerCase(Locale.ROOT);
                String desc = tr("scc.logic.desc." + type.id()).toLowerCase(Locale.ROOT);
                if (needle.isEmpty() || name.contains(needle)
                    || type.id()
                        .contains(needle)
                    || desc.contains(needle)) {
                    children.add(new PalRow(kind, type.id()));
                }
            }
            if (!children.isEmpty() || needle.isEmpty()) {
                rows.add(new PalRow(kind, null));
                if (!needle.isEmpty() || !collapsed.contains(kind.name())) {
                    rows.addAll(children);
                }
            }
        }
        return rows;
    }

    private PalRow paletteRowAt(double mouseX, double mouseY) {
        if (!LogicLibrary.paletteOpen || mouseX < palX + 2 || mouseX >= palX + palW - 2) {
            return null;
        }
        int listTop = palY + LogicEditorRules.PAL_TOP + 2;
        if (mouseY < listTop || mouseY >= palY + palH - 14) {
            return null;
        }
        int index = (int) ((mouseY - listTop) / LogicEditorRules.PAL_ROW) + paletteScroll;
        List<PalRow> rows = paletteRows();
        return index >= 0 && index < rows.size() ? rows.get(index) : null;
    }

    private void drawLinks() {
        float time = StarFx.time();
        for (LogicPlan.Link link : plan.links) {
            LogicPlan.Node from = plan.node(link.from());
            LogicPlan.Node to = plan.node(link.to());
            if (from == null || to == null || from.kind() == null || to.kind() == null) {
                continue;
            }
            double x1 = sx(from.x + LogicEditorRules.nodeWidth(from));
            double y1 = sy(LogicEditorRules.portY(from, link.out()));
            double x2 = sx(to.x);
            double y2 = sy(LogicEditorRules.portY(to, link.in()));
            boolean routeLink = from.kind()
                .kind() == LogicPlan.Kind.ROUTE;
            boolean liveOn = routeLink || liveOn(from);
            drawBezier(
                x1,
                y1,
                x2,
                y2,
                LogicEditorRules.kindRgb(
                    from.kind()
                        .kind()),
                liveOn,
                time + link.from() * 7 + link.to() * 3);
        }
    }

    private void drawBezier(double x1, double y1, double x2, double y2, int rgb, boolean live, float phase) {
        double ctrl = Math.max(30.0D * zoom, Math.abs(x2 - x1) * 0.5D);
        double cx1 = x1 + ctrl;
        double cx2 = x2 - ctrl;
        int segments = 28;
        double[] xs = new double[segments + 1];
        double[] ys = new double[segments + 1];
        for (int i = 0; i <= segments; i++) {
            double t = (double) i / segments;
            double u = 1.0D - t;
            xs[i] = u * u * u * x1 + 3.0D * u * u * t * cx1 + 3.0D * u * t * t * cx2 + t * t * t * x2;
            ys[i] = u * u * u * y1 + 3.0D * u * u * t * y1 + 3.0D * u * t * t * y2 + t * t * t * y2;
        }
        float width = (float) Math.max(1.0D, 1.4D * zoom);
        int glow = StarFx.argb(rgb, live ? 0.22F : 0.08F);
        int core = live ? StarFx.argb(StarFx.blend(0xFF000000 | rgb, 0xFFFFFFFF, 0.25F), 0.95F)
            : StarFx.argb(rgb, 0.45F);
        for (int i = 0; i < segments; i++) {
            drawQuad(xs[i], ys[i], xs[i + 1], ys[i + 1], width * 3.2F, glow);
        }
        for (int i = 0; i < segments; i++) {
            drawQuad(xs[i], ys[i], xs[i + 1], ys[i + 1], width, core);
        }
        if (live) {
            float base = (StarFx.time() * 0.025F + phase * 0.01F) % 1.0F;
            for (int p = 0; p < 3; p++) {
                float t = (base + p / 3.0F) % 1.0F;
                int index = Math.min(segments - 1, (int) (t * segments));
                float frac = t * segments - index;
                double px = xs[index] + (xs[index + 1] - xs[index]) * frac;
                double py = ys[index] + (ys[index + 1] - ys[index]) * frac;
                float dot = (float) Math.max(0.8D, 1.1D * zoom);
                drawQuad(px - dot * 2.2F, py, px + dot * 2.2F, py, dot * 3.4F, StarFx.argb(rgb, 0.3F));
                drawQuad(px - dot, py, px + dot, py, dot * 2.0F, 0xFFFFFFFF);
            }
        }
    }

    private static void drawQuad(double x1, double y1, double x2, double y2, float width, int color) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double length = Math.sqrt(dx * dx + dy * dy);
        if (length < 0.01D) {
            return;
        }
        double nx = -dy / length * width / 2.0D;
        double ny = dx / length * width / 2.0D;
        float a = (color >>> 24) / 255.0F;
        float r = (color >> 16 & 255) / 255.0F;
        float g = (color >> 8 & 255) / 255.0F;
        float b = (color & 255) / 255.0F;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glColor4f(r, g, b, a);
        net.minecraft.client.renderer.Tessellator tessellator = net.minecraft.client.renderer.Tessellator.instance;
        tessellator.startDrawingQuads();
        tessellator.addVertex(x1 + nx, y1 + ny, 0.0D);
        tessellator.addVertex(x2 + nx, y2 + ny, 0.0D);
        tessellator.addVertex(x2 - nx, y2 - ny, 0.0D);
        tessellator.addVertex(x1 - nx, y1 - ny, 0.0D);
        tessellator.draw();
        GL11.glPopAttrib();
    }

    private boolean liveOn(LogicPlan.Node node) {
        if (node == null) {
            return false;
        }
        if ("blink".equals(node.type) && liveBlink.contains(Integer.valueOf(node.id))) {
            return blinkPhase(node);
        }
        Long value = live.get(Integer.valueOf(node.id));
        return value != null && value.longValue() != 0L;
    }

    private boolean blinkPhase(LogicPlan.Node node) {
        long high = Math.max(0L, Math.min(LogicPlan.MAX_BLINK, node.num("high")));
        long low = Math.max(0L, Math.min(LogicPlan.MAX_BLINK, node.num("low")));
        if (high == 0L) {
            return false;
        }
        if (low == 0L) {
            return true;
        }
        long now = mc != null && mc.theWorld != null ? mc.theWorld.getTotalWorldTime() : 0L;
        return Math.floorMod(now, high + low) < high;
    }

    private void drawNode(LogicPlan.Node node, boolean hovered, int[] hoverPort) {
        LogicPlan.Type type = node.kind();
        if (type == null) {
            int w = LogicEditorRules.NODE_W;
            int h = 30;
            SccGui.rect(node.x + 2, node.y + 3, node.x + w + 2, node.y + h + 3, 0x55000000);
            SccGui.rect(node.x, node.y, node.x + w, node.y + h, StarFx.argb(LogicEditorRules.BAD, 0.9F));
            SccGui.rect(node.x + 1, node.y + 1, node.x + w - 1, node.y + h - 1, 0xFF181C25);
            SccGui.clippedText(fontRendererObj, node.type, node.x + 5, node.y + 5, w - 10, SccGui.BAD);
            SccGui
                .clippedText(fontRendererObj, tr("scc.logic.err.type"), node.x + 5, node.y + 16, w - 10, SccGui.MUTED);
            return;
        }
        if (type.kind() == LogicPlan.Kind.NOTE) {
            drawNote(node, hovered);
            return;
        }
        int rgb = LogicEditorRules.kindRgb(type.kind());
        int w = LogicEditorRules.nodeWidth(node);
        int h = LogicEditorRules.nodeHeight(node, 1);
        boolean isSelected = selected.contains(Integer.valueOf(node.id));
        String error = liveErr.get(Integer.valueOf(node.id));
        SccGui.rect(node.x + 2, node.y + 3, node.x + w + 2, node.y + h + 3, 0x55000000);
        if (isSelected) {
            SccGui.rect(node.x - 2, node.y - 1, node.x + w + 2, node.y + h + 1, StarFx.argb(rgb, 0.3F));
            SccGui.rect(node.x - 1, node.y - 2, node.x + w + 1, node.y + h + 2, StarFx.argb(rgb, 0.3F));
        }
        int border = error != null ? LogicEditorRules.BAD
            : (isSelected ? StarFx.argb(StarFx.blend(0xFF000000 | rgb, 0xFFFFFFFF, 0.5F), 1.0F)
                : StarFx.argb(rgb, hovered ? 0.85F : 0.55F));
        SccGui.rect(node.x + 1, node.y, node.x + w - 1, node.y + h, border);
        SccGui.rect(node.x, node.y + 1, node.x + w, node.y + h - 1, border);
        SccGui.rect(node.x + 1, node.y + 1, node.x + w - 1, node.y + h - 1, 0xFF161A22);
        int headTop = StarFx.blend(0xFF000000 | rgb, 0xFF000000, 0.3F);
        int headBottom = StarFx.blend(0xFF000000 | rgb, 0xFF000000, 0.62F);
        StarFx.vGradient(node.x + 1, node.y + 1, node.x + w - 1, node.y + LogicEditorRules.HEAD, headTop, headBottom);
        SccGui.rect(node.x + 1, node.y + 1, node.x + w - 1, node.y + 2, 0x40FFFFFF);
        SccGui.rect(
            node.x + 1,
            node.y + LogicEditorRules.HEAD,
            node.x + w - 1,
            node.y + LogicEditorRules.HEAD + 1,
            StarFx.argb(rgb, 0.7F));
        drawNodeIcon(node.type, node.x + 3, node.y + 2, 11);
        String name = tr("scc.logic.node." + node.type);
        String value = valueText(node);
        int valueW = value.isEmpty() ? 0 : fontRendererObj.getStringWidth(value) + 6;
        SccGui.clippedText(
            fontRendererObj,
            name,
            node.x + 16,
            node.y + 4,
            w - 21 - valueW - (error != null ? 8 : 0),
            0xFFFFFFFF);
        if (!value.isEmpty()) {
            int color = liveOn(node) ? LogicEditorRules.ON_TEXT : LogicEditorRules.OFF_TEXT;
            fontRendererObj.drawString(
                value,
                node.x + w - 5 - fontRendererObj.getStringWidth(value) - (error != null ? 8 : 0),
                node.y + 4,
                color);
        }
        if (error != null) {
            SccGui.rect(node.x + w - 10, node.y + 3, node.x + w - 3, node.y + 11, LogicEditorRules.BAD);
            fontRendererObj.drawString("!", node.x + w - 8, node.y + 3, 0xFFFFFFFF);
        }
        int y = node.y + LogicEditorRules.HEAD + 3;
        if (LogicEditorRules.hasItem(node)) {
            LogicItemKey key = itemOf(node);
            SccGui.inset(node.x + 5, y, 18, 18);
            int color = LogicEditorRules.TEXT;
            String label;
            if (key != null) {
                ItemStack stack = key.display();
                if (stack != null) {
                    drawItemIcon(stack, node.x + 6, y + 1);
                }
                label = key.displayName();
            } else if (!node.param("item")
                .isEmpty()) {
                    label = trf(
                        "scc.logic.item.missing",
                        node.param("item")
                            .split("[^a-z0-9_:./-]", 2)[0]);
                    color = LogicEditorRules.BAD;
                } else if ("jobend".equals(node.type)) {
                    label = tr("scc.logic.item.any");
                    color = SccGui.MUTED;
                } else {
                    label = tr("scc.logic.pick");
                    color = SccGui.MUTED;
                }
            SccGui.clippedText(fontRendererObj, label, node.x + 27, y + 5, w - 32, color);
            y += LogicEditorRules.ITEM_H;
        }
        if ("display".equals(node.type)) {
            Long now = live.get(Integer.valueOf(node.id));
            String text = now == null ? "-" : shortNumber(now.longValue());
            GL11.glPushMatrix();
            GL11.glTranslatef(node.x + w / 2.0F - fontRendererObj.getStringWidth(text), y, 0.0F);
            GL11.glScalef(2.0F, 2.0F, 1.0F);
            fontRendererObj.drawString(text, 0, 0, SccGui.WARN);
            GL11.glPopMatrix();
            y += LogicEditorRules.BIG_H;
        }
        if (LogicEditorRules.hasSummary(node)) {
            int tx = node.x + 6;
            if ("blink".equals(node.type)) {
                boolean on = liveBlink.contains(Integer.valueOf(node.id)) && blinkPhase(node);
                StarFx.disc(node.x + 9, y + 4, 3, on ? 0xFFFFD27A : 0xFF3A404A);
                if (on) {
                    StarFx.disc(node.x + 9, y + 4, 5, StarFx.argb(0xFFD27A, 0.25F));
                }
                tx = node.x + 16;
            }
            boolean warning = "surplus".equals(node.type) && node.num("destroy") == 1L;
            SccGui.clippedText(
                fontRendererObj,
                summary(node),
                tx,
                y + 1,
                node.x + w - 6 - tx,
                warning ? LogicEditorRules.BAD : 0xFFA4C4C6);
            y += LogicEditorRules.ROW;
        }
        if ("route".equals(node.type)) {
            List<LogicPlan.RouteEntry> entries = LogicPlan.routeEntries(node);
            if (entries.isEmpty()) {
                SccGui
                    .clippedText(fontRendererObj, tr("scc.logic.route.none"), node.x + 6, y + 1, w - 12, SccGui.MUTED);
            }
            for (int i = 0; i < Math.min(5, entries.size()); i++) {
                if (i == 4 && entries.size() > 5) {
                    SccGui.clippedText(
                        fontRendererObj,
                        "+" + (entries.size() - 4),
                        node.x + 6,
                        y + 1 + i * 11,
                        w - 12,
                        SccGui.MUTED);
                    break;
                }
                LogicPlan.RouteEntry entry = entries.get(i);
                String line = (i + 1) + ". "
                    + (entry.item() == null ? "?"
                        : entry.item()
                            .displayName())
                    + " \u00B7 "
                    + entryShort(entry);
                SccGui.clippedText(fontRendererObj, line, node.x + 6, y + 1 + i * 11, w - 12, 0xFFCFE0FF);
            }
        }
        float pulse = 0.55F + 0.45F * (float) Math.sin(StarFx.time() * 0.25F);
        for (int i = 0; i < type.ins().length; i++) {
            int py = LogicEditorRules.portY(node, i);
            boolean connected = plan.into(node.id, i) != null;
            String portName = type.ins()[i];
            boolean routePort = "route".equals(portName);
            int portRgb = routePort ? LogicEditorRules.kindRgb(LogicPlan.Kind.ROUTE) : 0xFFA9B7C6;
            boolean fits = drag == Drag.LINK && linkFits(node, i);
            if (fits) {
                StarFx.disc(node.x, py, 7, StarFx.argb(LogicEditorRules.ROUTE_RGB, 0.3F * pulse));
                portRgb = LogicEditorRules.ROUTE_RGB;
            }
            boolean hoverPortHit = hoverPort != null && hoverPort[0] == node.id
                && hoverPort[1] == i
                && hoverPort[2] == 0;
            drawPort(
                node.x,
                py,
                portRgb,
                connected || hoverPortHit,
                "bool".equals(LogicPlan.portKind(node.type, portName, false)),
                drag == Drag.LINK && !fits);
            String label = tr("scc.logic.port." + portName);
            if (!connected && !routePort) {
                label = label + " " + node.param(portName);
            }
            SccGui.clippedText(
                fontRendererObj,
                label,
                node.x + 6,
                py - 4,
                w / 2 + 14,
                connected ? LogicEditorRules.TEXT : SccGui.MUTED);
        }
        for (int i = 0; i < type.outs().length; i++) {
            int py = LogicEditorRules.portY(node, i);
            boolean connected = false;
            for (LogicPlan.Link link : plan.links) {
                if (link.from() == node.id && link.out() == i) {
                    connected = true;
                    break;
                }
            }
            boolean hoverPortHit = hoverPort != null && hoverPort[0] == node.id
                && hoverPort[1] == i
                && hoverPort[2] == 1;
            drawPort(
                node.x + w,
                py,
                rgb,
                connected || hoverPortHit,
                type.kind() != LogicPlan.Kind.ROUTE && LogicPlan.boolOut(node),
                false);
            String label = tr("scc.logic.port." + type.outs()[i]);
            fontRendererObj.drawString(
                label,
                node.x + w - 6 - fontRendererObj.getStringWidth(label),
                py - 4,
                LogicEditorRules.TEXT);
        }
    }

    private void drawNote(LogicPlan.Node node, boolean hovered) {
        int w = LogicEditorRules.nodeWidth(node);
        int h = LogicEditorRules.nodeHeight(node, noteLines(node));
        int rgb = LogicEditorRules.noteRgb(node);
        boolean isSelected = selected.contains(Integer.valueOf(node.id));
        SccGui.rect(node.x + 2, node.y + 3, node.x + w + 2, node.y + h + 3, 0x44000000);
        if (isSelected) {
            SccGui.rect(node.x - 2, node.y - 2, node.x + w + 2, node.y + h + 2, StarFx.argb(rgb, 0.35F));
        }
        SccGui.rect(node.x, node.y, node.x + w, node.y + h, StarFx.argb(rgb, !hovered && !isSelected ? 0.55F : 0.9F));
        SccGui.rect(node.x + 1, node.y + 1, node.x + w - 1, node.y + h - 1, 0xFF141821);
        SccGui.rect(node.x + 1, node.y + 1, node.x + 4, node.y + h - 1, StarFx.argb(rgb, 1.0F));
        String text = node.param("note");
        boolean blank = text.trim()
            .isEmpty();
        if (blank) {
            text = tr("scc.logic.note.empty");
        }
        List<String> lines;
        try {
            lines = fontRendererObj.listFormattedStringToWidth(text, Math.max(20, w - 14));
        } catch (RuntimeException exception) {
            lines = Collections.singletonList(text);
        }
        if (lines == null) {
            lines = Collections.singletonList(text);
        }
        for (int i = 0; i < lines.size(); i++) {
            fontRendererObj
                .drawString(lines.get(i), node.x + 9, node.y + 6 + i * 10, blank ? SccGui.MUTED : 0xFFEDEDF2);
        }
    }

    private void drawPort(int x, int y, int rgb, boolean connected, boolean square, boolean dim) {
        float alpha = dim ? 0.35F : 1.0F;
        if (square) {
            SccGui.rect(x - 4, y - 4, x + 4, y + 4, StarFx.argb(rgb, 0.22F * alpha));
            SccGui.rect(x - 2, y - 2, x + 3, y + 3, StarFx.argb(rgb, alpha));
            SccGui.rect(
                x - 1,
                y - 1,
                x + 2,
                y + 2,
                connected ? StarFx.argb(StarFx.blend(0xFF000000 | rgb, 0xFFFFFFFF, 0.35F), alpha) : 0xFF0C1017);
            if (connected) {
                SccGui.rect(x, y, x + 1, y + 1, 0xFFFFFFFF);
            }
        } else {
            StarFx.disc(x, y, 4, StarFx.argb(rgb, 0.25F * alpha));
            StarFx.disc(
                x,
                y,
                2,
                connected ? StarFx.argb(StarFx.blend(0xFF000000 | rgb, 0xFFFFFFFF, 0.35F), alpha) : 0xFF0C1017);
            StarFx.ring(x, y, 2, StarFx.argb(rgb, alpha));
            if (connected) {
                StarFx.px(x, y, 0xFFFFFFFF);
            }
        }
    }

    private String valueText(LogicPlan.Node node) {
        LogicPlan.Type type = node.kind();
        if (type == null || type.kind() == LogicPlan.Kind.ROUTE || "display".equals(node.type)) {
            return "";
        }
        if ("blink".equals(node.type)) {
            return liveBlink.contains(Integer.valueOf(node.id)) ? (blinkPhase(node) ? "\u25CF" : "\u25CB") : "";
        }
        Long value = live.get(Integer.valueOf(node.id));
        if (value == null) {
            return liveSeen ? "" : "\u2026";
        }
        if (!"power".equals(node.type) && (!"machine".equals(node.type) || !"fill".equals(node.param("what")))) {
            if ("order".equals(node.type)) {
                return value.longValue() != 0L ? "\u25B6" : "";
            }
            if ("calc".equals(node.type)) {
                return value.longValue() != 0L ? "\u25B6" : "||";
            }
            if (LogicPlan.boolOut(node) && type.outs().length > 0) {
                return value.longValue() != 0L ? "1" : "0";
            }
            return shortNumber(value.longValue());
        }
        return value.longValue() + "%";
    }

    private static String shortNumber(long value) {
        long abs = Math.abs(value);
        if (abs >= 1000000000L) {
            return String.format(Locale.ROOT, "%.1fB", value / 1000000000.0D);
        }
        if (abs >= 1000000L) {
            return String.format(Locale.ROOT, "%.1fM", value / 1000000.0D);
        }
        if (abs >= 10000L) {
            return String.format(Locale.ROOT, "%.1fK", value / 1000.0D);
        }
        return Long.toString(value);
    }

    private String summary(LogicPlan.Node node) {
        switch (node.type) {
            case "clock":
                return trf("scc.logic.sum.clock", node.param("secs"));
            case "daytime":
                return tr(node.num("night") != 0L ? "scc.logic.night.1" : "scc.logic.night.0");
            case "const":
                return node.param("value");
            case "compare":
                return "A " + node.param("op") + " B";
            case "math":
                if ("min".equals(node.param("op")) || "max".equals(node.param("op"))) {
                    return node.param("op") + "(A, B)";
                }
                return "A " + node.param("op") + " B";
            case "delay":
                return trf("scc.logic.sum.delay", node.param("secs"));
            case "order":
                return "edge".equals(node.param("mode")) ? trf("scc.logic.sum.order.edge", node.param("amount"))
                    : trf("scc.logic.sum.order.fill", plan.into(node.id, 1) != null ? "\u2192" : node.param("target"));
            case "redstone_out":
                return tr("scc.logic.side." + node.param("side")) + " \u00B7 "
                    + tr("scc.logic.rsmode." + node.param("mode"));
            case "message":
                return node.param("text")
                    .isEmpty() ? "-" : "\u201C" + node.param("text") + "\u201D";
            case "machine":
                return tr("scc.logic.what." + node.param("what")) + ": " + procName(node);
            case "calc":
                return procName(node);
            case "jobend":
                return tr("scc.logic.jobend." + node.param("what"));
            case "radio_rx":
            case "radio_tx":
                return node.param("channel")
                    .trim()
                    .isEmpty() ? tr("scc.logic.channel.none") : trf("scc.logic.sum.channel", node.param("channel"));
            case "player":
                if ("near".equals(node.param("what"))) {
                    return trf(
                        "scc.logic.sum.player.near",
                        node.param("range"),
                        node.param("name")
                            .trim()
                            .isEmpty() ? tr("scc.logic.player.anyone") : node.param("name"));
                }
                return node.param("name")
                    .trim()
                    .isEmpty() ? tr("scc.logic.sum.player.count")
                        : trf("scc.logic.sum.player.online", node.param("name"));
            case "blink":
                return trf("scc.logic.sum.blink", node.param("high"), node.param("low"));
            case "surplus":
                return node.num("destroy") == 1L ? trf("scc.logic.sum.surplus.destroy", node.param("keep"))
                    : trf("scc.logic.sum.surplus", node.param("keep"), tr("scc.logic.side." + node.param("side")));
            default:
                return "";
        }
    }

    private void drawStatus() {
        int y = top + panelH - LogicEditorRules.STATUS_H - 3;
        SccGui.rect(left + 4, y, left + panelW - 4, y + LogicEditorRules.STATUS_H, SccGui.INSET_BG);
        int errors = 0;
        for (LogicPlan.Node node : plan.nodes) {
            if (liveErr.containsKey(Integer.valueOf(node.id))) {
                errors++;
            }
        }
        String text;
        int color;
        if (plan.nodes.isEmpty()) {
            text = tr("scc.logic.status.empty");
            color = 0x008D9BEB;
        } else if (errors > 0) {
            text = trf("scc.logic.status.errors", Integer.valueOf(liveActive), Integer.valueOf(errors));
            color = 0x00F06058;
        } else if (liveActive > 0) {
            text = trf("scc.logic.status.running", Integer.valueOf(liveActive));
            color = 0x007BD88F;
        } else {
            text = tr("scc.logic.status.idle");
            color = 0x005FC9F8;
        }
        if (plan.needsTicks() && !plan.nodes.isEmpty()) {
            text = text + " \u00B7 " + tr("scc.logic.status.ticks");
        }
        StarFx.disc(left + 8, y + 4, 3, liveActive > 0 ? SccGui.GOOD : SccGui.ACCENT);
        if (liveActive > 0) {
            StarFx.disc(left + 8, y + 4, 5, StarFx.argb(SccGui.GOOD, 0.2F));
        }
        int x = left + 16;
        fontRendererObj.drawString(text, x, y + 3, 0xFF000000 | color);
        x += fontRendererObj.getStringWidth(text) + 12;
        String note;
        int noteCol;
        long now = System.currentTimeMillis();
        if (now - noteAt < noteMillis && !noteText.isEmpty()) {
            note = noteText;
            noteCol = noteColor;
        } else if ("pending".equals(saveState)) {
            note = tr("scc.logic.save.pending");
            noteCol = SccGui.WARN;
        } else if (saveState.isEmpty()) {
            note = tr("scc.logic.save.ok");
            noteCol = SccGui.GOOD;
        } else {
            note = trf("scc.logic.save.error", errorText(saveState));
            noteCol = SccGui.BAD;
        }
        int available = left + panelW - 10 - x;
        if (available > 20) {
            SccGui.fittedText(fontRendererObj, note, x, y + 3, available, noteCol);
            x += Math.min(available, fontRendererObj.getStringWidth(note)) + 12;
        }
        String hint = tr("scc.logic.hint");
        int hintRoom = left + panelW - 10 - x;
        if (fontRendererObj.getStringWidth(hint) > hintRoom) {
            hint = tr("scc.logic.hint.short");
        }
        if (fontRendererObj.getStringWidth(hint) <= hintRoom && hintRoom > 0) {
            fontRendererObj
                .drawString(hint, left + panelW - 10 - fontRendererObj.getStringWidth(hint), y + 3, SccGui.MUTED);
        }
    }

    private static void drawNodeIcon(String type, int x, int y, int size) {
        String glyph = glyphOf(type);
        if (glyph != null) {
            int color = SccGui.GLYPH;
            int width = glyph.length() * 4;
            GL11.glPushMatrix();
            GL11.glTranslatef(x + Math.max(0, (size - width) / 2), y + Math.max(0, (size - 8) / 2), 0.0F);
            float scale = size / 12.0F * 0.8F;
            GL11.glScalef(scale, scale, 1.0F);
            net.minecraft.client.Minecraft.getMinecraft().fontRenderer.drawString(glyph, 0, 0, color);
            GL11.glPopMatrix();
            return;
        }
        ItemStack icon = iconForNode(type);
        if (icon != null && icon.getItem() != null && net.minecraft.client.Minecraft.getMinecraft() != null) {
            ItemLight.gui();
            try {
                GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                GL11.glPushMatrix();
                GL11.glTranslatef(x, y, 0.0F);
                float scale = size / 16.0F;
                GL11.glScalef(scale, scale, 1.0F);
                net.minecraft.client.gui.GuiScreen.itemRender.renderItemAndEffectIntoGUI(
                    net.minecraft.client.Minecraft.getMinecraft().fontRenderer,
                    net.minecraft.client.Minecraft.getMinecraft()
                        .getTextureManager(),
                    icon,
                    0,
                    0);
                GL11.glPopMatrix();
                GL11.glPopAttrib();
            } catch (Throwable ignored) {
                // foreign icons must not break drawing
            } finally {
                RenderHelper.disableStandardItemLighting();
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            }
        } else {
            SccGui.rect(x + 1, y + 1, x + size - 1, y + size - 1, StarFx.argb(0x8D9BEB, 0.25F));
        }
    }

    private static String glyphOf(String type) {
        switch (type == null ? "" : type) {
            case "and":
                return "&";
            case "or":
                return "\u22651";
            case "xor":
                return "=1";
            case "not":
                return "!";
            case "math":
                return "\u00B1";
            case "edge":
                return "\u2191";
            case "counter":
                return "#";
            case "const":
                return "42";
            default:
                return null;
        }
    }

    private static ItemStack iconForNode(String type) {
        switch (type == null ? "" : type) {
            case "stock":
                return new ItemStack(Blocks.chest);
            case "onorder":
                return new ItemStack(Items.minecart);
            case "power":
                return new ItemStack(Items.redstone);
            case "redstone":
                return new ItemStack(Blocks.redstone_block);
            case "clock":
                return new ItemStack(Items.clock);
            case "daytime":
                return new ItemStack(Blocks.daylight_detector);
            case "jobs":
                return new ItemStack(Blocks.crafting_table);
            case "machine":
                return new ItemStack(Blocks.furnace);
            case "jobend":
                return new ItemStack(Blocks.noteblock);
            case "radio_rx":
                return new ItemStack(Items.gold_ingot);
            case "radio_tx":
                return new ItemStack(Items.redstone);
            case "player":
                return new ItemStack(Items.skull, 1, 3);
            case "compare":
                return new ItemStack(Items.comparator);
            case "delay":
                return new ItemStack(Items.repeater);
            case "latch":
                return new ItemStack(Blocks.lever);
            case "blink":
                return new ItemStack(Blocks.redstone_lamp);
            case "order":
                return new ItemStack(Blocks.hopper);
            case "redstone_out":
                return new ItemStack(Blocks.redstone_torch);
            case "message":
                return new ItemStack(Items.book);
            case "display":
                return new ItemStack(Items.item_frame);
            case "calc":
                return new ItemStack(Blocks.furnace);
            case "surplus":
                return new ItemStack(Blocks.hopper);
            case "route":
                return new ItemStack(Items.map);
            case "note":
                return new ItemStack(Items.sign);
            default:
                return new ItemStack(Items.paper);
        }
    }

    void drawItemIcon(ItemStack stack, int x, int y) {
        if (stack == null || stack.getItem() == null || mc == null) {
            return;
        }
        ItemLight.gui();
        try {
            GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), stack, x, y);
            GL11.glPopAttrib();
        } catch (Throwable ignored) {
            // broken foreign items stay visible as a slot
        } finally {
            RenderHelper.disableStandardItemLighting();
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        }
    }

    void drawItemCount(int count, int x, int y) {
        if (count <= 1) {
            return;
        }
        String text = count > 64 ? "x" + count : Integer.toString(count);
        GL11.glPushMatrix();
        GL11.glTranslatef(x, y, 0.0F);
        GL11.glScalef(0.75F, 0.75F, 1.0F);
        fontRendererObj.drawStringWithShadow(text, 1, 1, 0xFFFFFF);
        GL11.glPopMatrix();
    }

    private static LogicItemKey itemOf(LogicPlan.Node node) {
        String text = node.param("item");
        return text.isEmpty() ? null : LogicItemKey.decode(text);
    }

    // ------------------------------------------------------------------
    // Palette helpers and pickers
    // ------------------------------------------------------------------

    private static List<String> wrapLines(String text, int maxWidth, int maxLines) {
        List<String> result = new ArrayList<String>();
        if (text == null || text.isEmpty()) {
            result.add("");
            return result;
        }
        String rest = text;
        net.minecraft.client.gui.FontRenderer font = net.minecraft.client.Minecraft.getMinecraft() == null ? null
            : net.minecraft.client.Minecraft.getMinecraft().fontRenderer;
        while (!rest.isEmpty() && result.size() < maxLines) {
            if (font == null) {
                result.add(rest);
                break;
            }
            List<String> lines = font.listFormattedStringToWidth(rest, Math.max(4, maxWidth));
            if (lines == null || lines.isEmpty()) {
                result.add(rest);
                break;
            }
            result.add(lines.get(0));
            int cut = rest.indexOf(lines.get(0));
            if (cut < 0 || lines.get(0)
                .isEmpty()) {
                break;
            }
            rest = rest.substring(
                cut + lines.get(0)
                    .length())
                .trim();
        }
        return result;
    }

    int drawWrapped(String text, int x, int y, int maxWidth, int maxLines, int color) {
        List<String> lines = wrapLines(text, maxWidth, maxLines);
        int lineY = y;
        for (String line : lines) {
            fontRendererObj.drawString(line, x, lineY, color);
            lineY += 10;
        }
        return lines.size() * 10;
    }

    List<String> machines() {
        return machines;
    }

    String categoryName(String category) {
        if (category == null || category.isEmpty()) {
            return "?";
        }
        if ("minecraft:crafting".equals(category)) {
            return new ItemStack(Blocks.crafting_table).getDisplayName();
        }
        ItemStack icon = categoryIcon(category);
        return icon == null ? category : icon.getDisplayName();
    }

    ItemStack categoryIcon(String category) {
        if (category == null || category.isEmpty()) {
            return null;
        }
        try {
            Block block = (Block) Block.blockRegistry.getObject(category);
            if (block != null) {
                Item item = Item.getItemFromBlock(block);
                if (item != null) {
                    return new ItemStack(item, 1, 0);
                }
            }
            Item item = (Item) Item.itemRegistry.getObject(category);
            if (item != null) {
                return new ItemStack(item, 1, 0);
            }
        } catch (Throwable ignored) {
            // fall through
        }
        if (category.contains("furnace") || category.contains("smelt")
            || category.contains("blast")
            || category.contains("craft")) {
            return new ItemStack(Blocks.furnace);
        }
        return null;
    }

    String entryShort(LogicPlan.RouteEntry entry) {
        if (entry == null) {
            return "?";
        }
        if (entry.own()) {
            return categoryName(entry.category());
        }
        LogicRouteInfo.Recipe recipe = entry.item() == null ? null
            : findRouteRecipe(
                entry.item()
                    .encode(),
                entry.recipeId());
        if (recipe != null && !recipe.category()
            .isEmpty()) {
            return categoryName(recipe.category());
        }
        return entry.recipeId() == null || entry.recipeId()
            .isEmpty() ? "?" : entry.recipeId();
    }

    void drawRecipeCard(LogicRouteInfo.Recipe recipe, int x, int y, int width, int height) {
        int cy = y + height / 2;
        int tx = x;
        List<LogicItemKey> inputs = recipe.inputs();
        int shown = Math.min(3, inputs.size());
        for (int i = 0; i < shown; i++) {
            ItemStack stack = inputs.get(i) == null ? null
                : inputs.get(i)
                    .display();
            if (stack != null) {
                drawItemIcon(stack, tx, cy - 8);
            }
            tx += 19;
        }
        if (inputs.size() > shown) {
            fontRendererObj.drawString("+" + (inputs.size() - shown), tx - 16, cy - 4, SccGui.MUTED);
        }
        tx += 4;
        SccGui.arrow(tx, cy, 12, SccGui.MUTED);
        tx += 17;
        ItemStack out = recipe.output() == null ? null
            : recipe.output()
                .display();
        if (out != null) {
            drawItemIcon(out, tx, cy - 8);
            drawItemCount(recipe.outputCount(), tx, cy - 8);
        }
        tx += 20;
        int textW = x + width - tx;
        if (textW < 20) {
            return;
        }
        String name = recipe.output() == null ? "?"
            : recipe.output()
                .displayName();
        String cat = recipe.category()
            .isEmpty() ? tr("scc.logic.route.own") : categoryName(recipe.category());
        fontRendererObj.drawString(name, tx, cy - 9, SccGui.TEXT);
        SccGui.clippedText(fontRendererObj, cat + " \u00B7 " + recipe.id(), tx, cy, Math.max(10, textW), SccGui.MUTED);
    }

    void openPicker(boolean allowFluids, LogicItemPickerScreen.Pick callback) {
        mc.displayGuiScreen(new LogicItemPickerScreen(this, allowFluids, callback));
    }

    void requestRouteRecipes(String key) {
        if (key == null || key.isEmpty() || recipeRequests.contains(key)) {
            return;
        }
        recipeRequests.add(key);
        recipeCache.put(key, Collections.<LogicRouteInfo.Recipe>emptyList());
        send(LogicEditPayload.ROUTE_RECIPES, key);
    }

    List<LogicRouteInfo.Recipe> recipeCache(String key) {
        if (key == null || key.isEmpty()) {
            return Collections.emptyList();
        }
        List<LogicRouteInfo.Recipe> cached = recipeCache.get(key);
        if (cached == null) {
            requestRouteRecipes(key);
            cached = recipeCache.get(key);
            if (cached == null) {
                return null;
            }
        }
        return cached;
    }

    LogicRouteInfo.Recipe findRouteRecipe(String queryKey, String recipeId) {
        if (recipeId == null || recipeId.isEmpty()) {
            return null;
        }
        LogicRouteInfo.Recipe direct = recipeById.get(recipeId);
        if (direct != null) {
            return direct;
        }
        if (queryKey != null && !queryKey.isEmpty()) {
            List<LogicRouteInfo.Recipe> list = recipeCache(queryKey);
            if (list != null) {
                for (LogicRouteInfo.Recipe recipe : list) {
                    if (recipeId.equals(recipe.id())) {
                        recipeById.put(recipeId, recipe);
                        return recipe;
                    }
                }
            }
        }
        return null;
    }

    private void openRoute(int nodeId) {
        LogicPlan.Node node = plan.node(nodeId);
        if (node != null && "route".equals(node.type)) {
            route = new LogicRouteEditor(this, nodeId);
            route.layout();
        }
    }

    void closeRoute() {
        route = null;
    }

    void snapshotPlan() {
        snapshot();
    }

    void planChanged() {
        changed();
    }

    LogicPlan currentPlan() {
        return plan;
    }

    // ------------------------------------------------------------------
    // Overlays
    // ------------------------------------------------------------------

    private void toggleOverlay(Overlay next) {
        overlay = overlay == next ? Overlay.NONE : next;
        overlayScroll = 0;
        deleteArmedUntil = 0L;
        deleteShownArmed = false;
        if (overlay == Overlay.LIBRARY) {
            library = LogicLibrary.list();
            librarySel = Math.max(0, Math.min(librarySel, Math.max(0, library.size() - 1)));
        }
        layoutOverlay();
    }

    private void layoutOverlay() {
        overlayButtons.clear();
        String oldLibName = libName == null ? null : libName.getText();
        String oldLibDesc = libDesc == null ? null : libDesc.getText();
        boolean oldNameFocused = libName != null && libName.isFocused();
        boolean oldDescFocused = libDesc != null && libDesc.isFocused();
        libName = null;
        libDesc = null;
        libSaveButton = null;
        libLoadButton = null;
        libInsertButton = null;
        libDeleteButton = null;
        libFolderButton = null;
        if (overlay == Overlay.NONE) {
            return;
        }
        ow = Math.min(
            panelW - 40,
            overlay == Overlay.HELP ? LogicEditorRules.HELP_OVERLAY_W : LogicEditorRules.LIST_OVERLAY_W);
        oh = Math.min(
            panelH - 44,
            overlay == Overlay.HELP ? LogicEditorRules.HELP_OVERLAY_H : LogicEditorRules.LIST_OVERLAY_H);
        if (overlay == Overlay.PICK_CALC) {
            ow = Math.min(panelW - 40, LogicEditorRules.PICK_CALC_W);
            oh = Math.min(panelH - 44, 40 + Math.max(1, procs.size()) * 22 + 10);
        }
        ow = Math.max(220, ow);
        oh = Math.max(150, oh);
        ox = left + (panelW - ow) / 2;
        oy = top + 18 + Math.max(0, (panelH - 18 - oh) / 2);
        overlayButtons.add(new SccButton(tr("scc.logic.overlay.close"), new Runnable() {

            @Override
            public void run() {
                toggleOverlay(overlay);
            }
        }).bounds(ox + ow - 56, oy + 3, 52, 12));
        int listW = listW();
        int rightX = ox + 8 + listW + 8;
        int rightW = ow - listW - 24;
        if (overlay == Overlay.TEMPLATES) {
            overlayButtons.add(new SccButton(tr("scc.logic.tpl.insert"), new Runnable() {

                @Override
                public void run() {
                    insertTemplate(
                        LogicTemplates.IDS[Math.max(0, Math.min(templateSel, LogicTemplates.IDS.length - 1))]);
                }
            }).bounds(ox + ow - 118, oy + oh - 20, 110, 14)
                .selected(true)
                .tipLines(Collections.singletonList(tr("scc.logic.tpl.insert.tip"))));
        } else if (overlay == Overlay.LIBRARY) {
            libName = new GuiTextField(fontRendererObj, ox + 9, oy + 32, listW - 2, 12);
            libName.setMaxStringLength(48);
            libName.setEnableBackgroundDrawing(false);
            libDesc = new GuiTextField(fontRendererObj, ox + 9, oy + 47, listW - 2, 12);
            libDesc.setMaxStringLength(160);
            libDesc.setEnableBackgroundDrawing(false);
            if (oldLibName != null) {
                libName.setText(oldLibName);
            }
            if (oldLibDesc != null) {
                libDesc.setText(oldLibDesc);
            }
            if (oldNameFocused) {
                libName.setFocused(true);
            }
            if (oldDescFocused) {
                libDesc.setFocused(true);
            }
            libSaveButton = new SccButton(
                tr(selected.isEmpty() ? "scc.logic.lib.save" : "scc.logic.lib.save.sel"),
                new Runnable() {

                    @Override
                    public void run() {
                        librarySave();
                    }
                }).bounds(ox + 8, oy + 62, listW, 14)
                    .selected(true)
                    .tipLines(Collections.singletonList(tr("scc.logic.lib.save.tip")));
            overlayButtons.add(libSaveButton);
            int buttonW = Math.max(20, (rightW - 8) / 3);
            libLoadButton = new SccButton(tr("scc.logic.lib.load"), new Runnable() {

                @Override
                public void run() {
                    libraryUse(false);
                }
            }).bounds(rightX, oy + oh - 38, buttonW, 14)
                .tipLines(Collections.singletonList(tr("scc.logic.lib.load.tip")));
            overlayButtons.add(libLoadButton);
            libInsertButton = new SccButton(tr("scc.logic.lib.insert"), new Runnable() {

                @Override
                public void run() {
                    libraryUse(true);
                }
            }).bounds(rightX + buttonW + 4, oy + oh - 38, buttonW, 14)
                .selected(true)
                .tipLines(Collections.singletonList(tr("scc.logic.lib.insert.tip")));
            overlayButtons.add(libInsertButton);
            boolean armed = deleteArmedUntil > System.currentTimeMillis();
            deleteShownArmed = armed;
            libDeleteButton = new SccButton(
                tr(armed ? "scc.logic.lib.delete.confirm" : "scc.logic.lib.delete"),
                new Runnable() {

                    @Override
                    public void run() {
                        libraryDelete();
                    }
                }).bounds(rightX + 2 * (buttonW + 4), oy + oh - 38, rightW - 2 * (buttonW + 4), 14)
                    .tipLines(Collections.singletonList(tr("scc.logic.lib.delete.tip")));
            overlayButtons.add(libDeleteButton);
            libFolderButton = new SccButton(tr("scc.logic.lib.folder"), new Runnable() {

                @Override
                public void run() {
                    try {
                        java.awt.Desktop.getDesktop()
                            .open(LogicLibrary.dir());
                    } catch (Throwable ignored) {
                        // headless or unsupported desktop
                    }
                }
            }).bounds(ox + 8, oy + oh - 20, listW, 14)
                .tipLines(
                    Collections.singletonList(
                        trf(
                            "scc.logic.lib.folder.tip",
                            LogicLibrary.dir()
                                .toString())));
            overlayButtons.add(libFolderButton);
        } else if (overlay == Overlay.HELP) {
            overlayButtons.add(
                new SccButton(
                    tr(LogicLibrary.inspectorAuto ? "scc.logic.help.auto.on" : "scc.logic.help.auto.off"),
                    new Runnable() {

                        @Override
                        public void run() {
                            LogicLibrary.inspectorAuto = !LogicLibrary.inspectorAuto;
                            LogicLibrary.savePrefs();
                            layoutOverlay();
                        }
                    }).bounds(ox + 8, oy + oh - 20, ow - 16, 14)
                        .selected(LogicLibrary.inspectorAuto)
                        .tipLines(Collections.singletonList(tr("scc.logic.help.auto.tip"))));
        }
    }

    private int listW() {
        return Math.min(196, ow / 2 - 20);
    }

    private void drawOverlay(int mouseX, int mouseY) {
        SccGui.rect(left, top + 16, left + panelW, top + panelH, 0x90000000);
        int rgb = overlay == Overlay.HELP ? LogicEditorRules.LOGIC_RGB
            : (overlay == Overlay.LIBRARY ? LogicEditorRules.SOURCE_RGB : LogicEditorRules.ACTION_RGB);
        SccGui.panel(ox, oy, ow, oh, SccGui.BG);
        SccGui.header(ox + 1, oy + 1, ow - 2, 14);
        StarFx.frame(ox, oy, ow, oh, rgb);
        String titleKey;
        switch (overlay) {
            case TEMPLATES:
                titleKey = "scc.logic.tpl.title";
                break;
            case LIBRARY:
                titleKey = "scc.logic.lib.title";
                break;
            case PICK_CALC:
                titleKey = "scc.logic.calc.pick";
                break;
            default:
                titleKey = "scc.logic.help.title";
                break;
        }
        SccGui.clippedText(fontRendererObj, tr(titleKey), ox + 8, oy + 4, ow - 72, 0xFF000000 | rgb);
        List<String> tooltip = null;
        if (overlay == Overlay.TEMPLATES) {
            tooltip = drawTemplates(mouseX, mouseY);
        } else if (overlay == Overlay.LIBRARY) {
            tooltip = drawLibrary(mouseX, mouseY);
        } else if (overlay == Overlay.HELP) {
            drawHelp();
        } else if (overlay == Overlay.PICK_CALC) {
            drawPickCalc(mouseX, mouseY);
        }
        for (SccButton button : overlayButtons) {
            button.render(fontRendererObj, mouseX, mouseY);
        }
        if (overlay == Overlay.LIBRARY && libName != null && libDesc != null) {
            SccGui.inset(ox + 8, oy + 31, listW(), 14);
            SccGui.inset(ox + 8, oy + 46, listW(), 14);
            libName.drawTextBox();
            libDesc.drawTextBox();
            if (libName.getText()
                .isEmpty() && !libName.isFocused()) {
                fontRendererObj.drawString(
                    tr("scc.logic.lib.name"),
                    libName.xPosition + 2,
                    libName.yPosition + 2,
                    SccGui.HINT_TEXT);
            }
            if (libDesc.getText()
                .isEmpty() && !libDesc.isFocused()) {
                fontRendererObj.drawString(
                    tr("scc.logic.lib.desc"),
                    libDesc.xPosition + 2,
                    libDesc.yPosition + 2,
                    SccGui.HINT_TEXT);
            }
        }
        List<String> buttonTips = SccButton.tooltipAt(overlayButtons, mouseX, mouseY);
        if (buttonTips != null) {
            SccGui.tooltip(fontRendererObj, buttonTips, mouseX, mouseY, width, height);
        } else if (tooltip != null) {
            SccGui.tooltip(fontRendererObj, tooltip, mouseX, mouseY, width, height);
        }
    }

    private List<String> drawTemplates(int mouseX, int mouseY) {
        int listW = listW();
        int lx = ox + 8;
        int ly = oy + 20;
        int lh = oh - 28;
        SccGui.inset(lx, ly, listW, lh);
        String[] ids = LogicTemplates.IDS;
        templateSel = Math.max(0, Math.min(templateSel, ids.length - 1));
        for (int i = 0; i < ids.length; i++) {
            int rowY = ly + 1 + i * LogicEditorRules.TPL_ROW;
            if (rowY + LogicEditorRules.TPL_ROW > ly + lh) {
                break;
            }
            boolean hover = mouseX >= lx && mouseX < lx + listW
                && mouseY >= rowY
                && mouseY < rowY + LogicEditorRules.TPL_ROW;
            if (i == templateSel) {
                SccGui.rect(
                    lx + 1,
                    rowY,
                    lx + listW - 1,
                    rowY + LogicEditorRules.TPL_ROW,
                    StarFx.argb(LogicEditorRules.ACTION_RGB, 0.22F));
            } else if (hover) {
                SccGui.rect(lx + 1, rowY, lx + listW - 1, rowY + LogicEditorRules.TPL_ROW, SccGui.ROW_HOVER);
            }
            drawItemIcon(templateIcon(ids[i]), lx + 4, rowY + 7);
            SccGui.fittedText(
                fontRendererObj,
                tr("scc.logic.tpl." + ids[i]),
                lx + 24,
                rowY + 5,
                listW - 28,
                i == templateSel ? SccGui.WARN : SccGui.TEXT);
            SccGui.fittedText(
                fontRendererObj,
                tr("scc.logic.tpl." + ids[i] + ".short"),
                lx + 24,
                rowY + 16,
                listW - 28,
                SccGui.MUTED);
        }
        int px = lx + listW + 8;
        int pw = ow - listW - 24;
        String id = ids[templateSel];
        LogicPlan preview = LogicTemplates.build(id, new java.util.function.Function<String, String>() {

            @Override
            public String apply(String key) {
                return tr(key);
            }
        });
        int ph = Math.min(150, Math.max(40, oh - 110));
        LogicPreview.draw(fontRendererObj, preview, px, ly, pw, ph);
        int ty = ly + ph + 6;
        fontRendererObj.drawString(tr("scc.logic.tpl." + id), px, ty, SccGui.WARN);
        ty += 12;
        int lines = Math.max(1, (oy + oh - 26 - ty) / 10);
        drawWrapped(tr("scc.logic.tpl." + id + ".desc"), px, ty, pw, lines, 0xFFA4C4C6);
        SccGui.clippedText(
            fontRendererObj,
            trf("scc.logic.tpl.hint", Integer.valueOf(preview.nodes.size())),
            px,
            oy + oh - 17,
            Math.max(10, pw - 116),
            SccGui.MUTED);
        return null;
    }

    private static ItemStack templateIcon(String id) {
        switch (id == null ? "" : id) {
            case "iron_alarm":
                return new ItemStack(Items.iron_ingot);
            case "keep_stock":
                return new ItemStack(Blocks.chest);
            case "overflow":
                return new ItemStack(Blocks.cobblestone);
            case "power_saver":
                return new ItemStack(Items.redstone);
            case "night_shift":
                return new ItemStack(Blocks.stonebrick);
            default:
                return new ItemStack(Blocks.redstone_lamp);
        }
    }

    private List<String> drawLibrary(int mouseX, int mouseY) {
        int listW = listW();
        int lx = ox + 8;
        fontRendererObj.drawString(tr("scc.logic.lib.savehead"), lx, oy + 21, 0xFFA4C4C6);
        int ly = oy + 82;
        int lh = oh - 82 - 24;
        SccGui.inset(lx, ly, listW, lh);
        if (library.isEmpty()) {
            drawWrapped(tr("scc.logic.lib.empty"), lx + 4, ly + 4, listW - 8, 8, SccGui.MUTED);
        }
        int rows = Math.max(1, (lh - 2) / LogicEditorRules.LIB_ROW);
        overlayScroll = Math.max(0, Math.min(overlayScroll, Math.max(0, library.size() - rows)));
        List<String> tooltip = null;
        for (int i = overlayScroll; i < library.size() && i < overlayScroll + rows; i++) {
            LogicLibrary.Entry entry = library.get(i);
            int rowY = ly + 1 + (i - overlayScroll) * LogicEditorRules.LIB_ROW;
            boolean hover = mouseX >= lx && mouseX < lx + listW
                && mouseY >= rowY
                && mouseY < rowY + LogicEditorRules.LIB_ROW;
            if (i == librarySel) {
                SccGui.rect(
                    lx + 1,
                    rowY,
                    lx + listW - 1,
                    rowY + LogicEditorRules.LIB_ROW,
                    StarFx.argb(LogicEditorRules.SOURCE_RGB, 0.22F));
            } else if (hover) {
                SccGui.rect(lx + 1, rowY, lx + listW - 1, rowY + LogicEditorRules.LIB_ROW, SccGui.ROW_HOVER);
            }
            SccGui.clippedText(
                fontRendererObj,
                entry.name(),
                lx + 4,
                rowY + 3,
                listW - 8,
                entry.error() != null ? SccGui.BAD : SccGui.TEXT);
            String line = entry.error() != null ? tr("scc.logic.import." + entry.error())
                : trf(
                    "scc.logic.lib.entry",
                    Integer.valueOf(entry.nodes()),
                    new SimpleDateFormat("yyyy-MM-dd HH:mm").format(new Date(entry.modified())));
            SccGui.clippedText(fontRendererObj, line, lx + 4, rowY + 13, listW - 8, SccGui.MUTED);
            if (hover && entry.file() != null) {
                tooltip = Collections.singletonList(
                    EnumChatFormatting.GRAY + entry.file()
                        .getName());
            }
        }
        int px = lx + listW + 8;
        int pw = ow - listW - 24;
        int py = oy + 20;
        LogicLibrary.Entry entry = library.isEmpty() ? null
            : library.get(Math.max(0, Math.min(librarySel, library.size() - 1)));
        int ph = Math.min(150, Math.max(40, oh - 100));
        if (entry == null) {
            SccGui.inset(px, py, pw, ph);
            drawWrapped(tr("scc.logic.lib.intro"), px + 6, py + 6, pw - 12, 10, SccGui.MUTED);
        } else if (entry.text() == null) {
            SccGui.inset(px, py, pw, ph);
            drawWrapped(
                trf("scc.logic.lib.broken", tr("scc.logic.import." + entry.error())),
                px + 6,
                py + 6,
                pw - 12,
                8,
                SccGui.BAD);
        } else {
            LogicPlan preview = LogicPlan.decode(entry.text());
            LogicPreview.draw(fontRendererObj, preview, px, py, pw, ph);
            int ty = py + ph + 6;
            SccGui.clippedText(fontRendererObj, entry.name(), px, ty, pw, SccGui.ACCENT);
            ty += 12;
            String desc = entry.description()
                .isEmpty() ? tr("scc.logic.lib.nodesc") : entry.description();
            int lines = Math.max(1, (oy + oh - 42 - ty) / 10);
            drawWrapped(
                desc,
                px,
                ty,
                pw,
                lines,
                entry.description()
                    .isEmpty() ? SccGui.MUTED : 0xFFA4C4C6);
        }
        long now = System.currentTimeMillis();
        boolean armed = now < deleteArmedUntil;
        if (armed != deleteShownArmed) {
            deleteShownArmed = armed;
            layoutOverlay();
        }
        if (libDeleteButton != null) {
            libDeleteButton.selected(armed)
                .alert(armed)
                .active(entry != null);
        }
        if (libLoadButton != null) {
            libLoadButton.active(entry != null && entry.text() != null);
        }
        if (libInsertButton != null) {
            libInsertButton.active(entry != null && entry.text() != null);
        }
        SccGui.clippedText(
            fontRendererObj,
            LogicLibrary.dir()
                .toString(),
            px,
            oy + oh - 17,
            pw,
            SccGui.HINT_TEXT);
        return tooltip;
    }

    private void drawHelp() {
        int colW = Math.max(60, (ow - 24) / 2);
        int lx = ox + 8;
        int ly = oy + 21;
        fontRendererObj.drawString(tr("scc.logic.help.controls"), lx, ly, 0xFF000000 | LogicEditorRules.LOGIC_RGB);
        SccGui.section(lx, ly + 10, lx + colW, LogicEditorRules.LOGIC_RGB);
        int y = ly + 15;
        for (String key : HELP_KEYS) {
            y += drawWrapped(tr(key), lx, y, colW, 3, 0xFFC9D4E5) + 2;
            if (y > oy + oh - 24) {
                break;
            }
        }
        int rx = ox + 16 + colW;
        y = ly;
        fontRendererObj.drawString(tr("scc.logic.help.legend"), rx, y, 0xFF000000 | LogicEditorRules.LOGIC_RGB);
        SccGui.section(rx, y + 10, rx + colW, LogicEditorRules.LOGIC_RGB);
        y += 15;
        for (LogicPlan.Kind kind : KINDS) {
            int rgb = LogicEditorRules.kindRgb(kind);
            SccGui.rect(rx, y, rx + 18, y + 9, StarFx.argb(rgb, 0.8F));
            SccGui.rect(rx + 1, y + 1, rx + 17, y + 4, StarFx.blend(0xFF000000 | rgb, 0xFF000000, 0.3F));
            String label = tr(
                "scc.logic.cat." + kind.name()
                    .toLowerCase(Locale.ROOT));
            String desc = tr(
                "scc.logic.help.kind." + kind.name()
                    .toLowerCase(Locale.ROOT));
            fontRendererObj.drawString(label, rx + 22, y + 1, 0xFF000000 | rgb);
            SccGui.clippedText(
                fontRendererObj,
                desc,
                rx + 26 + fontRendererObj.getStringWidth(label),
                y + 1,
                Math.max(8, colW - 30 - fontRendererObj.getStringWidth(label)),
                0xFFA4C4C6);
            y += 13;
        }
        y += 4;
        StarFx.disc(rx + 5, y + 4, 3, 0xFFA9B7C6);
        SccGui.clippedText(fontRendererObj, tr("scc.logic.help.port.num"), rx + 14, y, colW - 14, 0xFFC9D4E5);
        y += 13;
        SccGui.rect(rx + 3, y + 2, rx + 8, y + 7, 0xFFA9B7C6);
        SccGui.clippedText(fontRendererObj, tr("scc.logic.help.port.bool"), rx + 14, y, colW - 14, 0xFFC9D4E5);
        y += 13;
        StarFx.disc(rx + 5, y + 4, 3, LogicEditorRules.ROUTE_RGB);
        SccGui.clippedText(fontRendererObj, tr("scc.logic.help.port.route"), rx + 14, y, colW - 14, 0xFFC9D4E5);
        y += 15;
        y += drawWrapped(tr("scc.logic.help.lit"), rx, y, colW, 3, 0xFFA4C4C6) + 4;
        drawWrapped(tr("scc.logic.help.values"), rx, y, colW, 4, 0xFFA4C4C6);
    }

    private void drawPickCalc(int mouseX, int mouseY) {
        int px = ox + 8;
        int py = oy + 20;
        int pw = ow - 16;
        if (procs.isEmpty()) {
            drawWrapped(tr("scc.logic.calc.noprocs"), px, py + 4, pw, 4, SccGui.MUTED);
            return;
        }
        LogicPlan.Node node = plan.node(pickFor);
        String selectedPos = node == null ? "" : node.param("pos");
        int visible = Math.max(1, (oh - 28) / 22);
        overlayScroll = Math.max(0, Math.min(overlayScroll, Math.max(0, procs.size() - visible)));
        for (int i = overlayScroll; i < procs.size() && i < overlayScroll + visible; i++) {
            Proc proc = procs.get(i);
            int rowY = py + (i - overlayScroll) * 22;
            boolean hover = mouseX >= px && mouseX < px + pw && mouseY >= rowY && mouseY < rowY + 22;
            if (proc.pos.equals(selectedPos)) {
                SccGui.rect(px, rowY, px + pw, rowY + 22, StarFx.argb(LogicEditorRules.ACTION_RGB, 0.22F));
            } else if (hover) {
                SccGui.rect(px, rowY, px + pw, rowY + 22, SccGui.ROW_HOVER);
            }
            drawItemIcon(proc.icon(), px + 3, rowY + 3);
            SccGui.clippedText(fontRendererObj, proc.name(), px + 24, rowY + 3, pw - 28, SccGui.TEXT);
            SccGui.clippedText(fontRendererObj, proc.pos.replace(",", ", "), px + 24, rowY + 12, pw - 28, SccGui.MUTED);
        }
    }

    private boolean overlayClick(int mouseX, int mouseY, int button) {
        for (SccButton each : new ArrayList<SccButton>(overlayButtons)) {
            if (each.click(mouseX, mouseY)) {
                return true;
            }
        }
        for (SccButton each : new ArrayList<SccButton>(headButtons)) {
            if (each.click(mouseX, mouseY)) {
                return true;
            }
        }
        if (mouseX < ox || mouseX >= ox + ow || mouseY < oy || mouseY >= oy + oh) {
            overlay = Overlay.NONE;
            layoutOverlay();
            return true;
        }
        int listW = listW();
        int lx = ox + 8;
        long now = System.currentTimeMillis();
        switch (overlay) {
            case TEMPLATES: {
                int ly = oy + 20;
                if (mouseX >= lx && mouseX < lx + listW && mouseY >= ly) {
                    int index = (int) ((mouseY - ly - 1.0D) / LogicEditorRules.TPL_ROW);
                    if (index >= 0 && index < LogicTemplates.IDS.length) {
                        if (index == lastListIndex && now - lastListClick < 400L) {
                            insertTemplate(LogicTemplates.IDS[index]);
                            return true;
                        }
                        templateSel = index;
                        lastListIndex = index;
                        lastListClick = now;
                    }
                }
                break;
            }
            case LIBRARY: {
                if (libName != null && mouseX >= libName.xPosition
                    && mouseX < libName.xPosition + libName.width
                    && mouseY >= libName.yPosition
                    && mouseY < libName.yPosition + 14) {
                    libName.setFocused(true);
                    libDesc.setFocused(false);
                    libName.mouseClicked(mouseX, mouseY, button);
                    return true;
                }
                if (libDesc != null && mouseX >= libDesc.xPosition
                    && mouseX < libDesc.xPosition + libDesc.width
                    && mouseY >= libDesc.yPosition
                    && mouseY < libDesc.yPosition + 14) {
                    libDesc.setFocused(true);
                    libName.setFocused(false);
                    libDesc.mouseClicked(mouseX, mouseY, button);
                    return true;
                }
                if (libName != null) {
                    libName.setFocused(false);
                    libDesc.setFocused(false);
                }
                int ly = oy + 82;
                int lh = oh - 82 - 24;
                if (mouseX >= lx && mouseX < lx + listW && mouseY >= ly && mouseY < ly + lh) {
                    int index = (int) ((mouseY - ly - 1.0D) / LogicEditorRules.LIB_ROW) + overlayScroll;
                    if (index >= 0 && index < library.size()) {
                        if (index == lastListIndex && now - lastListClick < 400L) {
                            librarySel = index;
                            libraryUse(true);
                            return true;
                        }
                        librarySel = index;
                        deleteArmedUntil = 0L;
                        lastListIndex = index;
                        lastListClick = now;
                        if (libName != null) {
                            libName.setText(
                                library.get(index)
                                    .name());
                            libDesc.setText(
                                library.get(index)
                                    .description());
                        }
                    }
                }
                break;
            }
            case PICK_CALC: {
                int py = oy + 20;
                int index = (int) ((mouseY - py) / 22.0D) + overlayScroll;
                LogicPlan.Node node = plan.node(pickFor);
                if (node != null && mouseY >= py
                    && index >= 0
                    && index < procs.size()
                    && mouseX >= ox + 8
                    && mouseX < ox + ow - 8) {
                    setParam(node, "pos", procs.get(index).pos);
                    overlay = Overlay.NONE;
                    layoutOverlay();
                }
                break;
            }
            default:
                break;
        }
        return true;
    }

    private void librarySave() {
        if (libName == null || libDesc == null) {
            return;
        }
        String name = libName.getText()
            .trim();
        if (name.isEmpty()) {
            note(tr("scc.logic.lib.noname"), SccGui.WARN);
            libName.setFocused(true);
            return;
        }
        LogicPlan part = selected.isEmpty() ? plan : selectionPart();
        if (part.nodes.isEmpty()) {
            note(tr("scc.logic.export.empty"), SccGui.WARN);
            return;
        }
        boolean existed = LogicLibrary.exists(name);
        String error = LogicLibrary.save(name, libDesc.getText(), part);
        if (error != null) {
            note(tr("scc.logic.lib.err." + error), SccGui.BAD);
            return;
        }
        library = LogicLibrary.list();
        librarySel = 0;
        String fileName = LogicLibrary.fileName(name) + ".txt";
        for (int i = 0; i < library.size(); i++) {
            if (library.get(i)
                .file()
                .getName()
                .equals(fileName)) {
                librarySel = i;
            }
        }
        note(
            trf(existed ? "scc.logic.lib.replaced" : "scc.logic.lib.saved", name, Integer.valueOf(part.nodes.size())),
            SccGui.GOOD);
        layoutOverlay();
    }

    private void libraryUse(boolean insert) {
        if (library.isEmpty()) {
            return;
        }
        LogicLibrary.Entry entry = library.get(Math.max(0, Math.min(librarySel, library.size() - 1)));
        if (entry.text() == null) {
            return;
        }
        if (insert) {
            if (importText(entry.text(), null)) {
                overlay = Overlay.NONE;
                layoutOverlay();
            }
            return;
        }
        LogicPlan loaded = LogicPlan.decode(entry.text());
        if (loaded != null && loaded.validate() == null) {
            snapshot();
            plan = loaded;
            selected.clear();
            changed();
            fit();
            overlay = Overlay.NONE;
            layoutOverlay();
            Map<String, Integer> missing = LogicPlan.missingMods(loaded);
            if (!missing.isEmpty()) {
                int count = 0;
                for (Integer each : missing.values()) {
                    count += each.intValue();
                }
                note(
                    trf(
                        "scc.logic.import.mods",
                        Integer.valueOf(loaded.nodes.size()),
                        Integer.valueOf(count),
                        join(missing.keySet(), ", ")),
                    SccGui.WARN);
            } else {
                note(trf("scc.logic.lib.loaded", entry.name()), SccGui.GOOD);
            }
        } else {
            note(tr("scc.logic.import.format"), SccGui.BAD);
        }
    }

    private void libraryDelete() {
        if (library.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now >= deleteArmedUntil) {
            deleteArmedUntil = now + 3000L;
            deleteShownArmed = true;
            layoutOverlay();
            return;
        }
        deleteArmedUntil = 0L;
        deleteShownArmed = false;
        LogicLibrary.Entry entry = library.get(Math.max(0, Math.min(librarySel, library.size() - 1)));
        if (LogicLibrary.delete(entry)) {
            note(trf("scc.logic.lib.deleted", entry.name()), SccGui.ACCENT);
        }
        library = LogicLibrary.list();
        librarySel = Math.max(0, Math.min(librarySel, Math.max(0, library.size() - 1)));
        layoutOverlay();
    }

    // ------------------------------------------------------------------
    // Inspector
    // ------------------------------------------------------------------

    private LogicPlan.Node inspected() {
        if (selected.size() != 1) {
            return null;
        }
        Integer id = selected.iterator()
            .next();
        return id == null ? null : plan.node(id.intValue());
    }

    private boolean shows(LogicPlan.Node node, String param) {
        if ("n".equals(param)) {
            return false;
        }
        LogicPlan.Type type = node.kind();
        if (type == null) {
            return false;
        }
        int input = type.in(param);
        if (input >= 0 && plan.into(node.id, input) != null) {
            return false;
        }
        if ("order".equals(node.type)) {
            boolean edge = "edge".equals(node.param("mode"));
            if ("target".equals(param) && edge) {
                return false;
            }
            if ("amount".equals(param) && !edge) {
                return false;
            }
            if ("batch".equals(param) && edge) {
                return false;
            }
        }
        if ("player".equals(node.type) && "range".equals(param)) {
            return "near".equals(node.param("what"));
        }
        return !("surplus".equals(node.type) && "side".equals(param) && node.num("destroy") == 1L);
    }

    private String inspectorKey(LogicPlan.Node node) {
        return node.type + node.params + plan.links.size() + "|" + errorHeight(node);
    }

    private int errorHeight(LogicPlan.Node node) {
        String error = liveErr.get(Integer.valueOf(node.id));
        if (error == null) {
            return 0;
        }
        int lines = wrapLines(errorText(error), 152, 3).size();
        String fix = fixText(error);
        if (fix != null) {
            lines += wrapLines(fix, 152, 3).size();
        }
        return lines * 10 + 8;
    }

    private int paramsTop(LogicPlan.Node node) {
        int lines = Math.min(5, wrapLines(tr("scc.logic.desc." + node.type), 156, 5).size());
        return insY + 20 + lines * 10 + 4 + errorHeight(node);
    }

    private int paramHeight(LogicPlan.Node node, String param) {
        if ("item".equals(param) || "pos".equals(param)) {
            return 20;
        }
        if ("destroy".equals(param) && node.num("destroy") == 1L) {
            return 16 + warnHeight() + 2;
        }
        return 16;
    }

    private int warnHeight() {
        return Math.min(5, wrapLines(tr("scc.logic.destroy.warn"), 152, 5).size()) * 10 + 4;
    }

    private void buildInspector() {
        LogicPlan.Node node = LogicLibrary.inspectorOpen ? inspected() : null;
        int nodeId = node == null ? -1 : node.id;
        String key = node == null ? "" : inspectorKey(node);
        if (nodeId == insBuiltFor && key.equals(insBuiltPlan)) {
            return;
        }
        fields.clear();
        insButtons.clear();
        itemSpots.clear();
        insBuiltFor = nodeId;
        insBuiltPlan = key;
        activeField = null;
        activeFieldNode = null;
        if (node == null) {
            return;
        }
        LogicPlan.Type type = node.kind();
        if (type == null) {
            return;
        }
        int x = insX + 6;
        int w = 156;
        int y = paramsTop(node);
        int bottom = insY + insH - 24;
        for (int i = 0; i + 1 < type.params().length; i += 2) {
            final String param = type.params()[i];
            if (!shows(node, param)) {
                continue;
            }
            y += 10;
            if (y + paramHeight(node, param) > bottom) {
                break;
            }
            if ("item".equals(param) || "pos".equals(param)) {
                itemSpots.add(new ItemSpot(x, y, w, 18, param));
                y += 20;
            } else if ("op".equals(param)) {
                String[] ops = "compare".equals(node.type) ? LogicPlan.COMPARE_OPS : LogicPlan.MATH_OPS;
                int cell = w / ops.length;
                for (int o = 0; o < ops.length; o++) {
                    final String op = ops[o];
                    SccButton button = new SccButton(op, new Runnable() {

                        @Override
                        public void run() {
                            setParam(node, "op", op);
                        }
                    }).bounds(x + o * cell, y, cell - 1, 13)
                        .selected(op.equals(node.param("op")))
                        .tipLines(Collections.singletonList(tr("scc.logic.op." + opKey(op))));
                    insButtons.add(button);
                }
                y += 16;
            } else if ("mode".equals(param)) {
                y = choice(
                    node,
                    param,
                    "redstone_out".equals(node.type) ? new String[] { "switch", "level" }
                        : new String[] { "fill", "step", "edge" },
                    "redstone_out".equals(node.type) ? "scc.logic.rsmode." : "scc.logic.mode.",
                    x,
                    y,
                    w);
            } else if ("what".equals(param)) {
                if ("machine".equals(node.type)) {
                    y = choice(node, param, new String[] { "idle", "full", "fill" }, "scc.logic.what.", x, y, w);
                } else if ("jobend".equals(node.type)) {
                    y = choice(node, param, new String[] { "done", "failed", "any" }, "scc.logic.jobend.", x, y, w);
                } else {
                    y = choice(node, param, new String[] { "online", "near" }, "scc.logic.player.", x, y, w);
                }
            } else if ("to".equals(param)) {
                y = choice(node, param, new String[] { "owner", "all" }, "scc.logic.to.", x, y, w);
            } else if ("style".equals(param)) {
                y = choice(node, param, new String[] { "chat", "bar" }, "scc.logic.style.", x, y, w);
            } else if ("night".equals(param)) {
                y = choice(node, param, new String[] { "0", "1" }, "scc.logic.night.", x, y, w);
            } else if ("destroy".equals(param)) {
                y = choice(node, param, new String[] { "0", "1" }, "scc.logic.destroy.", x, y, w);
                if (node.num("destroy") == 1L) {
                    y += warnHeight() + 2;
                }
            } else if ("color".equals(param)) {
                int cell = w / LogicEditorRules.NOTE_RGB.length;
                for (int c = 0; c < LogicEditorRules.NOTE_RGB.length; c++) {
                    final String value = Integer.toString(c);
                    insButtons.add(new SccButton(" ", new Runnable() {

                        @Override
                        public void run() {
                            setParam(node, "color", value);
                        }
                    }).bounds(x + c * cell, y, cell - 1, 13)
                        .selected(value.equals(node.param("color"))));
                }
                y += 16;
            } else if ("side".equals(param)) {
                final String[] options = "surplus".equals(node.type) ? LogicPlan.TARGET_SIDES : LogicPlan.SIDES;
                String label = tr("scc.logic.side." + node.param("side")) + "  \u21BB";
                insButtons.add(new SccButton(label, new Runnable() {

                    @Override
                    public void run() {
                        int index = Arrays.asList(options)
                            .indexOf(node.param("side"));
                        setParam(node, "side", options[(index + 1) % options.length]);
                    }
                }).bounds(x, y, w, 13));
                y += 16;
            } else {
                final boolean textParam = TEXT_PARAMS.contains(param);
                final LogicPlan.Node target = node;
                final GuiTextField field = new GuiTextField(fontRendererObj, x + 2, y + 2, w - 4, 11);
                field.setMaxStringLength(maxLength(param));
                field.setText(node.param(param));
                field.setEnableBackgroundDrawing(false);
                field.setTextColor(0xFFE8EDF5);
                field.setDisabledTextColour(0xFF8D97AB);
                field.setFocused(false);
                fields.add(field);
                y += 16;
            }
        }
        if ("route".equals(node.type)) {
            y += 4;
            SccButton edit = new SccButton(tr("scc.logic.route.edit"), new Runnable() {

                @Override
                public void run() {
                    openRoute(node.id);
                }
            }).bounds(x, y, w, 14);
            insButtons.add(edit);
        }
        SccButton delete = new SccButton(tr("scc.logic.delete"), new Runnable() {

            @Override
            public void run() {
                deleteSelected();
            }
        }).bounds(x, insY + insH - 20, w - 16, 14);
        insButtons.add(delete);
    }

    private int choice(final LogicPlan.Node node, final String param, String[] values, String prefix, int x, int y,
        int width) {
        int cell = width / values.length;
        for (int i = 0; i < values.length; i++) {
            final String value = values[i];
            SccButton button = new SccButton(tr(prefix + value), new Runnable() {

                @Override
                public void run() {
                    setParam(node, param, value);
                }
            }).bounds(x + i * cell, y, cell - 1, 13)
                .selected(value.equals(node.param(param)));
            String tipKey = prefix + value + ".tip";
            String tip = tr(tipKey);
            if (!tip.equals(tipKey)) {
                button.tipLines(Collections.singletonList(tip));
            }
            if ("destroy".equals(param) && "1".equals(value)) {
                button.alert(true);
            }
            insButtons.add(button);
        }
        return y + 16;
    }

    private static String opKey(String op) {
        if ("<".equals(op)) {
            return "lt";
        }
        if ("<=".equals(op)) {
            return "le";
        }
        if ("=".equals(op)) {
            return "eq";
        }
        if (">=".equals(op)) {
            return "ge";
        }
        if (">".equals(op)) {
            return "gt";
        }
        if ("!=".equals(op)) {
            return "ne";
        }
        if ("+".equals(op)) {
            return "add";
        }
        if ("-".equals(op)) {
            return "sub";
        }
        if ("*".equals(op)) {
            return "mul";
        }
        if ("/".equals(op)) {
            return "div";
        }
        return op;
    }

    private static int maxLength(String param) {
        if ("text".equals(param)) {
            return 120;
        }
        if ("note".equals(param)) {
            return 300;
        }
        if ("channel".equals(param) || "name".equals(param)) {
            return 32;
        }
        return 12;
    }

    private void setParam(LogicPlan.Node node, String param, String value) {
        if (node == null) {
            return;
        }
        snapshot();
        node.params.put(param, value == null ? "" : value);
        activeField = null;
        changed();
    }

    private void drawInspector(int mouseX, int mouseY) {
        SccGui.panel(insX, insY, insW, insH, SccGui.PANEL);
        insTips.clear();
        buildInspector();
        if (!LogicLibrary.inspectorOpen) {
            return;
        }
        LogicPlan.Node node = inspected();
        int x = insX + 6;
        int w = 156;
        if (node == null) {
            drawSection(tr("scc.logic.inspector"), x, insY + 5, insX + 168 - 6, LogicEditorRules.ACTION_RGB);
            int y = insY + 20;
            String message = selected.size() > 1 ? trf("scc.logic.inspector.many", Integer.valueOf(selected.size()))
                : tr("scc.logic.inspector.none");
            y += drawWrapped(message, x, y, w, 6, SccGui.MUTED) + 8;
            drawSection(tr("scc.logic.inspector.how"), x, y, insX + 168 - 6, LogicEditorRules.LOGIC_RGB);
            y += 14;
            for (int i = 0; i < STEP_KEYS.length && y + 16 <= insY + insH - 22; i++) {
                fontRendererObj.drawString((i + 1) + ".", x, y, 0xFFB2CBD5);
                y += drawWrapped(tr(STEP_KEYS[i]), x + 10, y, w - 10, 4, 0xFFC7D4DE) + 4;
            }
            for (SccButton button : insButtons) {
                button.render(fontRendererObj, mouseX, mouseY);
            }
            return;
        }
        LogicPlan.Type type = node.kind();
        int rgb = type.kind() == LogicPlan.Kind.NOTE ? LogicEditorRules.noteRgb(node)
            : LogicEditorRules.kindRgb(type.kind());
        StarFx.vGradient(
            insX + 1,
            insY + 1,
            insX + 167,
            insY + 16,
            StarFx.blend(0xFF000000 | rgb, 0xFF000000, 0.35F),
            StarFx.blend(0xFF000000 | rgb, 0xFF000000, 0.7F));
        drawNodeIcon(node.type, x - 2, insY + 3, 11);
        SccGui.clippedText(fontRendererObj, tr("scc.logic.node." + node.type), x + 12, insY + 5, w - 36, 0xFFFFFFFF);
        String idText = "#" + node.id;
        fontRendererObj
            .drawString(idText, insX + 168 - 6 - fontRendererObj.getStringWidth(idText), insY + 5, 0xFFBFBFBF);
        String desc = tr("scc.logic.desc." + node.type);
        int descLines = drawWrapped(desc, x, insY + 20, w, 5, SccGui.MUTED) / 10;
        if (wrapLines(desc, w, 99).size() > 5) {
            insTips.add(
                new TipBox(
                    x - 2,
                    insY + 20,
                    w + 4,
                    descLines * 10,
                    Collections.singletonList(EnumChatFormatting.GRAY + desc)));
        }
        String error = liveErr.get(Integer.valueOf(node.id));
        if (error != null) {
            int ey = insY + 20 + descLines * 10 + 2;
            int eh = errorHeight(node) - 4;
            SccGui.rect(x - 2, ey, x + w + 2, ey + eh, 0x40F07178);
            SccGui.rect(x - 2, ey, x - 1, ey + eh, LogicEditorRules.BAD);
            int used = drawWrapped(errorText(error), x + 2, ey + 2, w - 4, 3, 0xFFFF9AA2);
            String fix = fixText(error);
            if (fix != null) {
                drawWrapped(fix, x + 2, ey + 2 + used, w - 4, 3, 0xFFFFD27A);
            }
        }
        int y = paramsTop(node);
        int bottom = insY + insH - 24;
        int fieldIndex = 0;
        for (int i = 0; i + 1 < type.params().length; i += 2) {
            String param = type.params()[i];
            if (!shows(node, param)) {
                continue;
            }
            if (y + 10 + paramHeight(node, param) > bottom) {
                break;
            }
            int rowTop = y;
            SccGui.fittedText(fontRendererObj, tr("scc.logic.param." + param), x, y + 1, w - 8, 0xFFA4C4C6);
            fontRendererObj.drawString("?", x + w - 4, y + 1, 0xFF5D7A9A);
            y += 10;
            if ("item".equals(param) || "pos".equals(param)) {
                ItemSpot spot = null;
                for (ItemSpot each : itemSpots) {
                    if (param.equals(each.param)) {
                        spot = each;
                        break;
                    }
                }
                if (spot != null) {
                    boolean hover = spot.over(mouseX, mouseY);
                    SccGui.inset(spot.x, spot.y, 18, 18);
                    if (hover) {
                        SccGui.rect(spot.x + 19, spot.y, spot.x + spot.w, spot.y + 18, SccGui.ROW_HOVER);
                    }
                    if ("pos".equals(param)) {
                        Proc proc = procOf(node);
                        if (proc != null) {
                            drawItemIcon(proc.icon(), spot.x + 1, spot.y + 1);
                        }
                        String label = node.param("pos")
                            .isEmpty() ? tr("scc.logic.calc.choose") : procName(node);
                        SccGui.clippedText(
                            fontRendererObj,
                            label,
                            spot.x + 22,
                            spot.y + 1,
                            spot.w - 24,
                            node.param("pos")
                                .isEmpty() ? SccGui.ACCENT : SccGui.TEXT);
                        if (!node.param("pos")
                            .isEmpty()) {
                            SccGui.clippedText(
                                fontRendererObj,
                                node.param("pos")
                                    .replace(",", ", "),
                                spot.x + 22,
                                spot.y + 10,
                                spot.w - 24,
                                SccGui.MUTED);
                        }
                    } else {
                        LogicItemKey key = itemOf(node);
                        if (key != null) {
                            ItemStack stack = key.display();
                            if (stack != null) {
                                drawItemIcon(stack, spot.x + 1, spot.y + 1);
                            }
                            SccGui.clippedText(
                                fontRendererObj,
                                key.displayName(),
                                spot.x + 22,
                                spot.y + 5,
                                spot.w - 24,
                                SccGui.TEXT);
                        } else if (!node.param("item")
                            .isEmpty()) {
                                SccGui.clippedText(
                                    fontRendererObj,
                                    trf(
                                        "scc.logic.item.missing",
                                        node.param("item")
                                            .split("[^a-z0-9_:./-]", 2)[0]),
                                    spot.x + 22,
                                    spot.y + 5,
                                    spot.w - 24,
                                    LogicEditorRules.BAD);
                            } else {
                                SccGui.clippedText(
                                    fontRendererObj,
                                    tr("jobend".equals(node.type) ? "scc.logic.item.any.pick" : "scc.logic.pick"),
                                    spot.x + 22,
                                    spot.y + 5,
                                    spot.w - 24,
                                    SccGui.ACCENT);
                            }
                    }
                }
                y += 20;
            } else if ("op".equals(param) || "mode".equals(param)
                || "what".equals(param)
                || "to".equals(param)
                || "style".equals(param)
                || "night".equals(param)
                || "side".equals(param)
                || "destroy".equals(param)
                || "color".equals(param)) {
                    if ("destroy".equals(param) && node.num("destroy") == 1L) {
                        int wh = warnHeight();
                        SccGui.rect(x - 2, y - 1, x + w + 2, y + wh - 1, 0x50F2C14E);
                        SccGui.rect(x - 2, y - 1, x - 1, y + wh - 1, LogicEditorRules.BAD);
                        drawWrapped(tr("scc.logic.destroy.warn"), x + 2, y + 1, w - 4, 5, 0xFFFF9AA2);
                        y += wh + 2;
                    }
                    y += 16;
                } else {
                    GuiTextField field = fieldIndex < fields.size() ? fields.get(fieldIndex++) : null;
                    if (field != null) {
                        SccGui.inset(x, y, w, 14);
                        boolean focused = field.isFocused();
                        field.xPosition = x + 3;
                        field.yPosition = y + 3;
                        field.width = w - 6;
                        field.height = 10;
                        field.drawTextBox();
                        if (field.getText()
                            .isEmpty() && !focused) {
                            String hint = "channel".equals(param) ? tr("scc.logic.channel.hint")
                                : ("name".equals(param) ? tr("scc.logic.player.anyone") : "");
                            if (!hint.isEmpty()) {
                                fontRendererObj.drawString(hint, x + 4, y + 3, SccGui.HINT_TEXT);
                            }
                        }
                    }
                    y += 16;
                }
            List<String> tip = paramTip(node, param);
            if (tip != null && !tip.isEmpty()) {
                insTips.add(new TipBox(x - 2, rowTop, w + 4, Math.max(10, y - rowTop - 2), tip));
            }
        }
        if ("route".equals(node.type)) {
            y += 22;
        }
        for (SccButton button : insButtons) {
            button.render(fontRendererObj, mouseX, mouseY);
        }
        if ("note".equals(node.type)) {
            int ry = paramsTop(node);
            for (int i = 0; i + 1 < type.params().length; i += 2) {
                String param = type.params()[i];
                if (!shows(node, param)) {
                    continue;
                }
                ry += 10;
                if ("color".equals(param)) {
                    int cell = w / LogicEditorRules.NOTE_RGB.length;
                    for (int c = 0; c < LogicEditorRules.NOTE_RGB.length; c++) {
                        SccGui.rect(
                            x + c * cell + 3,
                            ry + 3,
                            x + c * cell + cell - 4,
                            ry + 10,
                            StarFx.argb(LogicEditorRules.NOTE_RGB[c], 1.0F));
                    }
                }
                ry += paramHeight(node, param);
            }
        }
        y += 6;
        if (type.kind() != LogicPlan.Kind.NOTE && y + 26 <= insY + insH - 22) {
            int liveRgb = rgb;
            if (type.kind() != LogicPlan.Kind.ROUTE) {
                if (type.outs().length == 0 && !"display".equals(node.type)
                    && !"redstone_out".equals(node.type)
                    && !"message".equals(node.type)
                    && !"radio_tx".equals(node.type)) {
                    return;
                }
                drawSection(tr("scc.logic.live"), x, y, insX + 168 - 6, liveRgb);
                y += 13;
                Long value = live.get(Integer.valueOf(node.id));
                String text = value == null ? "-"
                    : (valueText(node).isEmpty() ? Long.toString(value.longValue()) : valueText(node));
                if ("blink".equals(node.type)) {
                    text = tr(
                        liveBlink.contains(Integer.valueOf(node.id)) ? "scc.logic.blink.running"
                            : "scc.logic.blink.stopped");
                }
                boolean on = liveOn(node);
                StarFx.disc(x, y + 4, 2, on ? SccGui.GOOD : SccGui.MUTED);
                SccGui.clippedText(fontRendererObj, text, x + 9, y, w - 9, SccGui.TEXT);
            } else {
                drawSection(tr("scc.logic.route.used"), x, y, insX + 168 - 6, liveRgb);
                y += 13;
                int users = 0;
                for (LogicPlan.Link link : plan.links) {
                    if (link.from() == node.id) {
                        users++;
                    }
                }
                fontRendererObj.drawString(trf("scc.logic.route.users", Integer.valueOf(users)), x, y, SccGui.TEXT);
                y += 14;
                for (LogicPlan.RouteEntry entry : LogicPlan.routeEntries(node)) {
                    if (y + 20 > insY + insH - 24) {
                        break;
                    }
                    ItemStack stack = entry.item() == null ? null
                        : entry.item()
                            .display();
                    if (stack != null) {
                        drawItemIcon(stack, x, y);
                    }
                    SccGui.clippedText(
                        fontRendererObj,
                        entry.item() == null ? "?"
                            : entry.item()
                                .displayName(),
                        x + 20,
                        y,
                        w - 20,
                        SccGui.TEXT);
                    SccGui.clippedText(
                        fontRendererObj,
                        (entry.own() ? "\u270E " : "") + entryShort(entry),
                        x + 20,
                        y + 9,
                        w - 20,
                        entry.own() ? SccGui.WARN : SccGui.MUTED);
                    y += 20;
                }
            }
        }
    }

    private void drawSection(String title, int x, int y, int right, int rgb) {
        fontRendererObj.drawString(title, x, y, SccGui.TEXT);
        SccGui.section(x, y + 8, right, rgb);
    }

    private List<String> paramTip(LogicPlan.Node node, String param) {
        List<String> lines = new ArrayList<String>(2);
        lines.add(EnumChatFormatting.WHITE + tr("scc.logic.param." + param));
        String specific = "scc.logic.ptip." + node.type + "." + param;
        String generic = "scc.logic.ptip." + param;
        String text = tr(specific);
        if (text.equals(specific)) {
            text = tr(generic);
        }
        if (!text.equals(generic) && !text.equals(specific) || !text.startsWith("scc.logic.ptip.")) {
            lines.add(EnumChatFormatting.GRAY + text);
        }
        return lines;
    }

    private Proc procOf(LogicPlan.Node node) {
        String pos = node.param("pos");
        for (Proc proc : procs) {
            if (proc.pos.equals(pos)) {
                return proc;
            }
        }
        return null;
    }

    private String procName(LogicPlan.Node node) {
        String pos = node.param("pos");
        if (pos.isEmpty()) {
            return tr("scc.logic.calc.none");
        }
        Proc proc = procOf(node);
        return proc == null ? pos : proc.name();
    }

    // ------------------------------------------------------------------
    // Tooltips
    // ------------------------------------------------------------------

    private void drawTooltips(int mouseX, int mouseY) {
        for (TipBox tip : insTips) {
            if (tip.over(mouseX, mouseY)) {
                SccGui.tooltip(fontRendererObj, tip.lines, mouseX, mouseY, width, height);
                return;
            }
        }
        PalRow row = paletteRowAt(mouseX, mouseY);
        if (row != null && row.type != null) {
            List<String> lines = new ArrayList<String>(2);
            lines.add(EnumChatFormatting.WHITE + tr("scc.logic.node." + row.type));
            lines.add(EnumChatFormatting.GRAY + tr("scc.logic.desc." + row.type));
            SccGui.tooltip(fontRendererObj, lines, mouseX, mouseY, width, height);
            return;
        }
        if (inCanvas(mouseX, mouseY)) {
            int[] port = portAt(mouseX, mouseY);
            if (port != null) {
                LogicPlan.Node node = plan.node(port[0]);
                if (node != null && node.kind() != null) {
                    SccGui
                        .tooltip(fontRendererObj, portTip(node, port[1], port[2] == 1), mouseX, mouseY, width, height);
                    return;
                }
            }
            LogicPlan.Node node = nodeAt(mouseX, mouseY);
            if (node != null) {
                String error = liveErr.get(Integer.valueOf(node.id));
                if (error != null) {
                    List<String> lines = new ArrayList<String>(2);
                    lines.add(EnumChatFormatting.RED + errorText(error));
                    String fix = fixText(error);
                    if (fix != null) {
                        lines.add(EnumChatFormatting.GRAY + fix);
                    }
                    SccGui.tooltip(fontRendererObj, lines, mouseX, mouseY, width, height);
                    return;
                }
                if (LogicEditorRules.hasItem(node)) {
                    LogicItemKey key = itemOf(node);
                    if (key != null) {
                        ItemStack stack = key.display();
                        if (stack != null) {
                            SccGui.tooltip(
                                fontRendererObj,
                                Collections.singletonList(stack.getDisplayName()),
                                mouseX,
                                mouseY,
                                width,
                                height);
                        }
                    }
                }
            }
        }
    }

    private List<String> portTip(LogicPlan.Node node, int index, boolean output) {
        LogicPlan.Type type = node.kind();
        if (type == null || index < 0 || index >= (output ? type.outs().length : type.ins().length)) {
            return Collections.emptyList();
        }
        String name = output ? type.outs()[index] : type.ins()[index];
        String kind = output && type.kind() != LogicPlan.Kind.ROUTE ? (LogicPlan.boolOut(node) ? "bool" : "num")
            : LogicPlan.portKind(node.type, name, output);
        List<String> lines = new ArrayList<String>(4);
        lines.add(
            EnumChatFormatting.WHITE
                + trf(output ? "scc.logic.porttip.out" : "scc.logic.porttip.in", tr("scc.logic.port." + name)));
        String descKey = "scc.logic.portdesc." + node.type + "." + name;
        String desc = tr(descKey);
        if (!desc.equals(descKey)) {
            lines.add(EnumChatFormatting.GRAY + desc);
        }
        lines.add(EnumChatFormatting.DARK_AQUA + tr("scc.logic.portkind." + kind));
        if (!"route".equals(kind)) {
            Long value;
            String source = "";
            if (output) {
                value = live.get(Integer.valueOf(node.id));
            } else {
                LogicPlan.Link link = plan.into(node.id, index);
                if (link != null) {
                    value = live.get(Integer.valueOf(link.from()));
                    LogicPlan.Node from = plan.node(link.from());
                    if (from != null) {
                        source = trf(
                            "scc.logic.porttip.from",
                            tr("scc.logic.node." + from.type),
                            Integer.valueOf(from.id));
                    }
                } else {
                    value = Long.valueOf(LogicPlan.parseNum(node.param(name)));
                    source = tr("scc.logic.porttip.fixed");
                }
            }
            String shown = value == null ? "-"
                : ("bool".equals(kind)
                    ? tr(value.longValue() != 0L ? "scc.logic.value.on" : "scc.logic.value.off") + " ("
                        + value.longValue()
                        + ")"
                    : Long.toString(value.longValue()));
            lines.add(EnumChatFormatting.YELLOW + trf("scc.logic.porttip.value", shown));
            if (!source.isEmpty()) {
                lines.add(EnumChatFormatting.DARK_GRAY + source);
            }
        }
        lines.add(
            EnumChatFormatting.DARK_GRAY + tr(output ? "scc.logic.porttip.drag.out" : "scc.logic.porttip.drag.in"));
        return lines;
    }

    // ------------------------------------------------------------------
    // Input: mouse, keys, wheel
    // ------------------------------------------------------------------

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        if (route != null) {
            route.mouseClicked(mouseX, mouseY, mouseButton);
            return;
        }
        if (overlay != Overlay.NONE) {
            overlayClick(mouseX, mouseY, mouseButton);
            return;
        }
        if (SccButton.clicked(headButtons, mouseX, mouseY)) {
            return;
        }
        if (SccButton.clicked(new ArrayList<SccButton>(railButtons), mouseX, mouseY)) {
            return;
        }
        if (SccButton.clicked(new ArrayList<SccButton>(emptyButtons), mouseX, mouseY)) {
            return;
        }
        if (SccButton.clicked(new ArrayList<SccButton>(insButtons), mouseX, mouseY)) {
            return;
        }
        typingSnapshot = false;
        if (LogicLibrary.paletteOpen && search != null
            && mouseX >= search.xPosition
            && mouseX < search.xPosition + 118
            && mouseY >= palY + 2
            && mouseY < palY + 16) {
            if (activeField != null) {
                activeField.setFocused(false);
            }
            activeField = null;
            search.setFocused(true);
            search.xPosition = palX + 3;
            search.yPosition = palY + 3;
            search.mouseClicked(mouseX, mouseY, mouseButton);
            return;
        }
        if (search != null) {
            search.setFocused(false);
        }
        LogicPlan.Node node = inspected();
        for (ItemSpot spot : itemSpots) {
            if (spot.over(mouseX, mouseY)) {
                if (activeField != null) {
                    activeField.setFocused(false);
                    activeField = null;
                }
                if (node != null) {
                    if (mouseButton == 1) {
                        setParam(node, spot.param, "");
                    } else if ("pos".equals(spot.param)) {
                        pickFor = node.id;
                        overlay = Overlay.PICK_CALC;
                        overlayScroll = 0;
                        layoutOverlay();
                    } else {
                        final LogicPlan.Node target = node;
                        boolean fluids = "stock".equals(node.type) || "onorder".equals(node.type)
                            || "surplus".equals(node.type);
                        openPicker(fluids, new LogicItemPickerScreen.Pick() {

                            @Override
                            public void picked(LogicItemKey key) {
                                if (key != null && plan.node(target.id) == target) {
                                    setParam(target, "item", key.encode());
                                }
                            }
                        });
                    }
                }
                return;
            }
        }
        for (GuiTextField field : fields) {
            if (mouseX >= field.xPosition - 2 && mouseX < field.xPosition + field.width + 2
                && mouseY >= field.yPosition - 2
                && mouseY < field.yPosition + field.height + 2) {
                focusField(field, node);
                field.mouseClicked(mouseX, mouseY, mouseButton);
                return;
            }
        }
        if (activeField != null) {
            activeField.setFocused(false);
            activeField = null;
            activeNodeEdited();
        }
        PalRow row = paletteRowAt(mouseX, mouseY);
        if (row != null && mouseButton == 0) {
            if (row.type == null) {
                if (!collapsed.remove(row.kind.name())) {
                    collapsed.add(row.kind.name());
                }
            } else {
                drag = Drag.PALETTE;
                paletteType = row.type;
                dragStartX = mouseX;
                dragStartY = mouseY;
                dragX = mouseX;
                dragY = mouseY;
            }
            return;
        }
        if (inCanvas(mouseX, mouseY)) {
            dragX = mouseX;
            dragY = mouseY;
            dragStartX = mouseX;
            dragStartY = mouseY;
            lastDragX = mouseX;
            lastDragY = mouseY;
            if (mouseButton == 0) {
                int[] port = portAt(mouseX, mouseY);
                if (port != null && port[2] == 1) {
                    drag = Drag.LINK;
                    linkFrom = port[0];
                    linkOut = port[1];
                    return;
                }
                if (port != null) {
                    LogicPlan.Link link = plan.into(port[0], port[1]);
                    if (link != null) {
                        snapshot();
                        plan.links.remove(link);
                        changed();
                        drag = Drag.LINK;
                        linkFrom = link.from();
                        linkOut = link.out();
                        return;
                    }
                }
                LogicPlan.Node hit = nodeAt(mouseX, mouseY);
                if (hit != null) {
                    if (isShiftKeyDown()) {
                        if (!selected.remove(Integer.valueOf(hit.id))) {
                            selected.add(Integer.valueOf(hit.id));
                        }
                    } else if (!selected.contains(Integer.valueOf(hit.id))) {
                        selected.clear();
                        selected.add(Integer.valueOf(hit.id));
                    }
                    selectionChanged();
                    plan.nodes.remove(hit);
                    plan.nodes.add(hit);
                    drag = Drag.MOVE;
                    movedSinceSnapshot = false;
                    return;
                }
                if (isShiftKeyDown()) {
                    drag = Drag.BAND;
                    return;
                }
                selected.clear();
                selectionChanged();
                drag = Drag.PAN;
                return;
            }
            drag = Drag.PAN;
            return;
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    private void focusField(GuiTextField field, LogicPlan.Node node) {
        if (activeField != null && activeField != field) {
            activeField.setFocused(false);
            activeNodeEdited();
        }
        for (GuiTextField each : fields) {
            if (each != field) {
                each.setFocused(false);
            }
        }
        activeField = field;
        field.setFocused(true);
        activeFieldNode = node;
        activeFieldParam = paramOfField(field, node);
        typingSnapshot = false;
    }

    private String paramOfField(GuiTextField field, LogicPlan.Node node) {
        if (node == null) {
            return "";
        }
        LogicPlan.Type type = node.kind();
        if (type == null) {
            return "";
        }
        int index = fields.indexOf(field);
        if (index < 0) {
            return "";
        }
        int seen = 0;
        for (int i = 0; i + 1 < type.params().length; i += 2) {
            String param = type.params()[i];
            if (!shows(node, param)) {
                continue;
            }
            if (NUMERIC_PARAMS_SKIP.contains(param)) {
                continue;
            }
            if (seen == index) {
                return param;
            }
            seen++;
        }
        return "";
    }

    private void activeNodeEdited() {
        if (activeFieldNode != null && activeField != null) {
            activeField.setFocused(false);
        }
        activeField = null;
        activeFieldNode = null;
        activeFieldParam = "";
        typingSnapshot = false;
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        if (route != null || overlay != Overlay.NONE) {
            return;
        }
        switch (drag) {
            case PAN:
                panX += mouseX - lastDragX;
                panY += mouseY - lastDragY;
                userView = true;
                viewSet = true;
                break;
            case MOVE:
                if (!movedSinceSnapshot
                    && (Math.abs(mouseX - dragStartX) > 2.0D || Math.abs(mouseY - dragStartY) > 2.0D)) {
                    snapshot();
                    movedSinceSnapshot = true;
                }
                if (movedSinceSnapshot) {
                    double[] from = toWorld(dragStartX, dragStartY);
                    double[] to = toWorld(mouseX, mouseY);
                    int dx = LogicEditorRules.snap(to[0] - from[0]);
                    int dy = LogicEditorRules.snap(to[1] - from[1]);
                    if (dx != 0 || dy != 0) {
                        for (LogicPlan.Node node : plan.nodes) {
                            if (selected.contains(Integer.valueOf(node.id))) {
                                node.x = LogicEditorRules.clampCoord(node.x + dx);
                                node.y = LogicEditorRules.clampCoord(node.y + dy);
                            }
                        }
                        dragStartX += dx * zoom;
                        dragStartY += dy * zoom;
                        changed();
                    }
                }
                break;
            case LINK:
            case BAND:
            case PALETTE:
                break;
            default:
                break;
        }
        dragX = mouseX;
        dragY = mouseY;
        lastDragX = mouseX;
        lastDragY = mouseY;
    }

    @Override
    protected void mouseMovedOrUp(int mouseX, int mouseY, int which) {
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        if (which < 0) {
            return;
        }
        if (route != null || overlay != Overlay.NONE) {
            drag = Drag.NONE;
            return;
        }
        dragX = mouseX;
        dragY = mouseY;
        Drag finished = drag;
        drag = Drag.NONE;
        switch (finished) {
            case MOVE:
                if (movedSinceSnapshot) {
                    flushSave();
                }
                break;
            case LINK: {
                int[] port = portAt(mouseX, mouseY);
                LogicPlan.Node from = plan.node(linkFrom);
                if (port != null && port[2] == 0 && from != null && port[0] != linkFrom) {
                    LogicPlan.Node to = plan.node(port[0]);
                    String error = LogicEditorRules.linkError(plan, from, linkOut, to, port[1]);
                    if (error == null) {
                        snapshot();
                        LogicPlan.Link old = plan.into(to.id, port[1]);
                        if (old != null) {
                            plan.links.remove(old);
                        }
                        plan.links.add(new LogicPlan.Link(linkFrom, linkOut, to.id, port[1]));
                        changed();
                    } else {
                        note(tr("scc.logic.err." + error), "routelink".equals(error) ? SccGui.WARN : SccGui.BAD);
                    }
                }
                linkFrom = -1;
                linkOut = -1;
                break;
            }
            case BAND: {
                double[] a = toWorld(Math.min(dragStartX, mouseX), Math.min(dragStartY, mouseY));
                double[] b = toWorld(Math.max(dragStartX, mouseX), Math.max(dragStartY, mouseY));
                for (LogicPlan.Node node : plan.nodes) {
                    int w = LogicEditorRules.nodeWidth(node);
                    int h = LogicEditorRules.nodeHeight(node, noteLines(node));
                    if (node.x + w >= a[0] && node.x <= b[0] && node.y + h >= a[1] && node.y <= b[1]) {
                        selected.add(Integer.valueOf(node.id));
                    }
                }
                selectionChanged();
                break;
            }
            case PALETTE: {
                String type = paletteType;
                paletteType = null;
                if (type == null) {
                    break;
                }
                double dropX = mouseX;
                double dropY = mouseY;
                if (!inCanvas(mouseX, mouseY)) {
                    if (Math.abs(mouseX - dragStartX) > 4.0D || Math.abs(mouseY - dragStartY) > 4.0D) {
                        break;
                    }
                    dropX = cx + cw / 2.0D + plan.nodes.size() % 5 * 12;
                    dropY = cy + ch / 2.0D + plan.nodes.size() % 5 * 12;
                }
                if (plan.nodes.size() >= LogicPlan.MAX_NODES) {
                    note(tr("scc.logic.err.nodes"), SccGui.BAD);
                } else {
                    snapshot();
                    double[] world = toWorld(dropX, dropY);
                    LogicPlan.Node created = addNode(type, world[0], world[1]);
                    if (created != null) {
                        changed();
                    }
                }
                break;
            }
            default:
                break;
        }
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            int mx = Mouse.getEventX() * width / Math.max(1, mc.displayWidth);
            int my = height - Mouse.getEventY() * height / Math.max(1, mc.displayHeight) - 1;
            handleWheel(mx, my, wheel);
        }
    }

    private void handleWheel(int mouseX, int mouseY, int wheel) {
        int dir = wheel > 0 ? 1 : -1;
        if (route != null) {
            route.scroll(mouseX, mouseY, wheel);
            return;
        }
        if (overlay != Overlay.NONE) {
            overlayScroll = Math.max(0, overlayScroll - dir);
            return;
        }
        if (LogicLibrary.paletteOpen && mouseX >= palX
            && mouseX < palX + palW
            && mouseY >= palY + 16
            && mouseY < palY + palH - 14) {
            paletteScroll = Math.max(0, paletteScroll - dir * 2);
            return;
        }
        if (inCanvas(mouseX, mouseY)) {
            double[] next = LogicEditorRules
                .zoomAround(zoom, panX, panY, cx + cw / 2.0D, cy + ch / 2.0D, mouseX, mouseY, dir);
            zoom = next[0];
            panX = next[1];
            panY = next[2];
            userView = true;
            viewSet = true;
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (route != null) {
            if (route.keyTyped(typedChar, keyCode)) {
                return;
            }
        } else if (overlay == Overlay.LIBRARY && libName != null
            && libDesc != null
            && (libName.isFocused() || libDesc.isFocused())) {
                if (keyCode == Keyboard.KEY_ESCAPE) {
                    libName.setFocused(false);
                    libDesc.setFocused(false);
                    return;
                }
                GuiTextField field = libName.isFocused() ? libName : libDesc;
                field.textboxKeyTyped(typedChar, keyCode);
                return;
            } else if (activeField != null && activeField.isFocused() && activeFieldNode != null) {
                if (keyCode == Keyboard.KEY_ESCAPE || keyCode == Keyboard.KEY_RETURN) {
                    activeNodeEdited();
                    return;
                }
                String before = activeField.getText();
                boolean numeric = !TEXT_PARAMS.contains(activeFieldParam);
                if (numeric && !textboxSafe(typedChar, keyCode)) {
                    return;
                }
                activeField.textboxKeyTyped(typedChar, keyCode);
                String after = activeField.getText();
                if (!after.equals(before)) {
                    if (numeric && !after.isEmpty() && !after.matches("-?\\d{0,11}")) {
                        activeField.setText(before);
                        return;
                    }
                    if (numeric && after.isEmpty()) {
                        return;
                    }
                    if (!typingSnapshot) {
                        snapshot();
                        typingSnapshot = true;
                    }
                    activeFieldNode.params.put(activeFieldParam, after);
                    dirty = true;
                    dirtyAt = System.currentTimeMillis();
                    saveState = "pending";
                    insBuiltPlan = inspectorKey(activeFieldNode);
                }
                return;
            } else if (search != null && search.isFocused()) {
                if (keyCode == Keyboard.KEY_ESCAPE) {
                    search.setFocused(false);
                    return;
                }
                if (search.textboxKeyTyped(typedChar, keyCode)) {
                    paletteScroll = 0;
                    return;
                }
            }
        if (keyCode == Keyboard.KEY_ESCAPE) {
            if (overlay != Overlay.NONE) {
                overlay = Overlay.NONE;
                layoutOverlay();
                return;
            }
            if (activeField != null) {
                activeNodeEdited();
                return;
            }
            super.keyTyped(typedChar, keyCode);
            return;
        }
        boolean ctrl = isCtrlKeyDown();
        if (ctrl) {
            if (keyCode == Keyboard.KEY_Z) {
                undoStep();
                return;
            }
            if (keyCode == Keyboard.KEY_Y) {
                redoStep();
                return;
            }
            if (keyCode == Keyboard.KEY_C) {
                copySelected();
                return;
            }
            if (keyCode == Keyboard.KEY_V) {
                pasteClipboard();
                return;
            }
            if (keyCode == Keyboard.KEY_A) {
                selected.clear();
                for (LogicPlan.Node node : plan.nodes) {
                    selected.add(Integer.valueOf(node.id));
                }
                selectionChanged();
                return;
            }
            if (keyCode == Keyboard.KEY_E) {
                exportCode();
                return;
            }
            if (keyCode == Keyboard.KEY_I) {
                importCode();
                return;
            }
            if (keyCode == Keyboard.KEY_L) {
                toggleOverlay(Overlay.LIBRARY);
                return;
            }
            if (keyCode == Keyboard.KEY_S) {
                flushSave();
                return;
            }
        }
        if (keyCode == Keyboard.KEY_F1) {
            toggleOverlay(Overlay.HELP);
            return;
        }
        if (keyCode == Keyboard.KEY_F) {
            fit();
            return;
        }
        if (keyCode == Keyboard.KEY_T) {
            toggleOverlay(Overlay.TEMPLATES);
            return;
        }
        if (keyCode == Keyboard.KEY_TAB) {
            togglePanels();
            return;
        }
        if (keyCode == Keyboard.KEY_DELETE || keyCode == Keyboard.KEY_BACK) {
            deleteSelected();
            return;
        }
        if (overlay == Overlay.TEMPLATES) {
            if (keyCode == Keyboard.KEY_DOWN) {
                templateSel = Math.min(LogicTemplates.IDS.length - 1, templateSel + 1);
                return;
            }
            if (keyCode == Keyboard.KEY_UP) {
                templateSel = Math.max(0, templateSel - 1);
                return;
            }
            if (keyCode == Keyboard.KEY_RETURN) {
                insertTemplate(LogicTemplates.IDS[Math.max(0, Math.min(templateSel, LogicTemplates.IDS.length - 1))]);
                return;
            }
        }
        super.keyTyped(typedChar, keyCode);
    }

    private static boolean textboxSafe(char typedChar, int keyCode) {
        if (typedChar == 0 || keyCode == Keyboard.KEY_LEFT
            || keyCode == Keyboard.KEY_RIGHT
            || keyCode == Keyboard.KEY_HOME
            || keyCode == Keyboard.KEY_END
            || keyCode == Keyboard.KEY_BACK
            || keyCode == Keyboard.KEY_DELETE) {
            return true;
        }
        return (typedChar >= '0' && typedChar <= '9') || typedChar == '-';
    }

    private void pasteClipboard() {
        String raw = "";
        try {
            raw = GuiScreen.getClipboardString();
        } catch (Throwable ignored) {
            raw = "";
        }
        if (raw == null || raw.trim()
            .isEmpty()) {
            raw = internalClipboard;
        }
        double[] where = null;
        if (inCanvas(lastMouseX, lastMouseY) && raw != null && raw.contains(LogicPlan.HEADER)) {
            where = toWorld(lastMouseX, lastMouseY);
        }
        importText(raw, where);
    }

    // ------------------------------------------------------------------
    // Palette / template helpers used by the route editor and cards
    // ------------------------------------------------------------------

    // ------------------------------------------------------------------
    // Accessors used by the route editor (same package)
    // ------------------------------------------------------------------

    LogicPlan plan() {
        return plan;
    }

    FontRenderer font() {
        return fontRendererObj;
    }
}
