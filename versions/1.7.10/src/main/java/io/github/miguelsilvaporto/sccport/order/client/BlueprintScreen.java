/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Blueprint material list import adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/BlueprintScreen.java. Files are read on a daemon thread; the game thread only
 * parses the result into the preview and never blocks on disk.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order.client;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import org.lwjgl.input.Mouse;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.client.ItemLight;
import io.github.miguelsilvaporto.sccport.order.BlueprintFiles;
import io.github.miguelsilvaporto.sccport.order.BlueprintMaterials;
import io.github.miguelsilvaporto.sccport.order.BlueprintText;
import io.github.miguelsilvaporto.sccport.order.OrderBook;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;
import io.github.miguelsilvaporto.sccport.terminal.client.GuiTerminal;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.SizedScreen;
import io.github.miguelsilvaporto.sccport.terminal.client.WindowFade;
import io.github.miguelsilvaporto.sccport.window.TextFit;
import io.github.miguelsilvaporto.sccport.window.client.ClientFont;

/** Blueprint import window: pick a file, paste a list or read the network's needs. */
@SideOnly(Side.CLIENT)
public final class BlueprintScreen extends SizedScreen {

    private static final int MAX_FILES = 300;
    private static final int MAX_DEPTH = 3;
    private static final long MAX_PASTE_CHARS = 2000000L;

    private static final class Source {

        final Path path;
        final String kind;
        final String where;
        final long modified;

        Source(Path path, String kind, String where, long modified) {
            this.path = path;
            this.kind = kind;
            this.where = where;
            this.modified = modified;
        }
    }

    private static final class Row {

        final ItemKey key;
        final long need;
        final long have;
        final long missing;
        final boolean recipe;

        Row(ItemKey key, long need, long have, long missing, boolean recipe) {
            this.key = key;
            this.need = need;
            this.have = have;
            this.missing = missing;
            this.recipe = recipe;
        }
    }

    private final OrderListScreen parent;
    private final int x;
    private final int y;
    private final int z;
    private final List<SccButton> buttons = new ArrayList<SccButton>();
    private final List<Source> sources = new ArrayList<Source>();
    private final List<Row> rows = new ArrayList<Row>();
    private final Map<ItemKey, Long> plan = new LinkedHashMap<ItemKey, Long>();
    private final List<String> planNoItem = new ArrayList<String>();
    private final List<String> planUnknown = new ArrayList<String>();
    private int panelW;
    private int panelH;
    private int left;
    private int top;
    private long openedAt;
    private int scrollSources;
    private int scrollRows;
    private int selected = -1;
    private String planName = "";
    private long planBlocks;
    private long planFluids;
    private int planDropped;
    private int planUnknownCount;
    private String status;
    private int statusColor = SccGui.MUTED;
    private final BlueprintStockFeed stockFeed = new BlueprintStockFeed();
    private int rowsStockRevision = -1;
    private int rowsCraftableRevision = -1;
    private long gadgetAskedAt;

    private volatile boolean loading;
    private volatile boolean loadingDone;
    private volatile BlueprintMaterials.Result loadingResult;
    private volatile String loadingError;

    public BlueprintScreen(OrderListScreen parent, int x, int y, int z) {
        this.parent = parent;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    /** Opens directly from the terminal bar, using a fresh order list window as its parent. */
    public static void openFromTerminal(GuiTerminal terminal) {
        OrderBookClient.refresh(terminal.terminalX(), terminal.terminalY(), terminal.terminalZ(), true);
        if (net.minecraft.client.Minecraft.getMinecraft() != null) {
            OrderListScreen list = new OrderListScreen(terminal);
            net.minecraft.client.Minecraft.getMinecraft()
                .displayGuiScreen(
                    new BlueprintScreen(list, terminal.terminalX(), terminal.terminalY(), terminal.terminalZ()));
        }
    }

    @Override
    public int[] windowBounds() {
        return new int[] { left, top, panelW, panelH };
    }

    @Override
    public void initGui() {
        super.initGui();
        panelW = BlueprintLayout.panelWidth(width);
        panelH = BlueprintLayout.panelHeight(height);
        left = BlueprintLayout.left(width, panelW);
        top = BlueprintLayout.top(height, panelH);
        openedAt = System.currentTimeMillis();
        if (sources.isEmpty()) {
            scan();
        }
        rebuildButtons();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private int areaBottom() {
        return top + panelH - 44;
    }

    private int srcTop() {
        return top + 48;
    }

    private int srcRows() {
        return BlueprintLayout.srcRows(panelH);
    }

    private int rx() {
        return BlueprintLayout.rx(left);
    }

    private int rw() {
        return left + panelW - 6 - rx();
    }

    private int rowTop() {
        return top + 48;
    }

    private int rowCount() {
        return BlueprintLayout.rowCount(panelH);
    }

    private int colRecipe() {
        return BlueprintLayout.colRecipe(left, panelW);
    }

    private int colMissing() {
        return BlueprintLayout.colMissing(left, panelW);
    }

    private int colHave() {
        return BlueprintLayout.colHave(left, panelW);
    }

    private int colNeed() {
        return BlueprintLayout.colNeed(left, panelW);
    }

    private Path gameDir() {
        return mc.mcDataDir.toPath();
    }

    private Path ownFolder() {
        return gameDir().resolve("scc_blueprints");
    }

    private void scan() {
        sources.clear();
        try {
            Files.createDirectories(ownFolder());
        } catch (IOException | RuntimeException ignored) {
            // A read only game folder still allows pasing lists and reading existing files.
        }
        collect(ownFolder(), "scc_blueprints", MAX_DEPTH, false);
        collect(gameDir().resolve("schematics"), "schematics", MAX_DEPTH, false);
        collect(
            gameDir().resolve("config")
                .resolve("litematica"),
            "litematica",
            1,
            true);
        try {
            if (mc.getIntegratedServer() != null && mc.getIntegratedServer()
                .worldServerForDimension(0) != null) {
                File worldDir = mc.getIntegratedServer()
                    .worldServerForDimension(0)
                    .getSaveHandler()
                    .getWorldDirectory();
                if (worldDir != null) {
                    collect(
                        worldDir.toPath()
                            .resolve("structures"),
                        "world",
                        4,
                        false);
                    collect(
                        worldDir.toPath()
                            .resolve("schematics"),
                        "world",
                        4,
                        false);
                }
            }
        } catch (RuntimeException ignored) {
            // Single player world folder is optional.
        }
        Collections.sort(sources, new Comparator<Source>() {

            @Override
            public int compare(Source first, Source second) {
                return Long.compare(second.modified, first.modified);
            }
        });
        while (sources.size() > MAX_FILES) {
            sources.remove(sources.size() - 1);
        }
        scrollSources = 0;
        if (selected >= sources.size()) {
            selected = -1;
        }
    }

    private void collect(final Path root, final String where, final int depth, final boolean listsOnly) {
        if (root == null || !Files.isDirectory(root)) {
            return;
        }
        try {
            Stream<Path> walk = Files.walk(root, depth);
            try {
                List<Path> found = walk.filter(Files::isRegularFile)
                    .limit(2000L)
                    .collect(Collectors.toList());
                for (Path path : found) {
                    String kind = BlueprintFiles.kind(path);
                    if (kind == null || (listsOnly && !"list".equals(kind))) {
                        continue;
                    }
                    long modified = 0L;
                    try {
                        modified = Files.getLastModifiedTime(path)
                            .toMillis();
                    } catch (IOException ignored) {
                        // Files that vanish keep a zero timestamp and sort last.
                    }
                    sources.add(new Source(path, kind, where, modified));
                }
            } finally {
                walk.close();
            }
        } catch (IOException | RuntimeException e) {
            SccPort.LOG.warn("Could not list blueprint files", e);
        }
    }

    private void rebuildButtons() {
        buttons.clear();
        if (fontRendererObj == null) {
            return;
        }
        buttons.add(new SccButton(I18n.format("scc.gui.blueprint.paste"), new Runnable() {

            @Override
            public void run() {
                fromClipboard();
            }
        }).bounds(left + 6, top + 19, 74, 15)
            .icon("copy")
            .tooltip(I18n.format("scc.gui.blueprint.paste.tip")));
        SccButton gadget = new SccButton(I18n.format("scc.gui.blueprint.gadget"), new Runnable() {

            @Override
            public void run() {
                fromGadget();
            }
        }).bounds(left + 82, top + 19, 74, 15)
            .icon("wand")
            .describe(
                I18n.format("scc.gui.blueprint.gadget"),
                I18n.format("scc.gui.blueprint.gadget.nomod"),
                I18n.format("scc.gui.blueprint.gadget.tip"));
        gadget.active(false);
        buttons.add(gadget);
        buttons.add(new SccButton(I18n.format("scc.gui.blueprint.folder"), new Runnable() {

            @Override
            public void run() {
                openFolder();
            }
        }).bounds(left + 6, areaBottom() + 4, 74, 15)
            .icon("chest")
            .tooltip(I18n.format("scc.gui.blueprint.folder.tip")));
        buttons.add(new SccButton(I18n.format("scc.gui.blueprint.rescan"), new Runnable() {

            @Override
            public void run() {
                scan();
                rebuildButtons();
            }
        }).bounds(left + 82, areaBottom() + 4, 74, 15)
            .icon("cycle")
            .tooltip(I18n.format("scc.gui.blueprint.rescan.tip")));
        int bottomY = top + panelH - 20;
        buttons.add(new SccButton(I18n.format("scc.gui.orderlist.back"), new Runnable() {

            @Override
            public void run() {
                onClose();
            }
        }).bounds(left + panelW - 56, bottomY, 50, 15));
        SccButton order = new SccButton(I18n.format("scc.gui.blueprint.order"), new Runnable() {

            @Override
            public void run() {
                save(true);
            }
        }).bounds(left + panelW - 162, bottomY, 104, 15)
            .icon("play")
            .tooltip(I18n.format("scc.gui.blueprint.order.tip"));
        order.active(!plan.isEmpty());
        buttons.add(order);
        SccButton save = new SccButton(I18n.format("scc.gui.blueprint.save"), new Runnable() {

            @Override
            public void run() {
                save(false);
            }
        }).bounds(left + panelW - 254, bottomY, 90, 15)
            .icon("add")
            .tooltip(I18n.format("scc.gui.blueprint.save.tip", Integer.valueOf(OrderBook.MAX_LINES)));
        save.active(!plan.isEmpty());
        buttons.add(save);
    }

    private void openFolder() {
        try {
            Files.createDirectories(ownFolder());
            if (java.awt.Desktop.isDesktopSupported() && java.awt.Desktop.getDesktop()
                .isSupported(java.awt.Desktop.Action.OPEN)) {
                java.awt.Desktop.getDesktop()
                    .open(ownFolder().toFile());
            } else {
                status = I18n.format("scc.gui.blueprint.folder.failed");
                statusColor = SccGui.WARN;
            }
        } catch (IOException | RuntimeException e) {
            SccPort.LOG.warn("Could not open the blueprint folder", e);
            status = I18n.format("scc.gui.blueprint.folder.failed");
            statusColor = SccGui.WARN;
        }
    }

    private void loadFile(final int index) {
        if (index < 0 || index >= sources.size() || loading) {
            return;
        }
        selected = index;
        final Source source = sources.get(index);
        final String fileName = source.path.getFileName()
            .toString();
        status = I18n.format("scc.gui.blueprint.reading", fileName);
        statusColor = SccGui.MUTED;
        startLoading(new Runnable() {

            @Override
            public void run() {
                try {
                    BlueprintMaterials.Result result;
                    if ("list".equals(source.kind)) {
                        if (Files.size(source.path) > BlueprintFiles.MAX_FILE) {
                            throw new IOException("File too large");
                        }
                        String name = fileName;
                        int dot = name.lastIndexOf('.');
                        if (dot > 0) {
                            name = name.substring(0, dot);
                        }
                        String text = new String(Files.readAllBytes(source.path), StandardCharsets.UTF_8);
                        result = BlueprintText.parse(text, name);
                    } else {
                        result = BlueprintFiles.read(source.path);
                    }
                    loadingResult = result;
                } catch (Throwable e) {
                    loadingError = e.getMessage() == null ? e.getClass()
                        .getSimpleName() : e.getMessage();
                } finally {
                    loadingDone = true;
                }
            }
        });
    }

    private void fromClipboard() {
        if (loading) {
            return;
        }
        selected = -1;
        String clipboard = GuiScreen.getClipboardString();
        if (clipboard == null || clipboard.trim()
            .isEmpty()) {
            status = I18n.format("scc.gui.blueprint.paste.empty");
            statusColor = SccGui.WARN;
            return;
        }
        final String name = I18n.format("scc.gui.blueprint.paste.name");
        final String text = clipboard.length() > MAX_PASTE_CHARS ? clipboard.substring(0, (int) MAX_PASTE_CHARS)
            : clipboard;
        status = I18n.format("scc.gui.blueprint.reading", name);
        statusColor = SccGui.MUTED;
        startLoading(new Runnable() {

            @Override
            public void run() {
                try {
                    loadingResult = BlueprintText.parse(text, name);
                } catch (Throwable e) {
                    loadingError = e.getMessage() == null ? e.getClass()
                        .getSimpleName() : e.getMessage();
                } finally {
                    loadingDone = true;
                }
            }
        });
    }

    private void startLoading(final Runnable work) {
        loading = true;
        loadingDone = false;
        loadingResult = null;
        loadingError = null;
        Thread thread = new Thread(new Runnable() {

            @Override
            public void run() {
                try {
                    work.run();
                } finally {
                    if (!loadingDone) {
                        loadingDone = true;
                    }
                }
            }
        }, "scc-blueprint");
        thread.setDaemon(true);
        thread.start();
    }

    private void fromGadget() {
        OrderBookClient.takeBlueprint();
        if (OrderBookClient.requestBlueprint(x, y, z)) {
            gadgetAskedAt = System.currentTimeMillis();
            status = I18n.format("scc.gui.blueprint.gadget.search");
            statusColor = SccGui.MUTED;
        }
    }

    private void accept(BlueprintMaterials.Result result) {
        if (result == null) {
            return;
        }
        acceptTag(result.write(OrderBook.MAX_LINES));
        planUnknown.clear();
        planUnknown.addAll(result.unknown());
    }

    private void acceptTag(NBTTagCompound tag) {
        plan.clear();
        planName = OrderBook.normalizeName(tag.getString("name"));
        planNoItem.clear();
        planUnknownCount = tag.getInteger("unknown");
        planFluids = tag.getLong("fluids");
        planBlocks = tag.getLong("blocks");
        planDropped = tag.getInteger("dropped");
        NBTTagList lines = tag.getTagList("lines", 10);
        for (int i = 0; i < lines.tagCount() && plan.size() < OrderBook.MAX_LINES; i++) {
            NBTTagCompound line = lines.getCompoundTagAt(i);
            ItemKey key = TerminalItemCodec.decodeKey(line.getString("k"));
            if (key == null) {
                continue;
            }
            long amount = Math.max(1L, Math.min(OrderBook.MAX_AMOUNT, line.getLong("n")));
            Long current = plan.get(key);
            plan.put(
                key,
                Long.valueOf(Math.min(OrderBook.MAX_AMOUNT, (current == null ? 0L : current.longValue()) + amount)));
        }
        NBTTagList noItem = tag.getTagList("noitem", 10);
        for (int i = 0; i < noItem.tagCount(); i++) {
            NBTTagCompound entry = noItem.getCompoundTagAt(i);
            planNoItem.add(entry.getString("b") + " x" + entry.getLong("n"));
        }
        scrollRows = 0;
        stockFeed.expire();
        computeRows();
        if (plan.isEmpty()) {
            status = I18n.format("scc.gui.blueprint.empty");
            statusColor = SccGui.WARN;
        } else {
            status = null;
        }
        rebuildButtons();
    }

    private void computeRows() {
        rows.clear();
        Map<ItemKey, Long> stock = stockFeed.stock();
        for (Map.Entry<ItemKey, Long> entry : plan.entrySet()) {
            ItemKey key = entry.getKey();
            long have = 0L;
            Long value = stock.get(key);
            if (value != null) {
                have = Math.max(0L, value.longValue());
            }
            long need = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            long missing = Math.max(0L, need - have);
            boolean recipe;
            try {
                recipe = CraftableClient.isCraftable(key);
            } catch (RuntimeException e) {
                recipe = false;
            }
            rows.add(new Row(key, need, have, missing, recipe));
        }
        rowsStockRevision = stockFeed.revision();
        rowsCraftableRevision = CraftableClient.revision();
    }

    private void save(boolean order) {
        if (plan.isEmpty()) {
            return;
        }
        List<OrderBookClient.Line> lines = new ArrayList<OrderBookClient.Line>();
        for (Map.Entry<ItemKey, Long> entry : plan.entrySet()) {
            if (lines.size() >= OrderBook.MAX_LINES) {
                break;
            }
            if (entry.getKey() != null && entry.getValue() != null) {
                lines.add(new OrderBookClient.Line(entry.getKey(), entry.getValue()));
            }
        }
        if (lines.isEmpty()) {
            return;
        }
        String name = planName.isEmpty() ? I18n.format("scc.gui.blueprint.title") : planName;
        if (!OrderBookClient.saveList(x, y, z, OrderBookClient.encode("", name, true, lines))) {
            status = I18n.format("scc.gui.blueprint.save.failed");
            statusColor = SccGui.WARN;
            return;
        }
        OrderListScreen.orderWhenSelected(order);
        if (mc != null) {
            mc.displayGuiScreen(parent);
        }
    }

    private void onClose() {
        if (mc != null) {
            mc.displayGuiScreen(parent);
        }
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (loading && loadingDone) {
            loading = false;
            loadingDone = false;
            BlueprintMaterials.Result result = loadingResult;
            String error = loadingError;
            loadingResult = null;
            loadingError = null;
            if (error != null) {
                status = I18n.format("scc.gui.blueprint.failed", error);
                statusColor = SccGui.BAD;
            } else if (result != null) {
                accept(result);
            } else {
                status = I18n.format("scc.gui.blueprint.empty");
                statusColor = SccGui.WARN;
            }
        }
        if (gadgetAskedAt != 0L) {
            NBTTagCompound answer = OrderBookClient.takeBlueprint();
            if (answer != null && !answer.hasNoTags()) {
                gadgetAskedAt = 0L;
                String result = answer.getString("r");
                if ("nomod".equals(result)) {
                    status = I18n.format("scc.gui.blueprint.gadget.nomod");
                    statusColor = SccGui.WARN;
                } else if ("none".equals(result)) {
                    status = I18n.format("scc.gui.blueprint.gadget.none");
                    statusColor = SccGui.WARN;
                } else if ("ok".equals(result) || "empty".equals(result)) {
                    acceptTag(answer);
                    planUnknown.clear();
                    planUnknownCount = answer.getInteger("unknown");
                }
            } else if (System.currentTimeMillis() - gadgetAskedAt > 5000L) {
                gadgetAskedAt = 0L;
                status = I18n.format("scc.gui.blueprint.gadget.none");
                statusColor = SccGui.WARN;
            }
        }
        NBTTagCompound stockAnswer = OrderBookClient.takeStock();
        if (stockAnswer != null && !stockAnswer.hasNoTags()) {
            stockFeed.accept(stockAnswer);
        }
        if (!plan.isEmpty()) {
            final List<ItemKey> keys = new ArrayList<ItemKey>(plan.keySet());
            stockFeed.renew(System.currentTimeMillis(), keys, new BlueprintStockFeed.Sender() {

                @Override
                public boolean request(java.util.Collection<ItemKey> requested, int nonce) {
                    return OrderBookClient.requestStock(x, y, z, keys, nonce);
                }
            });
            if (stockFeed.revision() != rowsStockRevision || rowsCraftableRevision != CraftableClient.revision()) {
                computeRows();
            }
        }
        if (mc != null) {
            OrderBookClient.refresh(x, y, z, false);
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == 1) {
            onClose();
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (SccButton.clicked(buttons, mouseX, mouseY)) {
            return;
        }
        int x0 = left + 6;
        if (mouseX >= x0 && mouseX < x0 + BlueprintLayout.LEFT_W
            && mouseY >= srcTop()
            && mouseY < srcTop() + srcRows() * BlueprintLayout.SRC_ROW) {
            int index = scrollSources + (mouseY - srcTop()) / BlueprintLayout.SRC_ROW;
            if (index >= 0 && index < sources.size()) {
                loadFile(index);
            }
        }
    }

    @Override
    public void handleMouseInput() {
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && mc != null) {
            int mouseX = Mouse.getEventX() * width / mc.displayWidth;
            int delta = wheel > 0 ? -1 : 1;
            if (mouseX < left + 6 + BlueprintLayout.LEFT_W) {
                scrollSources = Math.max(0, Math.min(Math.max(0, sources.size() - srcRows()), scrollSources + delta));
            } else {
                scrollRows = Math.max(0, Math.min(Math.max(0, rows.size() - rowCount()), scrollRows + delta));
            }
        }
        super.handleMouseInput();
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        SccGui.rect(0, 0, width, height, SccGui.SCREEN_BG);
        SccGui.panel(left, top, panelW, panelH, SccGui.BG);
        SccGui.header(left + 1, top + 1, panelW - 2, 14);
        WindowFade.render(openedAt, left, top, panelW, panelH);
        String title = I18n.format("scc.gui.blueprint.title");
        fontRendererObj.drawStringWithShadow(title, left + 6, top + 4, SccGui.ACCENT);
        SccGui.fittedText(
            fontRendererObj,
            I18n.format("scc.gui.blueprint.hint"),
            left + 152,
            top + 4,
            panelW - 158,
            SccGui.MUTED);
        List<String> hoverTip = drawSources(mouseX, mouseY);
        List<String> rowTip = drawRows(mouseX, mouseY);
        if (rowTip != null) {
            hoverTip = rowTip;
        }
        if (status != null) {
            TextFit.Fit fit = SccGui
                .fittedText(fontRendererObj, status, left + 6, top + panelH - 16, panelW - 270, statusColor);
            if (fit.cut && mouseX >= left + 6
                && mouseX < left + panelW - 270
                && mouseY >= top + panelH - 18
                && mouseY < top + panelH - 6) {
                hoverTip = Collections.singletonList(status);
            }
        } else if (!plan.isEmpty()) {
            drawSummary();
        }
        SccButton.renderAll(buttons, fontRendererObj, mouseX, mouseY);
        List<String> tip = SccButton.tooltipAt(buttons, mouseX, mouseY);
        if (tip == null) {
            tip = hoverTip;
        }
        if (tip != null && !tip.isEmpty()) {
            SccGui.tooltip(fontRendererObj, tip, mouseX, mouseY, width, height);
        }
    }

    private void drawWrapped(String text, int x0, int y0, int maxWidth, int maxLines, int color) {
        TextFit.Wrapped wrapped = TextFit.wrap(text, maxWidth, maxLines, ClientFont.width(fontRendererObj));
        int lineY = y0;
        for (String line : wrapped.lines) {
            fontRendererObj.drawString(line, x0, lineY, color, false);
            lineY += 9;
        }
    }

    private List<String> drawSources(int mouseX, int mouseY) {
        int x0 = left + 6;
        fontRendererObj.drawString(I18n.format("scc.gui.blueprint.files"), x0, top + 38, SccGui.MUTED);
        SccGui.inset(x0, srcTop() - 1, BlueprintLayout.LEFT_W, areaBottom() - srcTop() + 1);
        if (sources.isEmpty()) {
            drawWrapped(I18n.format("scc.gui.blueprint.nofiles"), x0 + 4, srcTop() + 3, 142, 12, SccGui.MUTED);
            return null;
        }
        List<String> tip = null;
        int rows = srcRows();
        for (int i = 0; i < rows; i++) {
            int index = scrollSources + i;
            if (index >= sources.size()) {
                break;
            }
            Source source = sources.get(index);
            int rowY = srcTop() + i * BlueprintLayout.SRC_ROW;
            boolean hover = mouseX >= x0 && mouseX < x0 + BlueprintLayout.LEFT_W
                && mouseY >= rowY
                && mouseY < rowY + BlueprintLayout.SRC_ROW;
            if (index == selected) {
                SccGui.rect(
                    x0 + 1,
                    rowY,
                    x0 + BlueprintLayout.LEFT_W - 1,
                    rowY + BlueprintLayout.SRC_ROW,
                    SccGui.ROW_SELECTED);
            } else if (hover) {
                SccGui.rect(
                    x0 + 1,
                    rowY,
                    x0 + BlueprintLayout.LEFT_W - 1,
                    rowY + BlueprintLayout.SRC_ROW,
                    SccGui.ROW_HOVER);
            }
            String kind = I18n.format("scc.gui.blueprint.kind." + source.kind);
            int kindW = fontRendererObj.getStringWidth(kind);
            String name = source.path.getFileName()
                .toString();
            SccGui.clippedText(
                fontRendererObj,
                name,
                x0 + 4,
                rowY + 2,
                138 - kindW,
                index == selected ? SccGui.TEXT : SccGui.LIGHT_TEXT);
            fontRendererObj.drawString(kind, x0 + BlueprintLayout.LEFT_W - 4 - kindW, rowY + 2, SccGui.MUTED);
            if (hover) {
                List<String> lines = new ArrayList<String>();
                lines.add("\u00a7f" + name);
                try {
                    lines.add(
                        "\u00a77" + gameDir().relativize(source.path)
                            .toString());
                } catch (RuntimeException e) {
                    lines.add("\u00a77" + source.path.toString());
                }
                lines.add("\u00a77" + I18n.format("scc.gui.blueprint.kind." + source.kind + ".tip"));
                lines.add("\u00a7b" + I18n.format("scc.gui.blueprint.load.tip"));
                tip = lines;
            }
        }
        if (sources.size() > rows) {
            fontRendererObj.drawString(
                (scrollSources + 1) + "-" + Math.min(sources.size(), scrollSources + rows) + "/" + sources.size(),
                x0 + 4,
                areaBottom() - 10,
                SccGui.MUTED);
        }
        return tip;
    }

    private List<String> drawRows(int mouseX, int mouseY) {
        int rx = rx();
        int rw = rw();
        if (plan.isEmpty()) {
            String text = I18n.format(loading ? "scc.gui.blueprint.loading" : "scc.gui.blueprint.pick");
            drawWrapped(text, rx + 4, top + 40, rw - 8, 8, SccGui.MUTED);
            return null;
        }
        String heading = planName + "  " + I18n.format("scc.gui.blueprint.blocks", OrderFormat.number(planBlocks));
        SccGui.fittedText(fontRendererObj, heading, rx + 2, top + 22, rw - 4, SccGui.TEXT);
        int headerY = top + 36;
        fontRendererObj.drawString(I18n.format("scc.gui.orderlist.col.item"), rx + 2, headerY, SccGui.MUTED);
        drawRight(I18n.format("scc.gui.blueprint.col.need"), colNeed(), headerY, SccGui.MUTED);
        drawRight(I18n.format("scc.gui.blueprint.col.have"), colHave(), headerY, SccGui.MUTED);
        drawRight(I18n.format("scc.gui.blueprint.col.missing"), colMissing(), headerY, SccGui.MUTED);
        drawRight(I18n.format("scc.gui.blueprint.col.craft"), colRecipe(), headerY, SccGui.MUTED);
        SccGui.rect(rx, headerY + 9, rx + rw, headerY + 10, SccGui.HEADER_LINE);
        List<String> tip = null;
        int rows = rowCount();
        for (int i = 0; i < rows; i++) {
            int index = scrollRows + i;
            if (index >= this.rows.size()) {
                break;
            }
            Row row = this.rows.get(index);
            int rowY = rowTop() + i * BlueprintLayout.ROW_H;
            if (index % 2 == 1) {
                SccGui.rect(rx, rowY, rx + rw, rowY + BlueprintLayout.ROW_H, SccGui.ROW_ALT);
            }
            SccGui.slot(rx, rowY);
            ItemLight.gui();
            try {
                ItemStack stack = row.key.toStack(1);
                if (stack != null) {
                    itemRender
                        .renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), stack, rx + 1, rowY + 1);
                }
            } finally {
                net.minecraft.client.renderer.RenderHelper.disableStandardItemLighting();
                org.lwjgl.opengl.GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            }
            SccGui.clippedText(
                fontRendererObj,
                displayName(row.key),
                rx + 21,
                rowY + 5,
                BlueprintLayout.nameWidth(left, panelW),
                SccGui.TEXT);
            drawRight(OrderFormat.shortNumber(row.need), colNeed(), rowY + 5, SccGui.TEXT);
            drawRight(
                OrderFormat.shortNumber(row.have),
                colHave(),
                rowY + 5,
                row.have >= row.need ? SccGui.GOOD : SccGui.MUTED);
            drawRight(
                row.missing > 0L ? OrderFormat.shortNumber(row.missing) : "-",
                colMissing(),
                rowY + 5,
                row.missing > 0L ? SccGui.WARN : SccGui.GOOD);
            String craft = row.missing <= 0L ? I18n.format("scc.gui.blueprint.craft.none")
                : I18n.format(row.recipe ? "scc.gui.blueprint.craft.yes" : "scc.gui.blueprint.craft.no");
            drawRight(
                craft,
                colRecipe(),
                rowY + 5,
                row.missing <= 0L ? SccGui.MUTED : (row.recipe ? SccGui.GOOD : SccGui.BAD));
            if (mouseX >= rx && mouseX < rx + rw && mouseY >= rowY && mouseY < rowY + BlueprintLayout.ROW_H) {
                List<String> lines = new ArrayList<String>();
                addItemTooltip(lines, row.key);
                lines.add(
                    "\u00a77" + I18n.format(
                        "scc.gui.blueprint.row.tip",
                        OrderFormat.number(row.need),
                        OrderFormat.number(row.have),
                        OrderFormat.number(row.missing)));
                tip = lines;
            }
        }
        String notes = notes();
        if (!notes.isEmpty()) {
            int noteY = areaBottom() - 10;
            SccGui.fittedText(fontRendererObj, notes, rx + 2, noteY, rw - 4, SccGui.WARN);
            if (mouseX >= rx + 2 && mouseX < rx + rw && mouseY >= noteY && mouseY < noteY + 10) {
                tip = noteTip();
            }
        }
        return tip;
    }

    private void addItemTooltip(List<String> lines, ItemKey key) {
        try {
            ItemStack stack = key.toStack(1);
            if (stack != null) {
                List<?> raw = stack.getTooltip(mc.thePlayer, false);
                for (Object line : raw) {
                    lines.add(String.valueOf(line));
                }
            }
        } catch (RuntimeException ignored) {
            lines.add("\u00a7f" + displayName(key));
        }
    }

    private static String displayName(ItemKey key) {
        if (key == null) {
            return "";
        }
        try {
            ItemStack stack = key.toStack(1);
            return stack == null ? TerminalItemCodec.encodeKey(key) : stack.getDisplayName();
        } catch (RuntimeException e) {
            return TerminalItemCodec.encodeKey(key);
        }
    }

    private String notes() {
        List<String> parts = new ArrayList<String>();
        if (planFluids > 0L) {
            parts.add(I18n.format("scc.gui.blueprint.note.fluids", OrderFormat.number(planFluids)));
        }
        if (!planNoItem.isEmpty()) {
            parts.add(I18n.format("scc.gui.blueprint.note.noitem", Integer.valueOf(planNoItem.size())));
        }
        if (planUnknownCount > 0) {
            parts.add(I18n.format("scc.gui.blueprint.note.unknown", Integer.valueOf(planUnknownCount)));
        }
        if (planDropped > 0) {
            parts.add(
                I18n.format(
                    "scc.gui.blueprint.note.cut",
                    Integer.valueOf(planDropped),
                    Integer.valueOf(OrderBook.MAX_LINES)));
        }
        StringBuilder out = new StringBuilder();
        for (String part : parts) {
            if (out.length() > 0) {
                out.append(" \u00b7 ");
            }
            out.append(part);
        }
        return out.toString();
    }

    private List<String> noteTip() {
        List<String> lines = new ArrayList<String>();
        lines.add("\u00a7f" + I18n.format("scc.gui.blueprint.note.title"));
        if (planFluids > 0L) {
            lines.add("\u00a77" + I18n.format("scc.gui.blueprint.note.fluids.tip", OrderFormat.number(planFluids)));
        }
        if (!planNoItem.isEmpty()) {
            lines.add("\u00a77" + I18n.format("scc.gui.blueprint.note.noitem.tip"));
            for (String item : planNoItem) {
                lines.add("\u00a78  " + item);
            }
        }
        if (planUnknownCount > 0) {
            lines.add("\u00a77" + I18n.format("scc.gui.blueprint.note.unknown.tip"));
            for (int i = 0; i < Math.min(10, planUnknown.size()); i++) {
                lines.add("\u00a78  " + planUnknown.get(i));
            }
        }
        if (planDropped > 0) {
            lines.add(
                "\u00a77" + I18n.format(
                    "scc.gui.blueprint.note.cut",
                    Integer.valueOf(planDropped),
                    Integer.valueOf(OrderBook.MAX_LINES)));
        }
        return lines;
    }

    private void drawSummary() {
        int missingKinds = 0;
        long missingTotal = 0L;
        for (Row row : rows) {
            if (row.missing > 0L) {
                missingKinds++;
                missingTotal += row.missing;
            }
        }
        String text = I18n.format(
            "scc.gui.blueprint.summary",
            OrderFormat.number(rows.size()),
            OrderFormat.number(missingKinds),
            OrderFormat.number(missingTotal));
        SccGui.fittedText(
            fontRendererObj,
            text,
            left + 6,
            top + panelH - 16,
            panelW - 270,
            missingKinds > 0 ? SccGui.WARN : SccGui.GOOD);
    }

    private void drawRight(String text, int rightX, int y, int color) {
        fontRendererObj.drawStringWithShadow(text, rightX - fontRendererObj.getStringWidth(text), y, color);
    }
}
