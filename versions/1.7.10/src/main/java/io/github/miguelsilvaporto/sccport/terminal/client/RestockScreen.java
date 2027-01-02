/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Keep-in-inventory window adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/RestockScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.entity.player.EntityPlayer;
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
import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.storage.ItemFilter;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.ContainerRestock;
import io.github.miguelsilvaporto.sccport.terminal.TerminalNumbers;
import io.github.miguelsilvaporto.sccport.wireless.RestockConfig;
import io.github.miguelsilvaporto.sccport.wireless.WirelessAccess;
import io.github.miguelsilvaporto.sccport.wireless.network.RestockMessage;
import io.github.miguelsilvaporto.sccport.wireless.network.WirelessNetwork;

/** Window for keeping items, fluids, energy and food stocked on the player. */
@SideOnly(Side.CLIENT)
public final class RestockScreen extends SccContainerScreen<ContainerRestock> {

    private static final int SLOT = 18;
    private static final int KEEP_Y = 34;
    private static final int MAGNET_Y = 56;
    private static final int MAGNET_ROW_Y = 72;
    private static final int FEED_Y = 94;
    private static final int FEED_ROW_Y = 106;
    private static final int PATTERN_X = 60;
    private static final int PATTERN_Y = 56;
    private static final int PICKER_COLS = 9;
    private static final int PICKER_ROWS = 6;

    private final EntityPlayer player;
    private final ItemKey[] keys = new ItemKey[RestockConfig.SLOTS];
    private final int[] want = new int[RestockConfig.SLOTS];
    private boolean fluids;
    private boolean energy;
    private boolean magnet;
    private boolean magnetBlack;
    private final String[] magnetFilter = new String[RestockConfig.SLOTS];
    private boolean feed;
    private boolean feedBlack;
    private int feedMode;
    private boolean feedCook;
    private boolean feedBad;
    private final String[] feedFilter = new String[RestockConfig.SLOTS];
    private GuiTextField pattern;
    private String patternText = "";
    private boolean picking;
    private int pickTarget;
    private GuiTextField pickSearch;
    private List<ItemStack> pickItems = Collections.emptyList();
    private int pickScroll;

    public RestockScreen(ContainerRestock container, EntityPlayer player) {
        super(container);
        this.player = player;
        this.xSize = ContainerRestock.WIDTH;
        this.ySize = ContainerRestock.HEIGHT;
        this.titleLabelX = 8;
        this.titleLabelY = 4;
        ItemStack terminal = WirelessAccess.findAny(player);
        RestockConfig config = terminal == null ? RestockConfig.EMPTY : RestockConfig.of(terminal);
        int index = 0;
        for (RestockConfig.Entry entry : config.items()) {
            if (index >= RestockConfig.SLOTS) {
                break;
            }
            keys[index] = entry.key();
            want[index] = entry.want();
            index++;
        }
        fluids = config.fluids();
        energy = config.energy();
        magnet = config.magnet();
        magnetBlack = config.magnetBlacklist();
        for (int i = 0; i < config.magnetFilter()
            .size() && i < magnetFilter.length; i++) {
            magnetFilter[i] = config.magnetFilter()
                .get(i);
        }
        feed = config.feed();
        feedBlack = config.feedBlacklist();
        feedMode = config.feedMode();
        feedCook = config.feedCook();
        feedBad = config.feedBad();
        for (int i = 0; i < config.feedFilter()
            .size() && i < feedFilter.length; i++) {
            feedFilter[i] = config.feedFilter()
                .get(i);
        }
    }

    @Override
    protected boolean hasRail() {
        return true;
    }

    @Override
    protected String windowTitle() {
        return StatCollector.translateToLocal("scc.gui.restock.title");
    }

    @Override
    public void initGui() {
        super.initGui();
        buildButtons();
        String text = pattern == null ? patternText : pattern.getText();
        pattern = new GuiTextField(fontRendererObj, guiLeft + PATTERN_X + 1, guiTop + PATTERN_Y + 2, xSize - 70, 10);
        pattern.setMaxStringLength(200);
        pattern.setText(text == null ? "" : text);
        if (picking) {
            pickSearch = new GuiTextField(fontRendererObj, guiLeft + 40, guiTop + 22, xSize - 80, 12);
            pickSearch.setMaxStringLength(80);
            pickSearch.setFocused(true);
        }
    }

    private void buildButtons() {
        clearRail();
        SccButton fluidButton = new SccButton("", new Runnable() {

            @Override
            public void run() {
                fluids = !fluids;
                buildButtons();
                send();
            }
        });
        fluidButton.icon("bucket", fluids)
            .selected(fluids)
            .tipLines(toggleTip("scc.gui.restock.fluids", "scc.gui.restock.fluids.tip", fluids));
        rail(fluidButton);
        SccButton energyButton = new SccButton("", new Runnable() {

            @Override
            public void run() {
                energy = !energy;
                buildButtons();
                send();
            }
        });
        energyButton.icon("battery", energy)
            .selected(energy)
            .tipLines(toggleTip("scc.gui.restock.energy", "scc.gui.restock.energy.tip", energy));
        rail(energyButton);
        SccButton magnetButton = new SccButton("", new Runnable() {

            @Override
            public void run() {
                magnet = !magnet;
                buildButtons();
                send();
            }
        });
        magnetButton.icon("magnet", magnet)
            .selected(magnet)
            .tipLines(toggleTip("scc.gui.restock.magnet", "scc.gui.restock.magnet.tip", magnet));
        rail(magnetButton);
        SccButton magnetBlackButton = new SccButton("", new Runnable() {

            @Override
            public void run() {
                magnetBlack = !magnetBlack;
                buildButtons();
                send();
            }
        });
        magnetBlackButton.icon(magnetBlack ? "list_black" : "list_white")
            .selected(magnetBlack)
            .tipLines(
                describe(
                    tr("scc.gui.restock.magnet"),
                    magnetBlack ? tr("scc.gui.restock.blacklist") : tr("scc.gui.restock.whitelist"),
                    tr("scc.gui.restock.magnet.list.tip")));
        rail(magnetBlackButton);
        SccButton feedButton = new SccButton("", new Runnable() {

            @Override
            public void run() {
                feed = !feed;
                buildButtons();
                send();
            }
        });
        feedButton.icon("food", feed)
            .selected(feed)
            .tipLines(toggleTip("scc.gui.restock.feed", "scc.gui.restock.feed.tip", feed));
        rail(feedButton);
        SccButton feedBlackButton = new SccButton("", new Runnable() {

            @Override
            public void run() {
                feedBlack = !feedBlack;
                buildButtons();
                send();
            }
        });
        feedBlackButton.icon(feedBlack ? "list_black" : "list_white")
            .selected(feedBlack)
            .tipLines(
                describe(
                    tr("scc.gui.restock.feed"),
                    feedBlack ? tr("scc.gui.restock.blacklist") : tr("scc.gui.restock.whitelist"),
                    tr("scc.gui.restock.feed.list.tip")));
        rail(feedBlackButton);
        SccButton feedModeButton = new SccButton("", new Runnable() {

            @Override
            public void run() {
                feedMode = (feedMode + 1) % RestockConfig.FEED_MODES.length;
                buildButtons();
                send();
            }
        });
        feedModeButton.icon(feedMode == 0 ? "equal" : (feedMode == 1 ? "heart" : "at_most"))
            .selected(feedMode != 0)
            .tipLines(
                describe(
                    tr("scc.gui.restock.feed.mode"),
                    tr("scc.gui.restock.feed.mode." + RestockConfig.FEED_MODES[feedMode]),
                    tr("scc.gui.restock.feed.mode.tip")));
        rail(feedModeButton);
        SccButton feedCookButton = new SccButton("", new Runnable() {

            @Override
            public void run() {
                feedCook = !feedCook;
                buildButtons();
                send();
            }
        });
        feedCookButton.icon("craft", feedCook)
            .selected(feedCook)
            .tipLines(toggleTip("scc.gui.restock.feed.cook", "scc.gui.restock.feed.cook.tip", feedCook));
        rail(feedCookButton);
        SccButton feedBadButton = new SccButton("", new Runnable() {

            @Override
            public void run() {
                feedBad = !feedBad;
                buildButtons();
                send();
            }
        });
        feedBadButton.icon("warning", feedBad)
            .selected(feedBad)
            .tipLines(toggleTip("scc.gui.restock.feed.bad", "scc.gui.restock.feed.bad.tip", feedBad));
        rail(feedBadButton);
    }

    private List<String> toggleTip(String titleKey, String tipKey, boolean on) {
        return describe(tr(titleKey), tr(on ? "scc.settings.on" : "scc.settings.off"), tr(tipKey));
    }

    private static List<String> describe(String title, String state, String help) {
        List<String> lines = new ArrayList<String>(3);
        lines.add(EnumChatFormatting.WHITE + title);
        lines.add(EnumChatFormatting.AQUA + state);
        lines.add(EnumChatFormatting.GRAY + help);
        return lines;
    }

    private static String tr(String key) {
        return StatCollector.translateToLocal(key);
    }

    private int slotX(int index) {
        return guiLeft + 8 + index * SLOT;
    }

    private int keepSlotAt(double mouseX, double mouseY) {
        if (mouseY < guiTop + KEEP_Y || mouseY >= guiTop + KEEP_Y + 16) {
            return -1;
        }
        for (int i = 0; i < 9; i++) {
            if (mouseX >= slotX(i) && mouseX < slotX(i) + 16) {
                return i;
            }
        }
        return -1;
    }

    private int rowSlotAt(double mouseX, double mouseY, int rowY) {
        if (mouseY < guiTop + rowY || mouseY >= guiTop + rowY + 16) {
            return -1;
        }
        for (int i = 0; i < 9; i++) {
            if (mouseX >= slotX(i) && mouseX < slotX(i) + 16) {
                return i;
            }
        }
        return -1;
    }

    private boolean overPattern(double mouseX, double mouseY) {
        return mouseX >= guiLeft + PATTERN_X && mouseX < guiLeft + xSize - 8
            && mouseY >= guiTop + PATTERN_Y
            && mouseY < guiTop + PATTERN_Y + 12;
    }

    private void send() {
        if (player == null) {
            return;
        }
        List<RestockConfig.Entry> entries = new ArrayList<RestockConfig.Entry>(9);
        for (int i = 0; i < 9; i++) {
            if (keys[i] != null && want[i] > 0) {
                entries.add(new RestockConfig.Entry(keys[i], want[i]));
            }
        }
        List<String> magnetList = new ArrayList<String>(9);
        List<String> feedList = new ArrayList<String>(9);
        for (String value : magnetFilter) {
            if (value != null) {
                magnetList.add(value);
            }
        }
        for (String value : feedFilter) {
            if (value != null) {
                feedList.add(value);
            }
        }
        RestockConfig config = new RestockConfig(
            entries,
            fluids,
            energy,
            false,
            false,
            magnet,
            magnetBlack,
            magnetList,
            feed,
            feedBlack,
            feedList,
            feedMode).withFeedCook(feedCook)
                .withFeedBad(feedBad);
        String encoded = config.encode();
        ItemStack terminal = WirelessAccess.findAny(player);
        if (terminal != null) {
            config.saveTo(terminal);
            PlayerItems.changed(player);
        }
        WirelessNetwork.sendToServer(new RestockMessage(encoded), player);
    }

    @Override
    public void onGuiClosed() {
        send();
        super.onGuiClosed();
    }

    private static ItemKey keyOf(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return null;
        }
        if (stack.getMaxStackSize() == 1) {
            ItemStack plain = new ItemStack(stack.getItem(), 1, 0);
            return ItemKey.of(plain);
        }
        ItemStack single = stack.copy();
        single.stackSize = 1;
        return ItemKey.of(single);
    }

    private void setFilter(String[] row, int index, String value) {
        if (index < 0 || index >= row.length) {
            return;
        }
        row[index] = value == null || value.trim()
            .isEmpty() ? null : value;
        send();
    }

    private int firstFree(String[] row) {
        for (int i = 0; i < row.length; i++) {
            if (row[i] == null) {
                return i;
            }
        }
        return -1;
    }

    private void addPattern() {
        if (pattern == null) {
            return;
        }
        String raw = pattern.getText()
            .trim();
        if (raw.isEmpty()) {
            return;
        }
        String text = raw.startsWith("#") ? raw.substring(1) : raw;
        if (text.isEmpty()) {
            return;
        }
        int slot = firstFree(magnetFilter);
        if (slot < 0) {
            return;
        }
        Item item = raw.indexOf('#') < 0 && raw.indexOf('*') < 0 ? ItemFilter.itemOf(text) : null;
        String entry = item != null ? ItemFilter.itemEntry(item) : ItemFilter.tagEntry(text, null);
        if (entry != null) {
            setFilter(magnetFilter, slot, entry);
            pattern.setText("");
        }
    }

    private void cycleTag(String[] row, int slot, int direction) {
        if (slot < 0 || slot >= row.length) {
            return;
        }
        String entry = row[slot];
        Item icon = ItemFilter.iconOf(entry);
        if (entry == null || icon == null) {
            return;
        }
        List<String> tags = ItemFilter.tagsOf(icon);
        if (tags.isEmpty()) {
            return;
        }
        String current = ItemFilter.tagOf(entry);
        int index = current == null ? -1 : tags.indexOf(current);
        int next = index + direction;
        if (next < -1) {
            next = tags.size() - 1;
        }
        if (next >= tags.size()) {
            next = -1;
        }
        String value = next < 0 ? ItemFilter.itemEntry(icon) : ItemFilter.tagEntry(tags.get(next), icon);
        if (ItemFilter.denied(entry)) {
            value = ItemFilter.flip(value);
        }
        row[slot] = value;
        send();
    }

    private static int step() {
        return isCtrlKeyDown() ? 64 : (isShiftKeyDown() ? 8 : 1);
    }

    @Override
    protected void drawWindowBackground(float partialTicks, int mouseX, int mouseY) {
        SccGui.panel(guiLeft, guiTop, xSize, ySize, SccGui.BG);
        SccGui.header(guiLeft + 1, guiTop + 1, xSize - 2, 14);
        SccGui.slotsAround(guiLeft + 8, guiTop + ContainerRestock.INV_Y, 9, 3);
        SccGui.slotsAround(guiLeft + 8, guiTop + ContainerRestock.HOTBAR_Y, 9, 1);
        for (int i = 0; i < 9; i++) {
            SccGui.slot(slotX(i) - 1, guiTop + KEEP_Y - 1);
            SccGui.slot(slotX(i) - 1, guiTop + MAGNET_ROW_Y - 1);
            SccGui.slot(slotX(i) - 1, guiTop + FEED_ROW_Y - 1);
        }
        SccGui.inset(guiLeft + PATTERN_X, guiTop + PATTERN_Y, xSize - 68, 12);
    }

    @Override
    protected void drawWindowForeground(int mouseX, int mouseY) {
        drawTitle();
        SccGui.fittedText(fontRendererObj, tr("scc.gui.restock.hint"), 4, 20, xSize - 8, SccGui.MUTED);
        SccGui.clippedText(
            fontRendererObj,
            tr("scc.gui.restock.magnet.row"),
            8,
            MAGNET_Y + 2,
            48,
            magnet ? SccGui.TEXT : SccGui.MUTED);
        String text = pattern == null ? "" : pattern.getText();
        if (text.isEmpty() && pattern != null && !pattern.isFocused()) {
            SccGui.clippedText(
                fontRendererObj,
                tr("scc.gui.restock.pattern"),
                PATTERN_X + 2,
                PATTERN_Y + 2,
                xSize - 72,
                SccGui.HINT_TEXT);
        } else if (pattern != null) {
            SccGui.clippedText(
                fontRendererObj,
                text + (pattern.isFocused() && (System.currentTimeMillis() / 500L) % 2L == 0L ? "_" : ""),
                PATTERN_X + 2,
                PATTERN_Y + 2,
                xSize - 72,
                SccGui.TEXT);
        }
        SccGui.clippedText(
            fontRendererObj,
            tr("scc.gui.restock.feed.row"),
            8,
            FEED_Y + 2,
            48,
            feed ? SccGui.TEXT : SccGui.MUTED);
    }

    @Override
    protected void drawOverlay(int mouseX, int mouseY) {
        if (picking) {
            drawPicker(mouseX, mouseY);
            return;
        }
        ItemLight.gui();
        try {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            for (int i = 0; i < 9; i++) {
                if (keys[i] != null) {
                    drawStack(keys[i].toStack(1), slotX(i), guiTop + KEEP_Y);
                    if (want[i] > 0) {
                        SccGui.count(
                            fontRendererObj,
                            slotX(i),
                            guiTop + KEEP_Y - 1,
                            TerminalNumbers.shortNumber(want[i]),
                            true);
                    }
                }
            }
            drawFilterRow(magnetFilter, MAGNET_ROW_Y, magnet);
            drawFilterRow(feedFilter, FEED_ROW_Y, feed);
        } finally {
            RenderHelper.disableStandardItemLighting();
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
        if (drawRailTooltip(mouseX, mouseY)) {
            return;
        }
        if (overPattern(mouseX, mouseY) && pattern != null
            && pattern.getText()
                .isEmpty()) {
            drawTooltip(
                Collections.singletonList("\u00a77" + tr("scc.gui.connector.filter.pattern.tip")),
                mouseX,
                mouseY);
            return;
        }
        if (isCarrying()) {
            return;
        }
        int magnetSlot = rowSlotAt(mouseX, mouseY, MAGNET_ROW_Y);
        if (magnetSlot >= 0) {
            filterTooltip(magnetFilter[magnetSlot], "scc.gui.restock.magnet.empty", mouseX, mouseY);
            return;
        }
        int feedSlot = rowSlotAt(mouseX, mouseY, FEED_ROW_Y);
        if (feedSlot >= 0) {
            filterTooltip(feedFilter[feedSlot], "scc.gui.restock.feed.empty", mouseX, mouseY);
            return;
        }
        int keepSlot = keepSlotAt(mouseX, mouseY);
        if (keepSlot >= 0 && keys[keepSlot] != null) {
            List<String> lines = new ArrayList<String>(4);
            ItemStack display = keys[keepSlot].toStack(1);
            lines.add((display == null ? tr("scc.gui.restock.kinds") : display.getDisplayName()));
            lines.add(
                EnumChatFormatting.GRAY
                    + StatCollector.translateToLocalFormatted("scc.gui.restock.keep", SccGui.num(want[keepSlot])));
            lines.add(EnumChatFormatting.GRAY + tr("scc.gui.restock.wheel"));
            lines.add(EnumChatFormatting.DARK_GRAY + tr("scc.gui.restock.clear"));
            drawTooltip(lines, mouseX, mouseY);
        }
    }

    private void drawStack(ItemStack stack, int x, int y) {
        if (stack == null || stack.getItem() == null
            || itemRender == null
            || mc == null
            || mc.getTextureManager() == null) {
            return;
        }
        itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), stack, x, y);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private void drawFilterRow(String[] row, int rowY, boolean enabled) {
        for (int i = 0; i < 9; i++) {
            String entry = row[i];
            if (entry == null) {
                continue;
            }
            Item icon = ItemFilter.iconOf(entry);
            if (icon != null) {
                if (ItemFilter.tagOf(entry) != null || !enabled) {
                    GL11.glColor4f(1.0F, 1.0F, 1.0F, 0.75F);
                }
                drawStack(new ItemStack(icon, 1, 0), slotX(i), guiTop + rowY);
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            }
            if (ItemFilter.denied(entry)) {
                SccGui.rect(slotX(i), guiTop + rowY, slotX(i) + 16, guiTop + rowY + 1, SccGui.BAD);
                SccGui.rect(slotX(i), guiTop + rowY + 15, slotX(i) + 16, guiTop + rowY + 16, SccGui.BAD);
                SccGui.rect(slotX(i), guiTop + rowY, slotX(i) + 1, guiTop + rowY + 16, SccGui.BAD);
                SccGui.rect(slotX(i) + 15, guiTop + rowY, slotX(i) + 16, guiTop + rowY + 16, SccGui.BAD);
            }
            if (ItemFilter.tagOf(entry) != null) {
                SccGui.rect(slotX(i) + 9, guiTop + rowY + 9, slotX(i) + 17, guiTop + rowY + 17, SccGui.ITEM_SHADE);
                fontRendererObj.drawStringWithShadow("#", slotX(i) + 11, guiTop + rowY + 10, SccGui.ACCENT);
            }
        }
    }

    private void filterTooltip(String entry, String emptyKey, int mouseX, int mouseY) {
        List<String> lines = new ArrayList<String>(5);
        if (entry == null) {
            lines.add(EnumChatFormatting.WHITE + tr(emptyKey));
            lines.add(EnumChatFormatting.DARK_GRAY + tr("scc.gui.connector.filter.empty.tip"));
        } else {
            String tag = ItemFilter.tagOf(entry);
            Item icon = ItemFilter.iconOf(entry);
            ItemStack display = icon == null ? null : new ItemStack(icon, 1, 0);
            if (tag != null) {
                lines.add(EnumChatFormatting.AQUA + "#" + tag);
            } else if (display != null) {
                lines.add(EnumChatFormatting.WHITE + display.getDisplayName());
            }
            if (icon != null) {
                lines.add(EnumChatFormatting.DARK_GRAY + tr("scc.gui.connector.filter.scroll"));
            }
            if (ItemFilter.denied(entry)) {
                lines.add(EnumChatFormatting.RED + tr("scc.gui.connector.filter.deny"));
            }
            lines.add(EnumChatFormatting.DARK_GRAY + tr("scc.gui.connector.filter.deny.tip"));
            lines.add(EnumChatFormatting.DARK_GRAY + tr("scc.gui.connector.filter.clear"));
        }
        drawTooltip(lines, mouseX, mouseY);
    }

    private boolean isCarrying() {
        return mc != null && mc.thePlayer != null && mc.thePlayer.inventory.getItemStack() != null;
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (picking) {
            pickerClicked(mouseX, mouseY, mouseButton);
            return;
        }
        if (pattern != null) {
            if (overPattern(mouseX, mouseY)) {
                pattern.setFocused(true);
                return;
            }
            if (pattern.isFocused()) {
                pattern.setFocused(false);
            }
        }
        int magnetSlot = rowSlotAt(mouseX, mouseY, MAGNET_ROW_Y);
        if (magnetSlot >= 0) {
            clickFilter(magnetFilter, magnetSlot, mouseButton, 9);
            return;
        }
        int feedSlot = rowSlotAt(mouseX, mouseY, FEED_ROW_Y);
        if (feedSlot >= 0) {
            clickFilter(feedFilter, feedSlot, mouseButton, 18);
            return;
        }
        int keepSlot = keepSlotAt(mouseX, mouseY);
        if (keepSlot >= 0) {
            clickKeep(keepSlot, mouseButton);
            return;
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    private void clickKeep(int slot, int button) {
        if (button == 1) {
            keys[slot] = null;
            want[slot] = 0;
            send();
            return;
        }
        ItemStack carried = mc == null || mc.thePlayer == null ? null : mc.thePlayer.inventory.getItemStack();
        if (carried != null && carried.getItem() != null) {
            keys[slot] = keyOf(carried);
            if (want[slot] <= 0) {
                want[slot] = carried.getMaxStackSize();
            }
            send();
            return;
        }
        openPicker(slot);
    }

    private void clickFilter(String[] row, int slot, int button, int pickerBase) {
        if (button == 1) {
            setFilter(row, slot, null);
            return;
        }
        if (button == 0 && isShiftKeyDown() && row[slot] != null) {
            setFilter(row, slot, ItemFilter.flip(row[slot]));
            return;
        }
        ItemStack carried = mc == null || mc.thePlayer == null ? null : mc.thePlayer.inventory.getItemStack();
        if (carried != null && carried.getItem() != null) {
            setFilter(row, slot, ItemFilter.itemEntry(carried.getItem()));
            return;
        }
        openPicker(pickerBase + slot);
    }

    private void openPicker(int target) {
        picking = true;
        pickTarget = target;
        pickScroll = 0;
        pickSearch = new GuiTextField(fontRendererObj, guiLeft + 40, guiTop + 22, xSize - 80, 12);
        pickSearch.setMaxStringLength(80);
        pickSearch.setFocused(true);
        rebuildPickItems();
    }

    private void rebuildPickItems() {
        String query = pickSearch == null ? ""
            : pickSearch.getText()
                .trim()
                .toLowerCase(Locale.ROOT);
        List<ItemStack> found = new ArrayList<ItemStack>();
        try {
            for (Object object : Item.itemRegistry) {
                if (!(object instanceof Item)) {
                    continue;
                }
                Item item = (Item) object;
                if (item == null) {
                    continue;
                }
                ItemStack stack;
                try {
                    stack = new ItemStack(item, 1, 0);
                    if (!stack.getHasSubtypes() && query.length() > 0
                        && !stack.getDisplayName()
                            .toLowerCase(Locale.ROOT)
                            .contains(query)) {
                        continue;
                    }
                } catch (Throwable ignored) {
                    continue;
                }
                found.add(stack);
                if (found.size() >= 4000) {
                    break;
                }
            }
        } catch (Throwable ignored) {
            // Empty registry in a test JVM.
        }
        pickItems = found;
        int maxScroll = Math.max(0, (pickItems.size() + PICKER_COLS - 1) / PICKER_COLS - PICKER_ROWS);
        pickScroll = Math.max(0, Math.min(pickScroll, maxScroll));
    }

    private void drawPicker(int mouseX, int mouseY) {
        int panelW = Math.min(width - 16, 220);
        int panelH = Math.min(height - 16, 190);
        int left = (width - panelW) / 2;
        int top = (height - panelH) / 2;
        SccGui.panel(left, top, panelW, panelH, SccGui.BG);
        SccGui.header(left + 1, top + 1, panelW - 2, 14);
        SccGui.inset(left + 10, top + 20, panelW - 20, 13);
        String text = pickSearch == null ? "" : pickSearch.getText();
        SccGui.clippedText(fontRendererObj, text, left + 13, top + 23, panelW - 26, SccGui.TEXT);
        int gridX = left + 10;
        int gridY = top + 38;
        ItemLight.gui();
        try {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            int first = pickScroll * PICKER_COLS;
            for (int i = 0; i < PICKER_ROWS * PICKER_COLS && first + i < pickItems.size(); i++) {
                ItemStack stack = pickItems.get(first + i);
                int x = gridX + (i % PICKER_COLS) * 18;
                int y = gridY + (i / PICKER_COLS) * 18;
                SccGui.slot(x - 1, y - 1);
                drawStack(stack, x, y);
            }
        } finally {
            RenderHelper.disableStandardItemLighting();
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
        SccGui.clippedText(
            fontRendererObj,
            tr("scc.gui.restock.picker"),
            left + 10,
            top + panelH - 12,
            panelW - 20,
            SccGui.MUTED);
    }

    private int pickerAt(double mouseX, double mouseY) {
        int panelW = Math.min(width - 16, 220);
        int panelH = Math.min(height - 16, 190);
        int left = (width - panelW) / 2;
        int top = (height - panelH) / 2;
        int gridX = left + 10;
        int gridY = top + 38;
        if (mouseX < gridX || mouseX >= gridX + PICKER_COLS * 18
            || mouseY < gridY
            || mouseY >= gridY + PICKER_ROWS * 18) {
            return -1;
        }
        int column = (int) ((mouseX - gridX) / 18);
        int row = (int) ((mouseY - gridY) / 18);
        int index = pickScroll * PICKER_COLS + row * PICKER_COLS + column;
        return index >= 0 && index < pickItems.size() ? index : -1;
    }

    private void pickerClicked(int mouseX, int mouseY, int button) {
        int index = pickerAt(mouseX, mouseY);
        if (button == 1 || (index < 0 && mouseY < guiTop)) {
            picking = false;
            return;
        }
        if (index < 0) {
            return;
        }
        Item item = pickItems.get(index)
            .getItem();
        if (pickTarget < 9) {
            keys[pickTarget] = keyOf(new ItemStack(item, 1, 0));
            if (want[pickTarget] <= 0) {
                want[pickTarget] = Math.max(1, new ItemStack(item, 1, 0).getMaxStackSize());
            }
        } else if (pickTarget < 18) {
            setFilter(magnetFilter, pickTarget - 9, ItemFilter.itemEntry(item));
        } else {
            setFilter(feedFilter, pickTarget - 18, ItemFilter.itemEntry(item));
        }
        picking = false;
        if (pickTarget < 9) {
            send();
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (picking) {
            if (keyCode == Keyboard.KEY_ESCAPE) {
                picking = false;
                return;
            }
            if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
                pickerClicked(0, -1, 1);
                return;
            }
            if (pickSearch != null && pickSearch.textboxKeyTyped(typedChar, keyCode)) {
                rebuildPickItems();
            }
            return;
        }
        if (pattern != null && pattern.isFocused()) {
            if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
                addPattern();
                return;
            }
            if (keyCode == Keyboard.KEY_ESCAPE) {
                pattern.setFocused(false);
                return;
            }
            if (pattern.textboxKeyTyped(typedChar, keyCode)) {
                patternText = pattern.getText();
                return;
            }
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) {
            return;
        }
        if (picking) {
            int maxScroll = Math.max(0, (pickItems.size() + PICKER_COLS - 1) / PICKER_COLS - PICKER_ROWS);
            pickScroll = Math.max(0, Math.min(maxScroll, pickScroll + (wheel > 0 ? -1 : 1)));
            return;
        }
        if (mc == null || mc.displayWidth <= 0 || mc.displayHeight <= 0) {
            return;
        }
        int mx = Mouse.getEventX() * width / mc.displayWidth;
        int my = height - Mouse.getEventY() * height / mc.displayHeight - 1;
        int direction = wheel > 0 ? 1 : -1;
        int magnetSlot = rowSlotAt(mx, my, MAGNET_ROW_Y);
        if (magnetSlot >= 0) {
            cycleTag(magnetFilter, magnetSlot, direction);
            return;
        }
        int feedSlot = rowSlotAt(mx, my, FEED_ROW_Y);
        if (feedSlot >= 0) {
            cycleTag(feedFilter, feedSlot, direction);
            return;
        }
        int keepSlot = keepSlotAt(mx, my);
        if (keepSlot >= 0 && keys[keepSlot] != null) {
            int value = want[keepSlot] + direction * step();
            want[keepSlot] = Math.max(1, Math.min(RestockConfig.MAX_WANT, value));
            send();
        }
    }
}
