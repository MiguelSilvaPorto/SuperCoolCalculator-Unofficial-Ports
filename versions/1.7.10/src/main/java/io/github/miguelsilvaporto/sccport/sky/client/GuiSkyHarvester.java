/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Window layout adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file de/scc/calculator/client/screen/SkyHarvesterScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sky.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.ModNetwork;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.sky.Conjunctions;
import io.github.miguelsilvaporto.sccport.sky.ContainerSkyHarvester;
import io.github.miguelsilvaporto.sccport.sky.LensItem;
import io.github.miguelsilvaporto.sccport.sky.LensStats;
import io.github.miguelsilvaporto.sccport.sky.Photons;
import io.github.miguelsilvaporto.sccport.sky.SkyConfig;
import io.github.miguelsilvaporto.sccport.sky.SkyHarvesterCore;
import io.github.miguelsilvaporto.sccport.sky.SkyObject;
import io.github.miguelsilvaporto.sccport.sky.SkyText;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccContainerScreen;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.StarFx;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

@SideOnly(Side.CLIENT)
public class GuiSkyHarvester extends SccContainerScreen<ContainerSkyHarvester> {

    private static final int MAP_R = 28;
    private static final int STAGE_X = 7;
    private static final int STAGE_Y = 18;
    private static final int STAGE_W = 162;
    private static final int STAGE_H = 63;

    private final ContainerSkyHarvester harvesterContainer;
    private SccButton modeButton;
    private SccButton beamsButton;
    private boolean lastPhoton;
    private boolean lastHidden;
    private boolean lastAllowed;
    private boolean buttonsBuilt;
    private boolean lensTabExpanded;

    public GuiSkyHarvester(ContainerSkyHarvester container) {
        super(container);
        this.harvesterContainer = container;
        this.xSize = 176;
        this.ySize = 198;
        this.titleLabelX = 8;
        this.titleLabelY = 4;
    }

    @Override
    protected boolean hasRail() {
        return true;
    }

    @Override
    protected String windowTitle() {
        return SkyText.tr("scc.gui.harvester.title", "Sky Harvester");
    }

    private LensItem lens() {
        if (inventorySlots == null || inventorySlots.inventorySlots == null
            || inventorySlots.inventorySlots.isEmpty()) {
            return null;
        }
        Slot slot = (Slot) inventorySlots.inventorySlots.get(SkyHarvesterCore.SLOT_LENS);
        ItemStack stack = slot == null ? null : slot.getStack();
        return stack != null && stack.getItem() instanceof LensItem ? (LensItem) stack.getItem() : null;
    }

    private int rgb() {
        LensItem lens = lens();
        if (lens == null) {
            return SccGui.ACCENT & 0xFFFFFF;
        }
        return lens.tier()
            .color() & 0xFFFFFF;
    }

    @Override
    protected int frameRgb() {
        return rgb();
    }

    @Override
    protected String frameBadge() {
        LensItem lens = lens();
        return lens == null ? null
            : StellarGear.tierName(
                lens.tier()
                    .ordinal());
    }

    private String status() {
        return harvesterContainer == null ? "nolens" : harvesterContainer.clientStatus;
    }

    private int beams() {
        return harvesterContainer == null ? 0 : harvesterContainer.clientBeams;
    }

    private boolean photon() {
        return harvesterContainer != null && harvesterContainer.clientPhoton;
    }

    private boolean working() {
        String status = status();
        return beams() != 0 && ("harvesting".equals(status) || "photons".equals(status) || "blind".equals(status));
    }

    private long dayTime() {
        Minecraft mc = Minecraft.getMinecraft();
        return mc != null && mc.theWorld != null ? mc.theWorld.getWorldTime() : 0L;
    }

    private double turn(float partialTicks) {
        Minecraft mc = Minecraft.getMinecraft();
        return mc != null && mc.theWorld != null ? SkyObject.turn(mc.theWorld.getWorldTime(), partialTicks) : 0.0D;
    }

    @Override
    public void initGui() {
        super.initGui();
        buttonsBuilt = false;
        rebuildButtons();
    }

    private void rebuildButtons() {
        clearRail();
        modeButton = new SccButton("", new Runnable() {

            @Override
            public void run() {
                harvesterContainer.sendAction(ContainerSkyHarvester.BUTTON_PHOTON, 0);
            }
        });
        beamsButton = new SccButton("", new Runnable() {

            @Override
            public void run() {
                harvesterContainer.sendAction(ContainerSkyHarvester.BUTTON_BEAMS, 0);
            }
        });
        rail(modeButton);
        rail(beamsButton);
        buttonsBuilt = true;
        syncButtons();
    }

    private void syncButtons() {
        if (!buttonsBuilt || harvesterContainer == null) {
            return;
        }
        boolean isPhoton = photon();
        boolean hidden = harvesterContainer.clientBeamsHidden;
        boolean allowed = Photons.allowed();
        lastPhoton = isPhoton;
        lastHidden = hidden;
        lastAllowed = allowed;
        if (modeButton != null) {
            modeButton.icon(isPhoton ? "photon" : "matter", isPhoton);
            modeButton.active(isPhoton || allowed);
            List<String> lines = new ArrayList<String>(3);
            lines.add(EnumChatFormatting.WHITE + SkyText.tr("scc.gui.harvester.mode.title", "Mode"));
            lines.add(
                EnumChatFormatting.AQUA + SkyText.tr(
                    isPhoton ? "scc.gui.harvester.mode.photons" : "scc.gui.harvester.mode.matter",
                    isPhoton ? "Photons" : "Matter"));
            lines.add(
                EnumChatFormatting.GRAY + SkyText.tr(
                    !isPhoton && !allowed ? "scc.gui.harvester.mode.off" : "scc.gui.harvester.mode.tip",
                    !isPhoton && !allowed ? "Photon mode is off on this server."
                        : "Photon mode turns sky light into FE instead of collecting matter."));
            modeButton.tipLines(lines);
        }
        if (beamsButton != null) {
            boolean shown = !hidden;
            beamsButton.icon("eye", shown);
            beamsButton.selected(shown);
            List<String> lines = new ArrayList<String>(3);
            lines.add(EnumChatFormatting.WHITE + SkyText.tr("scc.gui.harvester.beamshow.title", "Show beams"));
            lines.add(
                EnumChatFormatting.AQUA + SkyText.tr(
                    shown ? "scc.gui.harvester.beamshow.on" : "scc.gui.harvester.beamshow.off",
                    shown ? "Shown" : "Hidden"));
            lines.add(
                EnumChatFormatting.GRAY
                    + SkyText.tr("scc.gui.harvester.beamshow.tip", "Hides only this harvester's own beams for you."));
            beamsButton.tipLines(lines);
        }
    }

    @Override
    protected void drawWindowBackground(float partialTicks, int mouseX, int mouseY) {
        if (harvesterContainer == null) {
            return;
        }
        if (!buttonsBuilt || lastPhoton != photon()
            || lastHidden != harvesterContainer.clientBeamsHidden
            || lastAllowed != Photons.allowed()) {
            syncButtons();
        }
        LensItem lens = lens();
        int base = rgb();
        SccGui.panel(guiLeft, guiTop, xSize, ySize, SccGui.BG);
        SccGui.header(guiLeft + 1, guiTop + 1, xSize - 2, 14);
        long seed = ((long) guiLeft * 73856093L) ^ ((long) guiTop * 19349663L)
            ^ (lens == null ? 0L
                : lens.tier()
                    .ordinal());
        StarFx.stage(guiLeft + STAGE_X, guiTop + STAGE_Y, STAGE_W, STAGE_H, base, seed);

        int lensX = guiLeft + ContainerSkyHarvester.SLOT_LENS_X;
        int lensY = guiTop + ContainerSkyHarvester.SLOT_LENS_Y;
        drawLensMount(lensX + 8, lensY + 8, lens);
        SccGui.slotsAround(lensX, lensY, 1, 1);
        for (int i = 0; i < 5; i++) {
            SccGui.slotsAround(
                guiLeft + ContainerSkyHarvester.SLOT_OUTPUT_X + i * 20,
                guiTop + ContainerSkyHarvester.SLOT_OUTPUT_Y,
                1,
                1);
        }
        SccGui.slotsAround(guiLeft + 8, guiTop + 116, 9, 3);
        SccGui.slotsAround(guiLeft + 8, guiTop + 174, 9, 1);
        drawSkyMap(lens, partialTicks);
        drawBars(lens);
        drawLabels(lens, base);
    }

    private void drawLensMount(int cx, int cy, LensItem lens) {
        boolean active = working();
        int color = lens == null ? 0x4A5364
            : (photon() ? 0xFFE8FF
                : lens.tier()
                    .color() & 0xFFFFFF);
        float time = StarFx.time();
        if (lens != null) {
            StarFx.glow(cx, cy, 18, color, active ? 0.9F + 0.1F * (float) Math.sin(time * 0.15F) : 0.35F);
        }
        StarFx.disc(cx, cy, 13, 0xC0000000 | SccGui.BG);
        StarFx.ring(cx, cy, 13, StarFx.argb(color, lens == null ? 0.25F : 0.5F));
        if (active) {
            float phase = time * 0.015F % 1.0F;
            StarFx.arc(cx, cy, 13, phase, phase + 0.35F, color, 0.95F);
            StarFx.arc(cx, cy, 13, phase + 0.5F, phase + 0.85F, color, 0.6F);
        }
        int dot = colourOf(status()) & 0xFFFFFF;
        SccGui.rect(cx + 7, cy + 7, cx + 12, cy + 12, 0xFF000000);
        SccGui.rect(cx + 8, cy + 8, cx + 11, cy + 11, 0xFF000000 | dot);
    }

    private void drawSkyMap(LensItem lens, float partialTicks) {
        int cx = guiLeft + 136;
        int cy = guiTop + 49;
        Minecraft mc = Minecraft.getMinecraft();
        float star = mc != null && mc.theWorld != null
            ? Math.min(1.0F, mc.theWorld.getStarBrightness(partialTicks) * 2.0F)
            : 1.0F;
        int base = rgb();
        boolean active = working();
        StarFx.glow(cx, cy, 34, base, active ? 0.8F : 0.3F);
        SkyMapClient.draw(
            fontRendererObj,
            cx,
            cy,
            MAP_R,
            turn(partialTicks),
            dayTime(),
            star,
            beams(),
            lens == null ? 0 : LensStats.objects(lens.tier()),
            lens != null);
        SkyMapClient.ring(cx, cy, 30, StarFx.argb(base, 0.28F));
        if (active) {
            float phase = StarFx.time() * 0.006F % 1.0F;
            StarFx.arc(cx, cy, 30, phase, phase + 0.25F, base, 0.85F);
            double currentTurn = turn(partialTicks);
            for (SkyObject object : SkyObject.values()) {
                if ((beams() & 1 << object.ordinal()) == 0) {
                    continue;
                }
                int[] point = SkyMapClient.project(object.direction(currentTurn), cx, cy, MAP_R);
                drawDottedLine(point[0], point[1], cx, cy, 0xFF000000 | object.color);
            }
        }
        if (mc != null && mc.theWorld != null) {
            SkyMapClient.drawMoon(cx + MAP_R - 5, cy + MAP_R - 9, mc.theWorld.getMoonPhase());
        }
        SccGui.rect(
            cx - 1,
            cy - 1,
            cx + 2,
            cy + 2,
            lens == null ? 0xFF4A5364
                : 0xFF000000 | (lens.tier()
                    .color() & 0xFFFFFF));
    }

    private static void drawDottedLine(int x0, int y0, int x1, int y1, int color) {
        int dx = x1 - x0;
        int dy = y1 - y0;
        int steps = Math.max(1, Math.max(Math.abs(dx), Math.abs(dy)));
        for (int i = 0; i < steps; i += 3) {
            int px = x0 + dx * i / steps;
            int py = y0 + dy * i / steps;
            SccGui.rect(px, py, px + 1, py + 1, color);
        }
    }

    private void drawBars(LensItem lens) {
        for (SkyObject object : SkyObject.values()) {
            int left = guiLeft + ContainerSkyHarvester.SLOT_OUTPUT_X + object.ordinal() * 20 - 1;
            int top = guiTop + ContainerSkyHarvester.SLOT_OUTPUT_Y + 19;
            SccGui.rect(left, top, left + 18, top + 3, SccGui.BAR_BG);
            if (lens != null && lens.reaches(object)) {
                double value = harvesterContainer == null ? 0.0D
                    : Math.max(0.0D, Math.min(1.0D, harvesterContainer.clientProgress[object.ordinal()]));
                int width = (int) Math.round(value * 18.0D);
                int alpha = photon() ? 0x60000000 : 0xFF000000;
                SccGui.rect(left, top, left + width, top + 3, alpha | (object.color & 0xFFFFFF));
            } else {
                SccGui.rect(left + 7, top + 1, left + 11, top + 2, 0xFF3A4252);
            }
        }
    }

    private void drawLabels(LensItem lens, int base) {
        FontRenderer font = fontRendererObj;
        if (font == null) {
            return;
        }
        String status = status();
        SccGui.clippedText(
            font,
            SkyText.tr("scc.gui.harvester.lens", "Lens"),
            guiLeft + 11,
            guiTop + 21,
            60,
            StarFx.onStage(SccGui.MUTED));
        SccGui.clippedText(font, stateText(status), guiLeft + 40, guiTop + 31, 64, StarFx.onStage(colourOf(status)));
        String count = lens == null ? "-" : Integer.bitCount(beams()) + "/" + lens.objects();
        String info = SkyText.trf("scc.gui.harvester.beams", "Beams: %s", count);
        double speed = lens == null ? 1.0D : lens.speed();
        if (lens != null && speed > 1.0D && !photon()) {
            info = info + "  " + SkyText.trf("scc.gui.harvester.speed", "x%s speed", LensStats.speedText(speed));
        }
        SccGui.clippedText(font, info, guiLeft + 11, guiTop + 60, 90, StarFx.onStage(SccGui.TEXT));
        if (lens != null && photon()) {
            long producing = harvesterContainer == null ? 0L : harvesterContainer.clientProducing;
            int share = harvesterContainer == null ? 100 : harvesterContainer.clientShare;
            String text = share < 100 && producing > 0L ? SkyText
                .trf("scc.gui.harvester.photons.shared", "Making %s FE/t (share %s%%)", SccGui.num(producing), share)
                : SkyText.trf("scc.gui.harvester.photons", "Making %s FE/t", SccGui.num(producing));
            SccGui.clippedText(
                font,
                text,
                guiLeft + 11,
                guiTop + 70,
                90,
                StarFx.onStage(producing > 0L ? SccGui.GOOD : SccGui.BAD));
        } else if (lens != null) {
            long drawing = harvesterContainer == null ? 0L : harvesterContainer.clientDrawing;
            boolean powered = drawing > 0L;
            String text = powered ? SkyText.trf("scc.gui.harvester.power", "Using %s FE/t", SccGui.num(drawing))
                : SkyText.trf("scc.gui.harvester.power.need", "Needs %s FE/t", SccGui.num(lens.energyPerTickScaled()));
            SccGui.clippedText(
                font,
                text,
                guiLeft + 11,
                guiTop + 70,
                90,
                StarFx.onStage(powered ? SccGui.WARN : ("lowpower".equals(status) ? SccGui.BAD : SccGui.MUTED)));
        }
    }

    private String stateText(String status) {
        if ("blind".equals(status)) {
            int percent = SkyConfig.noSkyCost();
            String cost = percent % 100 == 0 ? "x" + percent / 100
                : "x" + String.format(java.util.Locale.ROOT, "%.2f", percent / 100.0D)
                    .replaceAll("0+$", "");
            return SkyText.trf("scc.gui.harvester.state.blind", "Blind harvesting (%s power)", cost);
        }
        if ("incomplete".equals(status) && harvesterContainer != null
            && harvesterContainer.tile() != null
            && harvesterContainer.tile()
                .core()
                .size() > 1) {
            return SkyText.tr("scc.gui.harvester.state.incomplete.great", "Needs every deck mirror and mast");
        }
        return SkyText.tr("scc.gui.harvester.state." + status, status);
    }

    private static int colourOf(String status) {
        if ("harvesting".equals(status) || "photons".equals(status) || "blind".equals(status)) {
            return SccGui.GOOD;
        }
        if ("full".equals(status) || "incomplete".equals(status)
            || "nodim".equals(status)
            || "nopower".equals(status)
            || "lowpower".equals(status)
            || "nonetwork".equals(status)
            || "photonoff".equals(status)
            || "nolens".equals(status)) {
            return SccGui.BAD;
        }
        if ("rain".equals(status) || "nosky".equals(status) || "powerfull".equals(status)) {
            return SccGui.WARN;
        }
        return SccGui.MUTED;
    }

    @Override
    protected void drawOverlay(int mouseX, int mouseY) {
        drawLensTab(mouseX, mouseY);
        if (modalOpen()) {
            return;
        }
        if (drawRailTooltip(mouseX, mouseY) || drawButtonTooltip(mouseX, mouseY)) {
            return;
        }
        List<String> lines = hoverTip(mouseX, mouseY);
        if (lines != null && !lines.isEmpty()) {
            drawTooltip(lines, mouseX, mouseY);
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (handleLensTabClick(mouseX, mouseY, mouseButton)) {
            return;
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    private List<String> hoverTip(int mouseX, int mouseY) {
        int cx = guiLeft + 136;
        int cy = guiTop + 49;
        double currentTurn = turn(1.0F);
        LensItem lens = lens();
        if (lens != null && photon()
            && mouseX >= guiLeft + 8
            && mouseX < cx - MAP_R - 4
            && mouseY >= guiTop + 69
            && mouseY < guiTop + 80) {
            return photonTip(lens);
        }
        SkyObject hovered = null;
        for (SkyObject object : SkyObject.values()) {
            int[] point = SkyMapClient.project(object.direction(currentTurn), cx, cy, MAP_R);
            if (Math.abs(mouseX - point[0]) <= 4 && Math.abs(mouseY - point[1]) <= 4) {
                hovered = object;
            }
            int left = guiLeft + ContainerSkyHarvester.SLOT_OUTPUT_X + object.ordinal() * 20 - 1;
            int top = guiTop + ContainerSkyHarvester.SLOT_OUTPUT_Y + 19;
            if (mouseX >= left && mouseX < left + 18 && mouseY >= top - 1 && mouseY < top + 4) {
                hovered = object;
            }
        }
        if (hovered != null) {
            return objectTip(hovered, lens, currentTurn);
        }
        int mx = cx + MAP_R - 5;
        int my = cy + MAP_R - 9;
        if (mouseX >= mx - 1 && mouseX < mx + 10 && mouseY >= my - 1 && mouseY < my + 10) {
            Minecraft mc = Minecraft.getMinecraft();
            int phase = mc != null && mc.theWorld != null ? mc.theWorld.getMoonPhase() : 0;
            List<String> lines = new ArrayList<String>(2);
            lines.add(EnumChatFormatting.WHITE + SkyText.tr("scc.gui.harvester.moon." + phase, "Moon"));
            if (phase == 0) {
                lines.add(
                    EnumChatFormatting.GOLD
                        + SkyText.tr("scc.gui.harvester.bonus.neutron_star", "Full moon bonus: x2"));
            } else if (phase == 4) {
                lines.add(
                    EnumChatFormatting.GOLD + SkyText.tr("scc.gui.harvester.bonus.singularity", "New moon bonus: x2"));
            } else {
                lines.add(
                    EnumChatFormatting.GRAY + SkyText.tr(
                        "scc.gui.harvester.moon.tip",
                        "Full moon doubles the Neutron Star, new moon the Singularity."));
            }
            return lines;
        }
        int dx = mouseX - cx;
        int dy = mouseY - cy;
        if (dx * dx + dy * dy <= MAP_R * MAP_R) {
            List<String> lines = new ArrayList<String>(3);
            lines.add(EnumChatFormatting.WHITE + SkyText.tr("scc.gui.harvester.map", "Sky map"));
            lines.add(
                EnumChatFormatting.GRAY + SkyText.tr("scc.gui.harvester.map.tip", "The whole sky seen from below."));
            conjunctionLines(lines);
            return lines;
        }
        Slot slot = slotUnderMouse(mouseX, mouseY);
        if (slot != null && !slot.getHasStack()) {
            if (slot.slotNumber == SkyHarvesterCore.SLOT_LENS) {
                List<String> lines = new ArrayList<String>(2);
                lines.add(EnumChatFormatting.WHITE + SkyText.tr("scc.gui.harvester.lens", "Lens"));
                lines.add(
                    EnumChatFormatting.GRAY + SkyText.tr("scc.gui.harvester.lens.tip", "Insert a harvester lens."));
                return lines;
            }
            if (slot.slotNumber >= SkyHarvesterCore.SLOT_FIRST_OUTPUT
                && slot.slotNumber < SkyHarvesterCore.SLOT_FIRST_OUTPUT + 5) {
                SkyObject object = SkyObject.values()[slot.slotNumber - SkyHarvesterCore.SLOT_FIRST_OUTPUT];
                List<String> lines = new ArrayList<String>(2);
                lines.add(EnumChatFormatting.WHITE + SkyText.tr(object.nameKey(), object.id()));
                lines.add(
                    EnumChatFormatting.GRAY + SkyText
                        .tr("scc.gui.harvester.slot.output", "Output buffer; also filled while you are away."));
                return lines;
            }
        }
        return null;
    }

    private List<String> objectTip(SkyObject object, LensItem lens, double turn) {
        List<String> lines = new ArrayList<String>(5);
        lines.add(EnumChatFormatting.WHITE + SkyText.tr(object.nameKey(), object.id()));
        int altitude = (int) Math.round(Math.max(0.0D, object.altitude(turn)));
        int yield = (int) Math.round(object.heightFactor(turn) * 100.0D);
        lines.add(
            EnumChatFormatting.GRAY
                + SkyText.trf("scc.gui.harvester.altitude", "%s° above the horizon - yield %s%%", altitude, yield));
        double bonus = object.bonus(dayTime());
        if (bonus > 1.0D) {
            lines.add(
                EnumChatFormatting.GOLD
                    + SkyText.tr("scc.gui.harvester.bonus." + object.id(), "Bonus x" + LensStats.speedText(bonus)));
        } else {
            lines.add(EnumChatFormatting.DARK_GRAY + SkyText.tr("scc.gui.harvester.hint." + object.id(), ""));
        }
        if (Conjunctions.factor(object, dayTime()) > 1.0D) {
            lines.add(EnumChatFormatting.GOLD + SkyText.tr("scc.gui.harvester.bonus.conjunction", "Conjunction: x2"));
        }
        if (lens == null || !lens.reaches(object)) {
            lines.add(
                EnumChatFormatting.RED + SkyText.trf(
                    "scc.gui.harvester.needlens",
                    "Needs %s lens",
                    StellarGear.tierName(
                        object.tier()
                            .ordinal())));
        } else if (harvesterContainer != null && !photon()) {
            int progress = (int) Math
                .round(Math.max(0.0D, Math.min(1.0D, harvesterContainer.clientProgress[object.ordinal()])) * 100.0D);
            lines.add(EnumChatFormatting.AQUA + SkyText.trf("scc.gui.harvester.progress", "Progress %s%%", progress));
        }
        return lines;
    }

    private List<String> photonTip(LensItem lens) {
        List<String> lines = new ArrayList<String>(5);
        lines.add(EnumChatFormatting.WHITE + SkyText.tr("scc.gui.harvester.mode.photons", "Photons"));
        lines.add(
            EnumChatFormatting.GRAY + SkyText.trf(
                "scc.gui.harvester.photons.lens",
                "Lens: %s FE/t",
                SccGui.num(LensStats.photonPerTick(lens.tier()))));
        int factor = (int) Math.round(Photons.skyFactor(LensStats.objects(lens.tier()), dayTime()) * 100.0D);
        lines.add(EnumChatFormatting.GRAY + SkyText.trf("scc.gui.harvester.photons.sky", "Sky: %s%%", factor));
        int share = harvesterContainer == null ? 100 : harvesterContainer.clientShare;
        lines.add(
            (share < 100 ? EnumChatFormatting.GOLD : EnumChatFormatting.GRAY)
                + SkyText.trf("scc.gui.harvester.photons.share", "Share: %s%%", share));
        if (SkyConfig.photonRange() > 0) {
            lines.add(
                EnumChatFormatting.GRAY + SkyText.trf(
                    "scc.gui.harvester.photons.spacing",
                    "Harvesters within %s blocks split the sky",
                    SkyConfig.photonRange()));
        }
        return lines;
    }

    private void conjunctionLines(List<String> lines) {
        if (!Conjunctions.enabled()) {
            lines.add(
                EnumChatFormatting.GRAY + SkyText.tr("scc.gui.chart.conjunction.off", "Switched off on this server"));
            return;
        }
        long now = dayTime();
        for (Conjunctions.Event event : Conjunctions.active(now)) {
            lines.add(
                EnumChatFormatting.GOLD + SkyText.trf(
                    "scc.gui.harvester.conjunction.now",
                    "%s conjunction: %s left",
                    event.a()
                        .id() + " + "
                        + event.b()
                            .id(),
                    SkyMapClient.duration(event.end() - now)));
        }
        Conjunctions.Event next = Conjunctions.next(now);
        if (next != null) {
            lines.add(
                EnumChatFormatting.GRAY + SkyText.trf(
                    "scc.gui.harvester.conjunction.next",
                    "Next: %s in %s",
                    next.a()
                        .id() + " + "
                        + next.b()
                            .id(),
                    SkyMapClient.duration(next.start() - now)));
        }
    }

    private void drawLensTab(int mouseX, int mouseY) {
        LensItem current = lens();
        if (current == null) {
            return;
        }
        int tabX = guiLeft - 16;
        int tabY = guiTop + 16;
        drawRect(tabX, tabY, tabX + 20, tabY + 22, 0xC0182028);
        fontRendererObj.drawString("L", tabX + 7, tabY + 7, 0xFFFFFF);
        if (!lensTabExpanded) {
            return;
        }
        java.util.List<SccTier> targets = lensTargets(current.tier());
        if (targets.isEmpty()) {
            return;
        }
        int panelW = 120;
        int rowH = 14;
        int panelH = 16 + targets.size() * rowH;
        int px = tabX - panelW - 2;
        int py = tabY;
        drawRect(px, py, px + panelW, py + panelH, 0xE0182028);
        fontRendererObj.drawString(SkyText.tr("scc.gui.lensup.title", "Lens upgrade"), px + 4, py + 4, 0xFFFFFF);
        for (int i = 0; i < targets.size(); i++) {
            SccTier t = targets.get(i);
            int ry = py + 14 + i * rowH;
            boolean hover = mouseX >= px && mouseX < px + panelW && mouseY >= ry && mouseY < ry + rowH;
            drawRect(px + 2, ry, px + panelW - 2, ry + rowH - 2, hover ? 0x80505070 : 0x40303040);
            String name = net.minecraft.client.resources.I18n.format("scc.tier." + t.id());
            fontRendererObj.drawString(name, px + 4, ry + 2, 0xE0E0E0);
        }
    }

    private boolean handleLensTabClick(int mouseX, int mouseY, int mouseButton) {
        LensItem current = lens();
        if (current == null) {
            return false;
        }
        int tabX = guiLeft - 16;
        int tabY = guiTop + 16;
        if (mouseX >= tabX && mouseX < tabX + 20 && mouseY >= tabY && mouseY < tabY + 22) {
            lensTabExpanded = !lensTabExpanded;
            return true;
        }
        if (!lensTabExpanded) {
            return false;
        }
        java.util.List<SccTier> targets = lensTargets(current.tier());
        int panelW = 120;
        int rowH = 14;
        int px = tabX - panelW - 2;
        int py = tabY;
        for (int i = 0; i < targets.size(); i++) {
            int ry = py + 14 + i * rowH;
            if (mouseX >= px && mouseX < px + panelW && mouseY >= ry && mouseY < ry + rowH) {
                SccTier t = targets.get(i);
                ModNetwork.sendLensUpgrade(
                    harvesterContainer.xCoord(),
                    harvesterContainer.yCoord(),
                    harvesterContainer.zCoord(),
                    t.ordinal());
                return true;
            }
        }
        if (mouseX >= px && mouseX < px + panelW && mouseY >= py && mouseY < py + 16 + targets.size() * rowH) {
            return true;
        }
        return false;
    }

    private static java.util.List<SccTier> lensTargets(SccTier now) {
        java.util.List<SccTier> out = new java.util.ArrayList<SccTier>();
        if (now == null) {
            return out;
        }
        for (SccTier t : SccTier.values()) {
            if (t.ordinal() > now.ordinal()) {
                out.add(t);
            }
        }
        return out;
    }
}
