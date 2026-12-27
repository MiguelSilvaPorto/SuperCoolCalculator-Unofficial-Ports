package io.github.miguelsilvaporto.sccport.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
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
import io.github.miguelsilvaporto.sccport.storage.ConnectorStatus;
import io.github.miguelsilvaporto.sccport.storage.ItemFilter;

/**
 * Storage Connector window in the look of the original (SccGui colours, frames, buttons, side
 * rail and stage). Shows the supported settings only: flow, store/take priority, whitelist/
 * blacklist, 27 filter slots with exclude and ore dictionary entries, filter-hides and the
 * pattern box, plus the stage that shows how full the touched container is. The original's fluid
 * lock, void mode, drain and energy warning are intentionally not present. Adapted from Super
 * Cool Calculator 1.7.3 (MIT, XxRonaldxX), StorageConnectorScreen.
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
    private static final int STAGE_X = 7;
    private static final int STAGE_Y = 18;
    private static final int STAGE_W = IMAGE_W - 14;
    private static final int STAGE_H = 44;
    private static final int TEXT_X = STAGE_X + 70;
    private static final int TEXT_W = IMAGE_W - 7 - 6 - 70;
    private static final int STAGE_TEXT_Y = STAGE_Y + 6;
    private static final int STAGE_BAR_Y = STAGE_Y + 26;
    private static final int STAGE_FLOW_Y = STAGE_Y + STAGE_H - 10;
    private static final int STATUS_Y = 99;
    private static final int ITEM_RGB = 6277624;
    private static final int BLOCKED_RGB = 6122890;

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
    private final StageFill fill = new StageFill();

    public GuiConnector(InventoryPlayer inventory, World world, int x, int y, int z, int encodedSide) {
        super(new ContainerConnector(inventory, world, x, y, z, encodedSide));
        this.world = world;
        this.blockX = x;
        this.blockY = y;
        this.blockZ = z;
        this.encodedSide = encodedSide;
        this.xSize = IMAGE_W;
        this.ySize = IMAGE_H;
        ConnectorInfoClient.remove(world, x, y, z, encodedSide);
    }

    private ConnectorRef connector() {
        if (mc == null || mc.theWorld == null) {
            return null;
        }
        return ConnectorLookup.find(mc.theWorld, blockX, blockY, blockZ, encodedSide);
    }

    private ConnectorInfoClient.Info info() {
        return world == null ? null : ConnectorInfoClient.get(world, blockX, blockY, blockZ, encodedSide);
    }

    public int wantedGuiScale() {
        return SccGuiScale.wanted(0, IMAGE_W, IMAGE_H);
    }

    @Override
    public void initGui() {
        int wanted = wantedGuiScale();
        if (wanted > 0 && SccGuiScale.apply(wanted)) {
            return;
        }
        super.initGui();
        buttons.clear();
        int railLeft = guiLeft - 2 - RAIL_W;
        flowButton = new SccButton("flow", () -> cycleFlow()).bounds(railLeft + 3, guiTop + 3, 16, 16);
        listButton = new SccButton("list", () -> toggleBlacklist()).bounds(railLeft + 3, guiTop + 21, 16, 16);
        hideButton = new SccButton("hide", () -> toggleFilterReads()).bounds(railLeft + 3, guiTop + 39, 16, 16);
        buttons.add(flowButton);
        buttons.add(listButton);
        buttons.add(hideButton);

        int priorityX = guiLeft + PRIORITY_X;
        int priorityY = guiTop + PRIORITY_Y;
        buttons.add(
            new SccButton("prio_minus", () -> changePriority(-step())).icon("minus")
                .bounds(priorityX, priorityY, 14, 14));
        buttons.add(
            new SccButton("prio_plus", () -> changePriority(step())).icon("plus")
                .bounds(priorityX + 16, priorityY, 14, 14));
        buttons.add(
            new SccButton("prio_zero", () -> resetPriority()).icon("zero")
                .bounds(priorityX + 32, priorityY, 14, 14));
        buttons.add(
            new SccButton("take_minus", () -> changeTakePriority(-step())).icon("minus")
                .bounds(priorityX, priorityY + 16, 14, 14));
        buttons.add(
            new SccButton("take_plus", () -> changeTakePriority(step())).icon("plus")
                .bounds(priorityX + 16, priorityY + 16, 14, 14));
        buttons.add(
            new SccButton("take_same", () -> clearTakePriority()).icon("equal")
                .bounds(priorityX + 32, priorityY + 16, 14, 14));

        pattern = new GuiTextField(fontRendererObj, guiLeft + 44, guiTop + 112, 124, 12);
        pattern.setMaxStringLength(200);
        pattern.setText("");
    }

    @Override
    public void onGuiClosed() {
        super.onGuiClosed();
        SccGuiScale.restore();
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

    private static String tr(String key, Object... args) {
        return StatCollector.translateToLocalFormatted(key, args);
    }

    private String flowLabel(ConnectorState.Flow flow) {
        return tr("scc.gui.connector.flow." + flow.id());
    }

    private static String unit(long count) {
        return tr("scc.gui.connector.fill.items", SccGui.num(count));
    }

    private void renderStageGraphic(int left, int top, ConnectorState state, ConnectorInfoClient.Info info, long now) {
        int stageX = left + STAGE_X;
        int stageY = top + STAGE_Y;
        int frameRgb = SccGui.ACCENT & 0xffffff;
        long seed = (((long) blockX * 3129871L) ^ ((long) blockZ * 116129781L) ^ (long) blockY) * 31L + encodedSide;
        StarFx.stage(stageX, stageY, STAGE_W, STAGE_H, frameRgb, seed);

        fill.update(
            info == null ? null : info.reason(),
            info == null ? 0L : info.fillUsed(),
            info == null ? 0L : info.fillTotal(),
            now);
        boolean endless = fill.endless();
        float shownFill = fill.shownFill();
        boolean moved = fill.moved(now);
        float time = StarFx.time();
        int kind = ITEM_RGB;
        int centerX = stageX + 18;
        int vesselTop = stageY + 5;
        int vesselBottom = stageY + STAGE_H - 5;
        int spread = 7;
        StarFx.glow(centerX, (vesselTop + vesselBottom) / 2, 18, kind, moved ? 0.9F : 0.45F);
        int innerTop = vesselTop + 5;
        int innerBottom = vesselBottom - 5;
        int fillTop = innerBottom - Math.round((innerBottom - innerTop) * shownFill);
        for (int y = vesselTop; y < vesselBottom; y++) {
            int half = y < innerTop ? Math.round(spread * (y - vesselTop + 1) / 6.0F)
                : (y >= innerBottom ? Math.round(spread * (vesselBottom - y) / 6.0F) : spread);
            if (half <= 0) {
                continue;
            }
            SccGui.rect(centerX - half, y, centerX + half + 1, y + 1, StarFx.argb(12572912, 0.1F));
            if (y >= fillTop && y < innerBottom || y >= innerBottom && shownFill > 0.01F) {
                float ratio = (float) (y - fillTop) / Math.max(1, vesselBottom - fillTop);
                int color = StarFx.blend(0xFF000000 | kind, -16117728, 0.15F + 0.45F * ratio);
                SccGui.rect(centerX - half, y, centerX + half + 1, y + 1, color);
            }
            SccGui.rect(centerX - half, y, centerX - half + 1, y + 1, StarFx.argb(14546175, 0.55F));
            SccGui.rect(centerX + half, y, centerX + half + 1, y + 1, StarFx.argb(14546175, 0.35F));
        }
        if (shownFill > 0.01F && shownFill < 0.995F) {
            for (int dx = -spread + 1; dx < spread; dx++) {
                float wave = (float) Math.sin(time * 0.15F + dx * 0.9F);
                SccGui.rect(
                    centerX + dx,
                    fillTop,
                    centerX + dx + 1,
                    fillTop + 1,
                    StarFx.argb(16777215, 0.35F + 0.25F * wave));
            }
        }
        if (moved) {
            float progress = time * 0.05F % 1.0F;
            int starY = innerBottom - Math.round(progress * (innerBottom - innerTop));
            StarFx.star(
                centerX - 2 + Math.round((float) Math.sin(time * 0.2F) * 2.0F),
                starY,
                2,
                StarFx.argb(16777215, 0.9F));
        }
        SccGui.rect(centerX - 2, vesselTop + 2, centerX - 1, vesselBottom - 2, StarFx.argb(16777215, 0.18F));
        ConnectorState.Flow flow = state == null ? ConnectorState.Flow.BOTH : state.flow();
        boolean topLane = flow != ConnectorState.Flow.IMPORT;
        boolean bottomLane = flow != ConnectorState.Flow.EXPORT;
        int laneStart = centerX + spread + 5;
        int laneEnd = stageX + 70 - 10;
        int movedDir = fill.movedDir();
        lane(laneStart, laneEnd, stageY + STAGE_H / 2 - 7, -1, topLane, moved && movedDir > 0, kind, time);
        lane(laneStart, laneEnd, stageY + STAGE_H / 2 + 6, 1, bottomLane, moved && movedDir < 0, kind, time);
        if (endless) {
            fontRendererObj.drawString(
                "\u221e",
                centerX - fontRendererObj.getStringWidth("\u221e") / 2 + 1,
                stageY + STAGE_H / 2 - 4,
                -1,
                false);
        }
    }

    private static void lane(int x1, int x2, int y, int direction, boolean active, boolean moving, int rgb,
        float time) {
        SccGui.rect(x1, y, x2, y + 1, StarFx.argb(active ? rgb : BLOCKED_RGB, active ? 0.25F : 0.15F));
        int step = 8;
        float speed = moving ? 0.6F : 0.12F;
        int phase = Math.round(time * speed % step);
        for (int x = x1 + 2; x < x2 - 2; x += step) {
            int arrowX = direction > 0 ? x + phase : x + step - 1 - phase;
            if (arrowX >= x1 + 1 && arrowX <= x2 - 3) {
                float alpha = !active ? 0.18F : (moving ? 0.95F : 0.4F);
                int color = StarFx.argb(
                    active ? StarFx.blend(0xFF000000 | rgb, -1, moving ? 0.4F : 0.0F) & 0xffffff : BLOCKED_RGB,
                    alpha);
                SccGui.rect(arrowX, y - 2, arrowX + 1, y - 1, color);
                SccGui.rect(arrowX + direction, y - 1, arrowX + direction + 1, y, color);
                SccGui.rect(arrowX + 2 * direction, y, arrowX + 2 * direction + 1, y + 1, color);
                SccGui.rect(arrowX + direction, y + 1, arrowX + direction + 1, y + 2, color);
                SccGui.rect(arrowX, y + 2, arrowX + 1, y + 3, color);
            }
        }
        if (!active) {
            int middle = (x1 + x2) / 2;
            int bad = StarFx.argb(SccGui.BAD & 0xffffff, 0.8F);
            for (int d = -3; d <= 3; d++) {
                SccGui.rect(middle + d, y + d, middle + d + 1, y + d + 1, bad);
                SccGui.rect(middle + d, y - d, middle + d + 1, y - d + 1, bad);
            }
        }
    }

    private static String fillText(ConnectorInfoClient.Info info) {
        if (info == null || info.reason() != ConnectorStatus.Reason.OK) {
            return null;
        }
        if (info.fillTotal() <= 0L) {
            return tr("scc.gui.connector.fill.endless", unit(info.fillUsed()));
        }
        return tr("scc.gui.connector.fill", unit(info.fillUsed()), unit(info.fillTotal()));
    }

    private void drawStageLabels(ConnectorState state, ConnectorInfoClient.Info info) {
        if (info != null && info.reason() == ConnectorStatus.Reason.OK) {
            long used = info.fillUsed();
            long total = info.fillTotal();
            boolean endless = total <= 0L;
            String text = fillText(info);
            if (!endless && fontRendererObj.getStringWidth(text) > TEXT_W) {
                String shorter = SccGui.num(used) + " / " + unit(total);
                if (fontRendererObj.getStringWidth(shorter) <= TEXT_W) {
                    text = shorter;
                }
            }
            int color = endless ? 0xFF000000 | ITEM_RGB : SccGui.TEXT;
            List<String> lines = fontRendererObj.listFormattedStringToWidth(text, TEXT_W);
            for (int line = 0; line < Math.min(2, lines.size()); line++) {
                fontRendererObj.drawString(lines.get(line), TEXT_X, STAGE_TEXT_Y + line * 10, color);
            }
            float ratio = !endless && total > 0L ? Math.min(1.0F, (float) used / (float) total) : 0.0F;
            boolean tight = !endless && total > 0L && used * 10L >= total * 9L;
            String percent = !endless && total > 0L ? (int) Math.floor(ratio * 100.0F) + "%" : "";
            int percentWidth = percent.isEmpty() ? 0 : fontRendererObj.getStringWidth(percent) + 3;
            StarFx.glassBar(
                TEXT_X,
                STAGE_BAR_Y,
                Math.max(1, TEXT_W - percentWidth),
                6,
                ratio,
                tight ? SccGui.BAR_TIGHT & 0xffffff : ITEM_RGB);
            if (!percent.isEmpty()) {
                fontRendererObj.drawString(
                    percent,
                    TEXT_X + TEXT_W - fontRendererObj.getStringWidth(percent),
                    STAGE_BAR_Y - 1,
                    SccGui.STAGE_HINT);
            }
        }
        String flow = flowLabel(state == null ? ConnectorState.Flow.BOTH : state.flow());
        SccGui.clipped(fontRendererObj, flow, TEXT_X, STAGE_FLOW_Y, TEXT_W, SccGui.STAGE_HINT);
    }

    private static String blockName(String key) {
        if (key == null || key.isEmpty()) {
            return tr("scc.gui.connector.unknown");
        }
        String translated = StatCollector.translateToLocal(key + ".name");
        if (!translated.equals(key + ".name")) {
            return translated;
        }
        translated = StatCollector.translateToLocal(key);
        return translated.equals(key) ? key : translated;
    }

    private String localBlockName(int x, int y, int z) {
        try {
            if (world != null && world.blockExists(x, y, z)) {
                Block block = world.getBlock(x, y, z);
                if (block != null) {
                    return block.getLocalizedName();
                }
            }
        } catch (Throwable ignored) {}
        return tr("scc.gui.connector.unknown");
    }

    private void drawStatusLine(ConnectorInfoClient.Info info) {
        String touches;
        int color;
        ConnectorStatus.Reason reason;
        if (info != null) {
            touches = tr(
                "scc.gui.connector.touches",
                blockName(info.blockKey()),
                info.targetX(),
                info.targetY(),
                info.targetZ());
            reason = info.reason();
        } else {
            ConnectorRef ref = connector();
            if (ref == null) {
                return;
            }
            touches = tr(
                "scc.gui.connector.touches",
                localBlockName(ref.targetX(), ref.targetY(), ref.targetZ()),
                ref.targetX(),
                ref.targetY(),
                ref.targetZ());
            reason = ConnectorStatus.Reason.OK;
        }
        String reasonKey;
        switch (reason) {
            case NO_CONTAINER:
                reasonKey = "scc.gui.connector.problem.nocontainer";
                color = SccGui.WARN;
                break;
            case UNLOADED:
                reasonKey = "scc.gui.connector.problem.unloaded";
                color = SccGui.WARN;
                break;
            case REFUSED:
                reasonKey = "scc.gui.connector.problem.refused";
                color = SccGui.BAD;
                break;
            case FOREIGN_ERROR:
                reasonKey = "scc.gui.connector.problem.foreign";
                color = SccGui.BAD;
                break;
            default:
                reasonKey = null;
                color = SccGui.MUTED;
                break;
        }
        String text = reasonKey == null ? touches : touches + " - " + tr(reasonKey);
        SccGui.clipped(fontRendererObj, text, 8, STATUS_Y, IMAGE_W - 16, color);
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        int left = guiLeft;
        int top = guiTop;
        ConnectorState state = connector() == null ? null : connector().state();
        ConnectorInfoClient.Info info = info();
        long now = System.currentTimeMillis();

        SccGui.panel(left, top, IMAGE_W, IMAGE_H, SccGui.BG);
        SccGui.header(left + 1, top + 1, IMAGE_W - 2, 14);
        renderStageGraphic(left, top, state, info, now);
        SccGui.slotGrid(left + SLOT_X, top + SLOTS_Y, COLS, ROWS);
        SccGui.slotsAround(left + 8, top + ContainerConnector.INV_Y, 9, 3);
        SccGui.slotsAround(left + 8, top + ContainerConnector.HOTBAR_Y, 9, 1);
        SccGui.textField(left + 44, top + 112, 124, 12, pattern != null && pattern.isFocused());

        int railHeight = 3 * 18 + 4;
        SccGui.rail(left - 2 - RAIL_W, top, RAIL_W, railHeight);

        flowButton.icon(
            state == null || state.flow() == ConnectorState.Flow.BOTH ? "dir_both"
                : state.flow() == ConnectorState.Flow.IMPORT ? "dir_in" : "dir_out");
        listButton.icon(
            state != null && state.filter()
                .blacklist() ? "list_black" : "list_white");
        listButton.selected = false;
        hideButton.icon("eye");
        hideButton.selected = state != null && state.filterReads();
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

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        ConnectorRef ref = connector();
        ConnectorState state = ref == null ? null : ref.state();
        ConnectorInfoClient.Info info = info();
        fontRendererObj.drawString(tr("scc.gui.connector.title"), 8, 4, SccGui.ACCENT);
        drawStageLabels(state, info);

        if (state != null) {
            int priority = state.priority();
            fontRendererObj.drawString(
                tr("scc.gui.connector.priority", Integer.valueOf(priority)),
                8,
                69,
                priority == 0 ? SccGui.MUTED : SccGui.ACCENT);
            boolean own = state.hasOwnExtractPriority();
            String take = own ? tr("scc.gui.connector.priority.out", Integer.valueOf(state.extractPriority()))
                : tr("scc.gui.connector.priority.out.same");
            fontRendererObj.drawString(take, 8, 85, own ? SccGui.ACCENT : SccGui.MUTED);
        }
        drawStatusLine(info);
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
        if (mouseX >= guiLeft + STAGE_X && mouseX < guiLeft + IMAGE_W - STAGE_X
            && mouseY >= guiTop + STAGE_Y
            && mouseY < guiTop + STAGE_Y + STAGE_H) {
            ConnectorInfoClient.Info info = info();
            List<String> lines = new ArrayList<String>();
            if (info != null && info.reason() == ConnectorStatus.Reason.OK) {
                lines.add(fillText(info));
                lines.add(
                    "\u00a77" + tr("scc.gui.connector.flow")
                        + " "
                        + flowLabel(
                            connector() == null ? ConnectorState.Flow.BOTH
                                : connector().state()
                                    .flow()));
            }
            if (!lines.isEmpty()) {
                showTooltip(lines, mouseX, mouseY);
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
