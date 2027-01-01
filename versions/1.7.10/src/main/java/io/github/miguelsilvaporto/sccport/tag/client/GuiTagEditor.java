package io.github.miguelsilvaporto.sccport.tag.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.item.Item;
import net.minecraft.util.StatCollector;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.tag.FoundItems;
import io.github.miguelsilvaporto.sccport.tag.NetworkTag;
import io.github.miguelsilvaporto.sccport.tag.NetworkTags;
import io.github.miguelsilvaporto.sccport.tag.TagActionMessage;
import io.github.miguelsilvaporto.sccport.tag.TagEntry;
import io.github.miguelsilvaporto.sccport.tag.TagNetwork;
import io.github.miguelsilvaporto.sccport.tag.TagRule;
import io.github.miguelsilvaporto.sccport.tag.TagViewMessage;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGuiScale;
import io.github.miguelsilvaporto.sccport.terminal.client.SizedScreen;

/** Network tag editor (own port addition). */
@SideOnly(Side.CLIENT)
public final class GuiTagEditor extends SizedScreen {

    private static final int W = 420;
    private static final int H = 240;
    private static final int HEADER_H = 16;
    private static final int LIST_X = 8;
    private static final int LIST_Y = 30;
    private static final int LIST_W = 180;
    private static final int ROW_H = 14;
    private static final int ROWS = 10;
    private static final int BTN_H = 14;
    private static final int ENTRY_Y = 144;
    private static final int ENTRY_H = 10;
    private static final int ENTRY_ROWS = 6;
    private static final long NAME_STEP_NANOS = 8_000_000L;

    private final int cx;
    private final int cy;
    private final int cz;
    private int left;
    private int top;

    private final List<NetworkTag> tags = new ArrayList<NetworkTag>();
    private int selected = -1;
    private int scroll;
    private int dragFrom = -1;
    private boolean dragging;

    private GuiTextField nameField;
    private GuiTextField amountField;
    private GuiTextField entryField;
    /** The names of all items in the language of this player; read bit by bit while the window is open. */
    private FoundItems.Names names;
    private int entryScroll;
    private final List<SccButton> buttons = new ArrayList<SccButton>();
    private boolean layoutDone;
    private boolean refreshSent;
    private List<String> tipLines = Collections.emptyList();
    private String status = "";
    /** The version on the server once all that was sent has arrived. */
    private int baseVersion;
    private boolean loaded;

    public GuiTagEditor(int x, int y, int z) {
        this.cx = x;
        this.cy = y;
        this.cz = z;
    }

    public static void open(int x, int y, int z) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null) {
            mc.displayGuiScreen(new GuiTagEditor(x, y, z));
        }
    }

    public static void receive(TagViewMessage message) {
        if (message == null) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || !(mc.currentScreen instanceof GuiTagEditor)) {
            return;
        }
        GuiTagEditor screen = (GuiTagEditor) mc.currentScreen;
        if (screen.cx == message.x() && screen.cy == message.y() && screen.cz == message.z()) {
            int version = message.tags()
                .getVersion();
            if (message.refused()) {
                screen.apply(message.tags());
                screen.status = tr("scc.gui.tags.refused");
            } else if (!screen.loaded || version > screen.baseVersion) {
                // Any other version is the answer to a change of this window, which shows it already.
                screen.apply(message.tags());
            }
        }
    }

    private void apply(NetworkTags networkTags) {
        loaded = true;
        tags.clear();
        if (networkTags != null) {
            for (NetworkTag tag : networkTags.getTags()) {
                if (tag != null) {
                    tags.add(tag.copy());
                }
            }
        }
        if (selected >= tags.size()) {
            selected = tags.isEmpty() ? -1 : tags.size() - 1;
        }
        baseVersion = networkTags == null ? 0 : networkTags.getVersion();
        clampScroll();
        syncFieldsFromSelected();
        rebuildButtons();
        status = "";
    }

    @Override
    public int[] windowBounds() {
        return new int[] { left, top, W, H };
    }

    @Override
    public int wantedGuiScale() {
        return SccGuiScale.wanted(chosenGuiScale(), W, H);
    }

    @Override
    public void initGui() {
        int wanted = wantedGuiScale();
        if (wanted > 0 && SccGuiScale.apply(wanted)) {
            return;
        }
        super.initGui();
        left = (width - W) / 2;
        top = (height - H) / 2;
        int editX = left + LIST_X + LIST_W + 10;
        int editW = left + W - 8 - editX;
        nameField = new GuiTextField(fontRendererObj, editX, top + 34, editW, 12);
        nameField.setMaxStringLength(64);
        amountField = new GuiTextField(fontRendererObj, editX + 70, top + 66, 40, 12);
        amountField.setMaxStringLength(6);
        entryField = new GuiTextField(fontRendererObj, editX, top + 126, editW - 58, 12);
        entryField.setMaxStringLength(256);
        if (names == null) {
            names = new FoundItems.Names(Item.itemRegistry);
        }
        layoutDone = true;
        syncFieldsFromSelected();
        rebuildButtons();
        if (!refreshSent) {
            refreshSent = true;
            TagNetwork.sendAction(TagActionMessage.refresh(cx, cy, cz));
        }
    }

    private void rebuildButtons() {
        buttons.clear();
        int editX = left + LIST_X + LIST_W + 10;
        int editW = left + W - 8 - editX;
        int y = top + 82;
        buttons.add(new SccButton(tr("scc.gui.tags.rule"), new Runnable() {

            @Override
            public void run() {
                cycleRule();
            }
        }).bounds(editX, y, editW, BTN_H)
            .icon("cycle")
            .tipLines(Collections.singletonList(tr("scc.gui.tags.rule.tip"))));
        buttons.add(new SccButton(tr("scc.gui.tags.add"), new Runnable() {

            @Override
            public void run() {
                addTag();
            }
        }).bounds(left + 8, top + LIST_Y + ROWS * ROW_H + 4, 54, BTN_H)
            .icon("add"));
        buttons.add(new SccButton(tr("scc.gui.tags.remove"), new Runnable() {

            @Override
            public void run() {
                removeSelected();
            }
        }).bounds(left + 64, top + LIST_Y + ROWS * ROW_H + 4, 62, BTN_H)
            .icon("close"));
        buttons.add(new SccButton(tr("scc.gui.tags.default"), new Runnable() {

            @Override
            public void run() {
                replaceAll(NetworkTags.defaultSet(new java.util.function.Function<String, String>() {

                    @Override
                    public String apply(String key) {
                        return tr(key);
                    }
                }), "scc.gui.tags.default.sent");
            }
        }).bounds(left + 128, top + LIST_Y + ROWS * ROW_H + 4, 60, BTN_H)
            .icon("cycle")
            .tipLines(Collections.singletonList(tr("scc.gui.tags.default.tip"))));

        buttons.add(new SccButton(tr("scc.gui.tags.entry.add"), new Runnable() {

            @Override
            public void run() {
                addEntryFromField();
            }
        }).bounds(editX + editW - 54, top + 125, 54, BTN_H)
            .icon("add"));
        buttons.add(new SccButton(tr("scc.gui.tags.save"), new Runnable() {

            @Override
            public void run() {
                saveAll();
            }
        }).bounds(left + W - 220, top + H - 18, 56, BTN_H)
            .icon("save"));
        buttons.add(new SccButton(tr("scc.gui.tags.export"), new Runnable() {

            @Override
            public void run() {
                exportText();
            }
        }).bounds(left + W - 162, top + H - 18, 58, BTN_H)
            .icon("copy"));
        buttons.add(new SccButton(tr("scc.gui.tags.import"), new Runnable() {

            @Override
            public void run() {
                importText();
            }
        }).bounds(left + W - 102, top + H - 18, 58, BTN_H)
            .icon("paste"));
        buttons.add(new SccButton(tr("scc.gui.report.close"), new Runnable() {

            @Override
            public void run() {
                mc.displayGuiScreen(null);
            }
        }).bounds(left + W - 42, top + H - 18, 34, BTN_H)
            .icon("close"));
    }

    private void addTag() {
        if (tags.size() >= NetworkTags.MAX_TAGS) {
            status = tr("scc.gui.tags.full");
            return;
        }
        NetworkTag tag = new NetworkTag(tr("scc.gui.tags.new"), null, 0x7AA7D9, TagRule.NONE);
        tags.add(tag);
        selected = tags.size() - 1;
        clampScroll();
        syncFieldsFromSelected();
        saveAll();
    }

    private void removeSelected() {
        NetworkTag tag = selectedTag();
        if (tag == null) {
            return;
        }
        tags.remove(selected);
        if (selected >= tags.size()) {
            selected = tags.size() - 1;
        }
        clampScroll();
        syncFieldsFromSelected();
        saveAll();
    }

    private void cycleRule() {
        NetworkTag tag = selectedTag();
        if (tag == null) {
            return;
        }
        TagRule current = tag.getRule();
        TagRule.Kind[] kinds = TagRule.Kind.values();
        int next = (current.getKind()
            .ordinal() + 1) % kinds.length;
        TagRule.Kind kind = kinds[next];
        int amount = current.getAmount();
        if (kind == TagRule.Kind.KEEP_TOOL_PERCENT && amount <= 0) amount = 10;
        if (kind == TagRule.Kind.KEEP_TOOL_USES && amount <= 0) amount = 10;
        if (kind == TagRule.Kind.KEEP_ITEMS && amount <= 0) amount = 1;
        tag.setRule(new TagRule(kind, amount));
        syncFieldsFromSelected();
    }

    private void addEntryFromField() {
        NetworkTag tag = selectedTag();
        if (tag == null || entryField == null) {
            return;
        }
        String text = entryField.getText();
        if (text == null || text.trim()
            .isEmpty()) {
            return;
        }
        if (tag.getEntries()
            .size() >= NetworkTags.MAX_ENTRIES_PER_TAG) {
            status = tr("scc.gui.tags.entries.full");
            return;
        }
        TagEntry entry = TagEntry.fromText(text.trim());
        if (entry == null) {
            status = tr("scc.gui.tags.entry.bad");
            return;
        }
        entry = withFoundItems(entry);
        tag.addEntry(entry);
        entryField.setText("");
        saveAll();
        if (entry.getType() == TagEntry.Type.SEARCH) {
            int found = entry.getFound()
                .size();
            status = found == 0 ? StatCollector.translateToLocalFormatted("scc.gui.tags.found.none", entry.getValue())
                : StatCollector.translateToLocalFormatted(
                    found >= FoundItems.MAX ? "scc.gui.tags.found.many" : "scc.gui.tags.found",
                    found,
                    entry.getValue());
        }
    }

    private void saveAll() {
        applyEditorToSelected();
        NetworkTags out = new NetworkTags();
        for (int i = 0; i < tags.size(); i++) {
            out.add(
                tags.get(i)
                    .copy());
        }
        send(out);
    }

    private void send(NetworkTags out) {
        if (TagNetwork.sendAction(TagActionMessage.setAll(cx, cy, cz, out, baseVersion))) {
            baseVersion++;
            status = tr("scc.gui.tags.saved");
        } else {
            status = tr("scc.gui.tags.toolong");
        }
    }

    /** Takes over a whole list; the searched words are looked up in the language of this player. */
    private void replaceAll(NetworkTags all, String done) {
        NetworkTags out = new NetworkTags();
        for (NetworkTag tag : all.getTags()) {
            NetworkTag copy = tag.copy();
            List<TagEntry> entries = new ArrayList<TagEntry>();
            for (TagEntry entry : tag.getEntries()) {
                entries.add(withFoundItems(entry));
            }
            copy.setEntries(entries);
            out.add(copy);
        }
        send(out);
        tags.clear();
        for (NetworkTag tag : out.getTags()) {
            tags.add(tag.copy());
        }
        selected = tags.isEmpty() ? -1 : 0;
        entryScroll = 0;
        clampScroll();
        syncFieldsFromSelected();
        status = tr(done);
    }

    private TagEntry withFoundItems(TagEntry entry) {
        if (entry.getType() != TagEntry.Type.SEARCH) {
            return entry;
        }
        names.step(Long.MAX_VALUE);
        return TagEntry.search(entry.isInclude(), entry.getValue(), names.find(entry.getValue()));
    }

    private void exportText() {
        applyEditorToSelected();
        NetworkTags out = new NetworkTags();
        for (int i = 0; i < tags.size(); i++) {
            out.add(
                tags.get(i)
                    .copy());
        }
        setClipboardString(out.toExportText());
        status = tr("scc.gui.tags.exported");
    }

    private void importText() {
        NetworkTags read = NetworkTags.fromImportText(getClipboardString());
        if (read.size() == 0) {
            status = tr("scc.gui.tags.import.empty");
            return;
        }
        replaceAll(read, "scc.gui.tags.import.sent");
    }

    private void applyEditorToSelected() {
        NetworkTag tag = selectedTag();
        if (tag == null) {
            return;
        }
        if (nameField != null) {
            String name = nameField.getText();
            if (name != null) {
                name = name.trim();
                if (name.length() > 64) name = name.substring(0, 64);
                tag.setName(name);
            }
        }
        TagRule.Kind kind = tag.getRule()
            .getKind();
        int amount = tag.getRule()
            .getAmount();
        if (amountField != null && kind.hasAmount()) {
            try {
                amount = Integer.parseInt(
                    amountField.getText()
                        .trim());
            } catch (RuntimeException ignored) {
                amount = tag.getRule()
                    .getAmount();
            }
            if (amount < 0) amount = 0;
            if (kind == TagRule.Kind.KEEP_TOOL_PERCENT && amount > 100) amount = 100;
            if (amount > 1000000) amount = 1000000;
        }
        tag.setRule(new TagRule(kind, amount));
    }

    private void syncFieldsFromSelected() {
        NetworkTag tag = selectedTag();
        if (nameField != null) {
            nameField.setText(tag == null ? "" : tag.getName());
        }
        if (amountField != null) {
            amountField.setText(
                tag == null ? "0"
                    : String.valueOf(
                        tag.getRule()
                            .getAmount()));
        }
    }

    private NetworkTag selectedTag() {
        return selected >= 0 && selected < tags.size() ? tags.get(selected) : null;
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (nameField != null) nameField.updateCursorCounter();
        if (amountField != null) amountField.updateCursorCounter();
        if (entryField != null) entryField.updateCursorCounter();
        names.step(NAME_STEP_NANOS);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        if (!layoutDone) {
            return;
        }
        tipLines = Collections.emptyList();
        SccGui.panel(left, top, W, H, SccGui.BG);
        SccGui.header(left, top, W, HEADER_H);
        fontRendererObj.drawStringWithShadow(tr("scc.gui.tags.title"), left + 8, top + 4, SccGui.ACCENT);

        drawList(mouseX, mouseY);
        drawEditor(mouseX, mouseY);

        SccButton.renderAll(buttons, fontRendererObj, mouseX, mouseY);
        List<String> buttonTip = SccButton.tooltipAt(buttons, mouseX, mouseY);
        if (buttonTip != null && !buttonTip.isEmpty()) {
            tipLines = buttonTip;
        }
        if (status != null && !status.isEmpty()) {
            fontRendererObj.drawStringWithShadow(
                fontRendererObj.trimStringToWidth(status, W - 16),
                left + 8,
                top + H - 32,
                SccGui.ACCENT);
        }
        if (!tipLines.isEmpty()) {
            SccGui.tooltip(fontRendererObj, tipLines, mouseX, mouseY, width, height);
        }
    }

    private void drawList(int mouseX, int mouseY) {
        fontRendererObj.drawStringWithShadow(tr("scc.gui.tags.list"), left + LIST_X, top + LIST_Y - 10, SccGui.MUTED);
        SccGui.inset(left + LIST_X, top + LIST_Y, LIST_W, ROWS * ROW_H);
        for (int row = 0; row < ROWS; row++) {
            int index = scroll + row;
            int y = top + LIST_Y + row * ROW_H;
            if (index >= tags.size()) {
                break;
            }
            NetworkTag tag = tags.get(index);
            boolean sel = index == selected;
            if (sel) {
                SccGui.rect(left + LIST_X + 1, y + 1, left + LIST_X + LIST_W - 1, y + ROW_H - 1, SccGui.ROW_ALT);
            }
            if (dragging && dragFrom == index) {
                SccGui.rect(left + LIST_X + 1, y + 1, left + LIST_X + LIST_W - 1, y + ROW_H - 1, SccGui.ROW_HOVER);
            }
            // handle
            fontRendererObj.drawString("=", left + LIST_X + 3, y + 3, SccGui.MUTED);
            fontRendererObj.drawString("=", left + LIST_X + 3, y + 6, SccGui.MUTED);
            // name
            String name = tag.getName() == null || tag.getName()
                .isEmpty() ? tr("scc.gui.tags.unnamed") : tag.getName();
            String rule = shortRule(tag.getRule());
            int rw = fontRendererObj.getStringWidth(rule);
            int nameW = LIST_W - 40 - rw - 18;
            String shown = fontRendererObj.trimStringToWidth(name, nameW);
            fontRendererObj.drawStringWithShadow(shown, left + LIST_X + 14, y + 3, sel ? SccGui.ACCENT : SccGui.TEXT);
            // rule label
            fontRendererObj.drawString(rule, left + LIST_X + LIST_W - 40 - rw, y + 3, SccGui.MUTED);
            // up/down
            boolean upHover = over(mouseX, mouseY, left + LIST_X + LIST_W - 34, y + 1, 14, 12);
            boolean downHover = over(mouseX, mouseY, left + LIST_X + LIST_W - 18, y + 1, 14, 12);
            fontRendererObj
                .drawStringWithShadow("^", left + LIST_X + LIST_W - 30, y + 3, upHover ? SccGui.ACCENT : SccGui.MUTED);
            fontRendererObj.drawStringWithShadow(
                "v",
                left + LIST_X + LIST_W - 14,
                y + 3,
                downHover ? SccGui.ACCENT : SccGui.MUTED);

            if (over(mouseX, mouseY, left + LIST_X + 2, y + 1, 10, 12)) {
                tipLines = Collections.singletonList(tr("scc.gui.tags.drag.tip"));
            } else if (upHover) {
                tipLines = Collections.singletonList(tr("scc.gui.tags.up"));
            } else if (downHover) {
                tipLines = Collections.singletonList(tr("scc.gui.tags.down"));
            } else if (over(mouseX, mouseY, left + LIST_X + 14, y + 1, nameW, 12)) {
                tipLines = Collections.singletonList(name);
            }
        }
        SccGui.verticalScrollbar(left + LIST_X + LIST_W - 2, top + LIST_Y, ROWS * ROW_H, tags.size(), 1, ROWS, scroll);
        if (dragging && dragFrom >= 0 && dragFrom < tags.size()) {
            String name = tags.get(dragFrom)
                .getName();
            fontRendererObj.drawStringWithShadow(name == null ? "" : name, mouseX + 6, mouseY - 4, SccGui.ACCENT);
        }
    }

    private void drawEditor(int mouseX, int mouseY) {
        int editX = left + LIST_X + LIST_W + 10;
        int editW = left + W - 8 - editX;
        NetworkTag tag = selectedTag();
        if (tag == null) {
            fontRendererObj.drawStringWithShadow(tr("scc.gui.tags.editor"), editX, top + 24, SccGui.MUTED);
            fontRendererObj.drawSplitString(tr("scc.gui.tags.none"), editX, top + 40, editW, SccGui.MUTED);
            return;
        }

        fontRendererObj.drawString(tr("scc.gui.tags.name"), editX, top + 23, SccGui.MUTED);
        drawField(nameField, editX, top + 34, editW, 12);

        fontRendererObj.drawString(tr("scc.gui.tags.rule.label"), editX, top + 52, SccGui.MUTED);
        fontRendererObj.drawStringWithShadow(ruleLabel(tag.getRule()), editX, top + 68, SccGui.TEXT);
        if (tag.getRule()
            .getKind()
            .hasAmount()) {
            fontRendererObj.drawString(tr("scc.gui.tags.amount"), editX + 70, top + 52, SccGui.MUTED);
            drawField(amountField, editX + 70, top + 66, 40, 12);
            if (tag.getRule()
                .getKind() == TagRule.Kind.KEEP_TOOL_PERCENT) {
                fontRendererObj.drawString("%", editX + 114, top + 68, SccGui.MUTED);
            }
        }

        fontRendererObj.drawString(tr("scc.gui.tags.entries"), editX, top + 100, SccGui.MUTED);
        fontRendererObj.drawString(tr("scc.gui.tags.entry.hint"), editX, top + 112, SccGui.MUTED);
        drawField(entryField, editX, top + 126, editW - 58, 12);

        List<TagEntry> entries = tag.getEntries();
        entryScroll = Math.max(0, Math.min(entryScroll, entries.size() - ENTRY_ROWS));
        for (int i = 0; i < ENTRY_ROWS && entryScroll + i < entries.size(); i++) {
            TagEntry entry = entries.get(entryScroll + i);
            String line = entryText(entry);
            int y = top + ENTRY_Y + i * ENTRY_H;
            String shown = fontRendererObj.trimStringToWidth(line, editW - 20);
            fontRendererObj.drawString(shown, editX, y, entry.isInclude() ? SccGui.TEXT : SccGui.WARN);
            boolean remove = over(mouseX, mouseY, editX + editW - 16, y - 1, 10, ENTRY_H);
            fontRendererObj.drawString("x", editX + editW - 14, y, remove ? SccGui.BAD : SccGui.MUTED);
            if (remove) {
                tipLines = Collections.singletonList(tr("scc.gui.tags.entry.remove"));
            } else if (over(mouseX, mouseY, editX, y - 1, editW - 20, ENTRY_H)) {
                tipLines = Collections.singletonList(line);
            }
        }
        SccGui.verticalScrollbar(
            editX + editW - 3,
            top + ENTRY_Y,
            ENTRY_ROWS * ENTRY_H,
            entries.size(),
            1,
            ENTRY_ROWS,
            entryScroll);
    }

    private static String entryText(TagEntry entry) {
        String what;
        switch (entry.getType()) {
            case ITEM:
                what = entry.getItem()
                    .getDisplayName();
                break;
            case MOD:
                what = "mod: " + entry.getValue();
                break;
            case OREDICT:
                what = "ore: " + entry.getValue();
                break;
            default:
                what = "\"" + entry.getValue()
                    + "\" ("
                    + entry.getFound()
                        .size()
                    + ")";
                break;
        }
        return (entry.isInclude() ? "+ " : "- ") + what;
    }

    private void drawField(GuiTextField field, int x, int y, int w, int h) {
        if (field == null) {
            return;
        }
        field.xPosition = x;
        field.yPosition = y;
        field.width = w;
        field.height = h;
        SccGui.inset(x, y, w, h);
        String text = field.getText();
        if (text == null) text = "";
        String shown = text;
        int maxW = w - 6;
        while (fontRendererObj.getStringWidth(shown) > maxW && shown.length() > 0) {
            shown = shown.substring(1);
        }
        fontRendererObj.drawString(shown, x + 3, y + 2, SccGui.TEXT);
        if (field.isFocused() && (Minecraft.getSystemTime() / 500L) % 2L == 0L) {
            int cxp = x + 3 + fontRendererObj.getStringWidth(shown);
            SccGui.rect(cxp, y + 2, cxp + 1, y + h - 2, SccGui.ACCENT);
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (!layoutDone) {
            return;
        }
        if (SccButton.clicked(buttons, mouseX, mouseY)) {
            return;
        }
        if (handleListClick(mouseX, mouseY, mouseButton)) {
            return;
        }
        if (handleEntryRemoveClick(mouseX, mouseY)) {
            return;
        }
        focusField(mouseX, mouseY, mouseButton, nameField, amountField, entryField);
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    protected void mouseMovedOrUp(int mouseX, int mouseY, int state) {
        super.mouseMovedOrUp(mouseX, mouseY, state);
        if (state == 0 || state == 1) { // released
            if (dragging && dragFrom >= 0) {
                int target = rowAt(mouseY);
                if (target >= 0 && target != dragFrom && target < tags.size()) {
                    NetworkTag moved = tags.remove(dragFrom);
                    tags.add(target, moved);
                    selected = target;
                    saveAll();
                }
                dragging = false;
                dragFrom = -1;
            }
        }
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        super.mouseClickMove(mouseX, mouseY, clickedMouseButton, timeSinceLastClick);
        if (dragFrom >= 0 && !dragging) {
            dragging = true;
        }
    }

    private boolean handleListClick(int mouseX, int mouseY, int mouseButton) {
        int row = rowAt(mouseY);
        if (row < 0 || row >= tags.size()) {
            return false;
        }
        if (mouseX < left + LIST_X || mouseX >= left + LIST_X + LIST_W) {
            return false;
        }
        int y = top + LIST_Y + (row - scroll) * ROW_H;
        // up
        if (over(mouseX, mouseY, left + LIST_X + LIST_W - 34, y + 1, 14, 12)) {
            moveTag(row, row - 1);
            return true;
        }
        // down
        if (over(mouseX, mouseY, left + LIST_X + LIST_W - 18, y + 1, 14, 12)) {
            moveTag(row, row + 1);
            return true;
        }
        // handle
        if (over(mouseX, mouseY, left + LIST_X + 2, y + 1, 10, 12)) {
            dragFrom = row;
            dragging = false;
            select(row);
            return true;
        }
        // row select
        select(row);
        return true;
    }

    private void moveTag(int from, int to) {
        if (from < 0 || from >= tags.size() || to < 0 || to >= tags.size() || from == to) {
            return;
        }
        NetworkTag tag = tags.remove(from);
        tags.add(to, tag);
        selected = to;
        syncFieldsFromSelected();
        saveAll();
    }

    private void select(int index) {
        if (index < 0 || index >= tags.size()) {
            return;
        }
        applyEditorToSelected();
        selected = index;
        entryScroll = 0;
        syncFieldsFromSelected();
        rebuildButtons();
    }

    private boolean handleEntryRemoveClick(int mouseX, int mouseY) {
        NetworkTag tag = selectedTag();
        if (tag == null) {
            return false;
        }
        int editX = left + LIST_X + LIST_W + 10;
        int editW = left + W - 8 - editX;
        List<TagEntry> entries = tag.getEntries();
        for (int i = 0; i < ENTRY_ROWS && entryScroll + i < entries.size(); i++) {
            if (over(mouseX, mouseY, editX + editW - 16, top + ENTRY_Y + i * ENTRY_H - 1, 10, ENTRY_H)) {
                List<TagEntry> copy = new ArrayList<TagEntry>(entries);
                copy.remove(entryScroll + i);
                tag.setEntries(copy);
                saveAll();
                return true;
            }
        }
        return false;
    }

    private void focusField(int mouseX, int mouseY, int mouseButton, GuiTextField... fields) {
        for (GuiTextField field : fields) {
            if (field == null) continue;
            boolean over = mouseX >= field.xPosition && mouseX < field.xPosition + field.width
                && mouseY >= field.yPosition
                && mouseY < field.yPosition + field.height;
            field.mouseClicked(mouseX, mouseY, mouseButton);
            if (over) {
                // focus this one, unfocus others
                for (GuiTextField other : fields) {
                    if (other != null && other != field) other.setFocused(false);
                }
                field.setFocused(true);
                return;
            }
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            super.keyTyped(typedChar, keyCode);
            return;
        }
        if (nameField != null && nameField.isFocused()) {
            if (nameField.textboxKeyTyped(typedChar, keyCode)) {
                return;
            }
        }
        if (amountField != null && amountField.isFocused()) {
            if (Character.isDigit(typedChar) || keyCode == Keyboard.KEY_BACK
                || keyCode == Keyboard.KEY_DELETE
                || keyCode == Keyboard.KEY_LEFT
                || keyCode == Keyboard.KEY_RIGHT
                || keyCode == Keyboard.KEY_HOME
                || keyCode == Keyboard.KEY_END) {
                if (amountField.textboxKeyTyped(typedChar, keyCode)) {
                    return;
                }
            } else {
                return;
            }
        }
        if (entryField != null && entryField.isFocused()) {
            if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
                addEntryFromField();
                return;
            }
            if (entryField.textboxKeyTyped(typedChar, keyCode)) {
                return;
            }
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            int step = wheel > 0 ? -1 : 1;
            if (Mouse.getEventX() * width / mc.displayWidth > left + LIST_X + LIST_W) {
                entryScroll = Math.max(0, entryScroll + step);
            } else {
                scroll += step;
                clampScroll();
            }
        }
    }

    private int rowAt(int mouseY) {
        int rel = mouseY - (top + LIST_Y);
        if (rel < 0) {
            return -1;
        }
        int row = rel / ROW_H;
        if (row < 0 || row >= ROWS) {
            return -1;
        }
        int index = scroll + row;
        return index >= 0 && index < tags.size() ? index : -1;
    }

    private void clampScroll() {
        int max = Math.max(0, tags.size() - ROWS);
        if (scroll > max) scroll = max;
        if (scroll < 0) scroll = 0;
    }

    private static boolean over(int mouseX, int mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    private static String shortRule(TagRule rule) {
        if (rule == null) return "-";
        switch (rule.getKind()) {
            case NONE:
                return "-";
            case ALLOW:
                return tr("scc.tag.rule.allow");
            case NEVER:
                return tr("scc.tag.rule.never");
            case KEEP_ITEMS:
                return ">" + rule.getAmount();
            case KEEP_TOOL_USES:
                return ">" + rule.getAmount() + "u";
            case KEEP_TOOL_PERCENT:
                return rule.getAmount() + "%";
            default:
                return "-";
        }
    }

    private static String ruleLabel(TagRule rule) {
        if (rule == null) return tr("scc.gui.tags.rule.none");
        switch (rule.getKind()) {
            case NONE:
                return tr("scc.gui.tags.rule.none");
            case ALLOW:
                return tr("scc.gui.tags.rule.allow");
            case NEVER:
                return tr("scc.gui.tags.rule.never");
            case KEEP_ITEMS:
                return tr("scc.gui.tags.rule.keep_items");
            case KEEP_TOOL_USES:
                return tr("scc.gui.tags.rule.keep_uses");
            case KEEP_TOOL_PERCENT:
                return tr("scc.gui.tags.rule.keep_percent");
            default:
                return tr("scc.gui.tags.rule.none");
        }
    }

    private static String tr(String key) {
        return StatCollector.translateToLocal(key);
    }
}
