/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Pinned items row drawing and hit testing adapted from Super Cool Calculator 1.7.3 by
 * XxRonaldxX (MIT), file client/screen/PinRow.java (job/order pins left out).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;
import io.github.miguelsilvaporto.sccport.terminal.TerminalNumbers;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPins;
import io.github.miguelsilvaporto.sccport.window.client.ClientLanguage;

/** One row of pinned storage items above the terminal grid, as in the original PinRow. */
@SideOnly(Side.CLIENT)
public final class TerminalPinRow {

    public static final int COLS = 9;
    public static final int CELL = 18;

    private static final class Pin {

        private final ItemKey key;
        private final ItemStack icon;
        private boolean manual;
        private boolean running;
        private boolean queued;
        private boolean finished;
        private String state = "";
        private int step;
        private int steps;
        private long want;
        private long done;
        private long crafts;
        private long finishedAt;

        private Pin(ItemKey key) {
            this.key = key;
            this.icon = key.toStack(1);
        }

        private boolean order() {
            return running || queued || finished;
        }

        private float progress() {
            if (steps <= 0) {
                return 0.0F;
            }
            float part = crafts > 0L ? Math.min(1.0F, (float) done / crafts) : 0.0F;
            return Math.max(0.0F, Math.min(1.0F, (Math.max(0, step - 1) + part) / steps));
        }
    }

    /** A finished order stays this long, to take the items or to order them again. */
    static final long HOLD_MILLIS = 60000L;
    /** Orders of this network; they come and go by themselves. */
    private final List<Pin> orders = new ArrayList<Pin>();
    private final Set<ItemKey> announced = new HashSet<ItemKey>();
    private final Set<ItemKey> dismissed = new HashSet<ItemKey>();
    private String lastReport = " ";
    private final TerminalItemCodec.ItemNameResolver names;

    public TerminalPinRow() {
        this(TerminalItemCodec.REGISTRY);
    }

    TerminalPinRow(TerminalItemCodec.ItemNameResolver names) {
        this.names = names;
    }

    /** Reads the overview of the orders. Returns true when the row has to be made anew. */
    public boolean orders(String report, long now) {
        boolean changed = false;
        for (Iterator<Pin> all = orders.iterator(); all.hasNext();) {
            Pin pin = all.next();
            if (pin.finished && now - pin.finishedAt >= HOLD_MILLIS) {
                all.remove();
                changed = true;
            }
        }
        if (report == null || report.equals(lastReport)) {
            return changed;
        }
        lastReport = report;
        List<Pin> ended = new ArrayList<Pin>();
        for (Pin pin : orders) {
            if (pin.finished) {
                ended.add(pin);
            }
        }
        List<Pin> running = new ArrayList<Pin>();
        List<Pin> waiting = new ArrayList<Pin>();
        Set<ItemKey> named = new HashSet<ItemKey>();
        Pin current = null;
        for (String line : report.split("\n")) {
            String[] part = line.split("\\|", -1);
            boolean job = "job".equals(part[0]) && part.length >= 6;
            boolean queue = "q".equals(part[0]) && part.length >= 3;
            if (job || queue) {
                current = null;
                ItemKey key = itemKey(part[1]);
                if (key == null) {
                    continue;
                }
                named.add(key);
                announced.remove(key);
                remove(ended, key);
                if (dismissed.contains(key) || find(running, key) != null || find(waiting, key) != null) {
                    continue;
                }
                Pin pin = new Pin(key);
                pin.want = number(part[2]);
                pin.running = job;
                pin.queued = queue;
                pin.state = job ? part[5] : "queued";
                if (job) {
                    pin.step = (int) number(part[3]);
                    pin.steps = (int) number(part[4]);
                    current = pin;
                }
                (job ? running : waiting).add(pin);
            } else if ("step".equals(part[0]) && part.length >= 6 && current != null) {
                current.crafts = number(part[3]);
                current.done = number(part[4]);
            } else if ("end".equals(part[0]) && part.length >= 4) {
                ItemKey key = itemKey(part[1]);
                if (key == null) {
                    continue;
                }
                named.add(key);
                if (find(running, key) != null || find(waiting, key) != null) {
                    // Ordered again: the earlier order of the same item does not stand beside the new one.
                    continue;
                }
                boolean good = "1".equals(part[3]);
                if (!good) {
                    remove(ended, key);
                    announced.add(key);
                } else if (announced.add(key) && !dismissed.contains(key)) {
                    remove(ended, key);
                    Pin pin = new Pin(key);
                    pin.finished = true;
                    pin.state = "done";
                    pin.want = number(part[2]);
                    pin.finishedAt = now;
                    ended.add(pin);
                }
            }
        }
        dismissed.retainAll(named);
        orders.clear();
        orders.addAll(running);
        orders.addAll(waiting);
        orders.addAll(ended);
        return true;
    }

    private ItemKey itemKey(String encoded) {
        try {
            return TerminalItemCodec.decodeKey(encoded, names);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static long number(String text) {
        try {
            return Long.parseLong(text.trim());
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    private static Pin find(List<Pin> list, ItemKey key) {
        for (Pin pin : list) {
            if (pin.key.equals(key)) {
                return pin;
            }
        }
        return null;
    }

    private static void remove(List<Pin> list, ItemKey key) {
        Pin pin = find(list, key);
        if (pin != null) {
            list.remove(pin);
        }
    }

    /** Takes the order of an item out of the row until it is ordered again. */
    public void dismiss(ItemKey key) {
        if (find(orders, key) != null) {
            dismissed.add(key);
            remove(orders, key);
        }
    }

    public boolean isOrder(int index) {
        return index >= 0 && index < view.size()
            && view.get(index)
                .order();
    }

    /** The amount ordered last, to order as much again; 0 for a pin without an order. */
    public long ordered(int index) {
        return isOrder(index) ? view.get(index).want : 0L;
    }

    /** What the row shows is not shown a second time in the list below. */
    public Set<ItemKey> keys() {
        Set<ItemKey> keys = new HashSet<ItemKey>();
        for (Pin pin : view) {
            keys.add(pin.key);
        }
        return keys;
    }

    /** What is said about an order, below the name of the item. */
    public List<String> orderLines(int index) {
        List<String> lines = new ArrayList<String>();
        if (!isOrder(index)) {
            return lines;
        }
        Pin pin = view.get(index);
        if (pin.running) {
            String reason = I18n.format("scc.msg.job.reason." + (pin.state.isEmpty() ? "start" : pin.state));
            lines.add(EnumChatFormatting.GRAY + I18n.format("scc.gui.pin.job", pin.step, pin.steps, reason));
            if (pin.crafts > 0L) {
                lines.add(EnumChatFormatting.AQUA + I18n.format("scc.gui.pin.runs", pin.done, pin.crafts));
            }
            lines.add(
                EnumChatFormatting.DARK_GRAY + I18n.format("scc.gui.pin.percent", (int) (pin.progress() * 100.0F)));
        } else if (pin.queued) {
            lines.add(EnumChatFormatting.GRAY + I18n.format("scc.gui.pin.queued"));
        } else {
            lines.add(EnumChatFormatting.GREEN + I18n.format("scc.gui.pin.finished"));
        }
        lines.add(EnumChatFormatting.DARK_GRAY + I18n.format("scc.gui.pin.ordered", ClientLanguage.grouped(pin.want)));
        return lines;
    }

    private final List<Pin> view = new ArrayList<Pin>();
    private int columns = COLS;

    public void update(TerminalPins pins, int columns) {
        update(pins, columns, null);
    }

    /** Updates the row, hiding pins whose item is not stored and hidden by NEI. */
    public void update(TerminalPins pins, int columns, Map<ItemKey, Long> stock) {
        this.columns = Math.max(1, columns);
        List<ItemKey> keys;
        if (pins == null) {
            keys = Collections.emptyList();
        } else if (stock == null) {
            keys = pins.view(this.columns);
        } else {
            keys = TerminalPins.lastColumns(NeiHidden.filterPins(pins.decoded(), stock), this.columns);
        }
        view.clear();
        for (Pin pin : orders) {
            pin.manual = false;
            if (view.size() < this.columns) {
                view.add(pin);
            }
        }
        List<Pin> alone = new ArrayList<Pin>();
        for (ItemKey key : keys) {
            Pin order = key == null ? null : find(view, key);
            if (order != null) {
                order.manual = true;
            } else if (key != null) {
                Pin pin = new Pin(key);
                pin.manual = true;
                alone.add(pin);
            }
        }
        int room = Math.max(0, this.columns - view.size());
        view.addAll(alone.subList(Math.max(0, alone.size() - room), alone.size()));
    }

    public int columns() {
        return columns;
    }

    public boolean isEmpty() {
        return view.isEmpty();
    }

    public int size() {
        return view.size();
    }

    public ItemKey keyAt(int index) {
        return index >= 0 && index < view.size() ? view.get(index).key : null;
    }

    public ItemStack iconAt(int index) {
        return index >= 0 && index < view.size() ? view.get(index).icon : null;
    }

    /** 0 is shown too, as requested for the pinned row; single stacks stay unlabelled. */
    public static String countText(long count) {
        return count == 0L || count > 1L ? TerminalNumbers.shortNumber(count) : "";
    }

    public static boolean overSlot(double mouseX, double mouseY, int rowX, int rowY, int index) {
        int slotX = rowX + index * CELL;
        return mouseX >= slotX && mouseX < slotX + CELL && mouseY >= rowY && mouseY < rowY + CELL;
    }

    public int indexAt(double mouseX, double mouseY, int rowX, int rowY) {
        for (int i = 0; i < view.size(); i++) {
            if (overSlot(mouseX, mouseY, rowX, rowY, i)) {
                return i;
            }
        }
        return -1;
    }

    /** Dark slot row and bottom line drawn behind the pinned icons. */
    public void renderBackground(int x, int y) {
        if (view.isEmpty()) {
            return;
        }
        for (int i = 0; i < columns; i++) {
            SccGui.slot(x + i * CELL, y);
        }
        SccGui.rect(x, y + CELL - 1, x + columns * CELL, y + CELL, SccGui.WELL_HI);
    }

    /** Draws the icons inside the GUI item lighting pass (zLevel and depth set by the caller). */
    public void renderItems(FontRenderer font, RenderItem itemRender, TextureManager textureManager, int x, int y) {
        for (int i = 0; i < view.size(); i++) {
            itemRender.renderItemAndEffectIntoGUI(font, textureManager, view.get(i).icon, x + i * CELL + 1, y + 1);
        }
    }

    /** Dimming, hover veil, accent line and counts, drawn over the icons with depth test off. */
    public void renderOverlay(FontRenderer font, int x, int y, Map<ItemKey, Long> stock, double mouseX, double mouseY) {
        for (int i = 0; i < view.size(); i++) {
            Pin pin = view.get(i);
            final int slotX = x + i * CELL;
            final int slotY = y;
            final long count = stock == null ? 0L : stock.getOrDefault(pin.key, Long.valueOf(0L));
            final boolean hover = overSlot(mouseX, mouseY, x, y, i);
            SccGui.aboveItem(() -> {
                if (count <= 0L && !pin.order()) {
                    SccGui.rect(
                        slotX + 1,
                        slotY + 1,
                        slotX + CELL - 1,
                        slotY + CELL - 1,
                        SccGui.argb(SccGui.SLOT_BG & 0xFFFFFF, 0.55F));
                }
                if (hover) {
                    SccGui.rect(slotX + 1, slotY + 1, slotX + CELL - 1, slotY + CELL - 1, SccGui.ITEM_VEIL);
                }
                int colour = pin.order() ? JobStrip.colorOf(pin.state) : SccGui.ACCENT;
                SccGui.rect(slotX + 1, slotY + 1, slotX + CELL - 1, slotY + 2, colour);
                if (pin.manual && pin.order()) {
                    SccGui.rect(slotX + 1, slotY + 1, slotX + 5, slotY + 2, SccGui.ACCENT);
                }
                if (pin.running) {
                    SccGui.rect(slotX + 1, slotY + 15, slotX + CELL - 1, slotY + CELL - 1, 0xFF000000);
                    SccGui.rect(
                        slotX + 1,
                        slotY + 15,
                        slotX + 1 + (int) (16.0F * pin.progress()),
                        slotY + CELL - 1,
                        colour);
                } else if (pin.finished) {
                    SccGui.rect(slotX + 1, slotY + 15, slotX + CELL - 1, slotY + 16, SccGui.GOOD);
                }
            });
            ItemWear.draw(pin.icon, slotX + 1, slotY + 1);
            SccGui.count(font, slotX, slotY, countText(count), true);
        }
    }
}
