package io.github.miguelsilvaporto.sccport.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import io.github.miguelsilvaporto.sccport.ContainerConnector;
import io.github.miguelsilvaporto.sccport.ModNetwork;
import io.github.miguelsilvaporto.sccport.block.ConnectorLookup;
import io.github.miguelsilvaporto.sccport.storage.ConnectorRef;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.storage.ItemFilter;

/**
 * Storage Connector window in the look of the original (SccGui colours, frames, buttons and side
 * rail). Shows the supported settings only: flow, store/take priority, whitelist/blacklist, 27
 * filter slots with exclude and ore dictionary entries, filter-hides and the pattern box. The
 * original's fluid lock, void mode, drain and energy warning are intentionally not present.
 * Adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), StorageConnectorScreen.
 */
public class GuiConnector extends GuiContainer {

    private static final int IMAGE_W = 176;
    private static final int IMAGE_H = 270;
    private static final int SLOT_X = 8;
    private static final int SLOTS_Y = 126;
    private static final int SLOTS = 27;
    private static final int COLS = 9;
    private static final int ROWS = 3;
    private static final int PRIORITY_X = 122;
    private static final int PRIORITY_Y = 66;
    private static final int RAIL_W = 22;

    private final World world;
    private final int blockX;
    private final int blockY;
    private final int blockZ;
    private final int encodedSide;
    private final List<SccButton> buttons = new ArrayList<SccButton>();
    private GuiTextField pattern;
    private SccButton flowButton;
    private SccButton listButton;
    private SccButton hideButton;

    public GuiConnector(InventoryPlayer inventory, World world, int x, int y, int z, int encodedSide) {
        super(new ContainerConnector(inventory, world, x, y, z, encodedSide));
        this.world = world;
        this.blockX = x;
        this.blockY = y;
        this.blockZ = z;
        this.encodedSide = encodedSide;
        this.xSize = IMAGE_W;
        this.ySize = IMAGE_H;
    }

    private ConnectorRef connector() {
        if (mc == null || mc.theWorld == null) {
            return null;
        }
        return ConnectorLookup.find(mc.theWorld, blockX, blockY, blockZ, encodedSide);
    }

    @Override
    public void initGui() {
        super.initGui();
        buttons.clear();
        int railLeft = guiLeft - 2 - RAIL_W;
        flowButton = new SccButton("flow", () -> cycleFlow()).bounds(railLeft + 3, guiTop + 3, 16, 16);
        listButton = new SccButton("list", () -> toggleBlacklist()).bounds(railLeft + 3, guiTop + 21, 16, 16);
        hideButton = new SccButton("hide", () -> toggleFilterReads()).bounds(railLeft + 3, guiTop + 39, 16, 16);
        buttons.add(flowButton);
        buttons.add(listButton);
        buttons.add(hideButton);

        buttons.add(new SccButton("prio_minus", () -> changePriority(-step())).bounds(PRIORITY_X, PRIORITY_Y, 14, 14));
        buttons
            .add(new SccButton("prio_plus", () -> changePriority(step())).bounds(PRIORITY_X + 16, PRIORITY_Y, 14, 14));
        buttons.add(new SccButton("prio_zero", () -> resetPriority()).bounds(PRIORITY_X + 32, PRIORITY_Y, 14, 14));
        buttons.add(
            new SccButton("take_minus", () -> changeTakePriority(-step())).bounds(PRIORITY_X, PRIORITY_Y + 16, 14, 14));
        buttons.add(
            new SccButton("take_plus", () -> changeTakePriority(step()))
                .bounds(PRIORITY_X + 16, PRIORITY_Y + 16, 14, 14));
        buttons.add(
            new SccButton("take_same", () -> clearTakePriority()).bounds(PRIORITY_X + 32, PRIORITY_Y + 16, 14, 14));

        flowButton.bounds(railLeft + 3, guiTop + 3, 16, 16);
        listButton.bounds(railLeft + 3, guiTop + 21, 16, 16);
        hideButton.bounds(railLeft + 3, guiTop + 39, 16, 16);
        for (SccButton button : buttons) {
            if (button.role.startsWith("prio_") || button.role.startsWith("take_")) {
                button.x += guiLeft;
                button.y += guiTop;
            }
        }
        pattern = new GuiTextField(fontRendererObj, guiLeft + 44, guiTop + 112, 124, 12);
        pattern.setMaxStringLength(200);
        pattern.setText("");
    }

    private static int step() {
        return isShiftKeyDown() ? 10 : 1;
    }

    private void cycleFlow() {
        ConnectorRef ref = connector();
        if (ref == null) {
            return;
        }
        ref.state()
            .cycleFlow();
        ModNetwork.sendAction(
            blockX,
            blockY,
            blockZ,
            encodedSide,
            ModNetwork.ACTION_SET_FLOW,
            0,
            ref.state()
                .flow()
                .id());
    }

    private void toggleBlacklist() {
        ConnectorRef ref = connector();
        if (ref == null) {
            return;
        }
        boolean blacklist = !ref.state()
            .filter()
            .blacklist();
        ref.state()
            .filter()
            .setBlacklist(blacklist);
        ModNetwork
            .sendAction(blockX, blockY, blockZ, encodedSide, ModNetwork.ACTION_SET_BLACKLIST, blacklist ? 1 : 0, "");
    }

    private void toggleFilterReads() {
        ConnectorRef ref = connector();
        if (ref == null) {
            return;
        }
        boolean value = !ref.state()
            .filterReads();
        ref.state()
            .setFilterReads(value);
        ModNetwork
            .sendAction(blockX, blockY, blockZ, encodedSide, ModNetwork.ACTION_SET_FILTER_READS, value ? 1 : 0, "");
    }

    private void changePriority(int delta) {
        ConnectorRef ref = connector();
        if (ref == null) {
            return;
        }
        ref.state()
            .setPriority(
                ref.state()
                    .priority() + delta);
        ModNetwork.sendAction(blockX, blockY, blockZ, encodedSide, ModNetwork.ACTION_ADD_PRIORITY, delta, "");
    }

    private void resetPriority() {
        ConnectorRef ref = connector();
        if (ref == null) {
            return;
        }
        int delta = -ref.state()
            .priority();
        ref.state()
            .setPriority(0);
        ModNetwork.sendAction(blockX, blockY, blockZ, encodedSide, ModNetwork.ACTION_ADD_PRIORITY, delta, "");
    }

    private void changeTakePriority(int delta) {
        ConnectorRef ref = connector();
        if (ref == null) {
            return;
        }
        ref.state()
            .setExtractPriority(
                ref.state()
                    .extractPriority() + delta);
        ModNetwork.sendAction(blockX, blockY, blockZ, encodedSide, ModNetwork.ACTION_ADD_TAKE_PRIORITY, delta, "");
    }

    private void clearTakePriority() {
        ConnectorRef ref = connector();
        if (ref == null) {
            return;
        }
        ref.state()
            .clearExtractPriority();
        ModNetwork.sendAction(blockX, blockY, blockZ, encodedSide, ModNetwork.ACTION_CLEAR_TAKE_PRIORITY, 0, "");
    }

    private void setEntry(int slot, String entry) {
        ConnectorRef ref = connector();
        if (ref != null) {
            ref.state()
                .filter()
                .set(slot, entry);
        }
        ModNetwork.sendAction(
            blockX,
            blockY,
            blockZ,
            encodedSide,
            ModNetwork.ACTION_SET_FILTER,
            slot,
            entry == null ? "" : entry);
    }

    private void cycleTag(int slot, int direction) {
        ConnectorRef ref = connector();
        if (ref == null) {
            return;
        }
        String current = ref.state()
            .filter()
            .entry(slot);
        Item icon = ItemFilter.iconOf(current);
        if (current == null || icon == null) {
            return;
        }
        List<String> names = ItemFilter.tagsOf(icon);
        if (names.isEmpty()) {
            return;
        }
        String currentTag = ItemFilter.tagOf(current);
        int index = currentTag == null ? -1 : names.indexOf(currentTag);
        int next = index + direction;
        if (next < -1) {
            next = names.size() - 1;
        }
        if (next >= names.size()) {
            next = -1;
        }
        String itemEntry = ItemFilter.itemEntry(icon);
        String updated = next < 0 ? itemEntry : ItemFilter.tagEntry(names.get(next), icon);
        if (updated != null) {
            setEntry(slot, updated);
        }
    }

    private void addPattern() {
        if (pattern == null) {
            return;
        }
        String text = pattern.getText()
            .trim();
        if (text.isEmpty()) {
            return;
        }
        ConnectorRef ref = connector();
        int slot = ref == null ? -1
            : ref.state()
                .filter()
                .firstFree();
        if (slot < 0) {
            return;
        }
        String entry;
        if (text.startsWith("i:") || text.startsWith("t:") || text.startsWith("x:") || text.startsWith("!")) {
            entry = text;
        } else if (text.indexOf('*') < 0 && ItemFilter.itemOf(text) != null) {
            entry = ItemFilter.itemEntry(ItemFilter.itemOf(text));
        } else {
            entry = ItemFilter.tagEntry(text);
        }
        setEntry(slot, entry);
        pattern.setText("");
    }

    private int slotAt(int mouseX, int mouseY) {
        int relX = mouseX - (guiLeft + SLOT_X);
        int relY = mouseY - (guiTop + SLOTS_Y);
        if (relX < 0 || relX >= COLS * 18 || relY < 0 || relY >= ROWS * 18) {
            return -1;
        }
        return (relY / 18) * COLS + relX / 18;
    }

    private static String tr(String key) {
        return StatCollector.translateToLocal(key);
    }

    private String flowLabel(ConnectorState.Flow flow) {
        return tr("scc.gui.connector.flow." + flow.id());
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        int left = guiLeft;
        int top = guiTop;
        ConnectorRef ref = connector();
        ConnectorState state = ref == null ? null : ref.state();

        SccGui.panel(left, top, IMAGE_W, IMAGE_H, SccGui.BG);
        SccGui.header(left + 1, top + 1, IMAGE_W - 2, 14);
        SccGui.inset(left + 7, top + 18, IMAGE_W - 14, 44);
        SccGui.rect(left + 10, top + 23, left + 13, top + 57, SccGui.ACCENT);
        SccGui.slotGrid(left + SLOT_X, top + SLOTS_Y, COLS, ROWS);
        SccGui.slotsAround(left + 8, top + ContainerConnector.INV_Y, 9, 3);
        SccGui.slotsAround(left + 8, top + ContainerConnector.HOTBAR_Y, 9, 1);
        SccGui.textField(left + 44, top + 112, 124, 12, pattern != null && pattern.isFocused());

        int railH = 3 * 18 + 4;
        SccGui.rail(left - 2 - RAIL_W, top, RAIL_W, railH);

        flowButton.glyph = "flow_both";
        listButton.glyph = "list";
        hideButton.glyph = "hidden";
        if (state != null) {
            flowButton.glyph = state.flow() == ConnectorState.Flow.IMPORT ? "flow_in"
                : state.flow() == ConnectorState.Flow.EXPORT ? "flow_out" : "flow_both";
            listButton.selected = state.filter()
                .blacklist();
            hideButton.selected = state.filterReads();
        }
        setButtonLabel("prio_minus", "-1");
        setButtonLabel("prio_plus", "+1");
        setButtonLabel("prio_zero", "0");
        setButtonLabel("take_minus", "-1");
        setButtonLabel("take_plus", "+1");
        setButtonLabel("take_same", "=");
        for (SccButton button : buttons) {
            button.render(fontRendererObj, mouseX, mouseY);
        }

        if (state != null) {
            RenderHelper.enableGUIStandardItemLighting();
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            for (int i = 0; i < SLOTS; i++) {
                String entry = state.filter()
                    .entry(i);
                if (entry == null) {
                    continue;
                }
                Item icon = ItemFilter.iconOf(entry);
                if (icon == null) {
                    continue;
                }
                int x = left + SLOT_X + (i % COLS) * 18;
                int y = top + SLOTS_Y + (i / COLS) * 18;
                itemRender.renderItemAndEffectIntoGUI(
                    fontRendererObj,
                    mc.getTextureManager(),
                    new ItemStack(icon, 1, 0),
                    x + 1,
                    y + 1);
                String tag = ItemFilter.tagOf(entry);
                if (tag != null) {
                    SccGui.rect(x + 9, y + 9, x + 17, y + 17, SccGui.ITEM_SHADE);
                    fontRendererObj.drawString("#", x + 11, y + 10, SccGui.ACCENT);
                }
                if (ItemFilter.denied(entry)) {
                    SccGui.denyMark(x, y);
                }
            }
            RenderHelper.disableStandardItemLighting();
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }

        if (pattern != null) {
            String text = pattern.getText();
            int fieldX = left + 48;
            int fieldY = top + 115;
            if (text.isEmpty() && !pattern.isFocused()) {
                fontRendererObj.drawString(tr("scc.gui.connector.filter.pattern"), fieldX, fieldY, SccGui.HINT_TEXT);
            } else {
                String shown = text;
                while (fontRendererObj.getStringWidth(shown) > 116 && !shown.isEmpty()) {
                    shown = shown.substring(1);
                }
                if (pattern.isFocused() && System.currentTimeMillis() / 500L % 2L == 0L) {
                    shown = shown + "_";
                }
                fontRendererObj.drawString(shown, fieldX, fieldY, SccGui.LIGHT_TEXT);
            }
        }
    }

    private void setButtonLabel(String role, String label) {
        for (SccButton button : buttons) {
            if (role.equals(button.role)) {
                button.label = label;
            }
        }
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        ConnectorRef ref = connector();
        ConnectorState state = ref == null ? null : ref.state();
        fontRendererObj.drawString(tr("scc.gui.connector.title"), 8, 4, SccGui.ACCENT);

        if (state != null) {
            String flow = tr("scc.gui.connector.flow") + " " + flowLabel(state.flow());
            fontRendererObj.drawString(flow, 18, 37, SccGui.TEXT);

            int priority = state.priority();
            fontRendererObj.drawString(
                StatCollector.translateToLocalFormatted("scc.gui.connector.priority", Integer.valueOf(priority)),
                8,
                69,
                priority == 0 ? SccGui.MUTED : SccGui.ACCENT);
            boolean own = state.hasOwnExtractPriority();
            String take = own ? StatCollector
                .translateToLocalFormatted("scc.gui.connector.priority.out", Integer.valueOf(state.extractPriority()))
                : tr("scc.gui.connector.priority.out.same");
            fontRendererObj.drawString(take, 8, 85, own ? SccGui.ACCENT : SccGui.MUTED);
        }
        fontRendererObj.drawString(tr("scc.gui.connector.filter"), 8, 114, SccGui.TEXT);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        super.drawScreen(mouseX, mouseY, partialTicks);
        drawTooltips(mouseX, mouseY);
    }

    private void drawTooltips(int mouseX, int mouseY) {
        if (pattern != null && pattern.isFocused()) {
            return;
        }
        for (SccButton button : buttons) {
            if (button.isOver(mouseX, mouseY)) {
                showTooltip(buttonTooltip(button), mouseX, mouseY);
                return;
            }
        }
        int slot = slotAt(mouseX, mouseY);
        if (slot >= 0) {
            ConnectorRef ref = connector();
            String entry = ref == null ? null
                : ref.state()
                    .filter()
                    .entry(slot);
            List<String> lines = new ArrayList<String>();
            if (entry == null) {
                lines.add(tr("scc.gui.connector.filter.empty"));
                lines.add("\u00a77" + tr("scc.gui.connector.filter.empty.tip"));
            } else {
                String tag = ItemFilter.tagOf(entry);
                Item icon = ItemFilter.iconOf(entry);
                if (tag != null) {
                    lines.add("\u00a7b#" + tag);
                    if (icon != null) {
                        lines.add(
                            "\u00a77" + StatCollector.translateToLocalFormatted(
                                "scc.gui.connector.filter.example",
                                new ItemStack(icon).getDisplayName()));
                    }
                } else if (icon != null) {
                    lines.add(new ItemStack(icon).getDisplayName());
                }
                if (icon != null) {
                    lines.add("\u00a77" + tr("scc.gui.connector.filter.scroll"));
                }
                if (ItemFilter.denied(entry)) {
                    lines.add("\u00a7c" + tr("scc.gui.connector.filter.deny"));
                }
                lines.add("\u00a77" + tr("scc.gui.connector.filter.deny.tip"));
                lines.add("\u00a77" + tr("scc.gui.connector.filter.clear"));
            }
            showTooltip(lines, mouseX, mouseY);
            return;
        }
        if (pattern != null && isOverPattern(mouseX, mouseY)
            && pattern.getText()
                .isEmpty()) {
            showTooltip(
                java.util.Collections.singletonList("\u00a77" + tr("scc.gui.connector.filter.pattern.tip")),
                mouseX,
                mouseY);
        }
    }

    private List<String> buttonTooltip(SccButton button) {
        ConnectorRef ref = connector();
        ConnectorState state = ref == null ? null : ref.state();
        List<String> lines = new ArrayList<String>();
        String role = button.role;
        if ("flow".equals(role)) {
            lines.add("\u00a7f" + tr("scc.gui.connector.flow.title"));
            if (state != null) {
                lines.add("\u00a7b" + flowLabel(state.flow()));
            }
            lines.add("\u00a77" + tr("scc.gui.connector.flow.tip"));
        } else if ("list".equals(role)) {
            lines.add("\u00a7f" + tr("scc.gui.connector.filter"));
            if (state != null) {
                lines.add(
                    "\u00a7b" + tr(
                        state.filter()
                            .blacklist() ? "scc.gui.transfer.blacklist" : "scc.gui.transfer.whitelist"));
            }
            lines.add("\u00a77" + tr("scc.gui.connector.filter.list.tip"));
        } else if ("hide".equals(role)) {
            lines.add("\u00a7f" + tr("scc.gui.connector.hide"));
            if (state != null) {
                lines.add("\u00a7b" + tr(state.filterReads() ? "scc.gui.state.on" : "scc.gui.state.off"));
            }
            lines.add("\u00a77" + tr("scc.gui.connector.hide.tip"));
        } else if ("prio_minus".equals(role)) {
            lines.add("\u00a77" + tr("scc.gui.connector.priority.less"));
            lines.add("\u00a77" + tr("scc.gui.connector.priority.tip"));
        } else if ("prio_plus".equals(role)) {
            lines.add("\u00a77" + tr("scc.gui.connector.priority.more"));
            lines.add("\u00a77" + tr("scc.gui.connector.priority.tip"));
        } else if ("prio_zero".equals(role)) {
            lines.add("\u00a77" + tr("scc.gui.connector.priority.reset"));
            lines.add("\u00a77" + tr("scc.gui.connector.priority.tip"));
        } else if ("take_minus".equals(role)) {
            lines.add("\u00a77" + tr("scc.gui.connector.priority.less"));
            lines.add("\u00a77" + tr("scc.gui.connector.priority.out.tip"));
        } else if ("take_plus".equals(role)) {
            lines.add("\u00a77" + tr("scc.gui.connector.priority.more"));
            lines.add("\u00a77" + tr("scc.gui.connector.priority.out.tip"));
        } else if ("take_same".equals(role)) {
            lines.add("\u00a77" + tr("scc.gui.connector.priority.same"));
            lines.add("\u00a77" + tr("scc.gui.connector.priority.same.tip"));
        }
        return lines;
    }

    private void showTooltip(List<String> lines, int mouseX, int mouseY) {
        if (lines == null || lines.isEmpty()) {
            return;
        }
        List<String> wrapped = new ArrayList<String>();
        for (String line : lines) {
            if (line == null || line.isEmpty()) {
                wrapped.add("");
                continue;
            }
            List<String> split = fontRendererObj.listFormattedStringToWidth(line, 190);
            if (split.isEmpty()) {
                wrapped.add("");
            } else {
                wrapped.addAll(split);
            }
        }
        drawHoveringText(wrapped, mouseX, mouseY, fontRendererObj);
    }

    private boolean isOverPattern(int mouseX, int mouseY) {
        return mouseX >= guiLeft + 44 && mouseX < guiLeft + 168 && mouseY >= guiTop + 112 && mouseY < guiTop + 124;
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        for (SccButton button : buttons) {
            if (button.click(mouseX, mouseY)) {
                return;
            }
        }
        if (pattern != null) {
            if (isOverPattern(mouseX, mouseY)) {
                pattern.mouseClicked(mouseX, mouseY, mouseButton);
                return;
            }
            if (pattern.isFocused()) {
                pattern.setFocused(false);
            }
        }
        int slot = slotAt(mouseX, mouseY);
        if (slot >= 0) {
            if (mouseButton == 1) {
                setEntry(slot, null);
                return;
            }
            if (mouseButton == 0) {
                ConnectorRef ref = connector();
                String current = ref == null ? null
                    : ref.state()
                        .filter()
                        .entry(slot);
                if (isShiftKeyDown() && current != null) {
                    setEntry(slot, ItemFilter.flip(current));
                    return;
                }
                ItemStack carried = mc.thePlayer.inventory.getItemStack();
                if (carried != null && carried.stackSize > 0 && carried.getItem() != null) {
                    String entry = ItemFilter.itemEntry(carried.getItem());
                    if (entry != null) {
                        setEntry(slot, entry);
                    }
                }
            }
            return;
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (pattern != null && pattern.isFocused()) {
            if (keyCode == 28 || keyCode == 156) {
                addPattern();
                return;
            }
            if (keyCode == 1) {
                pattern.setFocused(false);
                return;
            }
            if (pattern.textboxKeyTyped(typedChar, keyCode)) {
                return;
            }
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public void handleMouseInput() {
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            int mouseX = Mouse.getEventX() * width / mc.displayWidth;
            int mouseY = height - Mouse.getEventY() * height / mc.displayHeight - 1;
            int slot = slotAt(mouseX, mouseY);
            if (slot >= 0) {
                cycleTag(slot, wheel > 0 ? 1 : -1);
                return;
            }
        }
        super.handleMouseInput();
    }
}
