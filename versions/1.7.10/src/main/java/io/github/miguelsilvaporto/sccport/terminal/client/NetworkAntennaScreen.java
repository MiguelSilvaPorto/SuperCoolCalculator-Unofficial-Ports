/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Network Antenna window adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/NetworkAntennaScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.terminal.ContainerNetworkAntenna;
import io.github.miguelsilvaporto.sccport.terminal.LinkTargets;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityNetworkAntenna;
import io.github.miguelsilvaporto.sccport.tier.TierItems;
import io.github.miguelsilvaporto.sccport.window.TextFit;
import io.github.miguelsilvaporto.sccport.window.client.ClientFont;
import io.github.miguelsilvaporto.sccport.wireless.WirelessText;
import io.github.miguelsilvaporto.sccport.wireless.network.AntennaActionMessage;
import io.github.miguelsilvaporto.sccport.wireless.network.WirelessNetwork;

/** Network Antenna window: stage, link slot, upgrade display and the Link / Unlink buttons. */
@SideOnly(Side.CLIENT)
public final class NetworkAntennaScreen extends SccContainerScreen<ContainerNetworkAntenna> {

    private static final int STAGE_X = 7;
    private static final int STAGE_Y = 18;
    private static final int STAGE_W = 162;
    private static final int STAGE_H = 40;
    public static final int BUTTON_X1 = 8;
    public static final int BUTTON_X2 = 90;
    public static final int BUTTON_W = 78;
    private static final int BUTTON_Y = 62;
    private static final int HINT_Y = 82;
    private static final int POWER_Y = 93;
    private static final int UPGRADE_X = 116;
    private static final int UPGRADE_Y = 34;
    private static final Item[] UPGRADE_ITEMS = new Item[] { TierItems.RANGE_UPGRADE, TierItems.INFINITE_RANGE_UPGRADE,
        TierItems.DIMENSIONAL_UPGRADE };

    private final ContainerNetworkAntenna antennaContainer;
    private final List<SccButton> localButtons = new ArrayList<SccButton>();
    private SccButton linkButton;
    private SccButton unlinkButton;

    public NetworkAntennaScreen(ContainerNetworkAntenna container, InventoryPlayer inventory) {
        super(container);
        this.antennaContainer = container;
        this.xSize = ContainerNetworkAntenna.WIDTH;
        this.ySize = ContainerNetworkAntenna.HEIGHT;
        this.titleLabelX = 8;
        this.titleLabelY = 4;
    }

    @Override
    protected String windowTitle() {
        return StatCollector.translateToLocal("scc.gui.antenna.title");
    }

    @Override
    protected int frameRgb() {
        TileEntityNetworkAntenna antenna = antenna();
        if (antenna != null && antenna.rangeState()
            .dimensional()) {
            return 0xB06BFF;
        }
        return SccGui.ACCENT & 0xFFFFFF;
    }

    @Override
    protected boolean hasRail() {
        return false;
    }

    private TileEntityNetworkAntenna antenna() {
        if (mc == null || mc.theWorld == null) {
            return null;
        }
        if (!(mc.theWorld.getTileEntity(
            antennaContainer.x(),
            antennaContainer.y(),
            antennaContainer.z()) instanceof TileEntityNetworkAntenna)) {
            return null;
        }
        return (TileEntityNetworkAntenna) mc.theWorld
            .getTileEntity(antennaContainer.x(), antennaContainer.y(), antennaContainer.z());
    }

    private ItemStack linkStack() {
        return antennaContainer.linkStack();
    }

    private boolean linkable() {
        ItemStack stack = linkStack();
        return stack != null && LinkTargets.canLink(stack);
    }

    @Override
    public void initGui() {
        super.initGui();
        localButtons.clear();
        linkButton = new SccButton(StatCollector.translateToLocal("scc.gui.antenna.link"), new Runnable() {

            @Override
            public void run() {
                send(AntennaActionMessage.LINK);
            }
        });
        linkButton.bounds(guiLeft + BUTTON_X1, guiTop + BUTTON_Y, BUTTON_W, 16)
            .icon("link")
            .tipLines(Collections.singletonList(StatCollector.translateToLocal("scc.gui.antenna.link.tip")));
        unlinkButton = new SccButton(StatCollector.translateToLocal("scc.gui.antenna.unlink"), new Runnable() {

            @Override
            public void run() {
                send(AntennaActionMessage.UNLINK);
            }
        });
        unlinkButton.bounds(guiLeft + BUTTON_X2, guiTop + BUTTON_Y, BUTTON_W, 16)
            .icon("unlink")
            .tipLines(Collections.singletonList(StatCollector.translateToLocal("scc.gui.antenna.unlink.tip")));
        localButtons.add(linkButton);
        localButtons.add(unlinkButton);
    }

    private void send(int action) {
        if (mc == null || mc.thePlayer == null) {
            return;
        }
        WirelessNetwork.sendToServer(
            new AntennaActionMessage(antennaContainer.x(), antennaContainer.y(), antennaContainer.z(), action),
            mc.thePlayer);
    }

    @Override
    protected void drawWindowBackground(float partialTicks, int mouseX, int mouseY) {
        SccGui.panel(guiLeft, guiTop, xSize, ySize, SccGui.BG);
        SccGui.header(guiLeft + 1, guiTop + 1, xSize - 2, 14);
        int rgb = frameRgb();
        drawStage(STAGE_X, STAGE_Y, STAGE_W, STAGE_H, rgb);
        SccGui.slotsAround(guiLeft + ContainerNetworkAntenna.LINK_X, guiTop + ContainerNetworkAntenna.LINK_Y, 1, 1);
        for (int i = 0; i < 3; i++) {
            SccGui.slotsAround(guiLeft + UPGRADE_X + i * 18, guiTop + UPGRADE_Y, 1, 1);
        }
        SccGui.slotsAround(guiLeft + ContainerNetworkAntenna.INV_X, guiTop + ContainerNetworkAntenna.INV_Y, 9, 3);
        SccGui.slotsAround(guiLeft + ContainerNetworkAntenna.INV_X, guiTop + ContainerNetworkAntenna.HOTBAR_Y, 9, 1);
        boolean linkable = linkable();
        if (!linkable) {
            drawStage(STAGE_X, BUTTON_Y, STAGE_W, 39, rgb);
        }
    }

    private void drawStage(int localX, int localY, int width, int height, int rgb) {
        int x = guiLeft + localX;
        int y = guiTop + localY;
        long seed = ((long) antennaContainer.x() * 31L + antennaContainer.y() * 17L + antennaContainer.z()) * 13L;
        StarFx.stage(x, y, width, height, rgb, seed);
        int cx = x + width / 2;
        int baseY = y + height - 8;
        float time = StarFx.time();
        boolean unbound = antenna() != null && (antenna().rangeState()
            .infinite()
            || antenna().rangeState()
                .dimensional());
        float reach = 1.0F;
        if (antenna() != null && !unbound) {
            reach = (float) Math.min(1.0D, Math.log(Math.max(2, antenna().range())) / Math.log(256.0D));
        }
        int span = 14 + Math.round((width - 20) * reach);
        for (int i = 0; i < 4; i++) {
            float phase = (time * (linkable() ? 0.9F : 0.5F) + i * span / 4.0F) % span;
            float alpha = 0.6F * (1.0F - phase / span);
            int px = cx - span / 2 + Math.round(phase);
            if (px > x + 1 && px < x + width - 2 && Math.round(phase) >= 3) {
                StarFx.px(px, baseY - 14 + (i % 3), StarFx.argb(rgb, alpha));
                StarFx.px(px, baseY - 13 + (i % 3), StarFx.argb(rgb, alpha * 0.6F));
            }
        }
        SccGui.rect(cx - 4, baseY + 1, cx + 5, baseY + 3, 0xFF2C8B6F);
        SccGui.rect(cx - 4, baseY + 1, cx + 5, baseY + 2, StarFx.argb(rgb, 0.7F));
        SccGui.rect(cx, baseY - 14, cx + 1, baseY + 1, 0xFF7A879C);
        float pulse = 0.6F + 0.4F * (float) Math.sin(time * 0.25F);
        StarFx.glow(cx, baseY - 15, 6, rgb, pulse);
        StarFx.disc(cx, baseY - 15, 1, StarFx.argb(0xFFFFFF, 0.95F));
        if (linkable()) {
            int sx = guiLeft + ContainerNetworkAntenna.LINK_X - 2;
            int sy = guiTop + ContainerNetworkAntenna.LINK_Y + 8;
            drawLine(cx + 2, baseY - 15, sx, sy, rgb, 0.55F);
        }
    }

    private static void drawLine(int x1, int y1, int x2, int y2, int rgb, float alpha) {
        int steps = Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1));
        if (steps <= 0) {
            return;
        }
        float time = StarFx.time();
        for (int i = 0; i <= steps; i++) {
            float at = (float) i / steps;
            int x = Math.round(x1 + (x2 - x1) * at);
            int y = Math.round(y1 + (y2 - y1) * at);
            float wave = 0.5F + 0.5F * (float) Math.sin(at * 14.0D - time * 0.35D);
            StarFx.px(x, y, StarFx.argb(rgb, alpha * (0.25F + 0.55F * wave)));
        }
    }

    @Override
    protected void drawWindowForeground(int mouseX, int mouseY) {
        super.drawWindowForeground(mouseX, mouseY);
        TileEntityNetworkAntenna antenna = antenna();
        boolean dimensional = antenna != null && antenna.rangeState()
            .dimensional();
        String range;
        if (dimensional) {
            range = StatCollector.translateToLocal("scc.gui.antenna.range.infinite");
        } else if (antenna != null && antenna.rangeState()
            .infinite()) {
                range = StatCollector.translateToLocal("scc.gui.antenna.range.dimension");
            } else {
                int value = antenna == null ? 0 : antenna.range();
                range = StatCollector.translateToLocalFormatted("scc.gui.antenna.range", SccGui.num(value), "");
            }
        TextFit.Width metrics = ClientFont.width(fontRendererObj);
        TextFit.Fit fit = TextFit.single(range, xSize - 24, metrics, true);
        ClientFont.draw(
            fontRendererObj,
            fit,
            guiLeft + xSize - 10 - fit.width(metrics),
            guiTop + STAGE_Y + 4,
            0xFFE8EDF5,
            false);
        ItemStack stack = linkStack();
        boolean linkable = stack != null && LinkTargets.canLink(stack);
        String hint;
        int color;
        if (stack == null || stack.stackSize <= 0) {
            hint = StatCollector.translateToLocal("scc.gui.antenna.hint");
            color = SccGui.MUTED;
        } else if (linkable) {
            hint = StatCollector.translateToLocalFormatted("scc.gui.antenna.ready", stack.getDisplayName());
            color = SccGui.GOOD;
        } else {
            hint = StatCollector.translateToLocalFormatted("scc.gui.antenna.no", stack.getDisplayName());
            color = SccGui.BAD;
        }
        int power = antenna == null ? 0 : antenna.powerCostHundredths();
        String powerText = StatCollector
            .translateToLocalFormatted("scc.gui.antenna.power", WirelessText.formatPower(power));
        if (linkable) {
            SccGui.fittedText(fontRendererObj, hint, guiLeft + 8, guiTop + HINT_Y, xSize - 16, color);
            SccGui.fittedText(fontRendererObj, powerText, guiLeft + 8, guiTop + POWER_Y, xSize - 16, SccGui.WARN);
        } else {
            int sx = guiLeft + 7 + 5;
            int sy = guiTop + BUTTON_Y + 8;
            StarFx.disc(sx, sy, 2, color);
            int textX = guiLeft + 7 + 14;
            TextFit.Wrapped wrapped = TextFit.wrap(hint, xSize - 14 - 20, 2, metrics);
            ClientFont.drawWrapped(fontRendererObj, wrapped, textX, guiTop + BUTTON_Y + 6, 9, color);
            SccGui.fittedText(
                fontRendererObj,
                powerText,
                textX,
                guiTop + BUTTON_Y + 39 - 14,
                xSize - 14 - 20,
                SccGui.WARN);
        }
    }

    private int upgradeAt(double mouseX, double mouseY) {
        int y = guiTop + UPGRADE_Y;
        if (mouseY < y || mouseY >= y + 16) {
            return -1;
        }
        for (int i = 0; i < 3; i++) {
            int x = guiLeft + UPGRADE_X + i * 18;
            if (mouseX >= x && mouseX < x + 16) {
                return i;
            }
        }
        return -1;
    }

    private static int upgradeCount(TileEntityNetworkAntenna antenna, int index) {
        if (antenna == null) {
            return 0;
        }
        if (index == 0) {
            return antenna.rangeState()
                .rangeUpgrades();
        }
        if (index == 1) {
            return antenna.rangeState()
                .infinite() ? 1 : 0;
        }
        return antenna.rangeState()
            .dimensional() ? 1 : 0;
    }

    @Override
    protected void drawOverlay(int mouseX, int mouseY) {
        boolean linkable = linkable();
        if (linkButton != null) {
            linkButton.hidden(!linkable);
        }
        if (unlinkButton != null) {
            unlinkButton.hidden(!linkable);
        }
        SccButton.renderAll(localButtons, fontRendererObj, mouseX, mouseY);
        TileEntityNetworkAntenna antenna = antenna();
        RenderHelper.enableGUIStandardItemLighting();
        try {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            for (int i = 0; i < 3; i++) {
                int x = guiLeft + UPGRADE_X + i * 18;
                int y = guiTop + UPGRADE_Y;
                int count = upgradeCount(antenna, i);
                ItemStack icon = new ItemStack(UPGRADE_ITEMS[i], Math.max(1, count), 0);
                if (count > 0) {
                    itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), icon, x, y);
                    GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                    if (i == 0) {
                        SccGui.count(fontRendererObj, x, y, String.valueOf(count), true);
                    }
                } else {
                    GL11.glColor4f(0.42F, 0.45F, 0.52F, 0.55F);
                    itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), icon, x, y);
                    GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                    SccGui.rect(x, y, x + 16, y + 16, 0x9E000000);
                }
            }
        } finally {
            RenderHelper.disableStandardItemLighting();
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
        if (drawButtonTooltip(localButtons, mouseX, mouseY)) {
            return;
        }
        int upgrade = upgradeAt(mouseX, mouseY);
        if (upgrade >= 0 && antenna != null && !isCarrying()) {
            List<String> lines = new ArrayList<String>(4);
            ItemStack icon = new ItemStack(UPGRADE_ITEMS[upgrade]);
            lines.add(EnumChatFormatting.GOLD + icon.getDisplayName());
            int count = upgradeCount(antenna, upgrade);
            if (upgrade == 0) {
                lines.add(EnumChatFormatting.AQUA + (count + " / 8"));
            } else {
                lines.add(
                    EnumChatFormatting.AQUA + StatCollector
                        .translateToLocal(count > 0 ? "scc.gui.module.state.on" : "scc.gui.module.state.off"));
            }
            if (count > 0) {
                lines.add(
                    EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("scc.gui.antenna.upgrade.remove"));
            }
            drawTooltip(lines, mouseX, mouseY);
        }
    }

    private boolean isCarrying() {
        return mc != null && mc.thePlayer != null && mc.thePlayer.inventory.getItemStack() != null;
    }

    private boolean drawButtonTooltip(List<SccButton> list, int mouseX, int mouseY) {
        if (list == null) {
            return false;
        }
        for (SccButton button : list) {
            if (button != null && button.isOver(mouseX, mouseY)) {
                List<String> lines = button.tooltipLines();
                if (lines != null && !lines.isEmpty()) {
                    drawTooltip(lines, mouseX, mouseY);
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        for (SccButton button : localButtons) {
            if (button != null && button.click(mouseX, mouseY)) {
                return;
            }
        }
        if (handleWindowChromeClick(mouseX, mouseY, mouseButton)) {
            return;
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }
}
