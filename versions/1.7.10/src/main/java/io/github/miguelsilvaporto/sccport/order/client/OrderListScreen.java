/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Order list and farm watch window adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/OrderListScreen.java. Server decisions stay on the server; the client only
 * edits a local copy, asks for previews and sends the saved list.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.lwjgl.input.Mouse;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.ItemLight;
import io.github.miguelsilvaporto.sccport.order.OrderAmount;
import io.github.miguelsilvaporto.sccport.order.OrderBook;
import io.github.miguelsilvaporto.sccport.order.OrderBookPayload;
import io.github.miguelsilvaporto.sccport.order.StockWatch;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;
import io.github.miguelsilvaporto.sccport.terminal.client.GuiTerminal;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.SizedScreen;
import io.github.miguelsilvaporto.sccport.terminal.client.WindowFade;
import io.github.miguelsilvaporto.sccport.window.TextFit;

/** Client window of the saved order lists and the farm watch, opened from the terminal bar. */
@SideOnly(Side.CLIENT)
public final class OrderListScreen extends SizedScreen {

    private static boolean watchPage;
    private static boolean longRange;
    private static String selectedId = "";
    private static boolean orderOnSelect;

    private final GuiTerminal parent;
    private final int x;
    private final int y;
    private final int z;
    private final List<SccButton> buttons = new ArrayList<SccButton>();
    private final List<SccButton> tabs = new ArrayList<SccButton>();
    private final OrderTextField nameField = new OrderTextField(OrderBook.MAX_NAME);
    private final OrderTextField amountField = new OrderTextField(OrderAmount.MAX_LENGTH)
        .filter(new OrderTextField.Filter() {

            @Override
            public boolean allowed(char c) {
                return OrderAmount.allowed(c);
            }
        });
    private final OrderTextField minField = new OrderTextField(OrderAmount.MAX_LENGTH)
        .filter(new OrderTextField.Filter() {

            @Override
            public boolean allowed(char c) {
                return OrderAmount.allowed(c);
            }
        });
    private final OrderTextField pickField = new OrderTextField(48);

    private int panelW;
    private int panelH;
    private int left;
    private int top;
    private long openedAt;

    private String editId = "";
    private String editName = "";
    private boolean editTopUp = true;
    private boolean dirty;
    private final List<OrderBookClient.Line> editLines = new ArrayList<OrderBookClient.Line>();
    private int editRow = -1;
    private int minRow = -1;
    private boolean picking;
    private boolean pickingWatch;
    private boolean deleteArmed;
    private int scrollLists;
    private int scrollLines;
    private int scrollWatch;
    private int scrollPick;
    private int seenRevision = -1;
    private int seenCraftableRevision = -1;
    private String previewListId = "";
    private final PreviewRefresher previewRefresher = new PreviewRefresher();
    private long wheelSaveAt;
    private String status;
    private int statusColor = SccGui.MUTED;
    private boolean orderPending;
    private String pickQuery = "\u0000";
    private int pickRevision = -1;
    private final List<ItemKey> pickResults = new ArrayList<ItemKey>();

    public OrderListScreen(GuiTerminal parent) {
        this.parent = parent;
        this.x = parent.terminalX();
        this.y = parent.terminalY();
        this.z = parent.terminalZ();
    }

    /** Opens the window from the terminal bar. */
    public static void open(GuiTerminal terminal) {
        OrderBookClient.refresh(terminal.terminalX(), terminal.terminalY(), terminal.terminalZ(), true);
        if (net.minecraft.client.Minecraft.getMinecraft() != null) {
            net.minecraft.client.Minecraft.getMinecraft()
                .displayGuiScreen(new OrderListScreen(terminal));
        }
    }

    /** Called by the blueprint window to order the list that is being saved. */
    public static void orderWhenSelected(boolean order) {
        orderOnSelect = order;
    }

    public GuiTerminal terminalParent() {
        return parent;
    }

    public int terminalX() {
        return x;
    }

    public int terminalY() {
        return y;
    }

    public int terminalZ() {
        return z;
    }

    @Override
    public int[] windowBounds() {
        return new int[] { left, top, panelW, panelH };
    }

    @Override
    public void initGui() {
        super.initGui();
        panelW = OrderListLayout.panelWidth(width);
        panelH = OrderListLayout.panelHeight(height);
        left = OrderListLayout.left(width, panelW);
        top = OrderListLayout.top(height, panelH);
        openedAt = System.currentTimeMillis();
        if (editId.isEmpty() && !selectedId.isEmpty()) {
            load(selectedId);
        }
        rebuildButtons();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void onGuiClosed() {
        super.onGuiClosed();
    }

    private int areaBottom() {
        return top + panelH - 44;
    }

    private int listBottom() {
        return areaBottom() - 34;
    }

    private int rx() {
        return OrderListLayout.rx(left, watchPage);
    }

    private int rw() {
        return left + panelW - 6 - rx();
    }

    private int lineTop() {
        return top + 48;
    }

    private int lineRows() {
        return OrderListLayout.lineRows(top, panelH);
    }

    private int colStatus() {
        return OrderListLayout.colStatus(left, panelW);
    }

    private int colStock() {
        return OrderListLayout.colStock(left, panelW);
    }

    private int colAmount() {
        return OrderListLayout.colAmount(left, panelW);
    }

    private int listRowsLeft() {
        return OrderListLayout.listRows(panelH);
    }

    private int watchTop() {
        return top + 38;
    }

    private int watchRows() {
        return OrderListLayout.watchRows(top, panelH);
    }

    private int watchY(int row) {
        return watchTop() + row * OrderListLayout.WATCH_H;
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

    private static long stackOf(ItemKey key) {
        try {
            ItemStack stack = key.toStack(1);
            return Math.max(1L, stack == null ? 64L : stack.getMaxStackSize());
        } catch (RuntimeException e) {
            return 64L;
        }
    }

    private static List<String> itemTooltip(ItemKey key) {
        List<String> lines = new ArrayList<String>();
        try {
            ItemStack stack = key.toStack(1);
            if (stack != null) {
                List<?> raw = stack.getTooltip(net.minecraft.client.Minecraft.getMinecraft().thePlayer, false);
                for (Object line : raw) {
                    lines.add(String.valueOf(line));
                }
            }
        } catch (RuntimeException ignored) {
            lines.add(displayName(key));
        }
        if (lines.isEmpty()) {
            lines.add(displayName(key));
        }
        return lines;
    }

    private void rebuildButtons() {
        buttons.clear();
        tabs.clear();
        if (fontRendererObj == null) {
            return;
        }
        SccButton tabOrders = new SccButton(I18n.format("scc.gui.orderlist.tab"), new Runnable() {

            @Override
            public void run() {
                switchPage(false);
            }
        }).bounds(left - 13, top + 20, OrderListLayout.TAB, OrderListLayout.TAB)
            .tabStyle(true)
            .glyph("orders")
            .selected(!watchPage);
        tabOrders.describe(I18n.format("scc.gui.orderlist.tab"), null, I18n.format("scc.gui.orderlist.tab.tip"));
        tabs.add(tabOrders);
        SccButton tabWatch = new SccButton(I18n.format("scc.gui.watch.tab"), new Runnable() {

            @Override
            public void run() {
                switchPage(true);
            }
        }).bounds(left - 13, top + 35, OrderListLayout.TAB, OrderListLayout.TAB)
            .tabStyle(true)
            .glyph("history")
            .selected(watchPage);
        tabWatch.describe(I18n.format("scc.gui.watch.tab"), null, I18n.format("scc.gui.watch.tab.tip"));
        tabs.add(tabWatch);

        buttons.add(new SccButton(I18n.format("scc.gui.orderlist.back"), new Runnable() {

            @Override
            public void run() {
                onClose();
            }
        }).bounds(left + panelW - 66, top + panelH - 20, 60, 15)
            .icon("close"));
        if (OrderBookClient.noController()) {
            return;
        }
        if (picking) {
            buttons.add(new SccButton(I18n.format("scc.gui.orderlist.pick.done"), new Runnable() {

                @Override
                public void run() {
                    picking = false;
                    pickField.setFocused(false);
                    rebuildButtons();
                }
            }).bounds(rx() + rw() - 70, top + 19, 70, 14)
                .icon("check"));
            return;
        }
        if (watchPage) {
            buildWatchButtons();
        } else {
            buildListButtons();
        }
    }

    private void buildListButtons() {
        boolean hasList = !editId.isEmpty();
        buttons.add(new SccButton(I18n.format("scc.gui.orderlist.clipboard"), new Runnable() {

            @Override
            public void run() {
                importClipboard();
            }
        }).bounds(left + 6, listBottom() + 2, OrderListLayout.LEFT_W, 15)
            .icon("copy")
            .tooltip(I18n.format("scc.gui.orderlist.clipboard.tip")));
        buttons.add(new SccButton(I18n.format("scc.gui.blueprint.open"), new Runnable() {

            @Override
            public void run() {
                openBlueprint();
            }
        }).bounds(left + 6, listBottom() + 19, OrderListLayout.LEFT_W, 15)
            .icon("place")
            .tooltip(I18n.format("scc.gui.blueprint.open.tip")));
        buttons.add(new SccButton(I18n.format("scc.gui.orderlist.new"), new Runnable() {

            @Override
            public void run() {
                newList();
            }
        }).bounds(left + 6, areaBottom() + 4, 53, 15)
            .icon("add")
            .tooltip(I18n.format("scc.gui.orderlist.new.tip", Integer.valueOf(OrderBook.MAX_LISTS))));
        SccButton delete = new SccButton(
            I18n.format(deleteArmed ? "scc.gui.orderlist.delete.sure" : "scc.gui.orderlist.delete"),
            new Runnable() {

                @Override
                public void run() {
                    deleteList();
                }
            }).bounds(left + 61, areaBottom() + 4, 53, 15)
                .icon("trash")
                .tooltip(I18n.format("scc.gui.orderlist.delete.tip"));
        delete.active(hasList);
        delete.alert(deleteArmed);
        buttons.add(delete);
        if (!hasList) {
            return;
        }
        SccButton mode = new SccButton(
            I18n.format(editTopUp ? "scc.gui.orderlist.mode.topup" : "scc.gui.orderlist.mode.extra"),
            new Runnable() {

                @Override
                public void run() {
                    editTopUp = !editTopUp;
                    save();
                    resetPreview();
                    rebuildButtons();
                }
            }).bounds(rx() + rw() - 96, top + 19, 96, 14)
                .icon(editTopUp ? "at_least" : "plus");
        mode.describe(
            I18n.format("scc.gui.orderlist.mode"),
            I18n.format(editTopUp ? "scc.gui.orderlist.mode.topup" : "scc.gui.orderlist.mode.extra"),
            I18n.format(editTopUp ? "scc.gui.orderlist.mode.topup.tip" : "scc.gui.orderlist.mode.extra.tip"));
        buttons.add(mode);
        int third = (rw() - 4) / 3;
        SccButton add = new SccButton(I18n.format("scc.gui.orderlist.add"), new Runnable() {

            @Override
            public void run() {
                openPicker(false);
            }
        }).bounds(rx(), areaBottom() + 4, third, 15)
            .icon("add")
            .tooltip(I18n.format("scc.gui.orderlist.add.tip"));
        add.active(editLines.size() < OrderBook.MAX_LINES);
        buttons.add(add);
        buttons.add(new SccButton(I18n.format("scc.gui.orderlist.inventory"), new Runnable() {

            @Override
            public void run() {
                importInventory();
            }
        }).bounds(rx() + third + 2, areaBottom() + 4, third, 15)
            .icon("chest")
            .tooltip(I18n.format("scc.gui.orderlist.inventory.tip")));
        SccButton bookmarks = new SccButton(I18n.format("scc.gui.orderlist.bookmarks"), new Runnable() {

            @Override
            public void run() {
                importBookmarks();
            }
        }).bounds(rx() + (third + 2) * 2, areaBottom() + 4, rw() - (third + 2) * 2, 15)
            .icon("pattern")
            .tooltip(I18n.format("scc.gui.orderlist.bookmarks.tip"));
        bookmarks.active(
            !parent.pinnedItems()
                .isEmpty());
        buttons.add(bookmarks);
        SccButton order = new SccButton(I18n.format("scc.gui.orderlist.order"), new Runnable() {

            @Override
            public void run() {
                orderAll();
            }
        }).bounds(left + panelW - 170, top + panelH - 20, 100, 15)
            .icon("play")
            .tooltip(I18n.format("scc.gui.orderlist.order.tip"));
        order.active(!editLines.isEmpty());
        buttons.add(order);
        int rows = lineRows();
        for (int i = 0; i < rows; i++) {
            final int index = scrollLines + i;
            if (index >= editLines.size()) {
                break;
            }
            int rowY = lineTop() + i * OrderListLayout.ROW_H;
            SccButton remove = new SccButton("x", new Runnable() {

                @Override
                public void run() {
                    if (index < editLines.size()) {
                        editLines.remove(index);
                        editRow = -1;
                        amountField.setFocused(false);
                        save();
                        resetPreview();
                        rebuildButtons();
                    }
                }
            }).bounds(rx() + rw() - 12, rowY + 3, 12, 12)
                .icon("close")
                .tooltip(I18n.format("scc.gui.orderlist.remove"));
            buttons.add(remove);
        }
    }

    private void buildWatchButtons() {
        final List<OrderBookClient.Watch> watches = OrderBookClient.watches();
        SccButton add = new SccButton(I18n.format("scc.gui.watch.add"), new Runnable() {

            @Override
            public void run() {
                openPicker(true);
            }
        }).bounds(OrderListLayout.watchAddX(left, panelW), top + 19, 92, 14)
            .icon("add")
            .tooltip(I18n.format("scc.gui.watch.add.tip", Integer.valueOf(StockWatch.MAX)));
        add.active(watches.size() < StockWatch.MAX);
        buttons.add(add);
        SccButton pinned = new SccButton(I18n.format("scc.gui.watch.pinned"), new Runnable() {

            @Override
            public void run() {
                watchPinned();
            }
        }).bounds(OrderListLayout.watchPinnedX(left, panelW), top + 19, 92, 14)
            .icon("eye")
            .tooltip(I18n.format("scc.gui.watch.pinned.tip"));
        pinned.active(
            add.isActive() && !parent.pinnedItems()
                .isEmpty());
        buttons.add(pinned);
        SccButton range = new SccButton(
            I18n.format(longRange ? "scc.gui.watch.range.day" : "scc.gui.watch.range.hour"),
            new Runnable() {

                @Override
                public void run() {
                    longRange = !longRange;
                    rebuildButtons();
                }
            }).bounds(OrderListLayout.watchRangeX(left, panelW), top + 19, 92, 14)
                .icon("chart");
        range.describe(
            I18n.format("scc.gui.watch.range"),
            I18n.format(longRange ? "scc.gui.watch.range.day" : "scc.gui.watch.range.hour"),
            I18n.format("scc.gui.watch.range.tip"));
        buttons.add(range);
        int rows = watchRows();
        for (int i = 0; i < rows; i++) {
            final int index = scrollWatch + i;
            if (index >= watches.size()) {
                break;
            }
            final OrderBookClient.Watch watch = watches.get(index);
            int rowY = watchY(i);
            int right = left + panelW - 12;
            SccButton remove = new SccButton(I18n.format("scc.gui.watch.remove"), new Runnable() {

                @Override
                public void run() {
                    OrderBookClient.sendWatch(x, y, z, TerminalItemCodec.encodeKey(watch.key()), false);
                    minRow = -1;
                    minField.setFocused(false);
                    rebuildButtons();
                }
            }).bounds(right - 16, rowY + 7, 16, 16)
                .icon("trash")
                .tooltip(I18n.format("scc.gui.watch.remove"));
            buttons.add(remove);
            SccButton stall = new SccButton(watch.stallMinutes() + "m", new Runnable() {

                @Override
                public void run() {
                    OrderBookClient.configureWatch(
                        x,
                        y,
                        z,
                        TerminalItemCodec.encodeKey(watch.key()),
                        watch.alarm(),
                        watch.threshold(),
                        nextStall(watch.stallMinutes()));
                }
            }).bounds(right - 48, rowY + 7, 30, 16)
                .tooltip(I18n.format("scc.gui.watch.stall.tip", Integer.valueOf(watch.stallMinutes())));
            buttons.add(stall);
            SccButton alarm = new SccButton("", new Runnable() {

                @Override
                public void run() {
                    OrderBookClient.configureWatch(
                        x,
                        y,
                        z,
                        TerminalItemCodec.encodeKey(watch.key()),
                        !watch.alarm(),
                        watch.threshold(),
                        watch.stallMinutes());
                }
            }).bounds(right - 66, rowY + 7, 16, 16)
                .icon("sound")
                .selected(watch.alarm());
            alarm.describe(
                I18n.format("scc.gui.watch.alarm"),
                I18n.format(watch.alarm() ? "scc.gui.watch.alarm.on" : "scc.gui.watch.alarm.off"),
                I18n.format("scc.gui.watch.alarm.tip"));
            buttons.add(alarm);
        }
    }

    private static int nextStall(int current) {
        for (int step : StockWatch.STALL_STEPS) {
            if (step > current) {
                return step;
            }
        }
        return StockWatch.STALL_STEPS[0];
    }

    private void switchPage(boolean watch) {
        commitEdits();
        watchPage = watch;
        picking = false;
        editRow = -1;
        minRow = -1;
        nameField.setFocused(false);
        amountField.setFocused(false);
        minField.setFocused(false);
        pickField.setFocused(false);
        rebuildButtons();
    }

    private void load(String id) {
        editId = id == null ? "" : id;
        selectedId = editId;
        OrderBookClient.ListView view = OrderBookClient.list(editId);
        editName = view == null ? "" : view.name();
        editTopUp = view == null || view.topUp();
        editLines.clear();
        if (view != null) {
            for (OrderBookClient.Line line : view.lines()) {
                editLines.add(new OrderBookClient.Line(line.key(), line.amount()));
            }
        }
        nameField.setText(editName);
        editRow = -1;
        amountField.setFocused(false);
        dirty = false;
        resetPreview();
    }

    private boolean save() {
        if (editId.isEmpty()) {
            return false;
        }
        if (OrderBookClient.saveList(x, y, z, OrderBookClient.encode(editId, editName, editTopUp, editLines))) {
            dirty = false;
            return true;
        }
        status = I18n.format("scc.gui.orderlist.save.failed");
        statusColor = SccGui.WARN;
        return false;
    }

    private void resetPreview() {
        OrderBookClient.clearPreview();
        previewListId = editId;
        previewRefresher.reset(editId, editLines.size(), System.currentTimeMillis());
    }

    private void commitName() {
        if (nameField.isFocused()) {
            nameField.setFocused(false);
        }
        String value = OrderBook.normalizeName(nameField.getText());
        nameField.setText(value);
        if (!value.equals(editName) && !editId.isEmpty()) {
            editName = value;
            save();
        }
    }

    private void commitAmount() {
        if (editRow < 0 || editRow >= editLines.size()) {
            editRow = -1;
            amountField.setFocused(false);
            return;
        }
        int index = editRow;
        editRow = -1;
        amountField.setFocused(false);
        long value = OrderAmount.clamped(amountField.getText(), 1L, OrderBook.MAX_AMOUNT, Long.MIN_VALUE);
        if (value != Long.MIN_VALUE) {
            OrderBookClient.Line line = editLines.get(index);
            if (line.amount() != value) {
                editLines.set(index, new OrderBookClient.Line(line.key(), value));
                save();
                resetPreview();
                rebuildButtons();
            }
        }
    }

    private void commitMin() {
        if (minRow < 0) {
            return;
        }
        int index = minRow;
        minRow = -1;
        minField.setFocused(false);
        List<OrderBookClient.Watch> watches = OrderBookClient.watches();
        if (index < 0 || index >= watches.size()) {
            return;
        }
        String text = minField.getText()
            .trim();
        long value = text.isEmpty() ? 0L : OrderAmount.clamped(text, 0L, 1000000000L, Long.MIN_VALUE);
        if (value == Long.MIN_VALUE) {
            return;
        }
        OrderBookClient.Watch watch = watches.get(index);
        if (value != watch.threshold()) {
            OrderBookClient.configureWatch(
                x,
                y,
                z,
                TerminalItemCodec.encodeKey(watch.key()),
                watch.alarm(),
                value,
                watch.stallMinutes());
        }
    }

    private void commitEdits() {
        if (nameField.isFocused()) {
            commitName();
        }
        if (editRow >= 0) {
            commitAmount();
        }
        if (minRow >= 0) {
            commitMin();
        }
        if (wheelSaveAt != 0L && System.currentTimeMillis() - wheelSaveAt >= 200L) {
            wheelSaveAt = 0L;
            save();
            resetPreview();
        }
        pickField.setFocused(false);
    }

    private void newList() {
        commitEdits();
        deleteArmed = false;
        String name = I18n.format(
            "scc.gui.orderlist.defaultname",
            Integer.valueOf(
                OrderBookClient.lists()
                    .size() + 1));
        OrderBookClient
            .saveList(x, y, z, OrderBookClient.encode("", name, true, Collections.<OrderBookClient.Line>emptyList()));
    }

    private void deleteList() {
        commitEdits();
        if (editId.isEmpty()) {
            return;
        }
        if (!deleteArmed) {
            deleteArmed = true;
            rebuildButtons();
            return;
        }
        deleteArmed = false;
        String old = editId;
        OrderBookClient.deleteList(x, y, z, old);
        editId = "";
        selectedId = "";
        editName = "";
        editLines.clear();
        nameField.setText("");
        editRow = -1;
        resetPreview();
        rebuildButtons();
    }

    private void openBlueprint() {
        commitEdits();
        deleteArmed = false;
        if (mc != null) {
            mc.displayGuiScreen(new BlueprintScreen(this, x, y, z));
        }
    }

    private void importClipboard() {
        commitEdits();
        deleteArmed = false;
        String name = I18n.format("scc.gui.orderlist.clipboard.name");
        String clipboard = GuiScreen.getClipboardString();
        if (clipboard == null) {
            clipboard = "";
        }
        if (clipboard.length() > OrderBookPayload.MAX_CLIPBOARD_CHARS) {
            clipboard = clipboard.substring(0, OrderBookPayload.MAX_CLIPBOARD_CHARS);
        }
        if (OrderBookClient.requestClipboard(x, y, z, name, clipboard)) {
            status = I18n.format("scc.gui.orderlist.clipboard.search");
            statusColor = SccGui.MUTED;
            rebuildButtons();
        }
    }

    private void importInventory() {
        commitEdits();
        if (editId.isEmpty() || mc == null || mc.thePlayer == null) {
            return;
        }
        Map<ItemKey, Long> counts = new LinkedHashMap<ItemKey, Long>();
        ItemStack[] slots = mc.thePlayer.inventory.mainInventory;
        if (slots != null) {
            for (ItemStack stack : slots) {
                if (stack == null || stack.stackSize <= 0) {
                    continue;
                }
                ItemKey key;
                try {
                    key = stack.isItemStackDamageable() ? ItemKey.of(new ItemStack(stack.getItem()))
                        : ItemKey.of(stack);
                } catch (RuntimeException e) {
                    key = null;
                }
                if (key != null) {
                    Long current = counts.get(key);
                    counts.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + stack.stackSize));
                }
            }
        }
        int added = 0;
        for (Map.Entry<ItemKey, Long> entry : counts.entrySet()) {
            if (addLine(
                entry.getKey(),
                entry.getValue()
                    .longValue())) {
                added++;
            }
        }
        finishImport(added);
    }

    private void importBookmarks() {
        commitEdits();
        if (editId.isEmpty()) {
            return;
        }
        int added = 0;
        for (ItemKey key : parent.pinnedItems()) {
            if (addLine(key, stackOf(key))) {
                added++;
            }
        }
        finishImport(added);
    }

    private boolean addLine(ItemKey key, long amount) {
        if (key == null || editId.isEmpty()) {
            return false;
        }
        for (int i = 0; i < editLines.size(); i++) {
            OrderBookClient.Line line = editLines.get(i);
            if (line.key()
                .equals(key)) {
                long next = Math.min(OrderBook.MAX_AMOUNT, line.amount() + Math.max(1L, amount));
                editLines.set(i, new OrderBookClient.Line(key, next));
                return true;
            }
        }
        if (editLines.size() >= OrderBook.MAX_LINES) {
            return false;
        }
        editLines.add(new OrderBookClient.Line(key, Math.max(1L, Math.min(OrderBook.MAX_AMOUNT, amount))));
        return true;
    }

    private void finishImport(int added) {
        if (added > 0) {
            status = I18n.format("scc.gui.orderlist.imported", Integer.valueOf(added));
            statusColor = SccGui.GOOD;
            save();
            resetPreview();
        } else {
            status = I18n.format("scc.gui.orderlist.imported.none");
            statusColor = SccGui.WARN;
        }
        rebuildButtons();
    }

    private void watchPinned() {
        commitEdits();
        List<ItemKey> pinned = parent.pinnedItems();
        int added = 0;
        int room = StockWatch.MAX - OrderBookClient.watches()
            .size();
        for (ItemKey key : pinned) {
            if (added >= room) {
                break;
            }
            if (OrderBookClient.watch(key) == null) {
                OrderBookClient.sendWatch(x, y, z, TerminalItemCodec.encodeKey(key), true);
                added++;
            }
        }
        String key = OrderFormat.pinnedStatusKey(pinned.size(), room, added);
        status = "scc.msg.watch.full".equals(key) ? I18n.format(key, Integer.valueOf(StockWatch.MAX))
            : "scc.gui.watch.pinned.done".equals(key) ? I18n.format(key, Integer.valueOf(added)) : I18n.format(key);
        statusColor = added > 0 ? SccGui.GOOD : SccGui.WARN;
        rebuildButtons();
    }

    private void openPicker(boolean watch) {
        commitEdits();
        picking = true;
        pickingWatch = watch;
        pickField.clear();
        pickQuery = "\u0000";
        pickRevision = -1;
        scrollPick = 0;
        pickField.setFocused(true);
        rebuildPicker();
        rebuildButtons();
    }

    private void rebuildPicker() {
        String query = pickField.getText()
            .trim()
            .toLowerCase(Locale.ROOT);
        if (query.equals(pickQuery) && seenCraftableRevision == CraftableClient.revision()) {
            return;
        }
        pickQuery = query;
        seenCraftableRevision = CraftableClient.revision();
        pickResults.clear();
        Set<ItemKey> candidates = new LinkedHashSet<ItemKey>();
        Map<ItemKey, Long> stock = parent.stockSnapshot();
        if (stock != null) {
            candidates.addAll(stock.keySet());
        }
        try {
            candidates.addAll(CraftableClient.keys());
        } catch (RuntimeException ignored) {
            // Craftable set is optional; stock still works.
        }
        try {
            candidates.addAll(AvailableClient.keys(x, y, z));
            candidates.addAll(AvailableClient.machineKeys(x, y, z));
        } catch (RuntimeException ignored) {
            // Available set is optional too.
        }
        int limit = 1200;
        for (ItemKey key : candidates) {
            if (key == null) {
                continue;
            }
            if (!query.isEmpty()) {
                String name = displayName(key).toLowerCase(Locale.ROOT);
                String encoded = TerminalItemCodec.encodeKey(key);
                if (!name.contains(query) && (encoded == null || !encoded.toLowerCase(Locale.ROOT)
                    .contains(query))) {
                    continue;
                }
            }
            pickResults.add(key);
            if (pickResults.size() >= limit) {
                break;
            }
        }
        scrollPick = 0;
        pickRevision++;
    }

    private int pickColumns() {
        return Math.max(1, (rw() - 8) / 18);
    }

    private int pickRows() {
        return Math.max(1, (areaBottom() - (top + 40) - 4) / 18);
    }

    private void orderAll() {
        commitEdits();
        if (editId.isEmpty() || editLines.isEmpty()) {
            return;
        }
        if (!save()) {
            rebuildButtons();
            return;
        }
        if (OrderBookClient.orderList(x, y, z, editId)) {
            orderPending = true;
            status = I18n.format("scc.gui.orderlist.ordering", Integer.valueOf(0), Integer.valueOf(editLines.size()));
            statusColor = SccGui.ACCENT;
            rebuildButtons();
        }
    }

    private void onClose() {
        commitEdits();
        if (wheelSaveAt != 0L) {
            wheelSaveAt = 0L;
            save();
        }
        if (mc != null && parent != null) {
            mc.displayGuiScreen(parent);
        }
    }

    private void openInOrderWindow(ItemKey key) {
        commitEdits();
        if (mc != null && parent != null) {
            mc.displayGuiScreen(parent);
            parent.openOrderFromList(key, 0L);
        }
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (mc == null) {
            return;
        }
        boolean refresh = false;
        String select = OrderBookClient.takeSelect();
        if (!select.isEmpty()) {
            load(select);
            deleteArmed = false;
            refresh = true;
            if (orderOnSelect) {
                orderOnSelect = false;
                orderAll();
            }
        } else if (selectedId.isEmpty() && editId.isEmpty()) {
            // A delete of the current list also sends an empty select event.
            String cleared = OrderBookClient.takeSelect();
            if (cleared.isEmpty() && !OrderBookClient.lists()
                .isEmpty()) {
                // Nothing selected yet; keep the pick hint.
            }
        }
        if (!editId.isEmpty() && OrderBookClient.list(editId) == null
            && !OrderBookClient.lists()
                .isEmpty()
            && OrderBookClient.known(x, y, z)) {
            // The list was deleted elsewhere.
            editId = "";
            selectedId = "";
            editName = "";
            editLines.clear();
            resetPreview();
            refresh = true;
        }
        NBTTagCompound clip = OrderBookClient.takeClip();
        if (clip != null && !clip.hasNoTags()) {
            showClip(clip);
            refresh = true;
        }
        NBTTagCompound order = OrderBookClient.takeStatus();
        if (order != null && !order.hasNoTags()) {
            showStatus(order);
            refresh = true;
        }
        int revision = OrderBookClient.revision();
        if (revision != seenRevision) {
            seenRevision = revision;
            if (!dirty) {
                if (!editId.isEmpty()) {
                    OrderBookClient.ListView view = OrderBookClient.list(editId);
                    if (view != null) {
                        editName = view.name();
                        editTopUp = view.topUp();
                        editLines.clear();
                        for (OrderBookClient.Line line : view.lines()) {
                            editLines.add(new OrderBookClient.Line(line.key(), line.amount()));
                        }
                        if (!nameField.isFocused()) {
                            nameField.setText(editName);
                        }
                        resetPreview();
                    } else {
                        editId = "";
                        selectedId = "";
                        editName = "";
                        editLines.clear();
                        nameField.setText("");
                        resetPreview();
                    }
                }
            }
            refresh = true;
        }
        if (wheelSaveAt != 0L && System.currentTimeMillis() - wheelSaveAt > 300L) {
            wheelSaveAt = 0L;
            save();
            resetPreview();
        }
        if (!watchPage && !picking && !editId.isEmpty() && !editLines.isEmpty()) {
            long now = System.currentTimeMillis();
            if (!previewListId.equals(editId)) {
                resetPreview();
            }
            previewRefresher.sync(editId, editLines.size(), now);
            if (!OrderBookClient.previewWaiting()) {
                int from = previewRefresher.next(now, false, OrderBookPayload.MAX_PREVIEW_BATCH);
                if (from >= 0) {
                    int count = Math.min(OrderBookPayload.MAX_PREVIEW_BATCH, editLines.size() - from);
                    OrderBookClient.requestPreview(x, y, z, editId, from, count);
                }
            }
        }
        OrderBookClient.refresh(x, y, z, false);
        if (refresh) {
            rebuildButtons();
        }
    }

    private void showClip(NBTTagCompound clip) {
        OrderClipboard.Notice notice = OrderClipboard.read(clip);
        if (notice == null) {
            return;
        }
        status = notice.text(new OrderClipboard.Translator() {

            @Override
            public String format(String key, Object... args) {
                return I18n.format(key, args);
            }
        });
        statusColor = notice.good() ? SccGui.GOOD : SccGui.WARN;
    }

    private void showStatus(NBTTagCompound event) {
        String kind = event.getString("kind");
        int sent = event.getInteger("sent");
        int failure = event.getInteger("failure");
        int stocked = event.getInteger("stocked");
        int waiting = event.getInteger("waiting");
        if ("wave".equals(kind)) {
            status = I18n.format("scc.gui.orderlist.sent.wave", Integer.valueOf(sent), Integer.valueOf(waiting));
            statusColor = SccGui.ACCENT;
        } else if ("done".equals(kind)) {
            orderPending = false;
            if (sent > 0) {
                status = I18n.format("scc.gui.orderlist.sent", Integer.valueOf(sent));
                statusColor = failure > 0 ? SccGui.WARN : SccGui.GOOD;
            } else if (stocked > 0) {
                status = I18n.format("scc.gui.orderlist.nothing", Integer.valueOf(stocked));
                statusColor = SccGui.GOOD;
            } else {
                status = I18n.format("scc.gui.orderlist.nothing.buildable");
                statusColor = SccGui.BAD;
            }
            resetPreview();
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (nameField.keyTyped(typedChar, keyCode)) {
            if (keyCode == 28) {
                commitName();
            }
            return;
        }
        if (amountField.keyTyped(typedChar, keyCode)) {
            if (keyCode == 28) {
                commitAmount();
            }
            return;
        }
        if (minField.keyTyped(typedChar, keyCode)) {
            if (keyCode == 28) {
                commitMin();
            }
            return;
        }
        if (pickField.keyTyped(typedChar, keyCode)) {
            if (keyCode == 28) {
                pickField.setFocused(false);
                return;
            }
            rebuildPicker();
            return;
        }
        if (keyCode == 1) {
            if (picking) {
                picking = false;
                pickField.setFocused(false);
                rebuildButtons();
                return;
            }
            if (nameField.isFocused() || amountField.isFocused() || minField.isFocused()) {
                commitEdits();
                return;
            }
            onClose();
            return;
        }
        if (keyCode == 28) {
            commitEdits();
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (SccButton.clicked(tabs, mouseX, mouseY) || SccButton.clicked(buttons, mouseX, mouseY)) {
            return;
        }
        if (OrderBookClient.noController()) {
            return;
        }
        if (picking) {
            if (pickField.activated(rx(), top + 19, rw() - 76, 14, mouseX, mouseY)) {
                pickField.setFocused(true);
                return;
            }
            int gridX = rx() + 4;
            int gridY = top + 40;
            int cols = pickColumns();
            int rows = pickRows();
            if (mouseX >= gridX && mouseX < gridX + cols * 18 && mouseY >= gridY && mouseY < gridY + rows * 18) {
                int col = (mouseX - gridX) / 18;
                int row = (mouseY - gridY) / 18;
                int index = scrollPick * cols + row * cols + col;
                if (index >= 0 && index < pickResults.size()) {
                    pickItem(pickResults.get(index));
                }
                return;
            }
            pickField.setFocused(false);
            return;
        }
        if (watchPage) {
            List<OrderBookClient.Watch> watches = OrderBookClient.watches();
            int rows = watchRows();
            for (int i = 0; i < rows; i++) {
                int index = scrollWatch + i;
                if (index >= watches.size()) {
                    break;
                }
                int rowY = watchY(i);
                if (mouseX >= rx() && mouseX < rx() + 150 && mouseY >= rowY && mouseY < rowY + 30) {
                    commitMin();
                    minRow = index;
                    OrderBookClient.Watch watch = watches.get(index);
                    minField.setText(watch.threshold() > 0L ? String.valueOf(watch.threshold()) : "");
                    minField.setFocused(true);
                    return;
                }
            }
            if (minRow >= 0) {
                commitMin();
            }
            return;
        }
        // List column.
        int listX = left + 6;
        int listTop = top + 32;
        if (mouseX >= listX && mouseX < listX + OrderListLayout.LEFT_W && mouseY >= listTop && mouseY < listBottom()) {
            int index = scrollLists + (mouseY - listTop) / OrderListLayout.LIST_ROW;
            List<OrderBookClient.ListView> lists = OrderBookClient.lists();
            if (index >= 0 && index < lists.size()) {
                commitEdits();
                load(
                    lists.get(index)
                        .id());
                deleteArmed = false;
                scrollLines = 0;
                editRow = -1;
                rebuildButtons();
            }
            return;
        }
        if (editId.isEmpty()) {
            return;
        }
        if (nameField.activated(rx(), top + 19, rw() - 102, 14, mouseX, mouseY)) {
            commitAmount();
            nameField.setFocused(true);
            return;
        }
        int rows = lineRows();
        for (int i = 0; i < rows; i++) {
            int index = scrollLines + i;
            if (index >= editLines.size()) {
                break;
            }
            int rowY = lineTop() + i * OrderListLayout.ROW_H;
            if (mouseY < rowY || mouseY >= rowY + OrderListLayout.ROW_H) {
                continue;
            }
            if (mouseX >= colAmount() - 44 && mouseX < colAmount()) {
                if (editRow != index) {
                    commitAmount();
                    editRow = index;
                    amountField.setText(
                        String.valueOf(
                            editLines.get(index)
                                .amount()));
                    amountField.setFocused(true);
                }
                return;
            }
            if (mouseX >= rx() && mouseX < colAmount() - 46) {
                openInOrderWindow(
                    editLines.get(index)
                        .key());
                return;
            }
        }
        if (editRow >= 0) {
            commitAmount();
        }
        if (minRow >= 0) {
            commitMin();
        }
    }

    private void pickItem(ItemKey key) {
        if (key == null) {
            return;
        }
        if (pickingWatch) {
            if (OrderBookClient.watches()
                .size() >= StockWatch.MAX) {
                status = I18n.format("scc.msg.watch.full", Integer.valueOf(StockWatch.MAX));
                statusColor = SccGui.WARN;
                return;
            }
            OrderBookClient.sendWatch(x, y, z, TerminalItemCodec.encodeKey(key), true);
            status = I18n.format("scc.gui.watch.added", displayName(key));
            statusColor = SccGui.GOOD;
            picking = false;
            pickField.setFocused(false);
            rebuildButtons();
            return;
        }
        if (editId.isEmpty()) {
            return;
        }
        if (addLine(key, stackOf(key))) {
            status = I18n.format("scc.gui.orderlist.added", displayName(key));
            statusColor = SccGui.GOOD;
            save();
            resetPreview();
            rebuildButtons();
        }
    }

    @Override
    public void handleMouseInput() {
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && mc != null) {
            int mouseX = Mouse.getEventX() * width / mc.displayWidth;
            int mouseY = height - Mouse.getEventY() * height / mc.displayHeight - 1;
            scroll(mouseX, mouseY, wheel);
        }
        super.handleMouseInput();
    }

    private void scroll(int mouseX, int mouseY, int wheel) {
        int delta = wheel > 0 ? -1 : 1;
        if (picking) {
            int max = Math.max(0, (pickResults.size() + pickColumns() - 1) / pickColumns() - pickRows());
            scrollPick = Math.max(0, Math.min(max, scrollPick + delta));
            return;
        }
        if (watchPage) {
            int max = Math.max(
                0,
                OrderBookClient.watches()
                    .size() - watchRows());
            scrollWatch = Math.max(0, Math.min(max, scrollWatch + delta));
            return;
        }
        if (mouseX < left + 6 + OrderListLayout.LEFT_W && mouseY >= top + 32 && mouseY < listBottom()) {
            int max = Math.max(
                0,
                OrderBookClient.lists()
                    .size() - listRowsLeft());
            scrollLists = Math.max(0, Math.min(max, scrollLists + delta));
            return;
        }
        if (editId.isEmpty()) {
            return;
        }
        for (int i = 0; i < lineRows(); i++) {
            int index = scrollLines + i;
            if (index >= editLines.size()) {
                break;
            }
            int rowY = lineTop() + i * OrderListLayout.ROW_H;
            if (mouseY >= rowY && mouseY < rowY + OrderListLayout.ROW_H
                && mouseX >= colAmount() - 44
                && mouseX < colAmount()
                && editRow != index) {
                long step = isShiftKeyDown() ? stackOf(
                    editLines.get(index)
                        .key())
                    : (isCtrlKeyDown() ? 64L : 1L);
                long next = Math.max(
                    1L,
                    Math.min(
                        OrderBook.MAX_AMOUNT,
                        editLines.get(index)
                            .amount() + (wheel > 0 ? step : -step)));
                if (next != editLines.get(index)
                    .amount()) {
                    editLines.set(
                        index,
                        new OrderBookClient.Line(
                            editLines.get(index)
                                .key(),
                            next));
                    wheelSaveAt = System.currentTimeMillis();
                }
                return;
            }
        }
        int max = Math.max(0, editLines.size() - lineRows());
        scrollLines = Math.max(0, Math.min(max, scrollLines + delta));
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        SccGui.rect(0, 0, width, height, SccGui.SCREEN_BG);
        SccGui.panel(left, top, panelW, panelH, SccGui.BG);
        SccGui.header(left + 1, top + 1, panelW - 2, 14);
        WindowFade.render(openedAt, left, top, panelW, panelH);
        String title = I18n.format(watchPage ? "scc.gui.watch.title" : "scc.gui.orderlist.title");
        fontRendererObj.drawStringWithShadow(title, left + 6, top + 4, SccGui.ACCENT);
        String shared = I18n.format("scc.gui.orderlist.shared");
        SccGui.fittedText(fontRendererObj, shared, left + 122, top + 4, panelW - 128, SccGui.MUTED);
        SccButton.renderAll(tabs, fontRendererObj, mouseX, mouseY);

        List<String> hoverTip = null;
        if (OrderBookClient.noController()) {
            drawWrapped(
                I18n.format("scc.gui.orderlist.nocontroller"),
                left + 14,
                top + 40,
                panelW - 28,
                4,
                SccGui.WARN);
        } else if (!OrderBookClient.known(x, y, z)) {
            fontRendererObj
                .drawStringWithShadow(I18n.format("scc.gui.orderlist.loading"), left + 14, top + 40, SccGui.MUTED);
        } else if (picking) {
            if (!watchPage) {
                drawListColumn(mouseX, mouseY);
            }
            hoverTip = drawPicker(mouseX, mouseY);
        } else if (watchPage) {
            hoverTip = drawWatch(mouseX, mouseY);
        } else {
            drawListColumn(mouseX, mouseY);
            hoverTip = drawLines(mouseX, mouseY);
        }

        if (status != null) {
            drawWrapped(status, left + 6, top + panelH - 24, panelW - 186, 2, statusColor);
            if (mouseX >= left + 6 && mouseX < left + 6 + panelW - 186
                && mouseY >= top + panelH - 26
                && mouseY < top + panelH - 6) {
                hoverTip = Collections.singletonList(status);
            }
        } else if (!watchPage && !picking && !editId.isEmpty()) {
            List<String> summaryTip = new ArrayList<String>();
            String summary = drawSummary(summaryTip);
            if (summary != null && mouseX >= left + 6
                && mouseX < left + 6 + Math.min(fontRendererObj.getStringWidth(summary), panelW - 186)
                && mouseY >= top + panelH - 18
                && mouseY < top + panelH - 6
                && !summaryTip.isEmpty()) {
                hoverTip = summaryTip;
            }
        }

        SccButton.renderAll(buttons, fontRendererObj, mouseX, mouseY);
        List<String> tip = SccButton.tooltipAt(tabs, mouseX, mouseY);
        if (tip == null) {
            tip = SccButton.tooltipAt(buttons, mouseX, mouseY);
        }
        if (tip == null) {
            tip = hoverTip;
        }
        if (tip != null && !tip.isEmpty()) {
            SccGui.tooltip(fontRendererObj, tip, mouseX, mouseY, width, height);
        }
    }

    private void drawWrapped(String text, int x, int y, int maxWidth, int maxLines, int color) {
        TextFit.Wrapped wrapped = TextFit.wrap(
            text,
            maxWidth,
            maxLines,
            io.github.miguelsilvaporto.sccport.window.client.ClientFont.width(fontRendererObj));
        int lineY = y;
        for (String line : wrapped.lines) {
            fontRendererObj.drawString(line, x, lineY, color, false);
            lineY += 9;
        }
    }

    private void drawListColumn(int mouseX, int mouseY) {
        int x0 = left + 6;
        int y0 = top + 20;
        fontRendererObj.drawString(I18n.format("scc.gui.orderlist.lists"), x0, y0, SccGui.MUTED);
        int listTop = top + 32;
        SccGui.inset(x0, listTop - 1, OrderListLayout.LEFT_W, listBottom() - listTop + 1);
        List<OrderBookClient.ListView> lists = OrderBookClient.lists();
        if (lists.isEmpty()) {
            drawWrapped(I18n.format("scc.gui.orderlist.empty"), x0 + 4, listTop + 3, 100, 6, SccGui.MUTED);
            return;
        }
        int rows = listRowsLeft();
        for (int i = 0; i < rows; i++) {
            int index = scrollLists + i;
            if (index >= lists.size()) {
                break;
            }
            OrderBookClient.ListView list = lists.get(index);
            int rowY = listTop + i * OrderListLayout.LIST_ROW;
            boolean selected = list.id()
                .equals(editId);
            boolean hover = mouseX >= x0 && mouseX < x0 + OrderListLayout.LEFT_W
                && mouseY >= rowY
                && mouseY < rowY + OrderListLayout.LIST_ROW;
            if (selected) {
                SccGui.rect(
                    x0 + 1,
                    rowY,
                    x0 + OrderListLayout.LEFT_W - 1,
                    rowY + OrderListLayout.LIST_ROW,
                    SccGui.ROW_SELECTED);
            } else if (hover) {
                SccGui.rect(
                    x0 + 1,
                    rowY,
                    x0 + OrderListLayout.LEFT_W - 1,
                    rowY + OrderListLayout.LIST_ROW,
                    SccGui.ROW_HOVER);
            }
            String count = String.valueOf(
                list.lines()
                    .size());
            int countW = fontRendererObj.getStringWidth(count);
            SccGui.clippedText(
                fontRendererObj,
                list.name(),
                x0 + 4,
                rowY + 2,
                OrderListLayout.LEFT_W - 12 - countW,
                selected ? SccGui.TEXT : SccGui.LIGHT_TEXT);
            fontRendererObj
                .drawStringWithShadow(count, x0 + OrderListLayout.LEFT_W - 4 - countW, rowY + 2, SccGui.MUTED);
        }
    }

    private List<String> drawLines(int mouseX, int mouseY) {
        List<String> tip = null;
        if (editId.isEmpty()) {
            drawWrapped(I18n.format("scc.gui.orderlist.pickone"), rx() + 4, top + 40, rw() - 8, 4, SccGui.MUTED);
            return null;
        }
        int rx = rx();
        int rw = rw();
        nameField
            .draw(fontRendererObj, rx, top + 19, rw - 102, 14, I18n.format("scc.gui.orderlist.name"), mouseX, mouseY);
        int headerY = top + 38;
        fontRendererObj.drawString(I18n.format("scc.gui.orderlist.col.item"), rx + 2, headerY, SccGui.MUTED);
        drawRight(
            I18n.format(editTopUp ? "scc.gui.orderlist.col.target" : "scc.gui.orderlist.col.amount"),
            colAmount(),
            headerY,
            SccGui.MUTED);
        drawRight(I18n.format("scc.gui.orderlist.col.stock"), colStock(), headerY, SccGui.MUTED);
        fontRendererObj.drawString(I18n.format("scc.gui.orderlist.col.state"), colStatus() + 4, headerY, SccGui.MUTED);
        SccGui.rect(rx, headerY + 9, rx + rw, headerY + 10, SccGui.HEADER_LINE);
        if (editLines.isEmpty()) {
            drawWrapped(I18n.format("scc.gui.orderlist.nolines"), rx + 4, lineTop() + 4, rw - 8, 4, SccGui.MUTED);
            return null;
        }
        ItemLight.gui();
        try {
            int rows = lineRows();
            for (int i = 0; i < rows; i++) {
                int index = scrollLines + i;
                if (index >= editLines.size()) {
                    break;
                }
                OrderBookClient.Line line = editLines.get(index);
                int rowY = lineTop() + i * OrderListLayout.ROW_H;
                if (index % 2 == 1) {
                    SccGui.rect(rx, rowY, rx + rw, rowY + OrderListLayout.ROW_H, SccGui.ROW_ALT);
                }
                SccGui.slot(rx, rowY);
                ItemStack stack = line.key()
                    .toStack(1);
                if (stack != null) {
                    itemRender
                        .renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), stack, rx + 1, rowY + 1);
                }
                int amountLeft = colAmount() - 46;
                boolean overName = mouseX >= rx && mouseX < amountLeft
                    && mouseY >= rowY
                    && mouseY < rowY + OrderListLayout.ROW_H;
                SccGui.clippedText(
                    fontRendererObj,
                    displayName(line.key()),
                    rx + 21,
                    rowY + 5,
                    OrderListLayout.nameWidth(left, panelW),
                    overName ? SccGui.ACCENT : SccGui.TEXT);
                int fieldX = colAmount() - 44;
                OrderBookClient.PreviewRow preview = OrderBookClient.previewRow(index);
                if (editRow == index) {
                    amountField.draw(fontRendererObj, fieldX, rowY + 2, 44, 14, "", mouseX, mouseY);
                } else {
                    boolean overAmount = mouseX >= fieldX && mouseX < colAmount()
                        && mouseY >= rowY + 2
                        && mouseY < rowY + 16;
                    if (overAmount) {
                        SccGui.rect(fieldX, rowY + 2, colAmount(), rowY + 16, SccGui.ROW_HOVER);
                        tip = Collections.singletonList(I18n.format("scc.gui.orderlist.amount.tip"));
                    }
                    drawRight(OrderFormat.number(line.amount()), colAmount() - 3, rowY + 5, SccGui.TEXT);
                }
                long have = preview == null ? 0L : preview.have();
                drawRight(
                    OrderFormat.shortNumber(have),
                    colStock(),
                    rowY + 5,
                    have >= line.amount() ? SccGui.GOOD : SccGui.MUTED);
                String stateText;
                int stateColor;
                if (preview == null) {
                    stateText = "\u2026";
                    stateColor = SccGui.MUTED;
                } else {
                    switch (preview.state()) {
                        case STOCKED:
                            stateText = I18n.format(
                                preview.onOrder() > 0L && preview.have() < line.amount()
                                    ? "scc.gui.orderlist.state.coming"
                                    : "scc.gui.orderlist.state.stocked");
                            stateColor = SccGui.GOOD;
                            break;
                        case CRAFT:
                            stateText = I18n
                                .format("scc.gui.orderlist.state.craft", OrderFormat.shortNumber(preview.toOrder()));
                            stateColor = SccGui.ACCENT;
                            break;
                        case MISSING:
                            stateText = I18n
                                .format("scc.gui.orderlist.state.missing", OrderFormat.shortNumber(preview.toOrder()));
                            stateColor = SccGui.BAD;
                            break;
                        case SLOW:
                            stateText = I18n.format("scc.gui.orderlist.state.slow");
                            stateColor = SccGui.MUTED;
                            break;
                        case NORECIPE:
                        default:
                            stateText = I18n.format("scc.gui.orderlist.state.norecipe");
                            stateColor = SccGui.WARN;
                            break;
                    }
                }
                SccGui.clippedText(
                    fontRendererObj,
                    stateText,
                    colStatus() + 4,
                    rowY + 5,
                    OrderListLayout.stateTextWidth(),
                    stateColor);
                if (preview != null && mouseX >= colStatus()
                    && mouseX < colStatus() + OrderListLayout.STATE_W
                    && mouseY >= rowY
                    && mouseY < rowY + OrderListLayout.ROW_H) {
                    tip = rowTip(line.key(), preview);
                }
                if (overName) {
                    List<String> nameTip = itemTooltip(line.key());
                    nameTip.add("\u00a7b" + I18n.format("scc.gui.orderlist.row.tip"));
                    tip = nameTip;
                }
            }
        } finally {
            RenderHelper.disableStandardItemLighting();
            org.lwjgl.opengl.GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
        if (editLines.size() > lineRows()) {
            int rows = lineRows();
            int total = editLines.size();
            int topY = lineTop();
            int height = rows * OrderListLayout.ROW_H;
            int thumb = Math.max(10, height * rows / total);
            int y = topY + (height - thumb) * scrollLines / Math.max(1, total - rows);
            SccGui.rect(rx + rw + 2, topY, rx + rw + 4, topY + height, SccGui.SCROLL_TRACK);
            SccGui.rect(rx + rw + 2, y, rx + rw + 4, y + thumb, SccGui.SCROLL_THUMB);
        }
        return tip;
    }

    private List<String> rowTip(ItemKey key, OrderBookClient.PreviewRow row) {
        List<String> lines = new ArrayList<String>();
        lines.add("\u00a7f" + displayName(key));
        lines.add("\u00a77" + I18n.format("scc.gui.orderlist.tip.have", OrderFormat.number(row.have())));
        if (row.onOrder() > 0L) {
            lines.add("\u00a77" + I18n.format("scc.gui.orderlist.tip.coming", OrderFormat.number(row.onOrder())));
        }
        lines.add("\u00a7b" + I18n.format("scc.gui.orderlist.tip.order", OrderFormat.number(row.toOrder())));
        if (row.state() == OrderBookClient.State.CRAFT && row.steps() > 0) {
            lines.add("\u00a77" + I18n.format("scc.gui.orderlist.tip.steps", Integer.valueOf(row.steps())));
        }
        if (row.state() == OrderBookClient.State.NORECIPE) {
            lines.add("\u00a76" + I18n.format("scc.gui.orderlist.tip.norecipe"));
        }
        if (row.state() == OrderBookClient.State.SLOW) {
            lines.add("\u00a77" + I18n.format("scc.gui.orderlist.tip.slow"));
        }
        if (row.state() == OrderBookClient.State.MISSING) {
            lines.add("\u00a7c" + I18n.format("scc.gui.orderlist.tip.missing"));
            int shown = 0;
            for (Map.Entry<ItemKey, Long> entry : row.missing()
                .entrySet()) {
                if (shown++ >= 6) {
                    break;
                }
                lines.add("\u00a77  " + OrderFormat.number(entry.getValue()) + " x " + displayName(entry.getKey()));
            }
        }
        return lines;
    }

    private String drawSummary(List<String> tip) {
        if (OrderBookClient.previewRows()
            .size() < editLines.size()) {
            String text = I18n.format(
                "scc.gui.orderlist.computing.count",
                Integer.valueOf(
                    OrderBookClient.previewRows()
                        .size()),
                Integer.valueOf(editLines.size()));
            SccGui.fittedText(
                fontRendererObj,
                text,
                left + 6,
                top + panelH - 16,
                panelW - 186,
                orderPending ? SccGui.ACCENT : SccGui.MUTED);
            return text;
        }
        int stocked = 0;
        int craft = 0;
        int lacking = 0;
        Map<ItemKey, Long> missing = new LinkedHashMap<ItemKey, Long>();
        for (int index = 0; index < editLines.size(); index++) {
            OrderBookClient.PreviewRow row = OrderBookClient.previewRow(index);
            if (row == null) {
                continue;
            }
            switch (row.state()) {
                case STOCKED:
                    stocked++;
                    break;
                case CRAFT:
                case SLOW:
                    craft++;
                    break;
                case MISSING:
                case NORECIPE:
                default:
                    lacking++;
                    for (Map.Entry<ItemKey, Long> entry : row.missing()
                        .entrySet()) {
                        Long current = missing.get(entry.getKey());
                        missing.put(
                            entry.getKey(),
                            Long.valueOf((current == null ? 0L : current.longValue()) + entry.getValue()));
                    }
                    break;
            }
        }
        String text = I18n.format(
            "scc.gui.orderlist.summary",
            OrderFormat.number(stocked),
            OrderFormat.number(craft),
            OrderFormat.number(lacking));
        SccGui.fittedText(
            fontRendererObj,
            text,
            left + 6,
            top + panelH - 16,
            panelW - 186,
            lacking > 0 ? SccGui.WARN : SccGui.GOOD);
        if (!missing.isEmpty()) {
            tip.add("\u00a7c" + I18n.format("scc.gui.orderlist.tip.lacking"));
            int shown = 0;
            for (Map.Entry<ItemKey, Long> entry : missing.entrySet()) {
                if (shown++ >= 10) {
                    break;
                }
                tip.add("\u00a77  " + OrderFormat.number(entry.getValue()) + " x " + displayName(entry.getKey()));
            }
        }
        return text;
    }

    private List<String> drawWatch(int mouseX, int mouseY) {
        int rx = rx();
        int rw = rw();
        List<OrderBookClient.Watch> watches = OrderBookClient.watches();
        fontRendererObj.drawString(
            I18n.format("scc.gui.watch.count", Integer.valueOf(watches.size()), Integer.valueOf(StockWatch.MAX)),
            rx,
            top + 22,
            SccGui.MUTED);
        if (watches.isEmpty()) {
            drawWrapped(I18n.format("scc.gui.watch.empty"), rx + 4, watchTop() + 6, rw - 8, 6, SccGui.MUTED);
            return null;
        }
        List<String> tip = null;
        int rows = watchRows();
        int tpm = Math.max(1, OrderBookClient.ticksPerMinute());
        int chartX = rx + 150;
        int chartW = Math.max(40, rw - 150 - 72);
        for (int i = 0; i < rows; i++) {
            int index = scrollWatch + i;
            if (index >= watches.size()) {
                break;
            }
            OrderBookClient.Watch watch = watches.get(index);
            int rowY = watchY(i);
            if (index % 2 == 1) {
                SccGui.rect(rx, rowY, rx + rw, rowY + OrderListLayout.WATCH_H, SccGui.ROW_ALT);
            }
            SccGui.slot(rx, rowY + 6);
            ItemLight.gui();
            try {
                ItemStack stack = watch.key()
                    .toStack(1);
                if (stack != null) {
                    itemRender
                        .renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), stack, rx + 1, rowY + 7);
                }
            } finally {
                RenderHelper.disableStandardItemLighting();
                org.lwjgl.opengl.GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            }
            SccGui.clippedText(fontRendererObj, displayName(watch.key()), rx + 21, rowY + 3, 126, SccGui.TEXT);
            fontRendererObj.drawString(
                OrderFormat.shortNumber(watch.count()) + "  " + OrderFormat.rateText(watch.ratePerHour()),
                rx + 21,
                rowY + 13,
                SccGui.LIGHT_TEXT);
            SccGui.clippedText(
                fontRendererObj,
                StockChart.stateText(watch, tpm),
                rx + 21,
                rowY + 22,
                126,
                StockChart.stateColor(watch));
            if (minRow == index) {
                SccGui.rect(rx + 19, rowY + 1, chartX - 2, rowY + 29, SccGui.BG);
                fontRendererObj.drawString(I18n.format("scc.gui.watch.min"), rx + 21, rowY + 3, SccGui.MUTED);
                minField.draw(
                    fontRendererObj,
                    rx + 21,
                    rowY + 13,
                    chartX - rx - 26,
                    14,
                    I18n.format("scc.gui.watch.min.hint"),
                    mouseX,
                    mouseY);
            } else {
                StockChart.draw(fontRendererObj, chartX, rowY + 3, chartW, 24, watch, longRange);
            }
            if (mouseX >= chartX && mouseX < chartX + chartW && mouseY >= rowY + 3 && mouseY < rowY + 27) {
                tip = watchTip(watch, tpm);
            } else if (mouseX >= rx && mouseX < chartX && mouseY >= rowY && mouseY < rowY + OrderListLayout.WATCH_H) {
                List<String> left = new ArrayList<String>();
                left.add("\u00a7f" + displayName(watch.key()));
                left.add(
                    "\u00a77" + I18n.format(
                        "scc.gui.watch.min.tip",
                        watch.threshold() > 0L ? OrderFormat.number(watch.threshold()) : "-"));
                tip = left;
            }
        }
        return tip;
    }

    private List<String> watchTip(OrderBookClient.Watch watch, int tpm) {
        List<String> lines = new ArrayList<String>();
        lines.add("\u00a7f" + displayName(watch.key()));
        lines.add("\u00a7b" + I18n.format(longRange ? "scc.gui.watch.range.day" : "scc.gui.watch.range.hour"));
        String minMax = StockChart.minMaxText(watch, longRange);
        if (!minMax.isEmpty()) {
            lines.add("\u00a77" + minMax);
        }
        lines.add("\u00a77" + I18n.format("scc.gui.watch.rate", OrderFormat.number(Math.max(0L, watch.ratePerHour()))));
        String last = StockChart.lastText(watch, tpm);
        if (!last.isEmpty() && watch.flowing()) {
            lines.add("\u00a77" + last);
        }
        if (watch.threshold() > 0L) {
            lines.add("\u00a7c" + I18n.format("scc.gui.watch.min.line", OrderFormat.number(watch.threshold())));
        }
        return lines;
    }

    private List<String> drawPicker(int mouseX, int mouseY) {
        int rx = rx();
        int rw = rw();
        pickField
            .draw(fontRendererObj, rx, top + 19, rw - 76, 14, I18n.format("scc.gui.orderlist.search"), mouseX, mouseY);
        int gridX = rx + 4;
        int gridY = top + 40;
        int cols = pickColumns();
        SccGui.inset(gridX - 1, gridY - 1, cols * 18 + 2, pickRows() * 18 + 2);
        if (pickResults.isEmpty()) {
            drawWrapped(
                I18n.format("scc.gui.orderlist.pick.none"),
                gridX + 3,
                gridY + 3,
                cols * 18 - 6,
                4,
                SccGui.MUTED);
            return null;
        }
        List<String> tip = null;
        int rows = pickRows();
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                int index = (scrollPick + row) * cols + col;
                if (index >= pickResults.size()) {
                    break;
                }
                int x0 = gridX + col * 18;
                int y0 = gridY + row * 18;
                SccGui.slot(x0, y0);
                boolean hover = mouseX >= x0 && mouseX < x0 + 18 && mouseY >= y0 && mouseY < y0 + 18;
                if (hover) {
                    SccGui.rect(x0, y0, x0 + 18, y0 + 18, SccGui.GRID_HOVER);
                }
                ItemKey key = pickResults.get(index);
                ItemLight.gui();
                try {
                    ItemStack stack = key.toStack(1);
                    if (stack != null) {
                        itemRender
                            .renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), stack, x0 + 1, y0 + 1);
                    }
                } finally {
                    RenderHelper.disableStandardItemLighting();
                    org.lwjgl.opengl.GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                }
                if (hover) {
                    tip = itemTooltip(key);
                    tip.add(
                        "\u00a7b"
                            + I18n.format(pickingWatch ? "scc.gui.watch.pick.tip" : "scc.gui.orderlist.pick.tip"));
                }
            }
        }
        return tip;
    }

    private void drawRight(String text, int rightX, int y, int color) {
        fontRendererObj.drawStringWithShadow(text, rightX - fontRendererObj.getStringWidth(text), y, color);
    }
}
