package io.github.miguelsilvaporto.sccport.forge.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.inventory.Slot;
import net.minecraft.util.EnumChatFormatting;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.forge.ContainerStarForge;
import io.github.miguelsilvaporto.sccport.forge.ForgeText;
import io.github.miguelsilvaporto.sccport.forge.StarForgeRules;
import io.github.miguelsilvaporto.sccport.forge.TileEntityStarForge;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.terminal.client.SccContainerScreen;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.StarFx;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/**
 * Star Forge window adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * {@code client/screen/StarForgeScreen.java}: 176x182, work/matter/output slots, two upgrade
 * slots with four pips each, animated core orb and progress bar drawn from the synced block
 * entity state.
 */
@SideOnly(Side.CLIENT)
public class GuiStarForge extends SccContainerScreen<ContainerStarForge> {

    private final ContainerStarForge forgeContainer;
    private final TileEntityStarForge tile;

    public GuiStarForge(ContainerStarForge container) {
        super(container);
        this.forgeContainer = container;
        this.tile = container.tile();
        this.xSize = ContainerStarForge.WIDTH;
        this.ySize = ContainerStarForge.HEIGHT;
        this.titleLabelX = 8;
        this.titleLabelY = 4;
    }

    private SccTier shownTier() {
        if (tile == null) {
            return SccTier.RED_DWARF;
        }
        return tile.phase() == TileEntityStarForge.Phase.CHARGE ? tile.tier() : tile.doneTier();
    }

    private int rgb() {
        SccTier tier = shownTier();
        return tier == null ? SccGui.ACCENT & 0xFFFFFF : tier.color() & 0xFFFFFF;
    }

    @Override
    protected String windowTitle() {
        return ForgeText.tr("scc.gui.forge.title", "Star Forge");
    }

    @Override
    protected int frameRgb() {
        return rgb();
    }

    @Override
    protected String frameBadge() {
        if (tile == null || tile.phase() != TileEntityStarForge.Phase.CHARGE) {
            return null;
        }
        return StellarGear.tierName(
            tile.tier()
                .ordinal());
    }

    @Override
    protected void drawWindowBackground(float partialTicks, int mouseX, int mouseY) {
        int base = rgb();
        SccGui.panel(guiLeft, guiTop, xSize, ySize, SccGui.BG);
        SccGui.header(guiLeft + 1, guiTop + 1, xSize - 2, 14);
        long seed = ((long) forgeContainer.posX() * 73856093L) ^ ((long) forgeContainer.posY() * 19349663L)
            ^ ((long) forgeContainer.posZ() * 83492791L);
        StarFx.stage(guiLeft + 7, guiTop + 18, xSize - 14, 64, base, seed);

        SccGui.slotsAround(guiLeft + ContainerStarForge.WORK_X, guiTop + ContainerStarForge.WORK_Y, 1, 1);
        SccGui.slotsAround(guiLeft + ContainerStarForge.MATTER_X, guiTop + ContainerStarForge.MATTER_Y, 1, 1);
        SccGui.slotsAround(guiLeft + ContainerStarForge.OUTPUT_X, guiTop + ContainerStarForge.OUTPUT_Y, 1, 1);
        SccGui.slotsAround(guiLeft + ContainerStarForge.UPGRADE_X, guiTop + ContainerStarForge.OVERCLOCK_Y, 1, 1);
        SccGui.slotsAround(guiLeft + ContainerStarForge.UPGRADE_X, guiTop + ContainerStarForge.REGULATOR_Y, 1, 1);
        drawUpgradePips(
            guiLeft + 12,
            guiTop + ContainerStarForge.OVERCLOCK_Y + 19,
            0xFFC98448,
            tile == null ? 0 : tile.overclock());
        drawUpgradePips(
            guiLeft + 12,
            guiTop + ContainerStarForge.REGULATOR_Y + 19,
            0xFF50C8B0,
            tile == null ? 0 : tile.regulator());

        SccGui.slotsAround(guiLeft + ContainerStarForge.INV_X, guiTop + ContainerStarForge.INV_Y, 9, 3);
        SccGui.slotsAround(guiLeft + ContainerStarForge.INV_X, guiTop + ContainerStarForge.HOTBAR_Y, 9, 1);

        drawCore(base);
        drawStatus();
    }

    private void drawUpgradePips(int x, int y, int color, int count) {
        int pips = Math.max(0, Math.min(StarForgeRules.MAX_UPGRADES, count));
        for (int i = 0; i < StarForgeRules.MAX_UPGRADES; i++) {
            int px = x + i * 4;
            SccGui.rect(px, y, px + 3, y + 2, i < pips ? color : 0xFF2A303C);
        }
    }

    private void drawCore(int base) {
        FontRenderer font = fontRendererObj;
        if (font == null) {
            return;
        }
        boolean charging = tile != null && tile.phase() == TileEntityStarForge.Phase.CHARGE;
        int ox = guiLeft + 90;
        int oy = guiTop + 50;
        int color = base;
        if (tile != null && !charging
            && tile.doneTick() > 0L
            && tile.doneEvent() != null
            && tile.doneEvent() != io.github.miguelsilvaporto.sccport.forge.ForgeRecipe.Event.NORMAL) {
            long elapsed = tile.getWorldObj() == null ? 999L
                : tile.getWorldObj()
                    .getTotalWorldTime() - tile.doneTick();
            if (elapsed >= 0L && elapsed < 14L) {
                color = StarFx.blend(color, 0xFFFFFF, 1.0F - (float) elapsed / 14.0F);
            }
        }

        // Four pylon markers around the orb; active ones get an arc and a stronger glow.
        int mask = tile == null ? 0 : tile.pylons();
        int[][] corners = { { -22, -17 }, { 22, -17 }, { 22, 17 }, { -22, 17 } };
        for (int i = 0; i < 4; i++) {
            int px = ox + corners[i][0];
            int py = oy + corners[i][1];
            boolean active = (mask & 1 << i) != 0;
            SccGui.rect(px - 1, py - 1, px + 2, py + 2, active ? 0xFF000000 | color : 0xFF2A303C);
            SccGui.rect(px - 2, py, px + 3, py + 1, active ? 0xFF000000 | color : 0xFF2A303C);
            if (active && charging) {
                StarFx.arc(ox, oy, 19, i * 250 + 16, i * 250 + 234, color, 0.75F);
            }
        }

        int permille = tile == null ? 0 : tile.chargePermille();
        float pulse = charging ? (float) Math.sin(StarFx.time() * 0.18F) * 0.9F
            : (float) Math.sin(StarFx.time() * 0.05F) * 0.4F;
        int radius = (int) Math.round((charging ? 3.0F + permille / 1000.0F * 7.0F : 2.0F) + pulse);
        StarFx.glow(ox, oy, radius + 10, color, charging ? 0.9F : 0.3F);
        StarFx.ring(ox, oy, 13, StarFx.argb(color, 0.42F));
        StarFx.disc(ox, oy, Math.max(1, radius), (charging ? 0xFF000000 : 0x90000000) | color);
        StarFx.disc(ox, oy, Math.max(1, radius * 2 / 3), 0xE0000000 | color);
        StarFx.disc(ox, oy, 1, 0xFFFFFFFF);

        SccGui.rect(guiLeft + 35 + 20, guiTop + 50, guiLeft + 35 + 26, guiTop + 51, 0xFF000000 | color);
        SccGui.rect(guiLeft + 35 + 26, guiTop + 50, guiLeft + 35 + 27, guiTop + 51, SccGui.BORDER);
        SccGui.rect(guiLeft + 118, guiTop + 50, guiLeft + 136, guiTop + 51, 0xFF000000 | color);
        StarFx.glassBar(guiLeft + 62, guiTop + 75, 56, 6, charging ? permille / 1000.0F : 0.0F, color);
    }

    private void drawStatus() {
        FontRenderer font = fontRendererObj;
        if (font == null) {
            return;
        }
        String status = tile == null ? "idle" : tile.status();
        String text = ForgeText.tr("scc.gui.forge.state." + status, status);
        SccGui.clippedText(font, text, guiLeft + 8, guiTop + 86, xSize - 16, statusColor(status));
    }

    private static int statusColor(String status) {
        if ("charging".equals(status)) {
            return SccGui.GOOD;
        }
        if ("incomplete".equals(status) || "nopylon".equals(status)
            || "blocked".equals(status)
            || "full".equals(status)
            || "nonetwork".equals(status)) {
            return SccGui.BAD;
        }
        if ("nopower".equals(status) || "nomatter".equals(status)) {
            return SccGui.WARN;
        }
        return SccGui.MUTED;
    }

    @Override
    protected void drawOverlay(int mouseX, int mouseY) {
        if (modalOpen()) {
            return;
        }
        List<String> lines = coreTooltip();
        int ox = guiLeft + 90;
        int oy = guiTop + 50;
        boolean overCore = mouseX >= ox - 28 && mouseX < ox + 28 && mouseY >= oy - 22 && mouseY < oy + 22;
        boolean overBar = mouseX >= guiLeft + 62 && mouseX < guiLeft + 118
            && mouseY >= guiTop + 74
            && mouseY < guiTop + 82;
        if (lines != null && (overCore || overBar)) {
            drawTooltip(lines, mouseX, mouseY);
            return;
        }
        Slot slot = slotUnderMouse(mouseX, mouseY);
        if (slot != null && !slot.getHasStack()) {
            int index = slot.slotNumber;
            if (index >= 0 && index < ContainerStarForge.MACHINE_SLOTS) {
                String key = index == 0 ? "work"
                    : index == 1 ? "matter" : index == 2 ? "output" : index == 3 ? "overclock" : "regulator";
                List<String> tips = new ArrayList<String>(2);
                tips.add(EnumChatFormatting.WHITE + ForgeText.tr("scc.gui.forge.slot." + key, key));
                tips.add(EnumChatFormatting.GRAY + ForgeText.tr("scc.gui.forge.slot." + key + ".tip", ""));
                drawTooltip(tips, mouseX, mouseY);
            }
        }
    }

    private List<String> coreTooltip() {
        if (tile == null) {
            return null;
        }
        List<String> lines = new ArrayList<String>();
        if (tile.phase() == TileEntityStarForge.Phase.CHARGE) {
            lines.add(
                EnumChatFormatting.WHITE + ForgeText.trf(
                    "scc.gui.forge.forging",
                    "Forging %sx to %s",
                    tile.sets(),
                    StellarGear.tierName(
                        tile.tier()
                            .ordinal())));
            lines.add(
                EnumChatFormatting.AQUA
                    + ForgeText.trf("scc.gui.forge.charge", "Charge: %s%%", tile.chargePermille() / 10));
            if (tile.event() != null
                && tile.event() != io.github.miguelsilvaporto.sccport.forge.ForgeRecipe.Event.NORMAL) {
                lines.add(
                    EnumChatFormatting.GOLD + ForgeText.tr(
                        "scc.gui.forge.event." + tile.event()
                            .id(),
                        tile.event()
                            .id()));
            }
        } else {
            lines.add(EnumChatFormatting.WHITE + ForgeText.tr("scc.gui.forge.core", "Star Forge core"));
        }
        lines
            .add(EnumChatFormatting.GRAY + ForgeText.trf("scc.gui.forge.pylons", "Pylons: %s of 4", tile.pylonCount()));
        if (tile.overclock() > 0 || tile.regulator() > 0) {
            lines.add(
                EnumChatFormatting.GOLD + ForgeText.trf(
                    "scc.gui.forge.upgrades",
                    "Overclock %s, Regulator %s - power %s%%",
                    tile.overclock(),
                    tile.regulator(),
                    tile.energyPercent()));
        }
        lines
            .add(EnumChatFormatting.DARK_GRAY + ForgeText.tr("scc.gui.forge.pylons.tip", "Each pylon charges faster."));
        return lines;
    }
}
