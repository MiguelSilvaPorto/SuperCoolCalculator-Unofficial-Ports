package io.github.miguelsilvaporto.sccport.crafter.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.ItemLight;
import io.github.miguelsilvaporto.sccport.client.ItemUnderMouse;
import io.github.miguelsilvaporto.sccport.crafter.ContainerGreatCrafter;
import io.github.miguelsilvaporto.sccport.crafter.CrafterJobView;
import io.github.miguelsilvaporto.sccport.crafter.CrafterText;
import io.github.miguelsilvaporto.sccport.crafter.TileEntityGreatCrafter;
import io.github.miguelsilvaporto.sccport.terminal.client.SccContainerScreen;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** 176×170 Great Crafter window adapted from 1.7.3 client/screen/GreatCrafterScreen.java. */
@SideOnly(Side.CLIENT)
public class GuiGreatCrafter extends SccContainerScreen<ContainerGreatCrafter> implements ItemUnderMouse {

    private static final int LIST_X = 8;
    private static final int LIST_Y = 46;
    private static final int LIST_W = 160;
    private static final int ROW_H = 18;
    private static final int VISIBLE_ROWS = 5;

    private final ContainerGreatCrafter container;
    private int scroll;

    public GuiGreatCrafter(ContainerGreatCrafter container) {
        super(container);
        this.container = container;
        this.xSize = ContainerGreatCrafter.WIDTH;
        this.ySize = ContainerGreatCrafter.HEIGHT;
        this.titleLabelX = 8;
        this.titleLabelY = 4;
    }

    @Override
    public ItemStack itemUnderMouse(int mouseX, int mouseY) {
        TileEntityGreatCrafter tile = tile();
        if (tile == null) {
            return null;
        }
        int relX = mouseX - guiLeft;
        int relY = mouseY - guiTop;
        int row = (relY - LIST_Y) / ROW_H;
        if (relX < LIST_X || relX > LIST_X + LIST_W || relY < LIST_Y || row < 0 || row >= VISIBLE_ROWS) {
            return null;
        }
        List<CrafterJobView> views = tile.views();
        int index = scroll + row;
        if (index < 0 || index >= views.size()) {
            return null;
        }
        return views.get(index)
            .result();
    }

    private TileEntityGreatCrafter tile() {
        return container.tile();
    }

    @Override
    protected String windowTitle() {
        SccTier tier = tile() == null ? SccTier.BASIC : tile().tier();
        return CrafterText.trf("scc.gui.greatcrafter.title", "Great Crafter", tierName(tier));
    }

    @Override
    protected int frameRgb() {
        return (tile() == null ? SccGui.ACCENT
            : (0xFF000000 | tile().tier()
                .color()))
            & 0xFFFFFF;
    }

    @Override
    protected String frameBadge() {
        return tile() == null ? null : tierName(tile().tier());
    }

    private static String tierName(SccTier tier) {
        if (tier == null) {
            return "";
        }
        return CrafterText.tr("scc.tier." + tier.id(), tier.id());
    }

    @Override
    protected void drawWindowBackground(float partialTicks, int mouseX, int mouseY) {
        SccGui.panel(guiLeft, guiTop, xSize, ySize, SccGui.BG);
        SccGui.header(guiLeft + 1, guiTop + 1, xSize - 2, 14);
        SccGui.inset(guiLeft + 5, guiTop + LIST_Y - 2, xSize - 10, VISIBLE_ROWS * ROW_H + 4);
        SccGui.rect(guiLeft + 5, guiTop + ySize - 18, guiLeft + xSize - 5, guiTop + ySize - 6, SccGui.PANEL);
        SccGui.rect(guiLeft + 5, guiTop + ySize - 18, guiLeft + xSize - 5, guiTop + ySize - 17, SccGui.BORDER);
    }

    @Override
    protected void drawWindowForeground(int mouseX, int mouseY) {
        super.drawWindowForeground(mouseX, mouseY);
        TileEntityGreatCrafter tile = tile();
        if (tile == null) {
            return;
        }
        String state;
        int stateColor;
        if (tile.isComplete()) {
            state = CrafterText
                .trf("scc.gui.greatcrafter.formed", "Formed - works like %s crafters", Integer.valueOf(tile.units()));
            stateColor = SccGui.GOOD;
        } else if (tile.isBlocked()) {
            state = CrafterText.tr("scc.gui.greatcrafter.blocked", "Blocked by another multiblock");
            stateColor = SccGui.BAD;
        } else {
            state = CrafterText.trf(
                "scc.gui.greatcrafter.missing",
                "Not built yet - %s lattices and %s spires missing",
                Integer.valueOf(tile.latticeMissing()),
                Integer.valueOf(tile.spireMissing()));
            stateColor = SccGui.WARN;
        }
        text().text(state, 8, 20, xSize - 16, stateColor);

        List<CrafterJobView> views = tile.views();
        int maxScroll = Math.max(0, views.size() - VISIBLE_ROWS);
        if (scroll > maxScroll) {
            scroll = maxScroll;
        }
        if (views.isEmpty()) {
            String empty = tile.isComplete() ? CrafterText.tr("scc.gui.greatcrafter.empty", "No jobs running")
                : CrafterText.tr("scc.gui.greatcrafter.build", "Build the multiblock to craft");
            text().centered(empty, LIST_X, LIST_Y + 33, LIST_W, SccGui.MUTED);
        } else {
            for (int row = 0; row < VISIBLE_ROWS; row++) {
                int index = scroll + row;
                if (index >= views.size()) {
                    break;
                }
                CrafterJobView view = views.get(index);
                int y = LIST_Y + row * ROW_H;
                if (row % 2 == 1) {
                    SccGui.rect(LIST_X, y - 1, LIST_X + LIST_W, y + ROW_H - 1, SccGui.ROW_ALT);
                }
                ItemStack icon = view.result();
                if (icon != null) {
                    ItemLight.gui();
                    itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), icon, LIST_X + 1, y);
                    itemRender.renderItemOverlayIntoGUI(
                        fontRendererObj,
                        mc.getTextureManager(),
                        icon,
                        LIST_X + 1,
                        y,
                        Integer.toString(view.amount()));
                    RenderHelper.disableStandardItemLighting();
                    GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                }
                String name = view.result() == null ? "?"
                    : view.result()
                        .getDisplayName();
                text().text(name, LIST_X + 22, y + 4, 92, SccGui.TEXT);
                String count = "x" + view.remainingCrafts();
                fontRendererObj
                    .drawString(count, LIST_X + LIST_W - 6 - fontRendererObj.getStringWidth(count), y + 4, SccGui.TEXT);
                int dot = view.status()
                    .isEmpty() ? SccGui.GOOD : SccGui.WARN;
                SccGui.rect(LIST_X + 18, y + 13, LIST_X + 21, y + 16, dot);
            }
        }
        String busyText = tile.busySlots() + " / " + tile.fullCapacity();
        text().right(busyText, xSize - 8, ySize - 15, xSize - 16, SccGui.MUTED);
        String unitsText = CrafterText.trf("scc.gui.greatcrafter.units", "%s units", Integer.valueOf(tile.units()));
        text().text(unitsText, 8, ySize - 15, xSize - 16 - 40, SccGui.MUTED);
    }

    @Override
    protected void drawOverlay(int mouseX, int mouseY) {
        TileEntityGreatCrafter tile = tile();
        if (tile == null) {
            return;
        }
        int relX = mouseX - guiLeft;
        int relY = mouseY - guiTop;
        if (relY >= 19 && relY <= 31 && relX >= 6 && relX <= xSize - 6) {
            List<String> lines = new ArrayList<String>();
            lines.add(EnumChatFormatting.AQUA + CrafterText.tr("scc.gui.greatcrafter.tooltip.title", "Great Crafter"));
            lines.add(
                EnumChatFormatting.GRAY + CrafterText.trf(
                    "scc.gui.greatcrafter.tooltip.units",
                    "%s units of Calculation Crafter.",
                    Integer.valueOf(tile.units())));
            if (tile.hasMissing()) {
                lines.add(
                    EnumChatFormatting.RED + CrafterText.tr("scc.gui.greatcrafter.tooltip.missing", "First missing:"));
                lines.add(EnumChatFormatting.WHITE + tile.missingText());
            }
            drawTooltip(lines, mouseX, mouseY);
            return;
        }
        List<CrafterJobView> views = tile.views();
        int row = (relY - LIST_Y) / ROW_H;
        if (relX >= LIST_X && relX <= LIST_X + LIST_W && relY >= LIST_Y && row >= 0 && row < VISIBLE_ROWS) {
            int index = scroll + row;
            if (index >= 0 && index < views.size()) {
                CrafterJobView view = views.get(index);
                List<String> lines = new ArrayList<String>();
                String name = view.result() == null ? "?"
                    : view.result()
                        .getDisplayName();
                lines.add(EnumChatFormatting.WHITE + name);
                lines.add(
                    EnumChatFormatting.GRAY + CrafterText.trf(
                        "scc.gui.greatcrafter.tooltip.remaining",
                        "%s left to craft",
                        Long.valueOf(view.remainingCrafts())));
                String status = CrafterText.tr(
                    "scc.job.status." + view.statusKeySuffix(),
                    view.status()
                        .isEmpty() ? "Crafting" : view.status());
                lines.add(
                    (view.status()
                        .isEmpty() ? EnumChatFormatting.GREEN : EnumChatFormatting.GOLD) + status);
                drawTooltip(lines, mouseX, mouseY);
            }
        }
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) {
            return;
        }
        List<CrafterJobView> views = tile() == null ? null : tile().views();
        int maxScroll = views == null ? 0 : Math.max(0, views.size() - VISIBLE_ROWS);
        scroll = Math.max(0, Math.min(maxScroll, scroll + (wheel < 0 ? 1 : -1)));
    }
}
