package io.github.miguelsilvaporto.sccport.forge.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.forge.AnvilLogic;
import io.github.miguelsilvaporto.sccport.forge.ContainerStarAnvil;
import io.github.miguelsilvaporto.sccport.forge.ForgeConfig;
import io.github.miguelsilvaporto.sccport.forge.ForgeMaterials;
import io.github.miguelsilvaporto.sccport.forge.ForgeText;
import io.github.miguelsilvaporto.sccport.forge.StarCoreItem;
import io.github.miguelsilvaporto.sccport.gear.GearModules;
import io.github.miguelsilvaporto.sccport.gear.StellarBladeItem;
import io.github.miguelsilvaporto.sccport.gear.StellarExoItem;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.gear.StellarModule;
import io.github.miguelsilvaporto.sccport.gear.StellarModuleItem;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccContainerScreen;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.StarFx;
import io.github.miguelsilvaporto.sccport.tier.OmniMiningUpgradeItem;
import io.github.miguelsilvaporto.sccport.tools.StellarPocket;

/**
 * Star Anvil window adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * {@code client/gear/StarAnvilScreen.java}: 236x240, tool and addon slots on the left, gear
 * readout on the right, upgrade button, resonance box and module rows with remove buttons.
 */
@SideOnly(Side.CLIENT)
public class GuiStarAnvil extends SccContainerScreen<ContainerStarAnvil> {

    private final ContainerStarAnvil anvil;

    public GuiStarAnvil(ContainerStarAnvil anvil) {
        super(anvil);
        this.anvil = anvil;
        this.xSize = ContainerStarAnvil.WIDTH;
        this.ySize = ContainerStarAnvil.HEIGHT;
        this.titleLabelX = 8;
        this.titleLabelY = 4;
    }

    @Override
    protected String windowTitle() {
        return ForgeText.tr("tile.star_anvil.name", "Star Anvil");
    }

    @Override
    protected int frameRgb() {
        ItemStack tool = anvil.tool();
        return StellarGear.isGear(tool) ? StellarGear.tierColor(StellarGear.tier(tool)) & 0xFFFFFF : super.frameRgb();
    }

    @Override
    protected String frameBadge() {
        ItemStack tool = anvil.tool();
        return StellarGear.isGear(tool) ? StellarGear.tierName(StellarGear.tier(tool)) : null;
    }

    private int seed() {
        return (anvil.posX() * 73856093) ^ (anvil.posY() * 19349663) ^ (anvil.posZ() * 83492791);
    }

    @Override
    protected void drawWindowBackground(float partialTicks, int mouseX, int mouseY) {
        ItemStack tool = anvil.tool();
        ItemStack addon = anvil.addon();
        int rgb = frameRgb();

        SccGui.panel(guiLeft, guiTop, xSize, ySize, SccGui.BG);
        SccGui.header(guiLeft + 1, guiTop + 1, xSize - 2, 14);
        StarFx.stage(guiLeft + 5, guiTop + 18, 44, 132, rgb, seed());
        SccGui.inset(guiLeft + 50, guiTop + 18, xSize - 50 - 6, 132);

        SccGui.slotsAround(guiLeft + ContainerStarAnvil.TOOL_X, guiTop + ContainerStarAnvil.TOOL_Y, 1, 1);
        SccGui.slotsAround(guiLeft + ContainerStarAnvil.CORE_X, guiTop + ContainerStarAnvil.CORE_Y, 1, 1);
        SccGui.slotsAround(guiLeft + ContainerStarAnvil.INV_X, guiTop + ContainerStarAnvil.INV_Y, 9, 3);
        SccGui.slotsAround(guiLeft + ContainerStarAnvil.INV_X, guiTop + ContainerStarAnvil.HOTBAR_Y, 9, 1);

        int connectorX = guiLeft + ContainerStarAnvil.TOOL_X + 8;
        int connectorTop = guiTop + ContainerStarAnvil.TOOL_Y + 22;
        int connectorBottom = guiTop + ContainerStarAnvil.CORE_Y - 2;
        boolean ready = canUpgrade(tool, addon);
        SccGui.rect(connectorX - 1, connectorTop, connectorX + 1, connectorBottom, SccGui.BORDER);
        if (ready) {
            SccGui.rect(connectorX - 1, connectorTop, connectorX + 1, connectorBottom, 0xFF000000 | rgb);
            StarFx.glow(connectorX, (connectorTop + connectorBottom) / 2, 7, rgb, 0.55F);
        }
        StarFx.glow(
            guiLeft + ContainerStarAnvil.TOOL_X + 8,
            guiTop + ContainerStarAnvil.TOOL_Y + 8,
            11,
            rgb,
            ready ? 0.75F : 0.25F);
        if (addon != null) {
            int addonColor = canUpgrade(tool, addon) ? 0xFF000000 | rgb : 0xFF4A5568;
            StarFx.glow(
                guiLeft + ContainerStarAnvil.CORE_X + 8,
                guiTop + ContainerStarAnvil.CORE_Y + 8,
                10,
                addonColor & 0xFFFFFF,
                ready ? 0.55F : 0.22F);
        }

        rebuildButtons(tool, addon);
        drawRightPanel(tool, addon);
    }

    private void rebuildButtons(ItemStack tool, ItemStack addon) {
        clearButtons();
        SccButton upgrade = new SccButton(ForgeText.tr("scc.gear.anvil.upgrade", "Upgrade"), new Runnable() {

            @Override
            public void run() {
                anvil.sendAction(ContainerStarAnvil.BUTTON_UPGRADE, 0);
            }
        });
        upgrade.bounds(guiLeft + 6, guiTop + 98, 42, 14);
        boolean canUpgrade = canUpgrade(tool, addon);
        upgrade.active(canUpgrade)
            .hidden(!canUpgrade)
            .tipLines(
                Collections.singletonList(EnumChatFormatting.GRAY + ForgeText.tr("scc.gear.anvil.upgrade.tip", "")));
        addButton(upgrade);

        if (tool != null && tool.getItem() instanceof StellarBladeItem && ForgeConfig.resonanceCap() != 0) {
            int cost = AnvilLogic.resonanceCost(tool);
            String label = ForgeText.trf("scc.gear.anvil.resonance.button", "Resonate (%s)", cost);
            int textWidth = fontRendererObj == null ? 70 : fontRendererObj.getStringWidth(label) + 10;
            int buttonX = guiLeft + xSize - 10 - textWidth;
            SccButton resonate = new SccButton(label, new Runnable() {

                @Override
                public void run() {
                    anvil.sendAction(ContainerStarAnvil.BUTTON_RESONANCE, 0);
                }
            });
            resonate.bounds(buttonX, guiTop + 128, textWidth, 14);
            resonate.active(AnvilLogic.canResonate(tool));
            List<String> tips = new ArrayList<String>(3);
            tips.add(
                EnumChatFormatting.LIGHT_PURPLE + ForgeText.tr("scc.gear.anvil.resonance.title", "Chronon Resonance"));
            tips.add(EnumChatFormatting.GRAY + ForgeText.tr("scc.gear.anvil.resonance.tip", ""));
            tips.add(
                (resonate.isActive() ? EnumChatFormatting.AQUA : EnumChatFormatting.RED) + ForgeText.trf(
                    resonate.isActive() ? "scc.gear.anvil.resonance.cost" : "scc.gear.anvil.resonance.max",
                    resonate.isActive() ? "Next: %s Chronon" : "This blade has reached the server limit.",
                    cost));
            resonate.tipLines(tips);
            addButton(resonate);
        }

        if (StellarGear.isGear(tool)) {
            for (GearModules.Entry entry : GearModules.entries(tool)) {
                final StellarModule module = entry.module();
                if (module == null || entry.count <= 0 || !module.fits(kindOf(tool))) {
                    continue;
                }
                int row = moduleRowIndex(tool, module);
                if (row < 0) {
                    continue;
                }
                SccButton remove = new SccButton("-", new Runnable() {

                    @Override
                    public void run() {
                        anvil.sendAction(ContainerStarAnvil.BUTTON_REMOVE_MODULE, module.ordinal());
                    }
                });
                remove.bounds(guiLeft + xSize - 8 - 14, moduleRowY(row) - 3, 12, 12);
                remove.tipLines(
                    java.util.Arrays.asList(
                        EnumChatFormatting.LIGHT_PURPLE + module.title() + " " + StellarModule.roman(entry.count),
                        EnumChatFormatting.GRAY + ForgeText.tr("scc.gear.anvil.module.remove", "Remove one level")));
                addButton(remove);
            }
        }
    }

    private ItemStack[] mainInventory() {
        return anvil.playerInventory() == null ? null : anvil.playerInventory().mainInventory;
    }

    private boolean creativePlayer() {
        Minecraft minecraft = Minecraft.getMinecraft();
        return minecraft != null && minecraft.thePlayer != null && minecraft.thePlayer.capabilities != null
            && minecraft.thePlayer.capabilities.isCreativeMode;
    }

    private boolean canUpgrade(ItemStack tool, ItemStack addon) {
        return AnvilLogic.canUpgrade(tool, addon, mainInventory(), creativePlayer());
    }

    private static io.github.miguelsilvaporto.sccport.gear.GearEffect.Kind kindOf(ItemStack tool) {
        return ((io.github.miguelsilvaporto.sccport.gear.StellarGearItem) tool.getItem()).kind();
    }

    private static int moduleRowIndex(ItemStack tool, StellarModule module) {
        int index = 0;
        for (GearModules.Entry entry : GearModules.entries(tool)) {
            StellarModule entryModule = entry.module();
            if (entryModule == null || entry.count <= 0 || !entryModule.fits(kindOf(tool))) {
                continue;
            }
            if (entryModule == module) {
                return index;
            }
            index++;
        }
        return -1;
    }

    private int moduleRowY(int row) {
        return guiTop + 66 + row * 14;
    }

    private void drawRightPanel(ItemStack tool, ItemStack addon) {
        FontRenderer font = fontRendererObj;
        if (font == null) {
            return;
        }
        int left = guiLeft + 54;
        int right = guiLeft + xSize - 8;
        if (StellarPocket.isPocket(tool)) {
            int y = guiTop + 24;
            text().text(
                ForgeText.trf(
                    "scc.pocket.anvil.title",
                    "Stellar Pocket (%s / %s tools)",
                    Integer.valueOf(StellarPocket.used(tool)),
                    Integer.valueOf(StellarPocket.size(tool))),
                left,
                y,
                right - left,
                SccGui.ACCENT);
            y += 12;
            text().text(
                ForgeText.tr(
                    "scc.pocket.tip.upgrade",
                    "More slots: Star Anvil with Star Shard + Stellar Steel Ingot (9 -> 18 -> 27)"),
                left,
                y,
                right - left,
                SccGui.MUTED);
            y += 14;
            text().text(
                ForgeText.tr(
                    "scc.pocket.anvil.need_template",
                    "Put Star Shard or Stellar Steel Ingot in the lower slot."),
                left,
                y,
                right - left,
                SccGui.MUTED);
            String pocketStatus = status(tool, addon);
            if (!pocketStatus.isEmpty()) {
                int statusColor = canUpgrade(tool, addon) ? SccGui.GOOD : SccGui.MUTED;
                text().text(pocketStatus, guiLeft + 8, guiTop + 148, xSize - 16, statusColor);
            }
            return;
        }
        if (!StellarGear.isGear(tool)) {
            font.drawSplitString(
                ForgeText.tr(
                    "scc.gear.anvil.empty",
                    "Put Stellar Gear in the top slot to switch its effects or upgrade it."),
                left,
                guiTop + 24,
                right - left,
                SccGui.MUTED);
            return;
        }
        int tier = StellarGear.tier(tool);
        int color = 0xFF000000 | StellarGear.tierColor(tier);
        int y = guiTop + 23;
        text().text(
            ForgeText.trf("scc.gear.anvil.tier", "Tier: %s", StellarGear.tierName(tier)),
            left,
            y,
            right - left,
            color);
        y += 11;
        text().text(
            ForgeText.trf(
                "scc.gear.anvil.energy",
                "Energy %s / %s FE",
                StellarGear.fe(StellarGear.energy(tool)),
                StellarGear.fe(StellarGear.capacity(tool))),
            left,
            y,
            right - left,
            SccGui.TEXT);
        y += 11;
        int installed = GearModules.usedSlots(tool);
        text().text(
            ForgeText.trf("scc.gear.anvil.module.title", "Modules %s / %s", installed, GearModules.slots(tool)),
            left,
            y,
            right - left,
            SccGui.MUTED);
        y += 10;
        text().text(
            ForgeText.trf(
                "scc.gear.anvil.module.load",
                "Core load %s / %s",
                GearModules.load(tool),
                GearModules.budget(tool)),
            left,
            y,
            right - left,
            SccGui.MUTED);

        int row = 0;
        for (GearModules.Entry entry : GearModules.entries(tool)) {
            StellarModule module = entry.module();
            if (module == null || entry.count <= 0 || !module.fits(kindOf(tool))) {
                continue;
            }
            int rowY = moduleRowY(row);
            if (row % 2 == 0) {
                SccGui.rect(left - 2, rowY - 2, right + 2, rowY + 10, SccGui.ROW_ALT);
            }
            text().text(
                module.title() + " " + StellarModule.roman(entry.count),
                left,
                rowY,
                right - left - 16,
                0xFF000000 | module.color());
            row++;
        }
        if (row == 0) {
            text().text(
                ForgeText.tr("scc.gear.anvil.module.none", "No modules installed"),
                left,
                moduleRowY(0),
                right - left,
                SccGui.MUTED);
        }

        if (tool.getItem() instanceof StellarBladeItem && ForgeConfig.resonanceCap() != 0) {
            int resonanceTop = guiTop + 124;
            int resonanceWidth = xSize - 52 - 8;
            int resonanceLeft = guiLeft + 52;
            SccGui.inset(resonanceLeft, resonanceTop, resonanceWidth, 24);
            int res = StellarGear.resonance(tool);
            int cap = ForgeConfig.resonanceCap();
            int buttonWidth = 0;
            for (SccButton button : buttons) {
                if (button != null && button.getY() == guiTop + 128 && button.getX() > guiLeft + 100) {
                    buttonWidth = guiLeft + xSize - 10 - button.getX();
                    break;
                }
            }
            int textWidth = Math.max(60, resonanceWidth - buttonWidth - 10);
            text().text(
                ForgeText.trf(
                    "scc.gear.anvil.resonance",
                    "Resonance %s / %s",
                    res,
                    cap < 0 ? "\u221e" : String.valueOf(cap)),
                resonanceLeft + 4,
                resonanceTop + 3,
                Math.max(20, textWidth),
                0xFFD4A6FF);
            text().text(
                ForgeText.trf(
                    "scc.gear.anvil.resonance.damage",
                    "Attack damage %s",
                    StellarGear.fe(Math.round(StellarGear.bladeDamage(tool) + 1.0F))),
                resonanceLeft + 4,
                resonanceTop + 12,
                Math.max(20, textWidth),
                SccGui.MUTED);
            float fill;
            if (cap < 0) {
                fill = 0.5F + 0.5F * (float) Math.sin(StarFx.time() * 0.08F);
            } else {
                fill = Math.max(0.0F, Math.min(1.0F, (float) res / Math.max(1, cap)));
            }
            SccGui.rect(
                resonanceLeft + 1,
                resonanceTop + 22,
                resonanceLeft + resonanceWidth - 1,
                resonanceTop + 23,
                0xFF1E1E1E);
            int fillRight = resonanceLeft + 1 + Math.round((resonanceWidth - 2) * fill);
            if (fillRight > resonanceLeft + 1) {
                SccGui.rect(resonanceLeft + 1, resonanceTop + 22, fillRight, resonanceTop + 23, 0xFFD4A6FF);
            }
        }

        String status = status(tool, addon);
        if (!status.isEmpty()) {
            int statusColor = canUpgrade(tool, addon) ? SccGui.GOOD : SccGui.MUTED;
            text().text(status, guiLeft + 8, guiTop + 148, xSize - 16, statusColor);
        }
    }

    private String status(ItemStack tool, ItemStack addon) {
        if (StellarPocket.isPocket(tool)) {
            int next = AnvilLogic.nextPocketSize(tool);
            if (next < 0) {
                return ForgeText.tr("scc.pocket.anvil.max", "Highest pocket size reached");
            }
            if (!AnvilLogic.isPocketAddon(tool, addon)) {
                return ForgeText.tr(
                    "scc.pocket.anvil.need_template",
                    "Put Star Shard or Stellar Steel Ingot in the lower slot.");
            }
            if (canUpgrade(tool, addon)) {
                return ForgeText.trf(
                    "scc.pocket.anvil.ready",
                    "Ready: %s",
                    ForgeText.trf("scc.pocket.anvil.waiting", "Ready for %s slots", Integer.valueOf(next)));
            }
            if (addon.getItem() == ForgeMaterials.STAR_SHARD) {
                return ForgeText.tr("scc.pocket.anvil.need_ingot", "Put a Stellar Steel Ingot in your inventory.");
            }
            return ForgeText.tr("scc.pocket.anvil.need_shard", "Put a Star Shard in your inventory.");
        }
        if (!StellarGear.isGear(tool)) {
            return "";
        }
        int tier = StellarGear.tier(tool);
        if (AnvilLogic.canInstallWings(tool, addon)) {
            return ForgeText.tr("scc.gear.anvil.wings.ready", "Ready: Star Wings");
        }
        if (AnvilLogic.canInstallOmni(tool, addon)) {
            return ForgeText.tr("scc.gear.anvil.omni.ready", "Ready: Omni Mining");
        }
        if (addon != null && addon.getItem() instanceof StellarModuleItem) {
            StellarModule module = ((StellarModuleItem) addon.getItem()).module();
            if (GearModules.canInstall(tool, module)) {
                return ForgeText.trf("scc.gear.anvil.ready", "Ready: %s", module.title());
            }
            if (GearModules.fits(tool, module)) {
                return ForgeText.tr("scc.gear.anvil.module.full", "No room for another module");
            }
            return "";
        }
        if (addon != null && addon.getItem() instanceof StarCoreItem) {
            if (canUpgrade(tool, addon)) {
                return ForgeText.trf("scc.gear.anvil.ready", "Ready: %s", StellarGear.tierName(tier + 1));
            }
            if (tier >= StellarGear.MAX_TIER) {
                return ForgeText.tr("scc.gear.anvil.max", "Highest tier reached");
            }
            String needed = ForgeText
                .tr("item.star_core_" + StellarGear.tierId(tier + 1) + ".name", StellarGear.tierName(tier + 1));
            return ForgeText.trf("scc.gear.anvil.wrongcore", "Wrong core - needs %s", needed);
        }
        if (addon != null && addon.getItem() instanceof OmniMiningUpgradeItem) {
            if (StellarGear.hasOmni(tool)) {
                return ForgeText.tr("scc.gear.anvil.omni.has", "Already has Omni Mining");
            }
            return ForgeText.tr("scc.gear.anvil.omni.drill", "Omni Mining only fits the Stellar Drill");
        }
        if (AnvilLogic.isElytra(addon) && tool.getItem() instanceof StellarExoItem) {
            if (tier >= 5 && !StellarGear.hasWings(tool)) {
                return ForgeText.tr("scc.gear.anvil.wings.ready", "Ready: Star Wings");
            }
            return ForgeText.tr("scc.gear.anvil.wings.needs", "Needs a Singularity chestplate");
        }
        if (tier >= StellarGear.MAX_TIER) {
            return ForgeText.tr("scc.gear.anvil.max", "Highest tier reached");
        }
        String needed = ForgeText
            .tr("item.star_core_" + StellarGear.tierId(tier + 1) + ".name", StellarGear.tierName(tier + 1));
        return ForgeText.trf("scc.gear.anvil.needs", "Needs: Star Core (%s)", needed);
    }

    @Override
    protected void drawOverlay(int mouseX, int mouseY) {
        if (modalOpen()) {
            return;
        }
        List<String> lines = SccButton.tooltipAt(buttons, mouseX, mouseY);
        if (lines != null && !lines.isEmpty()) {
            drawTooltip(lines, mouseX, mouseY);
            return;
        }
        Slot slot = slotUnderMouse(mouseX, mouseY);
        if (slot != null && !slot.getHasStack() && (slot == anvil.getSlot(0) || slot == anvil.getSlot(1))) {
            boolean toolSlot = slot == anvil.getSlot(0);
            List<String> tips = new ArrayList<String>(3);
            tips.add(
                EnumChatFormatting.WHITE
                    + ForgeText.tr(toolSlot ? "scc.gear.anvil.slot.tool" : "scc.gear.anvil.slot.core", ""));
            tips.add(
                EnumChatFormatting.GRAY
                    + ForgeText.tr(toolSlot ? "scc.gear.anvil.slot.tool.tip" : "scc.gear.anvil.slot.core.tip", ""));
            if (!toolSlot) {
                tips.add(EnumChatFormatting.LIGHT_PURPLE + ForgeText.tr("scc.gear.anvil.module.slot", ""));
                tips.add(EnumChatFormatting.LIGHT_PURPLE + ForgeText.tr("scc.gear.anvil.slot.core.wings", ""));
                tips.add(EnumChatFormatting.LIGHT_PURPLE + ForgeText.tr("scc.gear.anvil.slot.core.omni", ""));
            }
            drawTooltip(tips, mouseX, mouseY);
        }
    }
}
