/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Stellar Cradle window adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file client/screen/StellarCradleScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.cradle.ContainerStellarCradle;
import io.github.miguelsilvaporto.sccport.cradle.CradleActions;
import io.github.miguelsilvaporto.sccport.cradle.CradleCore;
import io.github.miguelsilvaporto.sccport.cradle.CradleItems;
import io.github.miguelsilvaporto.sccport.cradle.CradleText;
import io.github.miguelsilvaporto.sccport.cradle.Stage;
import io.github.miguelsilvaporto.sccport.cradle.TileEntityStellarCradle;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccContainerScreen;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.StarFx;

/** 176x238 Stellar Cradle window: stage view, slots, control rail, diet filter and tooltips. */
@SideOnly(Side.CLIENT)
public class GuiStellarCradle extends SccContainerScreen<ContainerStellarCradle> {

    private static final int VIEW_X = 8;
    private static final int VIEW_Y = 18;
    private static final int VIEW_W = 44;
    private static final int VIEW_H = 48;
    private static final int INFO_X = 58;
    private static final int NEXT_Y = 90;

    private final ContainerStellarCradle cradle;
    private SccButton feedingButton;
    private SccButton keepButton;
    private SccButton foodButton;
    private String hintMore;
    private int hintY;

    public GuiStellarCradle(ContainerStellarCradle container) {
        super(container);
        this.cradle = container;
        this.xSize = ContainerStellarCradle.WIDTH;
        this.ySize = ContainerStellarCradle.HEIGHT;
        this.titleLabelX = 8;
        this.titleLabelY = 4;
    }

    private TileEntityStellarCradle tile() {
        return cradle == null ? null : cradle.tile();
    }

    private CradleCore core() {
        TileEntityStellarCradle tile = tile();
        return tile == null ? null : tile.core();
    }

    @Override
    public void initGui() {
        super.initGui();
        clearRail();
        feedingButton = new SccButton("", new Runnable() {

            @Override
            public void run() {
                cradle.sendAction(CradleActions.ACTION_FEEDING, 0, "");
            }
        });
        keepButton = new SccButton("", new Runnable() {

            @Override
            public void run() {
                cradle.sendAction(CradleActions.ACTION_KEEP, 0, "");
            }
        });
        foodButton = new SccButton("", new Runnable() {

            @Override
            public void run() {
                cradle.sendAction(CradleActions.ACTION_ORDER_FOOD, 0, "");
            }
        });
        rail(feedingButton);
        rail(keepButton);
        rail(foodButton);
        SccButton redstone = new SccButton("", new Runnable() {

            @Override
            public void run() {}
        });
        rail(redstone);
        redstone.icon("rs_high");
        redstone.describe(
            CradleText.tr("scc.gui.cradle.redstone.title", "Redstone output"),
            "",
            CradleText.tr("scc.gui.cradle.redstone.tip", "The core outputs redstone when the star is dying."));
    }

    @Override
    protected boolean hasRail() {
        return true;
    }

    @Override
    protected String windowTitle() {
        return CradleText.tr("scc.gui.cradle.title", "Stellar Cradle");
    }

    @Override
    protected int frameRgb() {
        CradleCore c = core();
        if (c != null && c.stage() != Stage.EMPTY) {
            Stage shown = c.stage() == Stage.IGNITING ? c.igniteTarget() : c.stage();
            return shown.colour() & 0xFFFFFF;
        }
        return super.frameRgb();
    }

    @Override
    protected void drawWindowBackground(float partialTicks, int mouseX, int mouseY) {
        CradleCore c = core();
        int base = frameRgb();
        SccGui.panel(guiLeft, guiTop, xSize, ySize, SccGui.BG);
        SccGui.header(guiLeft + 1, guiTop + 1, xSize - 2, 14);
        SccGui.slotsAround(guiLeft + ContainerStellarCradle.SEED_X, guiTop + ContainerStellarCradle.SLOTS_Y, 1, 1);
        SccGui.slotsAround(guiLeft + ContainerStellarCradle.MATTER_X, guiTop + ContainerStellarCradle.SLOTS_Y, 1, 1);
        SccGui.slotsAround(guiLeft + ContainerStellarCradle.OUTPUT_X, guiTop + ContainerStellarCradle.SLOTS_Y, 1, 1);
        SccGui.slotsAround(guiLeft + ContainerStellarCradle.FILTER_X, guiTop + ContainerStellarCradle.FILTER_Y, 9, 1);
        SccGui.slotsAround(guiLeft + ContainerStellarCradle.INV_X, guiTop + ContainerStellarCradle.INV_Y, 9, 3);
        SccGui.slotsAround(guiLeft + ContainerStellarCradle.INV_X, guiTop + ContainerStellarCradle.HOTBAR_Y, 9, 1);
        long seed = ((long) cradle.posX() * 73856093L) ^ ((long) cradle.posY() * 19349663L)
            ^ ((long) cradle.posZ() * 83492791L);
        StarFx.stage(guiLeft + VIEW_X, guiTop + VIEW_Y, VIEW_W, VIEW_H, base, seed);
        if (c != null) {
            syncButtons(c);
            drawStar(c);
            drawInfo(c, base);
            drawKeep(c);
        }
        SccGui.clippedText(
            fontRendererObj,
            CradleText.tr("scc.gui.cradle.diet", "Black hole diet"),
            guiLeft + 8,
            guiTop + 120,
            150,
            c != null && c.stage() == Stage.BLACK_HOLE ? SccGui.TEXT : SccGui.MUTED);
    }

    private void syncButtons(CradleCore c) {
        if (feedingButton != null) {
            feedingButton.icon("void", c.feeding());
            feedingButton.selected(c.feeding());
            feedingButton.tipLines(
                lines(
                    EnumChatFormatting.WHITE + CradleText.tr("scc.gui.cradle.feeding.title", "Feed the black hole"),
                    EnumChatFormatting.AQUA + CradleText.tr(
                        c.feeding() ? "scc.gui.cradle.feeding" : "scc.gui.state.off",
                        c.feeding() ? "Feeding" : "Off"),
                    EnumChatFormatting.GRAY + CradleText
                        .tr("scc.gui.cradle.feeding.tip", "On: it eats its diet from the network. Off: it starves.")));
        }
        if (keepButton != null) {
            Stage keep = c.keepSeed();
            keepButton.icon("keep_tool", keep != null);
            keepButton.selected(keep != null);
            keepButton.tipLines(keepTip(c));
        }
        if (foodButton != null) {
            foodButton.icon("craft", c.orderFood());
            foodButton.selected(c.orderFood());
            foodButton.tipLines(
                lines(
                    EnumChatFormatting.WHITE + CradleText.tr("scc.gui.cradle.food", "Order food"),
                    EnumChatFormatting.AQUA + foodStateText(c),
                    EnumChatFormatting.GRAY + CradleText.tr(
                        "scc.gui.cradle.food.tip",
                        "Orders the first diet item through autocrafting when hungry.")));
        }
    }

    @Override
    protected void drawWindowForeground(int mouseX, int mouseY) {
        drawTitle();
    }

    @Override
    protected void drawOverlay(int mouseX, int mouseY) {
        if (modalOpen()) {
            return;
        }
        drawFilterItems();
        if (drawRailTooltip(mouseX, mouseY) || drawButtonTooltip(mouseX, mouseY)) {
            return;
        }
        CradleCore c = core();
        if (c == null) {
            return;
        }
        if (hintMore != null && mouseX >= guiLeft + 8
            && mouseX < guiLeft + xSize - 8
            && mouseY >= hintY
            && mouseY < hintY + 18) {
            drawTooltip(lines(EnumChatFormatting.GRAY + hintMore), mouseX, mouseY);
            return;
        }
        List<String> tip = hoverTip(c, mouseX, mouseY);
        if (tip != null && !tip.isEmpty()) {
            drawTooltip(tip, mouseX, mouseY);
        }
    }

    private void drawFilterItems() {
        CradleCore c = core();
        if (c == null) {
            return;
        }
        RenderItem render = itemRender;
        if (render == null) {
            return;
        }
        RenderHelper.enableGUIStandardItemLighting();
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        render.zLevel = 0.0F;
        for (int i = 0; i < CradleCore.FILTER_SLOTS; i++) {
            Item item = c.filter(i);
            if (item == null) {
                continue;
            }
            int x = guiLeft + ContainerStellarCradle.FILTER_X + i * 18;
            int y = guiTop + ContainerStellarCradle.FILTER_Y;
            ItemStack stack = new ItemStack(item, 1, 0);
            render.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), stack, x, y);
            if (CradleCore.filterIsFluid(item)) {
                SccGui.rect(x + 11, y + 11, x + 16, y + 16, SccGui.ACCENT);
            }
        }
        RenderHelper.disableStandardItemLighting();
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private void drawStar(CradleCore c) {
        int vx = guiLeft + VIEW_X;
        int vy = guiTop + VIEW_Y;
        int cx = vx + 22;
        int cy = vy + 24;
        boolean formed = c.isFormed();
        boolean live = formed && c.stage() != Stage.EMPTY;
        int[][] corners = { { 4, 4 }, { 37, 4 }, { 4, 41 }, { 37, 41 } };
        for (int[] corner : corners) {
            int px = vx + corner[0] + 1;
            int py = vy + corner[1] + 1;
            if (formed) {
                StarFx.glow(px, py, 4, 9429247, 0.8F);
            }
            if (live) {
                drawBeam(px, py, cx, cy, 9429247, 0.55F);
            }
            SccGui.rect(px - 1, py - 1, px + 2, py + 2, formed ? 0xFF8F9FB0 : 0xFF2A303C);
        }
        Stage stage = c.stage();
        double pulse = Math.sin(System.currentTimeMillis() / 300.0D);
        if (stage == Stage.EMPTY) {
            StarFx.disc(cx, cy, (int) Math.round(2.0 + pulse * 0.4D), 0x608F9AA8);
        } else if (stage == Stage.BLACK_HOLE || stage == Stage.COLLAPSE) {
            StarFx.disc(cx, cy, 13, 0xFF410F1A);
            StarFx.disc(cx, cy, 10, 0xDEC0C7D8);
            StarFx.disc(cx, cy, 8, 0xFF02F1F4);
            SccGui.rect(cx - 17, cy - 1, cx + 18, cy + 1, 0xE10E0500);
            StarFx.disc(cx, cy, 6, 0xFF020E16);
        } else if (stage == Stage.PULSAR) {
            boolean burst = (System.currentTimeMillis() / 200L) % 2L == 0L;
            for (int r = 3; r < 20; r++) {
                int dx = (int) Math.round(Math.cos(System.currentTimeMillis() / 400.0D) * r);
                int dy = (int) Math.round(Math.sin(System.currentTimeMillis() / 400.0D) * r * 0.7D);
                SccGui.rect(cx + dx, cy + dy, cx + dx + 1, cy + dy + 1, 0x40EFF4FF);
                SccGui.rect(cx - dx, cy - dy, cx - dx + 1, cy - dy + 1, 0x40EFF4FF);
            }
            StarFx.disc(cx, cy, burst ? 7 : 4, 0xFF50BCF6);
            StarFx.disc(cx, cy, 3, 0xFFFFFFFF);
        } else {
            Stage shown = stage == Stage.IGNITING ? c.igniteTarget() : stage;
            int color = shown.colour();
            double radius;
            if (shown == Stage.RED_DWARF) {
                radius = 6.0D;
            } else if (shown == Stage.YELLOW_STAR) {
                radius = 9.0D;
            } else {
                radius = 13.0D;
            }
            if (stage == Stage.IGNITING) {
                radius = 1.5D + radius * c.ignitePermille() / 1000.0D;
            }
            if (stage == Stage.SUPERNOVA) {
                color = Stage.SUPERNOVA.colour();
                radius = 15.0D + pulse * 1.5D;
                StarFx.disc(cx, cy, 19, ((int) (32 + 96 * c.barrierPermille() / 1000.0D) << 24) | 9429247);
            }
            StarFx.glow(cx, cy, (int) Math.round(radius) + 8, color, 0.8F);
            float turn = StarFx.time() * 0.01F % 1.0F;
            int ring = (int) Math.round(radius) + 3;
            StarFx.arc(cx, cy, ring, turn, turn + 0.3F, color, 0.8F);
            StarFx.arc(cx, cy, ring, turn + 0.5F, turn + 0.8F, color, 0.5F);
            StarFx.disc(cx, cy, (int) Math.round(radius + 4.0D), 0x30000000 | (color & 0xFFFFFF));
            StarFx.disc(cx, cy, (int) Math.round(radius + 2.0D), 0x70000000 | (color & 0xFFFFFF));
            StarFx.disc(cx, cy, (int) Math.round(radius + pulse * 0.5D), 0xFF000000 | (color & 0xFFFFFF));
            StarFx.disc(cx, cy, (int) Math.max(1.0D, radius * 0.45D), 0xFFFFFFFF);
        }
    }

    private static void drawBeam(int x0, int y0, int x1, int y1, int rgb, float alpha) {
        int steps = Math.max(1, Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)));
        int color = StarFx.argb(rgb, alpha);
        for (int i = 0; i < steps; i += 2) {
            int px = x0 + (x1 - x0) * i / steps;
            int py = y0 + (y1 - y0) * i / steps;
            SccGui.rect(px, py, px + 1, py + 1, color);
        }
    }

    private void drawInfo(CradleCore c, int base) {
        Stage stage = c.stage();
        int x = guiLeft + INFO_X;
        int width = xSize - INFO_X - 8;
        int y = guiTop + VIEW_Y + 1;
        Stage shown = stage == Stage.IGNITING ? c.igniteTarget() : stage;
        int color = stage == Stage.EMPTY ? SccGui.MUTED : 0xFF000000 | (shown.colour() & 0xFFFFFF);
        SccGui.fittedText(
            fontRendererObj,
            CradleText.tr("scc.gui.cradle.stage." + stage.id(), stage.id()),
            x,
            y,
            width,
            color);
        SccGui.fittedText(fontRendererObj, timeLine(c), x, y + 11, width, SccGui.TEXT);
        String rate = c.isGreat()
            ? CradleText.trf("scc.gui.cradle.rate.stars", "%s FE/t (x%s)", SccGui.num(c.rate()), c.mult())
            : CradleText.trf("scc.gui.cradle.rate", "%s FE/t", SccGui.num(c.rate()));
        SccGui.clippedText(fontRendererObj, rate, x, y + 22, width, c.rate() > 0L ? SccGui.GOOD : SccGui.MUTED);
        int interference = c.interference();
        String shownInterference = interference % 10 == 0 ? String.valueOf(interference / 10)
            : interference / 10 + "." + interference % 10;
        SccGui.fittedText(
            fontRendererObj,
            CradleText.trf("scc.gui.cradle.interference", "Interference: %s %%", shownInterference),
            x,
            y + 33,
            width,
            interference >= 1000 ? SccGui.MUTED : SccGui.WARN);
        int barY = guiTop + VIEW_Y + VIEW_H - 5;
        float fill = 0.0F;
        int barColor = color;
        if (stage.live()) {
            fill = Math.max(0, Math.min(1000, c.lifePermille())) / 1000.0F;
            if (stage == Stage.IGNITING) {
                fill = c.ignitePermille() / 1000.0F;
            } else if (stage == Stage.SUPERNOVA) {
                fill = c.barrierPermille() / 1000.0F;
            }
            if (c.dying() && stage != Stage.SUPERNOVA) {
                barColor = SccGui.BAD;
            }
        }
        StarFx.glassBar(x, barY, width, 5, fill, barColor & 0xFFFFFF);
        int nextY = guiTop + NEXT_Y;
        SccGui.clippedText(fontRendererObj, nextLine(c), guiLeft + 8, nextY, xSize - 16, SccGui.TEXT);
        String status = c.status();
        boolean warn = "incomplete".equals(status) || "blocked".equals(status)
            || "nopower".equals(status)
            || "nofilter".equals(status)
            || "hungry".equals(status);
        String hint = warn ? stateText(c, status) : hintLine(c);
        int hintColor = "incomplete".equals(status) || "blocked".equals(status) ? SccGui.BAD
            : (warn ? SccGui.WARN : SccGui.MUTED);
        @SuppressWarnings("unchecked")
        List<String> wrapped = fontRendererObj.listFormattedStringToWidth(hint, xSize - 16);
        hintMore = wrapped.size() > 2 ? hint : null;
        hintY = nextY + 11;
        if (hintMore != null) {
            wrapped = fontRendererObj
                .listFormattedStringToWidth(hint, xSize - 16 - fontRendererObj.getStringWidth("..."));
        }
        for (int i = 0; i < Math.min(2, wrapped.size()); i++) {
            fontRendererObj.drawString(wrapped.get(i), guiLeft + 8, nextY + 11 + i * 9, hintColor);
            if (i == 1 && hintMore != null) {
                fontRendererObj.drawString(
                    "...",
                    guiLeft + 8 + fontRendererObj.getStringWidth(wrapped.get(i)),
                    nextY + 11 + i * 9,
                    hintColor);
            }
        }
    }

    private void drawKeep(CradleCore c) {
        Stage keep = c.keepSeed();
        if (keep == null) {
            return;
        }
        int x = guiLeft + 74;
        int width = xSize - 74 - 6;
        int y = guiTop + ContainerStellarCradle.SLOTS_Y;
        SccGui.clippedText(
            fontRendererObj,
            CradleText.trf(
                "scc.gui.cradle.keep.line",
                "Keep: %s",
                CradleText.tr("scc.gui.cradle.stage." + keep.id(), keep.id())),
            x,
            y,
            width,
            0xFF000000 | (keep.colour() & 0xFFFFFF));
        String state = keepState(c);
        int color;
        if ("pulled".equals(state)) {
            color = SccGui.GOOD;
        } else if ("ordered".equals(state)) {
            color = SccGui.TEXT;
        } else if ("missing".equals(state) || "offline".equals(state)) {
            color = SccGui.WARN;
        } else if ("barrier".equals(state)) {
            color = SccGui.BAD;
        } else {
            color = SccGui.MUTED;
        }
        SccGui.clippedText(
            fontRendererObj,
            CradleText.tr("scc.gui.cradle.keep.short." + state, state),
            x,
            y + 9,
            width,
            color);
    }

    private static final class TimeText {

        static String time(long ticks) {
            if (ticks < 0L) {
                return "-";
            }
            long seconds = ticks / 20L;
            if (seconds >= 3600L) {
                return CradleText.trf("scc.gui.cradle.hm", "%sh %sm", seconds / 3600L, seconds % 3600L / 60L);
            }
            if (seconds >= 60L) {
                return CradleText.trf("scc.gui.cradle.m", "%s min", (seconds + 59L) / 60L);
            }
            return CradleText.trf("scc.gui.cradle.s", "%s s", seconds);
        }
    }

    private static String timeLine(CradleCore c) {
        switch (c.stage()) {
            case RED_DWARF:
            case YELLOW_STAR:
                return CradleText.trf("scc.gui.cradle.time.left", "%s left", TimeText.time(c.remaining()));
            case EMPTY:
                return CradleText.tr("scc.gui.cradle.time.none", "Waiting for a seed");
            case BLACK_HOLE:
                return c.feedRate() > 0
                    ? CradleText.trf("scc.gui.cradle.time.eating", "Eats %s per second", c.feedRate())
                    : CradleText
                        .trf("scc.gui.cradle.time.evaporates", "Evaporates in %s", TimeText.time(c.remaining()));
            case COLLAPSE:
                return CradleText.tr("scc.gui.cradle.time.collapse", "Falling inward...");
            case PULSAR:
                return CradleText.trf("scc.gui.cradle.time.spin", "Spin: %s %%", c.spinPercent());
            case IGNITING:
                return CradleText.trf("scc.gui.cradle.time.igniting", "Charging: %s %%", c.ignitePermille() / 10);
            case BLUE_GIANT:
                return CradleText.trf("scc.gui.cradle.time.nova", "Supernova in %s", TimeText.time(c.remaining()));
            case SUPERNOVA:
                return CradleText.trf("scc.gui.cradle.time.barrier", "Barrier: %s %%", c.barrierPermille() / 10);
            default:
                return "";
        }
    }

    private static String nextLine(CradleCore c) {
        if (c.stage() == Stage.PULSAR) {
            return CradleText.trf("scc.gui.cradle.next.pulsar", "Spin-down in %s", TimeText.time(c.remaining()));
        }
        if (c.stage() == Stage.IGNITING) {
            return CradleText.trf(
                "scc.gui.cradle.next.igniting",
                "Next: a %s is born",
                CradleText.tr(
                    "scc.gui.cradle.stage." + c.igniteTarget()
                        .id(),
                    c.igniteTarget()
                        .id()));
        }
        return CradleText.tr(
            "scc.gui.cradle.next." + c.stage()
                .id(),
            "");
    }

    private static String stateText(CradleCore c, String status) {
        if (c.isGreat()) {
            if ("incomplete".equals(status)) {
                return c.siteBlocked()
                    ? CradleText.tr("scc.gui.cradle.state.incomplete.overlap", "Another multiblock overlaps this one")
                    : CradleText.trf(
                        "scc.gui.cradle.state.incomplete.great",
                        "Incomplete: %s deck blocks and %s obelisks missing",
                        c.missingDecks(),
                        c.missingPillars());
            }
            if ("blocked".equals(status)) {
                return CradleText.trf(
                    "scc.gui.cradle.state.blocked.great",
                    "Blocked: %s blocks above the core must be free",
                    c.buildSize() >= 7 ? 4 : 3);
            }
        }
        return CradleText.tr("scc.gui.cradle.state." + status, status);
    }

    private static String hintLine(CradleCore c) {
        switch (c.stage()) {
            case RED_DWARF:
                return CradleText.tr("scc.gui.cradle.hint.red_dwarf", "Afterwards the cradle is empty again.");
            case YELLOW_STAR:
                return CradleText
                    .trf("scc.gui.cradle.hint.yellow_star", "Each Sun Core adds %s min.", c.shown("SunCore"));
            case EMPTY:
                return c.isGreat()
                    ? CradleText.trf("scc.gui.cradle.hint.empty.great", "Needs %s seeds of one kind.", c.mult())
                    : CradleText.tr("scc.gui.cradle.hint.empty", "Seeds come from the Star Forge.");
            case BLACK_HOLE:
                return CradleText.tr("scc.gui.cradle.hint.black_hole", "Choose its diet below.");
            case COLLAPSE:
                return CradleText.tr("scc.gui.cradle.hint.collapse", "Everything falls into one point.");
            case PULSAR:
                return CradleText.trf(
                    "scc.gui.cradle.hint.pulsar",
                    "Neutronium: +%s min spin. %s Dark Matter: collapse.",
                    c.shown("Neutronium"),
                    c.shown("DarkMatter"));
            case IGNITING:
                return CradleText.tr("scc.gui.cradle.hint.igniting", "The network pays the ignition charge.");
            case BLUE_GIANT:
                return CradleText.trf(
                    "scc.gui.cradle.hint.blue_giant",
                    "The coils will need %s FE from storage.",
                    StellarGear.fe(c.barrierNeed()));
            case SUPERNOVA:
                return CradleText
                    .trf("scc.gui.cradle.hint.supernova", "Held: %s Neutronium + a pulsar.", c.shown("Nova"));
            default:
                return "";
        }
    }

    private static String keepState(CradleCore c) {
        String note = c.keepNote();
        int split = note.indexOf('|');
        String head = split >= 0 ? note.substring(0, split) : note;
        if ("pulled".equals(head) || "ordered".equals(head)
            || "missing".equals(head)
            || "barrier".equals(head)
            || "offline".equals(head)) {
            return head;
        }
        return "ready";
    }

    private static String foodState(CradleCore c) {
        return c.orderFood() ? c.foodNote() : "";
    }

    private static String foodStateText(CradleCore c) {
        if (!c.orderFood()) {
            return CradleText.tr("scc.gui.state.off", "Off");
        }
        String note = c.foodNote();
        int split = note.indexOf('|');
        String state = split >= 0 ? note.substring(0, split) : note;
        String item = split >= 0 ? itemName(note.substring(split + 1)) : "";
        if ("ordered".equals(state) || "missing".equals(state) || "busy".equals(state)) {
            return CradleText.trf("scc.gui.cradle.food." + state, state + " %s", item);
        }
        if ("full".equals(state) || "stocked".equals(state)) {
            return CradleText.tr("scc.gui.cradle.food." + state, state);
        }
        return CradleText.tr("scc.gui.cradle.food.idle", "Waiting - only active for a hungry black hole");
    }

    private static String itemName(String id) {
        Item item = CradleItems.byId(id);
        return item == null ? id : new ItemStack(item, 1, 0).getDisplayName();
    }

    private List<String> keepTip(CradleCore c) {
        Stage keep = c.keepSeed();
        String state = keepState(c);
        String id = "";
        String note = c.keepNote();
        int split = note.indexOf('|');
        if (split >= 0) {
            id = note.substring(split + 1);
        }
        List<String> lines = new ArrayList<String>(3);
        lines.add(EnumChatFormatting.WHITE + CradleText.tr("scc.gui.cradle.keep", "Keep burning"));
        if ("barrier".equals(state)) {
            lines.add(
                EnumChatFormatting.AQUA + CradleText.trf(
                    "scc.gui.cradle.keep.barrier",
                    "Storage too low for the barrier (%s FE)",
                    StellarGear.fe(c.barrierNeed())));
        } else {
            lines.add(
                EnumChatFormatting.AQUA + CradleText.trf(
                    "scc.gui.cradle.keep." + state,
                    "%s",
                    id.isEmpty() ? CradleText.tr("scc.gui.state.off", "Off") : itemName(id)));
        }
        lines.add(EnumChatFormatting.GRAY + CradleText.tr("scc.gui.cradle.keep.tip", ""));
        if (keep == null) {
            lines.add(EnumChatFormatting.DARK_GRAY + CradleText.tr("scc.gui.state.off", "Off"));
        }
        return lines;
    }

    private List<String> hoverTip(CradleCore c, int mouseX, int mouseY) {
        int filter = filterAt(mouseX, mouseY);
        if (filter >= 0) {
            Item item = c.filter(filter);
            List<String> lines = new ArrayList<String>(3);
            if (item != null) {
                try {
                    lines.addAll(
                        new ItemStack(item, 1, 0).getTooltip(mc.thePlayer, mc.gameSettings.advancedItemTooltips));
                } catch (RuntimeException ignored) {
                    lines.add(new ItemStack(item, 1, 0).getDisplayName());
                }
                lines.add(
                    EnumChatFormatting.AQUA + (CradleCore.filterIsFluid(item)
                        ? CradleText.trf(
                            "scc.gui.cradle.diet.fluid",
                            "Its fluid is eaten: %s FE per 1,000 mB",
                            SccGui.num(c.shown("PerBucket")))
                        : CradleText.trf(
                            "scc.gui.cradle.diet.item",
                            "Eaten from the network: %s FE per item",
                            SccGui.num(c.shown("PerItem")))));
                lines.add(
                    EnumChatFormatting.DARK_GRAY + CradleText.tr("scc.gui.cradle.diet.clear", "Right-click to clear"));
            } else {
                lines.add(EnumChatFormatting.WHITE + CradleText.tr("scc.gui.cradle.diet", "Black hole diet"));
                lines.add(
                    EnumChatFormatting.GRAY + CradleText.trf(
                        "scc.gui.cradle.diet.tip",
                        "Click with an item to add it: %s FE per item, at most %s FE/t.",
                        SccGui.num(c.shown("PerItem")),
                        SccGui.num(c.shown("HoleMax"))));
            }
            return lines;
        }
        int keepX = guiLeft + 74;
        if (c.keepSeed() != null && mouseX >= keepX
            && mouseX < guiLeft + xSize - 6
            && mouseY >= guiTop + ContainerStellarCradle.SLOTS_Y
            && mouseY < guiTop + ContainerStellarCradle.SLOTS_Y + 18) {
            return keepTip(c);
        }
        int infoX = guiLeft + INFO_X;
        if (mouseX >= infoX && mouseX < guiLeft + xSize - 8
            && mouseY >= guiTop + VIEW_Y + 33
            && mouseY < guiTop + VIEW_Y + 43) {
            List<String> lines = new ArrayList<String>(2);
            lines.add(
                EnumChatFormatting.WHITE
                    + CradleText.tr("scc.gui.cradle.interference.title", "Gravitational interference"));
            lines.add(
                EnumChatFormatting.GRAY
                    + CradleText.tr("scc.gui.cradle.interference.tip", "Nearby cradles reduce each other's output."));
            return lines;
        }
        boolean overStage = mouseX >= guiLeft + 8 && mouseX < guiLeft + xSize - 8
            && mouseY >= guiTop + VIEW_Y
            && mouseY < guiTop + VIEW_Y + VIEW_H;
        if (overStage) {
            Stage stage = c.stage();
            List<String> lines = new ArrayList<String>(4);
            lines.add(EnumChatFormatting.WHITE + CradleText.tr("scc.gui.cradle.stage." + stage.id(), stage.id()));
            lines.add(EnumChatFormatting.GRAY + CradleText.tr("scc.gui.cradle.about." + stage.id(), ""));
            if (c.merged() && stage == Stage.BLACK_HOLE) {
                lines.add(
                    EnumChatFormatting.GOLD + CradleText.trf(
                        "scc.gui.cradle.merged",
                        "Has absorbed %s black holes: +%s FE/t limit, eats more (up to %s black holes)",
                        c.merges(),
                        String.format(
                            Locale.ROOT,
                            "%,d",
                            (long) c.merges()
                                * io.github.miguelsilvaporto.sccport.cradle.CradleConfig.holeMergeBonus()),
                        io.github.miguelsilvaporto.sccport.cradle.CradleConfig.holeMerges()));
            }
            lines.add(EnumChatFormatting.DARK_GRAY + CradleText.tr("scc.gui.cradle.output.tip", ""));
            return lines;
        }
        ItemStack carried = mc.thePlayer == null ? null : mc.thePlayer.inventory.getItemStack();
        if ((carried == null || carried.stackSize <= 0)) {
            net.minecraft.inventory.Slot slot = slotUnderMouse(mouseX, mouseY);
            if (slot != null && !slot.getHasStack() && slot.slotNumber >= 0 && slot.slotNumber < 3) {
                String key = slot.slotNumber == 0 ? "seed" : (slot.slotNumber == 1 ? "matter" : "output");
                List<String> lines = new ArrayList<String>(2);
                lines.add(EnumChatFormatting.WHITE + CradleText.tr("scc.gui.cradle.slot." + key, key));
                lines.add(EnumChatFormatting.GRAY + CradleText.tr("scc.gui.cradle.slot." + key + ".tip", ""));
                return lines;
            }
        }
        return null;
    }

    private int filterAt(int mouseX, int mouseY) {
        int left = guiLeft + ContainerStellarCradle.FILTER_X;
        int top = guiTop + ContainerStellarCradle.FILTER_Y;
        if (mouseX < left || mouseY < top || mouseY >= top + 18) {
            return -1;
        }
        int column = (mouseX - left) / 18;
        return column >= 0 && column < CradleCore.FILTER_SLOTS ? column : -1;
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (clickRail(mouseX, mouseY, mouseButton) || clickButtons(mouseX, mouseY, mouseButton)
            || handleWindowChromeClick(mouseX, mouseY, mouseButton)) {
            return;
        }
        int filter = filterAt(mouseX, mouseY);
        if (filter < 0) {
            super.mouseClicked(mouseX, mouseY, mouseButton);
            return;
        }
        ItemStack carried = mc.thePlayer == null ? null : mc.thePlayer.inventory.getItemStack();
        Item item = mouseButton != 1 && carried != null && carried.stackSize > 0 ? carried.getItem() : null;
        cradle.sendAction(CradleActions.ACTION_FILTER, filter, item == null ? "" : CradleItems.id(item));
    }

    private static List<String> lines(String... values) {
        List<String> list = new ArrayList<String>(values.length);
        for (String value : values) {
            if (value != null) {
                list.add(value);
            }
        }
        return list;
    }
}
