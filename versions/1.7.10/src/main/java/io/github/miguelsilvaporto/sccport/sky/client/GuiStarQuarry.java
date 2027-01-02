/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Star Quarry window adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file de/scc/calculator/client/screen/StarQuarryScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sky.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.breaking.BlockItems;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.sky.ContainerStarQuarry;
import io.github.miguelsilvaporto.sccport.sky.QuarryCardItem;
import io.github.miguelsilvaporto.sccport.sky.QuarryEngine;
import io.github.miguelsilvaporto.sccport.sky.SkyText;
import io.github.miguelsilvaporto.sccport.storage.ItemFilter;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccContainerScreen;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.StarFx;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

@SideOnly(Side.CLIENT)
public class GuiStarQuarry extends SccContainerScreen<ContainerStarQuarry> {

    @Override
    public void onGuiClosed() {
        super.onGuiClosed();
        StarQuarryRenderer.clearPreview();
    }

    private static final int ROW_Y = 18;
    private static final int ROW_H = 12;
    private static final int MAP_X = 118;
    private static final int MAP_Y = 18;
    private static final int MAP_W = 166;
    private static final int MAP_H = 72;
    private static final int HOLO_X = 197;
    private static final int HOLO_W = 87;
    private static final int STATUS_Y = 114;
    private static final int LIST_Y = 152;
    private static final int NUM_X = 56;
    private static final int NUM_W = 31;

    private final ContainerStarQuarry quarryContainer;
    private final List<SccButton> localButtons = new ArrayList<SccButton>();
    private SccButton runButton;
    private SccButton restartButton;
    private SccButton scanButton;
    private SccButton refillButton;
    private SccButton fluidsButton;
    private SccButton tabEstimate;
    private SccButton tabFound;
    private SccButton tabFilter;
    private SccButton filterListButton;
    private int tab;
    private int scroll;
    private int typingField = -1;
    private String typed = "";
    private boolean buttonsBuilt;

    public GuiStarQuarry(ContainerStarQuarry container) {
        super(container);
        this.quarryContainer = container;
        this.xSize = ContainerStarQuarry.WIDTH;
        this.ySize = ContainerStarQuarry.HEIGHT;
        this.titleLabelX = 8;
        this.titleLabelY = 4;
    }

    private QuarryEngine core() {
        return quarryContainer == null || quarryContainer.tile() == null ? null : quarryContainer.core();
    }

    @Override
    protected boolean hasRail() {
        return true;
    }

    @Override
    protected String windowTitle() {
        return SkyText.tr("scc.gui.quarry.title", "Star Quarry");
    }

    @Override
    protected int frameRgb() {
        QuarryEngine core = core();
        return StarQuarryRenderer.colour(core == null ? SccTier.BASIC : core.tier()) & 0xFFFFFF;
    }

    @Override
    protected String frameBadge() {
        QuarryEngine core = core();
        return core == null ? null
            : StellarGear.tierName(
                core.tier()
                    .ordinal());
    }

    @Override
    public void initGui() {
        super.initGui();
        if (quarryContainer != null && quarryContainer.tile() != null) {
            StarQuarryRenderer
                .preview(quarryContainer.tile().xCoord, quarryContainer.tile().yCoord, quarryContainer.tile().zCoord);
        }
        buttonsBuilt = false;
        rebuildButtons();
        if (core() != null && !core().estimateDone()
            && core().estimate()
                .isEmpty()
            && !core().running()) {
            quarryContainer.sendAction(ContainerStarQuarry.ACTION_SCAN, 0, "");
        }
    }

    @Override
    protected void onWindowMoved() {
        rebuildButtons();
    }

    private void rebuildButtons() {
        clearButtons();
        clearRail();
        localButtons.clear();
        if (quarryContainer == null) {
            return;
        }
        runButton = rail(new SccButton("", new Runnable() {

            @Override
            public void run() {
                send(ContainerStarQuarry.ACTION_RUN);
            }
        }));
        restartButton = rail(new SccButton("", new Runnable() {

            @Override
            public void run() {
                send(ContainerStarQuarry.ACTION_RESTART);
            }
        }));
        railGap();
        scanButton = rail(new SccButton("", new Runnable() {

            @Override
            public void run() {
                send(ContainerStarQuarry.ACTION_SCAN);
            }
        }));
        railGap();
        refillButton = rail(new SccButton("", new Runnable() {

            @Override
            public void run() {
                send(ContainerStarQuarry.ACTION_REFILL);
            }
        }));
        fluidsButton = rail(new SccButton("", new Runnable() {

            @Override
            public void run() {
                send(ContainerStarQuarry.ACTION_REPLACE_FLUIDS);
            }
        }));
        for (int field = 0; field < QuarryEngine.FIELDS; field++) {
            final int index = field;
            int y = guiTop + ROW_Y + field * ROW_H;
            SccButton minus = new SccButton("-", new Runnable() {

                @Override
                public void run() {
                    stepField(index, -1);
                }
            }).bounds(guiLeft + 88, y, 11, 11)
                .tipLines(stepTip());
            SccButton plus = new SccButton("+", new Runnable() {

                @Override
                public void run() {
                    stepField(index, 1);
                }
            }).bounds(guiLeft + 100, y, 11, 11)
                .tipLines(stepTip());
            addButton(minus);
            addButton(plus);
        }
        tabEstimate = new SccButton(SkyText.tr("scc.gui.quarry.estimate", "Estimate"), new Runnable() {

            @Override
            public void run() {
                tab = 0;
                scroll = 0;
            }
        }).bounds(guiLeft + 8, guiTop + LIST_Y, 70, 11)
            .tabStyle(true);
        tabFound = new SccButton(SkyText.tr("scc.gui.quarry.found", "Found"), new Runnable() {

            @Override
            public void run() {
                tab = 1;
                scroll = 0;
            }
        }).bounds(guiLeft + 80, guiTop + LIST_Y, 70, 11)
            .tabStyle(true);
        tabFilter = new SccButton(SkyText.tr("scc.gui.quarry.filter", "Filter"), new Runnable() {

            @Override
            public void run() {
                tab = 2;
                scroll = 0;
            }
        }).bounds(guiLeft + 152, guiTop + LIST_Y, 60, 11)
            .tabStyle(true);
        addButton(tabEstimate);
        addButton(tabFound);
        addButton(tabFilter);
        filterListButton = new SccButton("", new Runnable() {

            @Override
            public void run() {
                ItemFilter filter = cardFilter();
                if (filter != null) {
                    quarryContainer
                        .sendAction(ContainerStarQuarry.ACTION_FILTER_BLACKLIST, 0, filter.blacklist() ? "0" : "1");
                }
            }
        }).bounds(guiLeft + 176, guiTop + LIST_Y + 18, 16, 16);
        addButton(filterListButton);
        buttonsBuilt = true;
        syncButtons();
    }

    private List<String> stepTip() {
        List<String> lines = new ArrayList<String>(3);
        lines.add(EnumChatFormatting.WHITE + SkyText.tr("scc.gui.quarry.step", "Step the field"));
        lines.add(
            EnumChatFormatting.GRAY + SkyText.tr("scc.gui.quarry.step.tip", "Shift: 16, Ctrl: 64, Ctrl+Shift: 256"));
        return lines;
    }

    private void send(int action) {
        quarryContainer.sendAction(action, 0, "");
    }

    private void stepField(int field, int direction) {
        boolean ctrl = GuiScreen.isCtrlKeyDown();
        boolean shift = GuiScreen.isShiftKeyDown();
        int step = ctrl && shift ? 6 : (ctrl ? 4 : (shift ? 2 : 0));
        if (direction > 0) {
            step++;
        }
        quarryContainer.sendAction(ContainerStarQuarry.ACTION_FIELD + field * 8 + step, 0, "");
    }

    private ItemFilter cardFilter() {
        QuarryEngine core = core();
        if (core == null) {
            return null;
        }
        int slot = core.filterCardSlot();
        if (slot < 0) {
            return null;
        }
        ItemStack stack = core.getStack(slot);
        return stack == null ? null : QuarryCardItem.filterOf(stack);
    }

    private void syncButtons() {
        if (!buttonsBuilt || core() == null || quarryContainer == null) {
            return;
        }
        QuarryEngine core = core();
        boolean running = core.running();
        runButton.icon(running ? "stop" : "play", running);
        actionTip(
            runButton,
            SkyText.tr("scc.gui.quarry.run", "Run / Pause"),
            SkyText.tr(running ? "scc.gui.quarry.pause" : "scc.gui.quarry.start", running ? "Pause" : "Start"),
            SkyText.tr("scc.gui.quarry.run.tip", "Starts or pauses the quarry."));
        actionTip(
            restartButton,
            SkyText.tr("scc.gui.quarry.restart", "Restart"),
            "",
            SkyText.tr("scc.gui.quarry.restart.tip", "Resets the mining cursor to the first block."));
        restartButton.icon("cycle");
        actionTip(
            scanButton,
            SkyText.tr("scc.gui.quarry.scan", "Scan"),
            "",
            SkyText.tr("scc.gui.quarry.scan.tip", "Scans loaded chunks in the area for ores."));
        scanButton.icon("search");
        boolean refill = core.refillPit();
        refillButton.icon("place", refill);
        refillButton.selected(refill);
        actionTip(
            refillButton,
            SkyText.tr("scc.gui.quarry.refill", "Refill pit"),
            SkyText.tr(refill ? "scc.gui.quarry.on" : "scc.gui.quarry.off", refill ? "On" : "Off"),
            SkyText.tr("scc.gui.quarry.refill.tip", "Fills the dug columns from the bottom up when mining is done."));
        boolean replace = core.replaceFluids();
        fluidsButton.icon("bucket", replace);
        fluidsButton.selected(replace);
        actionTip(
            fluidsButton,
            SkyText.tr("scc.gui.quarry.fluids", "Replace fluids"),
            SkyText.tr(replace ? "scc.gui.quarry.on" : "scc.gui.quarry.off", replace ? "On" : "Off"),
            SkyText.tr("scc.gui.quarry.fluids.tip", "Swaps source liquids for the fill block."));
        int unlocked = Math.min(core.unlockedCards(), QuarryEngine.CARD_SLOTS);
        boolean filterCard = core.filterCardSlot() >= 0;
        if (!filterCard && tab == 2) {
            tab = 0;
        }
        tabEstimate.selected(tab == 0);
        tabFound.selected(tab == 1);
        tabFilter.selected(tab == 2);
        tabFilter.hidden(!filterCard);
        tabFilter.active(filterCard);
        if (filterListButton != null) {
            filterListButton.hidden(tab != 2 || !filterCard);
            filterListButton.active(tab == 2 && filterCard);
            ItemFilter filter = cardFilter();
            boolean blacklist = filter != null && filter.blacklist();
            filterListButton.icon(blacklist ? "lock" : "unlock");
            filterListButton.tipLines(
                java.util.Arrays.asList(
                    EnumChatFormatting.WHITE + SkyText.tr("scc.gui.quarry.filter", "Filter"),
                    EnumChatFormatting.AQUA + SkyText.tr(
                        blacklist ? "scc.gui.quarry.filter.black" : "scc.gui.quarry.filter.white",
                        blacklist ? "Blacklist" : "Whitelist"),
                    EnumChatFormatting.GRAY
                        + SkyText.tr("scc.gui.quarry.filter.tip", "Click to switch between white and black list.")));
        }
    }

    private static void actionTip(SccButton button, String title, String state, String help) {
        List<String> lines = new ArrayList<String>(3);
        lines.add(EnumChatFormatting.WHITE + title);
        if (state != null && !state.isEmpty()) {
            lines.add(EnumChatFormatting.AQUA + state);
        }
        if (help != null && !help.isEmpty()) {
            lines.add(EnumChatFormatting.GRAY + help);
        }
        button.tipLines(lines);
    }

    private static String statusKey(String status) {
        if ("done".equals(status)) {
            return "done";
        }
        return status == null || status.isEmpty() ? "idle" : status;
    }

    @Override
    protected void drawWindowBackground(float partialTicks, int mouseX, int mouseY) {
        if (quarryContainer == null || core() == null) {
            return;
        }
        syncButtons();
        QuarryEngine core = core();
        SccTier tier = core.tier();
        int colour = StarQuarryRenderer.colour(tier) & 0xFFFFFF;
        SccGui.panel(guiLeft, guiTop, xSize, ySize, SccGui.BG);
        SccGui.header(guiLeft + 1, guiTop + 1, xSize - 2, 14);
        StarFx.stage(
            guiLeft + MAP_X - 1,
            guiTop + MAP_Y - 1,
            MAP_W + 2,
            MAP_H + 2,
            colour,
            (long) guiLeft * 31L + guiTop);
        StarFx.stage(guiLeft + HOLO_X, guiTop + 18, HOLO_W, 72, colour, 77L);

        drawFields(core, colour);
        drawMap(core, colour);
        drawHologram(core, colour, partialTicks);

        int unlocked = Math.min(core.unlockedCards(), QuarryEngine.CARD_SLOTS);
        for (int i = 0; i < QuarryEngine.CARD_SLOTS; i++) {
            int x = guiLeft + 8 + i * 18;
            int y = guiTop + 94;
            SccGui.slotsAround(x, y, 1, 1);
            if (i >= unlocked) {
                SccGui.rect(x, y, x + 16, y + 16, 0xC0080B10);
                for (int d = 3; d < 13; d++) {
                    SccGui.rect(x + d, y + d, x + d + 1, y + d + 1, 0xFF5A6375);
                    SccGui.rect(x + 15 - d, y + d, x + 16 - d, y + d + 1, 0xFF5A6375);
                }
            }
        }
        for (int i = 0; i < QuarryEngine.BUFFER_SLOTS; i++) {
            SccGui.slotsAround(guiLeft + 124 + i * 18, guiTop + 94, 1, 1);
        }
        SccGui.slotsAround(guiLeft + 27, guiTop + 212, 1, 1);
        SccGui.slotsAround(guiLeft + 27, guiTop + 248, 1, 1);
        SccGui.slotsAround(guiLeft + ContainerStarQuarry.INV_X, guiTop + ContainerStarQuarry.INV_Y, 9, 3);
        SccGui.slotsAround(guiLeft + ContainerStarQuarry.INV_X, guiTop + 256, 9, 1);
        SccGui.inset(guiLeft + 7, guiTop + LIST_Y + 12, xSize - 14, 32);

        drawStatus(core, colour);
        drawList(core, colour);
    }

    private void drawFields(QuarryEngine core, int colour) {
        FontRenderer font = fontRendererObj;
        if (font == null) {
            return;
        }
        for (int i = 0; i < QuarryEngine.FIELDS; i++) {
            int y = guiTop + ROW_Y + i * ROW_H;
            SccGui.clippedText(
                font,
                SkyText.tr("scc.gui.quarry.f." + i, defaultFieldName(i)),
                guiLeft + 8,
                y + 2,
                46,
                SccGui.MUTED);
            SccGui.inset(guiLeft + NUM_X, y, NUM_W, 11);
            int value = core.effective(i);
            boolean clamped = value != core.field(i);
            String text = typingField == i ? typed + "_" : String.valueOf(value);
            int width = font.getStringWidth(text);
            SccGui.clippedText(
                font,
                text,
                guiLeft + NUM_X + NUM_W - 3 - Math.min(width, NUM_W - 6),
                y + 2,
                NUM_W - 6,
                typingField == i ? SccGui.ACCENT : (clamped ? SccGui.WARN : SccGui.TEXT));
        }
    }

    private static String defaultFieldName(int i) {
        switch (i) {
            case 0:
                return "Width";
            case 1:
                return "Length";
            case 2:
                return "Depth";
            case 3:
                return "Ahead";
            case 4:
                return "Side";
            case 5:
                return "Height";
            default:
                return "";
        }
    }

    private void drawMap(QuarryEngine core, int colour) {
        QuarryEngine.Area area = core.area();
        int x0 = guiLeft + MAP_X;
        int y0 = guiTop + MAP_Y;
        SccGui.rect(x0, y0, x0 + MAP_W, y0 + MAP_H, 0xFF0B1118);
        int worldW = Math.max(1, area.sizeX());
        int worldD = Math.max(1, area.sizeZ());
        float scale = Math.min((MAP_W - 4.0F) / worldW, (MAP_H - 4.0F) / worldD);
        int drawW = Math.max(1, Math.round(worldW * scale));
        int drawD = Math.max(1, Math.round(worldD * scale));
        int ox = x0 + (MAP_W - drawW) / 2;
        int oy = y0 + (MAP_H - drawD) / 2;
        SccGui.rect(ox, oy, ox + drawW, oy + drawD, 0xFF151F2B);
        for (int i = 0; i <= 4; i++) {
            int gx = ox + drawW * i / 4;
            int gy = oy + drawD * i / 4;
            SccGui.rect(gx, oy, gx + 1, oy + drawD, 0x333E506A);
            SccGui.rect(ox, gy, ox + drawW, gy + 1, 0x333E506A);
        }
        SccGui.outline(ox, oy, drawW, drawD, 0xFF000000 | colour);
        int[] cursor = area.at(core.cursor());
        if (cursor != null) {
            int px = ox + (int) Math.round((cursor[0] - area.minX() + 0.5D) * scale);
            int py = oy + (int) Math.round((cursor[2] - area.minZ() + 0.5D) * scale);
            SccGui.rect(px - 1, py - 1, px + 2, py + 2, 0xFFFFF2A8);
        }
        int cx = ox + (int) Math.round((core.x() - area.minX() + 0.5D) * scale);
        int cy = oy + (int) Math.round((core.z() - area.minZ() + 0.5D) * scale);
        SccGui.rect(cx - 1, cy - 1, cx + 2, cy + 2, 0xFFFFFFFF);
        if (fontRendererObj != null) {
            String label = area.sizeX() + "x" + area.sizeZ() + "x" + area.sizeY();
            fontRendererObj.drawString(label, x0 + 3, y0 + MAP_H - 10, 0xFF9FB0C8);
        }
    }

    private void drawHologram(QuarryEngine core, int colour, float partialTicks) {
        int cx = guiLeft + HOLO_X + HOLO_W / 2;
        int cy = guiTop + 18 + 30;
        SccTier tier = core.tier();
        int ordinal = Math.max(0, tier.ordinal());
        float time = StarFx.time();
        float pulse = 1.0F + 0.06F * (float) Math.sin(time * 0.09D);
        int radius = Math.round((4.0F + ordinal * 1.4F) * pulse);
        StarFx.glow(cx, cy, radius * 4 + 12, colour, 0.35F);
        StarFx.disc(cx, cy, radius + 3, StarFx.argb(colour, 0.25F));
        StarFx.disc(cx, cy, radius, 0xFF000000 | colour);
        StarFx.disc(cx, cy, Math.max(1, radius * 2 / 3), SccGui.blend(0xFF000000 | colour, 0xFFFFFFFF, 0.35F));
        StarFx.disc(cx, cy, Math.max(1, radius / 3), 0xFFFFFFFF);
        StarFx.ring(cx, cy, radius + 9, StarFx.argb(colour, 0.35F));
        float phase = (time * 0.04F) % 360.0F;
        StarFx.arc(cx, cy, radius + 10, phase / 360.0F, phase / 360.0F + 0.22F, colour, 0.7F);
        StarFx.arc(cx, cy, radius + 12, (phase + 170.0F) / 360.0F, (phase + 170.0F) / 360.0F + 0.18F, colour, 0.55F);
        if (fontRendererObj != null) {
            String dim = core.area()
                .sizeX() + " x "
                + core.area()
                    .sizeZ()
                + " x "
                + core.area()
                    .sizeY();
            SccGui
                .clippedText(fontRendererObj, dim, guiLeft + HOLO_X + 3, guiTop + 18 + 72 - 10, HOLO_W - 6, 0xFF9FB0C8);
        }
    }

    private void drawStatus(QuarryEngine core, int colour) {
        FontRenderer font = fontRendererObj;
        if (font == null) {
            return;
        }
        String status = core.status();
        if (!core.running() && !"done".equals(status)) {
            status = core.cursor() > 0L ? "paused" : "idle";
        }
        if ("done".equals(status) && core.refillPit()) {
            status = "donefilled";
        }
        int statusColor = statusColor(status);
        int dotX = guiLeft + 9;
        int dotY = guiTop + STATUS_Y;
        SccGui.rect(dotX - 1, dotY - 1, dotX + 4, dotY + 4, 0xFF000000);
        SccGui.rect(dotX, dotY, dotX + 3, dotY + 3, 0xFF000000 | statusColor);
        SccGui.clippedText(
            font,
            SkyText.tr("scc.gui.quarry.st." + statusKey(status), status),
            guiLeft + 17,
            guiTop + STATUS_Y,
            xSize - 25,
            statusColor);
        float bar = core.orbital() ? 0.0F : core.progressPermille() / 1000.0F;
        StarFx.glassBar(guiLeft + 8, guiTop + STATUS_Y + 9, xSize - 16, 6, bar, colour);
        String info;
        if (core.orbital()) {
            String seconds = String.format(Locale.ROOT, "%.1f", core.stats().orbitalTicks / 20.0D);
            info = SkyText
                .trf("scc.gui.quarry.info.orbital.loot", "%s hauls, one every %s s", SccGui.num(core.mined()), seconds);
        } else {
            long left = core.secondsLeft();
            String time = left >= 3600L ? left / 3600L + "h " + left % 3600L / 60L + "m"
                : left / 60L + ":" + String.format("%02d", left % 60L);
            info = SkyText.trf(
                "scc.gui.quarry.info",
                "%s%%  %s left  %s mined",
                core.progressPermille() / 10,
                time,
                SccGui.num(core.mined()));
        }
        SccGui.clippedText(font, info, guiLeft + 8, guiTop + STATUS_Y + 17, xSize - 16, SccGui.MUTED);
        int cost = core.orbital() ? core.orbitalFe() : (core.lastCost() > 0 ? core.lastCost() : core.nominalCost());
        String power = SkyText.trf(
            core.orbital() ? "scc.gui.quarry.info.power.orbital" : "scc.gui.quarry.info.power",
            "%s FE/block  %s FE/t  buffer %s",
            SccGui.num(cost),
            SccGui.num(core.fullSpeedFePerTick()),
            SccGui.num(core.energy()));
        SccGui.clippedText(
            font,
            power,
            guiLeft + 8,
            guiTop + STATUS_Y + 27,
            xSize - 16,
            "nopower".equals(core.status()) ? SccGui.WARN : SccGui.MUTED);
        String fillLabel = SkyText.tr("scc.gui.quarry.fill", "Fill");
        SccGui.clippedText(
            font,
            fillLabel,
            guiLeft + 8,
            guiTop + 212 - 11,
            54,
            core.refillPit() || core.replaceFluids() ? SccGui.TEXT : SccGui.MUTED);
        SccGui.clippedText(
            font,
            SkyText.tr("scc.gui.quarry.survey", "Survey"),
            guiLeft + 8,
            guiTop + 248 - 11,
            54,
            core.surveyBonus() ? SccGui.TEXT : SccGui.MUTED);
    }

    private static int statusColor(String status) {
        if ("working".equals(status) || "orbital".equals(status) || "filling".equals(status)) {
            return SccGui.GOOD;
        }
        if ("done".equals(status) || "donefilled".equals(status)) {
            return SccGui.ACCENT;
        }
        if ("nopower".equals(status) || "full".equals(status) || "nofill".equals(status)) {
            return SccGui.BAD;
        }
        if ("redstone".equals(status) || "unloaded".equals(status)
            || "loading".equals(status)
            || "paused".equals(status)) {
            return SccGui.WARN;
        }
        return SccGui.MUTED;
    }

    private void drawList(QuarryEngine core, int colour) {
        FontRenderer font = fontRendererObj;
        if (font == null) {
            return;
        }
        int listX = guiLeft + 8;
        int listY = guiTop + LIST_Y + 13;
        if (tab == 2) {
            drawFilter(core, listX, listY);
            return;
        }
        List<Map.Entry<String, Long>> rows = new ArrayList<Map.Entry<String, Long>>();
        if (tab == 1) {
            for (Map.Entry<String, Long> entry : core.found()
                .entrySet()) {
                rows.add(entry);
            }
        } else {
            for (Map.Entry<String, Integer> entry : core.estimate()
                .entrySet()) {
                rows.add(
                    new java.util.AbstractMap.SimpleEntry<String, Long>(
                        entry.getKey(),
                        entry.getValue()
                            .longValue()));
            }
        }
        rows = sameNameTogether(rows);
        Collections.sort(rows, new Comparator<Map.Entry<String, Long>>() {

            @Override
            public int compare(Map.Entry<String, Long> a, Map.Entry<String, Long> b) {
                return Long.compare(b.getValue(), a.getValue());
            }
        });
        int perPage = 9; // 3 rows x 3 columns, matching the original 32 px list area
        if (tab == 2) {
            perPage = 0;
        }
        int maxScroll = Math.max(0, (rows.size() + 2) / 3 - 3);
        scroll = Math.max(0, Math.min(maxScroll, scroll));
        if (rows.isEmpty()) {
            String key = tab == 1 ? "scc.gui.quarry.found.empty"
                : (core.estimateDone() ? "scc.gui.quarry.estimate.none" : "scc.gui.quarry.estimate.running");
            String fallback = tab == 1 ? "Nothing found yet"
                : (core.estimateDone() ? "No ores estimated" : "Estimating...");
            SccGui.clippedText(font, SkyText.tr(key, fallback), listX + 2, listY + 1, xSize - 20, SccGui.MUTED);
            return;
        }
        int colW = (xSize - 16) / 3;
        int start = scroll * 3;
        for (int i = start; i < rows.size() && i < start + perPage; i++) {
            int row = (i - start) / 3;
            int col = (i - start) % 3;
            int x = listX + col * colW;
            int y = listY + row * 10;
            Map.Entry<String, Long> entry = rows.get(i);
            ItemStack stack = iconFor(entry.getKey());
            drawItemIcon(stack, x, y);
            String count = SccGui.num(
                entry.getValue()
                    .longValue());
            font.drawString(count, x + 10, y + 1, SccGui.TEXT);
            String name = stack.getDisplayName();
            int nameX = x + 12 + font.getStringWidth(count);
            SccGui.clippedText(font, name, nameX, y + 1, Math.max(0, colW - (nameX - x) - 2), SccGui.MUTED);
        }
    }

    private void drawFilter(QuarryEngine core, int listX, int listY) {
        ItemFilter filter = cardFilter();
        if (filter == null) {
            return;
        }
        for (int i = 0; i < 9; i++) {
            int x = guiLeft + 11 + i * 18;
            int y = guiTop + LIST_Y + 19;
            SccGui.rect(x - 1, y - 1, x + 17, y + 17, 0xFF0B1118);
            SccGui.rect(x, y, x + 16, y + 16, SccGui.SLOT_BG);
            String entry = filter.entry(i);
            if (entry != null) {
                ItemStack item = io.github.miguelsilvaporto.sccport.client.FilterIcons.icon(entry);
                if (item == null && fontRendererObj != null) {
                    fontRendererObj.drawString("?", x + 5, y + 4, 0xFFFF5555);
                }
                if (item != null) {
                    drawItemIcon(item, x, y);
                    if (ItemFilter.tagOf(entry) != null && fontRendererObj != null) {
                        SccGui.rect(x + 8, y + 8, x + 16, y + 16, SccGui.ITEM_SHADE);
                        fontRendererObj.drawString("#", x + 10, y + 9, SccGui.ACCENT);
                    }
                }
            }
        }
        if (fontRendererObj != null) {
            String caption = SkyText.tr(
                filter.isEmpty() ? "scc.gui.quarry.filter.empty"
                    : (filter.blacklist() ? "scc.gui.quarry.filter.black" : "scc.gui.quarry.filter.white"),
                filter.isEmpty() ? "Empty" : (filter.blacklist() ? "Blacklist" : "Whitelist"));
            SccGui
                .clippedText(fontRendererObj, caption, guiLeft + 196, guiTop + LIST_Y + 23, xSize - 204, SccGui.MUTED);
        }
    }

    /** One ore lies in many kinds of rock, each with its own block; the list shows it once. */
    private static List<Map.Entry<String, Long>> sameNameTogether(List<Map.Entry<String, Long>> rows) {
        Map<String, Map.Entry<String, Long>> byName = new java.util.LinkedHashMap<String, Map.Entry<String, Long>>();
        for (Map.Entry<String, Long> row : rows) {
            String name = iconFor(row.getKey()).getDisplayName();
            Map.Entry<String, Long> there = byName.get(name);
            long count = row.getValue()
                .longValue()
                + (there == null ? 0L
                    : there.getValue()
                        .longValue());
            byName.put(
                name,
                new java.util.AbstractMap.SimpleEntry<String, Long>(
                    there == null ? row.getKey() : there.getKey(),
                    Long.valueOf(count)));
        }
        return new ArrayList<Map.Entry<String, Long>>(byName.values());
    }

    private static ItemStack iconFor(String key) {
        if (key == null || key.isEmpty()) {
            return new ItemStack(BlocksFallback.item(), 1, 0);
        }
        int damage = BlockItems.keyDamage(key);
        Item item = ItemFilter.itemOf(BlockItems.keyName(key));
        if (item != null) {
            return new ItemStack(item, 1, damage);
        }
        Block block = Block.getBlockFromName(BlockItems.keyName(key));
        if (block != null && block != net.minecraft.init.Blocks.air) {
            Item blockItem = Item.getItemFromBlock(block);
            if (blockItem != null) {
                return new ItemStack(blockItem, 1, damage);
            }
        }
        return new ItemStack(BlocksFallback.item(), 1, 0);
    }

    private static final class BlocksFallback {

        private static Item item() {
            return net.minecraft.init.Items.coal;
        }
    }

    private void drawItemIcon(ItemStack stack, int x, int y) {
        if (stack == null || stack.getItem() == null) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || itemRender == null) {
            return;
        }
        GL11.glPushMatrix();
        GL11.glTranslatef(x, y, 0.0F);
        GL11.glScalef(0.5F, 0.5F, 1.0F);
        itemRender.renderItemIntoGUI(fontRendererObj, mc.getTextureManager(), stack, 0, 0);
        GL11.glPopMatrix();
        RenderHelper.disableStandardItemLighting();
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
    }

    private int fieldAt(int mouseX, int mouseY) {
        int x = mouseX - guiLeft;
        int y = mouseY - guiTop;
        // Only the number itself: the buttons beside it have clicks of their own.
        if (x >= NUM_X && x < NUM_X + NUM_W) {
            for (int i = 0; i < QuarryEngine.FIELDS; i++) {
                int rowTop = ROW_Y + i * ROW_H;
                if (y >= rowTop && y < rowTop + 11) {
                    return i;
                }
            }
        }
        return -1;
    }

    private int filterSlotAt(int mouseX, int mouseY) {
        if (tab != 2 || cardFilter() == null) {
            return -1;
        }
        int x = mouseX - guiLeft;
        int y = mouseY - guiTop;
        if (y < LIST_Y + 18 || y >= LIST_Y + 18 + 18) {
            return -1;
        }
        for (int i = 0; i < 9; i++) {
            int left = 10 + i * 18;
            if (x >= left && x < left + 18) {
                return i;
            }
        }
        return -1;
    }

    @Override
    protected void drawOverlay(int mouseX, int mouseY) {
        if (modalOpen() || core() == null) {
            return;
        }
        if (drawRailTooltip(mouseX, mouseY) || drawButtonTooltip(mouseX, mouseY)) {
            return;
        }
        QuarryEngine core = core();
        int field = fieldAt(mouseX, mouseY);
        if (field >= 0) {
            List<String> lines = new ArrayList<String>(5);
            lines.add(EnumChatFormatting.GOLD + SkyText.tr("scc.gui.quarry.f." + field, defaultFieldName(field)));
            lines.add(EnumChatFormatting.GRAY + SkyText.tr("scc.gui.quarry.f." + field + ".tip", ""));
            lines.add(
                EnumChatFormatting.DARK_GRAY + SkyText.trf(
                    "scc.gui.quarry.max",
                    "Max %s x %s, depth %s",
                    core.maxSize(),
                    core.maxSize(),
                    core.stats().maxDepth));
            if (core.surveyBonus()) {
                lines.add(
                    EnumChatFormatting.AQUA + SkyText.trf(
                        "scc.gui.quarry.survey.bonus",
                        "Survey bonus: %s -> %s",
                        core.stats().maxSide,
                        core.maxSize()));
            }
            if (field == 5) {
                lines.add(
                    EnumChatFormatting.DARK_GRAY
                        + SkyText.trf("scc.gui.quarry.maxheight", "Max height: %s", core.maxHeight()));
            }
            lines.add(
                EnumChatFormatting.DARK_GRAY
                    + SkyText.tr("scc.gui.quarry.step.tip", "Shift: 16, Ctrl: 64, Ctrl+Shift: 256; click to type"));
            drawTooltip(lines, mouseX, mouseY);
            return;
        }
        int filterSlot = filterSlotAt(mouseX, mouseY);
        if (filterSlot >= 0) {
            ItemFilter filter = cardFilter();
            List<String> lines = new ArrayList<String>(3);
            String entry = filter == null ? null : filter.entry(filterSlot);
            if (entry == null) {
                lines.add(
                    EnumChatFormatting.WHITE
                        + SkyText.tr("scc.gui.quarry.filter.hint", "Click with an item to add it"));
                lines.add(
                    EnumChatFormatting.DARK_GRAY
                        + SkyText.tr("scc.gui.quarry.filter.tip", "Right-click to clear an entry."));
            } else {
                String tag = ItemFilter.tagOf(entry);
                Item item = ItemFilter.iconOf(entry);
                lines.add(
                    EnumChatFormatting.AQUA
                        + (tag != null ? "#" + tag : (item != null ? new ItemStack(item).getDisplayName() : entry)));
                lines.addAll(io.github.miguelsilvaporto.sccport.client.FilterIcons.lines(entry));
                lines.add(
                    EnumChatFormatting.DARK_GRAY + SkyText
                        .tr("scc.gui.quarry.filter.clear", "Right-click to clear; Shift-click to cycle ore tags."));
            }
            drawTooltip(lines, mouseX, mouseY);
            return;
        }
        int rx = mouseX - guiLeft;
        int ry = mouseY - guiTop;
        if (rx >= 8 && rx < xSize - 8 && ry >= STATUS_Y && ry < STATUS_Y + 36) {
            List<String> lines = new ArrayList<String>(4);
            lines.add(EnumChatFormatting.GOLD + SkyText.tr("scc.gui.quarry.power", "Power"));
            lines.add(
                EnumChatFormatting.GRAY + SkyText.trf(
                    "scc.gui.quarry.power.buffer",
                    "Buffer: %s / %s FE",
                    SccGui.num(core.energy()),
                    SccGui.num(core.capacity())));
            lines.add(
                EnumChatFormatting.GRAY + SkyText.trf(
                    "scc.gui.quarry.power.rate",
                    "Full speed: %s FE/t, %s FE/block",
                    SccGui.num(core.fullSpeedFePerTick()),
                    SccGui.num(core.nominalCost())));
            lines.add(
                EnumChatFormatting.DARK_GRAY
                    + SkyText.tr("scc.gui.quarry.power.tip", "Refilled from the network batteries and controllers."));
            drawTooltip(lines, mouseX, mouseY);
            return;
        }
        if (rx >= 27 && rx < 43 && ry >= 212 && ry < 228) {
            List<String> lines = new ArrayList<String>(4);
            lines.add(EnumChatFormatting.GOLD + SkyText.tr("scc.gui.quarry.fill", "Fill"));
            Item fill = core.fillItem();
            lines.add(
                EnumChatFormatting.WHITE + (fill == null ? SkyText.tr("scc.gui.quarry.fill.default", "Cobblestone")
                    : new ItemStack(fill, 1, 0).getDisplayName()));
            lines.add(
                EnumChatFormatting.GRAY
                    + SkyText.tr("scc.gui.quarry.fill.tip", "Put a full block here to choose it as filler."));
            if (core.filled() > 0L) {
                lines.add(
                    EnumChatFormatting.DARK_GRAY
                        + SkyText.trf("scc.gui.quarry.fill.count", "%s blocks filled", SccGui.num(core.filled())));
            }
            drawTooltip(lines, mouseX, mouseY);
            return;
        }
        if (rx >= 27 && rx < 43 && ry >= 248 && ry < 264) {
            List<String> lines = new ArrayList<String>(3);
            lines.add(EnumChatFormatting.GOLD + SkyText.tr("scc.gui.quarry.survey", "Survey"));
            lines.add(
                EnumChatFormatting.GRAY + SkyText
                    .tr("scc.gui.quarry.survey.tip", "Put a linked survey tool here to raise the area limit."));
            lines.add(
                EnumChatFormatting.DARK_GRAY + SkyText.trf(
                    "scc.gui.quarry.survey.size",
                    "Max side %s -> %s",
                    core.stats().maxSide,
                    QuarryEngine.surveySide(core.stats().maxSide)));
            drawTooltip(lines, mouseX, mouseY);
            return;
        }
        if (rx >= MAP_X && rx < MAP_X + MAP_W && ry >= MAP_Y && ry < MAP_Y + MAP_H) {
            QuarryEngine.Area area = core.area();
            List<String> lines = new ArrayList<String>(3);
            lines.add(EnumChatFormatting.GOLD + SkyText.tr("scc.gui.quarry.map", "Area map"));
            lines.add(
                EnumChatFormatting.GRAY
                    + SkyText.tr("scc.gui.quarry.map.tip", "The area seen from above; the marker follows the cursor."));
            lines.add(
                EnumChatFormatting.DARK_GRAY + (area.minX() + " "
                    + area.maxY()
                    + " "
                    + area.minZ()
                    + "  ->  "
                    + area.maxX()
                    + " "
                    + area.minY()
                    + " "
                    + area.maxZ()));
            drawTooltip(lines, mouseX, mouseY);
            return;
        }
        if (rx >= 8 && ry >= 94 && ry < 110) {
            int slotIndex = (rx - 8) / 18;
            if (rx >= 8 && slotIndex >= 0 && slotIndex < QuarryEngine.CARD_SLOTS) {
                List<String> lines = new ArrayList<String>(2);
                if (slotIndex >= core.unlockedCards()) {
                    lines.add(EnumChatFormatting.GOLD + SkyText.tr("scc.gui.quarry.cards.locked", "Card slot locked"));
                    lines.add(
                        EnumChatFormatting.GRAY
                            + SkyText.tr("scc.gui.quarry.cards.locked.tip", "Available on higher tiers."));
                } else {
                    lines.add(EnumChatFormatting.GOLD + SkyText.tr("scc.gui.quarry.cards", "Cards"));
                    lines.add(
                        EnumChatFormatting.GRAY + SkyText.trf(
                            "scc.gui.quarry.cards.tip",
                            "Fortune %s; %s of 6 slots unlocked",
                            core.stats().fortune,
                            core.unlockedCards()));
                }
                drawTooltip(lines, mouseX, mouseY);
                return;
            }
        }
        if (tab != 2) {
            List<Map.Entry<String, Long>> rows = new ArrayList<Map.Entry<String, Long>>();
            if (tab == 1) {
                rows.addAll(
                    core.found()
                        .entrySet());
            } else {
                for (Map.Entry<String, Integer> entry : core.estimate()
                    .entrySet()) {
                    rows.add(
                        new java.util.AbstractMap.SimpleEntry<String, Long>(
                            entry.getKey(),
                            entry.getValue()
                                .longValue()));
                }
            }
            rows = sameNameTogether(rows);
            Collections.sort(rows, new Comparator<Map.Entry<String, Long>>() {

                @Override
                public int compare(Map.Entry<String, Long> a, Map.Entry<String, Long> b) {
                    return Long.compare(b.getValue(), a.getValue());
                }
            });
            int colW = (xSize - 16) / 3;
            int listX = 8;
            int listY = LIST_Y + 13;
            for (int i = scroll * 3; i < rows.size() && i < (scroll + 3) * 3; i++) {
                int row = (i - scroll * 3) / 3;
                int col = (i - scroll * 3) % 3;
                int left = listX + col * colW;
                int top = listY + row * 10;
                if (rx >= left && rx < left + colW && ry >= top && ry < top + 10) {
                    Map.Entry<String, Long> entry = rows.get(i);
                    ItemStack stack = iconFor(entry.getKey());
                    drawTooltip(
                        java.util.Arrays.asList(
                            EnumChatFormatting.WHITE + stack.getDisplayName()
                                + ": "
                                + SccGui.num(
                                    entry.getValue()
                                        .longValue())),
                        mouseX,
                        mouseY);
                    return;
                }
            }
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (typingField >= 0) {
            int field = fieldAt(mouseX, mouseY);
            commitTyping();
            if (field >= 0) {
                beginTyping(field);
                return;
            }
        }
        int field = fieldAt(mouseX, mouseY);
        if (field >= 0 && mouseButton == 0 && core() != null) {
            beginTyping(field);
            return;
        }
        int filterSlot = filterSlotAt(mouseX, mouseY);
        if (filterSlot >= 0) {
            handleFilterClick(filterSlot, mouseButton);
            return;
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    private void beginTyping(int field) {
        typingField = field;
        // Empty, as in the original: what is typed takes the place of the old number.
        typed = "";
    }

    private void commitTyping() {
        if (typingField < 0) {
            return;
        }
        int field = typingField;
        String value = typed.trim();
        typingField = -1;
        typed = "";
        if (value.isEmpty() || "-".equals(value)) {
            return;
        }
        try {
            int parsed = Integer.parseInt(value);
            parsed = Math.max(-5000, Math.min(4999, parsed));
            quarryContainer.sendAction(ContainerStarQuarry.ACTION_SET + field * 10000 + parsed + 5000, 0, "");
        } catch (NumberFormatException ignored) {
            // leave the field unchanged
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (typingField < 0) {
            super.keyTyped(typedChar, keyCode);
            return;
        }
        if (keyCode == org.lwjgl.input.Keyboard.KEY_ESCAPE) {
            typingField = -1;
            typed = "";
            return;
        }
        if (keyCode == org.lwjgl.input.Keyboard.KEY_BACK) {
            if (!typed.isEmpty()) {
                typed = typed.substring(0, typed.length() - 1);
            }
            return;
        }
        if (keyCode == org.lwjgl.input.Keyboard.KEY_RETURN || keyCode == org.lwjgl.input.Keyboard.KEY_NUMPADENTER
            || keyCode == org.lwjgl.input.Keyboard.KEY_TAB) {
            int next = typingField + 1;
            commitTyping();
            if (keyCode == org.lwjgl.input.Keyboard.KEY_TAB && next < QuarryEngine.FIELDS) {
                beginTyping(next);
            }
            return;
        }
        if ((typedChar >= '0' && typedChar <= '9'
            && typed.replace("-", "")
                .length() < 5)
            || (typedChar == '-' && typed.isEmpty())) {
            typed = typed + typedChar;
        }
    }

    private void handleFilterClick(int slot, int button) {
        ItemFilter filter = cardFilter();
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.thePlayer == null || filter == null) {
            return;
        }
        ItemStack held = mc.thePlayer.inventory.getItemStack();
        if (button == 1) {
            quarryContainer.sendAction(ContainerStarQuarry.ACTION_FILTER + slot, 0, "");
            return;
        }
        if (held != null && held.getItem() != null) {
            String entry = ItemFilter.chosenEntry(held);
            if (entry != null) {
                quarryContainer.sendAction(ContainerStarQuarry.ACTION_FILTER + slot, 0, entry);
            }
            return;
        }
        String existing = filter.entry(slot);
        if (existing == null || existing.isEmpty()) {
            io.github.miguelsilvaporto.sccport.logic.client.ItemPick.open(this, stack -> {
                String entry = ItemFilter.chosenEntry(stack);
                if (entry != null) {
                    quarryContainer.sendAction(ContainerStarQuarry.ACTION_FILTER + slot, 0, entry);
                }
            });
            return;
        }
        Item icon = ItemFilter.iconOf(existing);
        if (icon == null) {
            quarryContainer.sendAction(ContainerStarQuarry.ACTION_FILTER + slot, 0, "");
            return;
        }
        List<String> tags = ItemFilter.tagsOf(icon);
        if (tags.isEmpty()) {
            quarryContainer.sendAction(ContainerStarQuarry.ACTION_FILTER + slot, 0, "");
            return;
        }
        String currentTag = ItemFilter.tagOf(existing);
        int index = currentTag == null ? -1 : tags.indexOf(currentTag);
        if (GuiScreen.isShiftKeyDown()) {
            index++;
            if (index >= tags.size()) {
                index = -1;
            }
        } else {
            index = index + 1;
            if (index >= tags.size()) {
                index = -1;
            }
        }
        String next = index < 0 ? ItemFilter.itemEntry(icon) : ItemFilter.tagEntry(tags.get(index), icon);
        quarryContainer.sendAction(ContainerStarQuarry.ACTION_FILTER + slot, 0, next == null ? "" : next);
    }

    private int listMaxScroll() {
        QuarryEngine core = core();
        if (core == null || tab == 2) {
            return 0;
        }
        int size = tab == 1 ? core.found()
            .size()
            : core.estimate()
                .size();
        return Math.max(0, (size + 2) / 3 - 3);
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = org.lwjgl.input.Mouse.getEventDWheel();
        if (wheel != 0) {
            int mx = org.lwjgl.input.Mouse.getEventX() * width / mc.displayWidth;
            int my = height - org.lwjgl.input.Mouse.getEventY() * height / mc.displayHeight - 1;
            if (mx >= guiLeft + 7 && mx < guiLeft + xSize - 7
                && my >= guiTop + LIST_Y + 12
                && my < guiTop + LIST_Y + 44) {
                scroll = Math.max(0, Math.min(listMaxScroll(), scroll + (wheel > 0 ? -1 : 1)));
            }
        }
    }
}
