/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Breaking Calculator window, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/BreakingCalculatorScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.breaking.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.breaking.BlockBreakingCalculator;
import io.github.miguelsilvaporto.sccport.breaking.BreakingActionMessage;
import io.github.miguelsilvaporto.sccport.breaking.BreakingCalculatorMenu;
import io.github.miguelsilvaporto.sccport.breaking.BreakingChronon;
import io.github.miguelsilvaporto.sccport.breaking.BreakingClientState;
import io.github.miguelsilvaporto.sccport.breaking.BreakingFilters;
import io.github.miguelsilvaporto.sccport.breaking.BreakingNetwork;
import io.github.miguelsilvaporto.sccport.breaking.BreakingOverdrive;
import io.github.miguelsilvaporto.sccport.client.ItemUnderMouse;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.storage.ItemFilter;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccContainerScreen;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.StarFx;
import io.github.miguelsilvaporto.sccport.tier.BreakingGrade;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tier.TierUpgrades;

/** Client window of the Breaking Calculator. */
@SideOnly(Side.CLIENT)
public final class BreakingCalculatorScreen extends SccContainerScreen<BreakingCalculatorMenu>
    implements ItemUnderMouse {

    private static final int IMAGE_W = BreakingCalculatorMenu.WIDTH;
    private static final int IMAGE_H = BreakingCalculatorMenu.HEIGHT;
    private static final int STAGE_X = 7;
    private static final int STAGE_Y = 18;
    private static final int STAGE_W = 162;
    private static final int STAGE_H = 44;
    private static final int CONTROL_X = 7;
    private static final int CONTROL_Y = 122;
    private static final int CONTROL_W = 162;
    private static final int CONTROL_H = 14;
    private static final int RATE_COLOR = 0xFF9FB3C8;

    private final BreakingCalculatorMenu menu;
    private SccButton redstoneButton;
    private SccButton keepButton;
    private SccButton overdriveButton;
    private String railSignature = "";

    public BreakingCalculatorScreen(BreakingCalculatorMenu menu, InventoryPlayer inventory) {
        super(menu);
        this.menu = menu;
        this.xSize = IMAGE_W;
        this.ySize = IMAGE_H;
        this.titleLabelX = 8;
        this.titleLabelY = 4;
    }

    private World clientWorld() {
        if (mc != null && mc.theWorld != null) {
            return mc.theWorld;
        }
        return menu.world();
    }

    private BreakingClientState.Snapshot snapshot() {
        return BreakingClientState.get(clientWorld(), menu.x(), menu.y(), menu.z());
    }

    private SccTier tier() {
        BreakingClientState.Snapshot state = snapshot();
        if (state != null && state.tier() != null) {
            return state.tier();
        }
        World world = clientWorld();
        if (world != null && world.blockExists(menu.x(), menu.y(), menu.z())) {
            Block block = world.getBlock(menu.x(), menu.y(), menu.z());
            if (block instanceof BlockBreakingCalculator) {
                return ((BlockBreakingCalculator) block).tier();
            }
        }
        return SccTier.BASIC;
    }

    private BreakingGrade grade() {
        return BreakingGrade.of(tier());
    }

    private int bonusFortune() {
        BreakingClientState.Snapshot state = snapshot();
        return state == null ? grade().bonusFortune() : state.bonusFortune();
    }

    private boolean toolWears() {
        BreakingClientState.Snapshot state = snapshot();
        return state == null ? grade() != BreakingGrade.SINGULARITY : state.toolWears();
    }

    private String status() {
        BreakingClientState.Snapshot state = snapshot();
        return state == null ? "" : state.status();
    }

    private int redstone() {
        BreakingClientState.Snapshot state = snapshot();
        return state == null ? 0 : state.redstone();
    }

    private boolean keepTool() {
        BreakingClientState.Snapshot state = snapshot();
        return state == null || state.keepTool();
    }

    private boolean overdriveOn() {
        BreakingClientState.Snapshot state = snapshot();
        return state != null && state.overdriveOn();
    }

    private boolean overdriveVisible() {
        BreakingClientState.Snapshot state = snapshot();
        if (state != null) {
            return state.overdriveVisible();
        }
        return BreakingOverdrive.available(grade()) && BreakingChronon.obtainable();
    }

    private int odStep() {
        BreakingClientState.Snapshot state = snapshot();
        return state == null ? 0 : state.odStep();
    }

    private boolean odStarved() {
        BreakingClientState.Snapshot state = snapshot();
        return state != null && state.odStarved();
    }

    private double baseRate() {
        BreakingClientState.Snapshot state = snapshot();
        if (state != null && state.baseRate() > 0.0D) {
            return state.baseRate();
        }
        return grade().blocksPerSecond();
    }

    private double rate() {
        BreakingClientState.Snapshot state = snapshot();
        if (state != null && state.rate() > 0.0D) {
            return state.rate();
        }
        return baseRate();
    }

    private int overdriveMax() {
        BreakingClientState.Snapshot state = snapshot();
        return state == null ? ControllerConfig.get()
            .overdriveMax() : state.overdriveMax();
    }

    private int rampSeconds() {
        BreakingClientState.Snapshot state = snapshot();
        return state == null ? ControllerConfig.get()
            .overdriveRampSeconds() : state.rampSeconds();
    }

    private int cost(int step) {
        BreakingClientState.Snapshot state = snapshot();
        if (state != null) {
            return state.cost(step);
        }
        return ControllerConfig.get()
            .overdriveCost(step);
    }

    private String filter(int slot) {
        BreakingClientState.Snapshot state = snapshot();
        if (state == null) {
            return null;
        }
        return state.filter(slot);
    }

    private static String tr(String key) {
        return StatCollector.translateToLocal(key);
    }

    private static String tr(String key, Object... args) {
        return StatCollector.translateToLocalFormatted(key, args);
    }

    private static String shown(double value) {
        return BreakingOverdrive.shown(value);
    }

    @Override
    protected boolean hasRail() {
        return true;
    }

    @Override
    protected String windowTitle() {
        return tr("scc.gui.breaking.title");
    }

    @Override
    protected int frameRgb() {
        SccTier current = tier();
        if (current == null || current == SccTier.BASIC) {
            return 0xE0A63A;
        }
        return current.color();
    }

    @Override
    protected String frameBadge() {
        SccTier current = tier();
        return current == null ? null : TierUpgrades.tierName(current);
    }

    @Override
    public void initGui() {
        super.initGui();
        railSignature = "";
        clearRail();
        buildRail();
    }

    private void buildRail() {
        String signature = (toolWears() ? "1" : "0") + ":" + (overdriveVisible() ? "1" : "0");
        if (signature.equals(railSignature) && redstoneButton != null) {
            return;
        }
        railSignature = signature;
        clearRail();
        redstoneButton = rail(new SccButton("", () -> sendAction(BreakingActionMessage.CYCLE_REDSTONE, 0, "")));
        keepButton = toolWears()
            ? rail(new SccButton("", () -> sendAction(BreakingActionMessage.TOGGLE_KEEP_TOOL, 0, "")))
            : null;
        overdriveButton = overdriveVisible()
            ? rail(new SccButton("", () -> sendAction(BreakingActionMessage.TOGGLE_OVERDRIVE, 0, "")))
            : null;
        updateButtons();
    }

    private void updateButtons() {
        if (redstoneButton == null) {
            return;
        }
        int rs = redstone();
        redstoneButton.icon(rs == 1 ? "rs_high" : rs == 2 ? "rs_low" : "rs_ignore");
        redstoneButton.describe(
            tr("scc.gui.redstone.title"),
            tr("scc.gui.redstone.state." + rs),
            tr("scc.gui.transfer.redstone.tip"));
        redstoneButton.active(true);
        if (keepButton != null) {
            boolean on = keepTool();
            keepButton.icon("keep_tool", on);
            keepButton.selected(on);
            keepButton.describe(
                tr("scc.gui.breaking.keep"),
                tr(on ? "scc.gui.state.on" : "scc.gui.state.off"),
                tr("scc.gui.breaking.keep.tip"));
            keepButton.active(true);
        }
        if (overdriveButton != null) {
            boolean on = overdriveOn();
            int step = odStep();
            overdriveButton.icon("clock", on);
            overdriveButton.selected(on);
            String state;
            if (!on) {
                state = tr("scc.gui.state.off");
            } else if (odStarved()) {
                state = tr("scc.gui.breaking.overdrive.starved");
            } else if (step > 0) {
                state = tr(
                    "scc.gui.breaking.overdrive.state",
                    Integer.valueOf(step),
                    Integer.valueOf(BreakingOverdrive.STEPS),
                    shown(rate()),
                    Integer.valueOf(cost(step)));
            } else {
                state = tr("scc.gui.breaking.overdrive.base");
            }
            String costs = cost(1) + " / " + cost(2) + " / " + cost(3) + " / " + cost(4);
            overdriveButton.describe(
                tr("scc.gui.breaking.overdrive.title"),
                state,
                tr("scc.gui.breaking.overdrive.tip", Integer.valueOf(rampSeconds()), shown(overdriveMax()), costs));
            overdriveButton.active(true);
        }
    }

    private void sendAction(int action, int slot, String entry) {
        BreakingNetwork.sendAction(menu.x(), menu.y(), menu.z(), action, slot, entry);
    }

    @Override
    protected void drawWindowBackground(float partialTicks, int mouseX, int mouseY) {
        buildRail();
        updateButtons();
        int left = guiLeft;
        int top = guiTop;
        SccGui.panel(left, top, IMAGE_W, IMAGE_H, SccGui.BG);
        SccGui.header(left + 1, top + 1, IMAGE_W - 2, 14);

        int rgb = frameRgb() & 0xFFFFFF;
        int stageX = left + STAGE_X;
        int stageY = top + STAGE_Y;
        long seed = (long) menu.x() * 3129871L ^ (long) menu.z() * 116129781L ^ (long) menu.y() * 31L;
        StarFx.stage(stageX, stageY, STAGE_W, STAGE_H, rgb, seed);
        drawStage(stageX, stageY, rgb);

        SccGui.slotsAround(left + 14, top + 32, 1, 1);
        SccGui.slotsAround(left + BreakingCalculatorMenu.FILTER_X, top + BreakingCalculatorMenu.FILTER_Y, 9, 3);
        SccGui.inset(left + CONTROL_X, top + CONTROL_Y, CONTROL_W, CONTROL_H);
        SccGui.slotsAround(left + 8, top + BreakingCalculatorMenu.INV_Y, 9, 3);
        SccGui.slotsAround(left + 8, top + BreakingCalculatorMenu.HOTBAR_Y, 9, 1);

        drawFilterIcons(left, top);
    }

    private void drawStage(int stageX, int stageY, int rgb) {
        int midY = stageY + STAGE_H / 2;
        int centerX = stageX + STAGE_W / 2;
        float time = StarFx.time();
        boolean working = "working".equals(status());
        boolean wornOut = !toolWears();
        float pulse = working ? 0.65F + 0.35F * (float) Math.sin(time * 0.2F) : 0.25F;

        // The tool slot itself is at the left side of the stage; its frame is drawn above.
        StarFx.ring(stageX + 15, midY, 12, StarFx.argb(rgb, 0.30F));

        ItemStack filterIcon = firstAllowedFilter();
        StarFx.glow(centerX, midY, wornOut ? 9 : 14, wornOut ? 0xE07BF0 : rgb, pulse);
        StarFx.ring(centerX, midY, 12, StarFx.argb(rgb, 0.4F));
        StarFx.ring(centerX, midY, 8, StarFx.argb(rgb, 0.25F));
        if (filterIcon != null) {
            RenderHelper.enableGUIStandardItemLighting();
            try {
                GL11.glPushMatrix();
                GL11.glTranslatef(centerX - 8.0F, midY - 8.0F, 0.0F);
                GL11.glScalef(1.5F, 1.5F, 1.0F);
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 0.9F);
                itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), filterIcon, 0, 0);
                GL11.glPopMatrix();
            } finally {
                RenderHelper.disableStandardItemLighting();
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            }
        } else {
            for (int dx = -6; dx <= 6; dx += 3) {
                SccGui.rect(centerX + dx, midY - 6, centerX + dx + 2, midY - 5, StarFx.argb(0x8A95A8, 0.55F));
                SccGui.rect(centerX + dx, midY + 6, centerX + dx + 2, midY + 7, StarFx.argb(0x8A95A8, 0.55F));
            }
        }
        if (working) {
            int span = 11;
            float sweep = (time * 0.08F) % 1.0F;
            StarFx.arc(centerX, midY, span, sweep * 0.8F, sweep * 0.8F + 0.28F, rgb, 0.9F);
            for (int i = 0; i < 3; i++) {
                double angle = i * Math.PI * 2.0D / 3.0D + time * 0.06D;
                int x = centerX + (int) Math.round(Math.cos(angle) * 14.0D);
                int y = midY + (int) Math.round(Math.sin(angle) * 9.0D);
                SccGui.rect(x, y, x + 2, y + 2, StarFx.argb(0xFFFFFF, 0.7F));
            }
        }

        String count = "+" + grade().configuredBlocks();
        text().centered(count, centerX - 20, stageY + STAGE_H - 12, 40, SccGui.ACCENT);

        // Rotating tool preview on the right side of the stage.
        ItemStack tool = menu.getSlot(0) == null ? null
            : menu.getSlot(0)
                .getStack();
        int toolX = stageX + STAGE_W - 25;
        StarFx.glow(toolX, midY, 11, rgb, working ? 0.8F : 0.3F);
        StarFx.ring(toolX, midY, 10, StarFx.argb(rgb, 0.30F));
        if (tool != null) {
            RenderHelper.enableGUIStandardItemLighting();
            try {
                GL11.glPushMatrix();
                GL11.glTranslatef(toolX, midY, 0.0F);
                if (working) {
                    GL11.glRotatef((time * 3.5F) % 360.0F, 0.0F, 0.0F, 1.0F);
                }
                GL11.glScalef(0.8F, 0.8F, 1.0F);
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), tool, -8, -8);
                GL11.glPopMatrix();
            } finally {
                RenderHelper.disableStandardItemLighting();
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            }
        }

        int bonus = bonusFortune();
        String fortuneLabel = tr("scc.gui.breaking.fortune_short");
        text().right(fortuneLabel, stageX + STAGE_W - 4, stageY + 4, 56, SccGui.MUTED);
        String fortuneValue = bonus > 0 ? "+" + bonus : "-";
        text().right(fortuneValue, stageX + STAGE_W - 4, stageY + 14, 56, bonus > 0 ? SccGui.ACCENT : SccGui.MUTED);
    }

    private ItemStack firstAllowedFilter() {
        BreakingClientState.Snapshot state = snapshot();
        if (state == null) {
            return null;
        }
        for (int i = 0; i < BreakingFilters.SLOTS; i++) {
            String entry = state.filter(i);
            if (entry == null || ItemFilter.denied(entry)) {
                continue;
            }
            ItemStack icon = BreakingFilters.iconStack(entry);
            if (icon != null) {
                return icon;
            }
        }
        return null;
    }

    private void drawFilterIcons(int left, int top) {
        BreakingClientState.Snapshot state = snapshot();
        if (state == null) {
            return;
        }
        RenderHelper.enableGUIStandardItemLighting();
        try {
            for (int slot = 0; slot < BreakingFilters.SLOTS; slot++) {
                String entry = state.filter(slot);
                if (entry == null) {
                    continue;
                }
                ItemStack icon = BreakingFilters.iconStack(entry);
                if (icon == null || icon.getItem() == null) {
                    continue;
                }
                int col = slot % 9;
                int row = slot / 9;
                int x = left + BreakingCalculatorMenu.FILTER_X + col * 18;
                int y = top + BreakingCalculatorMenu.FILTER_Y + row * 18;
                boolean denied = ItemFilter.denied(entry);
                GL11.glColor4f(1.0F, 1.0F, 1.0F, denied ? 0.55F : 0.75F);
                itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), icon, x + 1, y + 1);
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                if (denied) {
                    drawDeny(x, y);
                }
                if (BreakingFilters.tagPattern(entry) != null) {
                    SccGui.rectAmongItems(x + 1, y + 1, x + 8, y + 8, SccGui.BADGE_BG);
                    fontRendererObj.drawString("#", x + 3, y + 2, SccGui.BADGE_EXACT, false);
                } else {
                    SccGui.rectAmongItems(x + 10, y + 10, x + 17, y + 17, SccGui.BADGE_BG);
                    fontRendererObj.drawString("=", x + 12, y + 10, SccGui.BADGE_EXACT, false);
                }
            }
        } finally {
            RenderHelper.disableStandardItemLighting();
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    private static void drawDeny(int x, int y) {
        for (int i = 0; i < 4; i++) {
            SccGui.rectAmongItems(x + 1 + i, y + 1 + i, x + 3 + i, y + 3 + i, SccGui.BAD);
            SccGui.rectAmongItems(x + 7 - i, y + 1 + i, x + 9 - i, y + 3 + i, SccGui.BAD);
        }
    }

    @Override
    protected void drawWindowForeground(int mouseX, int mouseY) {
        super.drawWindowForeground(mouseX, mouseY);
        String rateText;
        int rateColor;
        boolean working = "working".equals(status());
        boolean starved = odStarved();
        if (overdriveVisible() && overdriveOn() && odStep() > 0) {
            if (starved) {
                rateText = tr("scc.gui.breaking.rate.starved", shown(rate()));
                rateColor = SccGui.WARN;
            } else {
                rateText = tr("scc.gui.breaking.rate.od", shown(rate()), Integer.valueOf(cost(odStep())));
                rateColor = working ? SccGui.ACCENT : RATE_COLOR;
            }
        } else {
            double shownRate = overdriveVisible() ? rate() : baseRate();
            rateText = tr("scc.gui.breaking.rate", shown(shownRate));
            rateColor = working ? SccGui.ACCENT : RATE_COLOR;
        }
        int rateY = BreakingCalculatorMenu.STATUS_Y + 3;
        int rateWidth = fontRendererObj == null ? 0 : fontRendererObj.getStringWidth(rateText);
        if (fontRendererObj != null && !rateText.isEmpty()) {
            text().right(rateText, IMAGE_W - 8, rateY, Math.max(0, IMAGE_W - 24), rateColor);
        }
        String rawStatus = status();
        String statusText = rawStatus.isEmpty() ? "" : tr("scc.gui.breaking.state." + rawStatus);
        int color = colourOf(rawStatus);
        int dotColor = color & 0xFFFFFF;
        int pulse = working ? (int) (140 + 115 * (0.5D + 0.5D * Math.sin(StarFx.time() * 0.25D))) : 255;
        SccGui.rect(10, rateY + 1, 13, rateY + 4, 0xFF000000 | dotColor);
        if (pulse != 255) {
            SccGui.rect(10, rateY + 1, 13, rateY + 4, (pulse << 24) | dotColor);
        }
        if (!statusText.isEmpty()) {
            int maxStatus = Math.max(0, (IMAGE_W - 8 - rateWidth - 5) - 19);
            text().text(statusText, 19, rateY, maxStatus, color);
        }
    }

    private static int colourOf(String status) {
        if ("working".equals(status)) {
            return SccGui.GOOD;
        }
        if ("full".equals(status) || "notool".equals(status) || "nooutput".equals(status) || "broken".equals(status)) {
            return SccGui.BAD;
        }
        if ("noenergy".equals(status) || "redstone".equals(status) || "spent".equals(status) || "shed".equals(status)) {
            return SccGui.WARN;
        }
        return SccGui.MUTED;
    }

    @Override
    public ItemStack itemUnderMouse(int mouseX, int mouseY) {
        int slot = filterAt(mouseX, mouseY);
        if (slot < 0) {
            return null;
        }
        String entry = filter(slot);
        if (entry == null) {
            return null;
        }
        ItemStack icon = BreakingFilters.iconStack(entry);
        return icon != null && icon.getItem() != null ? icon.copy() : null;
    }

    private int filterAt(int mouseX, int mouseY) {
        int originX = guiLeft + BreakingCalculatorMenu.FILTER_X;
        int originY = guiTop + BreakingCalculatorMenu.FILTER_Y;
        int col = (mouseX - originX) / 18;
        int row = (mouseY - originY) / 18;
        if (mouseX < originX || mouseY < originY || col < 0 || col >= 9 || row < 0 || row >= 3) {
            return -1;
        }
        return row * 9 + col;
    }

    private boolean overStage(int mouseX, int mouseY) {
        return mouseX >= guiLeft + STAGE_X && mouseX < guiLeft + STAGE_X + STAGE_W
            && mouseY >= guiTop + STAGE_Y
            && mouseY < guiTop + STAGE_Y + STAGE_H;
    }

    @Override
    protected void drawOverlay(int mouseX, int mouseY) {
        if (!modalOpen() && drawRailTooltip(mouseX, mouseY)) {
            return;
        }
        int slot = filterAt(mouseX, mouseY);
        if (slot >= 0) {
            List<String> lines = filterTooltip(slot);
            if (lines != null && !lines.isEmpty()) {
                drawTooltip(lines, mouseX, mouseY);
                return;
            }
        }
        if (overStage(mouseX, mouseY)) {
            drawTooltip(stageTooltip(), mouseX, mouseY);
        }
    }

    private List<String> filterTooltip(int slot) {
        String entry = filter(slot);
        ItemStack carried = mc == null || mc.thePlayer == null ? null : mc.thePlayer.inventory.getItemStack();
        if (entry == null || entry.isEmpty()) {
            if (carried == null || carried.stackSize <= 0 || carried.getItem() == null) {
                List<String> lines = new ArrayList<String>(2);
                lines.add("\u00a77" + tr("scc.gui.connector.filter.empty"));
                lines.add("\u00a78" + tr("scc.gui.connector.filter.empty.tip"));
                return lines;
            }
            return null;
        }
        List<String> lines = new ArrayList<String>(6);
        ItemStack icon = BreakingFilters.iconStack(entry);
        lines.add("\u00a7f" + (icon == null ? entry : icon.getDisplayName()));
        String tag = BreakingFilters.tagPattern(entry);
        if (tag != null) {
            lines.add("\u00a7e#" + tag);
        } else {
            lines.add("\u00a76" + tr("scc.gui.connector.filter"));
        }
        if (ItemFilter.denied(entry)) {
            lines.add("\u00a7c" + tr("scc.gui.connector.filter.deny"));
        }
        lines.add("\u00a78" + tr("scc.gui.connector.filter.deny.tip"));
        lines.add("\u00a78" + tr("scc.gui.connector.filter.scroll"));
        lines.add("\u00a78" + tr("scc.gui.connector.filter.clear"));
        return lines;
    }

    private List<String> stageTooltip() {
        List<String> lines = new ArrayList<String>(3);
        String tierName = TierUpgrades.tierName(tier());
        lines.add("\u00a7f" + tr("scc.gui.breaking.title") + (tierName.isEmpty() ? "" : " - " + tierName));
        lines.add("\u00a7b" + tr(toolWears() ? "scc.gui.breaking.tool.wears" : "scc.gui.breaking.tool"));
        int bonus = bonusFortune();
        if (bonus > 0) {
            lines.add("\u00a77" + tr("scc.gui.breaking.bonus", Integer.valueOf(bonus)));
        } else {
            lines.add("\u00a77" + tr("scc.gui.breaking.nobonus"));
        }
        return lines;
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        int slot = filterAt(mouseX, mouseY);
        if (slot >= 0) {
            clickFilter(slot, mouseButton);
            return;
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    private void clickFilter(int slot, int mouseButton) {
        String current = filter(slot);
        if (mouseButton == 1) {
            if (current != null) {
                sendAction(BreakingActionMessage.SET_FILTER, slot, "");
            }
            return;
        }
        if (mouseButton != 0) {
            return;
        }
        if (isShiftKeyDown()) {
            if (current != null) {
                sendAction(BreakingActionMessage.SET_FILTER, slot, ItemFilter.flip(current));
            }
            return;
        }
        ItemStack carried = mc == null || mc.thePlayer == null ? null : mc.thePlayer.inventory.getItemStack();
        if (carried == null) {
            io.github.miguelsilvaporto.sccport.logic.client.ItemPick.open(this, stack -> {
                String chosen = BreakingFilters.entryForStack(stack);
                if (chosen != null) {
                    sendAction(BreakingActionMessage.SET_FILTER, slot, chosen);
                }
            });
            return;
        }
        if (carried.stackSize <= 0 || carried.getItem() == null || !BreakingFilters.isBlockItem(carried)) {
            return;
        }
        String entry = BreakingFilters.entryForStack(carried);
        if (entry != null) {
            sendAction(BreakingActionMessage.SET_FILTER, slot, entry);
        }
    }

    @Override
    public void handleMouseInput() {
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && mc != null) {
            int mouseX = Mouse.getEventX() * width / mc.displayWidth;
            int mouseY = height - Mouse.getEventY() * height / mc.displayHeight - 1;
            int slot = filterAt(mouseX, mouseY);
            if (slot >= 0) {
                String current = filter(slot);
                if (current != null) {
                    ItemStack icon = BreakingFilters.iconStack(current);
                    int direction = wheel < 0 ? -1 : 1;
                    String next = BreakingFilters.cycleTag(icon, current, direction);
                    if (next != null && !next.equals(current)) {
                        sendAction(BreakingActionMessage.SET_FILTER, slot, next);
                    }
                    return;
                }
            }
        }
        super.handleMouseInput();
    }

    @Override
    public void onGuiClosed() {
        BreakingClientState.remove(clientWorld(), menu.x(), menu.y(), menu.z());
        super.onGuiClosed();
    }
}
