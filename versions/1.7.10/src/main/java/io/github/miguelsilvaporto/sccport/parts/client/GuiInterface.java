/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Interface window layout, colours, animations and interactions adapted from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX), client/screen/InterfaceScreen.java and SccGui.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;

import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.ItemLight;
import io.github.miguelsilvaporto.sccport.iface.InterfaceEngine;
import io.github.miguelsilvaporto.sccport.iface.TemplateKind;
import io.github.miguelsilvaporto.sccport.parts.InterfaceMenu;
import io.github.miguelsilvaporto.sccport.parts.PartsActions;
import io.github.miguelsilvaporto.sccport.parts.PartsNetwork;
import io.github.miguelsilvaporto.sccport.parts.TileEntityInterface;
import io.github.miguelsilvaporto.sccport.terminal.TerminalNumbers;
import io.github.miguelsilvaporto.sccport.terminal.client.SccContainerScreen;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.StarFx;
import io.github.miguelsilvaporto.sccport.window.client.ClientLanguage;

@SideOnly(Side.CLIENT)
public class GuiInterface extends SccContainerScreen<InterfaceMenu> {

    private static final int IMAGE_W = 176;
    private static final int IMAGE_H = 190;
    private static final int TEMPLATE_Y = 31;
    private static final int BUFFER_Y = 74;
    private static final int SLOT_X = 8;
    private final InterfaceMenu menu;

    public GuiInterface(InterfaceMenu menu, InventoryPlayer inventory) {
        super(menu);
        this.menu = menu;
        this.xSize = IMAGE_W;
        this.ySize = IMAGE_H;
        this.titleLabelX = 8;
        this.titleLabelY = 4;
    }

    @Override
    protected String windowTitle() {
        return StatCollector.translateToLocal("scc.gui.interface.title");
    }

    @Override
    protected int frameRgb() {
        return SccGui.ACCENT & 0xFFFFFF;
    }

    private TileEntityInterface tile() {
        if (mc == null || mc.theWorld == null) {
            return null;
        }
        try {
            net.minecraft.tileentity.TileEntity tile = mc.theWorld.getTileEntity(menu.x(), menu.y(), menu.z());
            return tile instanceof TileEntityInterface ? (TileEntityInterface) tile : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Override
    protected void drawWindowBackground(float partialTicks, int mouseX, int mouseY) {
        int left = guiLeft;
        int top = guiTop;
        SccGui.panel(left, top, IMAGE_W, IMAGE_H, SccGui.BG);
        SccGui.header(left + 1, top + 1, IMAGE_W - 2, 14);
        SccGui.inset(left + 7, top + 18, IMAGE_W - 14, 33);
        SccGui.inset(left + 7, top + 62, IMAGE_W - 14, 38);
        SccGui.slotGrid(left + SLOT_X, top + TEMPLATE_Y, 9, 1);
        SccGui.slotsAround(left + SLOT_X, top + BUFFER_Y, 9, 1);
        drawLinks(tile());
        SccGui.slotsAround(left + 8, top + InterfaceMenu.INV_Y, 9, 3);
        SccGui.slotsAround(left + 8, top + InterfaceMenu.HOTBAR_Y, 9, 1);
    }

    private static int stateOf(TileEntityInterface tile, int slot) {
        InterfaceEngine engine = tile == null ? null : tile.engine();
        if (engine == null || !engine.hasTemplate(slot)) {
            return 0;
        }
        TemplateKind kind = engine.templateKind(slot);
        if (kind == TemplateKind.FLUID) {
            return 4;
        }
        int held = engine.held(slot);
        int target = targetOf(engine, slot);
        if (held <= 0) {
            return 1;
        }
        return held >= target ? 3 : 2;
    }

    private static int targetOf(InterfaceEngine engine, int slot) {
        int explicit = engine.amount(slot);
        if (explicit > 0) {
            return explicit;
        }
        int target = engine.targetAmount(slot);
        return target > 0 ? target : 64;
    }

    private static int stateColour(int state) {
        switch (state) {
            case 1:
                return SccGui.BAD;
            case 2:
                return SccGui.WARN;
            case 3:
                return SccGui.GOOD;
            case 4:
                return SccGui.ACCENT;
            default:
                return SccGui.MUTED;
        }
    }

    private void drawLinks(TileEntityInterface tile) {
        float time = StarFx.time();
        int top = guiTop;
        int left = guiLeft;
        int y4 = top + TEMPLATE_Y + 20;
        int y5 = top + 62;
        for (int slot = 0; slot < 9; slot++) {
            int state = stateOf(tile, slot);
            int x = left + SLOT_X + slot * 18 + 8;
            if (state != 0 && state != 4) {
                int rgb = stateColour(state) & 0xFFFFFF;
                SccGui.rect(x, y4 + 1, x + 1, y5, StarFx.argb(rgb, 0.45F));
                if (state != 3) {
                    float progress = (time * 0.06F + slot * 0.17F) % 1.0F;
                    int y = y4 + 1 + Math.round(progress * (y5 - y4 - 2));
                    SccGui.rect(x - 1, y, x + 2, y + 2, StarFx.argb(0xFFFFFF, 0.85F * (1.0F - progress * 0.5F)));
                }
            } else {
                SccGui.rect(x, y4 + 2, x + 1, y5 - 1, StarFx.argb(SccGui.MUTED & 0xFFFFFF, 0.25F));
            }
        }
    }

    @Override
    protected void drawOverlay(int mouseX, int mouseY) {
        TileEntityInterface tile = tile();
        InterfaceEngine engine = tile == null ? null : tile.engine();
        int left = guiLeft;
        int top = guiTop;

        // Template icons and amounts.
        if (engine != null) {
            ItemLight.gui();
            try {
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                for (int slot = 0; slot < 9; slot++) {
                    TemplateKind kind = engine.templateKind(slot);
                    if (kind == TemplateKind.EMPTY) {
                        continue;
                    }
                    int x = left + SLOT_X + slot * 18 + 1;
                    int y = top + TEMPLATE_Y + 1;
                    if (kind == TemplateKind.FLUID) {
                        drawFluidIcon(engine.templateFluidName(slot), x, y);
                        continue;
                    }
                    ItemStack icon = engine.templateIcon(slot);
                    if (icon == null || icon.getItem() == null) {
                        continue;
                    }
                    itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), icon, x, y);
                    GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                    int amount = engine.amount(slot);
                    if (amount > 0) {
                        SccGui.count(fontRendererObj, x - 1, y, TerminalNumbers.shortNumber(amount), true);
                    }
                }
            } finally {
                RenderHelper.disableStandardItemLighting();
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            }
        }

        // Status dots and section labels.
        int set = 0;
        int good = 0;
        int bad = 0;
        for (int slot = 0; slot < 9; slot++) {
            int state = stateOf(tile, slot);
            if (state != 0) {
                set++;
            }
            if (state == 3 || state == 4) {
                good++;
            }
            if (state == 1) {
                bad++;
            }
        }
        StarFx.disc(left + 12, top + 22, 3, (set > 0 ? SccGui.ACCENT : SccGui.MUTED) | 0xFF000000);
        if (set > 0) {
            StarFx.glow(
                left + 12,
                top + 22,
                6,
                SccGui.ACCENT & 0xFFFFFF,
                0.35F + 0.15F * (float) Math.sin(StarFx.time() * 0.15F));
        }
        int dot = set == 0 ? SccGui.MUTED : (good == set ? SccGui.GOOD : (bad == set ? SccGui.BAD : SccGui.WARN));
        StarFx.disc(left + 12, top + 66, 3, dot | 0xFF000000);
        if (set > 0 && good < set) {
            StarFx.glow(left + 12, top + 66, 6, dot & 0xFFFFFF, 0.35F);
        }
        text().text(
            StatCollector.translateToLocal("scc.gui.interface.templates"),
            left + 20,
            top + 21,
            IMAGE_W - 28,
            SccGui.MUTED);
        text().text(
            StatCollector.translateToLocal("scc.gui.interface.slots"),
            left + 20,
            top + 65,
            IMAGE_W - 28,
            SccGui.MUTED);

        // Buffer progress bars.
        if (tile != null) {
            for (int slot = 0; slot < 9; slot++) {
                int state = stateOf(tile, slot);
                if (state == 0 || state == 4) {
                    continue;
                }
                int target = Math.max(1, targetOf(tile.engine(), slot));
                float fill = Math.min(
                    1.0F,
                    (float) tile.engine()
                        .held(slot) / target);
                StarFx.glassBar(
                    left + SLOT_X + slot * 18 + 1,
                    top + BUFFER_Y + 20,
                    16,
                    4,
                    fill,
                    stateColour(state) & 0xFFFFFF);
            }
        }

        // Buffer count text for values above 999 (the slot stack itself is capped at 64).
        if (tile != null) {
            for (int slot = 0; slot < 9; slot++) {
                int held = tile.engine()
                    .held(slot);
                if (held > 999) {
                    int x = left + SLOT_X + slot * 18;
                    int y = top + BUFFER_Y;
                    SccGui.count(fontRendererObj, x, y, TerminalNumbers.shortNumber(held), true);
                }
            }
        }

        int template = templateAt(mouseX, mouseY);
        if (template >= 0) {
            drawTemplateTooltip(template, tile, engine, mouseX, mouseY);
        } else if (engine != null) {
            int buffer = bufferAt(mouseX, mouseY);
            if (buffer >= 0 && tile.engine()
                .held(buffer) > 0) {
                List<String> lines = new ArrayList<String>();
                ItemStack prototype = tile.engine()
                    .heldPrototype(buffer);
                if (prototype != null) {
                    lines.add(EnumChatFormatting.WHITE + prototype.getDisplayName());
                }
                lines.add(
                    EnumChatFormatting.GRAY + StatCollector.translateToLocalFormatted(
                        "scc.gui.interface.amount.have",
                        ClientLanguage.grouped(
                            tile.engine()
                                .held(buffer))));
                SccGui.tooltip(fontRendererObj, lines, mouseX, mouseY, width, height);
            }
        }
    }

    private void drawFluidIcon(String name, int x, int y) {
        SccGui.rect(x, y, x + 16, y + 16, SccGui.INSET_BG);
        Fluid fluid = name == null ? null : FluidRegistry.getFluid(name);
        int rgb = SccGui.ACCENT & 0xFFFFFF;
        if (fluid != null) {
            try {
                rgb = fluid.getColor() & 0xFFFFFF;
            } catch (Throwable ignored) {
                // Keep the accent colour.
            }
        }
        SccGui.rect(x + 2, y + 2, x + 14, y + 14, 0xFF000000 | rgb);
        SccGui.rect(x + 3, y + 3, x + 13, y + 5, SccGui.lighten(0xFF000000 | rgb, 0.35F));
        SccGui.rect(x + 3, y + 11, x + 13, y + 13, SccGui.blend(0xFF000000 | rgb, 0xFF000000, 0.3F));
        if (fluid != null && fluid.getStillIcon() != null) {
            // The fluid icon itself is not needed for the slot badge; the name is in the tooltip.
        }
    }

    private void drawTemplateTooltip(int slot, TileEntityInterface tile, InterfaceEngine engine, int mouseX,
        int mouseY) {
        List<String> lines = new ArrayList<String>();
        TemplateKind kind = engine == null ? TemplateKind.EMPTY : engine.templateKind(slot);
        if (kind == TemplateKind.FLUID) {
            Fluid fluid = FluidRegistry.getFluid(engine.templateFluidName(slot));
            String name = fluidName(fluid, engine.templateFluidName(slot));
            lines.add(
                EnumChatFormatting.AQUA
                    + StatCollector.translateToLocalFormatted("scc.gui.interface.template.fluid", name));
        } else if (kind == TemplateKind.EMPTY) {
            lines.add(EnumChatFormatting.WHITE + StatCollector.translateToLocal("scc.gui.interface.template.empty"));
        } else {
            lines.add(EnumChatFormatting.WHITE + StatCollector.translateToLocal("scc.gui.interface.template.set"));
            ItemStack icon = engine.templateIcon(slot);
            if (icon != null) {
                lines.add(EnumChatFormatting.GRAY + icon.getDisplayName());
            }
        }
        lines.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal("scc.gui.interface.template.tip"));
        lines
            .add(EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("scc.gui.interface.template.fluid.tip"));
        if (kind != TemplateKind.EMPTY && kind != TemplateKind.FLUID && engine != null) {
            int amount = engine.amount(slot);
            lines.add(
                EnumChatFormatting.GOLD
                    + (amount > 0 ? StatCollector.translateToLocalFormatted("scc.gui.interface.amount", amount)
                        : StatCollector.translateToLocal("scc.gui.interface.amount.stack")));
            lines.add(
                EnumChatFormatting.GRAY + StatCollector.translateToLocalFormatted(
                    "scc.gui.interface.amount.have",
                    ClientLanguage.grouped(engine.held(slot))));
            lines.add(EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("scc.gui.interface.amount.tip"));
        }
        SccGui.tooltip(fontRendererObj, lines, mouseX, mouseY, width, height);
    }

    private static String fluidName(Fluid fluid, String fallback) {
        if (fluid != null) {
            try {
                String localized = fluid.getLocalizedName();
                if (localized != null && !localized.isEmpty()) {
                    return localized;
                }
            } catch (Throwable ignored) {
                // Fall through to the registry name.
            }
        }
        return fallback == null ? "?" : fallback;
    }

    private int templateAt(int mouseX, int mouseY) {
        int y = guiTop + TEMPLATE_Y;
        if (mouseY < y || mouseY >= y + 18) {
            return -1;
        }
        int rel = mouseX - (guiLeft + SLOT_X);
        return rel >= 0 && rel < 162 ? rel / 18 : -1;
    }

    private int bufferAt(int mouseX, int mouseY) {
        int y = guiTop + BUFFER_Y;
        if (mouseY < y || mouseY >= y + 18) {
            return -1;
        }
        int rel = mouseX - (guiLeft + SLOT_X);
        return rel >= 0 && rel < 162 ? rel / 18 : -1;
    }

    private void setEntryClient(int slot, String entry) {
        TileEntityInterface tile = tile();
        if (tile != null) {
            tile.engine()
                .setFilterEntry(slot, entry);
        }
        PartsNetwork.sendAction(menu.x(), menu.y(), menu.z(), PartsActions.INTERFACE_SET_FILTER, slot, 0, entry);
    }

    private void setAmountClient(int slot, int amount) {
        int clamped = Math.max(0, Math.min(InterfaceEngine.MAX_AMOUNT, amount));
        TileEntityInterface tile = tile();
        if (tile != null) {
            tile.engine()
                .setAmount(slot, clamped);
        }
        PartsNetwork.sendAction(menu.x(), menu.y(), menu.z(), PartsActions.INTERFACE_SET_AMOUNT, slot, clamped, "");
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        int slot = templateAt(mouseX, mouseY);
        if (slot >= 0) {
            if (mouseButton == 1) {
                setEntryClient(slot, null);
                return;
            }
            if (mouseButton == 0) {
                ItemStack carried = mc == null || mc.thePlayer == null ? null : mc.thePlayer.inventory.getItemStack();
                if (carried == null || carried.stackSize <= 0 || carried.getItem() == null) {
                    io.github.miguelsilvaporto.sccport.logic.client.ItemPick.open(
                        this,
                        stack -> setEntryClient(
                            slot,
                            io.github.miguelsilvaporto.sccport.storage.ItemFilter.chosenEntry(stack)));
                    return;
                }
                String entry = io.github.miguelsilvaporto.sccport.storage.ItemFilter.chosenEntry(carried);
                if (entry != null) {
                    setEntryClient(slot, entry);
                }
                return;
            }
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    public void handleMouseInput() {
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && mc != null) {
            int mouseX = Mouse.getEventX() * width / mc.displayWidth;
            int mouseY = height - Mouse.getEventY() * height / mc.displayHeight - 1;
            int slot = templateAt(mouseX, mouseY);
            TileEntityInterface tile = tile();
            if (slot >= 0 && tile != null
                && tile.engine()
                    .hasTemplate(slot)
                && tile.engine()
                    .templateKind(slot) != TemplateKind.FLUID) {
                int step = GuiShiftStep.step(isShiftKeyDown(), isCtrlKeyDown());
                int next = tile.engine()
                    .amount(slot) + (wheel > 0 ? step : -step);
                setAmountClient(slot, next);
                return;
            }
        }
        super.handleMouseInput();
    }

    /** Shift 16, Ctrl 64, both 1024, otherwise 1. */
    private static final class GuiShiftStep {

        static int step(boolean shift, boolean ctrl) {
            return shift && ctrl ? 1024 : (ctrl ? 64 : (shift ? 16 : 1));
        }
    }
}
